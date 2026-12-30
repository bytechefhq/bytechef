/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.event.CustomEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.TextMessageContentEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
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
class WebhookBridgeAgentResumeTest {

    private static final String THREAD_ID = "00000000-0000-0000-0000-00000000004e";
    private static final long CHAT_ID = 11L;
    private static final String RESUME_ID = "answer-token";
    private static final String RESUME_URL = "https://bytechef.example.com/job/resume/" + RESUME_ID;

    private WebhookWorkflowExecutor webhookWorkflowExecutor;
    private AiHubChatService aiHubChatService;
    private WebhookResumeRegistry webhookResumeRegistry;
    private JsonMapper jsonMapper;
    private AgentSubscriber subscriber;
    private SessionRepository sessionRepository;
    private JobFacade jobFacade;
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;

    private final WorkflowChatRequestFollower workflowChatRequestFollower = mock(WorkflowChatRequestFollower.class);

    @BeforeEach
    void setUp() {
        webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);
        aiHubChatService = mock(AiHubChatService.class);
        webhookResumeRegistry = new WebhookResumeRegistry(
            new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME));
        jsonMapper = JsonMapper.builder()
            .build();
        subscriber = mock(AgentSubscriber.class);
        sessionRepository = InMemorySessionRepository.builder()
            .build();
        jobFacade = mock(JobFacade.class);
        inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();

        when(aiHubChatService.findByThreadId(THREAD_ID)).thenReturn(Optional.of(createWorkflowChat()));
    }

    @Test
    void testResumeSendsTheAnswerToTheSuspendedJobInThisServer() throws AGUIException {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent("Got your answer.");
            sseStreamBridge.onComplete();
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("My answer is 42")), subscriber);

        ArgumentCaptor<TextMessageContentEvent> contentCaptor = ArgumentCaptor.forClass(TextMessageContentEvent.class);

        verify(subscriber, timeout(5000)).onTextMessageContentEvent(contentCaptor.capture());
        verify(subscriber, timeout(5000)).onRunFinishedEvent(any());

        assertThat(contentCaptor.getValue()
            .getDelta()).isEqualTo("Got your answer.");

        verify(webhookWorkflowExecutor).resumeStreaming(
            eq(RESUME_ID),
            eq(
                Map.of(
                    "message", "My answer is 42", "chatId", THREAD_ID, "conversationId", "workflow-chat:" + THREAD_ID,
                    "attachments", List.of())),
            any(SseStreamBridge.class));
    }

    @Test
    void testATypedMessageNeverCarriesAPerson() throws AGUIException {
        givenResume(JobResumeOutcome.NOT_ALLOWED, null);

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("I approve")), subscriber);

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunErrorEvent(errorCaptor.capture());
        verify(webhookWorkflowExecutor).resumeStreaming(eq(RESUME_ID), anyMap(), any(SseStreamBridge.class));
        verify(webhookWorkflowExecutor, never()).resumeStreaming(any(), any(), any(), any());

        RunErrorEvent runErrorEvent = errorCaptor.getValue();

        assertThat(runErrorEvent.getError())
            .isEqualTo("You can't answer this. Ask the person who set it up for access.");
    }

    @Test
    void testResumeOfASuspendThatIsGoneEndsWithARunError() throws AGUIException {
        givenResume(JobResumeOutcome.GONE, null);

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunErrorEvent(errorCaptor.capture());
        verify(subscriber, timeout(5000)).onRunFinalized(any());

        assertThat(errorCaptor.getValue()
            .getError()).isEqualTo("This question has expired or was already answered.");
        assertThat(sessionMessages()).isEmpty();
    }

    @Test
    void testResumeOfAJobThatIsNotSuspendedYetAsksToTryAgain() throws AGUIException {
        givenResume(JobResumeOutcome.NOT_YET_SUSPENDED, null);

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunErrorEvent(errorCaptor.capture());

        assertThat(errorCaptor.getValue()
            .getError()).isEqualTo("The workflow is not ready for an answer yet. Please try again.");
    }

    @Test
    void testResumeOfAFailedJobSaysTheAnswerCouldNotBeSent() throws AGUIException {
        givenResume(JobResumeOutcome.JOB_FAILED, null);

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunErrorEvent(errorCaptor.capture());

        assertThat(errorCaptor.getValue()
            .getError()).isEqualTo("Could not send your answer to the workflow.");
    }

    @Test
    void testResumeThatThrowsEndsWithARunError() throws AGUIException {
        when(webhookWorkflowExecutor.resumeStreaming(anyString(), anyMap(), any(SseStreamBridge.class)))
            .thenThrow(new IllegalStateException("Resume failed"));

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunErrorEvent(errorCaptor.capture());
        verify(subscriber, timeout(5000)).onRunFinalized(any());

        assertThat(errorCaptor.getValue()
            .getError()).isEqualTo("Resume failed");
    }

    @Test
    void testStreamingResumeEmitsTextChunksAsTheyArrive() throws AGUIException {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent("First chunk");
            sseStreamBridge.onEvent("Second chunk");
            sseStreamBridge.onComplete();
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        ArgumentCaptor<TextMessageContentEvent> contentCaptor = ArgumentCaptor.forClass(TextMessageContentEvent.class);

        verify(subscriber, timeout(5000).times(2)).onTextMessageContentEvent(contentCaptor.capture());

        List<String> deltas = contentCaptor.getAllValues()
            .stream()
            .map(TextMessageContentEvent::getDelta)
            .toList();

        assertThat(deltas).containsExactly("First chunk", "Second chunk");
    }

    @Test
    void testStreamingResumeReplyIsPersistedWithTheUserMessage() throws AGUIException {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent("First chunk");
            sseStreamBridge.onEvent("Second chunk");
            sseStreamBridge.onComplete();
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("My answer is 42")), subscriber);

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        assertThat(sessionMessages())
            .extracting(Message::getMessageType, Message::getText)
            .containsExactly(
                tuple(MessageType.USER, "My answer is 42"), tuple(MessageType.ASSISTANT, "First chunkSecond chunk"));
    }

    @Test
    void testStreamingResumeReplyThatArrivesAfterTheTurnStartedIsPersisted() throws AGUIException {
        AtomicReference<SseStreamBridge> sseStreamBridgeReference = new AtomicReference<>();

        givenResume(JobResumeOutcome.OK, sseStreamBridgeReference::set);

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("My answer is 42")), subscriber);

        verify(webhookWorkflowExecutor, timeout(5000)).resumeStreaming(
            eq(RESUME_ID), anyMap(), any(SseStreamBridge.class));
        verify(subscriber, never()).onRunFinalized(any());

        SseStreamBridge sseStreamBridge = sseStreamBridgeReference.get();

        sseStreamBridge.onEvent("Later reply");
        sseStreamBridge.onComplete();

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        assertThat(sessionMessages())
            .extracting(Message::getMessageType, Message::getText)
            .containsExactly(
                tuple(MessageType.USER, "My answer is 42"), tuple(MessageType.ASSISTANT, "Later reply"));
    }

    @Test
    void testStreamingResumeThatPausesAgainWithoutAReplyShowsAndPersistsTheWaitingMessage() throws AGUIException {
        givenResume(JobResumeOutcome.OK, SseStreamBridge::onSuspend);

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("Yes")), subscriber);

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(subscriber).onTextMessageContentEvent(any(TextMessageContentEvent.class));

        assertThat(sessionMessages())
            .extracting(Message::getMessageType, Message::getText)
            .containsExactly(
                tuple(MessageType.USER, "Yes"),
                tuple(MessageType.ASSISTANT, "The workflow is waiting for a response before it can continue."));
    }

    @Test
    void testStreamingResumeResultEventIsShownAndPersistedAsTheReply() throws AGUIException {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent(Map.of("event", "result", "result", Map.of("message", "Final answer")));
            sseStreamBridge.onComplete();
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("My answer is 42")), subscriber);

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        assertThat(sessionMessages())
            .extracting(Message::getMessageType, Message::getText)
            .containsExactly(
                tuple(MessageType.USER, "My answer is 42"), tuple(MessageType.ASSISTANT, "Final answer"));
    }

    @Test
    void testStreamingResumeMapEventIsEmittedAsACustomEvent() throws AGUIException {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent(Map.of("event-type", "thinking", "text", "hmm"));
            sseStreamBridge.onComplete();
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        verify(subscriber, timeout(5000)).onCustomEvent(any(CustomEvent.class));
    }

    @Test
    void testResumeUrlIsConsumedBeforeTheResume() throws AGUIException {
        AtomicReference<String> pendingResumeUrlReference = new AtomicReference<>("not checked");

        doAnswer(invocation -> {
            pendingResumeUrlReference.set(webhookResumeRegistry.consume(THREAD_ID));

            SseStreamBridge sseStreamBridge = invocation.getArgument(2);

            sseStreamBridge.onComplete();

            return JobResumeOutcome.OK;
        })
            .when(webhookWorkflowExecutor)
            .resumeStreaming(eq(RESUME_ID), anyMap(), any(SseStreamBridge.class));

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        assertThat(pendingResumeUrlReference.get())
            .as("Resume URL must be consumed before the resume so duplicates start fresh executions")
            .isNull();
    }

    @Test
    void testStopBeforeTheResumedJobIdArrivesStopsTheJobOnce() throws AGUIException {
        Sinks.Empty<Void> stopSink = givenStopSink();

        stopSink.tryEmitEmpty();

        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", "77")));
            sseStreamBridge.onEvent("First chunk");
            sseStreamBridge.onComplete();
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(jobFacade, times(1)).stopJob(77L);
    }

    @Test
    void testStopAfterTheResumedJobIdArrivedStopsTheJobOnce() throws AGUIException {
        Sinks.Empty<Void> stopSink = givenStopSink();
        AtomicReference<SseStreamBridge> sseStreamBridgeReference = new AtomicReference<>();

        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridgeReference.set(sseStreamBridge);

            sseStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", "77")));
            sseStreamBridge.onEvent("First chunk");
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        verify(subscriber, timeout(5000)).onTextMessageContentEvent(any(TextMessageContentEvent.class));
        verify(jobFacade, never()).stopJob(anyLong());

        stopSink.tryEmitEmpty();

        verify(jobFacade).stopJob(77L);

        SseStreamBridge sseStreamBridge = sseStreamBridgeReference.get();

        sseStreamBridge.onSuspend();

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(jobFacade, times(1)).stopJob(77L);
    }

    @Test
    void testStopOnAResumedTurnStopsTheJobTheEarlierTurnReported() throws AGUIException {
        Sinks.Empty<Void> stopSink = givenStopSink();
        AtomicReference<SseStreamBridge> sseStreamBridgeReference = new AtomicReference<>();

        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridgeReference.set(sseStreamBridge);

            sseStreamBridge.onEvent("First chunk");
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL, 81L);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        verify(subscriber, timeout(5000)).onTextMessageContentEvent(any(TextMessageContentEvent.class));

        stopSink.tryEmitEmpty();

        verify(jobFacade).stopJob(81L);

        SseStreamBridge sseStreamBridge = sseStreamBridgeReference.get();

        sseStreamBridge.onSuspend();

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(jobFacade, times(1)).stopJob(81L);
    }

    @Test
    void testAQuestionAskedOnAResumedTurnKeepsTheJobForTheNextResume() throws AGUIException {
        String nextResumeUrl = "https://bytechef.example.com/job/resume/next-token";

        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent(
                Map.of(
                    "ask_user_question", true, "questions", List.of(Map.of("question", "Which account?")),
                    "resumeUrl", nextResumeUrl));
            sseStreamBridge.onSuspend();
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL, 83L);

        createAgent().runAgent(parametersOf(buildInput("ping")), subscriber);

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(subscriber, never()).onTextMessageContentEvent(any(TextMessageContentEvent.class));

        assertThat(webhookResumeRegistry.consumePending(THREAD_ID))
            .isEqualTo(new WebhookResumeRegistry.PendingResume(nextResumeUrl, 83L));
    }

    @Test
    void testResumedJobFailureEmitsRunErrorAndPersistsNoReply() throws AGUIException {
        givenResume(JobResumeOutcome.OK, sseStreamBridge -> {
            sseStreamBridge.onEvent("Partial");
            sseStreamBridge.onError(new RuntimeException("Job failed: boom"));
            sseStreamBridge.onEvent("After");
        });

        webhookResumeRegistry.register(THREAD_ID, RESUME_URL);

        createAgent().runAgent(parametersOf(buildInput("My answer is 42")), subscriber);

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunErrorEvent(errorCaptor.capture());
        verify(subscriber, timeout(5000)).onRunFinalized(any());

        assertThat(errorCaptor.getValue()
            .getError()).contains("Job failed: boom");

        verify(subscriber, never()).onRunFinishedEvent(any());

        assertThat(sessionMessages()).extracting(Message::getMessageType)
            .doesNotContain(MessageType.ASSISTANT);
    }

    @Test
    void testResumeIdIsTheLastPathSegmentOfTheResumeUrl() {
        assertThat(WebhookBridgeAgent.resumeIdOf("https://bytechef.example.com/job/resume/abc.def")).isEqualTo(
            "abc.def");
        assertThat(WebhookBridgeAgent.resumeIdOf("https://bytechef.example.com/job/resume/abc/")).isEqualTo("abc");
        assertThat(WebhookBridgeAgent.resumeIdOf("https://bytechef.example.com/job/resume/abc?x=1#y")).isEqualTo(
            "abc");
    }

    private void givenResume(JobResumeOutcome outcome, Consumer<SseStreamBridge> resumedRun) {
        doAnswer(invocation -> {
            SseStreamBridge sseStreamBridge = invocation.getArgument(2);

            if (outcome == JobResumeOutcome.OK && resumedRun != null) {
                resumedRun.accept(sseStreamBridge);
            }

            return outcome;
        })
            .when(webhookWorkflowExecutor)
            .resumeStreaming(eq(RESUME_ID), anyMap(), any(SseStreamBridge.class));
    }

    private Sinks.Empty<Void> givenStopSink() {
        Sinks.Empty<Void> stopSink = Sinks.empty();

        inFlightAiHubRunRegistry = mock(InFlightAiHubRunRegistry.class);

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        return stopSink;
    }

    private List<Message> sessionMessages() {
        return sessionRepository.findEvents(THREAD_ID, EventFilter.all())
            .stream()
            .map(SessionEvent::getMessage)
            .toList();
    }

    private WebhookBridgeAgent createAgent() throws AGUIException {
        WorkflowChatGuard workflowChatGuard = mock(WorkflowChatGuard.class);

        when(workflowChatGuard.tryAdmit(anyString())).thenReturn(WorkflowChatGuard.AdmissionResult.admit());

        return new WebhookBridgeAgent(
            webhookWorkflowExecutor, aiHubChatService, webhookResumeRegistry, jsonMapper,
            new AiHubSessionMemory(sessionRepository, null),
            workflowChatGuard, jobFacade, inFlightAiHubRunRegistry, workflowChatRequestFollower);
    }

    private static AiHubChat createWorkflowChat() {
        AiHubChat aiHubChat = new AiHubChat(3L);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setTitle("Resume Test");
        aiHubChat.setWorkflowExecutionId(
            WorkflowExecutionId.of(PlatformType.AUTOMATION, 1L, "uuid-123", "newChatRequest")
                .toString());

        return aiHubChat;
    }

    private static com.agui.core.agent.RunAgentInput buildInput(String userMessageText) {
        UserMessage userMessage = new UserMessage();

        userMessage.setContent(userMessageText);

        return new com.agui.core.agent.RunAgentInput(
            THREAD_ID, "run-1", new State(), List.<BaseMessage>of(userMessage), List.of(), List.of(), null);
    }

    private static RunAgentParameters parametersOf(com.agui.core.agent.RunAgentInput input) {
        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_TENANT_ID, "acme");

        return RunAgentParameters.builder()
            .threadId(input.threadId())
            .state(state)
            .runId(input.runId())
            .messages(input.messages())
            .forwardedProps(input.forwardedProps())
            .build();
    }
}
