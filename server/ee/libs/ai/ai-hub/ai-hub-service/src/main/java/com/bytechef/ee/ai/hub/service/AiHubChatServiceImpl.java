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
import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.audit.AiHubAuditMapper;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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

    private static final int LIST_LIMIT = 100;

    private static final int MESSAGE_LIMIT = 500;

    private static final String TURN_IN_FLIGHT_MESSAGE = "A turn is already running in this chat.";

    private final AiHubChatRepository aiHubChatRepository;
    private final AiHubToolApprovalService aiHubToolApprovalService;
    private final Clock clock;
    private final AiHubSessionMemory aiHubSessionMemory;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubChatServiceImpl(
        AiHubChatRepository aiHubChatRepository, AiHubToolApprovalService aiHubToolApprovalService,
        AiHubSessionMemory aiHubSessionMemory, InFlightAiHubRunRegistry inFlightAiHubRunRegistry) {

        this.aiHubChatRepository = aiHubChatRepository;
        this.aiHubToolApprovalService = aiHubToolApprovalService;
        this.clock = Clock.systemUTC();
        this.aiHubSessionMemory = aiHubSessionMemory;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
    }

    @Override
    @Transactional(readOnly = true)
    public String getThreadId(long chatId) {
        return aiHubChatRepository.findById(chatId)
            .orElseThrow(
                () -> new NotFoundException("No ai_hub_chat row for id=" + chatId, AiHubChatErrorType.CHAT_NOT_FOUND))
            .getThreadId();
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_CHAT_CREATED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "chatId", value = "#result?.id"),
        @AuditData(key = "threadId", value = "#threadId"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "environment", value = "#result?.environment")
    })
    public AiHubChat create(long workspaceId, long userId, int environment, String threadId) {
        Optional<AiHubChat> existing = aiHubChatRepository.findByThreadId(threadId);

        if (existing.isPresent()) {
            AiHubChat found = existing.get();

            if (found.getUserId() == userId && workspaceOwnsChat(workspaceId, found)) {
                return found;
            }

            throw new ConflictException("AiHubChat %s already exists".formatted(threadId),
                AiHubChatErrorType.CHAT_ALREADY_EXISTS);
        }

        LocalDateTime now = LocalDateTime.now(clock);

        AiHubChat aiHubChat = new AiHubChat(userId);

        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setEnvironment(Environment.values()[environment]);
        aiHubChat.setCreatedAt(now);
        aiHubChat.setUpdatedAt(now);
        aiHubChat.setWorkspaceId(workspaceId);

        try {
            return aiHubChatRepository.save(aiHubChat);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("AiHubChat %s already exists".formatted(threadId), exception,
                AiHubChatErrorType.CHAT_ALREADY_EXISTS);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubChat> list(long workspaceId, long userId, int environment, AiHubChatStatus aiHubChatStatus) {
        return aiHubChatRepository.findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
            workspaceId, userId, environment, aiHubChatStatus.ordinal(), LIST_LIMIT);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubChatMessage> loadMessages(long chatId, long workspaceId) {
        AiHubChat aiHubChat = load(chatId, workspaceId);

        List<SessionEvent> allEvents = withDisplayOnlyToolResults(
            aiHubSessionMemory.sessionService()
                .getEvents(aiHubChat.getThreadId(), EventFilter.all()));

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
    public AiHubChat patch(long chatId, long workspaceId, AiHubChatPatch aiHubChatPatch) {
        AiHubChat aiHubChat = load(chatId, workspaceId);

        if (aiHubChatPatch.title() != null) {
            aiHubChat.setTitle(aiHubChatPatch.title());
            aiHubChat.setAutoTitled(false);
        }

        if (aiHubChatPatch.lastPreview() != null) {
            aiHubChat.setLastPreview(aiHubChatPatch.lastPreview());
        }

        if (aiHubChatPatch.status() != null) {
            aiHubChat.setStatus(aiHubChatPatch.status());
        }

        aiHubChat.setUpdatedAt(LocalDateTime.now(clock));

        return aiHubChatRepository.save(aiHubChat);
    }

    @Override
    public OptionalInt truncateMessages(
        long chatId, long workspaceId, String messageId, boolean keepMessage) {

        AiHubChat aiHubChat = load(chatId, workspaceId);

        String threadId = aiHubChat.getThreadId();

        if (inFlightAiHubRunRegistry.isInFlight(threadId)) {
            throw new ConflictException(TURN_IN_FLIGHT_MESSAGE, AiHubChatErrorType.TURN_IN_FLIGHT);
        }

        long eventVersion = aiHubSessionMemory.sessionRepository()
            .getEventVersion(threadId);

        List<SessionEvent> activeEvents = aiHubSessionMemory.sessionService()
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
            SessionService sessionService = aiHubSessionMemory.sessionService();

            List<SessionEvent> allEvents = sessionService.getEvents(threadId, EventFilter.all());

            if (containsEvent(allEvents, messageId)) {
                throw new ConflictException("The message was already removed from this chat; reload the chat",
                    AiHubChatErrorType.MESSAGE_ALREADY_REMOVED);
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

        boolean truncated = aiHubSessionMemory.sessionRepository()
            .applyCompaction(threadId, new CompactionPlan(truncatedEventIds, List.of()), eventVersion);

        if (!truncated) {
            throw new ConflictException("The conversation changed while truncating; retry",
                AiHubChatErrorType.CONVERSATION_CHANGED);
        }

        supersedePendingApprovalsOfDroppedToolCalls(
            aiHubChat, activeEvents.subList(0, cutoffEventIndex), activeEvents.get(messageEventIndex)
                .getTimestamp());

        aiHubChat.setUpdatedAt(LocalDateTime.now(clock));
        aiHubChatRepository.save(aiHubChat);

        return OptionalInt.of(activeEvents.size() - cutoffEventIndex);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean containsActiveToolCall(
        String threadId, @Nullable String toolCallId, String toolName, String arguments) {

        return containsToolCall(
            aiHubSessionMemory.sessionService()
                .getEvents(threadId, EventFilter.active()),
            toolCallId, toolName, arguments);
    }

    private void supersedePendingApprovalsOfDroppedToolCalls(
        AiHubChat aiHubChat, List<SessionEvent> keptEvents, Instant droppedTurnStart) {

        for (AiHubToolApproval aiHubToolApproval : aiHubToolApprovalService
            .list(Objects.requireNonNull(aiHubChat.getId()))) {
            if (aiHubToolApproval.getStatus() == AiHubToolApproval.Status.PENDING
                && (isIdlessApprovalCreatedSince(aiHubToolApproval, droppedTurnStart) || !containsToolCall(
                    keptEvents, aiHubToolApproval.getToolCallId(), aiHubToolApproval.getToolName(),
                    aiHubToolApproval.getArguments()))) {

                aiHubToolApproval.setStatus(AiHubToolApproval.Status.SUPERSEDED);

                aiHubToolApprovalService.save(aiHubToolApproval);
            }
        }
    }

    private static boolean isIdlessApprovalCreatedSince(AiHubToolApproval aiHubToolApproval, Instant since) {
        Instant createdDate = aiHubToolApproval.getCreatedDate();

        return aiHubToolApproval.getToolCallId() == null && createdDate != null && !createdDate.isBefore(since);
    }

    private void supersedePendingApprovalsWithoutToolCall(AiHubChat aiHubChat) {
        for (AiHubToolApproval aiHubToolApproval : aiHubToolApprovalService
            .list(Objects.requireNonNull(aiHubChat.getId()))) {
            if (aiHubToolApproval.getStatus() == AiHubToolApproval.Status.PENDING
                && aiHubToolApproval.getToolCallId() == null) {
                aiHubToolApproval.setStatus(AiHubToolApproval.Status.SUPERSEDED);

                aiHubToolApprovalService.save(aiHubToolApproval);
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

        AiHubChat aiHubChat = load(chatId, workspaceId);

        boolean cancelled = inFlightAiHubRunRegistry.cancel(aiHubChat.getThreadId(), runId);

        if (cancelled) {
            supersedePendingApprovalsWithoutToolCall(aiHubChat);
        }

        return cancelled;
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_CHAT_DELETED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "chatId", value = "#chatId"),
        @AuditData(key = "workspaceId", value = "#workspaceId")
    })
    public void delete(long chatId, long workspaceId) {
        AiHubChat aiHubChat = load(chatId, workspaceId);

        aiHubChatRepository.delete(aiHubChat);

        scheduleChatMemoryDeleteAfterCommit(aiHubChat.getThreadId());
    }

    private void scheduleChatMemoryDeleteAfterCommit(String threadId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                deleteSessionMessages(threadId);
            }
        });
    }

    private void deleteSessionMessages(String threadId) {
        try {
            aiHubSessionMemory.sessionService()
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
        return aiHubChatRepository.findByThreadId(threadId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiHubChat> findByThreadIdAndUserId(String threadId, long userId) {
        return aiHubChatRepository.findByThreadIdAndUserId(threadId, userId);
    }

    @Override
    @Transactional(readOnly = true)
    public AiHubChat getChat(long chatId, long workspaceId) {
        return load(chatId, workspaceId);
    }

    private static boolean workspaceOwnsChat(long workspaceId, AiHubChat aiHubChat) {
        return Objects.equals(aiHubChat.getWorkspaceId(), workspaceId);
    }

    private AiHubChat load(long chatId, long workspaceId) {
        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow(() -> new NotFoundException("AiHubChat not found", AiHubChatErrorType.CHAT_NOT_FOUND));

        if (!workspaceOwnsChat(workspaceId, aiHubChat)) {
            throw new NotFoundException("AiHubChat not found", AiHubChatErrorType.CHAT_NOT_FOUND);
        }

        return aiHubChat;
    }
}
