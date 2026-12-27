/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.grpc;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.ee.embedded.configuration.remote.grpc.EmbeddedConfigurationProtoMapper;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.GetIntegrationWorkflowExecutionsRequest;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.IntegrationTaskExecutionResponse;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.RemoteIntegrationWorkflowExecution;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.RemoteIntegrationWorkflowExecutionPage;
import com.bytechef.ee.platform.configuration.remote.grpc.PlatformConfigurationProtoMapper;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.bytechef.platform.workflow.execution.dto.FocusPathElementDTO;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import com.google.protobuf.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class IntegrationWorkflowExecutionProtoMapper {

    private static final TypeReference<List<FocusPathElementDTO>> FOCUS_PATH_TYPE_REFERENCE = new TypeReference<>() {};
    private static final TypeReference<JobDTO> JOB_DTO_TYPE_REFERENCE = new TypeReference<>() {};
    private static final TypeReference<TaskExecutionDTO> TASK_EXECUTION_DTO_TYPE_REFERENCE = new TypeReference<>() {};
    private static final TypeReference<TriggerExecutionDTO> TRIGGER_EXECUTION_DTO_TYPE_REFERENCE =
        new TypeReference<>() {};

    private final EmbeddedConfigurationProtoMapper embeddedConfigurationProtoMapper;
    private final JsonBytes jsonBytes;
    private final PlatformConfigurationProtoMapper platformConfigurationProtoMapper;

    public IntegrationWorkflowExecutionProtoMapper(ObjectMapper objectMapper) {
        this.embeddedConfigurationProtoMapper = new EmbeddedConfigurationProtoMapper(objectMapper);
        this.jsonBytes = new JsonBytes(objectMapper);
        this.platformConfigurationProtoMapper = new PlatformConfigurationProtoMapper(objectMapper);
    }

    public Page<WorkflowExecutionDTO>
        toPage(RemoteIntegrationWorkflowExecutionPage remoteIntegrationWorkflowExecutionPage) {
        List<WorkflowExecutionDTO> workflowExecutionDTOs = remoteIntegrationWorkflowExecutionPage.getContentList()
            .stream()
            .map(this::toWorkflowExecutionDTO)
            .toList();

        int pageSize = remoteIntegrationWorkflowExecutionPage.getPageSize();

        Pageable pageable = pageSize > 0
            ? PageRequest.of(remoteIntegrationWorkflowExecutionPage.getPageNumber(), pageSize) : Pageable.unpaged();

        return new PageImpl<>(workflowExecutionDTOs, pageable,
            remoteIntegrationWorkflowExecutionPage.getTotalElements());
    }

    public IntegrationTaskExecutionResponse toProto(TaskExecutionDTO taskExecutionDTO) {
        return IntegrationTaskExecutionResponse.newBuilder()
            .setTaskExecution(jsonBytes.write(taskExecutionDTO))
            .build();
    }

    public RemoteIntegrationWorkflowExecution toProto(WorkflowExecutionDTO workflowExecutionDTO) {
        RemoteIntegrationWorkflowExecution.Builder builder = RemoteIntegrationWorkflowExecution.newBuilder()
            .setId(workflowExecutionDTO.id())
            .setJob(jsonBytes.write(workflowExecutionDTO.job()))
            .setTriggerExecution(jsonBytes.write(workflowExecutionDTO.triggerExecution()))
            .setFocusPath(jsonBytes.write(workflowExecutionDTO.focusPath()));

        if (workflowExecutionDTO.integration() != null) {
            builder.setIntegration(embeddedConfigurationProtoMapper.toProto(workflowExecutionDTO.integration()));
        }

        if (workflowExecutionDTO.integrationInstance() != null) {
            builder.setIntegrationInstance(
                embeddedConfigurationProtoMapper.toProto(workflowExecutionDTO.integrationInstance()));
        }

        if (workflowExecutionDTO.integrationInstanceConfiguration() != null) {
            builder.setIntegrationInstanceConfiguration(
                embeddedConfigurationProtoMapper.toProto(workflowExecutionDTO.integrationInstanceConfiguration()));
        }

        if (workflowExecutionDTO.workflow() != null) {
            builder.setWorkflow(platformConfigurationProtoMapper.toProto(workflowExecutionDTO.workflow()));
        }

        Long taskExecutionCount = workflowExecutionDTO.taskExecutionCount();

        if (taskExecutionCount != null) {
            builder.setTaskExecutionCount(taskExecutionCount);
        }

        return builder.build();
    }

    public RemoteIntegrationWorkflowExecutionPage toProto(Page<WorkflowExecutionDTO> page) {
        RemoteIntegrationWorkflowExecutionPage.Builder builder = RemoteIntegrationWorkflowExecutionPage.newBuilder()
            .setTotalElements(page.getTotalElements());

        Pageable pageable = page.getPageable();

        if (pageable.isPaged()) {
            builder.setPageNumber(pageable.getPageNumber())
                .setPageSize(pageable.getPageSize());
        }

        for (WorkflowExecutionDTO workflowExecutionDTO : page.getContent()) {
            builder.addContent(toProto(workflowExecutionDTO));
        }

        return builder.build();
    }

    public GetIntegrationWorkflowExecutionsRequest toProto(
        @Nullable Long environmentId, Job.@Nullable Status jobStatus, @Nullable Instant jobStartDate,
        @Nullable Instant jobEndDate, @Nullable Long integrationId, @Nullable Long integrationInstanceConfigurationId,
        @Nullable Long connectedUserId, @Nullable String workflowId, int pageNumber) {

        GetIntegrationWorkflowExecutionsRequest.Builder builder = GetIntegrationWorkflowExecutionsRequest.newBuilder()
            .setPageNumber(pageNumber);

        if (environmentId != null) {
            builder.setEnvironmentId(environmentId);
        }

        if (jobStatus != null) {
            builder.setJobStatus(jobStatus.name());
        }

        if (jobStartDate != null) {
            builder.setJobStartDate(toTimestamp(jobStartDate));
        }

        if (jobEndDate != null) {
            builder.setJobEndDate(toTimestamp(jobEndDate));
        }

        if (integrationId != null) {
            builder.setIntegrationId(integrationId);
        }

        if (integrationInstanceConfigurationId != null) {
            builder.setIntegrationInstanceConfigurationId(integrationInstanceConfigurationId);
        }

        if (connectedUserId != null) {
            builder.setConnectedUserId(connectedUserId);
        }

        if (workflowId != null) {
            builder.setWorkflowId(workflowId);
        }

        return builder.build();
    }

    public @Nullable Instant toInstant(boolean present, Timestamp timestamp) {
        if (!present) {
            return null;
        }

        return Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos());
    }

    public TaskExecutionDTO toTaskExecutionDTO(IntegrationTaskExecutionResponse integrationTaskExecutionResponse) {
        return Objects.requireNonNull(
            jsonBytes.read(integrationTaskExecutionResponse.getTaskExecution(), TASK_EXECUTION_DTO_TYPE_REFERENCE),
            "taskExecution");
    }

    public WorkflowExecutionDTO
        toWorkflowExecutionDTO(RemoteIntegrationWorkflowExecution remoteIntegrationWorkflowExecution) {
        return new WorkflowExecutionDTO(
            remoteIntegrationWorkflowExecution.getId(),
            remoteIntegrationWorkflowExecution.hasIntegration()
                ? embeddedConfigurationProtoMapper.toIntegration(remoteIntegrationWorkflowExecution.getIntegration())
                : null,
            remoteIntegrationWorkflowExecution.hasIntegrationInstanceConfiguration()
                ? embeddedConfigurationProtoMapper.toIntegrationInstanceConfiguration(
                    remoteIntegrationWorkflowExecution.getIntegrationInstanceConfiguration())
                : null,
            remoteIntegrationWorkflowExecution.hasIntegrationInstance()
                ? embeddedConfigurationProtoMapper
                    .toIntegrationInstance(remoteIntegrationWorkflowExecution.getIntegrationInstance())
                : null,
            jsonBytes.read(remoteIntegrationWorkflowExecution.getJob(), JOB_DTO_TYPE_REFERENCE),
            remoteIntegrationWorkflowExecution.hasWorkflow()
                ? platformConfigurationProtoMapper.toWorkflow(remoteIntegrationWorkflowExecution.getWorkflow()) : null,
            jsonBytes.read(remoteIntegrationWorkflowExecution.getTriggerExecution(),
                TRIGGER_EXECUTION_DTO_TYPE_REFERENCE),
            jsonBytes.read(remoteIntegrationWorkflowExecution.getFocusPath(), FOCUS_PATH_TYPE_REFERENCE),
            remoteIntegrationWorkflowExecution.hasTaskExecutionCount()
                ? remoteIntegrationWorkflowExecution.getTaskExecutionCount() : null);
    }

    private static Timestamp toTimestamp(Instant instant) {
        return Timestamp.newBuilder()
            .setSeconds(instant.getEpochSecond())
            .setNanos(instant.getNano())
            .build();
    }
}
