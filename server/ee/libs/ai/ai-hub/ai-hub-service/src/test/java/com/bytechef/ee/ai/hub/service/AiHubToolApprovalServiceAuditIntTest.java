/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.config.AiHubAuditIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubAuditIntTestConfiguration.class,
    properties = {
        "bytechef.audit.enabled=true", "bytechef.edition=ee",
        "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-audit-testint.xml"
    })
@Import({
    AiHubToolApprovalServiceAuditIntTest.AiHubToolApprovalServiceAuditIntTestConfiguration.class,
    PostgreSQLContainerConfiguration.class
})
@MockitoBean(types = {
    AiHubChatService.class, AiHubToolApprovalRuleService.class
})
public class AiHubToolApprovalServiceAuditIntTest {

    private static final long REQUESTED_BY_USER_ID = 3L;
    private static final String ARGUMENTS = "{\"secret\":\"do-not-record\"}";

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    private long chatId;

    @Autowired
    private AiHubToolApprovalService aiHubToolApprovalService;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @BeforeEach
    public void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setUserId(REQUESTED_BY_USER_ID);
        aiHubChat.setThreadId("thread-requested");
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setCreatedAt(LocalDateTime.now());
        aiHubChat.setUpdatedAt(LocalDateTime.now());
        aiHubChat.setWorkspaceId(1L);

        AiHubChat savedChat = aiHubChatRepository.save(aiHubChat);

        chatId = Objects.requireNonNull(savedChat.getId());
    }

    @AfterEach
    public void afterEach() {
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    public void testCreatePendingRecordsTheRequestWithoutItsArguments() {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(chatId);
        aiHubToolApproval.setRequestedByUserId(REQUESTED_BY_USER_ID);
        aiHubToolApproval.setToolName("sendMessage");
        aiHubToolApproval.setArguments(ARGUMENTS);
        aiHubToolApproval.setMode("BUILD");

        AiHubToolApproval savedApproval = aiHubToolApprovalService.createPending(aiHubToolApproval);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_REQUESTED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("approvalId", String.valueOf(savedApproval.getId()))
            .containsEntry("chatId", String.valueOf(chatId))
            .containsEntry("toolName", "sendMessage")
            .containsEntry("requestedByUserId", String.valueOf(REQUESTED_BY_USER_ID))
            .doesNotContainKeys("arguments", "dataError")
            .doesNotContainValue(ARGUMENTS);
    }

    private PersistentAuditEvent findSingleEvent() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    @Configuration
    static class AiHubToolApprovalServiceAuditIntTestConfiguration {

        @Bean
        AiHubToolApprovalService aiHubToolApprovalService(AiHubToolApprovalRepository aiHubToolApprovalRepository) {
            return new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository);
        }
    }
}
