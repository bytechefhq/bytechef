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
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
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
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    @AfterEach
    public void afterEach() {
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
        aiHubToolApprovalRuleRepository.deleteAll();
    }

    @Test
    public void testFindFirstByChatIdAndStatusFindsAPendingApproval() {
        long chatId = saveChat("thread-5");
        long otherChatId = saveChat("thread-6");

        aiHubToolApprovalRepository.save(buildApproval(chatId));

        Optional<AiHubToolApproval> found = aiHubToolApprovalRepository.findFirstByChatIdAndStatus(
            chatId, AiHubToolApproval.Status.PENDING.ordinal());

        assertThat(found).isPresent();
        assertThat(found.get()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(found.get()
            .getToolName()).isEqualTo("createProject");

        assertThat(aiHubToolApprovalRepository.findFirstByChatIdAndStatus(
            chatId, AiHubToolApproval.Status.APPROVED.ordinal())).isEmpty();
        assertThat(aiHubToolApprovalRepository.findFirstByChatIdAndStatus(
            otherChatId, AiHubToolApproval.Status.PENDING.ordinal())).isEmpty();
    }

    @Test
    public void testFindAllByChatIdOrderByCreatedDateDesc() {
        long chatId = saveChat("thread-7");
        long otherChatId = saveChat("thread-8");

        aiHubToolApprovalRepository.save(buildApproval(chatId));
        aiHubToolApprovalRepository.save(buildApproval(chatId));
        aiHubToolApprovalRepository.save(buildApproval(otherChatId));

        assertThat(aiHubToolApprovalRepository.findAllByChatIdOrderByCreatedDateDesc(chatId)).hasSize(2);
    }

    @Test
    public void testReasoningEffortRoundTrips() {
        long chatId = saveChat("thread-11");

        AiHubToolApproval aiHubToolApproval = buildApproval(chatId);

        aiHubToolApproval.setLlmProvider("ai.provider.anthropic");
        aiHubToolApproval.setLlmModel("claude-opus-5-5");
        aiHubToolApproval.setLlmReasoningEffort(ReasoningEffort.EXTRA);

        AiHubToolApproval savedAiHubToolApproval = aiHubToolApprovalRepository.save(aiHubToolApproval);

        Optional<AiHubToolApproval> found = aiHubToolApprovalRepository.findById(savedAiHubToolApproval.getId());

        assertThat(found).hasValueSatisfying(approval -> {
            assertThat(approval.getLlmModel()).isEqualTo("claude-opus-5-5");
            assertThat(approval.getLlmReasoningEffort()).isEqualTo(ReasoningEffort.EXTRA);
        });
    }

    @Test
    public void testMissingReasoningEffortReadsAsNull() {
        long chatId = saveChat("thread-12");

        AiHubToolApproval savedAiHubToolApproval = aiHubToolApprovalRepository.save(buildApproval(chatId));

        Optional<AiHubToolApproval> found = aiHubToolApprovalRepository.findById(savedAiHubToolApproval.getId());

        assertThat(found).hasValueSatisfying(approval -> assertThat(approval.getLlmReasoningEffort()).isNull());
    }

    @Test
    public void testSaveAndReadAppliedSkillIds() {
        long chatId = saveChat("thread-13");

        AiHubToolApproval aiHubToolApproval = buildApproval(chatId);

        aiHubToolApproval.setAppliedSkillIds(List.of(3L, 5L));

        AiHubToolApproval savedAiHubToolApproval = aiHubToolApprovalRepository.save(aiHubToolApproval);

        Optional<AiHubToolApproval> found = aiHubToolApprovalRepository.findById(savedAiHubToolApproval.getId());

        assertThat(found).hasValueSatisfying(
            approval -> assertThat(approval.getAppliedSkillIds()).containsExactly(3L, 5L));
    }

    @Test
    public void testMissingAppliedSkillIdsReadAsEmpty() {
        long chatId = saveChat("thread-14");

        AiHubToolApproval savedAiHubToolApproval = aiHubToolApprovalRepository.save(buildApproval(chatId));

        Optional<AiHubToolApproval> found = aiHubToolApprovalRepository.findById(savedAiHubToolApproval.getId());

        assertThat(found).hasValueSatisfying(approval -> assertThat(approval.getAppliedSkillIds()).isEmpty());
    }

    @Test
    public void testDeletingAChatCascadesToItsApprovals() {
        long chatId = saveChat("thread-9");
        long otherChatId = saveChat("thread-10");

        aiHubToolApprovalRepository.save(buildApproval(chatId));
        aiHubToolApprovalRepository.save(buildApproval(otherChatId));

        aiHubChatRepository.deleteById(chatId);

        assertThat(aiHubToolApprovalRepository.findAllByChatIdOrderByCreatedDateDesc(chatId)).isEmpty();
        assertThat(aiHubToolApprovalRepository.findAllByChatIdOrderByCreatedDateDesc(otherChatId)).hasSize(1);
    }

    @Test
    public void testRuleUniqueConstraintRejectsADuplicate() {
        aiHubToolApprovalRuleRepository.save(buildRule(1L, "tool"));

        assertThatThrownBy(() -> aiHubToolApprovalRuleRepository.save(buildRule(1L, "tool")))
            .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    public void testRuleUniqueConstraintAllowsDistinctTuples() {
        aiHubToolApprovalRuleRepository.save(buildRule(1L, "tool"));
        aiHubToolApprovalRuleRepository.save(buildRule(1L, "otherTool"));
        aiHubToolApprovalRuleRepository.save(buildRule(2L, "tool"));

        assertThat(aiHubToolApprovalRuleRepository.findAllByWorkspaceId(1L)).hasSize(2);
        assertThat(aiHubToolApprovalRuleRepository.findAllByWorkspaceId(2L)).hasSize(1);
    }

    private long saveChat(String threadId) {
        AiHubChat aiHubChat = new AiHubChat(1L);

        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setEnvironment(Environment.DEVELOPMENT);
        aiHubChat.setCreatedAt(CREATED_AT);
        aiHubChat.setUpdatedAt(CREATED_AT);
        aiHubChat.setWorkspaceId(1L);

        return aiHubChatRepository.save(aiHubChat)
            .getId();
    }

    private static AiHubToolApproval buildApproval(long chatId) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(chatId);
        aiHubToolApproval.setRequestedByUserId(1L);
        aiHubToolApproval.setToolName("createProject");
        aiHubToolApproval.setArguments("{}");
        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setMode("BUILD");
        aiHubToolApproval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        return aiHubToolApproval;
    }

    private static AiHubToolApprovalRule buildRule(long workspaceId, String toolName) {
        AiHubToolApprovalRule aiHubToolApprovalRule = new AiHubToolApprovalRule();

        aiHubToolApprovalRule.setWorkspaceId(workspaceId);
        aiHubToolApprovalRule.setToolName(toolName);
        aiHubToolApprovalRule.setMode(AiHubToolApprovalRule.Mode.REQUIRE);

        return aiHubToolApprovalRule;
    }
}
