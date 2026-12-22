/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.listener.ProjectDeploymentChange;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.AppReleaseQueue;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@Transactional
@ConditionalOnEEVersion
public class AppProjectDeployments {

    private static final String APP_DEPLOY = "APP_DEPLOY";
    private static final String PROJECT = "Project";

    private final AppAuditPublisher appAuditPublisher;
    private final AppInstanceClients appInstanceClients;
    private final AppInstanceService appInstanceService;
    private final AppNeedFillings appNeedFillings;
    private final AppPreviews appPreviews;
    private final AppReleaseQueue appReleaseQueue;
    private final AppRemover appRemover;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final PermissionService permissionService;
    private final ProjectOwnershipService projectOwnershipService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    AppProjectDeployments(
        AppAuditPublisher appAuditPublisher, AppInstanceClients appInstanceClients,
        AppInstanceService appInstanceService, AppNeedFillings appNeedFillings, AppPreviews appPreviews,
        AppReleaseQueue appReleaseQueue, AppRemover appRemover, AppService appService,
        AppVersionService appVersionService,
        PermissionService permissionService, ProjectOwnershipService projectOwnershipService,
        UserService userService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appInstanceClients = appInstanceClients;
        this.appInstanceService = appInstanceService;
        this.appNeedFillings = appNeedFillings;
        this.appPreviews = appPreviews;
        this.appReleaseQueue = appReleaseQueue;
        this.appRemover = appRemover;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.permissionService = permissionService;
        this.projectOwnershipService = projectOwnershipService;
        this.userService = userService;
    }

    public void applyChange(ProjectDeploymentChange change) {
        Long projectDeploymentId = change.projectDeploymentId();

        if (projectDeploymentId == null || isFeatureOwned(change.projectId())) {
            return;
        }

        List<AppVersion> appVersions = appVersionService.getProjectAppVersions(
            change.projectId(), change.newProjectVersion());

        for (AppVersion appVersion : appVersions) {
            long appId = appVersion.getAppId();

            if (appInstanceService.fetchAppInstance(appId, projectDeploymentId)
                .isEmpty()) {

                insertAppInstance(appService.getApp(appId), projectDeploymentId, change.environment());
            }
        }

        if (!Objects.equals(change.oldProjectVersion(), change.newProjectVersion())) {
            queueReleases(projectDeploymentId, appVersions);
        }
    }

    public Map<AppInstance, AppNeeds> checkAppDeploy(
        long projectId, @Nullable Integer oldProjectVersion, int newProjectVersion,
        @Nullable Long projectDeploymentId, Environment environment, @Nullable String environmentName) {

        if (Objects.equals(oldProjectVersion, newProjectVersion) || isFeatureOwned(projectId)) {
            return Map.of();
        }

        List<AppVersion> newAppVersions = appVersionService.getProjectAppVersions(projectId, newProjectVersion);

        if (isAppDeployMissing(projectId, getAppVersions(projectId, oldProjectVersion), newAppVersions, environment)) {
            throw new AccessDeniedException("Deploying a version with apps needs APP_DEPLOY");
        }

        if (projectDeploymentId == null) {
            return Map.of();
        }

        Map<Long, AppNeeds> newNeedsByAppId = new HashMap<>();

        newAppVersions.forEach(appVersion -> newNeedsByAppId.put(appVersion.getAppId(), appVersion.getNeeds()));

        List<String> problems = new ArrayList<>();
        Map<AppInstance, AppNeeds> confirmedAppInstances = new LinkedHashMap<>();

        for (AppInstance appInstance : appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId)) {
            AppNeeds needs = newNeedsByAppId.get(appInstance.getAppId());

            if (!appInstance.isEnabled() || needs == null) {
                continue;
            }

            List<String> missingNeeds = appNeedFillings.getMissingNeeds(appInstance, needs);

            if (missingNeeds.isEmpty()) {
                confirmedAppInstances.put(appInstance, needs);
            } else {
                App app = appService.getApp(appInstance.getAppId());

                problems.add("app '%s': %s".formatted(app.getName(), String.join(", ", missingNeeds)));
            }
        }

        if (!problems.isEmpty()) {
            String joinedProblems = String.join("; ", problems);

            throw new ConflictException(
                environmentName == null
                    ? "Apps that are switched on need what nobody with APP_MANAGE confirmed and filled here: " +
                        joinedProblems
                    : "Apps that are switched on in %s need what nobody with APP_MANAGE confirmed and filled there: %s"
                        .formatted(environmentName, joinedProblems),
                AppErrorType.APP_NEEDS_NOT_CONFIRMED);
        }

        return confirmedAppInstances;
    }

    public void checkChange(ProjectDeploymentChange change) {
        long projectId = change.projectId();

        if (isFeatureOwned(projectId)) {
            return;
        }

        Integer oldProjectVersion = change.oldProjectVersion();
        Long projectDeploymentId = change.projectDeploymentId();

        lockApps(projectId, oldProjectVersion, change.newProjectVersion(), projectDeploymentId);

        Map<AppInstance, AppNeeds> confirmedAppInstances = checkAppDeploy(
            projectId, oldProjectVersion, change.newProjectVersion(), projectDeploymentId, change.environment(),
            null);

        confirmedAppInstances.forEach(appNeedFillings::confirmFittingNeeds);
    }

    public void deleteProjectDeploymentApps(long projectDeploymentId) {
        List<AppInstance> appInstances = appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId);

        if (appInstances.isEmpty()) {
            return;
        }

        appService.lockApps(
            appInstances.stream()
                .map(AppInstance::getAppId)
                .sorted()
                .distinct()
                .toList());

        appInstances.stream()
            .map(AppInstance::getId)
            .sorted()
            .forEach(appInstanceService::lockAppInstance);

        List<AppInstance> lockedAppInstances = appInstanceService.getProjectDeploymentAppInstances(
            projectDeploymentId);

        if (lockedAppInstances.stream()
            .anyMatch(appInstance -> appInstance.isEnabled() && appInstance.isInVersion())) {

            throw new ConflictException(
                "Project deployment %s has an app that is switched on; switch it off first".formatted(
                    projectDeploymentId),
                AppErrorType.APP_SWITCHED_ON);
        }

        for (AppInstance appInstance : lockedAppInstances) {
            appRemover.deleteAppInstance(appInstance);
        }

        lockedAppInstances.stream()
            .map(AppInstance::getAppId)
            .distinct()
            .forEach(appRemover::deleteIfRemovedAndUnused);
    }

    public boolean isAppDeployMissing(
        long projectId, @Nullable Integer oldProjectVersion, int newProjectVersion, Environment environment) {

        return !Objects.equals(oldProjectVersion, newProjectVersion) && !isFeatureOwned(projectId) &&
            isAppDeployMissing(
                projectId, getAppVersions(projectId, oldProjectVersion),
                appVersionService.getProjectAppVersions(projectId, newProjectVersion), environment);
    }

    public boolean isFeatureOwned(long projectId) {
        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        return !ownedProjectIds.isEmpty();
    }

    private void insertAppInstance(App app, long projectDeploymentId, Environment environment) {
        AppInstance appInstance = new AppInstance();

        AppHostingTarget hostingTarget =
            app.getKind() == AppKind.BYTECHEF ? AppHostingTarget.BYTECHEF : AppHostingTarget.SELF_HOSTED;

        appInstance.setAppId(app.getId());
        appInstance.setEnabled(false);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setOwnerUserId(getOwnerUserId(app));
        appInstance.setProjectDeploymentId(projectDeploymentId);
        appInstance.setUserAuthMode(
            AppInstanceByteChefRules.resolveDefaultUserAuthMode(hostingTarget, appInstanceClients));
        appInstance.setVisibility(ResourceVisibility.WORKSPACE);

        AppInstance createdAppInstance = appInstanceService.create(appInstance);

        if (environment == Environment.DEVELOPMENT) {
            AppInstance preview = appPreviews.getPreview(app);

            appNeedFillings.copy(preview.getId(), createdAppInstance.getId());
        }

        appAuditPublisher.publish(
            AppAuditEvent.APP_INSTANCE_CREATED, app.getId(),
            Map.of("appInstanceId", createdAppInstance.getId(), "projectDeploymentId", projectDeploymentId));
    }

    private void queueReleases(long projectDeploymentId, List<AppVersion> appVersions) {
        Map<Long, AppVersion> appVersionsByAppId = new HashMap<>();

        appVersions.forEach(appVersion -> appVersionsByAppId.put(appVersion.getAppId(), appVersion));

        for (AppInstance appInstance : appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId)) {
            AppVersion appVersion = appVersionsByAppId.get(appInstance.getAppId());

            if (appInstance.isEnabled() && appInstance.isInVersion() && appVersion != null) {
                appReleaseQueue.queueIfNotOnline(appInstance, appVersion);
            } else {
                appReleaseQueue.cancelWaitingRelease(appInstance.getId());
            }
        }
    }

    private List<AppVersion> getAppVersions(long projectId, @Nullable Integer projectVersion) {
        if (projectVersion == null) {
            return List.of();
        }

        return appVersionService.getProjectAppVersions(projectId, projectVersion);
    }

    private boolean isAppDeployMissing(
        long projectId, List<AppVersion> oldAppVersions, List<AppVersion> newAppVersions, Environment environment) {

        if (oldAppVersions.isEmpty() && newAppVersions.isEmpty()) {
            return false;
        }

        return !permissionService.hasResourceScopeInEnvironment(projectId, PROJECT, APP_DEPLOY, environment);
    }

    private void lockApps(
        long projectId, @Nullable Integer oldProjectVersion, int newProjectVersion,
        @Nullable Long projectDeploymentId) {

        List<AppInstance> appInstances = projectDeploymentId == null
            ? List.of() : appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId);

        Set<Long> appIds = new TreeSet<>();

        getAppVersions(projectId, oldProjectVersion).forEach(appVersion -> appIds.add(appVersion.getAppId()));
        appVersionService.getProjectAppVersions(projectId, newProjectVersion)
            .forEach(appVersion -> appIds.add(appVersion.getAppId()));
        appInstances.forEach(appInstance -> appIds.add(appInstance.getAppId()));

        if (appIds.isEmpty()) {
            return;
        }

        appService.lockApps(appIds);

        appInstances.stream()
            .map(AppInstance::getId)
            .sorted()
            .forEach(appInstanceService::lockAppInstance);
    }

    private long getOwnerUserId(App app) {
        return userService.fetchCurrentUser()
            .map(User::getId)
            .orElse(app.getOwnerUserId());
    }
}
