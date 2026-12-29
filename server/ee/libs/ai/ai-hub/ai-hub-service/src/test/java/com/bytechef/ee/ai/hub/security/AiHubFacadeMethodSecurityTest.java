/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubChatTitleGenerator;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WorkflowChatRequestFollower;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.facade.AiHubChatArtifactFacade;
import com.bytechef.ee.ai.hub.facade.AiHubChatArtifactFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubDisabledToolFacade;
import com.bytechef.ee.ai.hub.facade.AiHubDisabledToolFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacade;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacadeImpl;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import com.bytechef.platform.security.web.expression.PlatformUserSecurity;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringJUnitConfig(AiHubFacadeMethodSecurityTest.MethodSecurityTestConfiguration.class)
@TestPropertySource(
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee"
    })
class AiHubFacadeMethodSecurityTest {

    private static final long CHAT_ID = 42L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiHubChatArtifactFacade aiHubChatArtifactFacade;

    @Autowired
    private AiHubChatArtifactService aiHubChatArtifactService;

    @Autowired
    private AiHubChatFacade aiHubChatFacade;

    @Autowired
    private AiHubChatService aiHubChatService;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private AiHubDisabledToolFacade aiHubDisabledToolFacade;

    @Autowired
    private AiHubDisabledToolService aiHubDisabledToolService;

    @Autowired
    private AiHubToolApprovalRuleFacade aiHubToolApprovalRuleFacade;

    @Autowired
    private AiHubToolApprovalRuleService aiHubToolApprovalRuleService;

    @Autowired
    private UserService userService;

    @Autowired
    private WebhookBridgeAgent webhookBridgeAgent;

    @BeforeEach
    void setUp() {
        reset(
            aiHubChatArtifactService, aiHubChatService, aiHubDisabledToolService, permissionService,
            aiHubToolApprovalRuleService);
        clearInvocations(userService);

        authenticate(new TestingAuthenticationToken("user", "password", "ROLE_USER"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testChatReadsAreDeniedWithoutTheViewScope() {
        assertThatThrownBy(() -> aiHubChatFacade.getChats(WORKSPACE_ID, 0, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatFacade.getChatMessages(WORKSPACE_ID, CHAT_ID))
            .isInstanceOf(AccessDeniedException.class);

        verify(aiHubChatService, never()).list(anyLong(), anyLong(), anyInt(), any());
        verify(aiHubChatService, never()).loadMessages(anyLong(), anyLong());
    }

    @Test
    void testChatListIsAllowedWithTheViewScope() {
        grantWorkspaceScope("AI_HUB_VIEW");

        assertThat(aiHubChatFacade.getChats(WORKSPACE_ID, 0, null)).isEmpty();
    }

    @Test
    void testChatReadsNeedTheChatOwner() {
        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "AI_HUB_VIEW")).thenReturn(true);

        assertThatThrownBy(() -> aiHubChatFacade.getChatMessages(WORKSPACE_ID, CHAT_ID))
            .isInstanceOf(AccessDeniedException.class);

        when(permissionService.isResourceOwner("AiHubChat", CHAT_ID)).thenReturn(true);

        assertThat(aiHubChatFacade.getChatMessages(WORKSPACE_ID, CHAT_ID)).isEmpty();

        verify(aiHubChatService).loadMessages(CHAT_ID, WORKSPACE_ID);
    }

    @Test
    void testAskTurnNeedsTheViewScope() {
        assertThatThrownBy(
            () -> aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.ASK, "thread-1", 0L, new AgUiParameters()))
                .isInstanceOf(AccessDeniedException.class);

        verify(aiHubChatService, never()).findByThreadId(anyString());
    }

    @Test
    void testBuildTurnNeedsTheBuildScope() {
        grantWorkspaceScope("AI_HUB_VIEW");

        when(aiHubChatService.findByThreadId("thread-1")).thenReturn(Optional.empty());

        assertThatThrownBy(
            () -> aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.BUILD, "thread-1", 0L, new AgUiParameters()))
                .isInstanceOf(AccessDeniedException.class);

        verify(userService, never()).getCurrentUser();

        assertThatThrownBy(
            () -> aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.ASK, "thread-1", 0L, new AgUiParameters()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void testWorkflowChatTurnNeedsTheWorkflowViewScopeInEitherMode() {
        grantWorkspaceScope("AI_HUB_VIEW");
        grantWorkspaceScope("AI_HUB_BUILD");

        when(aiHubChatService.findByThreadId("thread-1")).thenReturn(Optional.of(workflowChat(10L)));

        assertThatThrownBy(
            () -> aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.ASK, "thread-1", 0L, new AgUiParameters()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.BUILD, "thread-1", 0L, new AgUiParameters()))
                .isInstanceOf(AccessDeniedException.class);

        verify(userService, never()).getCurrentUser();
    }

    @Test
    void testWorkflowChatBuildTurnNeedsNoBuildScope() {
        grantWorkspaceScope("AI_HUB_VIEW");
        grantWorkspaceScope("WORKFLOW_VIEW");

        when(aiHubChatService.findByThreadId("thread-1")).thenReturn(Optional.of(workflowChat(11L)));

        assertThatThrownBy(
            () -> aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.BUILD, "thread-1", 0L, new AgUiParameters()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void testWorkflowChatTurnStillNeedsTheViewScope() {
        grantWorkspaceScope("WORKFLOW_VIEW");

        when(aiHubChatService.findByThreadId("thread-1")).thenReturn(Optional.of(workflowChat(10L)));

        assertThatThrownBy(
            () -> aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.ASK, "thread-1", 0L, new AgUiParameters()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testWorkflowChatCreationNeedsTheWorkflowViewScope() {
        grantWorkspaceScope("AI_HUB_VIEW");

        assertThatThrownBy(() -> aiHubChatFacade.createWorkflowChat(WORKSPACE_ID, 0, "exec-1", null))
            .isInstanceOf(AccessDeniedException.class);

        verify(aiHubChatService, never()).createWorkflowChat(anyLong(), anyLong(), anyInt(), anyString(), any());
    }

    @Test
    void testWorkflowChatApprovalNeedsTheOwnerAndTheWorkflowViewScope() {
        when(aiHubChatService.getChat(CHAT_ID, WORKSPACE_ID))
            .thenThrow(new NotFoundException("AiHubChat not found", AiHubChatErrorType.CHAT_NOT_FOUND));
        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "AI_HUB_VIEW")).thenReturn(true);
        when(permissionService.isResourceOwner("AiHubChat", CHAT_ID)).thenReturn(true);

        assertThatThrownBy(
            () -> aiHubChatFacade.decideWorkflowChatApproval(WORKSPACE_ID, CHAT_ID, "token", true, Map.of()))
                .isInstanceOf(AccessDeniedException.class);

        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "WORKFLOW_VIEW")).thenReturn(true);
        when(permissionService.isResourceOwner("AiHubChat", CHAT_ID)).thenReturn(false);

        assertThatThrownBy(
            () -> aiHubChatFacade.decideWorkflowChatApproval(WORKSPACE_ID, CHAT_ID, "token", true, Map.of()))
                .isInstanceOf(AccessDeniedException.class);

        when(permissionService.isResourceOwner("AiHubChat", CHAT_ID)).thenReturn(true);

        assertThatThrownBy(
            () -> aiHubChatFacade.decideWorkflowChatApproval(WORKSPACE_ID, CHAT_ID, "token", true, Map.of()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void testDecideWorkflowChatApprovalIsDeniedForACallerWhoIsNotAPlatformUser() {
        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "AI_HUB_VIEW")).thenReturn(true);
        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "WORKFLOW_VIEW")).thenReturn(true);
        when(permissionService.isResourceOwner("AiHubChat", CHAT_ID)).thenReturn(true);

        authenticateRestrictedPrincipal();

        assertThatThrownBy(
            () -> aiHubChatFacade.decideWorkflowChatApproval(WORKSPACE_ID, CHAT_ID, "token", true, Map.of()))
                .isInstanceOf(AccessDeniedException.class);

        verify(aiHubChatService, never()).getChat(anyLong(), anyLong());
        verifyNoInteractions(webhookBridgeAgent);
    }

    @Test
    void testFollowingWorkflowChatRequestsNeedsTheOwnerAndBothViewScopes() {
        when(aiHubChatService.getChat(CHAT_ID, WORKSPACE_ID))
            .thenThrow(new NotFoundException("AiHubChat not found", AiHubChatErrorType.CHAT_NOT_FOUND));
        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "AI_HUB_VIEW")).thenReturn(true);
        when(permissionService.isResourceOwner("AiHubChat", CHAT_ID)).thenReturn(true);

        assertThatThrownBy(() -> aiHubChatFacade.followWorkflowChatRequests(WORKSPACE_ID, CHAT_ID))
            .isInstanceOf(AccessDeniedException.class);

        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "WORKFLOW_VIEW")).thenReturn(true);
        when(permissionService.isResourceOwner("AiHubChat", CHAT_ID)).thenReturn(false);

        assertThatThrownBy(() -> aiHubChatFacade.followWorkflowChatRequests(WORKSPACE_ID, CHAT_ID))
            .isInstanceOf(AccessDeniedException.class);

        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "AI_HUB_VIEW")).thenReturn(false);
        when(permissionService.isResourceOwner("AiHubChat", CHAT_ID)).thenReturn(true);

        assertThatThrownBy(() -> aiHubChatFacade.followWorkflowChatRequests(WORKSPACE_ID, CHAT_ID))
            .isInstanceOf(AccessDeniedException.class);

        when(permissionService.hasResourceScope(CHAT_ID, "AiHubChat", "AI_HUB_VIEW")).thenReturn(true);

        assertThatThrownBy(() -> aiHubChatFacade.followWorkflowChatRequests(WORKSPACE_ID, CHAT_ID))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    void testRestrictedPrincipalCannotRunATurnEvenWithTheScopes() {
        grantWorkspaceScope("AI_HUB_VIEW");
        grantWorkspaceScope("AI_HUB_BUILD");

        authenticateRestrictedPrincipal();

        assertThatThrownBy(
            () -> aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.BUILD, "thread-1", 0L, new AgUiParameters()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(aiHubToolApprovalRuleFacade::getDefaultToolNames).isInstanceOf(AccessDeniedException.class);

        verify(aiHubChatService, never()).findByThreadId(anyString());
        verify(userService, never()).getCurrentUser();
    }

    @Test
    void testAttachNeedsTheViewScopeOnTheThreadsWorkspace() {
        assertThatThrownBy(() -> aiHubChatFacade.attachTurn("thread-1", "run-1"))
            .isInstanceOf(AccessDeniedException.class);

        when(permissionService.hasResourceScope("thread-1", "AiHubChatThread", "AI_HUB_VIEW")).thenReturn(true);

        assertThatThrownBy(() -> aiHubChatFacade.attachTurn("thread-1", "run-1"))
            .isInstanceOf(NotFoundException.class);

        verify(aiHubChatService).findByThreadIdAndUserId("thread-1", 10L);
    }

    @Test
    void testAttachToAWorkflowChatNeedsTheWorkflowViewScope() {
        when(permissionService.hasResourceScope("thread-1", "AiHubChatThread", "AI_HUB_VIEW")).thenReturn(true);
        when(aiHubChatService.findByThreadId("thread-1")).thenReturn(Optional.of(workflowChat(10L)));

        assertThatThrownBy(() -> aiHubChatFacade.attachTurn("thread-1", "run-1"))
            .isInstanceOf(AccessDeniedException.class);

        when(permissionService.hasResourceScope("thread-1", "AiHubChatThread", "WORKFLOW_VIEW")).thenReturn(true);

        assertThatThrownBy(() -> aiHubChatFacade.attachTurn("thread-1", "run-1"))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    void testRestrictedPrincipalCannotAttachToAThread() {
        when(permissionService.hasResourceScope("thread-1", "AiHubChatThread", "AI_HUB_VIEW")).thenReturn(true);

        authenticateRestrictedPrincipal();

        assertThatThrownBy(() -> aiHubChatFacade.attachTurn("thread-1", "run-1"))
            .isInstanceOf(AccessDeniedException.class);

        verify(aiHubChatService, never()).findByThreadIdAndUserId(anyString(), anyLong());
    }

    @Test
    void testArtifactDeleteNeedsTheArtifactOwner() {
        when(permissionService.hasResourceScope(5L, "AiHubChatArtifact", "AI_HUB_VIEW")).thenReturn(true);

        assertThatThrownBy(() -> aiHubChatArtifactFacade.deleteArtifact(WORKSPACE_ID, 5L))
            .isInstanceOf(AccessDeniedException.class);

        verify(aiHubChatArtifactService, never()).delete(anyLong(), anyLong());

        when(permissionService.isResourceOwner("AiHubChatArtifact", 5L)).thenReturn(true);

        aiHubChatArtifactFacade.deleteArtifact(WORKSPACE_ID, 5L);

        verify(aiHubChatArtifactService).delete(5L, WORKSPACE_ID);
    }

    @Test
    void testRuleReadsNeedTheViewScope() {
        assertThatThrownBy(() -> aiHubToolApprovalRuleFacade.getRules(WORKSPACE_ID))
            .isInstanceOf(AccessDeniedException.class);

        verify(aiHubToolApprovalRuleService, never()).getRules(anyLong());
    }

    @Test
    void testRuleWritesNeedATenantAdmin() {
        grantWorkspaceScope("AI_HUB_VIEW");
        grantWorkspaceScope("AI_HUB_BUILD");

        assertThatThrownBy(
            () -> aiHubToolApprovalRuleFacade.createRule(
                WORKSPACE_ID, "deleteProject", AiHubToolApprovalRule.Mode.EXEMPT))
                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubToolApprovalRuleFacade.deleteRule(WORKSPACE_ID, 42L))
            .isInstanceOf(AccessDeniedException.class);

        verify(aiHubToolApprovalRuleService, never()).save(any());
        verify(aiHubToolApprovalRuleService, never()).delete(anyLong(), anyLong());
    }

    @Test
    void testRuleWritesAreAllowedForATenantAdmin() {
        when(permissionService.isTenantAdmin()).thenReturn(true);

        aiHubToolApprovalRuleFacade.deleteRule(WORKSPACE_ID, 42L);

        verify(aiHubToolApprovalRuleService).delete(WORKSPACE_ID, 42L);
    }

    @Test
    void testDisabledToolsNeedTheViewScope() {
        assertThatThrownBy(() -> aiHubDisabledToolFacade.getDisabledTools(WORKSPACE_ID, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubDisabledToolFacade.updateEnabled(WORKSPACE_ID, null, "slack", null, false))
            .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(aiHubDisabledToolService);
    }

    @Test
    void testDisabledToolsAreThoseOfTheCurrentUser() {
        grantWorkspaceScope("AI_HUB_VIEW");

        aiHubDisabledToolFacade.getDisabledTools(WORKSPACE_ID, null);
        aiHubDisabledToolFacade.updateEnabled(WORKSPACE_ID, null, "slack", " ", false);

        verify(aiHubDisabledToolService).getDisabledTools(10L, WORKSPACE_ID, null);
        verify(aiHubDisabledToolService).updateEnabled(10L, WORKSPACE_ID, null, "slack", null, false);
    }

    private static AiHubChat workflowChat(long ownerUserId) {
        AiHubChat aiHubChat = new AiHubChat(ownerUserId);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setThreadId("thread-1");
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        return aiHubChat;
    }

    private void grantWorkspaceScope(String scope) {
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", scope)).thenReturn(true);
    }

    private static void authenticateRestrictedPrincipal() {
        RestrictedAuthentication restrictedAuthentication = mock(RestrictedAuthentication.class);

        when(restrictedAuthentication.isAuthenticated()).thenReturn(true);

        authenticate(restrictedAuthentication);
    }

    private static void authenticate(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }

    private interface RestrictedAuthentication extends Authentication, NonPlatformUserAuthentication {
    }

    @Configuration
    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    @Import({
        AiHubChatArtifactFacadeImpl.class, AiHubChatFacadeImpl.class, AiHubDisabledToolFacadeImpl.class,
        AiHubToolApprovalRuleFacadeImpl.class,
        AiHubTurnSecurity.class, PlatformUserSecurity.class
    })
    static class MethodSecurityTestConfiguration {

        @Bean
        AiHubChatArtifactService chatArtifactService() {
            return mock(AiHubChatArtifactService.class);
        }

        @Bean
        AiHubChatService chatService() {
            return mock(AiHubChatService.class);
        }

        @Bean
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }

        @Bean
        AiHubToolApprovalPolicy toolApprovalPolicy() {
            return mock(AiHubToolApprovalPolicy.class);
        }

        @Bean
        AiHubDisabledToolService disabledToolService() {
            return mock(AiHubDisabledToolService.class);
        }

        @Bean
        AiHubToolApprovalRuleService ruleService() {
            return mock(AiHubToolApprovalRuleService.class);
        }

        @Bean
        AiHubChatStreamer chatStreamer() {
            return mock(AiHubChatStreamer.class);
        }

        @Bean
        AiHubChatTitleGenerator chatTitleGenerator() {
            return mock(AiHubChatTitleGenerator.class);
        }

        @Bean
        PropertyService propertyService() {
            return mock(PropertyService.class);
        }

        @Bean
        InFlightAiHubRunRegistry inFlightRunRegistry() {
            return new InFlightAiHubRunRegistry();
        }

        @Bean
        AiHubAgents aiHubAgents() {
            return new AiHubAgents(List.of(agent(Mode.ASK), agent(Mode.BUILD)));
        }

        @Bean
        AiHubToolApprovalService toolApprovalService() {
            return mock(AiHubToolApprovalService.class);
        }

        private static AiHubSpringAIAgent agent(Mode mode) {
            AiHubSpringAIAgent aiHubSpringAIAgent = mock(AiHubSpringAIAgent.class);

            when(aiHubSpringAIAgent.getMode()).thenReturn(mode);

            return aiHubSpringAIAgent;
        }

        @Bean
        UserService userService() {
            User user = mock(User.class);

            when(user.getId()).thenReturn(10L);

            UserService userService = mock(UserService.class);

            when(userService.getCurrentUser()).thenReturn(user);

            return userService;
        }

        @Bean
        ProjectDeploymentFacade projectDeploymentFacade() {
            return mock(ProjectDeploymentFacade.class);
        }

        @Bean
        WebhookBridgeAgent webhookBridgeAgent() {
            return mock(WebhookBridgeAgent.class);
        }

        @Bean
        WorkflowChatRequestFollower workflowChatRequestFollower() {
            return mock(WorkflowChatRequestFollower.class);
        }
    }
}
