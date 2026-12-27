/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.client.facade;

import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.IntegrationWorkflowExecutionProtoMapper;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.GetIntegrationWorkflowExecutionTaskExecutionRequest;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.IntegrationWorkflowExecutionRemoteServiceGrpc;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.IntegrationWorkflowExecutionRemoteServiceGrpc.IntegrationWorkflowExecutionRemoteServiceBlockingStub;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.WorkflowExecutionEnvironmentResponse;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.WorkflowExecutionIdRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionChildrenPageDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionScopeDTO;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteIntegrationWorkflowExecutionFacadeClient implements IntegrationWorkflowExecutionFacade {

    private static final String EXECUTION_APP = "execution-app";

    private final GrpcChannels grpcChannels;
    private final IntegrationWorkflowExecutionProtoMapper integrationWorkflowExecutionProtoMapper;

    public RemoteIntegrationWorkflowExecutionFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.grpcChannels = grpcChannels;
        this.integrationWorkflowExecutionProtoMapper = new IntegrationWorkflowExecutionProtoMapper(objectMapper);
    }

    @Override
    public WorkflowExecutionDTO getConnectedUserWorkflowExecution(
        String externalUserId, long environmentId, long id) {

        throw new UnsupportedOperationException();
    }

    @Override
    public Page<WorkflowExecutionDTO> getConnectedUserWorkflowExecutions(
        String externalUserId, long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long integrationInstanceConfigurationId, int pageNumber) {

        throw new UnsupportedOperationException();
    }

    @Override
    public WorkflowExecutionDTO getWorkflowExecution(long id) {
        return integrationWorkflowExecutionProtoMapper
            .toWorkflowExecutionDTO(getStub().getWorkflowExecution(toRequest(id)));
    }

    @Override
    public WorkflowExecutionDTO getWorkflowExecution(long id, boolean lazy) {
        throw new UnsupportedOperationException();
    }

    @Override
    public @Nullable Environment getWorkflowExecutionEnvironment(long id) {
        WorkflowExecutionEnvironmentResponse workflowExecutionEnvironmentResponse =
            getStub().getWorkflowExecutionEnvironment(toRequest(id));

        if (!workflowExecutionEnvironmentResponse.hasEnvironment()) {
            return null;
        }

        return Environment.values()[workflowExecutionEnvironmentResponse.getEnvironment()];
    }

    @Override
    public TaskExecutionChildrenPageDTO getWorkflowExecutionTaskExecutionChildren(
        long id, long taskExecutionId, int pageNumber, int pageSize) {

        throw new UnsupportedOperationException();
    }

    @Override
    public TaskExecutionDTO getWorkflowExecutionTaskExecution(long id, long taskExecutionId) {
        return integrationWorkflowExecutionProtoMapper.toTaskExecutionDTO(
            getStub().getWorkflowExecutionTaskExecution(
                GetIntegrationWorkflowExecutionTaskExecutionRequest.newBuilder()
                    .setId(id)
                    .setTaskExecutionId(taskExecutionId)
                    .build()));
    }

    @Override
    public Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate, Long integrationId,
        Long integrationInstanceConfigurationId, Long connectedUserId, String workflowId, int pageNumber) {

        return integrationWorkflowExecutionProtoMapper.toPage(
            getStub().getWorkflowExecutions(
                integrationWorkflowExecutionProtoMapper.toProto(
                    environmentId, jobStatus, jobStartDate, jobEndDate, integrationId,
                    integrationInstanceConfigurationId, connectedUserId, workflowId, pageNumber)));
    }

    @Override
    public List<WorkflowExecutionDTO> getWorkflowExecutions(List<Long> jobIds) {
        throw new UnsupportedOperationException();
    }

    @Override
    public @Nullable WorkflowExecutionScopeDTO getWorkflowExecutionScope(
        @Nullable Long environmentId, @Nullable Long connectedUserId) {

        throw new UnsupportedOperationException();
    }

    private IntegrationWorkflowExecutionRemoteServiceBlockingStub getStub() {
        return IntegrationWorkflowExecutionRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(EXECUTION_APP));
    }

    private static WorkflowExecutionIdRequest toRequest(long id) {
        return WorkflowExecutionIdRequest.newBuilder()
            .setId(id)
            .build();
    }
}
