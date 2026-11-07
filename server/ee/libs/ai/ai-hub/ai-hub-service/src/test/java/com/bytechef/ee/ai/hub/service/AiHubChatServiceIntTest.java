/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubContinuationStarter;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.event.AiHubChatDeletedEvent;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubChatServiceIntTest {

    private static final LocalDateTime INITIAL_UPDATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final long OTHER_USER_ID = 11L;
    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final String THREAD_ID = "thread-abc";
    private static final long USER_ID = 10L;
    private static final long WORKSPACE_ID = 1L;

    @Autowired
    private AiHubToolApprovalRepository approvalRepository;

    @Autowired
    private AiHubChatRepository chatRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubToolApprovalServiceImpl approvalService;
    private AiHubChatServiceImpl chatService;
    private ApplicationEventPublisher eventPublisher;
    private InFlightAiHubRunRegistry inFlightRunRegistry;
    private AiHubSessionMemory sessionMemory;
    private WebhookResumeRegistry webhookResumeRegistry;

    @BeforeEach
    public void beforeEach() {
        approvalService = new AiHubToolApprovalServiceImpl(approvalRepository);
        inFlightRunRegistry = new InFlightAiHubRunRegistry();
        sessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
            .build(), null);
        webhookResumeRegistry = new WebhookResumeRegistry(
            new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME));

        eventPublisher = mock(ApplicationEventPublisher.class);

        chatService = new AiHubChatServiceImpl(
            chatRepository, approvalService, sessionMemory, inFlightRunRegistry, transactionManager,
            webhookResumeRegistry, eventPublisher);
    }

    @AfterEach
    public void afterEach() {
        approvalRepository.deleteAll();
        chatRepository.deleteAll();
    }

    @Test
    public void testCreateInsertsNewChat() {
        AiHubChat result = chatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID);

        assertThat(result.getId()).isNotNull();

        AiHubChat persisted = chatRepository.findById(result.getId())
            .orElseThrow();

        assertThat(persisted.getUserId()).isEqualTo(USER_ID);
        assertThat(persisted.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(persisted.getThreadId()).isEqualTo(THREAD_ID);
        assertThat(persisted.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testCreateIsIdempotent() {
        AiHubChat existingChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        AiHubChat result = chatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID);

        assertThat(result.getId()).isEqualTo(existingChat.getId());
        assertThat(chatRepository.count()).isEqualTo(1);
    }

    @Test
    public void testCreateThrowsConflictWhenThreadIdBoundToDifferentWorkspace() {
        saveChat(OTHER_WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        assertThatThrownBy(() -> chatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining(THREAD_ID);

        assertThat(chatRepository.count()).isEqualTo(1);
    }

    @Test
    public void testCreateThrowsConflictWhenThreadIdOwnedByDifferentUser() {
        saveChat(WORKSPACE_ID, 999L, THREAD_ID, AiHubChatStatus.ACTIVE);

        assertThatThrownBy(() -> chatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining(THREAD_ID);

        assertThat(chatRepository.count()).isEqualTo(1);
    }

    @Test
    public void testListReturnsFilteredByStatus() {
        saveChat(WORKSPACE_ID, USER_ID, "t-1", AiHubChatStatus.ACTIVE);
        saveChat(WORKSPACE_ID, USER_ID, "t-2", AiHubChatStatus.ACTIVE);
        saveChat(WORKSPACE_ID, USER_ID, "t-3", AiHubChatStatus.ARCHIVED);

        List<AiHubChat> result = chatService.list(WORKSPACE_ID, USER_ID, 0, AiHubChatStatus.ACTIVE);

        assertThat(result).hasSize(2);
        assertThat(result).allSatisfy(chat -> assertThat(chat.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE));
    }

    @Test
    public void testLoadMessagesThrowsNotFoundOnWorkspaceMismatch() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        assertThatThrownBy(() -> chatService.loadMessages(chat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class)
            .hasMessageContaining("AiHubChat not found");
    }

    @Test
    public void testLoadMessagesQueriesChatMemory() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-1", new UserMessage("Hello"), Instant.parse("2026-04-23T10:00:00Z"));

        List<AiHubChatMessage> messages = chatService.loadMessages(chat.getId(), WORKSPACE_ID);

        assertThat(messages).hasSize(1);

        AiHubChatMessage message = messages.getFirst();

        assertThat(message.id()).isEqualTo("event-1");
        assertThat(message.role()).isEqualTo("USER");
        assertThat(message.content()).isEqualTo("Hello");
    }

    @Test
    public void testLoadMessagesKeepsTheLatestMessagesInConversationOrderWhenTheChatExceedsTheLimit() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        Instant start = Instant.parse("2026-04-23T10:00:00Z");

        for (int index = 0; index < 502; index++) {
            String text = "message " + index;
            Message message = index % 2 == 0 ? new UserMessage(text) : new AssistantMessage(text);

            appendEvent(THREAD_ID, "event-" + index, message, start.plusSeconds(index));
        }

        List<AiHubChatMessage> messages = chatService.loadMessages(chat.getId(), WORKSPACE_ID);

        assertThat(messages).hasSize(500);
        assertThat(messages.getFirst()
            .content()).isEqualTo("message 2");
        assertThat(messages.getLast()
            .content()).isEqualTo("message 501");
        assertThat(messages).extracting(AiHubChatMessage::timestamp)
            .isSorted();
    }

    @Test
    public void testPatchAppliesNonNullFieldsOnly() {
        AiHubChat chat = buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        chat.setTitle("Old title");

        AiHubChat savedChat = chatRepository.save(chat);

        chatService.patch(savedChat.getId(), WORKSPACE_ID, new AiHubChatPatch("New title", null, null));

        AiHubChat persisted = chatRepository.findById(savedChat.getId())
            .orElseThrow();

        assertThat(persisted.getTitle()).isEqualTo("New title");
        assertThat(persisted.isAutoTitled()).isFalse();
        assertThat(persisted.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testPatchUpdatesThePreviewWithoutTouchingTheTitle() {
        AiHubChat chat = buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        chat.setTitle("Kept title");
        chat.setAutoTitled(true);

        AiHubChat savedChat = chatRepository.save(chat);

        chatService.patch(savedChat.getId(), WORKSPACE_ID, new AiHubChatPatch(null, "Latest preview", null));

        AiHubChat persisted = chatRepository.findById(savedChat.getId())
            .orElseThrow();

        assertThat(persisted.getTitle()).isEqualTo("Kept title");
        assertThat(persisted.isAutoTitled()).isTrue();
        assertThat(persisted.getLastPreview()).isEqualTo("Latest preview");
        assertThat(persisted.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testPatchWithNoFieldsCannotBeBuilt() {
        assertThatThrownBy(() -> new AiHubChatPatch(null, null, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("at least one");
    }

    @Test
    public void testPatchStatusToDeletedIsRejectedBeforeWriting() {
        AiHubChat savedChat = chatRepository.save(buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE));

        assertThatThrownBy(
            () -> chatService.patch(
                savedChat.getId(), WORKSPACE_ID, new AiHubChatPatch(null, null, AiHubChatStatus.DELETED)))
                    .isInstanceOf(IllegalArgumentException.class);

        AiHubChat persisted = chatRepository.findById(savedChat.getId())
            .orElseThrow();

        assertThat(persisted.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testAChatInDeletedStatusCannotBeReadOrWritten() {
        AiHubChat savedChat = chatRepository.save(
            buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.DELETED));

        long chatId = savedChat.getId();

        assertThatThrownBy(() -> chatService.getChat(chatId, WORKSPACE_ID)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> chatService.loadMessages(chatId, WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> truncateInTransaction(chatId, "event-1", true))
            .isInstanceOf(NotFoundException.class);
        assertThat(chatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).isEmpty();

        AiHubChat persisted = chatRepository.findById(chatId)
            .orElseThrow();

        assertThat(persisted.getUpdatedAt()).isEqualTo(INITIAL_UPDATED_AT);
    }

    @Test
    public void testAChatInDeletedStatusCanStillBeHardDeleted() {
        AiHubChat savedChat = chatRepository.save(
            buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.DELETED));

        deleteInTransaction(chatService, savedChat.getId());

        assertThat(chatRepository.findById(savedChat.getId())).isEmpty();
    }

    @Test
    public void testListingActiveExcludesDeletedChatsAndListingDeletedReturnsNothing() {
        AiHubChat activeChat = chatRepository.save(buildChat(WORKSPACE_ID, USER_ID, "t-1", AiHubChatStatus.ACTIVE));

        chatRepository.save(buildChat(WORKSPACE_ID, USER_ID, "t-2", AiHubChatStatus.DELETED));

        assertThat(chatService.list(WORKSPACE_ID, USER_ID, 0, AiHubChatStatus.ACTIVE)).extracting(AiHubChat::getId)
            .containsExactly(activeChat.getId());
        assertThat(chatService.list(WORKSPACE_ID, USER_ID, 0, AiHubChatStatus.DELETED)).isEmpty();
    }

    @Test
    public void testPatchThrowsNotFoundOnWorkspaceMismatch() {
        AiHubChat chat = buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        chat.setTitle("Old title");

        AiHubChat savedChat = chatRepository.save(chat);

        assertThatThrownBy(
            () -> chatService.patch(
                savedChat.getId(), OTHER_WORKSPACE_ID, new AiHubChatPatch("New title", null, null)))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("AiHubChat not found");

        assertThat(chatRepository.findById(savedChat.getId())
            .orElseThrow()
            .getTitle()).isEqualTo("Old title");
    }

    @Test
    public void testGetChatThrowsNotFoundOnWorkspaceMismatch() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        assertThatThrownBy(() -> chatService.getChat(chat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    public void testDeleteCascadesToChatMemoryAndRemovesRow() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        deleteInTransaction(chatService, chat.getId());

        assertThat(chatRepository.findById(chat.getId())).isEmpty();
        assertThat(sessionMemory.sessionService()
            .findById(THREAD_ID)).isNull();
    }

    @Test
    public void testDeletePublishesTheDeletedThreadSoItsToolSearchSessionIsCleared() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        deleteInTransaction(chatService, chat.getId());

        verify(eventPublisher).publishEvent(new AiHubChatDeletedEvent(chat.getId(), THREAD_ID));
    }

    @Test
    public void testDeleteRemovesTheChatsToolApprovals() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);
        AiHubChat otherChat = saveChat(WORKSPACE_ID, USER_ID, "thread-other", AiHubChatStatus.ACTIVE);

        saveApproval(chat.getId(), AiHubToolApproval.Status.PENDING, null);

        AiHubToolApproval otherChatApproval = saveApproval(otherChat.getId(), AiHubToolApproval.Status.PENDING, null);

        deleteInTransaction(chatService, chat.getId());

        assertThat(approvalService.list(chat.getId())).isEmpty();
        assertThat(approvalService.list(otherChat.getId())).extracting(AiHubToolApproval::getId)
            .containsExactly(otherChatApproval.getId());
    }

    @Test
    public void testDeletingAChatNeverStartsItsQueuedApprovalContinuation() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        AiHubSpringAIAgent askAgent = mock(AiHubSpringAIAgent.class);

        when(askAgent.getMode()).thenReturn(Mode.ASK);

        AiHubContinuationStarter continuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightRunRegistry, new JsonMapper()), inFlightRunRegistry,
            new AiHubAgents(List.of(askAgent)), chatService);

        InFlightAiHubRunRegistry.InFlightRun runningTurn = inFlightRunRegistry.tryStart(THREAD_ID, "run-running")
            .orElseThrow();

        AiHubToolApproval approval = new AiHubToolApproval();

        approval.setMode("ASK");
        approval.setRequestedByUserId(USER_ID);

        assertThat(continuationStarter.startContinuation(approval, chat, WORKSPACE_ID, "[tool-approval #5]"))
            .isEmpty();

        deleteInTransaction(chatService, chat.getId());

        runningTurn.complete();

        verify(askAgent, never()).runAgent(any(), any());
        assertThat(inFlightRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    @Test
    public void testARolledBackDeleteLeavesTheChatsThreadUsable() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            chatService.delete(chat.getId(), WORKSPACE_ID);

            assertThat(inFlightRunRegistry.tryStart(THREAD_ID, "run-during-delete")).isEmpty();

            transactionStatus.setRollbackOnly();
        });

        assertThat(chatRepository.findById(chat.getId())).isPresent();
        assertThat(inFlightRunRegistry.tryStart(THREAD_ID, "run-after-rollback")).isPresent();
    }

    @Test
    public void testACommittedDeleteKeepsTheChatsThreadRetired() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> chatService.delete(chat.getId(), WORKSPACE_ID));

        assertThat(inFlightRunRegistry.tryStart(THREAD_ID, "run-after-commit")).isEmpty();
    }

    @Test
    public void testDeleteClearsTheChatsPendingWorkflowQuestion() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);
        AiHubChat otherChat = saveChat(WORKSPACE_ID, USER_ID, "thread-other", AiHubChatStatus.ACTIVE);

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");
        webhookResumeRegistry.register(otherChat.getThreadId(), "https://example.com/other");

        deleteInTransaction(chatService, chat.getId());

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isNull();
        assertThat(webhookResumeRegistry.consume(otherChat.getThreadId())).isEqualTo("https://example.com/other");
    }

    @Test
    public void testARolledBackDeleteKeepsTheChatsPendingWorkflowQuestion() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            chatService.delete(chat.getId(), WORKSPACE_ID);

            transactionStatus.setRollbackOnly();
        });

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isEqualTo("https://example.com/resume");
    }

    @Test
    public void testACommittedDeleteClearsTheChatsPendingWorkflowQuestion() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            chatService.delete(chat.getId(), WORKSPACE_ID);

            assertThat(webhookResumeRegistry.consume(THREAD_ID)).isEqualTo("https://example.com/resume");

            webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");
        });

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isNull();
    }

    @Test
    public void testDeleteThrowsNotFoundOnWorkspaceMismatch() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        assertThatThrownBy(() -> chatService.delete(chat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class)
            .hasMessageContaining("AiHubChat not found");

        assertThat(chatRepository.findById(chat.getId())).isPresent();
        assertThat(sessionMemory.sessionService()
            .findById(THREAD_ID)).isNotNull();
    }

    @Test
    public void testDeletingAChatPurgesItsSession() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            chatService.delete(chat.getId(), WORKSPACE_ID);

            assertThat(sessionMemory.sessionService()
                .findById(THREAD_ID)).isNotNull();
        });

        assertThat(chatRepository.findById(chat.getId())).isEmpty();
        assertThat(sessionMemory.sessionService()
            .findById(THREAD_ID)).isNull();
    }

    @Test
    public void testDeleteSucceedsWhenTheSessionPurgeFails() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        SessionRepository failingSessionRepository = mock(SessionRepository.class);

        doThrow(new IllegalStateException("session store unavailable")).when(failingSessionRepository)
            .delete(THREAD_ID);

        AiHubChatServiceImpl failingPurgeChatService = new AiHubChatServiceImpl(
            chatRepository, approvalService,
            new AiHubSessionMemory(failingSessionRepository, null), inFlightRunRegistry, transactionManager,
            webhookResumeRegistry, eventPublisher);

        deleteInTransaction(failingPurgeChatService, chat.getId());

        assertThat(chatRepository.findById(chat.getId())).isEmpty();
    }

    private OptionalInt truncateInTransaction(long chatId, String messageId, boolean keepMessage) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        OptionalInt truncated = transactionTemplate.execute(
            transactionStatus -> chatService.truncateMessages(chatId, WORKSPACE_ID, messageId, keepMessage));

        return Objects.requireNonNull(truncated);
    }

    private void deleteInTransaction(AiHubChatServiceImpl aiHubChatService, long chatId) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(
            transactionStatus -> aiHubChatService.delete(chatId, WORKSPACE_ID));
    }

    @Test
    public void testTruncateMessagesDropsTheMessageAndEverythingAfterIt() {
        long chatId = givenActiveEvents();

        OptionalInt deleted = truncateInTransaction(chatId, "event-200", false);

        assertThat(deleted).hasValue(2);
        assertThat(archivedEventIds()).containsExactlyInAnyOrder("event-200", "event-300");
        assertThat(activeEventIds()).containsExactly("event-100");
        assertThat(getUpdatedAt(chatId)).isAfter(INITIAL_UPDATED_AT);
    }

    @Test
    public void testTruncateMessagesKeepingTheMessageDropsOnlyWhatFollowsIt() {
        long chatId = givenActiveEvents();

        OptionalInt deleted = truncateInTransaction(chatId, "event-100", true);

        assertThat(deleted).hasValue(2);
        assertThat(archivedEventIds()).containsExactlyInAnyOrder("event-200", "event-300");
        assertThat(activeEventIds()).containsExactly("event-100");
        assertThat(getUpdatedAt(chatId)).isAfter(INITIAL_UPDATED_AT);
    }

    @Test
    public void testTruncateMessagesClearsThePendingWorkflowQuestionOfTheDroppedExchange() {
        long chatId = givenActiveEvents();

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");

        truncateInTransaction(chatId, "event-100", true);

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isNull();
    }

    @Test
    public void testTruncateMessagesThatDropsNothingKeepsThePendingWorkflowQuestion() {
        long chatId = givenActiveEvents();

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");

        truncateInTransaction(chatId, "event-300", true);

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isEqualTo("https://example.com/resume");
    }

    @Test
    public void testARolledBackTruncationKeepsThePendingWorkflowQuestion() {
        long chatId = givenActiveEvents();

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            truncateInTransaction(chatId, "event-100", true);

            transactionStatus.setRollbackOnly();
        });

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isEqualTo("https://example.com/resume");
    }

    @Test
    public void testTruncateMessagesKeepingTheLastMessageDropsNothing() {
        long chatId = givenActiveEvents();
        long eventVersion = getEventVersion();

        OptionalInt deleted = truncateInTransaction(chatId, "event-300", true);

        assertThat(deleted).hasValue(0);
        assertThat(getEventVersion()).isEqualTo(eventVersion);
        assertThat(archivedEventIds()).isEmpty();
        assertThat(getUpdatedAt(chatId)).isEqualTo(INITIAL_UPDATED_AT);
    }

    @Test
    public void testTruncateMessagesIsEmptyForAMessageTheChatDoesNotHold() {
        long chatId = givenActiveEvents();
        long eventVersion = getEventVersion();

        OptionalInt deleted = truncateInTransaction(chatId, "event-unknown", false);

        assertThat(deleted).isEmpty();
        assertThat(getEventVersion()).isEqualTo(eventVersion);
        assertThat(archivedEventIds()).isEmpty();
        assertThat(getUpdatedAt(chatId)).isEqualTo(INITIAL_UPDATED_AT);
    }

    @Test
    public void testTruncateMessagesRefusesWhileATurnRunsBeforeDroppingAnything() {
        long chatId = givenActiveEvents();
        long eventVersion = getEventVersion();

        inFlightRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        assertThatThrownBy(() -> truncateInTransaction(chatId, "event-200", false))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("A turn is already running");

        assertThat(getEventVersion()).isEqualTo(eventVersion);
        assertThat(archivedEventIds()).isEmpty();
        assertThat(getUpdatedAt(chatId)).isEqualTo(INITIAL_UPDATED_AT);
    }

    @Test
    public void testTruncateMessagesAfterAStopIsRefusedUntilTheStoppedRunEnds() {
        long chatId = givenActiveEvents();

        InFlightAiHubRunRegistry.InFlightRun run = inFlightRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        inFlightRunRegistry.cancel(THREAD_ID, "run-1");

        assertThatThrownBy(() -> truncateInTransaction(chatId, "event-300", true))
            .isInstanceOf(ConflictException.class);

        run.complete();

        assertThat(truncateInTransaction(chatId, "event-300", true)).hasValue(0);
    }

    @Test
    public void testCancelAiHubRunCancelsTheOwnersRunThroughTheRegistry() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        assertThat(chatService.cancelAiHubRun(chat.getId(), WORKSPACE_ID, "run-1")).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    @Test
    public void testCancelAiHubRunSupersedesThePendingApprovalsWhoseCallWasNeverRecorded() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        inFlightRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        AiHubToolApproval idlessPendingApproval = saveApproval(chat.getId(), AiHubToolApproval.Status.PENDING, null);
        AiHubToolApproval recordedPendingApproval = saveApproval(
            chat.getId(), AiHubToolApproval.Status.PENDING, "call-1");
        AiHubToolApproval idlessApprovedApproval = saveApproval(
            chat.getId(), AiHubToolApproval.Status.APPROVED, null);

        chatService.cancelAiHubRun(chat.getId(), WORKSPACE_ID, "run-1");

        AiHubToolApproval persistedIdlessPendingApproval = approvalService.get(idlessPendingApproval.getId());
        AiHubToolApproval persistedRecordedPendingApproval = approvalService.get(recordedPendingApproval.getId());
        AiHubToolApproval persistedIdlessApprovedApproval = approvalService.get(idlessApprovedApproval.getId());

        assertThat(persistedIdlessPendingApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
        assertThat(persistedRecordedPendingApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persistedRecordedPendingApproval.getVersion()).isEqualTo(recordedPendingApproval.getVersion());
        assertThat(persistedIdlessApprovedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(persistedIdlessApprovedApproval.getVersion()).isEqualTo(idlessApprovedApproval.getVersion());
    }

    @Test
    public void testCancelAiHubRunWithNoLiveRunLeavesApprovalsAlone() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);
        AiHubToolApproval idlessPendingApproval = saveApproval(chat.getId(), AiHubToolApproval.Status.PENDING, null);

        assertThat(chatService.cancelAiHubRun(chat.getId(), WORKSPACE_ID, "run-1")).isFalse();

        AiHubToolApproval persistedApproval = approvalService.get(idlessPendingApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persistedApproval.getVersion()).isEqualTo(idlessPendingApproval.getVersion());
    }

    @Test
    public void testCancelAiHubRunRefusesAChatInAnotherWorkspace() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        assertThatThrownBy(() -> chatService.cancelAiHubRun(chat.getId(), OTHER_WORKSPACE_ID, "run-1"))
            .isInstanceOf(NotFoundException.class);

        assertThat(run.isTerminated()).isFalse();
        assertThat(inFlightRunRegistry.isInFlight(THREAD_ID)).isTrue();
    }

    @Test
    public void testCreateWorkflowChatStampsTheKindAndTheBinding() {
        AiHubChat result = chatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", "Acme - Support");

        AiHubChat persisted = chatRepository.findById(result.getId())
            .orElseThrow();

        assertThat(persisted.getKind()).isEqualTo(AiHubChatKind.WORKFLOW_CHAT);
        assertThat(persisted.getWorkflowExecutionId()).isEqualTo("exec-1");
        assertThat(persisted.getTitle()).isEqualTo("Acme - Support");
        assertThat(persisted.getThreadId()).isNotBlank();
        assertThat(persisted.getUserId()).isEqualTo(USER_ID);
        assertThat(persisted.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(persisted.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testCreateWorkflowChatAlwaysInsertsANewThread() {
        AiHubChat first = chatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", null);
        AiHubChat second = chatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", " ");

        assertThat(first.getId()).isNotEqualTo(second.getId());
        assertThat(first.getThreadId()).isNotEqualTo(second.getThreadId());
        assertThat(first.getTitle()).isNull();
        assertThat(second.getTitle()).isNull();
    }

    @Test
    public void testCancelWorkflowChatTurnCancelsTheChatsLiveRun() {
        AiHubChat chat = chatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", null);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightRunRegistry.tryStart(chat.getThreadId(), "run-1")
            .orElseThrow();

        assertThat(chatService.cancelWorkflowChatTurn(chat.getId(), WORKSPACE_ID)).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    @Test
    public void testCancelWorkflowChatTurnRefusesAChatInAnotherWorkspace() {
        AiHubChat chat = chatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", null);

        assertThatThrownBy(() -> chatService.cancelWorkflowChatTurn(chat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    public void testBulkArchiveArchivesOnlyTheUsersActiveWorkflowChatsInTheWorkspaceAndEnvironment() {
        AiHubChat first = saveWorkflowChat(WORKSPACE_ID, USER_ID, "thread-1", AiHubChatStatus.ACTIVE, 0);
        AiHubChat second = saveWorkflowChat(WORKSPACE_ID, USER_ID, "thread-2", AiHubChatStatus.ACTIVE, 0);
        AiHubChat standard = saveChat(WORKSPACE_ID, USER_ID, "thread-3", AiHubChatStatus.ACTIVE);
        AiHubChat foreign = saveWorkflowChat(WORKSPACE_ID, OTHER_USER_ID, "thread-4", AiHubChatStatus.ACTIVE, 0);
        AiHubChat otherWorkspace = saveWorkflowChat(
            OTHER_WORKSPACE_ID, USER_ID, "thread-5", AiHubChatStatus.ACTIVE, 0);
        AiHubChat otherEnvironment = saveWorkflowChat(WORKSPACE_ID, USER_ID, "thread-6", AiHubChatStatus.ACTIVE, 1);
        AiHubChat deleted = saveWorkflowChat(WORKSPACE_ID, USER_ID, "thread-7", AiHubChatStatus.DELETED, 0);

        assertThat(chatService.bulkArchiveWorkflowChatAiHubChats(WORKSPACE_ID, USER_ID, 0)).isEqualTo(2);

        assertThat(getStatus(first)).isEqualTo(AiHubChatStatus.ARCHIVED);
        assertThat(getStatus(second)).isEqualTo(AiHubChatStatus.ARCHIVED);
        assertThat(getStatus(standard)).isEqualTo(AiHubChatStatus.ACTIVE);
        assertThat(getStatus(foreign)).isEqualTo(AiHubChatStatus.ACTIVE);
        assertThat(getStatus(otherWorkspace)).isEqualTo(AiHubChatStatus.ACTIVE);
        assertThat(getStatus(otherEnvironment)).isEqualTo(AiHubChatStatus.ACTIVE);
        assertThat(getStatus(deleted)).isEqualTo(AiHubChatStatus.DELETED);
    }

    @Test
    public void testBulkArchiveWithNothingActiveReturnsZero() {
        saveWorkflowChat(WORKSPACE_ID, USER_ID, "thread-1", AiHubChatStatus.ARCHIVED, 0);

        assertThat(chatService.bulkArchiveWorkflowChatAiHubChats(WORKSPACE_ID, USER_ID, 0)).isZero();
    }

    private long givenActiveEvents() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", new UserMessage("one"), Instant.ofEpochMilli(100));
        appendEvent(THREAD_ID, "event-200", new AssistantMessage("two"), Instant.ofEpochMilli(200));
        appendEvent(THREAD_ID, "event-300", new UserMessage("three"), Instant.ofEpochMilli(300));

        return chat.getId();
    }

    private List<String> activeEventIds() {
        return sessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.active())
            .stream()
            .map(SessionEvent::getId)
            .toList();
    }

    private List<String> archivedEventIds() {
        return sessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.all())
            .stream()
            .filter(SessionEvent::isArchived)
            .map(SessionEvent::getId)
            .toList();
    }

    private void appendEvent(String threadId, String eventId, Message message, Instant timestamp) {
        sessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id(eventId)
                .sessionId(threadId)
                .timestamp(timestamp)
                .message(message)
                .build());
    }

    private void createSession(String threadId) {
        sessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(threadId)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());
    }

    private long getEventVersion() {
        return sessionMemory.sessionRepository()
            .getEventVersion(THREAD_ID);
    }

    private LocalDateTime getUpdatedAt(long chatId) {
        AiHubChat chat = chatRepository.findById(chatId)
            .orElseThrow();

        return chat.getUpdatedAt();
    }

    @Test
    public void testDeleteStopsTheChatsInFlightRunAndRemovesItsApprovals() {
        AiHubChat chat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        saveApproval(chat.getId(), AiHubToolApproval.Status.PENDING, null);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        Mono<Void> stopRequested = inFlightRunRegistry.stopRequested(THREAD_ID);

        deleteInTransaction(chatService, chat.getId());

        StepVerifier.create(stopRequested)
            .verifyComplete();

        assertThat(run.isTerminated()).isTrue();
        assertThat(approvalService.list(chat.getId())).isEmpty();
        assertThat(chatRepository.findById(chat.getId())).isEmpty();
    }

    private AiHubToolApproval saveApproval(long chatId, AiHubToolApproval.Status status, @Nullable String toolCallId) {
        AiHubToolApproval approval = new AiHubToolApproval();

        approval.setChatId(chatId);
        approval.setRequestedByUserId(USER_ID);
        approval.setToolName("deleteWorkflow");
        approval.setArguments("{}");
        approval.setStatus(status);
        approval.setToolCallId(toolCallId);
        approval.setMode("BUILD");
        approval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        return approvalRepository.save(approval);
    }

    private AiHubChatStatus getStatus(AiHubChat chat) {
        AiHubChat persisted = chatRepository.findById(chat.getId())
            .orElseThrow();

        return persisted.getStatus();
    }

    private AiHubChat saveWorkflowChat(
        long workspaceId, long userId, String threadId, AiHubChatStatus status, int environment) {

        AiHubChat chat = buildChat(workspaceId, userId, threadId, status);

        chat.setEnvironment(Environment.values()[environment]);
        chat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        chat.setWorkflowExecutionId("exec-1");

        return chatRepository.save(chat);
    }

    private AiHubChat saveChat(long workspaceId, long userId, String threadId, AiHubChatStatus status) {
        return chatRepository.save(buildChat(workspaceId, userId, threadId, status));
    }

    private static AiHubChat buildChat(long workspaceId, long userId, String threadId, AiHubChatStatus status) {
        AiHubChat chat = new AiHubChat();

        chat.setUserId(userId);
        chat.setThreadId(threadId);
        chat.setStatus(status);
        chat.setCreatedAt(INITIAL_UPDATED_AT);
        chat.setUpdatedAt(INITIAL_UPDATED_AT);
        chat.setWorkspaceId(workspaceId);

        return chat;
    }

}
