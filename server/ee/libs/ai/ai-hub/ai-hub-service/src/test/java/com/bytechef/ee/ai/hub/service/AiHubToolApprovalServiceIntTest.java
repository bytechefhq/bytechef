/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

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
public class AiHubToolApprovalServiceIntTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-09-02T00:00:00Z"), ZoneOffset.UTC);

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    private AiHubToolApprovalServiceImpl aiHubToolApprovalService;
    private long chatId;
    private long otherChatId;

    @BeforeEach
    public void beforeEach() {
        aiHubToolApprovalService = new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository, clock);
        chatId = saveChat("thread-1");
        otherChatId = saveChat("thread-other");
    }

    @AfterEach
    public void afterEach() {
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testCreatePendingStampsPendingStatusAndDefaultExpiry() {
        AiHubToolApproval saved = aiHubToolApprovalService.createPending(buildApproval(chatId));

        Instant expectedExpiresAt = Instant.now(clock)
            .plus(Duration.ofHours(24));

        assertThat(saved.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(saved.getExpiresAt()).isEqualTo(expectedExpiresAt);

        AiHubToolApproval persisted = aiHubToolApprovalRepository.findById(saved.getId())
            .orElseThrow();

        assertThat(persisted.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persisted.getExpiresAt()).isEqualTo(expectedExpiresAt);
    }

    @Test
    public void testCreatePendingRefusesASecondPendingApprovalForTheChat() {
        AiHubToolApproval approvedApproval = buildApproval(chatId);

        approvedApproval.setStatus(AiHubToolApproval.Status.APPROVED);
        approvedApproval.setExpiresAt(Instant.now(clock)
            .plusSeconds(600));

        aiHubToolApprovalRepository.save(approvedApproval);

        AiHubToolApproval pendingApproval = aiHubToolApprovalService.createPending(buildApproval(chatId));

        aiHubToolApprovalService.createPending(buildApproval(otherChatId));

        assertThatThrownBy(() -> aiHubToolApprovalService.createPending(buildApproval(chatId)))
            .isInstanceOf(ConflictException.class);

        List<AiHubToolApproval> pendingApprovals = aiHubToolApprovalRepository.findAllByChatIdAndStatus(
            chatId, AiHubToolApproval.Status.PENDING.ordinal());

        assertThat(pendingApprovals).extracting(AiHubToolApproval::getId)
            .containsExactly(pendingApproval.getId());
    }

    @Test
    public void testRecordToolCallIdStoresTheIdOfTheHeldCall() {
        AiHubToolApproval aiHubToolApproval = aiHubToolApprovalService.createPending(buildApproval(chatId));

        aiHubToolApprovalService.recordToolCallId(chatId, aiHubToolApproval.getId(), "call-1");

        assertThat(aiHubToolApprovalService.get(aiHubToolApproval.getId())
            .getToolCallId()).isEqualTo("call-1");
    }

    @Test
    public void testRecordToolCallIdIgnoresAnApprovalOfAnotherChat() {
        AiHubToolApproval aiHubToolApproval = aiHubToolApprovalService.createPending(buildApproval(chatId));

        aiHubToolApprovalService.recordToolCallId(otherChatId, aiHubToolApproval.getId(), "call-1");

        AiHubToolApproval persisted = aiHubToolApprovalService.get(aiHubToolApproval.getId());

        assertThat(persisted.getToolCallId()).isNull();
        assertThat(persisted.getVersion()).isEqualTo(aiHubToolApproval.getVersion());
    }

    @Test
    public void testRecordToolCallIdKeepsAnIdAlreadyRecorded() {
        AiHubToolApproval aiHubToolApproval = buildApproval(chatId);

        aiHubToolApproval.setToolCallId("call-1");

        AiHubToolApproval saved = aiHubToolApprovalService.createPending(aiHubToolApproval);

        aiHubToolApprovalService.recordToolCallId(chatId, saved.getId(), "call-2");

        AiHubToolApproval persisted = aiHubToolApprovalService.get(saved.getId());

        assertThat(persisted.getToolCallId()).isEqualTo("call-1");
        assertThat(persisted.getVersion()).isEqualTo(saved.getVersion());
    }

    @Test
    public void testGetThrowsNotFoundForAnUnknownId() {
        assertThatThrownBy(() -> aiHubToolApprovalService.get(Long.MAX_VALUE)).isInstanceOf(NotFoundException.class);
    }

    @Test
    public void testClosePendingSupersedesEveryPendingRowBeforeItsDeadline() {
        AiHubToolApproval firstApproval = aiHubToolApprovalService.createPending(buildApproval(chatId));
        AiHubToolApproval secondApproval = savePending(chatId);
        AiHubToolApproval otherChatApproval = aiHubToolApprovalService.createPending(buildApproval(otherChatId));

        List<AiHubToolApproval> supersededApprovals = aiHubToolApprovalService.closePending(chatId);

        assertThat(supersededApprovals).extracting(AiHubToolApproval::getId)
            .containsExactlyInAnyOrder(firstApproval.getId(), secondApproval.getId());
        assertThat(supersededApprovals).extracting(AiHubToolApproval::getStatus)
            .containsOnly(AiHubToolApproval.Status.SUPERSEDED);

        List<AiHubToolApproval> chatApprovals = aiHubToolApprovalService.list(chatId);

        assertThat(chatApprovals).extracting(AiHubToolApproval::getId)
            .containsExactlyInAnyOrder(firstApproval.getId(), secondApproval.getId());
        assertThat(chatApprovals).allSatisfy(aiHubToolApproval -> {
            assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
        });
        assertThat(aiHubToolApprovalService.get(otherChatApproval.getId())
            .getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
    }

    @Test
    public void testClosePendingWithNoPendingRowsSavesNothing() {
        AiHubToolApproval approvedApproval = buildApproval(chatId);

        approvedApproval.setStatus(AiHubToolApproval.Status.APPROVED);
        approvedApproval.setExpiresAt(Instant.now(clock)
            .plusSeconds(600));

        AiHubToolApproval saved = aiHubToolApprovalRepository.save(approvedApproval);

        assertThat(aiHubToolApprovalService.closePending(chatId)).isEmpty();

        AiHubToolApproval persisted = aiHubToolApprovalService.get(saved.getId());

        assertThat(persisted.getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(persisted.getVersion()).isEqualTo(saved.getVersion());
    }

    @Test
    public void testClosePendingExpiresAPendingRowPastItsDeadline() {
        AiHubToolApproval overdueApproval = saveApproval(
            chatId, AiHubToolApproval.Status.PENDING, Instant.now(clock)
                .minusSeconds(1));
        AiHubToolApproval currentApproval = savePending(chatId);

        List<AiHubToolApproval> closedApprovals = aiHubToolApprovalService.closePending(chatId);

        assertThat(closedApprovals).extracting(AiHubToolApproval::getId, AiHubToolApproval::getStatus)
            .containsExactlyInAnyOrder(
                tuple(overdueApproval.getId(), AiHubToolApproval.Status.EXPIRED),
                tuple(currentApproval.getId(), AiHubToolApproval.Status.SUPERSEDED));
        assertThat(aiHubToolApprovalService.get(overdueApproval.getId())
            .getStatus()).isEqualTo(AiHubToolApproval.Status.EXPIRED);
    }

    @Test
    public void testGetExpiredPendingApprovalsReturnsOnlyPendingRowsPastTheirDeadline() {
        AiHubToolApproval expiredPendingApproval = saveApproval(
            chatId, AiHubToolApproval.Status.PENDING, Instant.now(clock)
                .minusSeconds(1));

        saveApproval(chatId, AiHubToolApproval.Status.APPROVED, Instant.now(clock)
            .minusSeconds(1));
        saveApproval(otherChatId, AiHubToolApproval.Status.PENDING, Instant.now(clock)
            .plusSeconds(600));

        assertThat(aiHubToolApprovalService.getExpiredPendingApprovals()).extracting(AiHubToolApproval::getId)
            .containsExactly(expiredPendingApproval.getId());
    }

    @Test
    public void testExpirePendingMarksAnOverduePendingApprovalExpired() {
        AiHubToolApproval aiHubToolApproval = saveApproval(
            chatId, AiHubToolApproval.Status.PENDING, Instant.now(clock)
                .minusSeconds(1));

        AiHubToolApproval expiredApproval = aiHubToolApprovalService.expirePending(aiHubToolApproval.getId())
            .orElseThrow();

        assertThat(expiredApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.EXPIRED);
        assertThat(aiHubToolApprovalService.get(aiHubToolApproval.getId())
            .getStatus()).isEqualTo(AiHubToolApproval.Status.EXPIRED);
    }

    @Test
    public void testExpirePendingLeavesAnApprovalBeforeItsDeadline() {
        AiHubToolApproval aiHubToolApproval = saveApproval(
            chatId, AiHubToolApproval.Status.PENDING, Instant.now(clock)
                .plusSeconds(600));

        assertThat(aiHubToolApprovalService.expirePending(aiHubToolApproval.getId())).isEmpty();

        AiHubToolApproval persisted = aiHubToolApprovalService.get(aiHubToolApproval.getId());

        assertThat(persisted.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persisted.getVersion()).isEqualTo(aiHubToolApproval.getVersion());
    }

    @Test
    public void testExpirePendingLeavesADecidedApproval() {
        AiHubToolApproval aiHubToolApproval = saveApproval(
            chatId, AiHubToolApproval.Status.REJECTED, Instant.now(clock)
                .minusSeconds(1));

        assertThat(aiHubToolApprovalService.expirePending(aiHubToolApproval.getId())).isEmpty();
        assertThat(aiHubToolApprovalService.get(aiHubToolApproval.getId())
            .getStatus()).isEqualTo(AiHubToolApproval.Status.REJECTED);
    }

    @Test
    public void testExpirePendingIgnoresAnUnknownApproval() {
        assertThat(aiHubToolApprovalService.expirePending(Long.MAX_VALUE)).isEmpty();
    }

    private AiHubToolApproval saveApproval(long chatId, AiHubToolApproval.Status status, Instant expiresAt) {
        AiHubToolApproval aiHubToolApproval = buildApproval(chatId);

        aiHubToolApproval.setStatus(status);
        aiHubToolApproval.setExpiresAt(expiresAt);

        return aiHubToolApprovalRepository.save(aiHubToolApproval);
    }

    private AiHubToolApproval savePending(long chatId) {
        AiHubToolApproval aiHubToolApproval = buildApproval(chatId);

        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setExpiresAt(Instant.now(clock)
            .plusSeconds(600));

        return aiHubToolApprovalRepository.save(aiHubToolApproval);
    }

    private long saveChat(String threadId) {
        AiHubChat aiHubChat = new AiHubChat(3L);

        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setEnvironment(Environment.DEVELOPMENT);
        aiHubChat.setCreatedAt(LocalDateTime.now(clock));
        aiHubChat.setUpdatedAt(LocalDateTime.now(clock));
        aiHubChat.setWorkspaceId(1L);

        return aiHubChatRepository.save(aiHubChat)
            .getId();
    }

    private static AiHubToolApproval buildApproval(long chatId) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(chatId);
        aiHubToolApproval.setRequestedByUserId(3L);
        aiHubToolApproval.setToolName("deleteProject");
        aiHubToolApproval.setArguments("{}");
        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setMode("BUILD");

        return aiHubToolApproval;
    }
}
