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
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionAttributes;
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
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubChatServiceIntTest {

    private static final LocalDateTime INITIAL_UPDATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final long OTHER_USER_ID = 11L;
    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final String THREAD_ID = "thread-abc";
    private static final long USER_ID = 10L;
    private static final long WORKSPACE_ID = 1L;

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubToolApprovalServiceImpl aiHubToolApprovalService;
    private AiHubChatServiceImpl aiHubChatService;
    private ApplicationEventPublisher eventPublisher;
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private AiHubSessionMemory aiHubSessionMemory;
    private WebhookResumeRegistry webhookResumeRegistry;

    @BeforeEach
    public void beforeEach() {
        aiHubToolApprovalService = new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository);
        inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        aiHubSessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
            .build(), null);
        webhookResumeRegistry = new WebhookResumeRegistry(
            new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME));

        eventPublisher = mock(ApplicationEventPublisher.class);

        aiHubChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, aiHubToolApprovalService, aiHubSessionMemory, inFlightAiHubRunRegistry,
            transactionManager,
            webhookResumeRegistry, eventPublisher);
    }

    @AfterEach
    public void afterEach() {
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testCreateInsertsNewChat() {
        AiHubChat result = aiHubChatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID);

        assertThat(result.getId()).isNotNull();

        AiHubChat persisted = aiHubChatRepository.findById(result.getId())
            .orElseThrow();

        assertThat(persisted.getUserId()).isEqualTo(USER_ID);
        assertThat(persisted.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(persisted.getThreadId()).isEqualTo(THREAD_ID);
        assertThat(persisted.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testCreateIsIdempotent() {
        AiHubChat existingChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        AiHubChat result = aiHubChatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID);

        assertThat(result.getId()).isEqualTo(existingChat.getId());
        assertThat(aiHubChatRepository.count()).isEqualTo(1);
    }

    @Test
    public void testCreateThrowsConflictWhenThreadIdBoundToDifferentWorkspace() {
        saveChat(OTHER_WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        assertThatThrownBy(() -> aiHubChatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining(THREAD_ID);

        assertThat(aiHubChatRepository.count()).isEqualTo(1);
    }

    @Test
    public void testCreateThrowsConflictWhenThreadIdOwnedByDifferentUser() {
        saveChat(WORKSPACE_ID, 999L, THREAD_ID, AiHubChatStatus.ACTIVE);

        assertThatThrownBy(() -> aiHubChatService.create(WORKSPACE_ID, USER_ID, 0, THREAD_ID))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining(THREAD_ID);

        assertThat(aiHubChatRepository.count()).isEqualTo(1);
    }

    @Test
    public void testListReturnsFilteredByStatus() {
        saveChat(WORKSPACE_ID, USER_ID, "t-1", AiHubChatStatus.ACTIVE);
        saveChat(WORKSPACE_ID, USER_ID, "t-2", AiHubChatStatus.ACTIVE);
        saveChat(WORKSPACE_ID, USER_ID, "t-3", AiHubChatStatus.ARCHIVED);

        List<AiHubChat> result = aiHubChatService.list(WORKSPACE_ID, USER_ID, 0, AiHubChatStatus.ACTIVE);

        assertThat(result).hasSize(2);
        assertThat(result).allSatisfy(aiHubChat -> assertThat(aiHubChat.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE));
    }

    @Test
    public void testLoadMessagesThrowsNotFoundOnWorkspaceMismatch() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        assertThatThrownBy(() -> aiHubChatService.loadMessages(aiHubChat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class)
            .hasMessageContaining("AiHubChat not found");
    }

    @Test
    public void testLoadMessagesQueriesChatMemory() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-1", new UserMessage("Hello"), Instant.parse("2026-04-23T10:00:00Z"));

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(aiHubChat.getId(), WORKSPACE_ID);

        assertThat(messages).hasSize(1);

        AiHubChatMessage message = messages.getFirst();

        assertThat(message.id()).isEqualTo("event-1");
        assertThat(message.role()).isEqualTo("USER");
        assertThat(message.content()).isEqualTo("Hello");
    }

    @Test
    public void testLoadMessagesReturnsTheResourcesStoredWithAUserMessage() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id("event-1")
                .sessionId(THREAD_ID)
                .timestamp(Instant.parse("2026-04-23T10:00:00Z"))
                .message(new UserMessage("Rename this"))
                .metadata(
                    AiHubSessionMemory.REFERENCED_RESOURCES_METADATA_KEY,
                    List.of(Map.of("id", "wf-1", "kind", "workflow", "name", "Lead Scoring")))
                .build());

        appendEvent(THREAD_ID, "event-2", new AssistantMessage("Done"), Instant.parse("2026-04-23T10:00:01Z"));

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(aiHubChat.getId(), WORKSPACE_ID);

        assertThat(messages.getFirst()
            .referencedResourcesJson()).contains("\"id\":\"wf-1\"", "\"name\":\"Lead Scoring\"");
        assertThat(messages.getLast()
            .referencedResourcesJson()).isNull();
    }

    @Test
    public void testLoadMessagesKeepsTheLatestMessagesInConversationOrderWhenTheChatExceedsTheLimit() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        Instant start = Instant.parse("2026-04-23T10:00:00Z");

        for (int index = 0; index < 502; index++) {
            String text = "message " + index;
            Message message = index % 2 == 0 ? new UserMessage(text) : new AssistantMessage(text);

            appendEvent(THREAD_ID, "event-" + index, message, start.plusSeconds(index));
        }

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(aiHubChat.getId(), WORKSPACE_ID);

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
        AiHubChat aiHubChat = buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        aiHubChat.setTitle("Old title");

        AiHubChat savedChat = aiHubChatRepository.save(aiHubChat);

        aiHubChatService.patch(savedChat.getId(), WORKSPACE_ID, new AiHubChatPatch("New title", null, null));

        AiHubChat persisted = aiHubChatRepository.findById(savedChat.getId())
            .orElseThrow();

        assertThat(persisted.getTitle()).isEqualTo("New title");
        assertThat(persisted.isAutoTitled()).isFalse();
        assertThat(persisted.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testPatchUpdatesThePreviewWithoutTouchingTheTitle() {
        AiHubChat aiHubChat = buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        aiHubChat.setTitle("Kept title");
        aiHubChat.setAutoTitled(true);

        AiHubChat savedChat = aiHubChatRepository.save(aiHubChat);

        aiHubChatService.patch(savedChat.getId(), WORKSPACE_ID, new AiHubChatPatch(null, "Latest preview", null));

        AiHubChat persisted = aiHubChatRepository.findById(savedChat.getId())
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
        AiHubChat savedChat =
            aiHubChatRepository.save(buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE));

        assertThatThrownBy(
            () -> aiHubChatService.patch(
                savedChat.getId(), WORKSPACE_ID, new AiHubChatPatch(null, null, AiHubChatStatus.DELETED)))
                    .isInstanceOf(IllegalArgumentException.class);

        AiHubChat persisted = aiHubChatRepository.findById(savedChat.getId())
            .orElseThrow();

        assertThat(persisted.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testAChatInDeletedStatusCannotBeReadOrWritten() {
        AiHubChat savedChat = aiHubChatRepository.save(
            buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.DELETED));

        long chatId = savedChat.getId();

        assertThatThrownBy(() -> aiHubChatService.getChat(chatId, WORKSPACE_ID)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> aiHubChatService.loadMessages(chatId, WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> truncateInTransaction(chatId, "event-1", true))
            .isInstanceOf(NotFoundException.class);
        assertThat(aiHubChatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).isEmpty();

        AiHubChat persisted = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(persisted.getUpdatedAt()).isEqualTo(INITIAL_UPDATED_AT);
    }

    @Test
    public void testAChatInDeletedStatusCanStillBeHardDeleted() {
        AiHubChat savedChat = aiHubChatRepository.save(
            buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.DELETED));

        deleteInTransaction(aiHubChatService, savedChat.getId());

        assertThat(aiHubChatRepository.findById(savedChat.getId())).isEmpty();
    }

    @Test
    public void testListingActiveExcludesDeletedChatsAndListingDeletedReturnsNothing() {
        AiHubChat activeChat =
            aiHubChatRepository.save(buildChat(WORKSPACE_ID, USER_ID, "t-1", AiHubChatStatus.ACTIVE));

        aiHubChatRepository.save(buildChat(WORKSPACE_ID, USER_ID, "t-2", AiHubChatStatus.DELETED));

        assertThat(aiHubChatService.list(WORKSPACE_ID, USER_ID, 0, AiHubChatStatus.ACTIVE)).extracting(AiHubChat::getId)
            .containsExactly(activeChat.getId());
        assertThat(aiHubChatService.list(WORKSPACE_ID, USER_ID, 0, AiHubChatStatus.DELETED)).isEmpty();
    }

    @Test
    public void testPatchThrowsNotFoundOnWorkspaceMismatch() {
        AiHubChat aiHubChat = buildChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        aiHubChat.setTitle("Old title");

        AiHubChat savedChat = aiHubChatRepository.save(aiHubChat);

        assertThatThrownBy(
            () -> aiHubChatService.patch(
                savedChat.getId(), OTHER_WORKSPACE_ID, new AiHubChatPatch("New title", null, null)))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("AiHubChat not found");

        assertThat(aiHubChatRepository.findById(savedChat.getId())
            .orElseThrow()
            .getTitle()).isEqualTo("Old title");
    }

    @Test
    public void testGetChatThrowsNotFoundOnWorkspaceMismatch() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        assertThatThrownBy(() -> aiHubChatService.getChat(aiHubChat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    public void testDeleteCascadesToChatMemoryAndRemovesRow() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        deleteInTransaction(aiHubChatService, aiHubChat.getId());

        assertThat(aiHubChatRepository.findById(aiHubChat.getId())).isEmpty();
        assertThat(aiHubSessionMemory.sessionService()
            .findById(THREAD_ID)).isNull();
    }

    @Test
    public void testDeletePublishesTheDeletedThreadSoItsToolSearchSessionIsCleared() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        deleteInTransaction(aiHubChatService, aiHubChat.getId());

        verify(eventPublisher).publishEvent(new AiHubChatDeletedEvent(aiHubChat.getId(), THREAD_ID));
    }

    @Test
    public void testDeleteRemovesTheChatsToolApprovals() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);
        AiHubChat otherChat = saveChat(WORKSPACE_ID, USER_ID, "thread-other", AiHubChatStatus.ACTIVE);

        saveApproval(aiHubChat.getId(), AiHubToolApproval.Status.PENDING, null);

        AiHubToolApproval otherChatApproval = saveApproval(otherChat.getId(), AiHubToolApproval.Status.PENDING, null);

        deleteInTransaction(aiHubChatService, aiHubChat.getId());

        assertThat(aiHubToolApprovalService.list(aiHubChat.getId())).isEmpty();
        assertThat(aiHubToolApprovalService.list(otherChat.getId())).extracting(AiHubToolApproval::getId)
            .containsExactly(otherChatApproval.getId());
    }

    @Test
    public void testDeletingAChatNeverStartsItsQueuedApprovalContinuation() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        AiHubSpringAIAgent askAgent = mock(AiHubSpringAIAgent.class);

        when(askAgent.getMode()).thenReturn(Mode.ASK);

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(askAgent)), aiHubChatService);

        InFlightAiHubRunRegistry.InFlightRun runningTurn = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-running")
            .orElseThrow();

        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setMode("ASK");
        aiHubToolApproval.setRequestedByUserId(USER_ID);

        assertThat(aiHubContinuationStarter.startContinuation(aiHubToolApproval, aiHubChat, WORKSPACE_ID,
            "[tool-approval #5]"))
                .isNotBlank();

        deleteInTransaction(aiHubChatService, aiHubChat.getId());

        runningTurn.complete();

        verify(askAgent, never()).runAgent(any(), any());
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    @Test
    public void testARolledBackDeleteLeavesTheChatsThreadUsable() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            aiHubChatService.delete(aiHubChat.getId(), WORKSPACE_ID);

            assertThat(inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-during-delete")).isEmpty();

            transactionStatus.setRollbackOnly();
        });

        assertThat(aiHubChatRepository.findById(aiHubChat.getId())).isPresent();
        assertThat(inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-after-rollback")).isPresent();
    }

    @Test
    public void testACommittedDeleteKeepsTheChatsThreadRetired() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate
            .executeWithoutResult(transactionStatus -> aiHubChatService.delete(aiHubChat.getId(), WORKSPACE_ID));

        assertThat(inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-after-commit")).isEmpty();
    }

    @Test
    public void testDeleteClearsTheChatsPendingWorkflowQuestion() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);
        AiHubChat otherChat = saveChat(WORKSPACE_ID, USER_ID, "thread-other", AiHubChatStatus.ACTIVE);

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");
        webhookResumeRegistry.register(otherChat.getThreadId(), "https://example.com/other");

        deleteInTransaction(aiHubChatService, aiHubChat.getId());

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isNull();
        assertThat(webhookResumeRegistry.consume(otherChat.getThreadId())).isEqualTo("https://example.com/other");
    }

    @Test
    public void testARolledBackDeleteKeepsTheChatsPendingWorkflowQuestion() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            aiHubChatService.delete(aiHubChat.getId(), WORKSPACE_ID);

            transactionStatus.setRollbackOnly();
        });

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isEqualTo("https://example.com/resume");
    }

    @Test
    public void testACommittedDeleteClearsTheChatsPendingWorkflowQuestion() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            aiHubChatService.delete(aiHubChat.getId(), WORKSPACE_ID);

            assertThat(webhookResumeRegistry.consume(THREAD_ID)).isEqualTo("https://example.com/resume");

            webhookResumeRegistry.register(THREAD_ID, "https://example.com/resume");
        });

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isNull();
    }

    @Test
    public void testDeleteThrowsNotFoundOnWorkspaceMismatch() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        assertThatThrownBy(() -> aiHubChatService.delete(aiHubChat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class)
            .hasMessageContaining("AiHubChat not found");

        assertThat(aiHubChatRepository.findById(aiHubChat.getId())).isPresent();
        assertThat(aiHubSessionMemory.sessionService()
            .findById(THREAD_ID)).isNotNull();
    }

    @Test
    public void testDeletingAChatPurgesItsSession() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            aiHubChatService.delete(aiHubChat.getId(), WORKSPACE_ID);

            assertThat(aiHubSessionMemory.sessionService()
                .findById(THREAD_ID)).isNotNull();
        });

        assertThat(aiHubChatRepository.findById(aiHubChat.getId())).isEmpty();
        assertThat(aiHubSessionMemory.sessionService()
            .findById(THREAD_ID)).isNull();
    }

    @Test
    public void testDeleteSucceedsWhenTheSessionPurgeFails() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        SessionRepository failingSessionRepository = mock(SessionRepository.class);

        doThrow(new IllegalStateException("session store unavailable")).when(failingSessionRepository)
            .delete(THREAD_ID);

        AiHubChatServiceImpl failingPurgeChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, aiHubToolApprovalService,
            new AiHubSessionMemory(failingSessionRepository, null), inFlightAiHubRunRegistry, transactionManager,
            webhookResumeRegistry, eventPublisher);

        deleteInTransaction(failingPurgeChatService, aiHubChat.getId());

        assertThat(aiHubChatRepository.findById(aiHubChat.getId())).isEmpty();
    }

    private OptionalInt truncateInTransaction(long chatId, String messageId, boolean keepMessage) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        OptionalInt truncated = transactionTemplate.execute(
            transactionStatus -> aiHubChatService.truncateMessages(chatId, WORKSPACE_ID, messageId, keepMessage));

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

        inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1")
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

        InFlightAiHubRunRegistry.InFlightRun run = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.cancel(THREAD_ID, "run-1");

        assertThatThrownBy(() -> truncateInTransaction(chatId, "event-300", true))
            .isInstanceOf(ConflictException.class);

        run.complete();

        assertThat(truncateInTransaction(chatId, "event-300", true)).hasValue(0);
    }

    @Test
    public void testCancelAiHubRunCancelsTheOwnersRunThroughTheRegistry() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        assertThat(aiHubChatService.cancelAiHubRun(aiHubChat.getId(), WORKSPACE_ID, "run-1")).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    @Test
    public void testCancelAiHubRunSupersedesThePendingApprovalsWhoseCallWasNeverRecorded() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        AiHubToolApproval idlessPendingApproval =
            saveApproval(aiHubChat.getId(), AiHubToolApproval.Status.PENDING, null);
        AiHubToolApproval recordedPendingApproval = saveApproval(
            aiHubChat.getId(), AiHubToolApproval.Status.PENDING, "call-1");
        AiHubToolApproval idlessApprovedApproval = saveApproval(
            aiHubChat.getId(), AiHubToolApproval.Status.APPROVED, null);

        aiHubChatService.cancelAiHubRun(aiHubChat.getId(), WORKSPACE_ID, "run-1");

        AiHubToolApproval persistedIdlessPendingApproval = aiHubToolApprovalService.get(idlessPendingApproval.getId());
        AiHubToolApproval persistedRecordedPendingApproval =
            aiHubToolApprovalService.get(recordedPendingApproval.getId());
        AiHubToolApproval persistedIdlessApprovedApproval =
            aiHubToolApprovalService.get(idlessApprovedApproval.getId());

        assertThat(persistedIdlessPendingApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
        assertThat(persistedRecordedPendingApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persistedRecordedPendingApproval.getVersion()).isEqualTo(recordedPendingApproval.getVersion());
        assertThat(persistedIdlessApprovedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(persistedIdlessApprovedApproval.getVersion()).isEqualTo(idlessApprovedApproval.getVersion());
    }

    @Test
    public void testCancelAiHubRunWithNoLiveRunLeavesApprovalsAlone() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);
        AiHubToolApproval idlessPendingApproval =
            saveApproval(aiHubChat.getId(), AiHubToolApproval.Status.PENDING, null);

        assertThat(aiHubChatService.cancelAiHubRun(aiHubChat.getId(), WORKSPACE_ID, "run-1")).isFalse();

        AiHubToolApproval persistedApproval = aiHubToolApprovalService.get(idlessPendingApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persistedApproval.getVersion()).isEqualTo(idlessPendingApproval.getVersion());
    }

    @Test
    public void testCancelAiHubRunRefusesAChatInAnotherWorkspace() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        assertThatThrownBy(() -> aiHubChatService.cancelAiHubRun(aiHubChat.getId(), OTHER_WORKSPACE_ID, "run-1"))
            .isInstanceOf(NotFoundException.class);

        assertThat(run.isTerminated()).isFalse();
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isTrue();
    }

    @Test
    public void testCreateWorkflowChatStampsTheKindAndTheBinding() {
        AiHubChat result = aiHubChatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", "Acme - Support");

        AiHubChat persisted = aiHubChatRepository.findById(result.getId())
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
        AiHubChat first = aiHubChatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", null);
        AiHubChat second = aiHubChatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", " ");

        assertThat(first.getId()).isNotEqualTo(second.getId());
        assertThat(first.getThreadId()).isNotEqualTo(second.getThreadId());
        assertThat(first.getTitle()).isNull();
        assertThat(second.getTitle()).isNull();
    }

    @Test
    public void testCancelWorkflowChatTurnCancelsTheChatsLiveRun() {
        AiHubChat aiHubChat = aiHubChatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", null);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightAiHubRunRegistry.tryStart(aiHubChat.getThreadId(), "run-1")
            .orElseThrow();

        assertThat(aiHubChatService.cancelWorkflowChatTurn(aiHubChat.getId(), WORKSPACE_ID)).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    @Test
    public void testCancelWorkflowChatTurnRefusesAChatInAnotherWorkspace() {
        AiHubChat aiHubChat = aiHubChatService.createWorkflowChat(WORKSPACE_ID, USER_ID, 0, "exec-1", null);

        assertThatThrownBy(() -> aiHubChatService.cancelWorkflowChatTurn(aiHubChat.getId(), OTHER_WORKSPACE_ID))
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

        assertThat(aiHubChatService.bulkArchiveWorkflowChatAiHubChats(WORKSPACE_ID, USER_ID, 0)).isEqualTo(2);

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

        assertThat(aiHubChatService.bulkArchiveWorkflowChatAiHubChats(WORKSPACE_ID, USER_ID, 0)).isZero();
    }

    @Test
    public void testAppendToolApprovalNoticeTellsTheAgentThatTheHeldCallWillNotRun() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", toolCallMessage("call-1"), Instant.ofEpochMilli(100));

        AiHubToolApproval aiHubToolApproval =
            saveApproval(aiHubChat.getId(), AiHubToolApproval.Status.EXPIRED, "call-1");

        aiHubChatService.appendToolApprovalNotice(aiHubToolApproval);

        List<SessionEvent> activeEvents = aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.active());

        assertThat(activeEvents).hasSize(2);

        SessionEvent noticeEvent = activeEvents.getLast();

        assertThat(noticeEvent.getMessage()).isInstanceOf(UserMessage.class);
        assertThat(noticeEvent.getMessage()
            .getText()).isEqualTo(
                "[tool-approval #" + aiHubToolApproval.getId()
                    + " expired]\nTool: deleteWorkflow\nNobody decided before the "
                    + "approval expired, so the tool did not run. Request it again only if the user still wants it.");
    }

    @Test
    public void testAppendToolApprovalNoticeSkipsAnApprovalWhoseCallIsNoLongerInTheChat() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", toolCallMessage("call-other"), Instant.ofEpochMilli(100));

        aiHubChatService
            .appendToolApprovalNotice(saveApproval(aiHubChat.getId(), AiHubToolApproval.Status.SUPERSEDED, "call-1"));

        assertThat(activeEventIds()).containsExactly("event-100");
    }

    @Test
    public void testAppendToolApprovalNoticeSkipsADeletedChat() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.DELETED);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", toolCallMessage("call-1"), Instant.ofEpochMilli(100));

        aiHubChatService
            .appendToolApprovalNotice(saveApproval(aiHubChat.getId(), AiHubToolApproval.Status.EXPIRED, "call-1"));

        assertThat(activeEventIds()).containsExactly("event-100");
    }

    private static AssistantMessage toolCallMessage(String toolCallId) {
        return AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall(toolCallId, "function", "deleteWorkflow", "{}")))
            .build();
    }

    private long givenActiveEvents() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", new UserMessage("one"), Instant.ofEpochMilli(100));
        appendEvent(THREAD_ID, "event-200", new AssistantMessage("two"), Instant.ofEpochMilli(200));
        appendEvent(THREAD_ID, "event-300", new UserMessage("three"), Instant.ofEpochMilli(300));

        return aiHubChat.getId();
    }

    private List<String> activeEventIds() {
        return aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.active())
            .stream()
            .map(SessionEvent::getId)
            .toList();
    }

    private List<String> archivedEventIds() {
        List<String> activeEventIds = activeEventIds();

        return aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.all())
            .stream()
            .filter(SessionEvent::hasMessage)
            .map(SessionEvent::getId)
            .filter(eventId -> !activeEventIds.contains(eventId))
            .toList();
    }

    private void appendEvent(String threadId, String eventId, Message message, Instant timestamp) {
        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id(eventId)
                .sessionId(threadId)
                .timestamp(timestamp)
                .message(message)
                .build());
    }

    private void createSession(String threadId) {
        aiHubSessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(threadId)
                .metadata(SessionAttributes.PRINCIPAL_NAME, AiHubSessionMemory.SESSION_USER_ID)
                .build());
    }

    private long getEventVersion() {
        return aiHubSessionMemory.sessionRepository()
            .getEventVersion(THREAD_ID);
    }

    private LocalDateTime getUpdatedAt(long chatId) {
        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        return aiHubChat.getUpdatedAt();
    }

    @Test
    public void testDeleteStopsTheChatsInFlightRunAndRemovesItsApprovals() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, USER_ID, THREAD_ID, AiHubChatStatus.ACTIVE);

        saveApproval(aiHubChat.getId(), AiHubToolApproval.Status.PENDING, null);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        Mono<Void> stopRequested = inFlightAiHubRunRegistry.stopRequested(THREAD_ID);

        deleteInTransaction(aiHubChatService, aiHubChat.getId());

        StepVerifier.create(stopRequested)
            .verifyComplete();

        assertThat(run.isTerminated()).isTrue();
        assertThat(aiHubToolApprovalService.list(aiHubChat.getId())).isEmpty();
        assertThat(aiHubChatRepository.findById(aiHubChat.getId())).isEmpty();
    }

    private AiHubToolApproval saveApproval(long chatId, AiHubToolApproval.Status status, @Nullable String toolCallId) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(chatId);
        aiHubToolApproval.setRequestedByUserId(USER_ID);
        aiHubToolApproval.setToolName("deleteWorkflow");
        aiHubToolApproval.setArguments("{}");
        aiHubToolApproval.setStatus(status);
        aiHubToolApproval.setToolCallId(toolCallId);
        aiHubToolApproval.setMode("BUILD");
        aiHubToolApproval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        return aiHubToolApprovalRepository.save(aiHubToolApproval);
    }

    private AiHubChatStatus getStatus(AiHubChat aiHubChat) {
        AiHubChat persisted = aiHubChatRepository.findById(aiHubChat.getId())
            .orElseThrow();

        return persisted.getStatus();
    }

    private AiHubChat saveWorkflowChat(
        long workspaceId, long userId, String threadId, AiHubChatStatus status, int environment) {

        AiHubChat aiHubChat = buildChat(workspaceId, userId, threadId, status);

        aiHubChat.setEnvironment(Environment.values()[environment]);
        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        aiHubChat.setWorkflowExecutionId("exec-1");

        return aiHubChatRepository.save(aiHubChat);
    }

    private AiHubChat saveChat(long workspaceId, long userId, String threadId, AiHubChatStatus status) {
        return aiHubChatRepository.save(buildChat(workspaceId, userId, threadId, status));
    }

    private static AiHubChat buildChat(long workspaceId, long userId, String threadId, AiHubChatStatus status) {
        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setUserId(userId);
        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(status);
        aiHubChat.setCreatedAt(INITIAL_UPDATED_AT);
        aiHubChat.setUpdatedAt(INITIAL_UPDATED_AT);
        aiHubChat.setWorkspaceId(workspaceId);

        return aiHubChat;
    }

}
