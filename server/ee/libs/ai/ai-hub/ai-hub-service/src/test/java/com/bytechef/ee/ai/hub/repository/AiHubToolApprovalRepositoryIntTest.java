/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;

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
public class AiHubToolApprovalRepositoryIntTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);

    @Autowired
    private AiHubToolApprovalRepository approvalRepository;

    @Autowired
    private AiHubChatRepository chatRepository;

    @Autowired
    private AiHubToolApprovalRuleRepository ruleRepository;

    @AfterEach
    public void afterEach() {
        approvalRepository.deleteAll();
        chatRepository.deleteAll();
        ruleRepository.deleteAll();
    }

    @Test
    public void testFindFirstByChatIdAndStatusFindsAPendingApproval() {
        long chatId = saveChat("thread-5");
        long otherChatId = saveChat("thread-6");

        approvalRepository.save(buildApproval(chatId));

        Optional<AiHubToolApproval> found = approvalRepository.findFirstByChatIdAndStatus(
            chatId, AiHubToolApproval.Status.PENDING.ordinal());

        assertThat(found).isPresent();
        assertThat(found.get()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(found.get()
            .getToolName()).isEqualTo("createProject");

        assertThat(approvalRepository.findFirstByChatIdAndStatus(
            chatId, AiHubToolApproval.Status.APPROVED.ordinal())).isEmpty();
        assertThat(approvalRepository.findFirstByChatIdAndStatus(
            otherChatId, AiHubToolApproval.Status.PENDING.ordinal())).isEmpty();
    }

    @Test
    public void testFindAllByChatIdOrderByCreatedDateDesc() {
        long chatId = saveChat("thread-7");
        long otherChatId = saveChat("thread-8");

        approvalRepository.save(buildApproval(chatId));
        approvalRepository.save(buildApproval(chatId));
        approvalRepository.save(buildApproval(otherChatId));

        assertThat(approvalRepository.findAllByChatIdOrderByCreatedDateDesc(chatId)).hasSize(2);
    }

    @Test
    public void testDeletingAChatCascadesToItsApprovals() {
        long chatId = saveChat("thread-9");
        long otherChatId = saveChat("thread-10");

        approvalRepository.save(buildApproval(chatId));
        approvalRepository.save(buildApproval(otherChatId));

        chatRepository.deleteById(chatId);

        assertThat(approvalRepository.findAllByChatIdOrderByCreatedDateDesc(chatId)).isEmpty();
        assertThat(approvalRepository.findAllByChatIdOrderByCreatedDateDesc(otherChatId)).hasSize(1);
    }

    @Test
    public void testRuleUniqueConstraintRejectsADuplicate() {
        ruleRepository.save(buildRule(1L, "tool"));

        assertThatThrownBy(() -> ruleRepository.save(buildRule(1L, "tool")))
            .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    public void testRuleUniqueConstraintAllowsDistinctTuples() {
        ruleRepository.save(buildRule(1L, "tool"));
        ruleRepository.save(buildRule(1L, "otherTool"));
        ruleRepository.save(buildRule(2L, "tool"));

        assertThat(ruleRepository.findAllByWorkspaceId(1L)).hasSize(2);
        assertThat(ruleRepository.findAllByWorkspaceId(2L)).hasSize(1);
    }

    private long saveChat(String threadId) {
        AiHubChat chat = new AiHubChat(1L);

        chat.setThreadId(threadId);
        chat.setStatus(AiHubChatStatus.ACTIVE);
        chat.setEnvironment(Environment.DEVELOPMENT);
        chat.setCreatedAt(CREATED_AT);
        chat.setUpdatedAt(CREATED_AT);
        chat.setWorkspaceId(1L);

        return chatRepository.save(chat)
            .getId();
    }

    private static AiHubToolApproval buildApproval(long chatId) {
        AiHubToolApproval approval = new AiHubToolApproval();

        approval.setChatId(chatId);
        approval.setRequestedByUserId(1L);
        approval.setToolName("createProject");
        approval.setArguments("{}");
        approval.setStatus(AiHubToolApproval.Status.PENDING);
        approval.setMode("BUILD");
        approval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        return approval;
    }

    private static AiHubToolApprovalRule buildRule(long workspaceId, String toolName) {
        AiHubToolApprovalRule rule = new AiHubToolApprovalRule();

        rule.setWorkspaceId(workspaceId);
        rule.setToolName(toolName);
        rule.setMode(AiHubToolApprovalRule.Mode.REQUIRE);

        return rule;
    }
}
