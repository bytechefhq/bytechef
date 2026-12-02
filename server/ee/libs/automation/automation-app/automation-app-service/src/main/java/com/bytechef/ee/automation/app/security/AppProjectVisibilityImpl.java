/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * The one test of which projects the caller may see when binding their workflows and API collections to an app
 * instance.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppProjectVisibilityImpl implements AppProjectVisibility {

    private static final String PROJECT = "Project";

    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectService projectService;
    private final ResourceVisibilityResolver resourceVisibilityResolver;

    @SuppressFBWarnings("EI")
    public AppProjectVisibilityImpl(
        ProjectDeploymentService projectDeploymentService, ProjectService projectService,
        ResourceVisibilityResolver resourceVisibilityResolver) {

        this.projectDeploymentService = projectDeploymentService;
        this.projectService = projectService;
        this.resourceVisibilityResolver = resourceVisibilityResolver;
    }

    /**
     * @throws ConfigurationException with {@code APP_WORKFLOW_NOT_BINDABLE} when the deployment or its project does not
     *                                exist or the caller cannot see the project
     */
    @Override
    public void checkProjectVisible(AppInstance appInstance, long projectDeploymentId) {
        Optional<ProjectDeployment> projectDeployment =
            projectDeploymentService.fetchProjectDeployment(projectDeploymentId);

        Optional<Project> project = projectDeployment.flatMap(
            fetchedProjectDeployment -> projectService.fetchProject(fetchedProjectDeployment.getProjectId()));

        if (project.isEmpty() || !isVisible(appInstance.getWorkspaceId(), project.get())) {
            throw new ConfigurationException(
                "Project deployment %s cannot be bound to app instance %s".formatted(
                    projectDeploymentId, appInstance.getId()),
                AppErrorType.APP_WORKFLOW_NOT_BINDABLE);
        }
    }

    /**
     * The ids of the given projects of the workspace whose visibility admits the caller.
     */
    @Override
    public Set<Long> getVisibleProjectIds(long workspaceId, List<Project> projects) {
        if (projects.isEmpty()) {
            return Set.of();
        }

        return resourceVisibilityResolver.filterVisibleIds(
            PROJECT, workspaceId,
            projects.stream()
                .map(project -> new VisibilityRecord(project.getId(), project.getVisibility(), project.getCreatedBy()))
                .distinct()
                .toList());
    }

    @Override
    public boolean isVisible(long workspaceId, Project project) {
        Set<Long> visibleProjectIds = getVisibleProjectIds(workspaceId, List.of(project));

        return visibleProjectIds.contains(project.getId());
    }
}
