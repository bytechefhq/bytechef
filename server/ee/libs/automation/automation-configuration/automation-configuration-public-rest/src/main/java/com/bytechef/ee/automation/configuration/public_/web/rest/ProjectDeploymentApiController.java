/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.ee.automation.configuration.dto.WorkflowConfigurationDTO;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectDeploymentFacade;
import com.bytechef.ee.automation.configuration.public_.web.rest.ApiKeyScopeResolver.ApiKeyScope;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.CreateProjectDeploymentRequestModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.CreatedWorkflowExecutionModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectDeploymentModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectDeploymentWorkflowModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.UpdateProjectDeploymentVersionRequestModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowConfigurationModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowConnectionModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.configuration.public_.web.rest.ProjectDeploymentApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ProjectDeploymentApiController implements ProjectDeploymentApi {

    private final ApiKeyScopeResolver apiKeyScopeResolver;
    private final EnvironmentProjectDeploymentFacade environmentProjectDeploymentFacade;

    @SuppressFBWarnings("EI")
    public ProjectDeploymentApiController(
        EnvironmentProjectDeploymentFacade environmentProjectDeploymentFacade,
        WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyScopeResolver = new ApiKeyScopeResolver(workspaceApiKeyService);
        this.environmentProjectDeploymentFacade = environmentProjectDeploymentFacade;
    }

    @Override
    public ResponseEntity<ProjectDeploymentModel> createProjectDeployment(
        CreateProjectDeploymentRequestModel createProjectDeploymentRequestModel) {

        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve(createProjectDeploymentRequestModel.getWorkspaceId());

        long projectDeploymentId = environmentProjectDeploymentFacade.createProjectDeployment(
            apiKeyScope.workspaceId(), apiKeyScope.environment(), createProjectDeploymentRequestModel.getProjectId(),
            createProjectDeploymentRequestModel.getProjectVersion(), createProjectDeploymentRequestModel.getName(),
            createProjectDeploymentRequestModel.getDescription(),
            Boolean.TRUE.equals(createProjectDeploymentRequestModel.getEnabled()),
            toWorkflowConfigurations(createProjectDeploymentRequestModel.getWorkflows()));

        return ResponseEntity.ok(readProjectDeploymentModel(apiKeyScope, projectDeploymentId));
    }

    @Override
    public ResponseEntity<CreatedWorkflowExecutionModel> createWorkflowExecution(Long id, String workflowId) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();

        long workflowExecutionId = environmentProjectDeploymentFacade.createWorkflowExecution(
            apiKeyScope.workspaceId(), apiKeyScope.environment(), id, workflowId);

        return ResponseEntity.ok(new CreatedWorkflowExecutionModel().id(workflowExecutionId));
    }

    @Override
    public ResponseEntity<Void> deleteProjectDeployment(Long id) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();

        environmentProjectDeploymentFacade.deleteProjectDeployment(
            apiKeyScope.workspaceId(), apiKeyScope.environment(), id);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> disableProjectDeployment(Long id) {
        return enableProjectDeployment(id, false);
    }

    @Override
    public ResponseEntity<Void> enableProjectDeployment(Long id) {
        return enableProjectDeployment(id, true);
    }

    @Override
    public ResponseEntity<ProjectDeploymentModel> getProjectDeployment(Long id) {
        return ResponseEntity.ok(readProjectDeploymentModel(apiKeyScopeResolver.resolve(), id));
    }

    @Override
    public ResponseEntity<List<ProjectDeploymentModel>> getProjectDeployments(
        Long workspaceId, @Nullable Long projectId) {

        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve(workspaceId);

        List<ProjectDeploymentDTO> projectDeploymentDTOs = environmentProjectDeploymentFacade.getProjectDeployments(
            apiKeyScope.workspaceId(), apiKeyScope.environment(), projectId);

        return ResponseEntity.ok(
            projectDeploymentDTOs.stream()
                .map(ProjectDeploymentApiController::toProjectDeploymentModel)
                .toList());
    }

    @Override
    public ResponseEntity<ProjectDeploymentModel> updateProjectDeploymentVersion(
        Long id, UpdateProjectDeploymentVersionRequestModel updateProjectDeploymentVersionRequestModel) {

        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();

        environmentProjectDeploymentFacade.updateProjectDeploymentVersion(
            apiKeyScope.workspaceId(), apiKeyScope.environment(), id,
            updateProjectDeploymentVersionRequestModel.getProjectVersion(),
            toWorkflowConfigurations(updateProjectDeploymentVersionRequestModel.getWorkflows()));

        return ResponseEntity.ok(readProjectDeploymentModel(apiKeyScope, id));
    }

    private ResponseEntity<Void> enableProjectDeployment(long id, boolean enable) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();

        environmentProjectDeploymentFacade.enableProjectDeployment(
            apiKeyScope.workspaceId(), apiKeyScope.environment(), id, enable);

        return ResponseEntity.noContent()
            .build();
    }

    private ProjectDeploymentModel readProjectDeploymentModel(ApiKeyScope apiKeyScope, long projectDeploymentId) {
        return toProjectDeploymentModel(
            environmentProjectDeploymentFacade.getProjectDeployment(
                apiKeyScope.workspaceId(), apiKeyScope.environment(), projectDeploymentId));
    }

    private static ProjectDeploymentModel toProjectDeploymentModel(ProjectDeploymentDTO projectDeploymentDTO) {
        Environment environment = projectDeploymentDTO.environment();
        Project project = projectDeploymentDTO.project();
        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflowDTOs =
            projectDeploymentDTO.projectDeploymentWorkflows();

        return new ProjectDeploymentModel()
            .id(projectDeploymentDTO.id())
            .name(projectDeploymentDTO.name())
            .description(projectDeploymentDTO.description())
            .projectId(projectDeploymentDTO.projectId())
            .projectName(project == null ? null : project.getName())
            .projectVersion(projectDeploymentDTO.projectVersion())
            .environment(EnvironmentModel.valueOf(environment.name()))
            .enabled(projectDeploymentDTO.enabled())
            .lastExecutionDate(DateTimeUtils.toOffsetDateTime(projectDeploymentDTO.lastExecutionDate()))
            .workflows(
                projectDeploymentWorkflowDTOs.stream()
                    .map(ProjectDeploymentApiController::toProjectDeploymentWorkflowModel)
                    .toList());
    }

    @SuppressWarnings("unchecked")
    private static ProjectDeploymentWorkflowModel toProjectDeploymentWorkflowModel(
        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO) {

        List<ProjectDeploymentWorkflowConnection> connections = projectDeploymentWorkflowDTO.connections();

        return new ProjectDeploymentWorkflowModel()
            .workflowId(projectDeploymentWorkflowDTO.workflowId())
            .workflowUuid(projectDeploymentWorkflowDTO.workflowUuid())
            .enabled(projectDeploymentWorkflowDTO.enabled())
            .inputs((Map<String, Object>) projectDeploymentWorkflowDTO.inputs())
            .connections(
                connections.stream()
                    .map(ProjectDeploymentApiController::toWorkflowConnectionModel)
                    .toList())
            .webhookUrl(projectDeploymentWorkflowDTO.staticWebhookUrl());
    }

    private static WorkflowConfigurationDTO toWorkflowConfiguration(
        WorkflowConfigurationModel workflowConfigurationModel) {

        List<WorkflowConnectionModel> workflowConnectionModels = workflowConfigurationModel.getConnections();
        Map<String, Object> inputs = workflowConfigurationModel.getInputs();

        return new WorkflowConfigurationDTO(
            workflowConfigurationModel.getWorkflowUuid(), inputs == null ? Map.of() : inputs,
            workflowConnectionModels == null
                ? List.of()
                : workflowConnectionModels.stream()
                    .map(ProjectDeploymentApiController::toProjectDeploymentWorkflowConnection)
                    .toList());
    }

    private static List<WorkflowConfigurationDTO> toWorkflowConfigurations(
        @Nullable List<WorkflowConfigurationModel> workflowConfigurationModels) {

        if (workflowConfigurationModels == null) {
            return List.of();
        }

        return workflowConfigurationModels.stream()
            .map(ProjectDeploymentApiController::toWorkflowConfiguration)
            .toList();
    }

    private static ProjectDeploymentWorkflowConnection toProjectDeploymentWorkflowConnection(
        WorkflowConnectionModel workflowConnectionModel) {

        return new ProjectDeploymentWorkflowConnection(
            workflowConnectionModel.getConnectionId(), workflowConnectionModel.getWorkflowConnectionKey(),
            workflowConnectionModel.getWorkflowNodeName());
    }

    private static WorkflowConnectionModel toWorkflowConnectionModel(
        ProjectDeploymentWorkflowConnection projectDeploymentWorkflowConnection) {

        return new WorkflowConnectionModel()
            .connectionId(projectDeploymentWorkflowConnection.getConnectionId())
            .workflowConnectionKey(projectDeploymentWorkflowConnection.getWorkflowConnectionKey())
            .workflowNodeName(projectDeploymentWorkflowConnection.getWorkflowNodeName());
    }
}
