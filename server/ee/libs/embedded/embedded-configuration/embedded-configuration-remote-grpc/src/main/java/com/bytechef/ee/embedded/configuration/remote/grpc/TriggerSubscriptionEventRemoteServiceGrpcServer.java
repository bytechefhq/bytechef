/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.grpc;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.exception.TaskExecutionException;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectionCredentialsInvalidatedRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionDeliveryRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionEventRemoteServiceGrpc;
import com.bytechef.platform.connection.event.ConnectionCredentialsInvalidatedEvent;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Hands the events of trigger subscriptions to configuration-app: a worker runs the delivery task of a subscription but
 * has no access to the subscription, and connection-app finds out that the credentials of a connection are invalid.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TriggerSubscriptionEventRemoteServiceGrpcServer
    extends TriggerSubscriptionEventRemoteServiceGrpc.TriggerSubscriptionEventRemoteServiceImplBase {

    public static final String TRIGGER_SUBSCRIPTION_DELIVERY_TASK_TYPE = "triggerSubscription/v1/deliver";

    private final ApplicationEventPublisher applicationEventPublisher;
    private final TaskHandler<?> triggerSubscriptionDeliveryTaskHandler;
    private final TriggerSubscriptionProtoMapper triggerSubscriptionProtoMapper;

    @SuppressFBWarnings("EI")
    public TriggerSubscriptionEventRemoteServiceGrpcServer(
        ApplicationEventPublisher applicationEventPublisher, TaskHandler<?> triggerSubscriptionDeliveryTaskHandler,
        TriggerSubscriptionProtoMapper triggerSubscriptionProtoMapper) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.triggerSubscriptionDeliveryTaskHandler = triggerSubscriptionDeliveryTaskHandler;
        this.triggerSubscriptionProtoMapper = triggerSubscriptionProtoMapper;
    }

    @Override
    public void deliverTriggerSubscriptionEvent(
        TriggerSubscriptionDeliveryRequest request, StreamObserver<Empty> responseObserver) {

        TaskExecution.Builder builder = TaskExecution.builder()
            .workflowTask(
                new WorkflowTask(
                    Map.of(
                        "name", "deliver", "type", TRIGGER_SUBSCRIPTION_DELIVERY_TASK_TYPE,
                        "parameters", triggerSubscriptionProtoMapper.toInput(request.getParameters()))));

        if (request.hasJobId()) {
            builder.jobId(request.getJobId());
        }

        try {
            triggerSubscriptionDeliveryTaskHandler.handle(builder.build());
        } catch (TaskExecutionException exception) {
            throw new IllegalStateException(exception.getMessage(), exception);
        }

        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    public void recordConnectionCredentialsInvalidated(
        ConnectionCredentialsInvalidatedRequest request, StreamObserver<Empty> responseObserver) {

        applicationEventPublisher.publishEvent(new ConnectionCredentialsInvalidatedEvent(request.getConnectionId()));

        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }
}
