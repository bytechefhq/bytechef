/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.client.facade;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.PlatformWorkflowExecutionProtoMapper;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.OptionalIdResponse;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.TriggerDeliveryExecutionRequest;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.TriggerDeliveryFacadeRemoteServiceGrpc;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.TriggerDeliveryRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacade;
import java.time.Duration;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteTriggerDeliveryFacadeClient implements TriggerDeliveryFacade {

    private static final String EXECUTION_APP = "execution-app";

    private final PlatformWorkflowExecutionProtoMapper platformWorkflowExecutionProtoMapper;
    private final @Nullable Duration executionDeadline;
    private final GrpcChannels grpcChannels;

    public RemoteTriggerDeliveryFacadeClient(
        ApplicationProperties applicationProperties, GrpcChannels grpcChannels, ObjectMapper objectMapper) {

        ApplicationProperties.Remote remote = applicationProperties.getRemote();

        ApplicationProperties.Remote.Grpc grpc = remote.getGrpc();

        this.executionDeadline = grpc.getExecutionDeadline();
        this.platformWorkflowExecutionProtoMapper = new PlatformWorkflowExecutionProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public boolean createJobs(TriggerExecution triggerExecution, String deliveryId) {
        TriggerDeliveryFacadeRemoteServiceGrpc.TriggerDeliveryFacadeRemoteServiceBlockingStub stub = getStub();

        if (executionDeadline != null) {
            stub = stub.withDeadlineAfter(executionDeadline.toMillis(), TimeUnit.MILLISECONDS);
        }

        BoolResponse boolResponse = stub.createJobs(toRequest(triggerExecution, deliveryId));

        return boolResponse.getValue();
    }

    @Override
    public boolean failTriggerExecution(TriggerExecution triggerExecution, String deliveryId) {
        BoolResponse boolResponse = getStub().failTriggerExecution(toRequest(triggerExecution, deliveryId));

        return boolResponse.getValue();
    }

    @Override
    public OptionalLong fetchTriggerExecutionId(WorkflowExecutionId workflowExecutionId, String deliveryId) {
        OptionalIdResponse optionalIdResponse = getStub().fetchTriggerExecutionId(
            toRequest(workflowExecutionId, deliveryId));

        return optionalIdResponse.hasId() ? OptionalLong.of(optionalIdResponse.getId()) : OptionalLong.empty();
    }

    @Override
    public boolean hasFailedJobs(WorkflowExecutionId workflowExecutionId, String deliveryId) {
        BoolResponse boolResponse = getStub().hasFailedJobs(toRequest(workflowExecutionId, deliveryId));

        return boolResponse.getValue();
    }

    private TriggerDeliveryFacadeRemoteServiceGrpc.TriggerDeliveryFacadeRemoteServiceBlockingStub getStub() {
        return TriggerDeliveryFacadeRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(EXECUTION_APP));
    }

    private TriggerDeliveryExecutionRequest toRequest(TriggerExecution triggerExecution, String deliveryId) {
        return TriggerDeliveryExecutionRequest.newBuilder()
            .setDeliveryId(deliveryId)
            .setTriggerExecution(platformWorkflowExecutionProtoMapper.toProto(triggerExecution))
            .build();
    }

    private static TriggerDeliveryRequest toRequest(WorkflowExecutionId workflowExecutionId, String deliveryId) {
        return TriggerDeliveryRequest.newBuilder()
            .setDeliveryId(deliveryId)
            .setWorkflowExecutionId(workflowExecutionId.toString())
            .build();
    }
}
