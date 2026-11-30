/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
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
    private AiHubToolApprovalRepository approvalRepository;

    @Autowired
    private AiHubChatRepository chatRepository;

    private AiHubToolApprovalServiceImpl approvalService;
    private long chatId;
    private long otherChatId;

    @BeforeEach
    public void beforeEach() {
        approvalService = new AiHubToolApprovalServiceImpl(approvalRepository, clock);
        chatId = saveChat("thread-1");
        otherChatId = saveChat("thread-other");
    }

    @AfterEach
    public void afterEach() {
        approvalRepository.deleteAll();
        chatRepository.deleteAll();
    }

    @Test
    public void testCreatePendingStampsPendingStatusAndDefaultExpiry() {
        AiHubToolApproval saved = approvalService.createPending(buildApproval(chatId));

        Instant expectedExpiresAt = Instant.now(clock)
            .plus(Duration.ofHours(24));

        assertThat(saved.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(saved.getExpiresAt()).isEqualTo(expectedExpiresAt);

        AiHubToolApproval persisted = approvalRepository.findById(saved.getId())
            .orElseThrow();

        assertThat(persisted.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persisted.getExpiresAt()).isEqualTo(expectedExpiresAt);
    }

    @Test
    public void testFindPendingQueriesByThePendingOrdinal() {
        AiHubToolApproval approvedApproval = buildApproval(chatId);

        approvedApproval.setStatus(AiHubToolApproval.Status.APPROVED);
        approvedApproval.setExpiresAt(Instant.now(clock)
            .plusSeconds(600));

        approvalRepository.save(approvedApproval);

        AiHubToolApproval pendingApproval = approvalService.createPending(buildApproval(chatId));

        approvalService.createPending(buildApproval(otherChatId));

        Optional<AiHubToolApproval> found = approvalService.findPending(chatId);

        assertThat(found).map(AiHubToolApproval::getId)
            .contains(pendingApproval.getId());
    }

    @Test
    public void testRecordToolCallIdStoresTheIdOfTheHeldCall() {
        AiHubToolApproval approval = approvalService.createPending(buildApproval(chatId));

        approvalService.recordToolCallId(chatId, approval.getId(), "call-1");

        assertThat(approvalService.get(approval.getId())
            .getToolCallId()).isEqualTo("call-1");
    }

    @Test
    public void testRecordToolCallIdIgnoresAnApprovalOfAnotherChat() {
        AiHubToolApproval approval = approvalService.createPending(buildApproval(chatId));

        approvalService.recordToolCallId(otherChatId, approval.getId(), "call-1");

        AiHubToolApproval persisted = approvalService.get(approval.getId());

        assertThat(persisted.getToolCallId()).isNull();
        assertThat(persisted.getVersion()).isEqualTo(approval.getVersion());
    }

    @Test
    public void testRecordToolCallIdKeepsAnIdAlreadyRecorded() {
        AiHubToolApproval approval = buildApproval(chatId);

        approval.setToolCallId("call-1");

        AiHubToolApproval saved = approvalService.createPending(approval);

        approvalService.recordToolCallId(chatId, saved.getId(), "call-2");

        AiHubToolApproval persisted = approvalService.get(saved.getId());

        assertThat(persisted.getToolCallId()).isEqualTo("call-1");
        assertThat(persisted.getVersion()).isEqualTo(saved.getVersion());
    }

    @Test
    public void testGetThrowsNotFoundForAnUnknownId() {
        assertThatThrownBy(() -> approvalService.get(Long.MAX_VALUE)).isInstanceOf(NotFoundException.class);
    }

    @Test
    public void testSupersedePendingFlipsEveryPendingRow() {
        AiHubToolApproval firstApproval = approvalService.createPending(buildApproval(chatId));
        AiHubToolApproval secondApproval = approvalService.createPending(buildApproval(chatId));
        AiHubToolApproval otherChatApproval = approvalService.createPending(buildApproval(otherChatId));

        int superseded = approvalService.supersedePending(chatId);

        assertThat(superseded).isEqualTo(2);

        List<AiHubToolApproval> chatApprovals = approvalService.list(chatId);

        assertThat(chatApprovals).extracting(AiHubToolApproval::getId)
            .containsExactlyInAnyOrder(firstApproval.getId(), secondApproval.getId());
        assertThat(chatApprovals).allSatisfy(approval -> {
            assertThat(approval.getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
        });
        assertThat(approvalService.get(otherChatApproval.getId())
            .getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
    }

    @Test
    public void testSupersedePendingWithNoPendingRowsSavesNothing() {
        AiHubToolApproval approvedApproval = buildApproval(chatId);

        approvedApproval.setStatus(AiHubToolApproval.Status.APPROVED);
        approvedApproval.setExpiresAt(Instant.now(clock)
            .plusSeconds(600));

        AiHubToolApproval saved = approvalRepository.save(approvedApproval);

        int superseded = approvalService.supersedePending(chatId);

        assertThat(superseded).isZero();

        AiHubToolApproval persisted = approvalService.get(saved.getId());

        assertThat(persisted.getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(persisted.getVersion()).isEqualTo(saved.getVersion());
    }

    private long saveChat(String threadId) {
        AiHubChat chat = new AiHubChat(3L);

        chat.setThreadId(threadId);
        chat.setStatus(AiHubChatStatus.ACTIVE);
        chat.setEnvironment(Environment.DEVELOPMENT);
        chat.setCreatedAt(LocalDateTime.now(clock));
        chat.setUpdatedAt(LocalDateTime.now(clock));
        chat.setWorkspaceId(1L);

        return chatRepository.save(chat)
            .getId();
    }

    private static AiHubToolApproval buildApproval(long chatId) {
        AiHubToolApproval approval = new AiHubToolApproval();

        approval.setChatId(chatId);
        approval.setRequestedByUserId(3L);
        approval.setToolName("deleteProject");
        approval.setArguments("{}");
        approval.setStatus(AiHubToolApproval.Status.PENDING);
        approval.setMode("BUILD");

        return approval;
    }
}
