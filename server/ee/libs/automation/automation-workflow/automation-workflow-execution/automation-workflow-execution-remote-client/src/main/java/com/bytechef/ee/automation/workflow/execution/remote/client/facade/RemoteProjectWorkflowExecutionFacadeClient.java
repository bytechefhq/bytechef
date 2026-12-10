/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.workflow.execution.remote.client.facade;

import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionSource;
import com.bytechef.automation.workflow.execution.exception.ProjectWorkflowExecutionErrorType;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.ee.automation.workflow.execution.remote.grpc.WorkflowExecutionProtoMapper;
import com.bytechef.ee.automation.workflow.execution.remote.grpc.proto.GetTriggerExecutionWorkflowExecutionRequest;
import com.bytechef.ee.automation.workflow.execution.remote.grpc.proto.GetWorkflowExecutionRequest;
import com.bytechef.ee.automation.workflow.execution.remote.grpc.proto.GetWorkflowExecutionTaskExecutionRequest;
import com.bytechef.ee.automation.workflow.execution.remote.grpc.proto.GetWorkspaceWorkflowExecutionRequest;
import com.bytechef.ee.automation.workflow.execution.remote.grpc.proto.ProjectWorkflowExecutionRemoteServiceGrpc;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionChildrenPageDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionRowDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionScopeDTO;
import io.grpc.StatusRuntimeException;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;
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
public class RemoteProjectWorkflowExecutionFacadeClient implements ProjectWorkflowExecutionFacade {

    public static final String SERVICE_ID = "execution-app";

    private final GrpcChannels grpcChannels;
    private final WorkflowExecutionProtoMapper workflowExecutionProtoMapper;

    public RemoteProjectWorkflowExecutionFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.grpcChannels = grpcChannels;
        this.workflowExecutionProtoMapper = new WorkflowExecutionProtoMapper(objectMapper);
    }

    @Override
    public WorkflowExecutionDTO getWorkflowExecution(long id, boolean lazy) {
        return workflowExecutionProtoMapper.toWorkflowExecutionDTO(
            getStub().getWorkflowExecution(
                GetWorkflowExecutionRequest.newBuilder()
                    .setId(id)
                    .setLazy(lazy)
                    .build()));
    }

    @Override
    public WorkflowExecutionDTO getTriggerExecutionWorkflowExecution(long triggerExecutionId) {
        return workflowExecutionProtoMapper.toWorkflowExecutionDTO(
            getStub().getTriggerExecutionWorkflowExecution(
                GetTriggerExecutionWorkflowExecutionRequest.newBuilder()
                    .setTriggerExecutionId(triggerExecutionId)
                    .build()));
    }

    @Override
    public WorkflowExecutionScopeDTO getEmbeddedWorkflowExecutionScope(
        Long environmentId, Status jobStatus, Long connectedUserId, long workspaceId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public TaskExecutionDTO getWorkflowExecutionTaskExecution(long id, long taskExecutionId) {
        return call(
            ProjectWorkflowExecutionErrorType.GET_WORKFLOW_EXECUTION,
            () -> workflowExecutionProtoMapper.toTaskExecutionDTO(
                getStub().getWorkflowExecutionTaskExecution(
                    GetWorkflowExecutionTaskExecutionRequest.newBuilder()
                        .setId(id)
                        .setTaskExecutionId(taskExecutionId)
                        .build())));
    }

    @Override
    public TaskExecutionChildrenPageDTO getWorkflowExecutionTaskExecutionChildren(
        long id, long taskExecutionId, int pageNumber, int pageSize) {

        throw new UnsupportedOperationException();
    }

    @Override
    public Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, WorkflowExecutionSource workflowExecutionSource, Status jobStatus,
        Instant jobStartDate, Instant jobEndDate, Long projectId, Long projectDeploymentId, Long connectedUserId,
        String workflowId, Integer projectVersion, long workspaceId, int pageNumber) {

        return workflowExecutionProtoMapper.toPage(
            getStub().getWorkflowExecutions(
                workflowExecutionProtoMapper.toProto(
                    embedded, environmentId, workflowExecutionSource, jobStatus, jobStartDate, jobEndDate, projectId,
                    projectDeploymentId,
                    connectedUserId, workflowId, projectVersion, workspaceId, pageNumber)));
    }

    @Override
    public List<WorkflowExecutionDTO> getWorkflowExecutions(List<WorkflowExecutionRowDTO> workflowExecutionRowDTOs) {
        throw new UnsupportedOperationException();
    }

    @Override
    public WorkflowExecutionDTO getWorkspaceWorkflowExecution(long workspaceId, long environmentId, long id) {
        return call(
            ProjectWorkflowExecutionErrorType.GET_WORKFLOW_EXECUTION,
            () -> workflowExecutionProtoMapper.toWorkflowExecutionDTO(
                getStub().getWorkspaceWorkflowExecution(
                    GetWorkspaceWorkflowExecutionRequest.newBuilder()
                        .setEnvironmentId(environmentId)
                        .setId(id)
                        .setWorkspaceId(workspaceId)
                        .build())));
    }

    @Override
    public Page<WorkflowExecutionDTO> getWorkspaceWorkflowExecutions(
        long workspaceId, long environmentId, @Nullable Status jobStatus, @Nullable Instant jobStartDate,
        @Nullable Instant jobEndDate, @Nullable Long projectId, @Nullable Long projectDeploymentId,
        @Nullable String workflowId, int pageNumber) {

        return call(
            ProjectWorkflowExecutionErrorType.LIST_WORKFLOW_EXECUTIONS,
            () -> workflowExecutionProtoMapper.toPage(
                getStub().getWorkspaceWorkflowExecutions(
                    workflowExecutionProtoMapper.toProto(
                        null, environmentId, null, jobStatus, jobStartDate, jobEndDate, projectId,
                        projectDeploymentId, null, workflowId, null, workspaceId, pageNumber))));
    }

    private static <T> T call(ErrorType notFoundErrorType, Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (StatusRuntimeException statusRuntimeException) {
            io.grpc.Status status = statusRuntimeException.getStatus();

            if (status.getCode() == io.grpc.Status.Code.NOT_FOUND) {
                throw new NotFoundException(status.getDescription(), statusRuntimeException, notFoundErrorType);
            }

            throw statusRuntimeException;
        }
    }

    private ProjectWorkflowExecutionRemoteServiceGrpc.ProjectWorkflowExecutionRemoteServiceBlockingStub getStub() {
        return ProjectWorkflowExecutionRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(SERVICE_ID));
    }
}
