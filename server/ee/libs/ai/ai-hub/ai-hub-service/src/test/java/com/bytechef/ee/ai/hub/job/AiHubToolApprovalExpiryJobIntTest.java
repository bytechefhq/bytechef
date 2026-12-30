/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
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
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;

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
public class AiHubToolApprovalExpiryJobIntTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubToolApprovalServiceImpl aiHubToolApprovalService;
    private AiHubToolApprovalExpiryJob aiHubToolApprovalExpiryJob;
    private AiHubSessionMemory aiHubSessionMemory;

    @BeforeEach
    public void beforeEach() {
        aiHubToolApprovalService = new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository);
        aiHubSessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
            .build(), null);

        AiHubChatServiceImpl aiHubChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, aiHubToolApprovalService, aiHubSessionMemory, new InFlightAiHubRunRegistry(),
            transactionManager,
            new WebhookResumeRegistry(new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME)),
            mock(ApplicationEventPublisher.class));

        TenantService tenantService = mock(TenantService.class);

        when(tenantService.isMultiTenantEnabled()).thenReturn(false);

        aiHubToolApprovalExpiryJob =
            new AiHubToolApprovalExpiryJob(aiHubChatService, tenantService, aiHubToolApprovalService);
    }

    @AfterEach
    public void afterEach() {
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testExpirePendingApprovalsExpiresOverdueApprovalsAndTellsTheAgent() {
        AiHubChat aiHubChat = saveChat("thread-1");

        appendToolCall("thread-1", "call-1");

        AiHubToolApproval overdueApproval = saveApproval(
            aiHubChat.getId(), AiHubToolApproval.Status.PENDING, "call-1", Instant.now()
                .minusSeconds(1));

        aiHubToolApprovalExpiryJob.expirePendingApprovals();

        assertThat(getStatus(overdueApproval)).isEqualTo(AiHubToolApproval.Status.EXPIRED);
        assertThat(messageTexts("thread-1")).hasSize(2)
            .last()
            .asString()
            .startsWith("[tool-approval #" + overdueApproval.getId() + " expired]\nTool: deleteWorkflow\n");
    }

    @Test
    public void testExpirePendingApprovalsLeavesApprovalsBeforeTheirDeadlineAndDecidedOnes() {
        AiHubChat aiHubChat = saveChat("thread-1");
        AiHubChat otherChat = saveChat("thread-2");

        appendToolCall("thread-1", "call-1");
        appendToolCall("thread-2", "call-2");

        AiHubToolApproval pendingApproval = saveApproval(
            aiHubChat.getId(), AiHubToolApproval.Status.PENDING, "call-1", Instant.now()
                .plusSeconds(600));
        AiHubToolApproval rejectedApproval = saveApproval(
            otherChat.getId(), AiHubToolApproval.Status.REJECTED, "call-2", Instant.now()
                .minusSeconds(1));

        aiHubToolApprovalExpiryJob.expirePendingApprovals();

        assertThat(getStatus(pendingApproval)).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(getStatus(rejectedApproval)).isEqualTo(AiHubToolApproval.Status.REJECTED);
        assertThat(messageTexts("thread-1")).hasSize(1);
        assertThat(messageTexts("thread-2")).hasSize(1);
    }

    private void appendToolCall(String threadId, String toolCallId) {
        aiHubSessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(threadId)
                .metadata(SessionAttributes.PRINCIPAL_NAME, AiHubSessionMemory.SESSION_USER_ID)
                .build());

        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall(toolCallId, "function", "deleteWorkflow", "{}")))
            .build();

        aiHubSessionMemory.sessionService()
            .appendMessage(threadId, assistantMessage);
    }

    private AiHubToolApproval.Status getStatus(AiHubToolApproval aiHubToolApproval) {
        AiHubToolApproval persisted = aiHubToolApprovalRepository.findById(aiHubToolApproval.getId())
            .orElseThrow();

        return persisted.getStatus();
    }

    private List<String> messageTexts(String threadId) {
        return aiHubSessionMemory.sessionService()
            .getEvents(threadId, EventFilter.active())
            .stream()
            .map(SessionEvent::getMessage)
            .map(Message::getText)
            .toList();
    }

    private AiHubToolApproval saveApproval(
        long chatId, AiHubToolApproval.Status status, String toolCallId, Instant expiresAt) {

        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(chatId);
        aiHubToolApproval.setRequestedByUserId(10L);
        aiHubToolApproval.setToolName("deleteWorkflow");
        aiHubToolApproval.setArguments("{}");
        aiHubToolApproval.setStatus(status);
        aiHubToolApproval.setToolCallId(toolCallId);
        aiHubToolApproval.setMode("BUILD");
        aiHubToolApproval.setExpiresAt(expiresAt);

        return aiHubToolApprovalRepository.save(aiHubToolApproval);
    }

    private AiHubChat saveChat(String threadId) {
        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setUserId(10L);
        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setCreatedAt(CREATED_AT);
        aiHubChat.setUpdatedAt(CREATED_AT);
        aiHubChat.setWorkspaceId(1L);

        return aiHubChatRepository.save(aiHubChat);
    }
}
