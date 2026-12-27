/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.worker.remote.client.task.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.exception.TaskExecutionException;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.CallableResponse;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.component.definition.ActionDefinition.WebSocketHandler;
import com.bytechef.component.definition.ActionDefinition.WebSocketHandler.WebSocketEmitter;
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.atlas.execution.remote.grpc.TaskExecutionProtoMapper;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.TaskHandlerRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCall;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallDrain;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallEvent;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RemoteTaskHandlerClientTest {

    private static final int TIMEOUT_SECONDS = 10;
    private static final String TYPE = "aiAgent/v1/streamChat";

    private ManagedChannel managedChannel;
    private RemoteTaskHandlerClient remoteTaskHandlerClient;
    private Server server;
    private volatile TaskHandler<?> taskHandler;
    private final ClusterElementCallRecorder workerClusterElementCallRecorder = new ClusterElementCallRecorder();

    @BeforeEach
    void beforeEach() throws IOException {
        ObjectMapper objectMapper = JsonMapper.builder()
            .build();
        String name = InProcessServerBuilder.generateName();

        server = InProcessServerBuilder.forName(name)
            .addService(
                new TaskHandlerRemoteServiceGrpcServer(
                    workerClusterElementCallRecorder, type -> taskHandler, new TaskExecutionProtoMapper(objectMapper),
                    new SimpleAsyncTaskExecutor("grpc-worker-")))
            .build()
            .start();
        managedChannel = InProcessChannelBuilder.forName(name)
            .build();

        GrpcChannels grpcChannels = mock(GrpcChannels.class);

        when(grpcChannels.getChannel(anyString())).thenReturn(managedChannel);

        remoteTaskHandlerClient = new RemoteTaskHandlerClient(
            new ApplicationProperties(), grpcChannels, mock(DiscoveryClient.class), objectMapper);
    }

    @AfterEach
    void afterEach() {
        managedChannel.shutdownNow();
        server.shutdownNow();
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testHandleStreamsTheEventsInOrderAndThenTheOutput() throws Exception {
        taskHandler = taskExecution -> (SseEmitterHandler) sseEmitter -> {
            for (int index = 0; index < 500; index++) {
                sseEmitter.send("chunk" + index);
            }

            sseEmitter.send(Map.of("__eventType", "tool_execution", "toolName", "search"));
            sseEmitter.setOutput(Map.of("response", "answer"));
            sseEmitter.complete();
        };

        RecordingSseEmitter recordingSseEmitter = new RecordingSseEmitter();

        getSseEmitterHandler().handle(recordingSseEmitter);

        recordingSseEmitter.awaitEnd();

        assertThat(recordingSseEmitter.events).hasSize(501)
            .startsWith("chunk0", "chunk1", "chunk2")
            .endsWith("chunk499", Map.of("__eventType", "tool_execution", "toolName", "search"));
        assertThat(recordingSseEmitter.output).isEqualTo(Map.of("response", "answer"));
        assertThat(recordingSseEmitter.throwable).isNull();
    }

    @Test
    void testHandleDeliversAnEventBeforeTheStreamEnds() throws Exception {
        CountDownLatch deliveredLatch = new CountDownLatch(1);
        AtomicReference<Boolean> deliveredReference = new AtomicReference<>();

        taskHandler = taskExecution -> (SseEmitterHandler) sseEmitter -> {
            sseEmitter.send("first");

            deliveredReference.set(await(deliveredLatch));

            sseEmitter.complete();
        };

        RecordingSseEmitter recordingSseEmitter = new RecordingSseEmitter() {

            @Override
            public void send(Object data) {
                super.send(data);

                deliveredLatch.countDown();
            }
        };

        getSseEmitterHandler().handle(recordingSseEmitter);

        recordingSseEmitter.awaitEnd();

        assertThat(deliveredReference.get()).isTrue();
    }

    @Test
    void testHandleDeliversEventsForTheTenantOfTheCaller() throws Exception {
        TenantContext.setCurrentTenantId("000001");

        AtomicReference<String> tenantIdReference = new AtomicReference<>();

        taskHandler = taskExecution -> (SseEmitterHandler) sseEmitter -> {
            sseEmitter.send("chunk");
            sseEmitter.complete();
        };

        RecordingSseEmitter recordingSseEmitter = new RecordingSseEmitter() {

            @Override
            public void send(Object data) {
                tenantIdReference.set(TenantContext.getCurrentTenantId());
            }
        };

        getSseEmitterHandler().handle(recordingSseEmitter);

        recordingSseEmitter.awaitEnd();

        assertThat(tenantIdReference.get()).isEqualTo("000001");
    }

    @Test
    void testHandleReportsTheClusterElementCalls() throws Exception {
        taskHandler = taskExecution -> {
            ClusterElementCallRef clusterElementCallRef = workerClusterElementCallRecorder.callStarted(
                2L, 1L, "search_1", "search", "search", null, "{\"query\":\"a\"}");

            workerClusterElementCallRecorder.callCompleted(2L, 1L, clusterElementCallRef, "found");

            return "answer";
        };

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();
        List<ClusterElementCallEvent> clusterElementCallEvents = new CopyOnWriteArrayList<>();

        try (AutoCloseable ignored = clusterElementCallRecorder.addListener(2L, clusterElementCallEvents::add)) {
            assertThat(remoteTaskHandlerClient.handle(TYPE, taskExecution())).isEqualTo("answer");
        }

        assertThat(clusterElementCallEvents).extracting(ClusterElementCallEvent::type)
            .containsExactly(ClusterElementCallEvent.Type.STARTED, ClusterElementCallEvent.Type.COMPLETED);

        ClusterElementCallEvent completedClusterElementCallEvent = clusterElementCallEvents.getLast();

        ClusterElementCallRecord clusterElementCallRecord = completedClusterElementCallEvent.record();

        assertThat(clusterElementCallRecord.input()).isEqualTo("{\"query\":\"a\"}");
        assertThat(clusterElementCallRecord.output()).isEqualTo("found");

        ClusterElementCallDrain clusterElementCallDrain = clusterElementCallRecorder.drain(1L);

        assertThat(clusterElementCallDrain.records()).containsExactly(clusterElementCallRecord);
        assertThat(clusterElementCallDrain.calls()).containsOnlyKeys("search_1");
        assertThat(workerClusterElementCallRecorder.drain(1L)
            .records()).isEmpty();
    }

    @Test
    void testHandleReportsTheClusterElementCallsOfAFailedTask() {
        taskHandler = taskExecution -> {
            workerClusterElementCallRecorder.callFailed(
                2L, 1L,
                workerClusterElementCallRecorder.callStarted(2L, 1L, "search_1", "search", null, null, null), "boom");

            throw new IllegalStateException("boom");
        };

        assertThatThrownBy(() -> remoteTaskHandlerClient.handle(TYPE, taskExecution()))
            .isInstanceOf(TaskExecutionException.class);

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        ClusterElementCallDrain clusterElementCallDrain = clusterElementCallRecorder.drain(1L);

        assertThat(clusterElementCallDrain.calls()).hasEntrySatisfying(
            "search_1",
            clusterElementCall -> assertThat(clusterElementCall.status()).isEqualTo(ClusterElementCall.Status.FAILED));
    }

    @Test
    void testHandleStreamsTheEventsOfAWebSocketAction() throws Exception {
        CountDownLatch closedLatch = new CountDownLatch(1);

        taskHandler = taskExecution -> (WebSocketHandler) webSocketEmitter -> {
            webSocketEmitter.addCloseListener(closedLatch::countDown);
            webSocketEmitter.send(Map.of("text", "one"));
            webSocketEmitter.send(Map.of("text", "two"));
            webSocketEmitter.complete();
        };

        Object output = remoteTaskHandlerClient.handle(TYPE, taskExecution());

        assertThat(output).isInstanceOf(WebSocketHandler.class);

        CountDownLatch completedLatch = new CountDownLatch(1);
        WebSocketEmitter webSocketEmitter = mock(WebSocketEmitter.class);

        doAnswer(invocation -> {
            completedLatch.countDown();

            return null;
        }).when(webSocketEmitter)
            .complete();

        ((WebSocketHandler) output).handle(webSocketEmitter);

        assertThat(await(completedLatch)).isTrue();
        assertThat(await(closedLatch)).isTrue();

        InOrder inOrder = inOrder(webSocketEmitter);

        inOrder.verify(webSocketEmitter)
            .send(Map.of("text", "one"));
        inOrder.verify(webSocketEmitter)
            .send(Map.of("text", "two"));
        inOrder.verify(webSocketEmitter)
            .complete();
    }

    @Test
    void testHandleReturnsTheSuspendOfAStream() throws Exception {
        Instant expiresAt = Instant.parse("2026-12-24T10:15:30.123456789Z");

        AtomicReference<@Nullable Suspend> suspendReference = new AtomicReference<>();

        taskHandler = taskExecution -> new SuspendAwareSseEmitterHandler(
            sseEmitter -> {
                sseEmitter.send("question");
                suspendReference.set(new Suspend(Map.of("pendingToolCallId", "call_1"), expiresAt));
                sseEmitter.complete();
            },
            suspendReference::get);

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler =
            (SuspendAwareSseEmitterHandler) getSseEmitterHandler();

        RecordingSseEmitter recordingSseEmitter = new RecordingSseEmitter();

        suspendAwareSseEmitterHandler.handle(recordingSseEmitter);

        recordingSseEmitter.awaitEnd();

        assertThat(recordingSseEmitter.events).containsExactly("question");
        assertThat(recordingSseEmitter.output).isNull();
        assertThat(suspendAwareSseEmitterHandler.getSuspendOrThrow(2L))
            .isEqualTo(new Suspend(Map.of("pendingToolCallId", "call_1"), expiresAt));
    }

    @Test
    void testHandleReportsTheErrorOfAStream() throws Exception {
        taskHandler = taskExecution -> new SuspendAwareSseEmitterHandler(
            sseEmitter -> {
                sseEmitter.send("chunk");
                sseEmitter.error(new IllegalStateException("The model is overloaded"));
            },
            () -> null);

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler =
            (SuspendAwareSseEmitterHandler) getSseEmitterHandler();

        RecordingSseEmitter recordingSseEmitter = new RecordingSseEmitter();

        suspendAwareSseEmitterHandler.handle(recordingSseEmitter);

        recordingSseEmitter.awaitEnd();

        assertThat(recordingSseEmitter.events).containsExactly("chunk");
        assertThat(recordingSseEmitter.throwable).hasMessage("The model is overloaded");
        assertThatThrownBy(() -> suspendAwareSseEmitterHandler.getSuspendOrThrow(2L))
            .hasMessageContaining("The model is overloaded");
    }

    @Test
    void testHandleStopsTheWorkerWhenTheStreamIsStopped() throws Exception {
        CountDownLatch stoppedLatch = new CountDownLatch(1);

        taskHandler = taskExecution -> (SseEmitterHandler) sseEmitter -> {
            sseEmitter.addTimeoutListener(stoppedLatch::countDown);
            sseEmitter.send("chunk");
        };

        RecordingSseEmitter recordingSseEmitter = new RecordingSseEmitter();

        getSseEmitterHandler().handle(recordingSseEmitter);

        recordingSseEmitter.triggerTimeout();

        assertThat(await(stoppedLatch)).isTrue();
        assertThat(recordingSseEmitter.throwable).isNull();
    }

    @Test
    void testHandleStopsTheWorkerWhenAnEventIsNotDelivered() throws Exception {
        CountDownLatch stoppedLatch = new CountDownLatch(1);

        taskHandler = taskExecution -> (SseEmitterHandler) sseEmitter -> {
            sseEmitter.addTimeoutListener(stoppedLatch::countDown);
            sseEmitter.send("chunk");
        };

        RecordingSseEmitter recordingSseEmitter = new RecordingSseEmitter() {

            @Override
            public void send(Object data) {
                throw new IllegalStateException("No connection");
            }
        };

        getSseEmitterHandler().handle(recordingSseEmitter);

        recordingSseEmitter.awaitEnd();

        assertThat(await(stoppedLatch)).isTrue();
        assertThat(recordingSseEmitter.throwable).hasMessage("No connection");
    }

    @Test
    void testHandleReturnsASuspend() throws Exception {
        Suspend suspend = new Suspend(
            Map.of("approval", Map.of("count", 1)), Instant.parse("2026-12-24T10:15:30Z"));

        taskHandler = taskExecution -> suspend;

        assertThat(remoteTaskHandlerClient.handle(TYPE, taskExecution())).isEqualTo(suspend);
    }

    @Test
    void testHandleReturnsASuspendWithoutAnExpiry() throws Exception {
        Suspend suspend = new Suspend(Map.of("approval", "form"), null);

        taskHandler = taskExecution -> suspend;

        assertThat(remoteTaskHandlerClient.handle(TYPE, taskExecution())).isEqualTo(suspend);
    }

    @Test
    void testHandleReturnsACallableResponse() throws Exception {
        taskHandler = taskExecution -> new CallableResponse(Map.of("id", 1));

        assertThat(remoteTaskHandlerClient.handle(TYPE, taskExecution()))
            .isEqualTo(new CallableResponse(Map.of("id", 1)));
    }

    @Test
    void testHandleReturnsAWebhookResponse() throws Exception {
        taskHandler = taskExecution -> WebhookResponse.json(Map.of("id", 1), Map.of("X-Request-Id", "123"));

        Object output = remoteTaskHandlerClient.handle(TYPE, taskExecution());

        assertThat(output).isInstanceOf(WebhookResponse.class);

        WebhookResponse webhookResponse = (WebhookResponse) output;

        assertThat(webhookResponse.getBody()).isEqualTo(Map.of("id", 1));
        assertThat(webhookResponse.getHeaders()).isEqualTo(Map.of("X-Request-Id", "123"));
        assertThat(webhookResponse.getStatusCode()).isEqualTo(200);
        assertThat(webhookResponse.getType()).isEqualTo(WebhookResponse.Type.JSON);
    }

    @Test
    void testHandleReturnsNoOutput() throws Exception {
        taskHandler = taskExecution -> null;

        assertThat(remoteTaskHandlerClient.handle(TYPE, taskExecution())).isNull();
    }

    @Test
    void testHandleReportsTheErrorOfATaskAsItsRootCause() {
        taskHandler = taskExecution -> {
            throw new TaskExecutionException("The model is overloaded");
        };

        assertThatThrownBy(() -> remoteTaskHandlerClient.handle(TYPE, taskExecution()))
            .isInstanceOf(TaskExecutionException.class)
            .hasMessage("The model is overloaded")
            .hasNoCause();
    }

    @Test
    void testHandleInterruptsTheWorkerWhenItsThreadIsInterrupted() throws Exception {
        CountDownLatch interruptedLatch = new CountDownLatch(1);
        CountDownLatch startedLatch = new CountDownLatch(1);
        AtomicReference<Throwable> throwableReference = new AtomicReference<>();

        taskHandler = taskExecution -> {
            startedLatch.countDown();

            try {
                Thread.sleep(Duration.ofSeconds(TIMEOUT_SECONDS));
            } catch (InterruptedException interruptedException) {
                interruptedLatch.countDown();
            }

            return null;
        };

        Thread thread = Thread.ofVirtual()
            .start(() -> {
                try {
                    remoteTaskHandlerClient.handle(TYPE, taskExecution());
                } catch (TaskExecutionException taskExecutionException) {
                    throwableReference.set(taskExecutionException);
                }
            });

        assertThat(await(startedLatch)).isTrue();

        thread.interrupt();

        assertThat(thread.join(Duration.ofSeconds(TIMEOUT_SECONDS))).isTrue();
        assertThat(throwableReference.get()).hasMessage("The task was interrupted");
        assertThat(await(interruptedLatch)).isTrue();
    }

    private static boolean await(CountDownLatch countDownLatch) {
        try {
            return countDownLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private SseEmitterHandler getSseEmitterHandler() throws TaskExecutionException {
        Object output = remoteTaskHandlerClient.handle(TYPE, taskExecution());

        assertThat(output).isInstanceOf(SseEmitterHandler.class);

        return (SseEmitterHandler) output;
    }

    private static TaskExecution taskExecution() {
        TaskExecution taskExecution = new TaskExecution();

        taskExecution.setId(1L);
        taskExecution.setJobId(2L);
        taskExecution.setWorkflowTask(new WorkflowTask(Map.of("name", "aiAgent_1", "type", TYPE)));

        return taskExecution;
    }

    @SuppressFBWarnings("EI")
    private static class RecordingSseEmitter implements SseEmitter {

        private final CountDownLatch endLatch = new CountDownLatch(1);
        private final List<Object> events = new CopyOnWriteArrayList<>();
        private volatile @Nullable Object output;
        private volatile @Nullable Throwable throwable;
        private final List<Runnable> timeoutListeners = new CopyOnWriteArrayList<>();

        @Override
        public void addTimeoutListener(Runnable timeoutListener) {
            timeoutListeners.add(timeoutListener);
        }

        @Override
        public void complete() {
            endLatch.countDown();
        }

        @Override
        public void error(Throwable throwable) {
            this.throwable = throwable;

            endLatch.countDown();
        }

        @Override
        public void send(Object data) {
            events.add(data);
        }

        @Override
        public void setOutput(Object output) {
            this.output = output;
        }

        private void awaitEnd() {
            assertThat(await(endLatch)).isTrue();
        }

        private void triggerTimeout() {
            timeoutListeners.forEach(Runnable::run);
        }
    }
}
