/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component("appProjectAccess")
@ConditionalOnEEVersion
public class AppProjectAccess {

    public static final String INACCESSIBLE_APP = "an app you cannot access";

    private static final String AGENT_VIEW = "AGENT_VIEW";

    private final AppInstanceService appInstanceService;
    private final AppProjectVisibility appProjectVisibility;
    private final AppService appService;
    private final PermissionService permissionService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    public AppProjectAccess(
        AppInstanceService appInstanceService, AppProjectVisibility appProjectVisibility, AppService appService,
        PermissionService permissionService, ProjectDeploymentService projectDeploymentService,
        ProjectService projectService) {

        this.appInstanceService = appInstanceService;
        this.appProjectVisibility = appProjectVisibility;
        this.appService = appService;
        this.permissionService = permissionService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectService = projectService;
    }

    public boolean checkAppAccess(long appId) {
        if (!isAppAccessible(appId)) {
            throw new ConfigurationException("App %s not found".formatted(appId), AppErrorType.APP_NOT_FOUND);
        }

        return true;
    }

    public boolean checkAppInstanceAccess(long appInstanceId) {
        boolean accessible = appInstanceService.fetchAppInstance(appInstanceId)
            .filter(this::isAppInstanceAccessible)
            .isPresent();

        if (!accessible) {
            throw new ConfigurationException(
                "App instance %s not found".formatted(appInstanceId), AppErrorType.APP_INSTANCE_NOT_FOUND);
        }

        return true;
    }

    public boolean checkProjectAccess(long projectId) {
        if (!isProjectAccessible(projectId)) {
            throw new ConfigurationException(
                "Project %s not found".formatted(projectId), AppErrorType.APP_PROJECT_NOT_FOUND);
        }

        return true;
    }

    public boolean checkProjectDeploymentAccess(long projectDeploymentId) {
        boolean accessible = projectDeploymentService.fetchProjectDeployment(projectDeploymentId)
            .map(ProjectDeployment::getProjectId)
            .filter(this::isProjectAccessible)
            .isPresent();

        if (!accessible) {
            throw new ConfigurationException(
                "Project deployment %s not found".formatted(projectDeploymentId), AppErrorType.APP_PROJECT_NOT_FOUND);
        }

        return true;
    }

    public boolean isAppManageableInDevelopment(long appId) {
        return permissionService.hasResourceScopeInEnvironment(
            appId, "App", "APP_MANAGE", Environment.DEVELOPMENT);
    }

    public List<App> filterAccessible(long workspaceId, Collection<App> apps) {
        List<Long> projectIds = apps.stream()
            .map(App::getProjectId)
            .distinct()
            .toList();

        if (projectIds.isEmpty()) {
            return List.of();
        }

        Set<Long> visibleProjectIds = appProjectVisibility.getVisibleProjectIds(
            workspaceId, projectService.getProjects(projectIds));

        return apps.stream()
            .filter(app -> visibleProjectIds.contains(app.getProjectId()))
            .toList();
    }

    public boolean isAgentVisible(Project project) {
        return isProjectAccessible(project) &&
            permissionService.hasWorkspaceScopeForProject(project.getId(), AGENT_VIEW);
    }

    public boolean isAppAccessible(long appId) {
        return appService.fetchApp(appId)
            .map(App::getProjectId)
            .filter(this::isProjectAccessible)
            .isPresent();
    }

    public boolean isAppInstanceAccessible(AppInstance appInstance) {
        return appService.fetchApp(appInstance.getAppId())
            .map(App::getProjectId)
            .filter(this::isProjectAccessible)
            .isPresent();
    }

    public boolean isProjectAccessible(Project project) {
        if (permissionService.isAuthorizationSkipped()) {
            return true;
        }

        long workspaceId = project.getWorkspaceId();

        Set<String> workspaceScopes = permissionService.getMyWorkspaceScopes(workspaceId);

        if (workspaceScopes.isEmpty()) {
            return false;
        }

        Set<Long> visibleProjectIds = appProjectVisibility.getVisibleProjectIds(workspaceId, List.of(project));

        return visibleProjectIds.contains(project.getId());
    }

    private boolean isProjectAccessible(long projectId) {
        return projectService.fetchProject(projectId)
            .filter(this::isProjectAccessible)
            .isPresent();
    }
}
