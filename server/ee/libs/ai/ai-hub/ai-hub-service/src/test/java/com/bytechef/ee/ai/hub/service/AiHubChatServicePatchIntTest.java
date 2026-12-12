/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
public class AiHubChatServicePatchIntTest {

    private static final long USER_ID = 10L;
    private static final long WORKSPACE_ID = 1L;
    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubChatServiceImpl aiHubChatService;
    private ExecutorService executorService;
    private JdbcTemplate jdbcTemplate;
    private AiHubSessionMemory aiHubSessionMemory;
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    public void beforeEach() {
        aiHubSessionMemory = mock(AiHubSessionMemory.class);

        aiHubChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, mock(AiHubToolApprovalService.class), aiHubSessionMemory,
            mock(InFlightAiHubRunRegistry.class), transactionManager, mock(WebhookResumeRegistry.class),
            mock(ApplicationEventPublisher.class));
        executorService = Executors.newFixedThreadPool(2);
        jdbcTemplate = new JdbcTemplate(dataSource);
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @AfterEach
    public void afterEach() {
        executorService.shutdownNow();

        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testOverlappingPreviewAndTitleUpdatesKeepBothFields() throws Exception {
        long chatId = saveChat();

        runSecondWhileFirstHoldsTheRow(
            () -> aiHubChatService.patch(chatId, WORKSPACE_ID, new AiHubChatPatch(null, "Latest preview", null)),
            () -> aiHubChatService.patch(
                chatId, WORKSPACE_ID, new AiHubChatPatch("Generated title", null, null)));

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(aiHubChat.getTitle()).isEqualTo("Generated title");
        assertThat(aiHubChat.isAutoTitled()).isFalse();
        assertThat(aiHubChat.getLastPreview()).isEqualTo("Latest preview");
    }

    @Test
    public void testPatchReturnsTheChatWithEveryPatchedField() {
        long chatId = saveChat();

        AiHubChat patchedChat = transactionTemplate.execute(
            transactionStatus -> aiHubChatService.patch(
                chatId, WORKSPACE_ID,
                new AiHubChatPatch("Renamed", "Preview", AiHubChatStatus.ARCHIVED)));

        assertThat(patchedChat).isNotNull();
        assertThat(patchedChat.getTitle()).isEqualTo("Renamed");
        assertThat(patchedChat.isAutoTitled()).isFalse();
        assertThat(patchedChat.getLastPreview()).isEqualTo("Preview");
        assertThat(patchedChat.getStatus()).isEqualTo(AiHubChatStatus.ARCHIVED);
    }

    @Test
    public void testOverlappingDeleteAndArchiveKeepTheChatDeleted() throws Exception {
        long chatId = saveChat();

        Throwable secondWriteFailure = runSecondWhileFirstHoldsTheRow(
            () -> markDeleted(chatId),
            () -> aiHubChatService.patch(
                chatId, WORKSPACE_ID, new AiHubChatPatch(null, null, AiHubChatStatus.ARCHIVED)));

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(aiHubChat.getStatus()).isEqualTo(AiHubChatStatus.DELETED);
        assertThat(secondWriteFailure).isInstanceOf(ConflictException.class);
    }

    @Test
    public void testTitleGenerationRacingADeleteDoesNotWriteTheTitle() throws Exception {
        long chatId = saveChat();

        Throwable secondWriteFailure = runSecondWhileFirstHoldsTheRow(
            () -> markDeleted(chatId),
            () -> aiHubChatService.patch(
                chatId, WORKSPACE_ID, new AiHubChatPatch("Generated title", null, null)));

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(aiHubChat.getStatus()).isEqualTo(AiHubChatStatus.DELETED);
        assertThat(aiHubChat.getTitle()).isNull();
        assertThat(aiHubChat.isAutoTitled()).isTrue();
        assertThat(secondWriteFailure).isInstanceOf(ConflictException.class);
    }

    @Test
    public void testPreviewPatchOverlappingADeleteDoesNotWriteThePreview() throws Exception {
        long chatId = saveChat();

        Throwable secondWriteFailure = runSecondWhileFirstHoldsTheRow(
            () -> markDeleted(chatId),
            () -> aiHubChatService.patch(
                chatId, WORKSPACE_ID, new AiHubChatPatch(null, "Latest preview", null)));

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(aiHubChat.getStatus()).isEqualTo(AiHubChatStatus.DELETED);
        assertThat(aiHubChat.getLastPreview()).isNull();
        assertThat(secondWriteFailure).isInstanceOf(ConflictException.class);
    }

    @Test
    public void testCombinedPatchOverlappingADeleteWritesNoField() throws Exception {
        long chatId = saveChat();

        Throwable secondWriteFailure = runSecondWhileFirstHoldsTheRow(
            () -> markDeleted(chatId),
            () -> aiHubChatService.patch(
                chatId, WORKSPACE_ID,
                new AiHubChatPatch("Renamed", "Latest preview", AiHubChatStatus.ARCHIVED)));

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(aiHubChat.getStatus()).isEqualTo(AiHubChatStatus.DELETED);
        assertThat(aiHubChat.getTitle()).isNull();
        assertThat(aiHubChat.getLastPreview()).isNull();
        assertThat(secondWriteFailure).isInstanceOf(ConflictException.class);
    }

    @Test
    public void testRenamingADeletedChatIsRejected() {
        long chatId = saveChat();

        transactionTemplate.executeWithoutResult(transactionStatus -> markDeleted(chatId));

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(
            transactionStatus -> aiHubChatService.patch(
                chatId, WORKSPACE_ID, new AiHubChatPatch("Renamed", null, null))))
                    .isInstanceOf(NotFoundException.class);

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(aiHubChat.getTitle()).isNull();
    }

    @Test
    public void testPatchingAChatToDeletedIsRejected() {
        long chatId = saveChat();

        AiHubChatPatch deletePatch = new AiHubChatPatch(null, null, AiHubChatStatus.DELETED);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(
            transactionStatus -> aiHubChatService.patch(chatId, WORKSPACE_ID, deletePatch)))
                .isInstanceOf(IllegalArgumentException.class);

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(aiHubChat.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testUpdatedAtOfADeletedChatIsNotTouched() {
        long chatId = saveChat();

        transactionTemplate.executeWithoutResult(transactionStatus -> markDeleted(chatId));

        AiHubChat deletedChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        LocalDateTime tomorrow = LocalDateTime.now()
            .plusDays(1);

        Integer updatedRowCount = transactionTemplate.execute(
            transactionStatus -> aiHubChatRepository.updateUpdatedAtUnlessDeleted(
                chatId, AiHubChatStatus.DELETED.ordinal(), tomorrow));

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(updatedRowCount).isZero();
        assertThat(aiHubChat.getUpdatedAt()).isEqualTo(deletedChat.getUpdatedAt());
    }

    @Test
    public void testArchivingADeletedChatIsRejected() {
        long chatId = saveChat();

        transactionTemplate.executeWithoutResult(transactionStatus -> markDeleted(chatId));

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(
            transactionStatus -> aiHubChatService.patch(
                chatId, WORKSPACE_ID, new AiHubChatPatch(null, null, AiHubChatStatus.ARCHIVED))))
                    .isInstanceOf(NotFoundException.class);

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        assertThat(aiHubChat.getStatus()).isEqualTo(AiHubChatStatus.DELETED);
    }

    @Test
    public void testCommittedDeleteRemovesTheChatsApprovalsAndPurgesTheSession() {
        long chatId = saveChat();

        SessionService sessionService = mock(SessionService.class);

        when(aiHubSessionMemory.sessionService()).thenReturn(sessionService);

        AiHubChatServiceImpl deletingChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository), aiHubSessionMemory,
            new InFlightAiHubRunRegistry(), transactionManager, mock(WebhookResumeRegistry.class),
            mock(ApplicationEventPublisher.class));

        aiHubToolApprovalRepository.save(buildApproval(chatId));

        transactionTemplate.executeWithoutResult(
            transactionStatus -> deletingChatService.delete(chatId, WORKSPACE_ID));

        assertThat(aiHubChatRepository.findById(chatId)).isEmpty();
        assertThat(aiHubToolApprovalRepository.findAllByChatIdOrderByCreatedDateDesc(chatId)).isEmpty();
        verify(sessionService).delete("thread-patch");
    }

    private static AiHubToolApproval buildApproval(long chatId) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(chatId);
        aiHubToolApproval.setRequestedByUserId(USER_ID);
        aiHubToolApproval.setToolName("deleteProject");
        aiHubToolApproval.setArguments("{}");
        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setMode("BUILD");
        aiHubToolApproval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        return aiHubToolApproval;
    }

    private void markDeleted(long chatId) {
        aiHubChatRepository.updateStatusUnlessDeleted(
            chatId, AiHubChatStatus.DELETED.ordinal(), AiHubChatStatus.DELETED.ordinal(), LocalDateTime.now());
    }

    private @Nullable Throwable runSecondWhileFirstHoldsTheRow(Runnable firstWrite, Runnable secondWrite)
        throws Exception {

        CountDownLatch firstWrittenLatch = new CountDownLatch(1);
        CountDownLatch releaseFirstLatch = new CountDownLatch(1);

        Future<?> firstFuture = executorService.submit(
            () -> transactionTemplate.executeWithoutResult(transactionStatus -> {
                firstWrite.run();

                firstWrittenLatch.countDown();

                awaitLatch(releaseFirstLatch);
            }));

        assertThat(firstWrittenLatch.await(WAIT_TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();

        Future<?> secondFuture = executorService.submit(
            () -> transactionTemplate.executeWithoutResult(transactionStatus -> secondWrite.run()));

        awaitTransactionBlockedOnRowLock();

        releaseFirstLatch.countDown();

        firstFuture.get(WAIT_TIMEOUT.toSeconds(), TimeUnit.SECONDS);

        try {
            secondFuture.get(WAIT_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (ExecutionException executionException) {
            return executionException.getCause();
        }

        return null;
    }

    private void awaitTransactionBlockedOnRowLock() throws InterruptedException {
        Instant deadline = Instant.now()
            .plus(WAIT_TIMEOUT);

        while (countSessionsWaitingOnLock() == 0) {
            assertThat(Instant.now()).isBefore(deadline);

            Thread.sleep(20);
        }
    }

    private int countSessionsWaitingOnLock() {
        Integer waitingSessionCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND datname = current_database()",
            Integer.class);

        return waitingSessionCount == null ? 0 : waitingSessionCount;
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            assertThat(latch.await(WAIT_TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }
    }

    private long saveChat() {
        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setUserId(USER_ID);
        aiHubChat.setThreadId("thread-patch");
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setCreatedAt(LocalDateTime.now());
        aiHubChat.setUpdatedAt(LocalDateTime.now());
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        AiHubChat savedChat = aiHubChatRepository.save(aiHubChat);

        return savedChat.getId();
    }
}
