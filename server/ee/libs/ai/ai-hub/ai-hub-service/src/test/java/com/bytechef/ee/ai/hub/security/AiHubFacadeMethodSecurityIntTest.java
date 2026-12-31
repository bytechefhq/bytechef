/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.security.WorkspaceOwnershipResolver;
import com.bytechef.automation.configuration.service.CurrentUserResolverImpl;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubChatTitleGenerator;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.agent.WorkflowChatRequestFollower;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.facade.AiHubChatArtifactFacade;
import com.bytechef.ee.ai.hub.facade.AiHubChatArtifactFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubDisabledToolFacade;
import com.bytechef.ee.ai.hub.facade.AiHubDisabledToolFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacade;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacadeImpl;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubDisabledToolRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import com.bytechef.platform.security.web.expression.PlatformUserSecurity;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubFacadeMethodSecurityIntTest.MethodSecurityIntTestConfiguration.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
class AiHubFacadeMethodSecurityIntTest {

    private static final String OTHER_LOGIN = "other";
    private static final long OTHER_USER_ID = 11L;
    private static final String THREAD_ID = "thread-1";
    private static final String USER_LOGIN = "user";
    private static final long USER_ID = 10L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiHubChatArtifactFacade aiHubChatArtifactFacade;

    @Autowired
    private AiHubChatArtifactRepository aiHubChatArtifactRepository;

    @Autowired
    private AiHubChatFacade aiHubChatFacade;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubDisabledToolFacade aiHubDisabledToolFacade;

    @Autowired
    private AiHubDisabledToolRepository aiHubDisabledToolRepository;

    @Autowired
    private AiHubToolApprovalRuleFacade aiHubToolApprovalRuleFacade;

    @Autowired
    private AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    @MockitoBean
    private ProjectDeploymentFacade projectDeploymentFacade;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private WebhookBridgeAgent webhookBridgeAgent;

    @MockitoBean
    private WorkflowChatRequestFollower workflowChatRequestFollower;

    @MockitoBean
    private WorkspaceScopeCache workspaceScopeCache;

    private final Set<String> workspaceScopes = new HashSet<>();

    @BeforeEach
    void beforeEach() {
        User user = user(USER_ID);
        User otherUser = user(OTHER_USER_ID);

        when(userService.fetchUserByLogin(USER_LOGIN)).thenReturn(Optional.of(user));
        when(userService.fetchUserByLogin(OTHER_LOGIN)).thenReturn(Optional.of(otherUser));
        when(userService.getCurrentUser()).thenAnswer(
            invocation -> SecurityUtils.fetchCurrentUserLogin()
                .flatMap(userService::fetchUserByLogin)
                .orElseThrow());
        when(workspaceScopeCache.getWorkspaceScopes(anyLong(), eq(WORKSPACE_ID))).thenReturn(workspaceScopes);

        authenticate(new TestingAuthenticationToken(USER_LOGIN, "password", "ROLE_USER"));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        aiHubChatArtifactRepository.deleteAll();
        aiHubChatRepository.deleteAll();
        aiHubDisabledToolRepository.deleteAll();
        aiHubToolApprovalRuleRepository.deleteAll();
    }

    @Test
    void testChatReadsAreDeniedWithoutTheViewScope() {
        AiHubChat aiHubChat = saveChat(USER_ID, AiHubChatKind.STANDARD);

        assertThatThrownBy(() -> aiHubChatFacade.getChats(WORKSPACE_ID, 0, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatFacade.getChatMessages(WORKSPACE_ID, aiHubChat.getId()))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testChatListIsAllowedWithTheViewScope() {
        AiHubChat aiHubChat = saveChat(USER_ID, AiHubChatKind.STANDARD);

        workspaceScopes.add("AI_HUB_VIEW");

        assertThat(aiHubChatFacade.getChats(WORKSPACE_ID, 0, null)).extracting(AiHubChat::getId)
            .containsExactly(aiHubChat.getId());

        authenticate(new TestingAuthenticationToken(OTHER_LOGIN, "password", "ROLE_USER"));

        assertThat(aiHubChatFacade.getChats(WORKSPACE_ID, 0, null)).isEmpty();
    }

    @Test
    void testChatReadsNeedTheChatOwner() {
        AiHubChat aiHubChat = saveChat(USER_ID, AiHubChatKind.STANDARD);

        workspaceScopes.add("AI_HUB_VIEW");

        assertThat(aiHubChatFacade.getChatMessages(WORKSPACE_ID, aiHubChat.getId())).isEmpty();

        authenticate(new TestingAuthenticationToken(OTHER_LOGIN, "password", "ROLE_USER"));

        assertThatThrownBy(() -> aiHubChatFacade.getChatMessages(WORKSPACE_ID, aiHubChat.getId()))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testAskTurnNeedsTheViewScope() {
        assertThatThrownBy(() -> startTurn(Mode.ASK)).isInstanceOf(AccessDeniedException.class);

        workspaceScopes.add("AI_HUB_VIEW");

        assertThatThrownBy(() -> startTurn(Mode.ASK)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void testBuildTurnNeedsTheBuildScope() {
        workspaceScopes.add("AI_HUB_VIEW");

        assertThatThrownBy(() -> startTurn(Mode.BUILD)).isInstanceOf(AccessDeniedException.class);

        workspaceScopes.add("AI_HUB_BUILD");

        assertThatThrownBy(() -> startTurn(Mode.BUILD)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void testWorkflowChatTurnNeedsTheWorkflowViewScopeInEitherMode() {
        saveChat(USER_ID, AiHubChatKind.WORKFLOW_CHAT);

        workspaceScopes.addAll(List.of("AI_HUB_BUILD", "AI_HUB_VIEW"));

        assertThatThrownBy(() -> startTurn(Mode.ASK)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> startTurn(Mode.BUILD)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testWorkflowChatBuildTurnNeedsNoBuildScope() {
        saveChat(OTHER_USER_ID, AiHubChatKind.WORKFLOW_CHAT);

        workspaceScopes.addAll(List.of("AI_HUB_VIEW", "WORKFLOW_VIEW"));

        assertThatThrownBy(() -> startTurn(Mode.BUILD)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void testWorkflowChatTurnStillNeedsTheViewScope() {
        saveChat(USER_ID, AiHubChatKind.WORKFLOW_CHAT);

        workspaceScopes.add("WORKFLOW_VIEW");

        assertThatThrownBy(() -> startTurn(Mode.ASK)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testWorkflowChatCreationNeedsTheWorkflowViewScope() {
        workspaceScopes.add("AI_HUB_VIEW");

        assertThatThrownBy(() -> aiHubChatFacade.createWorkflowChat(WORKSPACE_ID, 0, "exec-1", null))
            .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(projectDeploymentFacade);

        assertThat(aiHubChatRepository.count()).isZero();
    }

    @Test
    void testWorkflowChatApprovalNeedsTheOwnerAndTheWorkflowViewScope() {
        AiHubChat aiHubChat = saveChat(USER_ID, AiHubChatKind.STANDARD);

        workspaceScopes.add("AI_HUB_VIEW");

        assertThatThrownBy(() -> decideWorkflowChatApproval(aiHubChat)).isInstanceOf(AccessDeniedException.class);

        workspaceScopes.add("WORKFLOW_VIEW");

        assertThatThrownBy(() -> decideWorkflowChatApproval(aiHubChat)).isInstanceOf(NotFoundException.class);

        authenticate(new TestingAuthenticationToken(OTHER_LOGIN, "password", "ROLE_USER"));

        assertThatThrownBy(() -> decideWorkflowChatApproval(aiHubChat)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testDecideWorkflowChatApprovalIsDeniedForACallerWhoIsNotAPlatformUser() {
        AiHubChat aiHubChat = saveChat(USER_ID, AiHubChatKind.WORKFLOW_CHAT);

        workspaceScopes.addAll(List.of("AI_HUB_VIEW", "WORKFLOW_VIEW"));

        authenticateRestrictedPrincipal();

        assertThatThrownBy(() -> decideWorkflowChatApproval(aiHubChat)).isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(webhookBridgeAgent);
    }

    @Test
    void testFollowingWorkflowChatRequestsNeedsTheOwnerAndBothViewScopes() {
        AiHubChat aiHubChat = saveChat(USER_ID, AiHubChatKind.WORKFLOW_CHAT);

        workspaceScopes.add("AI_HUB_VIEW");

        assertThatThrownBy(() -> followWorkflowChatRequests(aiHubChat)).isInstanceOf(AccessDeniedException.class);

        workspaceScopes.clear();
        workspaceScopes.add("WORKFLOW_VIEW");

        assertThatThrownBy(() -> followWorkflowChatRequests(aiHubChat)).isInstanceOf(AccessDeniedException.class);

        workspaceScopes.add("AI_HUB_VIEW");

        authenticate(new TestingAuthenticationToken(OTHER_LOGIN, "password", "ROLE_USER"));

        assertThatThrownBy(() -> followWorkflowChatRequests(aiHubChat)).isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(workflowChatRequestFollower);

        authenticate(new TestingAuthenticationToken(USER_LOGIN, "password", "ROLE_USER"));

        followWorkflowChatRequests(aiHubChat);

        verify(workflowChatRequestFollower).follow(THREAD_ID);
    }

    @Test
    void testRestrictedPrincipalCannotRunATurnEvenWithTheScopes() {
        saveChat(USER_ID, AiHubChatKind.STANDARD);

        workspaceScopes.addAll(List.of("AI_HUB_BUILD", "AI_HUB_VIEW"));

        authenticateRestrictedPrincipal();

        assertThatThrownBy(() -> startTurn(Mode.BUILD)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(aiHubToolApprovalRuleFacade::getDefaultToolNames).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testAttachNeedsTheViewScopeOnTheThreadsWorkspace() {
        saveChat(USER_ID, AiHubChatKind.STANDARD);

        assertThatThrownBy(this::attachTurn).isInstanceOf(AccessDeniedException.class);

        workspaceScopes.add("AI_HUB_VIEW");

        assertThatThrownBy(this::attachTurn).isInstanceOf(NotFoundException.class)
            .hasMessageContaining("No in-flight run");

        authenticate(new TestingAuthenticationToken(OTHER_LOGIN, "password", "ROLE_USER"));

        assertThatThrownBy(this::attachTurn).isInstanceOf(NotFoundException.class)
            .hasMessageContaining("Unknown thread");
    }

    @Test
    void testAttachToAWorkflowChatNeedsTheWorkflowViewScope() {
        saveChat(USER_ID, AiHubChatKind.WORKFLOW_CHAT);

        workspaceScopes.add("AI_HUB_VIEW");

        assertThatThrownBy(this::attachTurn).isInstanceOf(AccessDeniedException.class);

        workspaceScopes.add("WORKFLOW_VIEW");

        assertThatThrownBy(this::attachTurn).isInstanceOf(NotFoundException.class);
    }

    @Test
    void testRestrictedPrincipalCannotAttachToAThread() {
        saveChat(USER_ID, AiHubChatKind.STANDARD);

        workspaceScopes.add("AI_HUB_VIEW");

        authenticateRestrictedPrincipal();

        assertThatThrownBy(this::attachTurn).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testArtifactDeleteNeedsTheArtifactOwner() {
        AiHubChat aiHubChat = saveChat(USER_ID, AiHubChatKind.STANDARD);

        AiHubChatArtifact aiHubChatArtifact = saveArtifact(aiHubChat);

        workspaceScopes.add("AI_HUB_VIEW");

        authenticate(new TestingAuthenticationToken(OTHER_LOGIN, "password", "ROLE_USER"));

        assertThatThrownBy(() -> aiHubChatArtifactFacade.deleteArtifact(WORKSPACE_ID, aiHubChatArtifact.getId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(aiHubChatArtifactRepository.existsById(aiHubChatArtifact.getId())).isTrue();

        authenticate(new TestingAuthenticationToken(USER_LOGIN, "password", "ROLE_USER"));

        aiHubChatArtifactFacade.deleteArtifact(WORKSPACE_ID, aiHubChatArtifact.getId());

        assertThat(aiHubChatArtifactRepository.existsById(aiHubChatArtifact.getId())).isFalse();
    }

    @Test
    void testRuleReadsNeedTheViewScope() {
        AiHubToolApprovalRule aiHubToolApprovalRule = saveRule();

        assertThatThrownBy(() -> aiHubToolApprovalRuleFacade.getRules(WORKSPACE_ID))
            .isInstanceOf(AccessDeniedException.class);

        workspaceScopes.add("AI_HUB_VIEW");

        assertThat(aiHubToolApprovalRuleFacade.getRules(WORKSPACE_ID)).extracting(AiHubToolApprovalRule::getId)
            .containsExactly(aiHubToolApprovalRule.getId());
    }

    @Test
    void testRuleWritesNeedATenantAdmin() {
        AiHubToolApprovalRule aiHubToolApprovalRule = saveRule();

        workspaceScopes.addAll(List.of("AI_HUB_BUILD", "AI_HUB_VIEW"));

        assertThatThrownBy(
            () -> aiHubToolApprovalRuleFacade.createRule(
                WORKSPACE_ID, "deleteWorkflow", AiHubToolApprovalRule.Mode.EXEMPT))
                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubToolApprovalRuleFacade.deleteRule(WORKSPACE_ID, aiHubToolApprovalRule.getId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(aiHubToolApprovalRuleRepository.findAll()).extracting(AiHubToolApprovalRule::getId)
            .containsExactly(aiHubToolApprovalRule.getId());
    }

    @Test
    void testRuleWritesAreAllowedForATenantAdmin() {
        AiHubToolApprovalRule aiHubToolApprovalRule = saveRule();

        authenticate(new TestingAuthenticationToken(USER_LOGIN, "password", "ROLE_ADMIN"));

        aiHubToolApprovalRuleFacade.deleteRule(WORKSPACE_ID, aiHubToolApprovalRule.getId());

        assertThat(aiHubToolApprovalRuleRepository.count()).isZero();
    }

    @Test
    void testDisabledToolsNeedTheViewScope() {
        assertThatThrownBy(() -> aiHubDisabledToolFacade.getDisabledTools(WORKSPACE_ID, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubDisabledToolFacade.updateEnabled(WORKSPACE_ID, null, "slack", null, false))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(aiHubDisabledToolRepository.count()).isZero();
    }

    @Test
    void testDisabledToolsAreThoseOfTheCurrentUser() {
        workspaceScopes.add("AI_HUB_VIEW");

        aiHubDisabledToolFacade.updateEnabled(WORKSPACE_ID, null, "slack", " ", false);

        assertThat(aiHubDisabledToolFacade.getDisabledTools(WORKSPACE_ID, null)).singleElement()
            .satisfies(aiHubDisabledTool -> {
                assertThat(aiHubDisabledTool.getUserId()).isEqualTo(USER_ID);
                assertThat(aiHubDisabledTool.getComponentName()).isEqualTo("slack");
                assertThat(aiHubDisabledTool.getToolName()).isNull();
            });

        authenticate(new TestingAuthenticationToken(OTHER_LOGIN, "password", "ROLE_USER"));

        List<AiHubDisabledTool> otherDisabledTools = aiHubDisabledToolFacade.getDisabledTools(WORKSPACE_ID, null);

        assertThat(otherDisabledTools).isEmpty();
    }

    private void attachTurn() {
        aiHubChatFacade.attachTurn(THREAD_ID, "run-1");
    }

    private static void authenticate(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }

    private static void authenticateRestrictedPrincipal() {
        RestrictedAuthentication restrictedAuthentication = mock(RestrictedAuthentication.class);

        when(restrictedAuthentication.getName()).thenReturn(USER_LOGIN);
        when(restrictedAuthentication.getPrincipal()).thenReturn(USER_LOGIN);
        when(restrictedAuthentication.isAuthenticated()).thenReturn(true);

        authenticate(restrictedAuthentication);
    }

    private void decideWorkflowChatApproval(AiHubChat aiHubChat) {
        aiHubChatFacade.decideWorkflowChatApproval(WORKSPACE_ID, aiHubChat.getId(), "token", true, Map.of());
    }

    private void followWorkflowChatRequests(AiHubChat aiHubChat) {
        aiHubChatFacade.followWorkflowChatRequests(WORKSPACE_ID, aiHubChat.getId());
    }

    private AiHubChatArtifact saveArtifact(AiHubChat aiHubChat) {
        AiHubChatArtifact aiHubChatArtifact = new AiHubChatArtifact();

        aiHubChatArtifact.setAction(AiHubChatArtifactAction.REFERENCED);
        aiHubChatArtifact.setArtifactId("workflow-1");
        aiHubChatArtifact.setArtifactName("Workflow");
        aiHubChatArtifact.setChatId(aiHubChat.getId());
        aiHubChatArtifact.setCreatedAt(LocalDateTime.now());
        aiHubChatArtifact.setType(AiHubChatArtifactType.WORKFLOW);

        return aiHubChatArtifactRepository.save(aiHubChatArtifact);
    }

    private AiHubChat saveChat(long userId, AiHubChatKind aiHubChatKind) {
        AiHubChat aiHubChat = new AiHubChat(userId);

        aiHubChat.setCreatedAt(LocalDateTime.now());
        aiHubChat.setKind(aiHubChatKind);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setUpdatedAt(LocalDateTime.now());
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        if (aiHubChatKind == AiHubChatKind.WORKFLOW_CHAT) {
            aiHubChat.setWorkflowExecutionId("exec-1");
        }

        return aiHubChatRepository.save(aiHubChat);
    }

    private AiHubToolApprovalRule saveRule() {
        AiHubToolApprovalRule aiHubToolApprovalRule = new AiHubToolApprovalRule();

        aiHubToolApprovalRule.setMode(AiHubToolApprovalRule.Mode.REQUIRE);
        aiHubToolApprovalRule.setToolName("deleteProject");
        aiHubToolApprovalRule.setWorkspaceId(WORKSPACE_ID);

        return aiHubToolApprovalRuleRepository.save(aiHubToolApprovalRule);
    }

    private void startTurn(Mode mode) {
        aiHubChatFacade.startTurn(WORKSPACE_ID, mode, THREAD_ID, 0L, new AgUiParameters());
    }

    private static User user(long id) {
        User user = mock(User.class);

        when(user.getId()).thenReturn(id);

        return user;
    }

    private interface RestrictedAuthentication extends Authentication, NonPlatformUserAuthentication {
    }

    @Configuration
    @EnableMethodSecurity
    @Import({
        AiHubChatArtifactFacadeImpl.class, AiHubChatArtifactOwnershipResolver.class,
        AiHubChatArtifactServiceImpl.class, AiHubChatFacadeImpl.class, AiHubChatOwnershipResolver.class,
        AiHubChatServiceImpl.class, AiHubChatThreadOwnershipResolver.class, AiHubDisabledToolFacadeImpl.class,
        AiHubDisabledToolServiceImpl.class, AiHubIntTestConfiguration.class, AiHubToolApprovalRuleFacadeImpl.class,
        AiHubToolApprovalRuleServiceImpl.class, AiHubToolApprovalServiceImpl.class, AiHubTurnSecurity.class,
        CurrentUserResolverImpl.class, PermissionServiceImpl.class, PlatformUserSecurity.class,
        WorkspaceOwnershipResolver.class
    })
    static class MethodSecurityIntTestConfiguration {

        @Bean
        AiHubAgents aiHubAgents() {
            return new AiHubAgents(List.of(agent(Mode.ASK), agent(Mode.BUILD)));
        }

        @Bean
        AiHubChatStreamer aiHubChatStreamer() {
            return mock(AiHubChatStreamer.class);
        }

        @Bean
        AiHubChatTitleGenerator aiHubChatTitleGenerator() {
            return mock(AiHubChatTitleGenerator.class);
        }

        @Bean
        AiHubSessionMemory aiHubSessionMemory() {
            return new AiHubSessionMemory(
                InMemorySessionRepository.builder()
                    .build(),
                null);
        }

        @Bean
        AiHubToolApprovalPolicy aiHubToolApprovalPolicy() {
            return mock(AiHubToolApprovalPolicy.class);
        }

        @Bean
        DataTableService dataTableService() {
            return mock(DataTableService.class);
        }

        @Bean
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry() {
            return new InFlightAiHubRunRegistry();
        }

        @Bean
        PermissionScopeRegistry permissionScopeRegistry() {
            return new PermissionScopeRegistry(List.of());
        }

        @Bean
        ProjectService projectService() {
            return mock(ProjectService.class);
        }

        @Bean
        ProjectWorkflowService projectWorkflowService() {
            return mock(ProjectWorkflowService.class);
        }

        @Bean
        PropertyService propertyService() {
            return mock(PropertyService.class);
        }

        @Bean
        WebhookResumeRegistry webhookResumeRegistry() {
            return mock(WebhookResumeRegistry.class);
        }

        @Bean
        WorkspaceUserRepository workspaceUserRepository() {
            return mock(WorkspaceUserRepository.class);
        }

        private static AiHubSpringAIAgent agent(Mode mode) {
            AiHubSpringAIAgent aiHubSpringAIAgent = mock(AiHubSpringAIAgent.class);

            when(aiHubSpringAIAgent.getMode()).thenReturn(mode);

            return aiHubSpringAIAgent;
        }
    }
}
