/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.dto.WorkflowConfigurationDTO;
import com.bytechef.ee.automation.configuration.exception.EnvironmentResourceErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class EnvironmentProjectDeploymentFacadeImpl implements EnvironmentProjectDeploymentFacade {

    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowConfigurationChecker workflowConfigurationChecker;
    private final WorkspaceConnectionFacade workspaceConnectionFacade;

    @SuppressFBWarnings("EI")
    public EnvironmentProjectDeploymentFacadeImpl(
        ComponentConnectionFacade componentConnectionFacade, ProjectDeploymentFacade projectDeploymentFacade,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectOwnershipService projectOwnershipService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService,
        WorkspaceConnectionFacade workspaceConnectionFacade) {

        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowConfigurationChecker = new WorkflowConfigurationChecker(
            componentConnectionFacade, workflowService);
        this.workspaceConnectionFacade = workspaceConnectionFacade;
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_CREATE', #environment)")
    public long createProjectDeployment(
        long workspaceId, Environment environment, long projectId, @Nullable Integer projectVersion,
        @Nullable String name, @Nullable String description, boolean enabled,
        List<WorkflowConfigurationDTO> workflowConfigurations) {

        Project project = getWorkspaceProject(workspaceId, projectId);

        int deployedProjectVersion = resolvePublishedProjectVersion(project, projectVersion);

        ProjectDeploymentDTO.Builder builder = ProjectDeploymentDTO.builder();

        ProjectDeploymentDTO projectDeploymentDTO = builder
            .description(description)
            .environment(environment)
            .name(name == null || name.isBlank() ? project.getName() : name)
            .projectDeploymentWorkflows(
                toProjectDeploymentWorkflows(
                    workspaceId, environment, projectId, deployedProjectVersion, List.of(), workflowConfigurations))
            .projectId(projectId)
            .projectVersion(deployedProjectVersion)
            .build();

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(projectDeploymentDTO);

        if (enabled) {
            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);
        }

        return projectDeploymentId;
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_EDIT', #environment)")
    @Transactional(propagation = Propagation.NEVER)
    public long createWorkflowExecution(
        long workspaceId, Environment environment, long projectDeploymentId, String workflowId) {

        ProjectDeployment projectDeployment = getEnvironmentProjectDeployment(
            workspaceId, environment, projectDeploymentId);

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(projectDeploymentId);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflows.stream()
            .filter(curProjectDeploymentWorkflow -> Objects.equals(
                curProjectDeploymentWorkflow.getWorkflowId(), workflowId))
            .findFirst()
            .orElseThrow(() -> new NotFoundException(
                "Workflow id=%s is not in project deployment id=%s".formatted(workflowId, projectDeploymentId),
                EnvironmentResourceErrorType.WORKFLOW_NOT_FOUND));

        if (!projectDeployment.isEnabled()) {
            throw new ConfigurationException(
                "Project deployment id=%s is disabled".formatted(projectDeploymentId),
                EnvironmentResourceErrorType.WORKFLOW_NOT_RUNNABLE);
        }

        if (!projectDeploymentWorkflow.isEnabled()) {
            throw new ConfigurationException(
                "Workflow id=%s is disabled in project deployment id=%s".formatted(workflowId, projectDeploymentId),
                EnvironmentResourceErrorType.WORKFLOW_NOT_RUNNABLE);
        }

        return projectDeploymentFacade.createProjectDeploymentWorkflowJob(projectDeploymentId, workflowId);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_DELETE', #environment)")
    public void deleteProjectDeployment(long workspaceId, Environment environment, long projectDeploymentId) {
        getEnvironmentProjectDeployment(workspaceId, environment, projectDeploymentId);

        projectDeploymentFacade.deleteProjectDeployment(projectDeploymentId);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_EDIT', #environment)")
    public void enableProjectDeployment(
        long workspaceId, Environment environment, long projectDeploymentId, boolean enable) {

        ProjectDeployment projectDeployment = getEnvironmentProjectDeployment(
            workspaceId, environment, projectDeploymentId);

        if (projectDeployment.isEnabled() == enable) {
            return;
        }

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, enable);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_VIEW', #environment)")
    @Transactional(readOnly = true)
    public ProjectDeploymentDTO getProjectDeployment(
        long workspaceId, Environment environment, long projectDeploymentId) {

        getEnvironmentProjectDeployment(workspaceId, environment, projectDeploymentId);

        return projectDeploymentFacade.getProjectDeployment(projectDeploymentId);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_VIEW', #environment)")
    @Transactional(readOnly = true)
    public List<ProjectDeploymentDTO> getProjectDeployments(
        long workspaceId, Environment environment, @Nullable Long projectId) {

        return projectDeploymentFacade.getWorkspaceProjectDeployments(
            workspaceId, (long) environment.ordinal(), projectId, null, true);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_CREATE', #environment)")
    public void updateProjectDeploymentVersion(
        long workspaceId, Environment environment, long projectDeploymentId, int projectVersion,
        List<WorkflowConfigurationDTO> workflowConfigurations) {

        ProjectDeployment projectDeployment = getEnvironmentProjectDeployment(
            workspaceId, environment, projectDeploymentId);

        long projectId = Objects.requireNonNull(projectDeployment.getProjectId());

        resolvePublishedProjectVersion(getWorkspaceProject(workspaceId, projectId), projectVersion);

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        ProjectDeploymentDTO.Builder builder = ProjectDeploymentDTO.builder();

        projectDeploymentFacade.updateProjectDeployment(
            builder
                .description(projectDeploymentDTO.description())
                .enabled(projectDeploymentDTO.enabled())
                .environment(environment)
                .id(projectDeploymentId)
                .name(projectDeploymentDTO.name())
                .projectDeploymentWorkflows(
                    toProjectDeploymentWorkflows(
                        workspaceId, environment, projectId, projectVersion,
                        projectDeploymentDTO.projectDeploymentWorkflows(), workflowConfigurations))
                .projectId(projectId)
                .projectVersion(projectVersion)
                .tags(projectDeploymentDTO.tags())
                .version(projectDeploymentDTO.version())
                .build());
    }

    private void checkConnections(
        long workspaceId, Environment environment, List<WorkflowConfigurationDTO> workflowConfigurations) {

        List<Long> connectionIds = workflowConfigurations.stream()
            .map(WorkflowConfigurationDTO::connections)
            .flatMap(List::stream)
            .map(ProjectDeploymentWorkflowConnection::getConnectionId)
            .toList();

        if (connectionIds.isEmpty()) {
            return;
        }

        Set<Long> environmentConnectionIds = new HashSet<>(
            workspaceConnectionFacade.getConnectionIds(workspaceId, environment.ordinal()));

        for (Long connectionId : connectionIds) {
            if (!environmentConnectionIds.contains(connectionId)) {
                throw new NotFoundException(
                    "Connection id=%s is not in this workspace and environment".formatted(connectionId),
                    EnvironmentResourceErrorType.CONNECTION_NOT_FOUND);
            }
        }
    }

    private ProjectDeployment getEnvironmentProjectDeployment(
        long workspaceId, Environment environment, long projectDeploymentId) {

        Optional<ProjectDeployment> projectDeploymentOptional = projectDeploymentService.fetchProjectDeployment(
            projectDeploymentId);

        return projectDeploymentOptional
            .map(ProjectDeployment::getProjectId)
            .map(projectId -> projectDeploymentService.getProjectDeployments(
                false, environment, projectId, null, workspaceId))
            .flatMap(projectDeployments -> projectDeployments.stream()
                .filter(projectDeployment -> Objects.equals(projectDeployment.getId(), projectDeploymentId))
                .findFirst())
            .orElseThrow(() -> new NotFoundException(
                "Project deployment id=%s is not in this workspace and environment".formatted(projectDeploymentId),
                EnvironmentResourceErrorType.PROJECT_DEPLOYMENT_NOT_FOUND));
    }

    private Project getWorkspaceProject(long workspaceId, long projectId) {
        Optional<Project> projectOptional = projectService.fetchProject(projectId);

        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        return projectOptional
            .filter(project -> Objects.equals(project.getWorkspaceId(), workspaceId))
            .filter(project -> !ownedProjectIds.contains(projectId))
            .orElseThrow(() -> new NotFoundException(
                "Project id=%s is not in this workspace".formatted(projectId),
                EnvironmentResourceErrorType.PROJECT_NOT_FOUND));
    }

    private static int resolvePublishedProjectVersion(Project project, @Nullable Integer projectVersion) {
        List<ProjectVersion> projectVersions = project.getProjectVersions();

        return projectVersions.stream()
            .filter(curProjectVersion -> curProjectVersion.getStatus() == Status.PUBLISHED)
            .map(ProjectVersion::getVersion)
            .filter(version -> projectVersion == null || Objects.equals(version, projectVersion))
            .max(Comparator.naturalOrder())
            .orElseThrow(() -> new ConfigurationException(
                projectVersion == null
                    ? "Project id=%s has no published version".formatted(project.getId())
                    : "Project id=%s has no published version %s".formatted(project.getId(), projectVersion),
                EnvironmentResourceErrorType.PROJECT_VERSION_NOT_PUBLISHED));
    }

    private ProjectDeploymentWorkflowDTO toProjectDeploymentWorkflow(
        ProjectWorkflow projectWorkflow, @Nullable ProjectDeploymentWorkflowDTO deployedWorkflow,
        @Nullable WorkflowConfigurationDTO workflowConfiguration) {

        String workflowId = projectWorkflow.getWorkflowId();
        Map<String, ?> inputs = Map.of();
        List<ProjectDeploymentWorkflowConnection> connections = List.of();

        if (workflowConfiguration != null) {
            inputs = workflowConfiguration.inputs();
            connections = workflowConfiguration.connections();
        } else if (deployedWorkflow != null) {
            inputs = deployedWorkflow.inputs();
            connections = deployedWorkflow.connections();
        }

        boolean keepDisabled = workflowConfiguration == null && deployedWorkflow != null && !deployedWorkflow.enabled();

        boolean enabled = !keepDisabled &&
            !workflowConfigurationChecker.requiresConfiguration(workflowId, inputs, connections);

        return new ProjectDeploymentWorkflowDTO(
            connections, null, null, inputs, enabled, null, null, null, null, null, null, null, null, 0, workflowId,
            projectWorkflow.getUuidAsString());
    }

    private List<ProjectDeploymentWorkflowDTO> toProjectDeploymentWorkflows(
        long workspaceId, Environment environment, long projectId, int projectVersion,
        List<ProjectDeploymentWorkflowDTO> deployedWorkflows, List<WorkflowConfigurationDTO> workflowConfigurations) {

        checkConnections(workspaceId, environment, workflowConfigurations);

        Map<String, WorkflowConfigurationDTO> workflowConfigurationMap = new HashMap<>();

        for (WorkflowConfigurationDTO workflowConfiguration : workflowConfigurations) {
            workflowConfigurationMap.put(workflowConfiguration.workflowUuid(), workflowConfiguration);
        }

        Map<String, ProjectDeploymentWorkflowDTO> deployedWorkflowMap = new HashMap<>();

        for (ProjectDeploymentWorkflowDTO deployedWorkflow : deployedWorkflows) {
            deployedWorkflowMap.put(deployedWorkflow.workflowUuid(), deployedWorkflow);
        }

        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflows = new ArrayList<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            String workflowUuid = projectWorkflow.getUuidAsString();

            projectDeploymentWorkflows.add(
                toProjectDeploymentWorkflow(
                    projectWorkflow, deployedWorkflowMap.get(workflowUuid),
                    workflowConfigurationMap.remove(workflowUuid)));
        }

        if (!workflowConfigurationMap.isEmpty()) {
            throw new NotFoundException(
                "Project id=%s has no workflow %s in version %s".formatted(
                    projectId, String.join(", ", workflowConfigurationMap.keySet()), projectVersion),
                EnvironmentResourceErrorType.WORKFLOW_NOT_FOUND);
        }

        return projectDeploymentWorkflows;
    }
}
