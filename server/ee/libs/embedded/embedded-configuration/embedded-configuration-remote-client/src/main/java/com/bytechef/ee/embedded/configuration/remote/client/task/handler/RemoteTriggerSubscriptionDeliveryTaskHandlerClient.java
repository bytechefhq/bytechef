/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.task.handler;

import static com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionEventRemoteServiceGrpcServer.TRIGGER_SUBSCRIPTION_DELIVERY_TASK_TYPE;

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionProtoMapper;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionDeliveryRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionEventRemoteServiceGrpc;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Runs the delivery task of a trigger subscription's workflow on configuration-app, which owns the subscriptions.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component(TRIGGER_SUBSCRIPTION_DELIVERY_TASK_TYPE)
public class RemoteTriggerSubscriptionDeliveryTaskHandlerClient implements TaskHandler<Void> {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;
    private final TriggerSubscriptionProtoMapper triggerSubscriptionProtoMapper;

    @SuppressFBWarnings("EI")
    public RemoteTriggerSubscriptionDeliveryTaskHandlerClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.grpcChannels = grpcChannels;
        this.triggerSubscriptionProtoMapper = new TriggerSubscriptionProtoMapper(objectMapper);
    }

    @Override
    public Void handle(TaskExecution taskExecution) {
        TriggerSubscriptionDeliveryRequest.Builder builder = TriggerSubscriptionDeliveryRequest.newBuilder()
            .setParameters(triggerSubscriptionProtoMapper.toInputBytes(taskExecution.getParameters()));

        Long jobId = taskExecution.getJobId();

        if (jobId != null) {
            builder.setJobId(jobId);
        }

        TriggerSubscriptionEventRemoteServiceGrpc
            .newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP))
            .deliverTriggerSubscriptionEvent(builder.build());

        return null;
    }
}
