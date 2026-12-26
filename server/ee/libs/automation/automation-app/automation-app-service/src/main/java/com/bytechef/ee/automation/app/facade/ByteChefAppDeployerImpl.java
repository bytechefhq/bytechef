/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizer;
import com.bytechef.ee.automation.app.deployment.ByteChefAppBindingSets;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
public class ByteChefAppDeployerImpl implements ByteChefAppDeployer {

    private final AppDeploymentService appDeploymentService;
    private final AppDeploymentSynchronizer appDeploymentSynchronizer;
    private final AppInstanceService appInstanceService;
    private final AppVersionService appVersionService;
    private final ByteChefAppBindingSets byteChefAppBindingSets;

    @SuppressFBWarnings("EI")
    public ByteChefAppDeployerImpl(
        AppDeploymentService appDeploymentService, AppDeploymentSynchronizer appDeploymentSynchronizer,
        AppInstanceService appInstanceService, AppVersionService appVersionService,
        ByteChefAppBindingSets byteChefAppBindingSets) {

        this.appDeploymentService = appDeploymentService;
        this.appDeploymentSynchronizer = appDeploymentSynchronizer;
        this.appInstanceService = appInstanceService;
        this.appVersionService = appVersionService;
        this.byteChefAppBindingSets = byteChefAppBindingSets;
    }

    @Override
    public void checkBindingsUnchanged(
        AppInstance appInstance, AppVersion appVersion, String appInstanceLabel, String recovery) {

        List<String> differences = ByteChefAppBindingSets.differences(
            ByteChefAppBindingSets.getBindingSet(appVersion), byteChefAppBindingSets.of(appInstance));

        if (!differences.isEmpty()) {
            throw new ConfigurationException(
                "The bindings of %s differ from those of version '%s': %s. %s".formatted(
                    appInstanceLabel, appVersion.getName(), String.join(", ", differences), recovery),
                AppErrorType.APP_BINDINGS_CHANGED);
        }
    }

    @Override
    public void checkPublished(AppInstance appInstance, AppVersion appVersion) {
        long appInstanceId = appInstance.getId();
        long appVersionId = appVersion.getId();

        if (!Objects.equals(appVersion.getAppId(), appInstance.getAppId())) {
            throw new ConfigurationException(
                "App version %s not found".formatted(appVersionId), AppErrorType.APP_VERSION_NOT_FOUND);
        }

        if (appVersion.getSourceFile() == null) {
            throw new ConfigurationException(
                "App version %s has no source".formatted(appVersionId), AppErrorType.SOURCE_FILE_NOT_FOUND);
        }

        if (appVersion.getSourceHash() == null) {
            throw new ConfigurationException(
                "The stored source of app version %s does not match its published hash".formatted(appVersionId),
                AppErrorType.SOURCE_CHANGED);
        }

        if (!appDeploymentService.hasReadyAppDeployment(appInstanceId, appVersionId)) {
            throw new ConfigurationException(
                "App version %s was never deployed to app instance %s".formatted(appVersionId, appInstanceId),
                AppErrorType.APP_VERSION_NOT_FOUND);
        }
    }

    @Override
    public AppDeploymentDTO deploy(AppInstance appInstance, AppVersion appVersion) {
        return deploy(appInstance, appVersion, Map.of());
    }

    @Override
    public AppDeploymentDTO rollback(long appInstanceId, long appVersionId) {
        appInstanceService.lockAppInstance(appInstanceId);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppInstanceStatusChecks.checkNotTerminated(appInstance);

        AppVersion appVersion = appVersionService.getAppVersion(appVersionId);

        checkPublished(appInstance, appVersion);
        checkBindingsUnchanged(
            appInstance, appVersion, "app instance " + appInstanceId, getRollbackRecovery(appInstance, appVersion));

        return deploy(appInstance, appVersion, Map.of(AppDeploymentSynchronizer.ROLLBACK, true));
    }

    private static String getRollbackRecovery(AppInstance appInstance, AppVersion appVersion) {
        if (appInstance.getEnvironment() == Environment.DEVELOPMENT) {
            return "Restore the bindings and roll back again, or publish a new version";
        }

        return ("Restore the bindings in Development and promote version '%s' again, or publish a new version there "
            + "and promote it").formatted(appVersion.getName());
    }

    private AppDeploymentDTO deploy(AppInstance appInstance, AppVersion appVersion, Map<String, ?> metadata) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstance.getId());
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setMetadata(metadata);
        appDeployment.setProvider(AppDeploymentProviderType.BYTECHEF);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        AppDeployment createdAppDeployment = appDeploymentService.create(appDeployment);

        appDeploymentSynchronizer.markCurrent(appInstance.getAppId(), createdAppDeployment, appVersion);

        return AppDeploymentDTO.of(createdAppDeployment, AppVersionDTO.of(appVersion), true);
    }
}
