/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.message.BaseMessage;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubContinuationStarterTest {

    private static final long OWNER_USER_ID = 1L;
    private static final long REQUESTER_USER_ID = 3L;
    private static final long WORKSPACE_ID = 7L;
    private static final String THREAD_ID = "thread-1";

    private final AiHubChatService aiHubChatService = mock(AiHubChatService.class);

    @AfterEach
    void resetContexts() {
        TenantContext.resetCurrentTenantId();
        SecurityContextHolder.clearContext();
    }

    @Test
    void testStartContinuationRunsTheModesAgentWithTheVerifiedKeys() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubSpringAIAgent askAgent = agent(Mode.ASK);
        AiHubSpringAIAgent buildAgent = agent(Mode.BUILD);

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(askAgent, buildAgent)), participantAccessService(), aiHubChatService);

        String runId = aiHubContinuationStarter.startContinuation(
            approval("BUILD"), chat(), WORKSPACE_ID, "[tool-approval #5] approved");

        assertThat(runId).isNotBlank();
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isTrue();

        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(buildAgent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));
        verify(askAgent, never()).runAgent(any(), any());

        RunAgentParameters parameters = parametersCaptor.getValue();
        Map<String, Object> stateMap = parameters.getState()
            .getState();

        assertThat(parameters.getThreadId()).isEqualTo(THREAD_ID);
        assertThat(parameters.getRunId()).isEqualTo(runId);
        assertThat(parameters.getTools()).isEmpty();
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_THREAD_ID)).isEqualTo(THREAD_ID);
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID)).isEqualTo(WORKSPACE_ID);
        assertThat(stateMap.get(AiHubStateKeys.AUTHENTICATED_USER_ID)).isEqualTo(REQUESTER_USER_ID);

        List<BaseMessage> messages = parameters.getMessages();

        assertThat(messages).hasSize(1);
        assertThat(messages.getFirst()
            .getContent()).isEqualTo("[tool-approval #5] approved");
    }

    @Test
    void testStartContinuationWhileATurnIsInFlightRunsItOnceThatTurnEnds() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubSpringAIAgent askAgent = agent(Mode.ASK);

        InFlightAiHubRunRegistry.InFlightRun runningTurn = TenantContext.callWithTenantId(
            "tenant-a", () -> inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-running")
                .orElseThrow());

        when(aiHubChatService.findByThreadId(THREAD_ID)).thenReturn(Optional.of(chat()));

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(askAgent)), participantAccessService(), aiHubChatService);

        TenantContext.setCurrentTenantId("tenant-a");

        authenticate("requester@localhost.com");

        String runId =
            aiHubContinuationStarter.startContinuation(approval("ASK"), chat(), WORKSPACE_ID, "[tool-approval #5]");

        verify(askAgent, never()).runAgent(any(), any());

        assertThat(TenantContext.callWithTenantId("tenant-a", () -> inFlightAiHubRunRegistry.attach(THREAD_ID, runId)))
            .containsInstanceOf(InFlightAiHubRunRegistry.Attachment.HeldElsewhere.class);

        TenantContext.resetCurrentTenantId();
        SecurityContextHolder.clearContext();

        AtomicReference<String> tenantIdAtStart = new AtomicReference<>();
        AtomicReference<Authentication> authenticationAtStart = new AtomicReference<>();

        doAnswer(invocation -> {
            tenantIdAtStart.set(TenantContext.getCurrentTenantId());

            SecurityContext securityContext = SecurityContextHolder.getContext();

            authenticationAtStart.set(securityContext.getAuthentication());

            return null;
        }).when(askAgent)
            .runAgent(any(), any());

        runningTurn.complete();

        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(askAgent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

        List<BaseMessage> messages = parametersCaptor.getValue()
            .getMessages();

        assertThat(messages.getFirst()
            .getContent()).isEqualTo("[tool-approval #5]");
        assertThat(parametersCaptor.getValue()
            .getRunId()).isEqualTo(runId);
        assertThat(TenantContext.callWithTenantId("tenant-a", () -> inFlightAiHubRunRegistry.isInFlight(THREAD_ID)))
            .isTrue();
        assertThat(TenantContext.callWithTenantId("tenant-a", () -> inFlightAiHubRunRegistry.attach(THREAD_ID, runId)))
            .containsInstanceOf(InFlightAiHubRunRegistry.Attachment.Events.class);
        assertThat(tenantIdAtStart.get()).isEqualTo("tenant-a");
        assertThat(authenticationAtStart.get()
            .getName()).isEqualTo("requester@localhost.com");
    }

    @Test
    void testDeferredContinuationIsDroppedWhenTheChatWasDeleted() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubSpringAIAgent askAgent = agent(Mode.ASK);

        InFlightAiHubRunRegistry.InFlightRun runningTurn = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-running")
            .orElseThrow();

        when(aiHubChatService.findByThreadId(THREAD_ID)).thenReturn(Optional.empty());

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(askAgent)), participantAccessService(), aiHubChatService);

        String runId = aiHubContinuationStarter.startContinuation(approval("ASK"), chat(), WORKSPACE_ID, "message");

        runningTurn.complete();

        verify(askAgent, never()).runAgent(any(), any());
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
        assertThat(inFlightAiHubRunRegistry.attach(THREAD_ID, runId)).isEmpty();
    }

    @Test
    void testDeferredContinuationIsDroppedWhenTheRequesterLostAccess() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubSpringAIAgent askAgent = agent(Mode.ASK);

        InFlightAiHubRunRegistry.InFlightRun runningTurn = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-running")
            .orElseThrow();

        when(aiHubChatService.findByThreadId(THREAD_ID)).thenReturn(Optional.of(chat()));

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(askAgent)), mock(AiHubChatAccessService.class), aiHubChatService);

        String runId = aiHubContinuationStarter.startContinuation(approval("ASK"), chat(), WORKSPACE_ID, "message");

        runningTurn.complete();

        verify(askAgent, never()).runAgent(any(), any());
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
        assertThat(inFlightAiHubRunRegistry.attach(THREAD_ID, runId)).isEmpty();
    }

    @Test
    void testStartContinuationFailsWhenTheModesAgentIsNotRegistered() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(agent(Mode.ASK))), participantAccessService(), aiHubChatService);

        assertThatThrownBy(
            () -> aiHubContinuationStarter.startContinuation(approval("BUILD"), chat(), WORKSPACE_ID, "message"))
                .isInstanceOf(NullPointerException.class);
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    private static void authenticate(String login) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken(login, "n/a", List.of()));

        SecurityContextHolder.setContext(securityContext);
    }

    @Test
    void testHoldThreadKeepsNewTurnsOffTheThreadUntilReleased() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(agent(Mode.ASK))), participantAccessService(), aiHubChatService);

        Runnable release = aiHubContinuationStarter.holdThread(THREAD_ID)
            .orElseThrow();

        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isTrue();
        assertThat(inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-new")).isEmpty();
        assertThat(aiHubContinuationStarter.holdThread(THREAD_ID)).isEmpty();

        release.run();

        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
        assertThat(inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-new")).isPresent();
    }

    private static AiHubSpringAIAgent agent(Mode mode) {
        AiHubSpringAIAgent aiHubSpringAIAgent = mock(AiHubSpringAIAgent.class);

        when(aiHubSpringAIAgent.getMode()).thenReturn(mode);

        return aiHubSpringAIAgent;
    }

    private static AiHubToolApproval approval(String mode) {
        AiHubToolApproval aiHubToolApproval = mock(AiHubToolApproval.class);

        when(aiHubToolApproval.getMode()).thenReturn(mode);
        when(aiHubToolApproval.getRequestedByUserId()).thenReturn(REQUESTER_USER_ID);

        return aiHubToolApproval;
    }

    private static AiHubChat chat() {
        AiHubChat aiHubChat = new AiHubChat(OWNER_USER_ID);

        aiHubChat.setId(100L);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        return aiHubChat;
    }

    @Test
    void testResumeRestoresSelectedEffort() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubSpringAIAgent buildAgent = agent(Mode.BUILD);

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(agent(Mode.ASK), buildAgent)), participantAccessService(), aiHubChatService);

        AiHubToolApproval aiHubToolApproval = approval("BUILD");

        when(aiHubToolApproval.getLlmProvider()).thenReturn("ai.provider.anthropic");
        when(aiHubToolApproval.getLlmModel()).thenReturn("claude-opus-5-5");
        when(aiHubToolApproval.getLlmReasoningEffort()).thenReturn(ReasoningEffort.EXTRA);

        aiHubContinuationStarter.startContinuation(
            aiHubToolApproval, chat(), WORKSPACE_ID, "[tool-approval #5] approved");

        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(buildAgent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

        RunAgentParameters parameters = parametersCaptor.getValue();
        Map<String, Object> stateMap = parameters.getState()
            .getState();

        assertThat(stateMap)
            .containsEntry(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY, "claude-opus-5-5")
            .containsEntry(AiHubStateKeys.USER_SELECTED_REASONING_EFFORT_KEY, "EXTRA");
    }

    @Test
    void testContinuationRestoresAppliedSkillIds() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubSpringAIAgent buildAgent = agent(Mode.BUILD);

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()), inFlightAiHubRunRegistry,
            new AiHubAgents(List.of(agent(Mode.ASK), buildAgent)), participantAccessService(), aiHubChatService);

        AiHubToolApproval aiHubToolApproval = approval("BUILD");

        when(aiHubToolApproval.getAppliedSkillIds()).thenReturn(List.of(3L, 5L));

        aiHubContinuationStarter.startContinuation(
            aiHubToolApproval, chat(), WORKSPACE_ID, "[tool-approval #5] approved");

        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(buildAgent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

        Map<String, Object> stateMap = parametersCaptor.getValue()
            .getState()
            .getState();

        assertThat(stateMap).containsEntry(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, List.of("3", "5"));
    }

    private static AiHubChatAccessService participantAccessService() {
        AiHubChatAccessService aiHubChatAccessService = mock(AiHubChatAccessService.class);

        when(aiHubChatAccessService.canParticipate(any())).thenReturn(true);

        return aiHubChatAccessService;
    }
}
