/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.advisor.AiHubTurnEndingToolResultAdvisor;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.audit.AiHubAuditMapper;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.event.AiHubChatDeletedEvent;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.CompactionPlan;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
@Transactional
public class AiHubChatServiceImpl implements AiHubChatService {

    private static final Logger log = LoggerFactory.getLogger(AiHubChatServiceImpl.class);

    private static final String CHAT_DELETED_MESSAGE = "AiHubChat was deleted and can no longer change";

    private static final int DELETED_STATUS_ORDINAL = AiHubChatStatus.DELETED.ordinal();

    private static final int LIST_LIMIT = 100;

    private static final int MESSAGE_LIMIT = 500;

    private static final String TURN_IN_FLIGHT_MESSAGE = "A turn is already running in this chat.";

    private final AiHubChatRepository chatRepository;
    private final AiHubToolApprovalService approvalService;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;
    private final AiHubSessionMemory sessionMemory;
    private final InFlightAiHubRunRegistry inFlightRunRegistry;
    private final TransactionTemplate requiresNewTransactionTemplate;
    private final WebhookResumeRegistry webhookResumeRegistry;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubChatServiceImpl(
        AiHubChatRepository chatRepository, AiHubToolApprovalService approvalService,
        AiHubSessionMemory sessionMemory, InFlightAiHubRunRegistry inFlightRunRegistry,
        PlatformTransactionManager transactionManager, WebhookResumeRegistry webhookResumeRegistry,
        ApplicationEventPublisher eventPublisher) {

        this.requiresNewTransactionTemplate = requiresNewTransactionTemplate(transactionManager);
        this.chatRepository = chatRepository;
        this.approvalService = approvalService;
        this.clock = Clock.systemUTC();
        this.eventPublisher = eventPublisher;
        this.sessionMemory = sessionMemory;
        this.inFlightRunRegistry = inFlightRunRegistry;
        this.webhookResumeRegistry = webhookResumeRegistry;
    }

    @Override
    @Transactional(readOnly = true)
    public String getThreadId(long chatId) {
        return chatRepository.findById(chatId)
            .orElseThrow(() -> new NotFoundException("No ai_hub_chat row for id=" + chatId))
            .getThreadId();
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_CHAT_CREATED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "chatId", value = "#result?.id"),
        @AuditData(key = "threadId", value = "#threadId"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "kind", value = "#result?.kind"),
        @AuditData(key = "environment", value = "#result?.environment")
    })
    public AiHubChat create(long workspaceId, long userId, int environment, String threadId) {
        Optional<AiHubChat> existing = chatRepository.findByThreadId(threadId);

        if (existing.isPresent()) {
            AiHubChat found = existing.get();

            if (found.getUserId() == userId && workspaceOwnsChat(workspaceId, found)) {
                return found;
            }

            throw new ConflictException("AiHubChat %s already exists".formatted(threadId));
        }

        LocalDateTime now = LocalDateTime.now(clock);

        AiHubChat chat = new AiHubChat(userId);

        chat.setThreadId(threadId);
        chat.setStatus(AiHubChatStatus.ACTIVE);
        chat.setEnvironment(Environment.values()[environment]);
        chat.setCreatedAt(now);
        chat.setUpdatedAt(now);
        chat.setWorkspaceId(workspaceId);

        try {
            return chatRepository.save(chat);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("AiHubChat %s already exists".formatted(threadId), exception);
        }
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_CHAT_CREATED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "chatId", value = "#result?.id"),
        @AuditData(key = "threadId", value = "#result?.threadId"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "kind", value = "#result?.kind"),
        @AuditData(key = "environment", value = "#result?.environment")
    })
    public AiHubChat createWorkflowChat(
        long workspaceId, long userId, int environment, String workflowExecutionId, @Nullable String title) {

        LocalDateTime now = LocalDateTime.now(clock);

        AiHubChat chat = new AiHubChat(userId);

        chat.setThreadId(UUID.randomUUID()
            .toString());
        chat.setStatus(AiHubChatStatus.ACTIVE);
        chat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        chat.setWorkflowExecutionId(workflowExecutionId);
        chat.setEnvironment(Environment.values()[environment]);
        chat.setCreatedAt(now);
        chat.setUpdatedAt(now);
        chat.setWorkspaceId(workspaceId);

        if (title != null && !title.isBlank()) {
            chat.setTitle(title);
        }

        return chatRepository.save(chat);
    }

    @Override
    public int bulkArchiveWorkflowChatAiHubChats(long workspaceId, long userId, int environment) {
        List<AiHubChat> activeWorkflowChats = chatRepository.findByWorkspaceIdAndUserIdAndEnvironmentAndKindInAndStatus(
            workspaceId, userId, environment, List.of(AiHubChatKind.WORKFLOW_CHAT.ordinal()),
            AiHubChatStatus.ACTIVE.ordinal(), LIST_LIMIT);

        LocalDateTime now = LocalDateTime.now(clock);
        int archived = 0;

        for (AiHubChat chat : activeWorkflowChats) {
            archived += chatRepository.updateStatusUnlessDeleted(
                chat.getId(), AiHubChatStatus.ARCHIVED.ordinal(), DELETED_STATUS_ORDINAL, now);
        }

        return archived;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubChat> list(long workspaceId, long userId, int environment, AiHubChatStatus status) {
        if (status == AiHubChatStatus.DELETED) {
            return List.of();
        }

        return chatRepository.findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
            workspaceId, userId, environment, status.ordinal(), LIST_LIMIT);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubChatMessage> loadMessages(long chatId, long workspaceId) {
        AiHubChat chat = load(chatId, workspaceId);

        List<SessionEvent> allEvents = withDisplayOnlyToolResults(
            sessionMemory.sessionService()
                .getEvents(chat.getThreadId(), EventFilter.all()));

        List<SessionEvent> visibleEvents = new ArrayList<>();
        List<List<Map<String, String>>> toolEventsPerRow = new ArrayList<>();
        List<Map<String, String>> leadingToolEvents = new ArrayList<>();

        for (SessionEvent event : allEvents) {
            if (isVisibleConversationEvent(event)) {
                visibleEvents.add(event);

                List<Map<String, String>> ownToolEvents = new ArrayList<>();

                appendToolEvents(ownToolEvents, event);

                toolEventsPerRow.add(ownToolEvents);
            } else {
                appendToolEvents(
                    visibleEvents.isEmpty() ? leadingToolEvents : toolEventsPerRow.get(visibleEvents.size() - 1),
                    event);
            }
        }

        int firstKeptIndex = Math.max(0, visibleEvents.size() - MESSAGE_LIMIT);

        if (firstKeptIndex == 0 && !leadingToolEvents.isEmpty() && !toolEventsPerRow.isEmpty()) {
            toolEventsPerRow.get(0)
                .addAll(0, leadingToolEvents);
        }

        List<AiHubChatMessage> messages = new ArrayList<>();

        for (int i = firstKeptIndex; i < visibleEvents.size(); i++) {
            SessionEvent event = visibleEvents.get(i);
            List<Map<String, String>> toolEvents = toolEventsPerRow.get(i);

            messages.add(new AiHubChatMessage(
                event.getId(),
                event.getMessageType()
                    .name(),
                event.getMessage()
                    .getText(),
                event.getTimestamp(),
                toolEvents.isEmpty() ? null : JsonUtils.write(toolEvents)));
        }

        return messages;
    }

    private static List<SessionEvent> withDisplayOnlyToolResults(List<SessionEvent> events) {
        List<SessionEvent> mergedEvents = new ArrayList<>(events.size());
        Map<String, Integer> openToolCallCounts = new HashMap<>();

        for (SessionEvent event : events) {
            Message message = event.getMessage();

            if (!event.isArchived()) {
                mergedEvents.add(event);

                if (message instanceof AssistantMessage assistantMessage) {
                    for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
                        String toolCallId = toolCall.id();

                        if (toolCallId != null && !toolCallId.isBlank()) {
                            openToolCallCounts.merge(toolCallId, 1, Integer::sum);
                        }
                    }
                } else if (message instanceof ToolResponseMessage toolResponseMessage) {
                    toolResponseMessage.getResponses()
                        .forEach(toolResponse -> closeToolCall(openToolCallCounts, toolResponse.id()));
                }

                continue;
            }

            if (!AiHubTurnEndingToolResultAdvisor.isDisplayOnly(event)
                || !(message instanceof ToolResponseMessage toolResponseMessage)) {

                continue;
            }

            List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses();

            boolean answersOpenToolCalls = !toolResponses.isEmpty() && toolResponses.stream()
                .allMatch(toolResponse -> toolResponse.id() != null && !toolResponse.id()
                    .isBlank() && openToolCallCounts.getOrDefault(toolResponse.id(), 0) > 0);

            if (answersOpenToolCalls) {
                mergedEvents.add(event);

                toolResponses.forEach(toolResponse -> closeToolCall(openToolCallCounts, toolResponse.id()));
            }
        }

        return mergedEvents;
    }

    private static void closeToolCall(Map<String, Integer> openToolCallCounts, @Nullable String toolCallId) {
        if (toolCallId != null) {
            openToolCallCounts.computeIfPresent(toolCallId, (id, count) -> count > 1 ? count - 1 : null);
        }
    }

    private static void appendToolEvents(List<Map<String, String>> target, SessionEvent event) {
        Message message = event.getMessage();

        if (message instanceof AssistantMessage assistantMessage) {
            for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
                target.add(Map.of(
                    "arguments", Objects.requireNonNullElse(toolCall.arguments(), ""),
                    "id", Objects.requireNonNullElse(toolCall.id(), ""),
                    "kind", "call",
                    "name", Objects.requireNonNullElse(toolCall.name(), "")));
            }
        } else if (message instanceof ToolResponseMessage toolResponseMessage) {
            for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                target.add(Map.of(
                    "id", Objects.requireNonNullElse(toolResponse.id(), ""),
                    "kind", "result",
                    "name", Objects.requireNonNullElse(toolResponse.name(), ""),
                    "response", Objects.requireNonNullElse(toolResponse.responseData(), "")));
            }
        }
    }

    private static boolean isVisibleConversationEvent(SessionEvent event) {
        Message message = event.getMessage();

        if (message == null
            || (event.getMessageType() != MessageType.USER && event.getMessageType() != MessageType.ASSISTANT)) {

            return false;
        }

        String text = message.getText();

        return text != null && !text.isBlank();
    }

    @Override
    public AiHubChat patch(long chatId, long workspaceId, AiHubChatPatch chatPatch) {
        AiHubChatStatus status = chatPatch.status();

        if (status == AiHubChatStatus.DELETED) {
            throw new IllegalArgumentException("A chat is deleted with deleteAiHubChat, not by setting its status");
        }

        AiHubChat chat = load(chatId, workspaceId);

        LocalDateTime updatedAt = LocalDateTime.now(clock);

        String title = chatPatch.title();

        if (title != null) {
            chat.setTitle(title);
            chat.setAutoTitled(false);

            requireUpdated(
                chatRepository.updateTitleUnlessDeleted(chatId, chat.getTitle(), DELETED_STATUS_ORDINAL, updatedAt));
        }

        String lastPreview = chatPatch.lastPreview();

        if (lastPreview != null) {
            chat.setLastPreview(lastPreview);

            requireUpdated(
                chatRepository.updateLastPreviewUnlessDeleted(
                    chatId, chat.getLastPreview(), DELETED_STATUS_ORDINAL, updatedAt));
        }

        if (status != null) {
            chat.setStatus(status);

            requireUpdated(
                chatRepository.updateStatusUnlessDeleted(chatId, status.ordinal(), DELETED_STATUS_ORDINAL, updatedAt));
        }

        return chatRepository.findById(chatId)
            .orElseThrow(() -> new NotFoundException("AiHubChat not found"));
    }

    @Override
    public OptionalInt truncateMessages(
        long chatId, long workspaceId, String messageId, boolean keepMessage) {

        AiHubChat chat = load(chatId, workspaceId);

        String threadId = chat.getThreadId();

        if (inFlightRunRegistry.isInFlight(threadId)) {
            throw new ConflictException(TURN_IN_FLIGHT_MESSAGE);
        }

        long eventVersion = sessionMemory.sessionRepository()
            .getEventVersion(threadId);

        List<SessionEvent> activeEvents = sessionMemory.sessionService()
            .getEvents(threadId, EventFilter.active());

        int messageEventIndex = -1;

        for (int index = 0; index < activeEvents.size(); index++) {
            SessionEvent event = activeEvents.get(index);

            if (messageId.equals(event.getId()) && isVisibleConversationEvent(event)) {
                messageEventIndex = index;

                break;
            }
        }

        if (messageEventIndex < 0) {
            SessionService sessionService = sessionMemory.sessionService();

            List<SessionEvent> allEvents = sessionService.getEvents(threadId, EventFilter.all());

            if (containsEvent(allEvents, messageId)) {
                throw new ConflictException("The message was already removed from this chat; reload the chat");
            }

            return OptionalInt.empty();
        }

        int cutoffEventIndex = keepMessage ? messageEventIndex + 1 : messageEventIndex;

        if (cutoffEventIndex >= activeEvents.size()) {
            return OptionalInt.of(0);
        }

        Set<String> truncatedEventIds = new HashSet<>();

        for (SessionEvent event : activeEvents.subList(cutoffEventIndex, activeEvents.size())) {
            truncatedEventIds.add(event.getId());
        }

        boolean truncated = sessionMemory.sessionRepository()
            .applyCompaction(threadId, new CompactionPlan(truncatedEventIds, List.of()), eventVersion);

        if (!truncated) {
            throw new ConflictException("The conversation changed while truncating; retry");
        }

        clearPendingWorkflowQuestionOnCommit(threadId);

        supersedePendingApprovalsOfDroppedToolCalls(
            chat, activeEvents.subList(0, cutoffEventIndex), activeEvents.get(messageEventIndex)
                .getTimestamp());

        chatRepository.updateUpdatedAtUnlessDeleted(chatId, DELETED_STATUS_ORDINAL, LocalDateTime.now(clock));

        return OptionalInt.of(activeEvents.size() - cutoffEventIndex);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean containsActiveToolCall(
        String threadId, @Nullable String toolCallId, String toolName, String arguments) {

        return containsToolCall(
            sessionMemory.sessionService()
                .getEvents(threadId, EventFilter.active()),
            toolCallId, toolName, arguments);
    }

    private void supersedePendingApprovalsOfDroppedToolCalls(
        AiHubChat chat, List<SessionEvent> keptEvents, Instant droppedTurnStart) {

        for (AiHubToolApproval approval : approvalService.list(Objects.requireNonNull(chat.getId()))) {
            if (approval.getStatus() == AiHubToolApproval.Status.PENDING
                && (isIdlessApprovalCreatedSince(approval, droppedTurnStart) || !containsToolCall(
                    keptEvents, approval.getToolCallId(), approval.getToolName(), approval.getArguments()))) {

                approval.setStatus(AiHubToolApproval.Status.SUPERSEDED);

                approvalService.save(approval);
            }
        }
    }

    private static boolean isIdlessApprovalCreatedSince(AiHubToolApproval approval, Instant since) {
        Instant createdDate = approval.getCreatedDate();

        return approval.getToolCallId() == null && createdDate != null && !createdDate.isBefore(since);
    }

    private void supersedePendingApprovalsWithoutToolCall(AiHubChat chat) {
        for (AiHubToolApproval approval : approvalService.list(Objects.requireNonNull(chat.getId()))) {
            if (approval.getStatus() == AiHubToolApproval.Status.PENDING && approval.getToolCallId() == null) {
                approval.setStatus(AiHubToolApproval.Status.SUPERSEDED);

                approvalService.save(approval);
            }
        }
    }

    private static boolean containsEvent(List<SessionEvent> events, String eventId) {
        return events.stream()
            .anyMatch(event -> eventId.equals(event.getId()));
    }

    private static boolean containsToolCall(
        List<SessionEvent> events, @Nullable String toolCallId, String toolName, String arguments) {

        for (SessionEvent event : events) {
            if (event.getMessage() instanceof AssistantMessage assistantMessage) {
                for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
                    if (isApprovedToolCall(toolCall, toolCallId, toolName, arguments)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static boolean isApprovedToolCall(
        AssistantMessage.ToolCall toolCall, @Nullable String toolCallId, String toolName, String arguments) {

        if (!toolName.equals(toolCall.name())) {
            return false;
        }

        if (toolCallId != null) {
            return toolCallId.equals(toolCall.id());
        }

        return sameArguments(arguments, toolCall.arguments());
    }

    private static boolean sameArguments(@Nullable String arguments, @Nullable String toolCallArguments) {
        String normalizedArguments = normalizeArguments(arguments);
        String normalizedToolCallArguments = normalizeArguments(toolCallArguments);

        if (normalizedArguments.equals(normalizedToolCallArguments)) {
            return true;
        }

        try {
            return Objects.equals(JsonUtils.read(normalizedArguments), JsonUtils.read(normalizedToolCallArguments));
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static String normalizeArguments(@Nullable String arguments) {
        return arguments == null || arguments.isBlank() ? "{}" : arguments;
    }

    @Override
    public boolean cancelAiHubRun(
        long chatId, long workspaceId, @Nullable String runId) {

        AiHubChat chat = load(chatId, workspaceId);

        boolean cancelled = inFlightRunRegistry.cancel(chat.getThreadId(), runId);

        if (cancelled) {
            supersedePendingApprovalsWithoutToolCall(chat);
        }

        return cancelled;
    }

    @Override
    public boolean cancelWorkflowChatTurn(long chatId, long workspaceId) {
        return cancelAiHubRun(chatId, workspaceId, null);
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_CHAT_DELETED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "chatId", value = "#chatId"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    public void delete(long chatId, long workspaceId) {
        AiHubChat chat = load(chatId, workspaceId, true);

        String threadId = chat.getThreadId();

        scheduleCompletionCleanup(threadId);

        inFlightRunRegistry.retireThread(threadId);

        chatRepository.delete(chat);

        eventPublisher.publishEvent(new AiHubChatDeletedEvent(chatId, threadId));
    }

    private void clearPendingWorkflowQuestionOnCommit(String threadId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                clearPendingWorkflowQuestion(threadId);
            }
        });
    }

    private void clearPendingWorkflowQuestion(String threadId) {
        try {
            webhookResumeRegistry.clear(threadId);
        } catch (RuntimeException exception) {
            log.warn("Failed to clear the pending workflow question of thread {}", threadId, exception);
        }
    }

    private void scheduleCompletionCleanup(String threadId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                runInNewTransaction(() -> deleteSessionMessages(threadId), "purge the session of thread " + threadId);

                clearPendingWorkflowQuestion(threadId);
            }

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    inFlightRunRegistry.reinstateThread(threadId);
                }
            }
        });
    }

    private static TransactionTemplate requiresNewTransactionTemplate(PlatformTransactionManager transactionManager) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        return transactionTemplate;
    }

    private void runInNewTransaction(Runnable cleanup, String description) {
        try {
            requiresNewTransactionTemplate.executeWithoutResult(transactionStatus -> cleanup.run());
        } catch (RuntimeException exception) {
            log.warn("Failed to {} after the chat delete committed", description, exception);
        }
    }

    private void deleteSessionMessages(String threadId) {
        try {
            sessionMemory.sessionService()
                .delete(threadId);
        } catch (RuntimeException exception) {
            log.warn(
                "Failed to delete session messages for sessionId {}; leaving orphan messages for background cleanup",
                threadId, exception);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiHubChat> findByThreadId(String threadId) {
        return chatRepository.findByThreadId(threadId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiHubChat> findNotDeletedByThreadId(String threadId) {
        if (inFlightRunRegistry.isRetired(threadId)) {
            return Optional.empty();
        }

        return chatRepository.findByThreadId(threadId)
            .filter(chat -> !isDeleted(chat));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiHubChat> findByThreadIdAndUserId(String threadId, long userId) {
        return chatRepository.findByThreadIdAndUserId(threadId, userId)
            .filter(chat -> !isDeleted(chat));
    }

    @Override
    @Transactional(readOnly = true)
    public AiHubChat getChat(long chatId, long workspaceId) {
        return load(chatId, workspaceId);
    }

    private static boolean isDeleted(AiHubChat chat) {
        return chat.getStatus() == AiHubChatStatus.DELETED;
    }

    private static boolean workspaceOwnsChat(long workspaceId, AiHubChat chat) {
        return Objects.equals(chat.getWorkspaceId(), workspaceId);
    }

    private static void requireUpdated(int updatedRowCount) {
        if (updatedRowCount == 0) {
            throw new ConflictException(CHAT_DELETED_MESSAGE);
        }
    }

    private AiHubChat load(long chatId, long workspaceId) {
        return load(chatId, workspaceId, false);
    }

    private AiHubChat load(long chatId, long workspaceId, boolean includeDeleted) {
        AiHubChat chat = chatRepository.findById(chatId)
            .filter(foundChat -> includeDeleted || !isDeleted(foundChat))
            .orElseThrow(() -> new NotFoundException("AiHubChat not found"));

        if (!workspaceOwnsChat(workspaceId, chat)) {
            throw new NotFoundException("AiHubChat not found");
        }

        return chat;
    }
}
