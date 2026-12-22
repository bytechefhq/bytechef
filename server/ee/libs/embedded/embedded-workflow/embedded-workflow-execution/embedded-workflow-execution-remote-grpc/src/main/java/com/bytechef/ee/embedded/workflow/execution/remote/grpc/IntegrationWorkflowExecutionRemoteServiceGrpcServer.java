/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.grpc;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.GetIntegrationWorkflowExecutionTaskExecutionRequest;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.GetIntegrationWorkflowExecutionsRequest;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.IntegrationTaskExecutionResponse;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.IntegrationWorkflowExecutionRemoteServiceGrpc;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.RemoteIntegrationWorkflowExecution;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.RemoteIntegrationWorkflowExecutionPage;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.WorkflowExecutionEnvironmentResponse;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.WorkflowExecutionIdRequest;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class IntegrationWorkflowExecutionRemoteServiceGrpcServer
    extends IntegrationWorkflowExecutionRemoteServiceGrpc.IntegrationWorkflowExecutionRemoteServiceImplBase {

    private final IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade;
    private final IntegrationWorkflowExecutionProtoMapper integrationWorkflowExecutionProtoMapper;

    @SuppressFBWarnings("EI")
    public IntegrationWorkflowExecutionRemoteServiceGrpcServer(
        IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade,
        IntegrationWorkflowExecutionProtoMapper integrationWorkflowExecutionProtoMapper) {

        this.integrationWorkflowExecutionFacade = integrationWorkflowExecutionFacade;
        this.integrationWorkflowExecutionProtoMapper = integrationWorkflowExecutionProtoMapper;
    }

    @Override
    public void getWorkflowExecution(
        WorkflowExecutionIdRequest request, StreamObserver<RemoteIntegrationWorkflowExecution> responseObserver) {

        responseObserver.onNext(
            integrationWorkflowExecutionProtoMapper.toProto(
                integrationWorkflowExecutionFacade.getWorkflowExecution(request.getId())));
        responseObserver.onCompleted();
    }

    @Override
    public void getWorkflowExecutionEnvironment(
        WorkflowExecutionIdRequest request, StreamObserver<WorkflowExecutionEnvironmentResponse> responseObserver) {

        Environment environment = integrationWorkflowExecutionFacade.getWorkflowExecutionEnvironment(request.getId());

        WorkflowExecutionEnvironmentResponse.Builder builder = WorkflowExecutionEnvironmentResponse.newBuilder();

        if (environment != null) {
            builder.setEnvironment(environment.ordinal());
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getWorkflowExecutionTaskExecution(
        GetIntegrationWorkflowExecutionTaskExecutionRequest request,
        StreamObserver<IntegrationTaskExecutionResponse> responseObserver) {

        responseObserver.onNext(
            integrationWorkflowExecutionProtoMapper.toProto(
                integrationWorkflowExecutionFacade.getWorkflowExecutionTaskExecution(
                    request.getId(), request.getTaskExecutionId())));
        responseObserver.onCompleted();
    }

    @Override
    public void getWorkflowExecutions(
        GetIntegrationWorkflowExecutionsRequest request,
        StreamObserver<RemoteIntegrationWorkflowExecutionPage> responseObserver) {

        Page<WorkflowExecutionDTO> page = integrationWorkflowExecutionFacade.getWorkflowExecutions(
            request.hasEnvironmentId() ? request.getEnvironmentId() : null,
            request.hasJobStatus() ? Job.Status.valueOf(request.getJobStatus()) : null,
            integrationWorkflowExecutionProtoMapper.toInstant(request.hasJobStartDate(), request.getJobStartDate()),
            integrationWorkflowExecutionProtoMapper.toInstant(request.hasJobEndDate(), request.getJobEndDate()),
            request.hasIntegrationId() ? request.getIntegrationId() : null,
            request.hasIntegrationInstanceConfigurationId() ? request.getIntegrationInstanceConfigurationId() : null,
            request.hasConnectedUserId() ? request.getConnectedUserId() : null,
            request.hasWorkflowId() ? request.getWorkflowId() : null, request.getPageNumber());

        responseObserver.onNext(integrationWorkflowExecutionProtoMapper.toProto(page));
        responseObserver.onCompleted();
    }
}
