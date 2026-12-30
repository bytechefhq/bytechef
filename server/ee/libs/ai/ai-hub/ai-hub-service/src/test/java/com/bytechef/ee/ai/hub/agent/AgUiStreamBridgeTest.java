/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.event.BaseEvent;
import com.agui.core.event.CustomEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.RunFinishedEvent;
import com.agui.core.event.TextMessageContentEvent;
import com.agui.core.event.TextMessageEndEvent;
import com.agui.core.event.TextMessageStartEvent;
import com.agui.core.event.ToolCallEndEvent;
import com.agui.core.event.ToolCallStartEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AgUiStreamBridgeTest {

    private static final String MESSAGE_ID = "msg-1";
    private static final String THREAD_ID = "thread-1";
    private static final String RUN_ID = "run-1";
    private static final String WAITING_MESSAGE = "The workflow is waiting for a response before it can continue.";

    private AgentSubscriber subscriber;
    private WebhookResumeRegistry webhookResumeRegistry;
    private AtomicInteger streamErrorCount;
    private AtomicInteger finalizeCount;
    private AgUiStreamBridge agUiStreamBridge;
    private LongFunction<Optional<Map<String, Object>>> waitingRequestLookup = jobId -> Optional.empty();

    @BeforeEach
    void setUp() {
        subscriber = mock(AgentSubscriber.class);
        webhookResumeRegistry =
            new WebhookResumeRegistry(new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME));
        streamErrorCount = new AtomicInteger();
        finalizeCount = new AtomicInteger();

        agUiStreamBridge = createBridge(jobId -> {});
    }

    @Test
    void testTextChunkEmitsStartAndContent() {
        agUiStreamBridge.onEvent("hello");

        verify(subscriber, times(1)).onTextMessageStartEvent(any(TextMessageStartEvent.class));

        ArgumentCaptor<TextMessageContentEvent> contentCaptor = ArgumentCaptor.forClass(TextMessageContentEvent.class);

        verify(subscriber).onTextMessageContentEvent(contentCaptor.capture());

        TextMessageContentEvent contentEvent = contentCaptor.getValue();

        assertThat(contentEvent.getDelta()).isEqualTo("hello");
    }

    @Test
    void testMultipleChunksFireStartOnlyOnce() {
        agUiStreamBridge.onEvent("hello ");
        agUiStreamBridge.onEvent("world");

        verify(subscriber, times(1)).onTextMessageStartEvent(any());
        verify(subscriber, times(2)).onTextMessageContentEvent(any());
        assertThat(agUiStreamBridge.getAccumulatedAssistantText()).isEqualTo("hello world");
    }

    @Test
    void testStartEventReportsTheJobId() {
        AtomicLong seen = new AtomicLong();
        AgUiStreamBridge agUiStreamBridge = createBridge(seen::set);

        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", "77")));

        assertThat(seen.get()).isEqualTo(77L);
        verify(subscriber, never()).onEvent(any());
    }

    @Test
    void testOnlyTheFirstStartEventReportsTheJobId() {
        List<Long> seenJobIds = new ArrayList<>();
        AgUiStreamBridge agUiStreamBridge = createBridge(seenJobIds::add);

        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 11L)));
        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 12L)));

        assertThat(seenJobIds).containsExactly(11L);
    }

    @Test
    void testStartEventWithUnparsableJobIdReportsNothing() {
        AtomicInteger calls = new AtomicInteger();
        AgUiStreamBridge agUiStreamBridge = createBridge(jobId -> calls.incrementAndGet());

        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", "not-a-number")));

        assertThat(calls.get()).isZero();
    }

    @Test
    void testAskUserQuestionRegistersResumeUrlAndEmitsCustomEvent() {
        Map<String, Object> payload = Map.of(
            "ask_user_question", true,
            "questions", List.of("Which option?"),
            "resumeUrl", "https://example.com/resume/abc");

        agUiStreamBridge.onEvent(payload);

        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isEqualTo("https://example.com/resume/abc");

        ArgumentCaptor<CustomEvent> eventCaptor = ArgumentCaptor.forClass(CustomEvent.class);

        verify(subscriber).onCustomEvent(eventCaptor.capture());

        CustomEvent customEvent = eventCaptor.getValue();

        assertThat(customEvent.getName()).isEqualTo(AgUiStreamBridge.ASK_WORKFLOW_QUESTION_EVENT_NAME);
        verify(subscriber, never()).onTextMessageStartEvent(any());
        verify(subscriber, never()).onRunErrorEvent(any());
        assertThat(finalizeCount.get()).isZero();
    }

    @Test
    void testAskUserQuestionWithoutResumeUrlShowsTheQuestionAndRegistersNoResume() {
        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 9L)));
        agUiStreamBridge.onEvent(
            Map.of("__eventType", "ask_user_question", "questions", List.of(Map.of("question", "Which account?"))));

        ArgumentCaptor<CustomEvent> eventCaptor = ArgumentCaptor.forClass(CustomEvent.class);

        verify(subscriber).onCustomEvent(eventCaptor.capture());

        CustomEvent customEvent = eventCaptor.getValue();

        assertThat(customEvent.getName()).isEqualTo(AgUiStreamBridge.ASK_WORKFLOW_QUESTION_EVENT_NAME);
        assertThat(webhookResumeRegistry.consume(THREAD_ID)).isNull();
        verify(subscriber, never()).onRunErrorEvent(any());
        assertThat(streamErrorCount.get()).isZero();
        assertThat(finalizeCount.get()).isZero();

        agUiStreamBridge.onComplete();

        verify(subscriber).onRunFinishedEvent(any());
        assertThat(streamErrorCount.get()).isZero();
        assertThat(finalizeCount.get()).isEqualTo(1);
    }

    @Test
    void testAiAgentSseEventPassesThroughWithoutItsTypeKey() {
        agUiStreamBridge.onEvent(Map.of("__eventType", "tool_execution", "toolName", "search"));

        ArgumentCaptor<CustomEvent> eventCaptor = ArgumentCaptor.forClass(CustomEvent.class);

        verify(subscriber).onCustomEvent(eventCaptor.capture());

        CustomEvent customEvent = eventCaptor.getValue();

        assertThat(customEvent.getName()).isEqualTo("tool_execution");
        assertThat(customEvent.getValue()).isEqualTo(Map.of("toolName", "search"));
        assertThat(agUiStreamBridge.getAccumulatedAssistantText()).isNull();
    }

    @Test
    void testUnrecognisedMapEmitsGenericCustomEvent() {
        agUiStreamBridge.onEvent(Map.of("some_other_key", "value"));

        ArgumentCaptor<CustomEvent> eventCaptor = ArgumentCaptor.forClass(CustomEvent.class);

        verify(subscriber).onCustomEvent(eventCaptor.capture());

        CustomEvent customEvent = eventCaptor.getValue();

        assertThat(customEvent.getName()).isEqualTo(AgUiStreamBridge.WORKFLOW_EVENT_NAME);
    }

    @Test
    void testNonTextNonMapPayloadIsDropped() {
        agUiStreamBridge.onEvent(123L);

        verify(subscriber, never()).onEvent(any());
    }

    @Test
    void testOnCompleteAfterTextEmitsEndAndFinished() {
        agUiStreamBridge.onEvent("hi");
        agUiStreamBridge.onComplete();

        verify(subscriber).onTextMessageEndEvent(any(TextMessageEndEvent.class));
        verify(subscriber).onRunFinishedEvent(any(RunFinishedEvent.class));
    }

    @Test
    void testOnCompleteWithoutPriorTextSkipsTextEnd() {
        agUiStreamBridge.onComplete();

        verify(subscriber, never()).onTextMessageEndEvent(any());
        verify(subscriber).onRunFinishedEvent(any());
    }

    @Test
    void testOnCompleteFinalizesOnceWithoutStoppingTheJob() {
        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 5L)));
        agUiStreamBridge.onComplete();
        agUiStreamBridge.onComplete();

        verify(subscriber, times(1)).onRunFinishedEvent(any());
        assertThat(streamErrorCount.get()).isZero();
        assertThat(finalizeCount.get()).isEqualTo(1);
    }

    @Test
    void testOnSuspendThenOnCompleteFinishesOnce() {
        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 5L)));
        agUiStreamBridge.onSuspend();
        agUiStreamBridge.onComplete();

        verify(subscriber, times(1)).onRunFinishedEvent(any());
        assertThat(finalizeCount.get()).isEqualTo(1);
    }

    @Test
    void testOnSuspendWithoutAnyReplyTellsTheUserTheWorkflowIsWaiting() {
        agUiStreamBridge.onEvent(Map.of("__eventType", "tool_execution", "toolName", "search"));
        agUiStreamBridge.onSuspend();

        ArgumentCaptor<TextMessageContentEvent> contentCaptor = ArgumentCaptor.forClass(TextMessageContentEvent.class);

        verify(subscriber).onTextMessageContentEvent(contentCaptor.capture());

        TextMessageContentEvent contentEvent = contentCaptor.getValue();

        assertThat(contentEvent.getDelta()).isEqualTo(WAITING_MESSAGE);
        assertThat(agUiStreamBridge.getAccumulatedAssistantText()).isEqualTo(WAITING_MESSAGE);
        verify(subscriber).onTextMessageEndEvent(any(TextMessageEndEvent.class));
        verify(subscriber).onRunFinishedEvent(any(RunFinishedEvent.class));
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testOnSuspendTellsWhereARequestThatDidNotComeToTheChatWasAsked(boolean textStreamed) {
        Map<String, Object> waitingRequest = Map.of("askedIn", "APPROVAL_TASKS", "resumeId", "notice-1");

        waitingRequestLookup = jobId -> jobId == 5 ? Optional.of(waitingRequest) : Optional.empty();

        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 5L)));

        if (textStreamed) {
            agUiStreamBridge.onEvent("I need an approval first.");
        }

        agUiStreamBridge.onSuspend();

        ArgumentCaptor<CustomEvent> customCaptor = ArgumentCaptor.forClass(CustomEvent.class);

        verify(subscriber).onCustomEvent(customCaptor.capture());

        CustomEvent customEvent = customCaptor.getValue();

        assertThat(customEvent.getName()).isEqualTo("approval_request");
        assertThat(customEvent.getValue()).isEqualTo(waitingRequest);
        assertThat(agUiStreamBridge.getApprovalRequests()).containsExactly(waitingRequest);
        verify(subscriber, times(textStreamed ? 1 : 0)).onTextMessageContentEvent(any());
        verify(subscriber).onRunFinishedEvent(any());
    }

    @Test
    void testOnSuspendAfterAnApprovalRequestLooksUpNothing() {
        waitingRequestLookup = jobId -> {
            throw new AssertionError("No lookup expected");
        };

        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 5L)));
        agUiStreamBridge.onEvent(Map.of("__eventType", "approval_request", "resumeId", "resume-token"));
        agUiStreamBridge.onSuspend();

        assertThat(agUiStreamBridge.getApprovalRequests()).hasSize(1);
    }

    @Test
    void testOnSuspendStillEndsTheTurnWhenTheLookupFails() {
        waitingRequestLookup = jobId -> {
            throw new IllegalStateException("DB down");
        };

        agUiStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 5L)));
        agUiStreamBridge.onSuspend();

        assertThat(agUiStreamBridge.getAccumulatedAssistantText()).isEqualTo(WAITING_MESSAGE);
        verify(subscriber).onRunFinishedEvent(any());
    }

    @Test
    void testOnSuspendAfterTextAddsNoWaitingMessage() {
        agUiStreamBridge.onEvent("I need an approval first.");
        agUiStreamBridge.onSuspend();

        assertThat(agUiStreamBridge.getAccumulatedAssistantText()).isEqualTo("I need an approval first.");
        verify(subscriber, times(1)).onTextMessageContentEvent(any());
    }

    @Test
    void testOnSuspendAfterAQuestionAddsNoWaitingMessage() {
        agUiStreamBridge.onEvent(
            Map.of("__eventType", "ask_user_question", "questions", List.of(Map.of("question", "Which account?"))));
        agUiStreamBridge.onSuspend();

        verify(subscriber, never()).onTextMessageContentEvent(any());
        verify(subscriber).onRunFinishedEvent(any());
    }

    @Test
    void testOnSuspendAfterAnApprovalRequestAddsNoWaitingMessage() {
        agUiStreamBridge.onEvent(
            Map.of("__eventType", "approval_request", "formTitle", "Send the report?", "resumeId", "resume-token"));
        agUiStreamBridge.onSuspend();

        verify(subscriber, never()).onTextMessageContentEvent(any());
        verify(subscriber).onRunFinishedEvent(any());

        assertThat(agUiStreamBridge.getApprovalRequests())
            .containsExactly(Map.of("formTitle", "Send the report?", "resumeId", "resume-token"));
    }

    @Test
    void testOnCompleteWithoutAnyReplyAddsNoWaitingMessage() {
        agUiStreamBridge.onComplete();

        verify(subscriber, never()).onTextMessageContentEvent(any());
    }

    @Test
    void testOnErrorEmitsRunErrorEventOnceAndFinalizesOnce() {
        agUiStreamBridge.onError(new IllegalStateException("workflow failed"));
        agUiStreamBridge.onError(new IllegalStateException("again"));

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, times(1)).onRunErrorEvent(errorCaptor.capture());

        RunErrorEvent runErrorEvent = errorCaptor.getValue();

        assertThat(runErrorEvent.getError()).isEqualTo("workflow failed");
        assertThat(streamErrorCount.get()).isEqualTo(1);
        assertThat(finalizeCount.get()).isEqualTo(1);
    }

    @Test
    void testOnCompleteAfterOnErrorIsIgnored() {
        agUiStreamBridge.onError(new IllegalStateException("workflow failed"));
        agUiStreamBridge.onComplete();

        verify(subscriber, never()).onRunFinishedEvent(any());
        assertThat(finalizeCount.get()).isEqualTo(1);
    }

    @Test
    void testThrowingFinalizerDoesNotEscape() {
        AgUiStreamBridge agUiStreamBridge = new AgUiStreamBridge(
            subscriber, MESSAGE_ID, THREAD_ID, RUN_ID, webhookResumeRegistry, jobId -> {},
            streamErrorCount::incrementAndGet,
            () -> {
                throw new IllegalStateException("finalize failed");
            }, jobId -> Optional.empty());

        agUiStreamBridge.onComplete();

        verify(subscriber).onRunFinishedEvent(any());
    }

    @Test
    void testEventsAfterCompleteAreDropped() {
        agUiStreamBridge.onComplete();
        agUiStreamBridge.onEvent("late chunk");

        verify(subscriber, never()).onTextMessageContentEvent(any());
        verify(subscriber, never()).onTextMessageStartEvent(any());
    }

    @Test
    void testOnErrorRunsTheStreamErrorCallbackOnceBeforeTheRunError() {
        List<String> calls = new ArrayList<>();

        doAnswer(invocation -> calls.add("runError"))
            .when(subscriber)
            .onRunErrorEvent(any());

        AgUiStreamBridge agUiStreamBridge = new AgUiStreamBridge(
            subscriber, MESSAGE_ID, THREAD_ID, RUN_ID, webhookResumeRegistry, jobId -> {},
            () -> calls.add("streamError"), () -> {}, jobId -> Optional.empty());

        agUiStreamBridge.onError(new RuntimeException("workflow failed"));
        agUiStreamBridge.onError(new RuntimeException("again"));

        assertThat(calls).containsExactly("streamError", "runError");
    }

    @Test
    void testThrowingStreamErrorCallbackDoesNotSuppressTheRunError() {
        AgUiStreamBridge agUiStreamBridge = new AgUiStreamBridge(
            subscriber, MESSAGE_ID, THREAD_ID, RUN_ID, webhookResumeRegistry, jobId -> {}, () -> {
                throw new IllegalStateException("coordinator down");
            }, finalizeCount::incrementAndGet, jobId -> Optional.empty());

        agUiStreamBridge.onError(new RuntimeException("workflow failed"));

        verify(subscriber).onRunErrorEvent(any(RunErrorEvent.class));
        assertThat(finalizeCount.get()).isEqualTo(1);
    }

    @Test
    void testEnrichedTaskStartedRendersAsToolCallChip() {
        agUiStreamBridge.onEvent(
            Map.of(
                "event", "task_started",
                "payload", Map.of("taskExecutionId", 7L, "name", "slack_1", "type", "slack/v1/sendMessage")));

        ArgumentCaptor<BaseEvent> eventCaptor = ArgumentCaptor.forClass(BaseEvent.class);

        verify(subscriber, times(2)).onEvent(eventCaptor.capture());

        List<BaseEvent> events = eventCaptor.getAllValues();

        assertThat(events.get(0)).isInstanceOf(ToolCallStartEvent.class);

        ToolCallStartEvent toolCallStartEvent = (ToolCallStartEvent) events.get(0);

        assertThat(toolCallStartEvent.getToolCallId()).isEqualTo("task-7");
        assertThat(toolCallStartEvent.getToolCallName()).isEqualTo("slack_1");
        assertThat(toolCallStartEvent.getParentMessageId()).isEqualTo(MESSAGE_ID);
        assertThat(events.get(1)).isInstanceOf(ToolCallEndEvent.class);
        verify(subscriber, never()).onTextMessageStartEvent(any());
    }

    @Test
    void testTaskStartedFallsBackToTheTaskType() {
        agUiStreamBridge.onEvent(
            Map.of("event", "task_started", "payload", Map.of("taskExecutionId", 7L, "type", "slack/v1/sendMessage")));

        ArgumentCaptor<BaseEvent> eventCaptor = ArgumentCaptor.forClass(BaseEvent.class);

        verify(subscriber, times(2)).onEvent(eventCaptor.capture());

        ToolCallStartEvent toolCallStartEvent = (ToolCallStartEvent) eventCaptor.getAllValues()
            .get(0);

        assertThat(toolCallStartEvent.getToolCallName()).isEqualTo("slack/v1/sendMessage");
    }

    @Test
    void testTaskStartedWithoutUsableLabelIsDropped() {
        agUiStreamBridge.onEvent(Map.of("event", "task_started", "payload", Map.of("taskExecutionId", 7L)));

        verify(subscriber, never()).onEvent(any());
        verify(subscriber, never()).onTextMessageStartEvent(any());
    }

    @Test
    void testResultRendersOnlyWhenNothingWasStreamed() {
        agUiStreamBridge.onEvent(Map.of("event", "result", "result", Map.of("message", "final reply")));

        ArgumentCaptor<TextMessageContentEvent> contentCaptor = ArgumentCaptor.forClass(TextMessageContentEvent.class);

        verify(subscriber).onTextMessageContentEvent(contentCaptor.capture());

        TextMessageContentEvent textMessageContentEvent = contentCaptor.getValue();

        assertThat(textMessageContentEvent.getDelta()).isEqualTo("final reply");
        assertThat(agUiStreamBridge.getAccumulatedAssistantText()).isEqualTo("final reply");
    }

    @Test
    void testResultIsSkippedAfterStreamedText() {
        agUiStreamBridge.onEvent("streamed text");
        agUiStreamBridge.onEvent(Map.of("event", "result", "result", Map.of("message", "streamed text")));

        verify(subscriber, times(1)).onTextMessageContentEvent(any());
    }

    @Test
    void testChunkRacingCompletionIsNeverEmittedAfterRunFinished() throws InterruptedException {
        List<BaseEvent> emittedEvents = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch chunkDispatchEnteredLatch = new CountDownLatch(1);
        CountDownLatch chunkDispatchReleaseLatch = new CountDownLatch(1);

        doAnswer(invocation -> {
            BaseEvent event = invocation.getArgument(0);

            if (event instanceof TextMessageStartEvent) {
                chunkDispatchEnteredLatch.countDown();

                assertThat(chunkDispatchReleaseLatch.await(5, TimeUnit.SECONDS)).isTrue();
            }

            emittedEvents.add(event);

            return null;
        }).when(subscriber)
            .onEvent(any(BaseEvent.class));

        Thread streamThread = new Thread(() -> agUiStreamBridge.onEvent("late chunk"));

        streamThread.start();

        assertThat(chunkDispatchEnteredLatch.await(5, TimeUnit.SECONDS)).isTrue();

        Thread listenerThread = new Thread(agUiStreamBridge::onComplete);

        listenerThread.start();

        awaitBlockedOrTerminated(listenerThread);

        chunkDispatchReleaseLatch.countDown();

        streamThread.join(5000);
        listenerThread.join(5000);

        List<Class<?>> emittedEventTypes = emittedEvents.stream()
            .<Class<?>>map(Object::getClass)
            .toList();

        assertThat(emittedEventTypes).containsExactly(
            TextMessageStartEvent.class, TextMessageContentEvent.class, TextMessageEndEvent.class,
            RunFinishedEvent.class);
        assertThat(finalizeCount.get()).isEqualTo(1);
    }

    @Test
    void testJobIdCallbackRunsWithoutHoldingTheDispatchLock() throws InterruptedException {
        CountDownLatch callbackEnteredLatch = new CountDownLatch(1);
        CountDownLatch completeFinishedLatch = new CountDownLatch(1);
        AtomicBoolean completedWhileCallbackRunning = new AtomicBoolean();

        AgUiStreamBridge lockProbeBridge = createBridge(jobId -> {
            callbackEnteredLatch.countDown();

            try {
                completedWhileCallbackRunning.set(completeFinishedLatch.await(2, TimeUnit.SECONDS));
            } catch (InterruptedException exception) {
                Thread.currentThread()
                    .interrupt();
            }
        });

        Thread streamThread = new Thread(
            () -> lockProbeBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", "5"))));

        streamThread.start();

        assertThat(callbackEnteredLatch.await(5, TimeUnit.SECONDS)).isTrue();

        Thread listenerThread = new Thread(() -> {
            lockProbeBridge.onComplete();

            completeFinishedLatch.countDown();
        });

        listenerThread.start();

        streamThread.join(5000);
        listenerThread.join(5000);

        assertThat(completedWhileCallbackRunning.get()).isTrue();
        assertThat(finalizeCount.get()).isEqualTo(1);
    }

    private static void awaitBlockedOrTerminated(Thread thread) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);

        while (System.nanoTime() < deadline) {
            Thread.State state = thread.getState();

            if (state == Thread.State.BLOCKED || state == Thread.State.WAITING || state == Thread.State.TERMINATED) {
                return;
            }

            Thread.sleep(5);
        }

        throw new AssertionError("Thread " + thread.getName() + " neither blocked nor terminated");
    }

    private AgUiStreamBridge createBridge(LongConsumer onJobId) {
        return new AgUiStreamBridge(
            subscriber, MESSAGE_ID, THREAD_ID, RUN_ID, webhookResumeRegistry, onJobId,
            streamErrorCount::incrementAndGet,
            finalizeCount::incrementAndGet, jobId -> waitingRequestLookup.apply(jobId));
    }
}
