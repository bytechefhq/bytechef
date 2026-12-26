/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.reach;

import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppLiveVersions {

    private final AppDeploymentService appDeploymentService;
    private final AppVersionService appVersionService;

    @SuppressFBWarnings("EI")
    public AppLiveVersions(AppDeploymentService appDeploymentService, AppVersionService appVersionService) {
        this.appDeploymentService = appDeploymentService;
        this.appVersionService = appVersionService;
    }

    public Optional<AppDeployment> fetchOnlineAppDeployment(AppInstance appInstance) {
        Long currentAppDeploymentId = appInstance.getCurrentAppDeploymentId();

        if (currentAppDeploymentId == null) {
            return Optional.empty();
        }

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(currentAppDeploymentId);

        if (!Objects.equals(appDeployment.getAppInstanceId(), appInstance.getId()) ||
            appDeployment.getStatus() != AppDeploymentStatus.READY) {

            return Optional.empty();
        }

        return Optional.of(appDeployment);
    }

    public List<AppVersion> getLiveAppVersions(AppInstance appInstance) {
        Integer projectVersion = appInstance.getProjectVersion();

        if (projectVersion == null) {
            return List.of();
        }

        Optional<AppVersion> deployedAppVersion = appVersionService.fetchAppVersion(
            appInstance.getAppId(), projectVersion);

        if (deployedAppVersion.isEmpty()) {
            return List.of();
        }

        if (appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF ||
            appInstance.getDeploymentConnectionId() == null) {

            return List.of(deployedAppVersion.get());
        }

        Map<Long, AppVersion> liveAppVersions = new LinkedHashMap<>();

        AppVersion onlineAppVersion = fetchOnlineAppDeployment(appInstance)
            .map(appDeployment -> appVersionService.getAppVersion(appDeployment.getAppVersionId()))
            .orElse(deployedAppVersion.get());

        liveAppVersions.put(onlineAppVersion.getId(), onlineAppVersion);

        appDeploymentService.fetchStartedAppDeployment(appInstance.getId())
            .map(appDeployment -> appVersionService.getAppVersion(appDeployment.getAppVersionId()))
            .ifPresent(appVersion -> liveAppVersions.put(appVersion.getId(), appVersion));

        return List.copyOf(liveAppVersions.values());
    }
}
