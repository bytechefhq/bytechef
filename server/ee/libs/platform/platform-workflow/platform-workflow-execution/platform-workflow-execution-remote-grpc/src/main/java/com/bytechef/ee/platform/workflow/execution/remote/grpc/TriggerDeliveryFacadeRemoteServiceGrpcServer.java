/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.grpc;

import com.bytechef.ee.atlas.execution.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.OptionalIdResponse;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.TriggerDeliveryExecutionRequest;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.TriggerDeliveryFacadeRemoteServiceGrpc;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.TriggerDeliveryRequest;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.OptionalLong;

/**
 * @version ee
 */
public class TriggerDeliveryFacadeRemoteServiceGrpcServer
    extends TriggerDeliveryFacadeRemoteServiceGrpc.TriggerDeliveryFacadeRemoteServiceImplBase {

    private final PlatformWorkflowExecutionProtoMapper platformWorkflowExecutionProtoMapper;
    private final TriggerDeliveryFacade triggerDeliveryFacade;

    @SuppressFBWarnings("EI")
    public TriggerDeliveryFacadeRemoteServiceGrpcServer(
        TriggerDeliveryFacade triggerDeliveryFacade,
        PlatformWorkflowExecutionProtoMapper platformWorkflowExecutionProtoMapper) {

        this.platformWorkflowExecutionProtoMapper = platformWorkflowExecutionProtoMapper;
        this.triggerDeliveryFacade = triggerDeliveryFacade;
    }

    @Override
    public void createJobs(TriggerDeliveryExecutionRequest request, StreamObserver<BoolResponse> responseObserver) {
        boolean created = triggerDeliveryFacade.createJobs(
            platformWorkflowExecutionProtoMapper.toTriggerExecution(request.getTriggerExecution()),
            request.getDeliveryId());

        reply(created, responseObserver);
    }

    @Override
    public void failTriggerExecution(
        TriggerDeliveryExecutionRequest request, StreamObserver<BoolResponse> responseObserver) {

        boolean failed = triggerDeliveryFacade.failTriggerExecution(
            platformWorkflowExecutionProtoMapper.toTriggerExecution(request.getTriggerExecution()),
            request.getDeliveryId());

        reply(failed, responseObserver);
    }

    @Override
    public void fetchTriggerExecutionId(
        TriggerDeliveryRequest request, StreamObserver<OptionalIdResponse> responseObserver) {

        OptionalLong triggerExecutionIdOptional = triggerDeliveryFacade.fetchTriggerExecutionId(
            WorkflowExecutionId.parse(request.getWorkflowExecutionId()), request.getDeliveryId());

        OptionalIdResponse.Builder builder = OptionalIdResponse.newBuilder();

        triggerExecutionIdOptional.ifPresent(builder::setId);

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void hasFailedJobs(TriggerDeliveryRequest request, StreamObserver<BoolResponse> responseObserver) {
        boolean failedJobs = triggerDeliveryFacade.hasFailedJobs(
            WorkflowExecutionId.parse(request.getWorkflowExecutionId()), request.getDeliveryId());

        reply(failedJobs, responseObserver);
    }

    private static void reply(boolean value, StreamObserver<BoolResponse> responseObserver) {
        responseObserver.onNext(
            BoolResponse.newBuilder()
                .setValue(value)
                .build());
        responseObserver.onCompleted();
    }
}
