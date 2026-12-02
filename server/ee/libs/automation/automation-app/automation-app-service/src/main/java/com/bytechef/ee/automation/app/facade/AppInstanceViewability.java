/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * The one place that decides which app instances a caller may see in a list: an instance passes when its visibility
 * admits the caller and the caller holds {@code APP_VIEW} in the instance's workspace and environment. Every list that
 * returns instances goes through it, so the by-id guard and the lists cannot drift apart.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AppInstanceViewability {

    private static final String APP_INSTANCE = "AppInstance";
    private static final String APP_VIEW = "APP_VIEW";

    private final PermissionService permissionService;
    private final ResourceVisibilityResolver resourceVisibilityResolver;

    @SuppressFBWarnings("EI")
    AppInstanceViewability(
        PermissionService permissionService, ResourceVisibilityResolver resourceVisibilityResolver) {

        this.permissionService = permissionService;
        this.resourceVisibilityResolver = resourceVisibilityResolver;
    }

    /**
     * The ids of the given instances of the workspace whose visibility admits the caller. Instances of other workspaces
     * are not considered.
     */
    Set<Long> getVisibleIds(long workspaceId, List<AppInstance> appInstances) {
        List<AppInstance> workspaceAppInstances = appInstances.stream()
            .filter(appInstance -> Objects.equals(appInstance.getWorkspaceId(), workspaceId))
            .toList();

        if (workspaceAppInstances.isEmpty()) {
            return Set.of();
        }

        return resourceVisibilityResolver.filterVisibleIds(
            APP_INSTANCE, workspaceId,
            workspaceAppInstances.stream()
                .map(appInstance -> new VisibilityRecord(
                    appInstance.getId(), appInstance.getVisibility(), appInstance.getCreatedBy()))
                .toList());
    }

    /**
     * The ids of the given instances of the workspace the caller may see: visible, and in an environment where the
     * caller holds {@code APP_VIEW}. Instances of other workspaces are not considered.
     */
    Set<Long> getViewableIds(long workspaceId, List<AppInstance> appInstances) {
        Set<Long> visibleAppInstanceIds = getVisibleIds(workspaceId, appInstances);

        if (visibleAppInstanceIds.isEmpty()) {
            return Set.of();
        }

        Map<Environment, Boolean> viewableEnvironments = new EnumMap<>(Environment.class);

        return appInstances.stream()
            .filter(appInstance -> visibleAppInstanceIds.contains(appInstance.getId()))
            .filter(appInstance -> viewableEnvironments.computeIfAbsent(
                appInstance.getEnvironment(),
                environment -> permissionService.hasWorkspaceScope(workspaceId, APP_VIEW, environment)))
            .map(AppInstance::getId)
            .collect(Collectors.toSet());
    }

    /**
     * The given instances the caller may see, whichever workspaces they live in.
     */
    List<AppInstance> filterViewable(List<AppInstance> appInstances) {
        Map<Long, List<AppInstance>> appInstancesByWorkspaceId = appInstances.stream()
            .collect(Collectors.groupingBy(AppInstance::getWorkspaceId));

        Set<Long> viewableAppInstanceIds = appInstancesByWorkspaceId.entrySet()
            .stream()
            .flatMap(entry -> getViewableIds(entry.getKey(), entry.getValue()).stream())
            .collect(Collectors.toSet());

        return appInstances.stream()
            .filter(appInstance -> viewableAppInstanceIds.contains(appInstance.getId()))
            .toList();
    }
}
