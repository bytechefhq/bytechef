/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.worker.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import com.bytechef.platform.webhook.event.SseStreamEvent;
import com.bytechef.platform.webhook.message.route.SseStreamMessageRoute;
import com.bytechef.tenant.TenantContext;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Flow;
import java.util.concurrent.SubmissionPublisher;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
class SseStreamTaskExecutionPostOutputProcessorTest {

    private static final String TENANT_ID = "public";

    private final MessageBroker messageBroker = mock(MessageBroker.class);

    private final SseStreamTaskExecutionPostOutputProcessor processor =
        new SseStreamTaskExecutionPostOutputProcessor(messageBroker);

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testProcessWithNonSseOutputPassesThrough() {
        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        String regularOutput = "hello";

        Object result = processor.process(taskExecution, regularOutput);

        assertEquals(regularOutput, result);

        verify(messageBroker, never()).send(any(SseStreamMessageRoute.class), any());
    }

    @Test
    void testProcessWithSseEmitterHandlerReturnsNull() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        ActionDefinition.SseEmitterHandler sseEmitterHandler = emitter -> {
            emitter.send("data1");
            emitter.send("data2");
            emitter.complete();
        };

        Object result = processor.process(taskExecution, sseEmitterHandler);

        assertNull(result);
        assertEquals(
            List.of(SseStreamEvent.EVENT_TYPE_DATA, SseStreamEvent.EVENT_TYPE_DATA, SseStreamEvent.EVENT_TYPE_COMPLETE),
            getSentEventTypes());
    }

    @Test
    void testProcessWithSseEmitterHandlerErrorSendsErrorEvent() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        ActionDefinition.SseEmitterHandler sseEmitterHandler = emitter -> {
            emitter.send("data");
            emitter.error(new RuntimeException("test error"));
        };

        Object result = processor.process(taskExecution, sseEmitterHandler);

        assertNull(result);
        assertEquals(List.of(SseStreamEvent.EVENT_TYPE_DATA, SseStreamEvent.EVENT_TYPE_ERROR), getSentEventTypes());
    }

    @Test
    void testProcessWithSuspendAwareSseEmitterHandlerReturnsTheRecordedSuspend() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        ActionContextAware actionContextAware = mock(ActionContextAware.class);

        when(actionContextAware.getSuspend()).thenReturn(new Suspend(Map.of("pendingToolCallId", "call_1"), null));

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = new SuspendAwareSseEmitterHandler(
            emitter -> {
                emitter.send("question");
                emitter.complete();
            },
            actionContextAware);

        Object result = processor.process(taskExecution, suspendAwareSseEmitterHandler);

        Suspend suspend = assertInstanceOf(Suspend.class, result);

        Map<String, ?> continueParameters = suspend.continueParameters();

        assertEquals("call_1", continueParameters.get("pendingToolCallId"));
    }

    @Test
    void testProcessWithSuspendAwareSseEmitterHandlerThatSuspendedSendsNoCompleteEvent() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        ActionContextAware actionContextAware = mock(ActionContextAware.class);

        when(actionContextAware.getSuspend()).thenReturn(new Suspend(Map.of("pendingToolCallId", "call_1"), null));

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = new SuspendAwareSseEmitterHandler(
            ActionDefinition.SseEmitterHandler.SseEmitter::complete, actionContextAware);

        processor.process(taskExecution, suspendAwareSseEmitterHandler);

        verify(messageBroker, never()).send(
            eq(SseStreamMessageRoute.SSE_STREAM_EVENTS),
            argThat((SseStreamEvent sseStreamEvent) -> SseStreamEvent.EVENT_TYPE_COMPLETE.equals(
                sseStreamEvent.getEventType())));
    }

    @Test
    void testProcessWithSuspendAwareSseEmitterHandlerThatDidNotSuspendSendsCompleteEvent() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = new SuspendAwareSseEmitterHandler(
            emitter -> {
                emitter.send("answer");
                emitter.complete();
            },
            mock(ActionContextAware.class));

        Object result = processor.process(taskExecution, suspendAwareSseEmitterHandler);

        assertNull(result);

        verify(messageBroker).send(
            eq(SseStreamMessageRoute.SSE_STREAM_EVENTS),
            argThat((SseStreamEvent sseStreamEvent) -> SseStreamEvent.EVENT_TYPE_COMPLETE.equals(
                sseStreamEvent.getEventType())));
    }

    @Test
    void testProcessReturnsTheOutputTheStreamSetWhenItCompletes() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = new SuspendAwareSseEmitterHandler(
            emitter -> {
                emitter.send("answer");
                emitter.setOutput("answer");
                emitter.complete();
            },
            mock(ActionContextAware.class));

        assertEquals("answer", processor.process(taskExecution, suspendAwareSseEmitterHandler));
    }

    @Test
    void testProcessReturnsNoOutputWhenTheStreamFails() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        ActionDefinition.SseEmitterHandler sseEmitterHandler = emitter -> {
            emitter.setOutput("partial");
            emitter.error(new RuntimeException("test error"));
        };

        assertNull(processor.process(taskExecution, sseEmitterHandler));
    }

    @Test
    void testProcessWithSuspendAwareSseEmitterHandlerThrowsAfterAStreamError() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        ActionContextAware actionContextAware = mock(ActionContextAware.class);

        when(actionContextAware.getSuspend()).thenReturn(new Suspend(Map.of("pendingToolCallId", "call_1"), null));

        RuntimeException streamException = new RuntimeException("agent failed");

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = new SuspendAwareSseEmitterHandler(
            emitter -> emitter.error(streamException), actionContextAware);

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> processor.process(taskExecution, suspendAwareSseEmitterHandler));

        assertSame(streamException, exception.getCause());
        assertEquals(List.of(SseStreamEvent.EVENT_TYPE_ERROR), getSentEventTypes());
    }

    @Test
    void testProcessWithSuspendAwareSseEmitterHandlerWhoseBeforeSuspendFailsSendsAnErrorInsteadOfComplete() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        ActionContextAware actionContextAware = mock(ActionContextAware.class);

        when(actionContextAware.getSuspend()).thenReturn(new Suspend(Map.of("pendingToolCallId", "call_1"), null));

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = new SuspendAwareSseEmitterHandler(
            ActionDefinition.SseEmitterHandler.SseEmitter::complete, actionContextAware).withBeforeSuspend(suspend -> {
                throw new IllegalStateException("Notification failed");
            });

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> processor.process(taskExecution, suspendAwareSseEmitterHandler));

        assertEquals("Notification failed", exception.getMessage());
        assertEquals(List.of(SseStreamEvent.EVENT_TYPE_ERROR), getSentEventTypes());
    }

    @Test
    void testProcessPropagatesADataEventBrokerFailureToTheEmitterSend() {
        TenantContext.setCurrentTenantId("public");

        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        RuntimeException brokerException = new RuntimeException("broker down");

        doThrow(brokerException).when(messageBroker)
            .send(
                eq(SseStreamMessageRoute.SSE_STREAM_EVENTS),
                argThat((SseStreamEvent sseStreamEvent) -> SseStreamEvent.EVENT_TYPE_DATA.equals(
                    sseStreamEvent.getEventType())));

        AtomicReference<RuntimeException> sendFailureReference = new AtomicReference<>();

        ActionDefinition.SseEmitterHandler sseEmitterHandler = emitter -> {
            try {
                emitter.send("question");
            } catch (RuntimeException exception) {
                sendFailureReference.set(exception);
            }

            emitter.complete();
        };

        Object result = processor.process(taskExecution, sseEmitterHandler);

        assertNull(result);
        assertSame(brokerException, sendFailureReference.get());
    }

    @Test
    void testInterruptDuringTheWaitCancelsTheStreamWithoutAnErrorEvent() throws Exception {
        try (SubmissionPublisher<Object> publisher = new SubmissionPublisher<>()) {
            SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = new SuspendAwareSseEmitterHandler(
                emitter -> {
                    emitter.send("chunk");

                    publisher.subscribe(new StreamSubscriber(emitter));
                },
                mock(ActionContextAware.class));

            ProcessOutcome processOutcome = interruptDuringTheWait(
                () -> processor.process(createTaskExecution(), suspendAwareSseEmitterHandler));

            assertThat(processOutcome.failure())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The streamed action of job 100 failed: The SSE stream was interrupted")
                .hasCauseInstanceOf(InterruptedException.class);
            assertThat(processOutcome.interrupted()).isTrue();

            await().until(() -> !publisher.hasSubscribers());
        }

        assertEquals(List.of(SseStreamEvent.EVENT_TYPE_DATA), getSentEventTypes());
    }

    @Test
    void testInterruptCancelsAStreamThatRegistersItsTimeoutListenerLater() throws Exception {
        AtomicReference<ActionDefinition.SseEmitterHandler.SseEmitter> emitterReference = new AtomicReference<>();

        ActionDefinition.SseEmitterHandler sseEmitterHandler = emitterReference::set;

        ProcessOutcome processOutcome = interruptDuringTheWait(
            () -> processor.process(createTaskExecution(), sseEmitterHandler));

        assertThat(processOutcome).isEqualTo(new ProcessOutcome(null, null, true));

        try (SubmissionPublisher<Object> publisher = new SubmissionPublisher<>()) {
            publisher.subscribe(new StreamSubscriber(emitterReference.get()));

            await().until(() -> !publisher.hasSubscribers());
        }
    }

    @Test
    void testInterruptCancelsTheStreamAndKeepsTheInterruptFlagWhenATimeoutListenerFails(CapturedOutput capturedOutput)
        throws Exception {

        AtomicInteger cancelCount = new AtomicInteger();

        ActionDefinition.SseEmitterHandler sseEmitterHandler = emitter -> {
            emitter.addTimeoutListener(() -> {
                throw new IllegalStateException("listener failed");
            });
            emitter.addTimeoutListener(cancelCount::incrementAndGet);
        };

        ProcessOutcome processOutcome = interruptDuringTheWait(
            () -> processor.process(createTaskExecution(), sseEmitterHandler));

        assertThat(processOutcome).isEqualTo(new ProcessOutcome(null, null, true));
        assertThat(cancelCount).hasValue(1);
        assertThat(capturedOutput.getAll())
            .containsPattern("WARN .*A timeout listener of the SSE stream failed")
            .contains("listener failed");
    }

    @Test
    void testInterruptAfterTheStreamSuspendedKeepsTheSuspend() {
        TenantContext.setCurrentTenantId(TENANT_ID);

        ActionContextAware actionContextAware = mock(ActionContextAware.class);
        AtomicInteger cancelCount = new AtomicInteger();
        Thread currentThread = Thread.currentThread();

        when(actionContextAware.getSuspend()).thenReturn(new Suspend(Map.of("pendingToolCallId", "call_1"), null));

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = new SuspendAwareSseEmitterHandler(
            emitter -> {
                emitter.addTimeoutListener(cancelCount::incrementAndGet);
                emitter.complete();

                currentThread.interrupt();
            },
            actionContextAware);

        Object result;

        try {
            result = processor.process(createTaskExecution(), suspendAwareSseEmitterHandler);
        } finally {
            assertThat(Thread.interrupted()).isTrue();
        }

        assertInstanceOf(Suspend.class, result);

        assertThat(cancelCount).hasValue(0);
    }

    private static TaskExecution createTaskExecution() {
        TaskExecution taskExecution = TaskExecution.builder()
            .build();

        taskExecution.setJobId(100L);

        return taskExecution;
    }

    private List<String> getSentEventTypes() {
        ArgumentCaptor<SseStreamEvent> sseStreamEventArgumentCaptor = ArgumentCaptor.forClass(SseStreamEvent.class);

        verify(messageBroker, atLeastOnce()).send(
            eq(SseStreamMessageRoute.SSE_STREAM_EVENTS), sseStreamEventArgumentCaptor.capture());

        return sseStreamEventArgumentCaptor.getAllValues()
            .stream()
            .map(SseStreamEvent::getEventType)
            .toList();
    }

    private static ProcessOutcome interruptDuringTheWait(Supplier<Object> processSupplier) throws Exception {
        AtomicReference<ProcessOutcome> processOutcomeReference = new AtomicReference<>();

        Thread thread = Thread.ofPlatform()
            .daemon()
            .start(() -> {
                TenantContext.setCurrentTenantId(TENANT_ID);

                Object output = null;
                RuntimeException failure = null;

                try {
                    output = processSupplier.get();
                } catch (RuntimeException exception) {
                    failure = exception;
                }

                Thread currentThread = Thread.currentThread();

                processOutcomeReference.set(new ProcessOutcome(output, failure, currentThread.isInterrupted()));
            });

        await().until(() -> thread.getState() == Thread.State.WAITING);

        thread.interrupt();

        assertThat(thread.join(Duration.ofSeconds(10))).isTrue();

        return processOutcomeReference.get();
    }

    private record ProcessOutcome(
        @Nullable Object output, @Nullable RuntimeException failure, boolean interrupted) {
    }

    private static final class StreamSubscriber implements Flow.Subscriber<Object> {

        private final ActionDefinition.SseEmitterHandler.SseEmitter emitter;

        private StreamSubscriber(ActionDefinition.SseEmitterHandler.SseEmitter emitter) {
            this.emitter = emitter;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            emitter.addTimeoutListener(subscription::cancel);

            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(Object item) {
            emitter.send(item);
        }

        @Override
        public void onError(Throwable throwable) {
            emitter.error(throwable);
        }

        @Override
        public void onComplete() {
            emitter.complete();
        }
    }
}
