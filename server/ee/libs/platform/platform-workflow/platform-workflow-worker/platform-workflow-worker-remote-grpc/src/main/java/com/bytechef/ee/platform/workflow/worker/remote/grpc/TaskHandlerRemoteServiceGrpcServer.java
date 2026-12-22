/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.worker.remote.grpc;

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.exception.TaskExecutionException;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.atlas.worker.task.handler.TaskHandlerRegistry;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.CallableResponse;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.ActionDefinition.WebSocketHandler;
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.ee.atlas.execution.remote.grpc.TaskExecutionProtoMapper;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.ClusterElementCallMessage;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.ClusterElementCallsMessage;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.HandleTaskRequest;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.HandleTaskResponse;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.StreamStarted;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskHandlerRemoteServiceGrpc;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskOutput;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskOutputType;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCall;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallDrain;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallEvent;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.core.task.TaskExecutor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TaskHandlerRemoteServiceGrpcServer extends TaskHandlerRemoteServiceGrpc.TaskHandlerRemoteServiceImplBase {

    private final ClusterElementCallRecorder clusterElementCallRecorder;
    private final TaskExecutionProtoMapper taskExecutionProtoMapper;
    private final TaskHandlerRegistry taskHandlerRegistry;
    private final TaskExecutor workerExecutor;

    @SuppressFBWarnings("EI")
    public TaskHandlerRemoteServiceGrpcServer(
        ClusterElementCallRecorder clusterElementCallRecorder, TaskHandlerRegistry taskHandlerRegistry,
        TaskExecutionProtoMapper taskExecutionProtoMapper, TaskExecutor workerExecutor) {

        this.clusterElementCallRecorder = clusterElementCallRecorder;
        this.taskExecutionProtoMapper = taskExecutionProtoMapper;
        this.taskHandlerRegistry = taskHandlerRegistry;
        this.workerExecutor = workerExecutor;
    }

    @Override
    public void handle(HandleTaskRequest request, StreamObserver<HandleTaskResponse> responseObserver) {
        TaskHandler<?> taskHandler = taskHandlerRegistry.getTaskHandler(request.getType());

        if (taskHandler == null) {
            responseObserver.onError(
                Status.INVALID_ARGUMENT.withDescription("Unknown task type: " + request.getType())
                    .asRuntimeException());

            return;
        }

        TaskExecution taskExecution = taskExecutionProtoMapper.toTaskExecution(request.getTaskExecution());
        TaskHandlerSseEmitter taskHandlerSseEmitter = new TaskHandlerSseEmitter(
            this::toStreamEvent, responseObserver::onNext);

        ServerCallStreamObserver<HandleTaskResponse> serverCallStreamObserver =
            (ServerCallStreamObserver<HandleTaskResponse>) responseObserver;

        serverCallStreamObserver.setOnCancelHandler(taskHandlerSseEmitter::cancel);

        workerExecutor.execute(() -> handle(taskHandler, taskExecution, taskHandlerSseEmitter, responseObserver));
    }

    private void handle(
        TaskHandler<?> taskHandler, TaskExecution taskExecution, TaskHandlerSseEmitter taskHandlerSseEmitter,
        StreamObserver<HandleTaskResponse> responseObserver) {

        if (!taskHandlerSseEmitter.bindWorkerThread()) {
            return;
        }

        HandleTaskResponse handleTaskResponse;

        try {
            handleTaskResponse = toOutput(handle(taskHandler, taskExecution, taskHandlerSseEmitter));
        } catch (TaskExecutionException taskExecutionException) {
            sendError(
                taskExecutionException.getMessage(), taskExecutionException, taskHandlerSseEmitter, responseObserver);

            return;
        } catch (RuntimeException runtimeException) {
            Class<? extends RuntimeException> runtimeExceptionClass = runtimeException.getClass();

            sendError(
                runtimeExceptionClass.getSimpleName() + ": " + runtimeException.getMessage(), runtimeException,
                taskHandlerSseEmitter, responseObserver);

            return;
        } finally {
            taskHandlerSseEmitter.unbindWorkerThread();
        }

        taskHandlerSseEmitter.finish(() -> {
            responseObserver.onNext(handleTaskResponse);
            responseObserver.onCompleted();
        });
    }

    private @Nullable Object handle(
        TaskHandler<?> taskHandler, TaskExecution taskExecution, TaskHandlerSseEmitter taskHandlerSseEmitter)
        throws TaskExecutionException {

        Long jobId = taskExecution.getJobId();
        Long taskExecutionId = taskExecution.getId();

        if (jobId == null || taskExecutionId == null) {
            return handleOutput(taskHandler.handle(taskExecution), taskExecution, taskHandlerSseEmitter);
        }

        AutoCloseable listenerHandle = clusterElementCallRecorder.addListener(
            jobId, clusterElementCallEvent -> {
                if (clusterElementCallEvent.taskExecutionId() == taskExecutionId) {
                    taskHandlerSseEmitter.respond(toClusterElementCall(clusterElementCallEvent));
                }
            });

        try {
            return handleOutput(taskHandler.handle(taskExecution), taskExecution, taskHandlerSseEmitter);
        } finally {
            removeListener(listenerHandle);

            ClusterElementCallDrain clusterElementCallDrain = clusterElementCallRecorder.drain(taskExecutionId);

            List<ClusterElementCallRecord> clusterElementCallRecords = clusterElementCallDrain.records();

            if (!clusterElementCallRecords.isEmpty()) {
                taskHandlerSseEmitter.respond(toClusterElementCalls(clusterElementCallDrain));
            }
        }
    }

    private static @Nullable Object handleOutput(
        @Nullable Object output, TaskExecution taskExecution, TaskHandlerSseEmitter taskHandlerSseEmitter)
        throws TaskExecutionException {

        return switch (output) {
            case SseEmitterHandler sseEmitterHandler -> stream(
                sseEmitterHandler, false, taskExecution, taskHandlerSseEmitter);
            case WebSocketHandler webSocketHandler -> stream(
                sseEmitter -> webSocketHandler.handle(new TaskHandlerWebSocketEmitter(sseEmitter)), true,
                taskExecution, taskHandlerSseEmitter);
            case null, default -> output;
        };
    }

    private static void removeListener(AutoCloseable listenerHandle) {
        try {
            listenerHandle.close();
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to remove the listener of cluster element calls", exception);
        }
    }

    private static void sendError(
        @Nullable String description, Exception exception, TaskHandlerSseEmitter taskHandlerSseEmitter,
        StreamObserver<HandleTaskResponse> responseObserver) {

        taskHandlerSseEmitter.finish(
            () -> responseObserver.onError(
                Status.INTERNAL.withDescription(description)
                    .withCause(exception)
                    .asRuntimeException()));
    }

    private static @Nullable Object stream(
        SseEmitterHandler sseEmitterHandler, boolean webSocket, TaskExecution taskExecution,
        TaskHandlerSseEmitter taskHandlerSseEmitter) throws TaskExecutionException {

        boolean suspendAware = sseEmitterHandler instanceof SuspendAwareSseEmitterHandler;

        if (!taskHandlerSseEmitter.isCancelled()) {
            StreamStarted.Builder streamStartedBuilder = StreamStarted.newBuilder()
                .setSuspendAware(suspendAware)
                .setWebSocket(webSocket);

            taskHandlerSseEmitter.respond(
                HandleTaskResponse.newBuilder()
                    .setStreamStarted(streamStartedBuilder)
                    .build());

            sseEmitterHandler.handle(taskHandlerSseEmitter);

            try {
                taskHandlerSseEmitter.awaitEnd();
            } catch (InterruptedException interruptedException) {
                taskHandlerSseEmitter.cancel();

                Thread thread = Thread.currentThread();

                thread.interrupt();
            }
        }

        if (taskHandlerSseEmitter.isCancelled()) {
            throw new TaskExecutionException("The streaming task was cancelled");
        }

        Throwable throwable = taskHandlerSseEmitter.getThrowable();

        if (throwable != null) {
            String message = throwable.getMessage();

            throw new TaskExecutionException(message == null ? throwable.toString() : message, throwable);
        }

        if (sseEmitterHandler instanceof SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler) {
            Suspend suspend = suspendAwareSseEmitterHandler.getSuspendOrThrow(
                Validate.notNull(taskExecution.getJobId(), "jobId"));

            if (suspend != null) {
                return suspend;
            }
        }

        return taskHandlerSseEmitter.getOutput();
    }

    private HandleTaskResponse toClusterElementCall(ClusterElementCallEvent clusterElementCallEvent) {
        ClusterElementCallEvent.Type type = clusterElementCallEvent.type();
        ClusterElementCall call = clusterElementCallEvent.call();
        ClusterElementCallRecord callRecord = clusterElementCallEvent.record();

        return HandleTaskResponse.newBuilder()
            .setClusterElementCall(
                ClusterElementCallMessage.newBuilder()
                    .setType(type.name())
                    .setCall(taskExecutionProtoMapper.toBytes(call.toMap()))
                    .setRecord(taskExecutionProtoMapper.toBytes(callRecord.toMap())))
            .build();
    }

    private HandleTaskResponse toClusterElementCalls(ClusterElementCallDrain clusterElementCallDrain) {
        ClusterElementCallsMessage.Builder builder = ClusterElementCallsMessage.newBuilder();

        Map<String, ClusterElementCall> calls = clusterElementCallDrain.calls();

        for (ClusterElementCall call : calls.values()) {
            builder.addCalls(taskExecutionProtoMapper.toBytes(call.toMap()));
        }

        for (ClusterElementCallRecord callRecord : clusterElementCallDrain.records()) {
            builder.addRecords(taskExecutionProtoMapper.toBytes(callRecord.toMap()));
        }

        return HandleTaskResponse.newBuilder()
            .setClusterElementCalls(builder)
            .build();
    }

    private HandleTaskResponse toOutput(@Nullable Object output) {
        TaskOutput.Builder builder = TaskOutput.newBuilder();

        if (output != null) {
            builder.setType(getTaskOutputType(output))
                .setValue(taskExecutionProtoMapper.toBytes(output));
        }

        return HandleTaskResponse.newBuilder()
            .setOutput(builder)
            .build();
    }

    private HandleTaskResponse toStreamEvent(Object event) {
        return HandleTaskResponse.newBuilder()
            .setStreamEvent(taskExecutionProtoMapper.toBytes(event))
            .build();
    }

    private static TaskOutputType getTaskOutputType(Object output) {
        return switch (output) {
            case Suspend ignored -> TaskOutputType.TASK_OUTPUT_TYPE_SUSPEND;
            case CallableResponse ignored -> TaskOutputType.TASK_OUTPUT_TYPE_CALLABLE_RESPONSE;
            case WebhookResponse ignored -> TaskOutputType.TASK_OUTPUT_TYPE_WEBHOOK_RESPONSE;
            default -> TaskOutputType.TASK_OUTPUT_TYPE_VALUE;
        };
    }
}
