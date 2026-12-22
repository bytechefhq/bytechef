/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.exception.EnvironmentResourceErrorType;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class EnvironmentProjectFacadeImpl implements EnvironmentProjectFacade {

    private final ProjectCodeWorkflowService projectCodeWorkflowService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectFacade projectFacade;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowFacade projectWorkflowFacade;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public EnvironmentProjectFacadeImpl(
        ProjectCodeWorkflowService projectCodeWorkflowService, ProjectDeploymentService projectDeploymentService,
        ProjectFacade projectFacade, ProjectOwnershipService projectOwnershipService, ProjectService projectService,
        ProjectWorkflowFacade projectWorkflowFacade, ProjectWorkflowService projectWorkflowService) {

        this.projectCodeWorkflowService = projectCodeWorkflowService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectFacade = projectFacade;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowFacade = projectWorkflowFacade;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_DELETE')")
    public void deleteProject(long workspaceId, Environment environment, long projectId) {
        checkWorkspaceProject(workspaceId, projectId);

        List<ProjectDeployment> projectDeployments = projectDeploymentService.getAllProjectDeployments(projectId);

        Set<Environment> otherEnvironments = projectDeployments.stream()
            .map(ProjectDeployment::getEnvironment)
            .filter(deploymentEnvironment -> deploymentEnvironment != environment)
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(Environment.class)));

        if (!otherEnvironments.isEmpty()) {
            throw new ConfigurationException(
                "Project id=%s is deployed to %s, which this API key cannot change. Delete those deployments first"
                    .formatted(projectId, toNames(otherEnvironments)),
                EnvironmentResourceErrorType.PROJECT_DEPLOYED_ELSEWHERE);
        }

        projectFacade.deleteProject(projectId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_DELETE')")
    public void deleteWorkflow(long workspaceId, String workflowId) {
        Optional<ProjectWorkflow> projectWorkflowOptional = projectWorkflowService.fetchWorkflowProjectWorkflow(
            workflowId);

        ProjectWorkflow projectWorkflow = projectWorkflowOptional
            .filter(curProjectWorkflow -> isWorkspaceProject(workspaceId, curProjectWorkflow.getProjectId()))
            .orElseThrow(() -> new NotFoundException(
                "Workflow id=%s is not in this workspace".formatted(workflowId),
                EnvironmentResourceErrorType.WORKFLOW_NOT_FOUND));

        Project project = projectService.getProject(projectWorkflow.getProjectId());

        if (projectWorkflow.getProjectVersion() != project.getLastProjectVersion()) {
            throw new ConfigurationException(
                "Workflow id=%s belongs to the published version %s. Only workflows of the draft version can be deleted"
                    .formatted(workflowId, projectWorkflow.getProjectVersion()),
                EnvironmentResourceErrorType.WORKFLOW_NOT_DELETABLE);
        }

        List<Long> codeWorkflowProjectIds = projectCodeWorkflowService.getCodeWorkflowProjectIds();

        if (codeWorkflowProjectIds.contains(project.getId())) {
            throw new ConfigurationException(
                "Workflow id=%s comes from the source of a code project. Remove it from the source instead"
                    .formatted(workflowId),
                EnvironmentResourceErrorType.WORKFLOW_NOT_DELETABLE);
        }

        projectWorkflowFacade.deleteWorkflow(workflowId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public ProjectDTO getProject(long workspaceId, long projectId) {
        checkWorkspaceProject(workspaceId, projectId);

        return projectFacade.getProject(projectId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<ProjectWorkflowDTO> getProjectWorkflows(long workspaceId, long projectId) {
        checkWorkspaceProject(workspaceId, projectId);

        return projectWorkflowFacade.getProjectWorkflows(projectId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<ProjectDTO> getProjects(long workspaceId) {
        List<ProjectDTO> projectDTOs = projectFacade.getWorkspaceProjects(
            null, null, false, null, null, null, workspaceId);
        Set<Long> codeWorkflowProjectIds = Set.copyOf(projectCodeWorkflowService.getCodeWorkflowProjectIds());

        return projectDTOs.stream()
            .map(projectDTO -> projectDTO.withCodeWorkflow(codeWorkflowProjectIds.contains(projectDTO.id())))
            .toList();
    }

    private void checkWorkspaceProject(long workspaceId, long projectId) {
        if (!isWorkspaceProject(workspaceId, projectId)) {
            throw new NotFoundException(
                "Project id=%s is not in this workspace".formatted(projectId),
                EnvironmentResourceErrorType.PROJECT_NOT_FOUND);
        }
    }

    private boolean isWorkspaceProject(long workspaceId, long projectId) {
        Optional<Project> projectOptional = projectService.fetchProject(projectId);

        boolean workspaceProject = projectOptional
            .filter(project -> Objects.equals(project.getWorkspaceId(), workspaceId))
            .isPresent();

        if (!workspaceProject) {
            return false;
        }

        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        return ownedProjectIds.isEmpty();
    }

    private static String toNames(Set<Environment> environments) {
        return environments.stream()
            .map(Environment::name)
            .collect(Collectors.joining(", "));
    }
}
