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
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.ee.atlas.execution.remote.grpc.TaskExecutionProtoMapper;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.HandleTaskRequest;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.HandleTaskResponse;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.StreamStarted;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskHandlerRemoteServiceGrpc;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskOutput;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskOutputType;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.core.task.TaskExecutor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TaskHandlerRemoteServiceGrpcServer extends TaskHandlerRemoteServiceGrpc.TaskHandlerRemoteServiceImplBase {

    private final TaskExecutionProtoMapper taskExecutionProtoMapper;
    private final TaskHandlerRegistry taskHandlerRegistry;
    private final TaskExecutor workerExecutor;

    @SuppressFBWarnings("EI")
    public TaskHandlerRemoteServiceGrpcServer(
        TaskHandlerRegistry taskHandlerRegistry, TaskExecutionProtoMapper taskExecutionProtoMapper,
        TaskExecutor workerExecutor) {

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
            Object output = taskHandler.handle(taskExecution);

            if (output instanceof SseEmitterHandler sseEmitterHandler) {
                output = stream(sseEmitterHandler, taskExecution, taskHandlerSseEmitter, responseObserver);
            }

            handleTaskResponse = toOutput(output);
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

        if (!taskHandlerSseEmitter.isCancelled()) {
            responseObserver.onNext(handleTaskResponse);
            responseObserver.onCompleted();
        }
    }

    private static void sendError(
        @Nullable String description, Exception exception, TaskHandlerSseEmitter taskHandlerSseEmitter,
        StreamObserver<HandleTaskResponse> responseObserver) {

        if (!taskHandlerSseEmitter.isCancelled()) {
            responseObserver.onError(
                Status.INTERNAL.withDescription(description)
                    .withCause(exception)
                    .asRuntimeException());
        }
    }

    private static @Nullable Object stream(
        SseEmitterHandler sseEmitterHandler, TaskExecution taskExecution, TaskHandlerSseEmitter taskHandlerSseEmitter,
        StreamObserver<HandleTaskResponse> responseObserver) throws TaskExecutionException {

        boolean suspendAware = sseEmitterHandler instanceof SuspendAwareSseEmitterHandler;

        if (!taskHandlerSseEmitter.isCancelled()) {
            StreamStarted.Builder streamStartedBuilder = StreamStarted.newBuilder()
                .setSuspendAware(suspendAware);

            responseObserver.onNext(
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
