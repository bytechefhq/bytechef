/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.ee.automation.configuration.public_.web.rest.ApiKeyScopeResolver.ApiKeyScope;
import com.bytechef.ee.automation.configuration.public_.web.rest.converter.CaseInsensitiveEnumPropertyEditorSupport;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ExecutionErrorModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectDeploymentReferenceModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectReferenceModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.TaskExecutionModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowExecutionBasicModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowExecutionModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowExecutionStatusModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowReferenceModel;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.configuration.public_.web.rest.WorkflowExecutionApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class WorkflowExecutionApiController implements WorkflowExecutionApi {

    private final ApiKeyScopeResolver apiKeyScopeResolver;
    private final ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade;

    @SuppressFBWarnings("EI")
    public WorkflowExecutionApiController(
        ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade, WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyScopeResolver = new ApiKeyScopeResolver(workspaceApiKeyService);
        this.projectWorkflowExecutionFacade = projectWorkflowExecutionFacade;
    }

    @Override
    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    public ResponseEntity<Page> getWorkflowExecutionsPage(
        Long workspaceId, @Nullable EnvironmentModel xEnvironment, @Nullable WorkflowExecutionStatusModel status,
        @Nullable OffsetDateTime startDate, @Nullable OffsetDateTime endDate, @Nullable Long projectId,
        @Nullable Long projectDeploymentId, @Nullable String workflowId, Integer pageNumber) {

        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve(workspaceId);
        Environment environment = apiKeyScope.environment();

        Page<WorkflowExecutionDTO> workflowExecutionsPage = projectWorkflowExecutionFacade
            .getWorkspaceWorkflowExecutions(
                apiKeyScope.workspaceId(), environment.ordinal(),
                status == null ? null : Job.Status.valueOf(status.name()), toInstant(startDate), toInstant(endDate),
                projectId, projectDeploymentId, workflowId, pageNumber == null ? 0 : pageNumber);

        return ResponseEntity.ok(workflowExecutionsPage.map(this::toWorkflowExecutionBasicModel));
    }

    @Override
    public ResponseEntity<WorkflowExecutionModel> getWorkflowExecution(Long id) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();
        Environment environment = apiKeyScope.environment();

        return ResponseEntity.ok(
            toWorkflowExecutionModel(
                projectWorkflowExecutionFacade.getWorkspaceWorkflowExecution(
                    apiKeyScope.workspaceId(), environment.ordinal(), id)));
    }

    @InitBinder
    public void initBinder(WebDataBinder dataBinder) {
        dataBinder.registerCustomEditor(EnvironmentModel.class, new CaseInsensitiveEnumPropertyEditorSupport());
    }

    private WorkflowExecutionBasicModel toWorkflowExecutionBasicModel(WorkflowExecutionDTO workflowExecutionDTO) {
        JobDTO job = workflowExecutionDTO.job();

        WorkflowExecutionBasicModel workflowExecutionBasicModel = new WorkflowExecutionBasicModel()
            .id(workflowExecutionDTO.id())
            .project(toProjectReferenceModel(workflowExecutionDTO.project()))
            .projectDeployment(toProjectDeploymentReferenceModel(workflowExecutionDTO.projectDeployment()))
            .workflow(toWorkflowReferenceModel(workflowExecutionDTO.workflow()));

        if (job != null) {
            workflowExecutionBasicModel
                .status(toWorkflowExecutionStatusModel(job.status()))
                .startDate(DateTimeUtils.toOffsetDateTime(job.startDate()))
                .endDate(DateTimeUtils.toOffsetDateTime(job.endDate()))
                .error(toExecutionErrorModel(job.error()));
        }

        return workflowExecutionBasicModel;
    }

    @SuppressWarnings("unchecked")
    private WorkflowExecutionModel toWorkflowExecutionModel(WorkflowExecutionDTO workflowExecutionDTO) {
        JobDTO job = workflowExecutionDTO.job();

        WorkflowExecutionModel workflowExecutionModel = new WorkflowExecutionModel()
            .id(workflowExecutionDTO.id())
            .project(toProjectReferenceModel(workflowExecutionDTO.project()))
            .projectDeployment(toProjectDeploymentReferenceModel(workflowExecutionDTO.projectDeployment()))
            .workflow(toWorkflowReferenceModel(workflowExecutionDTO.workflow()));

        if (job != null) {
            workflowExecutionModel
                .status(toWorkflowExecutionStatusModel(job.status()))
                .startDate(DateTimeUtils.toOffsetDateTime(job.startDate()))
                .endDate(DateTimeUtils.toOffsetDateTime(job.endDate()))
                .error(toExecutionErrorModel(job.error()))
                .inputs((Map<String, Object>) job.inputs())
                .outputs((Map<String, Object>) job.outputs());

            List<TaskExecutionDTO> taskExecutionDTOs = job.taskExecutions();

            if (taskExecutionDTOs != null) {
                workflowExecutionModel.taskExecutions(
                    taskExecutionDTOs.stream()
                        .map(this::toTaskExecutionModel)
                        .toList());
            }
        }

        return workflowExecutionModel;
    }

    @SuppressWarnings("unchecked")
    private TaskExecutionModel toTaskExecutionModel(TaskExecutionDTO taskExecutionDTO) {
        TaskExecutionModel taskExecutionModel = new TaskExecutionModel()
            .id(taskExecutionDTO.id() == null ? null : String.valueOf(taskExecutionDTO.id()))
            .title(taskExecutionDTO.title())
            .type(taskExecutionDTO.type())
            .startDate(DateTimeUtils.toOffsetDateTime(taskExecutionDTO.startDate()))
            .endDate(DateTimeUtils.toOffsetDateTime(taskExecutionDTO.endDate()))
            .error(toExecutionErrorModel(taskExecutionDTO.error()))
            .input((Map<String, Object>) taskExecutionDTO.input())
            .output(taskExecutionDTO.output());

        WorkflowTask workflowTask = taskExecutionDTO.workflowTask();

        if (workflowTask != null) {
            taskExecutionModel.name(workflowTask.getName());
        }

        TaskExecution.Status status = taskExecutionDTO.status();

        if (status != null) {
            taskExecutionModel.status(TaskExecutionModel.StatusEnum.valueOf(status.name()));
        }

        return taskExecutionModel;
    }

    private static @Nullable ProjectReferenceModel toProjectReferenceModel(@Nullable Project project) {
        if (project == null) {
            return null;
        }

        return new ProjectReferenceModel()
            .id(project.getId())
            .name(project.getName());
    }

    private static @Nullable ProjectDeploymentReferenceModel toProjectDeploymentReferenceModel(
        @Nullable ProjectDeployment projectDeployment) {

        if (projectDeployment == null) {
            return null;
        }

        return new ProjectDeploymentReferenceModel()
            .id(projectDeployment.getId())
            .name(projectDeployment.getName())
            .projectVersion(projectDeployment.getProjectVersion())
            .environmentId(projectDeployment.getEnvironmentId())
            .enabled(projectDeployment.isEnabled());
    }

    private static @Nullable WorkflowReferenceModel toWorkflowReferenceModel(@Nullable Workflow workflow) {
        if (workflow == null) {
            return null;
        }

        return new WorkflowReferenceModel()
            .id(workflow.getId())
            .label(workflow.getLabel());
    }

    private static @Nullable ExecutionErrorModel toExecutionErrorModel(@Nullable ExecutionError executionError) {
        if (executionError == null) {
            return null;
        }

        return new ExecutionErrorModel()
            .message(executionError.getMessage())
            .stackTrace(executionError.getStackTrace());
    }

    private static @Nullable WorkflowExecutionStatusModel toWorkflowExecutionStatusModel(Job.@Nullable Status status) {
        return status == null ? null : WorkflowExecutionStatusModel.valueOf(status.name());
    }

    private static @Nullable Instant toInstant(@Nullable OffsetDateTime offsetDateTime) {
        return offsetDateTime == null ? null : offsetDateTime.toInstant();
    }
}
