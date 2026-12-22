/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.worker.remote.client.task.handler;

import com.bytechef.atlas.worker.exception.TaskExecutionException;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.CallableResponse;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.component.definition.ActionDefinition.WebSocketHandler;
import com.bytechef.component.definition.ActionDefinition.WebSocketHandler.WebSocketEmitter;
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.ClusterElementCallMessage;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.ClusterElementCallsMessage;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.HandleTaskRequest;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.HandleTaskResponse;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.StreamStarted;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskOutput;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCall;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallDrain;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallEvent;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.tenant.TenantContext;
import com.google.protobuf.ByteString;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.Status;
import io.grpc.stub.ClientCallStreamObserver;
import io.grpc.stub.ClientResponseObserver;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.ObjectMapper;

/**
 * Turns the answer of a worker back into what the task handler returned there. The events of a streaming action stay
 * with the worker until the returned {@link SseEmitterHandler} gets an emitter, and then arrive one at a time.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
class TaskResponseObserver implements ClientResponseObserver<HandleTaskRequest, HandleTaskResponse> {

    private volatile boolean cancelled;
    private @Nullable Consumer<SseEmitter> endConsumer;
    private final @Nullable Long jobId;
    private final Object lock = new Object();
    private final ObjectMapper objectMapper;
    private final AtomicReference<@Nullable ClientCallStreamObserver<HandleTaskRequest>> requestObserverReference =
        new AtomicReference<>();
    private final CompletableFuture<@Nullable Object> resultFuture = new CompletableFuture<>();
    private @Nullable SseEmitter sseEmitter;
    private final AtomicReference<@Nullable Object> streamOutputReference = new AtomicReference<>();
    private final @Nullable Long taskExecutionId;
    private final String tenantId = TenantContext.getCurrentTenantId();

    TaskResponseObserver(ObjectMapper objectMapper, @Nullable Long jobId, @Nullable Long taskExecutionId) {
        this.jobId = jobId;
        this.objectMapper = objectMapper;
        this.taskExecutionId = taskExecutionId;
    }

    @Override
    public void beforeStart(ClientCallStreamObserver<HandleTaskRequest> requestObserver) {
        requestObserverReference.set(requestObserver);

        requestObserver.disableAutoRequestWithInitial(1);
    }

    @Override
    public void onNext(HandleTaskResponse handleTaskResponse) {
        switch (handleTaskResponse.getResponseCase()) {
            case CLUSTER_ELEMENT_CALL -> {
                publishClusterElementCall(handleTaskResponse.getClusterElementCall());

                requestNext();
            }
            case CLUSTER_ELEMENT_CALLS -> {
                restoreClusterElementCalls(handleTaskResponse.getClusterElementCalls());

                requestNext();
            }
            case OUTPUT -> {
                Object output = toOutput(handleTaskResponse.getOutput());

                if (!resultFuture.isDone()) {
                    resultFuture.complete(output);
                } else {
                    streamOutputReference.set(output);
                }
            }
            case STREAM_STARTED -> resultFuture.complete(toStreamHandler(handleTaskResponse.getStreamStarted()));
            case STREAM_EVENT -> {
                sendEvent(handleTaskResponse.getStreamEvent());

                requestNext();
            }
            default -> throw new IllegalStateException("The worker sent an unknown task response");
        }
    }

    @Override
    public void onError(Throwable throwable) {
        TaskExecutionException taskExecutionException = toTaskExecutionException(throwable);

        if (!resultFuture.completeExceptionally(taskExecutionException) && !cancelled) {
            end(currentSseEmitter -> currentSseEmitter.error(taskExecutionException));
        }
    }

    @Override
    public void onCompleted() {
        if (resultFuture.completeExceptionally(new TaskExecutionException("The worker sent no task output"))) {
            return;
        }

        end(currentSseEmitter -> {
            Object output = streamOutputReference.get();

            if (output != null && !(output instanceof Suspend)) {
                currentSseEmitter.setOutput(output);
            }

            currentSseEmitter.complete();
        });
    }

    @Nullable
    Object getResult() throws TaskExecutionException {
        try {
            return resultFuture.get();
        } catch (InterruptedException interruptedException) {
            cancel("The task was interrupted", interruptedException);

            Thread thread = Thread.currentThread();

            thread.interrupt();

            throw new TaskExecutionException("The task was interrupted", interruptedException);
        } catch (ExecutionException executionException) {
            if (executionException.getCause() instanceof TaskExecutionException taskExecutionException) {
                throw taskExecutionException;
            }

            throw new TaskExecutionException(executionException.getMessage(), executionException);
        }
    }

    private void attach(SseEmitter sseEmitter) {
        Consumer<SseEmitter> currentEndConsumer;

        sseEmitter.addTimeoutListener(() -> cancel("The stream was stopped", null));

        synchronized (lock) {
            this.sseEmitter = sseEmitter;

            currentEndConsumer = endConsumer;
        }

        if (currentEndConsumer == null) {
            requestNext();
        } else {
            currentEndConsumer.accept(sseEmitter);
        }
    }

    private void cancel(String message, @Nullable Throwable cause) {
        cancelled = true;

        ClientCallStreamObserver<HandleTaskRequest> currentRequestObserver = requestObserverReference.get();

        if (currentRequestObserver != null) {
            currentRequestObserver.cancel(message, cause);
        }
    }

    private void end(Consumer<SseEmitter> endConsumer) {
        SseEmitter currentSseEmitter;

        synchronized (lock) {
            this.endConsumer = endConsumer;

            currentSseEmitter = sseEmitter;
        }

        if (currentSseEmitter != null) {
            TenantContext.runWithTenantId(tenantId, () -> endConsumer.accept(currentSseEmitter));
        }
    }

    private void publishClusterElementCall(ClusterElementCallMessage clusterElementCallMessage) {
        if (jobId == null || taskExecutionId == null) {
            return;
        }

        ClusterElementCallEvent clusterElementCallEvent = new ClusterElementCallEvent(
            jobId, taskExecutionId, ClusterElementCallEvent.Type.valueOf(clusterElementCallMessage.getType()),
            ClusterElementCall.fromMap(readMap(clusterElementCallMessage.getCall())),
            ClusterElementCallRecord.fromMap(readMap(clusterElementCallMessage.getRecord())));

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        TenantContext.runWithTenantId(tenantId, () -> clusterElementCallRecorder.publish(clusterElementCallEvent));
    }

    private void requestNext() {
        ClientCallStreamObserver<HandleTaskRequest> currentRequestObserver = requestObserverReference.get();

        if (currentRequestObserver != null) {
            currentRequestObserver.request(1);
        }
    }

    private void restoreClusterElementCalls(ClusterElementCallsMessage clusterElementCallsMessage) {
        if (taskExecutionId == null) {
            return;
        }

        Map<String, ClusterElementCall> calls = new LinkedHashMap<>();

        for (ByteString callBytes : clusterElementCallsMessage.getCallsList()) {
            ClusterElementCall call = ClusterElementCall.fromMap(readMap(callBytes));

            calls.put(call.workflowNodeName(), call);
        }

        List<ClusterElementCallRecord> callRecords = clusterElementCallsMessage.getRecordsList()
            .stream()
            .map(recordBytes -> ClusterElementCallRecord.fromMap(readMap(recordBytes)))
            .toList();

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        TenantContext.runWithTenantId(
            tenantId,
            () -> clusterElementCallRecorder.restore(
                taskExecutionId, new ClusterElementCallDrain(calls, callRecords)));
    }

    private void sendEvent(ByteString event) {
        SseEmitter currentSseEmitter;

        synchronized (lock) {
            currentSseEmitter = sseEmitter;
        }

        if (currentSseEmitter == null || cancelled) {
            return;
        }

        TenantContext.runWithTenantId(tenantId, () -> {
            try {
                currentSseEmitter.send(readValue(event, Object.class));
            } catch (RuntimeException runtimeException) {
                cancel("The stream event was not delivered", runtimeException);

                currentSseEmitter.error(runtimeException);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private Map<String, ?> readMap(ByteString value) {
        return readValue(value, Map.class);
    }

    private <T> T readValue(ByteString value, Class<T> valueType) {
        return objectMapper.readValue(value.toByteArray(), valueType);
    }

    private @Nullable Object toOutput(TaskOutput taskOutput) {
        if (!taskOutput.hasValue()) {
            return null;
        }

        Class<?> valueType = switch (taskOutput.getType()) {
            case TASK_OUTPUT_TYPE_SUSPEND -> Suspend.class;
            case TASK_OUTPUT_TYPE_CALLABLE_RESPONSE -> CallableResponse.class;
            case TASK_OUTPUT_TYPE_WEBHOOK_RESPONSE -> WebhookResponse.class;
            case TASK_OUTPUT_TYPE_VALUE -> Object.class;
            case UNRECOGNIZED -> throw new IllegalStateException("The worker sent an unknown task output type");
        };

        return readValue(taskOutput.getValue(), valueType);
    }

    private Object toStreamHandler(StreamStarted streamStarted) {
        if (streamStarted.getWebSocket()) {
            return (WebSocketHandler) webSocketEmitter -> attach(new WebSocketSseEmitter(webSocketEmitter));
        }

        SseEmitterHandler sseEmitterHandler = this::attach;

        if (!streamStarted.getSuspendAware()) {
            return sseEmitterHandler;
        }

        return new SuspendAwareSseEmitterHandler(
            sseEmitterHandler, () -> streamOutputReference.get() instanceof Suspend suspend ? suspend : null);
    }

    private static TaskExecutionException toTaskExecutionException(Throwable throwable) {
        Status status = Status.fromThrowable(throwable);

        String description = status.getDescription();

        if (status.getCode() != Status.Code.INTERNAL || description == null) {
            return new TaskExecutionException(description == null ? throwable.getMessage() : description, throwable);
        }

        // Callers show the message of the root cause, and the one of the gRPC exception starts with its status code.
        TaskExecutionException taskExecutionException = new TaskExecutionException(description);

        taskExecutionException.addSuppressed(throwable);

        return taskExecutionException;
    }

    private record WebSocketSseEmitter(WebSocketEmitter webSocketEmitter) implements SseEmitter {

        @Override
        public void addTimeoutListener(Runnable timeoutListener) {
            webSocketEmitter.addTimeoutListener(timeoutListener);
        }

        @Override
        public void complete() {
            webSocketEmitter.complete();
        }

        @Override
        public void error(Throwable throwable) {
            webSocketEmitter.error(throwable);
        }

        @Override
        public void send(Object data) {
            webSocketEmitter.send(data);
        }
    }
}
