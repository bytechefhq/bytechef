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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.message.BaseMessage;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubContinuationStarter;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGateToolCallback;
import com.bytechef.ee.ai.hub.tool.AiHubClusterElementToolCallbacks;
import com.bytechef.ee.ai.hub.tool.ClusterElementToolCallback;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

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
public class AiHubToolApprovalFacadeIntTest {

    private static final String ARGUMENTS = "{\"projectDeploymentId\":5}";
    private static final long CHAT_OWNER_ID = 3L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final String OWNER_LOGIN = "owner";
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long STRANGER_ID = 4L;
    private static final String STRANGER_LOGIN = "stranger";
    private static final String THREAD_ID = "thread-1";
    private static final String TOOL_NAME = "deleteProjectDeployment";
    private static final long WORKSPACE_ID = 7L;

    private final Clock clock = Clock.fixed(Instant.parse("2026-09-02T00:00:00Z"), ZoneOffset.UTC);

    @Autowired
    private AiHubToolApprovalRepository approvalRepository;

    @Autowired
    private AiHubChatRepository chatRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubToolApprovalServiceImpl approvalService;
    private AiHubSpringAIAgent askAgent;
    private AiHubSpringAIAgent buildAgent;
    private AiHubChat chat;
    private AiHubChatServiceImpl chatService;
    private AiHubClusterElementToolCallbacks clusterElementToolCallbacks;
    private AiHubToolApprovalFacadeImpl facade;
    private List<AiHubGlobalToolCatalog> globalToolCatalogs;
    private ToolCallback gatedDelegate;
    private InFlightAiHubRunRegistry inFlightRunRegistry;
    private SecurityContextRehydrator securityContextRehydrator;
    private AiHubSessionMemory sessionMemory;
    private UserService userService;

    @BeforeEach
    public void beforeEach() {
        approvalService = new AiHubToolApprovalServiceImpl(approvalRepository);
        askAgent = mock(AiHubSpringAIAgent.class);
        buildAgent = mock(AiHubSpringAIAgent.class);
        gatedDelegate = callback(TOOL_NAME);
        globalToolCatalogs = new ArrayList<>();
        inFlightRunRegistry = new InFlightAiHubRunRegistry();
        sessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
            .build(), null);
        userService = mock(UserService.class);

        when(askAgent.getAgentId()).thenReturn("ai_hub_ask");
        when(askAgent.getMode()).thenReturn(Mode.ASK);
        when(askAgent.getUnwrappedToolCallbacks()).thenReturn(List.of());
        when(buildAgent.getAgentId()).thenReturn("ai_hub_build");
        when(buildAgent.getMode()).thenReturn(Mode.BUILD);
        when(buildAgent.getUnwrappedToolCallbacks()).thenReturn(List.of(gatedDelegate));

        User owner = user(CHAT_OWNER_ID, OWNER_LOGIN);

        when(userService.getCurrentUser()).thenReturn(owner);
        when(userService.fetchUser(CHAT_OWNER_ID)).thenReturn(Optional.of(owner));

        securityContextRehydrator = new SecurityContextRehydrator(userService, mock(AuthorityService.class));

        chatService = new AiHubChatServiceImpl(
            chatRepository, approvalService, sessionMemory, inFlightRunRegistry, transactionManager,
            mock(WebhookResumeRegistry.class), mock(ApplicationEventPublisher.class));

        chat = chatRepository.save(buildChat());

        sessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(THREAD_ID)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());

        facade = newFacade(approvalService);

        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken(OWNER_LOGIN, "n/a", List.of()));
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        approvalRepository.deleteAll();
        chatRepository.deleteAll();
    }

    @Test
    public void testTenantAdminWhoIsNotTheOwnerCannotResolve() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        User admin = user(STRANGER_ID, STRANGER_LOGIN);

        when(userService.getCurrentUser()).thenReturn(admin);

        assertThatThrownBy(() -> facade.resolve(WORKSPACE_ID, approval.getId(), true, null))
            .isInstanceOf(ForbiddenException.class);

        AiHubToolApproval persistedApproval = getApproval(approval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persistedApproval.getVersion()).isEqualTo(approval.getVersion());

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testResolveInAnotherWorkspaceIsNotFound() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        assertThatThrownBy(() -> facade.resolve(OTHER_WORKSPACE_ID, approval.getId(), true, null))
            .isInstanceOf(NotFoundException.class);

        assertThat(getApproval(approval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);

        verify(gatedDelegate, never()).call(anyString(), any());
    }

    @Test
    public void testApprovalWhoseToolCallWasTruncatedIsSupersededAndNeverExecutes() {
        AiHubToolApproval approval = buildPendingApproval(TOOL_NAME, "BUILD");

        approval.setToolCallId("call-gated");

        AiHubToolApproval savedApproval = approvalRepository.save(approval);

        assertThatThrownBy(() -> facade.resolve(WORKSPACE_ID, savedApproval.getId(), true, null))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("no longer");

        assertThat(getApproval(savedApproval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testExpiredApprovalNeverExecutes() {
        AiHubToolApproval approval = buildPendingApproval(TOOL_NAME, "BUILD");

        approval.setExpiresAt(Instant.now(clock)
            .minusSeconds(1));

        AiHubToolApproval savedApproval = approvalRepository.save(approval);

        appendToolCall(TOOL_NAME, ARGUMENTS);

        assertThatThrownBy(() -> facade.resolve(WORKSPACE_ID, savedApproval.getId(), true, null))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("expired");

        AiHubToolApproval persistedApproval = getApproval(savedApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.EXPIRED);
        assertThat(persistedApproval.getDecidedByUserId()).isNull();

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testResolvingTwiceExecutesTheToolOnce() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenReturn("{\"deleted\":true}");

        facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThatThrownBy(() -> facade.resolve(WORKSPACE_ID, approval.getId(), true, null))
            .isInstanceOf(ConflictException.class);

        verify(gatedDelegate, times(1)).call(anyString(), any());
    }

    @Test
    public void testConcurrentResolveTranslatesOptimisticLockFailureToNotFound() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        AiHubToolApprovalFacadeImpl staleReadFacade = newFacade(
            new ConcurrentlyResolvedApprovalService(approvalRepository));

        assertThatThrownBy(() -> staleReadFacade.resolve(WORKSPACE_ID, approval.getId(), true, null))
            .isInstanceOf(NotFoundException.class);

        assertThat(getApproval(approval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.REJECTED);

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testRejectRecordsDecisionAndStartsContinuationWithoutExecuting() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(
            WORKSPACE_ID, approval.getId(), false, "not now");

        AiHubToolApproval persistedApproval = getApproval(approval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.REJECTED);
        assertThat(persistedApproval.getDecidedByUserId()).isEqualTo(CHAT_OWNER_ID);
        assertThat(persistedApproval.getComment()).isEqualTo("not now");
        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.REJECTED);
        assertThat(resolution.runId()).isNotNull();

        verify(gatedDelegate, never()).call(anyString(), any());

        RunAgentParameters continuationParameters = capturedParameters(buildAgent);

        assertThat(continuationParameters.getRunId()).isEqualTo(resolution.runId());

        String message = continuationMessage(continuationParameters);

        assertThat(message).startsWith(
            AiHubContinuationStarter.CONTINUATION_PREFIX + approval.getId() + " rejected]");
        assertThat(message).contains("Comment: not now");
    }

    @Test
    public void testApprovePinnedToolActuallyExecutesWithTheStoredArguments() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenReturn("{\"deleted\":true}");

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(resolution.approval()
            .getExecutionError()).isNull();

        AiHubToolApproval persistedApproval = getApproval(approval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(persistedApproval.getExecutionError()).isNull();

        verify(gatedDelegate).call(eq(ARGUMENTS), any());

        assertThat(continuationMessage(capturedParameters(buildAgent))).contains("approved and executed")
            .contains("{\"deleted\":true}");
    }

    @Test
    public void testApproveHoldsTheThreadWhileTheToolRunsAndReleasesItBeforeTheContinuation() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");
        List<Boolean> threadHeldWhileToolRan = new ArrayList<>();

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenAnswer(invocation -> {
            threadHeldWhileToolRan.add(inFlightRunRegistry.isInFlight(THREAD_ID));

            return "{\"deleted\":true}";
        });

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(threadHeldWhileToolRan).containsExactly(true);
        assertThat(resolution.runId()).isNotNull();
        assertThat(capturedParameters(buildAgent).getRunId()).isEqualTo(resolution.runId());
    }

    @Test
    public void testApproveReleasesTheThreadWhenTheDecisionCannotBeSaved() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        AiHubToolApprovalFacadeImpl staleReadFacade = newFacade(
            new ConcurrentlyResolvedApprovalService(approvalRepository));

        assertThatThrownBy(() -> staleReadFacade.resolve(WORKSPACE_ID, approval.getId(), true, null))
            .isInstanceOf(NotFoundException.class);

        assertThat(inFlightRunRegistry.isInFlight(THREAD_ID)).isFalse();

        verify(gatedDelegate, never()).call(anyString(), any());
    }

    @Test
    public void testApproveLooksUpTheToolsOfTheApprovalsMode() {
        ToolCallback askTool = callback("deleteSomething");

        when(askAgent.getUnwrappedToolCallbacks()).thenReturn(List.of(askTool));
        when(askTool.call(anyString(), any())).thenReturn("{}");

        AiHubToolApproval approval = pendingApproval("deleteSomething", "ASK");

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(getApproval(approval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);

        verify(askTool).call(anyString(), any());
        verify(gatedDelegate, never()).call(anyString(), any());
    }

    @Test
    public void testApproveFindsACatalogToolOfTheApprovalsMode() {
        ToolCallback catalogTool = callback("listComponents");

        when(catalogTool.call(anyString(), any())).thenReturn("[]");

        globalToolCatalogs.add(
            new AiHubGlobalToolCatalog(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID, List.of(catalogTool)));

        AiHubToolApproval approval = pendingApproval("listComponents", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);

        verify(catalogTool).call(anyString(), any());
    }

    @Test
    public void testApproveIgnoresTheCatalogOfTheOtherMode() {
        ToolCallback catalogTool = callback("listComponents");

        globalToolCatalogs.add(
            new AiHubGlobalToolCatalog(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, List.of(catalogTool)));

        AiHubToolApproval approval = pendingApproval("listComponents", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);

        verify(catalogTool, never()).call(anyString(), any());
    }

    @Test
    public void testApproveFindsAClusterElementToolThatWritesInBuildMode() {
        ClusterElementToolCallback clusterElementTool = clusterElementToolCallback("slack", "sendMessage");

        when(clusterElementTool.call(anyString(), any())).thenReturn("{\"ok\":true}");

        useClusterElementTool(clusterElementTool);

        AiHubToolApproval approval = pendingApproval("slack_sendMessage", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);

        verify(clusterElementTool).call(anyString(), any());
    }

    @Test
    public void testApproveInAskModeNeverRunsAClusterElementToolThatWrites() {
        ClusterElementToolCallback clusterElementTool = clusterElementToolCallback("slack", "sendMessage");

        useClusterElementTool(clusterElementTool);

        AiHubToolApproval approval = pendingApproval("slack_sendMessage", "ASK");

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);

        verify(clusterElementTool, never()).call(anyString(), any());
    }

    @Test
    public void testApprovedExecutionRunsAsTheRequesterWithTheChatsToolContext() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        List<String> observedLogins = new ArrayList<>();

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenAnswer(invocation -> {
            observedLogins.add(SecurityUtils.getCurrentUserLogin());

            return "{\"deleted\":true}";
        });

        facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(observedLogins).containsExactly(OWNER_LOGIN);

        ArgumentCaptor<ToolContext> toolContextCaptor = ArgumentCaptor.forClass(ToolContext.class);

        verify(gatedDelegate).call(eq(ARGUMENTS), toolContextCaptor.capture());

        Map<String, Object> toolContext = toolContextCaptor.getValue()
            .getContext();

        assertThat(toolContext.get(AgentToolInvocationContext.TOOL_CONTEXT_USER_ID_KEY)).isEqualTo(CHAT_OWNER_ID);
        assertThat(toolContext.get(AgentToolInvocationContext.TOOL_CONTEXT_CONVERSATION_ID_KEY)).isEqualTo(THREAD_ID);
        assertThat(toolContext.get(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY))
            .isEqualTo(WORKSPACE_ID);
        assertThat(toolContext.get(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY)).isEqualTo("BUILD");
    }

    @Test
    public void testApproveWhenTheToolThrowsMarksFailed() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenThrow(new RuntimeException("boom"));

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(resolution.approval()
            .getExecutionError()).isEqualTo("boom");
        assertThat(resolution.runId()).isNotNull();

        AiHubToolApproval persistedApproval = getApproval(approval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(persistedApproval.getExecutionError()).isEqualTo("boom");
        assertThat(continuationMessage(capturedParameters(buildAgent))).contains("approved but the tool failed")
            .contains("Error: boom");
    }

    @Test
    public void testApproveOfAToolNoLongerPinnedMarksFailed() {
        AiHubToolApproval approval = pendingApproval("deleteWorkflow", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(resolution.approval()
            .getExecutionError()).contains("no longer available");

        AiHubToolApproval persistedApproval = getApproval(approval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(persistedApproval.getExecutionError()).contains("no longer available");
    }

    @Test
    public void testContinuationSkippedWhenTheStarterDeclines() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        inFlightRunRegistry.tryStart(THREAD_ID, "another-run")
            .orElseThrow();

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), false, null);

        assertThat(resolution.runId()).isNull();
        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.REJECTED);
        assertThat(getApproval(approval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.REJECTED);

        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testContinuationTurnIsDispatchedAsTheRequester() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken("someone-else", "n/a", List.of()));

        List<String> dispatchLogins = new ArrayList<>();

        when(buildAgent.runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class))).thenAnswer(invocation -> {
            dispatchLogins.add(SecurityUtils.getCurrentUserLogin());

            return null;
        });

        facade.resolve(WORKSPACE_ID, approval.getId(), false, null);

        assertThat(dispatchLogins).containsExactly(OWNER_LOGIN);
    }

    @Test
    public void testRequesterThatCannotBeResolvedFailsClosed() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        when(userService.fetchUser(CHAT_OWNER_ID)).thenReturn(Optional.empty());

        AiHubToolApprovalFacade.Resolution resolution = facade.resolve(WORKSPACE_ID, approval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(resolution.runId()).isNull();
        assertThat(getApproval(approval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testListRequiresAChatOfTheWorkspace() {
        AiHubToolApproval approval = pendingApproval(TOOL_NAME, "BUILD");

        assertThat(facade.list(WORKSPACE_ID, chat.getId())).extracting(AiHubToolApproval::getId)
            .containsExactly(approval.getId());

        assertThatThrownBy(() -> facade.list(OTHER_WORKSPACE_ID, chat.getId())).isInstanceOf(NotFoundException.class);
    }

    private AiHubToolApprovalFacadeImpl newFacade(AiHubToolApprovalServiceImpl aiHubToolApprovalService) {
        AiHubChatStreamer chatStreamer = new AiHubChatStreamer(inFlightRunRegistry, new JsonMapper());

        AiHubAgents agents = new AiHubAgents(List.of(askAgent, buildAgent));

        AiHubContinuationStarter continuationStarter = new AiHubContinuationStarter(
            chatStreamer, inFlightRunRegistry, agents, chatService);

        return new AiHubToolApprovalFacadeImpl(
            aiHubToolApprovalService, chatService, userService, agents, globalToolCatalogProvider(),
            clusterElementToolCallbacksProvider(), continuationStarter,
            securityContextRehydrator, transactionManager, clock);
    }

    private void appendToolCall(String toolName, String arguments) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new ToolCall("call-" + toolName, "function", toolName, arguments)))
            .build();

        sessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .sessionId(THREAD_ID)
                .message(assistantMessage)
                .build());
    }

    private AiHubToolApproval buildPendingApproval(String toolName, String mode) {
        AiHubToolApproval approval = new AiHubToolApproval();

        approval.setChatId(chat.getId());
        approval.setRequestedByUserId(CHAT_OWNER_ID);
        approval.setToolName(toolName);
        approval.setArguments(ARGUMENTS);
        approval.setStatus(AiHubToolApproval.Status.PENDING);
        approval.setMode(mode);
        approval.setExpiresAt(Instant.now(clock)
            .plusSeconds(3600));

        return approval;
    }

    private AiHubToolApproval getApproval(long approvalId) {
        return approvalRepository.findById(approvalId)
            .orElseThrow();
    }

    private void useClusterElementTool(ClusterElementToolCallback clusterElementToolCallback) {
        clusterElementToolCallbacks = new AiHubClusterElementToolCallbacks(
            () -> Map.of(clusterElementToolCallback.getToolName(), clusterElementToolCallback));
    }

    private static ClusterElementToolCallback clusterElementToolCallback(
        String componentName, String clusterElementName) {

        ClusterElementToolCallback clusterElementToolCallback = mock(ClusterElementToolCallback.class);

        when(clusterElementToolCallback.getToolName()).thenReturn(componentName + "_" + clusterElementName);
        when(clusterElementToolCallback.getClusterElementName()).thenReturn(clusterElementName);
        when(clusterElementToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(componentName + "_" + clusterElementName)
                .description(clusterElementName)
                .inputSchema("{}")
                .build());

        return clusterElementToolCallback;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider() {
        ObjectProvider<AiHubClusterElementToolCallbacks> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable()).thenAnswer(invocation -> clusterElementToolCallbacks);

        return objectProvider;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider() {
        ObjectProvider<AiHubGlobalToolCatalog> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.orderedStream()).thenAnswer(invocation -> globalToolCatalogs.stream());

        return objectProvider;
    }

    private AiHubToolApproval pendingApproval(String toolName, String mode) {
        AiHubToolApproval approval = approvalRepository.save(buildPendingApproval(toolName, mode));

        appendToolCall(toolName, ARGUMENTS);

        return approval;
    }

    private static AiHubChat buildChat() {
        AiHubChat chat = new AiHubChat(CHAT_OWNER_ID);

        chat.setThreadId(THREAD_ID);
        chat.setStatus(AiHubChatStatus.ACTIVE);
        chat.setCreatedAt(CREATED_AT);
        chat.setUpdatedAt(CREATED_AT);
        chat.setWorkspaceId(WORKSPACE_ID);

        return chat;
    }

    private static ToolCallback callback(String name) {
        ToolDefinition toolDefinition = mock(ToolDefinition.class);

        when(toolDefinition.name()).thenReturn(name);

        ToolCallback callback = mock(ToolCallback.class);

        when(callback.getToolDefinition()).thenReturn(toolDefinition);

        return callback;
    }

    private static RunAgentParameters capturedParameters(AiHubSpringAIAgent agent) {
        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(agent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

        return parametersCaptor.getValue();
    }

    private static String continuationMessage(RunAgentParameters parameters) {
        List<BaseMessage> messages = parameters.getMessages();

        assertThat(messages).hasSize(1);

        BaseMessage message = messages.getFirst();

        return message.getContent();
    }

    private static User user(long id, String login) {
        User user = new User();

        user.setId(id);
        user.setLogin(login);
        user.setAuthorityIds(List.of());

        return user;
    }

    private static class ConcurrentlyResolvedApprovalService extends AiHubToolApprovalServiceImpl {

        private final AiHubToolApprovalRepository approvalRepository;

        ConcurrentlyResolvedApprovalService(AiHubToolApprovalRepository approvalRepository) {
            super(approvalRepository);

            this.approvalRepository = approvalRepository;
        }

        @Override
        public AiHubToolApproval get(long approvalId) {
            AiHubToolApproval staleApproval = super.get(approvalId);
            AiHubToolApproval concurrentApproval = super.get(approvalId);

            concurrentApproval.setStatus(AiHubToolApproval.Status.REJECTED);

            approvalRepository.save(concurrentApproval);

            return staleApproval;
        }
    }
}
