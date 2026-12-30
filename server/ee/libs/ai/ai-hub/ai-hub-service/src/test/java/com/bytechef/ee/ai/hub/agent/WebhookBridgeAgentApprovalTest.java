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
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.event.CustomEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import reactor.core.publisher.Sinks;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WebhookBridgeAgentApprovalTest {

    private static final Responder ADMIN = Responder.byteChef("admin@localhost.com", "admin");
    private static final long CHAT_ID = 11L;
    private static final long JOB_ID = 77L;
    private static final String RESUME_ID = "signed-token";
    private static final String RESUME_URL = "https://bytechef.example.com/job/resume/" + RESUME_ID;
    private static final String THREAD_ID = "00000000-0000-0000-0000-00000000004e";

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .build();

    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private JobFacade jobFacade;
    private SessionRepository sessionRepository;
    private AgentSubscriber subscriber;
    private WebhookBridgeAgent webhookBridgeAgent;
    private WebhookWorkflowExecutor webhookWorkflowExecutor;

    private final WorkflowChatRequestFollower workflowChatRequestFollower = mock(WorkflowChatRequestFollower.class);

    @BeforeEach
    void setUp() throws AGUIException {
        inFlightAiHubRunRegistry = mock(InFlightAiHubRunRegistry.class);
        jobFacade = mock(JobFacade.class);
        sessionRepository = InMemorySessionRepository.builder()
            .build();
        subscriber = mock(AgentSubscriber.class);
        webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);

        Sinks.Empty<Void> stopSink = Sinks.empty();

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        webhookBridgeAgent = new WebhookBridgeAgent(
            webhookWorkflowExecutor, mock(AiHubChatService.class),
            new WebhookResumeRegistry(new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME)), JSON_MAPPER,
            new AiHubSessionMemory(sessionRepository, null), mock(WorkflowChatGuard.class), jobFacade,
            inFlightAiHubRunRegistry, workflowChatRequestFollower);

        givenApprovalRequest();
    }

    @Test
    void testApprovingStreamsTheAnswerAndKeepsTheDecisionBeforeIt() {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent("The report");
            sseStreamBridge.onEvent(" is sent.");
            sseStreamBridge.onComplete();
        });

        LocalAgent agent = webhookBridgeAgent.decideApproval(
            createChat(), RESUME_ID, true, Map.of("comment", "Go ahead"), ADMIN);

        assertThat(sessionMessages()).hasSize(5);

        run(agent);

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(subscriber).onRunStartedEvent(any());
        verify(subscriber).onRunFinishedEvent(any());
        verify(webhookWorkflowExecutor).resumeStreaming(
            eq(RESUME_ID), eq(Map.of("approved", true, "comment", "Go ahead")), eq(ADMIN), any(SseStreamBridge.class));

        List<Message> messages = sessionMessages();

        assertThat(messages).hasSize(6);
        assertThat(decisionOf(messages.get(4)))
            .isEqualTo(Map.of("approved", true, "kind", "approval-decision", "resumeId", RESUME_ID));
        assertThat(messages.get(5)
            .getText()).isEqualTo("The report is sent.");
    }

    @Test
    void testDenyingSendsTheDecisionAndKeepsIt() {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent("Cancelled.");
            sseStreamBridge.onComplete();
        });

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, false, Map.of(), ADMIN));

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(webhookWorkflowExecutor).resumeStreaming(
            eq(RESUME_ID), eq(Map.of("approved", false)), eq(ADMIN), any(SseStreamBridge.class));

        List<Message> messages = sessionMessages();

        assertThat(decisionOf(messages.get(4)))
            .isEqualTo(Map.of("approved", false, "kind", "approval-decision", "resumeId", RESUME_ID));
    }

    @Test
    void testAnsweringAFormSendsNoDecisionAndKeepsTheAnswer() {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent("Noted.");
            sseStreamBridge.onComplete();
        });

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, null, Map.of("reason", "Late"), ADMIN));

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(webhookWorkflowExecutor).resumeStreaming(
            eq(RESUME_ID), eq(Map.of("reason", "Late")), eq(ADMIN), any(SseStreamBridge.class));

        List<Message> messages = sessionMessages();

        assertThat(decisionOf(messages.get(4)))
            .isEqualTo(Map.of("answered", true, "kind", "approval-decision", "resumeId", RESUME_ID));
        assertThat(messages.get(5)
            .getText()).isEqualTo("Noted.");

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(
            () -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, null, Map.of("reason", "Again"), ADMIN))
                .isInstanceOf(ConflictException.class)
                .hasMessage("This question has expired or was already answered.");
    }

    @Test
    void testTheDecisionFieldWinsOverAFormFieldOfTheSameName() {
        givenResume(JobResumeOutcome.OK, SseStreamBridge::onComplete);

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, false, Map.of("approved", true), ADMIN));

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(webhookWorkflowExecutor).resumeStreaming(
            eq(RESUME_ID), eq(Map.of("approved", false)), eq(ADMIN), any(SseStreamBridge.class));
    }

    @Test
    void testEventsOfTheResumedRunThatArriveAfterTheContinuationStartedAreStreamed() {
        AtomicReference<SseStreamBridge> sseStreamBridgeReference = new AtomicReference<>();

        givenResume(JobResumeOutcome.OK, sseStreamBridgeReference::set);

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of(), ADMIN));

        verify(subscriber, timeout(5000)).onRunStartedEvent(any());
        verify(subscriber, never()).onRunFinalized(any());

        SseStreamBridge sseStreamBridge = sseStreamBridgeReference.get();

        sseStreamBridge.onEvent("Sent later.");
        sseStreamBridge.onComplete();

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        List<Message> messages = sessionMessages();

        assertThat(messages).hasSize(6);
        assertThat(messages.get(5)
            .getText()).isEqualTo("Sent later.");
    }

    @Test
    void testAnotherApprovalRequestAfterTheDecisionIsKept() {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent(
                Map.of(
                    AiAgentSseEventType.EVENT_TYPE, AiAgentSseEventType.APPROVAL_REQUEST, "resumeId", "second-token",
                    "resumeUrl", "https://bytechef.example.com/job/resume/second-token", "formTitle",
                    "Second step?"));
            sseStreamBridge.onSuspend();
        });

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of(), ADMIN));

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(subscriber).onCustomEvent(any());
        verify(subscriber, never()).onTextMessageContentEvent(any());

        List<Message> messages = sessionMessages();

        assertThat(messages).hasSize(7);
        assertThat(decisionOf(messages.get(6))).containsEntry("kind", "approval-request")
            .containsEntry("jobId", (int) JOB_ID)
            .containsEntry("resumeId", "second-token");
    }

    @Test
    void testAClosedApprovalIsRefusedAndNothingIsKept() {
        givenResume(JobResumeOutcome.GONE, null);

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of(), ADMIN))
            .isInstanceOf(ConflictException.class)
            .hasMessage("This approval has expired or was already resolved, and can no longer be submitted.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testAnApprovalThatNeedsAReviewerIsRefusedWithTheReason() {
        givenResume(JobResumeOutcome.REVIEWER_REQUIRED, null);

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of(), ADMIN))
            .isInstanceOf(ConflictException.class)
            .hasMessage(
                "This request needs an identified approver. It is still open: an administrator can approve it " +
                    "under Approval Tasks in ByteChef.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testAPersonWhoIsNotListedIsRefusedAndNothingIsKept() {
        givenResume(JobResumeOutcome.NOT_ALLOWED, null);

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of(), ADMIN))
            .isInstanceOf(ConflictException.class)
            .hasMessage("You can't answer this. Ask the person who set it up for access.");
        assertThatThrownBy(
            () -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, null, Map.of("reason", "Late"), ADMIN))
                .isInstanceOf(ConflictException.class)
                .hasMessage("You can't answer this. Ask the person who set it up for access.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testAnApprovalOfAFailedRunIsRefusedAsNotSubmitted() {
        givenResume(JobResumeOutcome.JOB_FAILED, null);

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of(), ADMIN))
            .isInstanceOf(ConflictException.class)
            .hasMessage("Failed to submit your decision. Please try again.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testAnApprovalWithInvalidInputsIsRefusedWithTheProblemsAndIsNotKept() {
        when(webhookWorkflowExecutor.resumeStreaming(anyString(), anyMap(), eq(ADMIN), any(SseStreamBridge.class)))
            .thenThrow(new ApprovalInputException(List.of("'Reason' is required")));

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of(), ADMIN))
            .isInstanceOf(ConflictException.class)
            .hasMessage("The approval form is incomplete: 'Reason' is required.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testADecisionThatCannotBeSentSaysSoAndIsNotKept() {
        when(webhookWorkflowExecutor.resumeStreaming(anyString(), anyMap(), eq(ADMIN), any(SseStreamBridge.class)))
            .thenThrow(new IllegalStateException("Resume failed"));

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of(), ADMIN))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Failed to submit your decision. Please try again.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testADecidedApprovalCannotBeDecidedAgain() {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent("Sent.");
            sseStreamBridge.onComplete();
        });

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of(), ADMIN));

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of(), ADMIN))
            .isInstanceOf(ConflictException.class);

        verify(webhookWorkflowExecutor).resumeStreaming(anyString(), anyMap(), eq(ADMIN), any(SseStreamBridge.class));
    }

    @Test
    void testAnApprovalThisChatDoesNotHoldIsNotFound() {
        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, "other-token", true, Map.of(), ADMIN))
            .isInstanceOf(NotFoundException.class);

        verify(webhookWorkflowExecutor, never()).resumeStreaming(anyString(), anyMap(), any(), any());
        verify(webhookWorkflowExecutor, never()).resumeStreaming(anyString(), anyMap(), any());
    }

    @Test
    void testAFailedRunAfterTheDecisionEndsWithARunError() {
        givenResume(
            JobResumeOutcome.OK, sseStreamBridge -> sseStreamBridge.onError(new RuntimeException("Job failed: boom")));

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of(), ADMIN));

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunErrorEvent(errorCaptor.capture());
        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(subscriber, never()).onCustomEvent(any(CustomEvent.class));

        RunErrorEvent runErrorEvent = errorCaptor.getValue();

        assertThat(runErrorEvent.getError()).contains("Job failed: boom");
        assertThat(sessionMessages()).hasSize(5);
    }

    @Test
    void testStopAfterTheDecisionStopsTheJobThatAsked() {
        Sinks.Empty<Void> stopSink = Sinks.empty();

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        AtomicReference<SseStreamBridge> sseStreamBridgeReference = new AtomicReference<>();

        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridgeReference.set(sseStreamBridge);

            sseStreamBridge.onEvent("Sending");
        });

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of(), ADMIN));

        verify(subscriber, timeout(5000)).onTextMessageContentEvent(any());

        stopSink.tryEmitEmpty();

        verify(jobFacade, timeout(5000)).stopJob(JOB_ID);

        SseStreamBridge sseStreamBridge = sseStreamBridgeReference.get();

        sseStreamBridge.onSuspend();

        verify(subscriber, timeout(5000)).onRunFinalized(any());
    }

    private void givenResume(JobResumeOutcome outcome, Consumer<SseStreamBridge> resumedRun) {
        doAnswer(invocation -> {
            SseStreamBridge sseStreamBridge = invocation.getArgument(3);

            if (outcome == JobResumeOutcome.OK && resumedRun != null) {
                resumedRun.accept(sseStreamBridge);
            }

            return outcome;
        })
            .when(webhookWorkflowExecutor)
            .resumeStreaming(eq(RESUME_ID), anyMap(), eq(ADMIN), any(SseStreamBridge.class));
    }

    private void run(LocalAgent agent) {
        agent.runAgent(
            RunAgentParameters.builder()
                .threadId(THREAD_ID)
                .runId("run-2")
                .state(new State())
                .messages(List.of())
                .build(),
            subscriber);
    }

    private void givenApprovalRequest() {
        sessionRepository.save(
            Session.builder()
                .id(THREAD_ID)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());

        appendMessage(new UserMessage("Send the report"));
        appendMessage(
            AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new ToolCall("workflow-approval-1", "function", "requestWorkflowApproval", "{}")))
                .build());
        appendMessage(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponse(
                            "workflow-approval-1", "requestWorkflowApproval",
                            JSON_MAPPER.writeValueAsString(
                                Map.of(
                                    "jobId", JOB_ID, "kind", "approval-request", "resumeId", RESUME_ID, "resumeUrl",
                                    RESUME_URL)))))
                .build());
    }

    private void appendMessage(Message message) {
        sessionRepository.appendEvent(
            SessionEvent.builder()
                .sessionId(THREAD_ID)
                .message(message)
                .build());
    }

    private List<Message> sessionMessages() {
        List<Message> messages = new ArrayList<>();

        for (SessionEvent sessionEvent : sessionRepository.findEvents(THREAD_ID, EventFilter.all())) {
            messages.add(sessionEvent.getMessage());
        }

        return messages;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> decisionOf(Message message) {
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) message;

        ToolResponse toolResponse = toolResponseMessage.getResponses()
            .getFirst();

        return JSON_MAPPER.readValue(toolResponse.responseData(), Map.class);
    }

    private static AiHubChat createChat() {
        AiHubChat aiHubChat = new AiHubChat(3L);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setTitle("Approval Test");

        return aiHubChat;
    }
}
