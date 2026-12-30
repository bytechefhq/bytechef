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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.message.BaseMessage;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.connection.AgentConnectionLister;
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
import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGateToolCallback;
import com.bytechef.ee.ai.hub.tool.AiHubClusterElementToolCallbacks;
import com.bytechef.ee.ai.hub.tool.AiHubDisabledToolPolicy;
import com.bytechef.ee.ai.hub.tool.ClusterElementToolCallback;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.ai.guardrails.CatalogGuardedChatModel;
import com.bytechef.platform.ai.guardrails.GuardrailsTarget;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
@ExtendWith(ObjectMapperSetupExtension.class)
public class AiHubToolApprovalFacadeIntTest {

    private static final String ARGUMENTS = "{\"projectDeploymentId\":5}";
    private static final long CHAT_OWNER_ID = 3L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final String OWNER_LOGIN = "owner";
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final String SECRET = "AKIAIOSFODNN7EXAMPLE";
    private static final String SECRET_LABEL = "[REDACTED_SECRET_1_0a1b2c3d]";
    private static final String SECRET_ARGUMENTS = "{\"definition\":\"" + SECRET + "\"}";
    private static final long STRANGER_ID = 4L;
    private static final String STRANGER_LOGIN = "stranger";
    private static final String THREAD_ID = "thread-1";
    private static final String TOOL_NAME = "deleteProjectDeployment";
    private static final long WORKSPACE_ID = 7L;

    private final Clock clock = Clock.fixed(Instant.parse("2026-09-02T00:00:00Z"), ZoneOffset.UTC);

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubToolApprovalServiceImpl aiHubToolApprovalService;
    private AiHubSpringAIAgent askAgent;
    private AiHubSpringAIAgent buildAgent;
    private AiHubChat aiHubChat;
    private AiHubChatServiceImpl aiHubChatService;
    private AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks;
    private final AiHubDisabledToolService aiHubDisabledToolService = mock(AiHubDisabledToolService.class);
    private AiHubToolApprovalFacadeImpl aiHubToolApprovalFacade;
    private List<AiHubGlobalToolCatalog> globalToolCatalogs;
    private ToolCallback gatedDelegate;
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private SecurityContextRehydrator securityContextRehydrator;
    private AiHubSessionMemory aiHubSessionMemory;
    private UserService userService;

    @BeforeEach
    public void beforeEach() {
        aiHubToolApprovalService = new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository);
        askAgent = mock(AiHubSpringAIAgent.class);
        buildAgent = mock(AiHubSpringAIAgent.class);
        gatedDelegate = callback(TOOL_NAME);
        globalToolCatalogs = new ArrayList<>();
        inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        aiHubSessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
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

        aiHubChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, aiHubToolApprovalService, aiHubSessionMemory, inFlightAiHubRunRegistry,
            transactionManager,
            mock(WebhookResumeRegistry.class), mock(ApplicationEventPublisher.class));

        aiHubChat = aiHubChatRepository.save(buildChat());

        aiHubSessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(THREAD_ID)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());

        aiHubToolApprovalFacade = createFacade(aiHubToolApprovalService);

        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken(OWNER_LOGIN, "n/a", List.of()));
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testTenantAdminWhoIsNotTheOwnerCannotResolve() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        User admin = user(STRANGER_ID, STRANGER_LOGIN);

        when(userService.getCurrentUser()).thenReturn(admin);

        assertThatThrownBy(() -> aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null))
            .isInstanceOf(AccessDeniedException.class);

        AiHubToolApproval persistedApproval = getApproval(aiHubToolApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(persistedApproval.getVersion()).isEqualTo(aiHubToolApproval.getVersion());

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testResolveInAnotherWorkspaceIsNotFound() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        assertThatThrownBy(
            () -> aiHubToolApprovalFacade.resolve(OTHER_WORKSPACE_ID, aiHubToolApproval.getId(), true, null))
                .isInstanceOf(NotFoundException.class);

        assertThat(getApproval(aiHubToolApproval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);

        verify(gatedDelegate, never()).call(anyString(), any());
    }

    @Test
    public void testApprovalWhoseToolCallWasTruncatedIsSupersededAndNeverExecutes() {
        AiHubToolApproval aiHubToolApproval = buildPendingApproval(TOOL_NAME, "BUILD");

        aiHubToolApproval.setToolCallId("call-gated");

        AiHubToolApproval savedApproval = aiHubToolApprovalRepository.save(aiHubToolApproval);

        assertThatThrownBy(() -> aiHubToolApprovalFacade.resolve(WORKSPACE_ID, savedApproval.getId(), true, null))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("no longer");

        assertThat(getApproval(savedApproval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testExpiredApprovalNeverExecutes() {
        AiHubToolApproval aiHubToolApproval = buildPendingApproval(TOOL_NAME, "BUILD");

        aiHubToolApproval.setExpiresAt(Instant.now(clock)
            .minusSeconds(1));

        AiHubToolApproval savedApproval = aiHubToolApprovalRepository.save(aiHubToolApproval);

        appendToolCall(TOOL_NAME, ARGUMENTS);

        assertThatThrownBy(() -> aiHubToolApprovalFacade.resolve(WORKSPACE_ID, savedApproval.getId(), true, null))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("expired");

        AiHubToolApproval persistedApproval = getApproval(savedApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.EXPIRED);
        assertThat(persistedApproval.getDecidedByUserId()).isNull();
        assertThat(lastActiveMessageText()).startsWith(
            "[tool-approval #" + savedApproval.getId() + " expired]\nTool: " + TOOL_NAME + "\n");

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testResolvingTwiceExecutesTheToolOnce() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenReturn("{\"deleted\":true}");

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThatThrownBy(() -> aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null))
            .isInstanceOf(ConflictException.class);

        verify(gatedDelegate, times(1)).call(anyString(), any());
    }

    @Test
    public void testConcurrentResolveTranslatesOptimisticLockFailureToNotFound() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        AiHubToolApprovalFacadeImpl staleReadFacade = createFacade(
            new ConcurrentlyResolvedApprovalService(aiHubToolApprovalRepository));

        assertThatThrownBy(() -> staleReadFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null))
            .isInstanceOf(NotFoundException.class);

        assertThat(getApproval(aiHubToolApproval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.REJECTED);

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testRejectRecordsDecisionAndStartsContinuationWithoutExecuting() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        AiHubToolApprovalFacade.Resolution resolution = aiHubToolApprovalFacade.resolve(
            WORKSPACE_ID, aiHubToolApproval.getId(), false, "not now");

        AiHubToolApproval persistedApproval = getApproval(aiHubToolApproval.getId());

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
            AiHubContinuationStarter.CONTINUATION_PREFIX + aiHubToolApproval.getId() + " rejected]");
        assertThat(message).contains("Comment: not now");
    }

    @Test
    public void testApprovePinnedToolActuallyExecutesWithTheStoredArguments() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenReturn("{\"deleted\":true}");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(resolution.approval()
            .getExecutionError()).isNull();

        AiHubToolApproval persistedApproval = getApproval(aiHubToolApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(persistedApproval.getExecutionError()).isNull();

        verify(gatedDelegate).call(eq(ARGUMENTS), any());

        assertThat(continuationMessage(capturedParameters(buildAgent))).contains("approved and executed")
            .contains("{\"deleted\":true}");
    }

    @Test
    public void testApproveHoldsTheThreadWhileTheToolRunsAndReleasesItBeforeTheContinuation() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");
        List<Boolean> threadHeldWhileToolRan = new ArrayList<>();

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenAnswer(invocation -> {
            threadHeldWhileToolRan.add(inFlightAiHubRunRegistry.isInFlight(THREAD_ID));

            return "{\"deleted\":true}";
        });

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(threadHeldWhileToolRan).containsExactly(true);
        assertThat(resolution.runId()).isNotNull();
        assertThat(capturedParameters(buildAgent).getRunId()).isEqualTo(resolution.runId());
    }

    @Test
    public void testApproveReleasesTheThreadWhenTheDecisionCannotBeSaved() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        AiHubToolApprovalFacadeImpl staleReadFacade = createFacade(
            new ConcurrentlyResolvedApprovalService(aiHubToolApprovalRepository));

        assertThatThrownBy(() -> staleReadFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null))
            .isInstanceOf(NotFoundException.class);

        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();

        verify(gatedDelegate, never()).call(anyString(), any());
    }

    @Test
    public void testApproveLooksUpTheToolsOfTheApprovalsMode() {
        ToolCallback askTool = callback("deleteSomething");

        when(askAgent.getUnwrappedToolCallbacks()).thenReturn(List.of(askTool));
        when(askTool.call(anyString(), any())).thenReturn("{}");

        AiHubToolApproval aiHubToolApproval = pendingApproval("deleteSomething", "ASK");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(getApproval(aiHubToolApproval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);

        verify(askTool).call(anyString(), any());
        verify(gatedDelegate, never()).call(anyString(), any());
    }

    @Test
    public void testApproveFindsACatalogToolOfTheApprovalsMode() {
        ToolCallback catalogTool = callback("listComponents");

        when(catalogTool.call(anyString(), any())).thenReturn("[]");

        globalToolCatalogs.add(
            new AiHubGlobalToolCatalog(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID, List.of(catalogTool)));

        AiHubToolApproval aiHubToolApproval = pendingApproval("listComponents", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);

        verify(catalogTool).call(anyString(), any());
    }

    @Test
    public void testApproveIgnoresTheCatalogOfTheOtherMode() {
        ToolCallback catalogTool = callback("listComponents");

        globalToolCatalogs.add(
            new AiHubGlobalToolCatalog(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, List.of(catalogTool)));

        AiHubToolApproval aiHubToolApproval = pendingApproval("listComponents", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);

        verify(catalogTool, never()).call(anyString(), any());
    }

    @Test
    public void testApproveFindsAClusterElementToolThatWritesInBuildMode() {
        ClusterElementToolCallback clusterElementTool = clusterElementToolCallback("slack", "sendMessage");

        when(clusterElementTool.call(anyString(), any())).thenReturn("{\"ok\":true}");

        useClusterElementTool(clusterElementTool);

        AiHubToolApproval aiHubToolApproval = pendingApproval("slack_sendMessage", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);

        verify(clusterElementTool).call(anyString(), any());
    }

    @Test
    public void testApproveNeverRunsAToolTheRequesterTurnedOffMeanwhile() {
        ClusterElementToolCallback clusterElementTool = clusterElementToolCallback("slack", "sendMessage");

        useClusterElementTool(clusterElementTool);

        when(aiHubDisabledToolService.getDisabledTools(eq(CHAT_OWNER_ID), eq(WORKSPACE_ID), anyString()))
            .thenReturn(List.of(new AiHubDisabledTool(CHAT_OWNER_ID, WORKSPACE_ID, null, "slack", null)));

        AiHubToolApproval aiHubToolApproval = pendingApproval("slack_sendMessage", "BUILD");

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        verify(clusterElementTool, never()).call(anyString(), any());
    }

    @Test
    public void testApproveInAskModeNeverRunsAClusterElementToolThatWrites() {
        ClusterElementToolCallback clusterElementTool = clusterElementToolCallback("slack", "sendMessage");

        useClusterElementTool(clusterElementTool);

        AiHubToolApproval aiHubToolApproval = pendingApproval("slack_sendMessage", "ASK");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);

        verify(clusterElementTool, never()).call(anyString(), any());
    }

    @Test
    public void testApprovedExecutionRunsAsTheRequesterWithTheChatsToolContext() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        List<String> observedLogins = new ArrayList<>();

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenAnswer(invocation -> {
            observedLogins.add(SecurityUtils.getCurrentUserLogin());

            return "{\"deleted\":true}";
        });

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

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
    public void testApprovedExecutionBindsTheAiUsageContextOfTheChat() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        List<AiUsageContext> observedAiUsageContexts = new ArrayList<>();

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenAnswer(invocation -> {
            observedAiUsageContexts.add(AiUsageContextHolder.fetchCurrent());

            return "{\"deleted\":true}";
        });

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(observedAiUsageContexts).hasSize(1);

        AiUsageContext aiUsageContext = observedAiUsageContexts.getFirst();

        assertThat(aiUsageContext.source()).isEqualTo(AiUsageSource.AI_HUB);
        assertThat(aiUsageContext.conversationId()).isEqualTo(THREAD_ID);
        assertThat(aiUsageContext.userId()).isEqualTo(CHAT_OWNER_ID);
        assertThat(aiUsageContext.workspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(AiUsageContextHolder.fetchCurrent()).isNull();
    }

    @Test
    public void testApprovedExecutionCarriesTheChatsModelAndReasoningEffort() {
        AiHubToolApproval aiHubToolApproval = buildPendingApproval(TOOL_NAME, "BUILD");

        aiHubToolApproval.setLlmProvider("ai.provider.anthropic");
        aiHubToolApproval.setLlmModel("claude-opus-5-5");
        aiHubToolApproval.setLlmReasoningEffort(ReasoningEffort.HIGH);

        AiHubToolApproval savedAiHubToolApproval = aiHubToolApprovalRepository.save(aiHubToolApproval);

        appendToolCall(TOOL_NAME, ARGUMENTS);

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenReturn("{\"deleted\":true}");

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, savedAiHubToolApproval.getId(), true, null);

        ArgumentCaptor<ToolContext> toolContextCaptor = ArgumentCaptor.forClass(ToolContext.class);

        verify(gatedDelegate).call(eq(ARGUMENTS), toolContextCaptor.capture());

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.fromToolContext(
            toolContextCaptor.getValue());

        assertThat(agentToolInvocationContext).isNotNull();
        assertThat(agentToolInvocationContext.llmProvider()).isEqualTo("ai.provider.anthropic");
        assertThat(agentToolInvocationContext.llmModel()).isEqualTo("claude-opus-5-5");
        assertThat(agentToolInvocationContext.llmReasoningEffort()).isEqualTo(ReasoningEffort.HIGH);
    }

    @Test
    public void testApproveWhenTheToolThrowsMarksFailed() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenThrow(new RuntimeException("boom"));

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(resolution.approval()
            .getExecutionError()).isEqualTo("boom");
        assertThat(resolution.runId()).isNotNull();

        AiHubToolApproval persistedApproval = getApproval(aiHubToolApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(persistedApproval.getExecutionError()).isEqualTo("boom");
        assertThat(continuationMessage(capturedParameters(buildAgent))).contains("approved but the tool failed")
            .contains("Error: boom");
    }

    @Test
    public void testApprovedToolGetsTheSecretWhileItsResultShowsTheLabel() {
        AiHubToolApproval aiHubToolApproval = pendingApprovalWithAHiddenSecret();

        when(gatedDelegate.call(eq(SECRET_ARGUMENTS), any())).thenReturn("Saved " + SECRET);

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(continuationMessage(capturedParameters(buildAgent))).contains("Saved [REDACTED_SECRET]")
            .doesNotContain(SECRET);
    }

    @Test
    public void testErrorOfAnApprovedToolThatRepeatsTheSecretShowsTheLabel() {
        AiHubToolApproval aiHubToolApproval = pendingApprovalWithAHiddenSecret();

        when(gatedDelegate.call(eq(SECRET_ARGUMENTS), any())).thenThrow(new RuntimeException("Refused " + SECRET));

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(getApproval(aiHubToolApproval.getId()).getExecutionError()).isEqualTo("Refused [REDACTED_SECRET]");
        assertThat(continuationMessage(capturedParameters(buildAgent))).doesNotContain(SECRET);
    }

    @Test
    public void testApprovedCallWithALabelThatHasNoSecretIsNotRun() {
        AiHubToolApproval aiHubToolApproval = buildPendingApproval(TOOL_NAME, "BUILD");

        String labelledArguments = SECRET_ARGUMENTS.replace(SECRET, SECRET_LABEL);

        aiHubToolApproval.setArguments(labelledArguments);

        AiHubToolApproval savedApproval = aiHubToolApprovalRepository.save(aiHubToolApproval);

        appendToolCall(TOOL_NAME, labelledArguments);

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, savedApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(getApproval(savedApproval.getId()).getExecutionError())
            .contains("a label that stands for a hidden secret");
        verify(gatedDelegate, never()).call(any(), any());
    }

    @Test
    public void testResultOfAnApprovedHelperHidesASecretThatTheHelperRead() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        ChatModel helperChatModel = createSecretHidingChatModel();

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenAnswer(
            invocation -> helperChatModel.call("Help") + ", saved " + SECRET);

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(continuationMessage(capturedParameters(buildAgent))).contains("Done, saved [REDACTED_SECRET")
            .doesNotContain(SECRET);
    }

    @Test
    public void testErrorOfAnApprovedHelperHidesASecretThatTheHelperRead() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        ChatModel helperChatModel = createSecretHidingChatModel();

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenAnswer(invocation -> {
            throw new IllegalStateException(helperChatModel.call("Help") + ", cannot save " + SECRET);
        });

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        AiHubToolApproval persistedApproval = getApproval(aiHubToolApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(persistedApproval.getExecutionError()).isEqualTo("Done, cannot save " + SECRET_LABEL);
        assertThat(continuationMessage(capturedParameters(buildAgent))).contains("cannot save " + SECRET_LABEL)
            .doesNotContain(SECRET);
    }

    @Test
    public void testApprovedToolStoppedByTheGuardrailsFailsWithoutAContinuation() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenThrow(
            new IllegalStateException("helper failed", new GuardrailsException("Stopped by the workspace guardrails")));

        assertThatApprovalIsStoppedByGuardrails(aiHubToolApproval, "Stopped by the workspace guardrails");
    }

    @Test
    public void testHelperOfAnApprovedToolUsesTheGuardrailsOfTheChatsWorkspace() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);
        ChatModel guardedChatModel = mock(ChatModel.class);
        List<GuardrailsTarget> guardrailsTargets = new ArrayList<>();
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

        when(guardedChatModel.call(any(Prompt.class))).thenReturn(chatResponse("Guarded reply"));
        when(workspaceGuardrails.guard(any(), anyBoolean())).thenReturn(guardedChatModel);
        when(workspaceGuardrails.hideSecrets(any(), any())).thenAnswer(invocation -> invocation.getArgument(1));
        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenAnswer(invocation -> {
                guardrailsTargets.add(invocation.getArgument(0));

                return Optional.of(workspaceGuardrails);
            });

        useHelper(workspaceGuardrailsProvider);

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(guardrailsTargets).extracting(GuardrailsTarget::workspaceId)
            .containsExactly(WORKSPACE_ID);
        assertThat(continuationMessage(capturedParameters(buildAgent))).contains("Guarded reply");
    }

    @Test
    public void testHelperThatHidesAGuardrailsFailureStillFailsTheApproval() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenThrow(new IllegalStateException("database error"));

        useHelper(workspaceGuardrailsProvider);

        assertThatApprovalIsStoppedByGuardrails(aiHubToolApproval, "The workspace guardrails could not be read");
    }

    @Test
    public void testApproveOfAToolDisabledMeanwhileMarksFailed() {
        String message = "Component 'slack' is disabled by an administrator and cannot be executed.";
        ClusterElementDefinitionFacade clusterElementDefinitionFacade = mock(ClusterElementDefinitionFacade.class);

        doThrow(new ComponentDisabledException(message, mock(ErrorType.class))).when(clusterElementDefinitionFacade)
            .checkToolEnabled("slack", 1, "sendMessage");

        assertRefusedToolMarksFailed(clusterElementDefinitionFacade, message + " The tool was not run.");
    }

    @Test
    public void testApproveOfAToolDisabledJustBeforeItRunsMarksFailed() {
        String message = "Component 'slack' is disabled by an administrator and cannot be executed.";
        ClusterElementDefinitionFacade clusterElementDefinitionFacade = mock(ClusterElementDefinitionFacade.class);

        when(clusterElementDefinitionFacade.executeTool(
            eq("slack"), eq(1), eq("sendMessage"), any(), any(), anyLong(), any()))
                .thenAnswer(invocation -> {
                    throw new ComponentDisabledException(message, mock(ErrorType.class));
                });

        assertRefusedToolMarksFailed(clusterElementDefinitionFacade, message + " The tool was not run.");
    }

    @Test
    public void testApproveOfAToolThatCannotBeCheckedMarksFailed() {
        ClusterElementDefinitionFacade clusterElementDefinitionFacade = mock(ClusterElementDefinitionFacade.class);

        doThrow(new IllegalStateException("connection refused")).when(clusterElementDefinitionFacade)
            .checkToolEnabled("slack", 1, "sendMessage");

        assertRefusedToolMarksFailed(
            clusterElementDefinitionFacade,
            "The tool was not run because ByteChef could not check whether an administrator disabled it. " +
                "Try again later.");
    }

    @Test
    public void testApproveOfAToolThatAnswersWithAnErrorTextStaysApproved() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenReturn(
            "{\"error\":\"Component 'slack' is disabled by an administrator and cannot be executed.\"}");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
    }

    @Test
    public void testApproveOfAToolNoLongerPinnedMarksFailed() {
        AiHubToolApproval aiHubToolApproval = pendingApproval("deleteWorkflow", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(resolution.approval()
            .getExecutionError()).contains("no longer available");

        AiHubToolApproval persistedApproval = getApproval(aiHubToolApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(persistedApproval.getExecutionError()).contains("no longer available");
    }

    @Test
    public void testResolveWhileATurnHoldsTheThreadIsAConflictAndKeepsTheApprovalPending() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        inFlightAiHubRunRegistry.tryStart(THREAD_ID, "another-run")
            .orElseThrow();

        assertThatThrownBy(() -> aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null))
            .isInstanceOf(ConflictException.class);

        assertThat(getApproval(aiHubToolApproval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testContinuationTurnIsDispatchedAsTheRequester() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken("someone-else", "n/a", List.of()));

        List<String> dispatchLogins = new ArrayList<>();

        when(buildAgent.runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class))).thenAnswer(invocation -> {
            dispatchLogins.add(SecurityUtils.getCurrentUserLogin());

            return null;
        });

        aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), false, null);

        assertThat(dispatchLogins).containsExactly(OWNER_LOGIN);
    }

    @Test
    public void testRequesterThatCannotBeResolvedFailsClosed() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        when(userService.fetchUser(CHAT_OWNER_ID)).thenReturn(Optional.empty());

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(resolution.runId()).isNull();
        assertThat(getApproval(aiHubToolApproval.getId()).getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(buildAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testListRequiresAChatOfTheWorkspace() {
        AiHubToolApproval aiHubToolApproval = pendingApproval(TOOL_NAME, "BUILD");

        assertThat(aiHubToolApprovalFacade.list(WORKSPACE_ID, aiHubChat.getId())).extracting(AiHubToolApproval::getId)
            .containsExactly(aiHubToolApproval.getId());

        assertThatThrownBy(() -> aiHubToolApprovalFacade.list(OTHER_WORKSPACE_ID, aiHubChat.getId()))
            .isInstanceOf(NotFoundException.class);
    }

    private AiHubToolApprovalFacadeImpl createFacade(AiHubToolApprovalServiceImpl aiHubToolApprovalService) {
        AiHubChatStreamer aiHubChatStreamer = new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper());

        AiHubAgents aiHubAgents = new AiHubAgents(List.of(askAgent, buildAgent));

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            aiHubChatStreamer, inFlightAiHubRunRegistry, aiHubAgents, aiHubChatService);

        return new AiHubToolApprovalFacadeImpl(
            aiHubToolApprovalService, aiHubChatService, userService, aiHubAgents, globalToolCatalogProvider(),
            clusterElementToolCallbacksProvider(), new AiHubDisabledToolPolicy(aiHubDisabledToolService),
            aiHubContinuationStarter,
            securityContextRehydrator, transactionManager, clock);
    }

    private void assertThatApprovalIsStoppedByGuardrails(AiHubToolApproval aiHubToolApproval, String reason) {
        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        AiHubToolApproval persistedApproval = getApproval(aiHubToolApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(persistedApproval.getExecutionError()).isEqualTo(reason);
        assertThat(resolution.runId()).isNull();
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
        assertThat(lastActiveMessageText()).contains("approved but the tool failed")
            .contains("Error: " + reason);

        verify(buildAgent, never()).runAgent(any(), any());
    }

    private static ChatModel createSecretHidingChatModel() {
        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);
        ChatModel guardedChatModel = mock(ChatModel.class);

        when(guardedChatModel.call(any(Prompt.class))).thenReturn(chatResponse("Done"));
        when(workspaceGuardrails.guard(any(), anyBoolean())).thenReturn(guardedChatModel);
        when(workspaceGuardrails.restoreSecrets(any(), any())).thenAnswer(invocation -> invocation.getArgument(1));
        when(workspaceGuardrails.hideSecrets(eq(TOOL_NAME), any())).thenAnswer(
            invocation -> invocation.getArgument(1, String.class)
                .replace(SECRET, SECRET_LABEL));
        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenReturn(Optional.of(workspaceGuardrails));

        return CatalogGuardedChatModel.of(mock(ChatModel.class), List.of(workspaceGuardrailsProvider));
    }

    private void useHelper(WorkspaceGuardrailsProvider workspaceGuardrailsProvider) {
        ChatModel helperChatModel = CatalogGuardedChatModel.of(
            mock(ChatModel.class), List.of(workspaceGuardrailsProvider));

        when(gatedDelegate.call(eq(ARGUMENTS), any())).thenAnswer(invocation -> {
            try {
                return helperChatModel.call("Help");
            } catch (RuntimeException exception) {
                return "The helper could not finish";
            }
        });
    }

    private static ChatResponse chatResponse(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private void assertRefusedToolMarksFailed(
        ClusterElementDefinitionFacade clusterElementDefinitionFacade, String executionError) {

        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);

        ConnectionDefinitionService connectionDefinitionService = mock(ConnectionDefinitionService.class);

        when(connectionDefinitionService.getConnectionDefinition("slack", 1)).thenThrow(new NoSuchElementException());

        useClusterElementTool(
            new ClusterElementToolCallback(
                "slack_sendMessage", "Sends a message", "slack", 1, "sendMessage", clusterElementDefinitionService,
                clusterElementDefinitionFacade, connectionDefinitionService,
                mock(AgentConnectionLister.class), List.of()));

        AiHubToolApproval aiHubToolApproval = pendingApproval("slack_sendMessage", "BUILD");

        AiHubToolApprovalFacade.Resolution resolution =
            aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.runId()).isNotNull();

        AiHubToolApproval persistedApproval = getApproval(aiHubToolApproval.getId());

        assertThat(persistedApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(persistedApproval.getExecutionError()).isEqualTo(executionError);
        assertThat(continuationMessage(capturedParameters(buildAgent)))
            .contains("approved but the tool failed")
            .contains("Error: " + executionError)
            .doesNotContain("approved and executed");
    }

    private String lastActiveMessageText() {
        List<SessionEvent> activeEvents = aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.active());

        SessionEvent lastEvent = activeEvents.getLast();

        Message message = lastEvent.getMessage();

        return message.getText();
    }

    private void appendToolCall(String toolName, String arguments) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new ToolCall("call-" + toolName, "function", toolName, arguments)))
            .build();

        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .sessionId(THREAD_ID)
                .message(assistantMessage)
                .build());
    }

    private AiHubToolApproval buildPendingApproval(String toolName, String mode) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(aiHubChat.getId());
        aiHubToolApproval.setRequestedByUserId(CHAT_OWNER_ID);
        aiHubToolApproval.setToolName(toolName);
        aiHubToolApproval.setArguments(ARGUMENTS);
        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setMode(mode);
        aiHubToolApproval.setExpiresAt(Instant.now(clock)
            .plusSeconds(3600));

        return aiHubToolApproval;
    }

    private AiHubToolApproval getApproval(long approvalId) {
        return aiHubToolApprovalRepository.findById(approvalId)
            .orElseThrow();
    }

    private void useClusterElementTool(ClusterElementToolCallback clusterElementToolCallback) {
        aiHubClusterElementToolCallbacks = new AiHubClusterElementToolCallbacks(
            () -> Map.of(clusterElementToolCallback.getToolName(), clusterElementToolCallback));
    }

    private static ClusterElementToolCallback clusterElementToolCallback(
        String componentName, String clusterElementName) {

        ClusterElementToolCallback clusterElementToolCallback = mock(ClusterElementToolCallback.class);

        when(clusterElementToolCallback.getToolName()).thenReturn(componentName + "_" + clusterElementName);
        when(clusterElementToolCallback.getComponentName()).thenReturn(componentName);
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

        when(objectProvider.getIfAvailable()).thenAnswer(invocation -> aiHubClusterElementToolCallbacks);

        return objectProvider;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider() {
        ObjectProvider<AiHubGlobalToolCatalog> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.orderedStream()).thenAnswer(invocation -> globalToolCatalogs.stream());

        return objectProvider;
    }

    private AiHubToolApproval pendingApproval(String toolName, String mode) {
        AiHubToolApproval aiHubToolApproval = aiHubToolApprovalRepository.save(buildPendingApproval(toolName, mode));

        appendToolCall(toolName, ARGUMENTS);

        return aiHubToolApproval;
    }

    private AiHubToolApproval pendingApprovalWithAHiddenSecret() {
        String labelledArguments = SECRET_ARGUMENTS.replace(SECRET, SECRET_LABEL);

        AiHubToolApproval aiHubToolApproval = buildPendingApproval(TOOL_NAME, "BUILD");

        aiHubToolApproval.setArguments(SECRET_ARGUMENTS);
        aiHubToolApproval.setLabelledArguments(labelledArguments);

        AiHubToolApproval savedApproval = aiHubToolApprovalRepository.save(aiHubToolApproval);

        appendToolCall(TOOL_NAME, labelledArguments);

        return savedApproval;
    }

    private static AiHubChat buildChat() {
        AiHubChat aiHubChat = new AiHubChat(CHAT_OWNER_ID);

        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setCreatedAt(CREATED_AT);
        aiHubChat.setUpdatedAt(CREATED_AT);
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        return aiHubChat;
    }

    private static ToolCallback callback(String name) {
        ToolDefinition toolDefinition = mock(ToolDefinition.class);

        when(toolDefinition.name()).thenReturn(name);

        ToolCallback callback = mock(ToolCallback.class);

        when(callback.getToolDefinition()).thenReturn(toolDefinition);

        return callback;
    }

    private static RunAgentParameters capturedParameters(AiHubSpringAIAgent aiHubSpringAIAgent) {
        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(aiHubSpringAIAgent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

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

        private final AiHubToolApprovalRepository aiHubToolApprovalRepository;

        ConcurrentlyResolvedApprovalService(AiHubToolApprovalRepository aiHubToolApprovalRepository) {
            super(aiHubToolApprovalRepository);

            this.aiHubToolApprovalRepository = aiHubToolApprovalRepository;
        }

        @Override
        public AiHubToolApproval get(long approvalId) {
            AiHubToolApproval staleApproval = super.get(approvalId);
            AiHubToolApproval concurrentApproval = super.get(approvalId);

            concurrentApproval.setStatus(AiHubToolApproval.Status.REJECTED);

            aiHubToolApprovalRepository.save(concurrentApproval);

            return staleApproval;
        }
    }
}
