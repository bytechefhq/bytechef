/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubContinuationStarter;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.config.AiHubAuditIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.tool.AiHubClusterElementToolCallbacks;
import com.bytechef.ee.ai.hub.tool.AiHubDisabledToolPolicy;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;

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
    AiHubToolApprovalFacadeAuditIntTest.AiHubToolApprovalFacadeAuditIntTestConfiguration.class,
    PostgreSQLContainerConfiguration.class
})
@MockitoBean(types = {
    AiHubChatService.class, AiHubToolApprovalRuleService.class, AiHubToolApprovalService.class, UserService.class
})
public class AiHubToolApprovalFacadeAuditIntTest {

    private static final long APPROVAL_ID = 21L;
    private static final long CHAT_ID = 11L;
    private static final String COMMENT = "comment-not-recorded";
    private static final long DECIDER_USER_ID = 5L;
    private static final long REQUESTED_BY_USER_ID = 3L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiHubToolApprovalFacade aiHubToolApprovalFacade;

    @Autowired
    private AiHubToolApprovalService aiHubToolApprovalService;

    @Autowired
    private AiHubChatService aiHubChatService;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private UserService userService;

    @BeforeEach
    public void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        User user = new User();

        user.setId(DECIDER_USER_ID);
        user.setActivated(true);

        when(userService.getCurrentUser()).thenReturn(user);

        AiHubChat aiHubChat = new AiHubChat(DECIDER_USER_ID);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setThreadId("thread-decided");
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        when(aiHubChatService.getChat(CHAT_ID, WORKSPACE_ID)).thenReturn(aiHubChat);
        when(aiHubChatService.containsActiveToolCall(anyString(), any(), anyString(), anyString())).thenReturn(true);
        when(aiHubToolApprovalService.save(any(AiHubToolApproval.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken("alice", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    public void testRejectRecordsTheDecisionWithoutTheComment() {
        when(aiHubToolApprovalService.get(APPROVAL_ID)).thenReturn(createApproval(AiHubToolApproval.Status.PENDING));

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, APPROVAL_ID, false, COMMENT);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_DECIDED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("alice");
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("decision", "REJECTED")
            .containsEntry("approvalId", String.valueOf(APPROVAL_ID))
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .containsEntry("chatId", String.valueOf(CHAT_ID))
            .containsEntry("toolName", "sendMessage")
            .containsEntry("requestedByUserId", String.valueOf(REQUESTED_BY_USER_ID))
            .containsEntry("decidedByUserId", String.valueOf(DECIDER_USER_ID))
            .doesNotContainKeys("arguments", "comment", "dataError", "mapperError")
            .doesNotContainValue(COMMENT);
    }

    @Test
    public void testApproveRecordsTheDecisionEvenWhenTheToolCannotRun() {
        when(aiHubToolApprovalService.get(APPROVAL_ID)).thenReturn(createApproval(AiHubToolApproval.Status.PENDING));

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, APPROVAL_ID, true, null);

        AiHubToolApproval aiHubToolApproval = resolution.approval();

        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_DECIDED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("decision", "APPROVED")
            .containsEntry("approvalId", String.valueOf(APPROVAL_ID))
            .containsEntry("decidedByUserId", String.valueOf(DECIDER_USER_ID));
    }

    @Test
    public void testResolveOfADecidedApprovalRecordsAnError() {
        when(aiHubToolApprovalService.get(APPROVAL_ID)).thenReturn(createApproval(AiHubToolApproval.Status.APPROVED));

        assertThatThrownBy(() -> aiHubToolApprovalFacade.resolve(WORKSPACE_ID, APPROVAL_ID, true, null))
            .isInstanceOf(ConflictException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_DECIDED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", ConflictException.class.getName())
            .containsEntry("decision", "APPROVED")
            .containsEntry("approvalId", String.valueOf(APPROVAL_ID))
            .doesNotContainKey("chatId");
    }

    private static AiHubToolApproval createApproval(AiHubToolApproval.Status status) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setId(APPROVAL_ID);
        aiHubToolApproval.setChatId(CHAT_ID);
        aiHubToolApproval.setRequestedByUserId(REQUESTED_BY_USER_ID);
        aiHubToolApproval.setToolName("sendMessage");
        aiHubToolApproval.setArguments("{\"text\":\"hello\"}");
        aiHubToolApproval.setMode("BUILD");
        aiHubToolApproval.setStatus(status);
        aiHubToolApproval.setExpiresAt(Instant.now()
            .plus(1, ChronoUnit.HOURS));

        return aiHubToolApproval;
    }

    private PersistentAuditEvent findSingleEvent() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    @Configuration
    static class AiHubToolApprovalFacadeAuditIntTestConfiguration {

        @Bean
        AiHubToolApprovalFacade aiHubToolApprovalFacade(
            AiHubToolApprovalService aiHubToolApprovalService, AiHubChatService aiHubChatService,
            UserService userService,
            ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
            ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider,
            ObjectProvider<SecurityContextRehydrator> securityContextRehydratorProvider,
            PlatformTransactionManager transactionManager) {

            return new AiHubToolApprovalFacadeImpl(
                aiHubToolApprovalService, participantAccessService(), aiHubChatService, userService,
                new AiHubAgents(List.of(buildAgent())),
                globalToolCatalogProvider, clusterElementToolCallbacksProvider,
                new AiHubDisabledToolPolicy(mock(AiHubDisabledToolService.class)), continuationStarter(),
                securityContextRehydratorProvider.getIfAvailable(), transactionManager);
        }

        private static AiHubChatAccessService participantAccessService() {
            AiHubChatAccessService aiHubChatAccessService = mock(AiHubChatAccessService.class);

            when(aiHubChatAccessService.canParticipate(any())).thenReturn(true);

            return aiHubChatAccessService;
        }

        private static AiHubContinuationStarter continuationStarter() {
            AiHubContinuationStarter aiHubContinuationStarter = mock(AiHubContinuationStarter.class);

            when(aiHubContinuationStarter.holdThread(anyString())).thenReturn(Optional.of(mock(Runnable.class)));

            return aiHubContinuationStarter;
        }

        private static AiHubSpringAIAgent buildAgent() {
            AiHubSpringAIAgent aiHubSpringAIAgent = mock(AiHubSpringAIAgent.class);

            when(aiHubSpringAIAgent.getMode()).thenReturn(Mode.BUILD);

            return aiHubSpringAIAgent;
        }
    }
}
