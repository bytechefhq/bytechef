/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppInstancePromotionPreconditions {

    public static final String APP_VERSION_ID_PARAMETER = "appVersionId";

    private static final String CONNECTION = "Connection";
    private static final String CONNECTION_EDIT = "CONNECTION_EDIT";
    private static final String TARGET_CONNECTION_ID = "targetConnectionId";

    private final AppConnectionService appConnectionService;
    private final AppDeploymentService appDeploymentService;
    private final AppInstanceService appInstanceService;
    private final AppVersionService appVersionService;
    private final PermissionService permissionService;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionPreconditions(
        AppConnectionService appConnectionService, AppDeploymentService appDeploymentService,
        AppInstanceService appInstanceService, AppVersionService appVersionService,
        PermissionService permissionService) {

        this.appConnectionService = appConnectionService;
        this.appDeploymentService = appDeploymentService;
        this.appInstanceService = appInstanceService;
        this.appVersionService = appVersionService;
        this.permissionService = permissionService;
    }

    public void checkConnectionEdit(AppInstancePromotionPlan appInstancePromotionPlan, @Nullable AppInstance target) {
        Set<Long> connectionIds = new TreeSet<>();
        Set<Long> widenedTargetBindingIds = new LinkedHashSet<>();

        for (PlannedChange plannedChange : appInstancePromotionPlan.changes()) {
            ChangeClass changeClass = plannedChange.changeClass();

            if (changeClass != ChangeClass.WIDENING && changeClass != ChangeClass.RETARGET) {
                continue;
            }

            Map<String, ?> applyData = plannedChange.applyData();

            if (applyData.get(TARGET_CONNECTION_ID) instanceof Number targetConnectionId) {
                connectionIds.add(targetConnectionId.longValue());
            }

            Long bindingId = plannedChange.bindingId();

            if (changeClass == ChangeClass.WIDENING && bindingId != null && isConnectionBindingPart(plannedChange)) {
                widenedTargetBindingIds.add(bindingId);
            }
        }

        if (target != null && !widenedTargetBindingIds.isEmpty()) {
            for (AppConnection targetBinding : appConnectionService.getBindings(target.getId())) {
                if (widenedTargetBindingIds.contains(targetBinding.getId())) {
                    connectionIds.add(targetBinding.getConnectionId());
                }
            }
        }

        for (long connectionId : connectionIds) {
            if (!permissionService.hasResourceScope(connectionId, CONNECTION, CONNECTION_EDIT)) {
                throw new AccessDeniedException("Access Denied");
            }
        }
    }

    public AppInstance loadSource(long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {
        AppInstance source = appInstanceService.getAppInstance(sourceId);

        Environment environment = source.getEnvironment();

        if (environment != sourceEnvironment) {
            throw new ConfigurationException(
                "App instance id=%s is in %s, not in %s".formatted(sourceId, environment, sourceEnvironment),
                EnvironmentPromotionErrorType.SOURCE_ENVIRONMENT_MISMATCH);
        }

        if (environment == targetEnvironment) {
            throw new ConfigurationException(
                "App instance id=%s is already in %s".formatted(sourceId, targetEnvironment),
                EnvironmentPromotionErrorType.SAME_ENVIRONMENT);
        }

        if (source.getStatus() == AppInstanceStatus.TERMINATED) {
            throw new ConfigurationException(
                "App instance id=%s is terminated and cannot be promoted".formatted(sourceId),
                AppErrorType.APP_PROMOTION_TARGET_INVALID);
        }

        return source;
    }

    public AppVersion resolveAppVersion(AppInstance source, Map<String, String> parameters) {
        String appVersionIdParameter = parameters.get(APP_VERSION_ID_PARAMETER);

        if (appVersionIdParameter != null) {
            return getAppVersionOfApp(source, parseAppVersionId(appVersionIdParameter));
        }

        Long currentAppDeploymentId = source.getCurrentAppDeploymentId();

        if (currentAppDeploymentId == null) {
            throw new ConfigurationException(
                "App instance %s has no current deployment; pick the version to promote".formatted(source.getId()),
                AppErrorType.APP_PROMOTION_VERSION_REQUIRED);
        }

        AppDeployment currentAppDeployment = appDeploymentService.getAppDeployment(currentAppDeploymentId);

        return appVersionService.getAppVersion(currentAppDeployment.getAppVersionId());
    }

    private AppVersion getAppVersionOfApp(AppInstance source, long appVersionId) {
        AppVersion appVersion = appVersionService.getAppVersion(appVersionId);

        if (!Objects.equals(appVersion.getAppId(), source.getAppId())) {
            throw newAppVersionNotFoundException(appVersionId);
        }

        return appVersion;
    }

    private static boolean isConnectionBindingPart(PlannedChange plannedChange) {
        PromotionChange promotionChange = plannedChange.change();

        String assetType = promotionChange.assetType();

        return assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION_OPERATION) ||
            assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION_PROXY);
    }

    private static ConfigurationException newAppVersionNotFoundException(Object appVersionId) {
        return new ConfigurationException(
            "App version %s not found".formatted(appVersionId), AppErrorType.APP_VERSION_NOT_FOUND);
    }

    private static long parseAppVersionId(String appVersionIdParameter) {
        try {
            return Long.parseLong(appVersionIdParameter);
        } catch (NumberFormatException numberFormatException) {
            throw newAppVersionNotFoundException(appVersionIdParameter);
        }
    }
}
