/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.workflow;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.app.security.AppProjectVisibility;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * The one list of API collections the caller may bind to an app instance of a workspace and environment: bindable
 * there, deployed, and of a project the caller can see.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppBindableApiCollections {

    private final AppApiCollectionResolver appApiCollectionResolver;
    private final AppProjectVisibility appProjectVisibility;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    public AppBindableApiCollections(
        AppApiCollectionResolver appApiCollectionResolver, AppProjectVisibility appProjectVisibility,
        ProjectDeploymentService projectDeploymentService, ProjectService projectService) {

        this.appApiCollectionResolver = appApiCollectionResolver;
        this.appProjectVisibility = appProjectVisibility;
        this.projectDeploymentService = projectDeploymentService;
        this.projectService = projectService;
    }

    public List<BindableApiCollection> getVisibleBindableApiCollections(long workspaceId, Environment environment) {
        List<BindableApiCollection> bindableApiCollections = new ArrayList<>();

        for (ApiCollection apiCollection : appApiCollectionResolver.getBindableApiCollections(
            workspaceId, environment)) {

            Optional<ProjectDeployment> projectDeployment = fetchProjectDeployment(apiCollection);

            Optional<Project> project = projectDeployment.flatMap(
                curProjectDeployment -> projectService.fetchProject(curProjectDeployment.getProjectId()));

            if (projectDeployment.isPresent() && project.isPresent()) {
                bindableApiCollections.add(
                    new BindableApiCollection(apiCollection, projectDeployment.get(), project.get()));
            }
        }

        if (bindableApiCollections.isEmpty()) {
            return List.of();
        }

        Set<Long> visibleProjectIds = appProjectVisibility.getVisibleProjectIds(
            workspaceId, bindableApiCollections.stream()
                .map(BindableApiCollection::project)
                .toList());

        return bindableApiCollections.stream()
            .filter(bindableApiCollection -> {
                Project project = bindableApiCollection.project();

                return visibleProjectIds.contains(project.getId());
            })
            .toList();
    }

    private Optional<ProjectDeployment> fetchProjectDeployment(ApiCollection apiCollection) {
        Long projectDeploymentId = apiCollection.getProjectDeploymentId();

        if (projectDeploymentId == null) {
            return Optional.empty();
        }

        return projectDeploymentService.fetchProjectDeployment(projectDeploymentId);
    }

    @SuppressFBWarnings("EI")
    public record BindableApiCollection(
        ApiCollection apiCollection, ProjectDeployment projectDeployment, Project project) {
    }
}
