/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectFacade;
import com.bytechef.ee.automation.configuration.public_.web.rest.ApiKeyScopeResolver.ApiKeyScope;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectBasicModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectVersionModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectVersionModel.StatusEnum;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectWorkflowBasicModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.configuration.public_.web.rest.ProjectApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ProjectApiController implements ProjectApi {

    private final ApiKeyScopeResolver apiKeyScopeResolver;
    private final EnvironmentProjectFacade environmentProjectFacade;

    @SuppressFBWarnings("EI")
    public ProjectApiController(
        EnvironmentProjectFacade environmentProjectFacade, WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyScopeResolver = new ApiKeyScopeResolver(workspaceApiKeyService);
        this.environmentProjectFacade = environmentProjectFacade;
    }

    @Override
    public ResponseEntity<Void> deleteProject(Long id) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();

        environmentProjectFacade.deleteProject(apiKeyScope.workspaceId(), apiKeyScope.environment(), id);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<ProjectModel> getProject(Long id) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();

        ProjectDTO projectDTO = environmentProjectFacade.getProject(apiKeyScope.workspaceId(), id);
        List<ProjectWorkflowDTO> projectWorkflowDTOs = environmentProjectFacade.getProjectWorkflows(
            apiKeyScope.workspaceId(), id);

        return ResponseEntity.ok(toProjectModel(projectDTO, projectWorkflowDTOs));
    }

    @Override
    public ResponseEntity<List<ProjectBasicModel>> getProjects(Long workspaceId) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve(workspaceId);

        List<ProjectDTO> projectDTOs = environmentProjectFacade.getProjects(apiKeyScope.workspaceId());

        return ResponseEntity.ok(
            projectDTOs.stream()
                .map(ProjectApiController::toProjectBasicModel)
                .toList());
    }

    private static @Nullable Integer getLastPublishedVersion(ProjectDTO projectDTO) {
        List<ProjectVersion> projectVersions = projectDTO.projectVersions();

        return projectVersions.stream()
            .filter(projectVersion -> projectVersion.getStatus() == Status.PUBLISHED)
            .map(ProjectVersion::getVersion)
            .max(Comparator.naturalOrder())
            .orElse(null);
    }

    private static ProjectBasicModel toProjectBasicModel(ProjectDTO projectDTO) {
        return new ProjectBasicModel()
            .id(projectDTO.id())
            .name(projectDTO.name())
            .description(projectDTO.description())
            .codeWorkflow(projectDTO.codeWorkflow())
            .lastVersion(projectDTO.lastProjectVersion())
            .lastPublishedVersion(getLastPublishedVersion(projectDTO))
            .lastPublishedDate(DateTimeUtils.toOffsetDateTime(projectDTO.lastPublishedDate()))
            .lastModifiedDate(DateTimeUtils.toOffsetDateTime(projectDTO.lastModifiedDate()));
    }

    private static ProjectModel toProjectModel(
        ProjectDTO projectDTO, List<ProjectWorkflowDTO> projectWorkflowDTOs) {

        List<ProjectVersion> projectVersions = projectDTO.projectVersions();

        return new ProjectModel()
            .id(projectDTO.id())
            .name(projectDTO.name())
            .description(projectDTO.description())
            .codeWorkflow(projectDTO.codeWorkflow())
            .lastVersion(projectDTO.lastProjectVersion())
            .lastPublishedVersion(getLastPublishedVersion(projectDTO))
            .lastPublishedDate(DateTimeUtils.toOffsetDateTime(projectDTO.lastPublishedDate()))
            .lastModifiedDate(DateTimeUtils.toOffsetDateTime(projectDTO.lastModifiedDate()))
            .versions(
                projectVersions.stream()
                    .map(ProjectApiController::toProjectVersionModel)
                    .toList())
            .uuid(projectDTO.uuid())
            .workflows(
                projectWorkflowDTOs.stream()
                    .map(ProjectApiController::toProjectWorkflowBasicModel)
                    .toList());
    }

    private static ProjectVersionModel toProjectVersionModel(ProjectVersion projectVersion) {
        Status status = projectVersion.getStatus();

        return new ProjectVersionModel()
            .version(projectVersion.getVersion())
            .status(StatusEnum.valueOf(status.name()))
            .description(projectVersion.getDescription())
            .publishedDate(DateTimeUtils.toOffsetDateTime(projectVersion.getPublishedDate()));
    }

    private static ProjectWorkflowBasicModel toProjectWorkflowBasicModel(ProjectWorkflowDTO projectWorkflowDTO) {
        return new ProjectWorkflowBasicModel()
            .id(projectWorkflowDTO.getId())
            .uuid(projectWorkflowDTO.getWorkflowUuid())
            .label(projectWorkflowDTO.getLabel());
    }
}
