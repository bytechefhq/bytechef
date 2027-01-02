/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.job.workspace;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceAccessor;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ProjectJobPrincipalWorkspaceAccessor implements JobPrincipalWorkspaceAccessor {

    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI2")
    public ProjectJobPrincipalWorkspaceAccessor(
        ProjectOwnershipService projectOwnershipService, ProjectService projectService) {

        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
    }

    @Override
    public @Nullable Long fetchJobPrincipalWorkspaceId(long jobPrincipalId) {
        Project project = projectService.getProjectDeploymentProject(jobPrincipalId);

        return project.getWorkspaceId();
    }

    @Override
    public @Nullable Long fetchWorkflowWorkspaceId(String workflowId) {
        Optional<Project> projectOptional = projectService.fetchWorkflowProject(workflowId);

        return projectOptional.map(Project::getWorkspaceId)
            .orElse(null);
    }

    @Override
    public boolean isEmbeddedJobPrincipal(long jobPrincipalId) {
        Set<Long> embeddedProjectDeploymentIds = projectOwnershipService.getOwnedProjectDeploymentIds(
            List.of(jobPrincipalId), ProjectDeploymentOwner.EMBEDDED);

        if (embeddedProjectDeploymentIds.contains(jobPrincipalId)) {
            return true;
        }

        return isEmbeddedProject(projectService.getProjectDeploymentProject(jobPrincipalId));
    }

    @Override
    public boolean isEmbeddedWorkflow(String workflowId) {
        Optional<Project> projectOptional = projectService.fetchWorkflowProject(workflowId);

        return projectOptional.map(this::isEmbeddedProject)
            .orElse(false);
    }

    private boolean isEmbeddedProject(Project project) {
        Set<Long> embeddedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(project.getId()), EnumSet.allOf(ProjectOwner.class));

        return !embeddedProjectIds.isEmpty();
    }
}
