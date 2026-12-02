/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.contributor;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlan;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlanner;
import com.bytechef.ee.automation.app.promotion.plan.ChangeClass;
import com.bytechef.ee.automation.app.promotion.plan.PlannedChange;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.configuration.promotion.connection.PromotionConnectionScope;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppInstancePromotionContributor implements EnvironmentPromotionContributor {

    public static final String APP_VERSION_ID_PARAMETER = "appVersionId";
    public static final String RESOURCE_TYPE = "APP_INSTANCE";

    private static final String CONNECTION = "Connection";
    private static final String CONNECTION_EDIT = "CONNECTION_EDIT";
    private static final String PROMOTION_IN_PROGRESS_WARNING = "A promotion of this instance is in progress";
    private static final String TARGET_CONNECTION_ID = "targetConnectionId";

    private final AppConnectionService appConnectionService;
    private final AppDeploymentService appDeploymentService;
    private final AppInstancePromotionPlanner appInstancePromotionPlanner;
    private final AppInstancePromotionService appInstancePromotionService;
    private final AppInstanceService appInstanceService;
    private final AppVersionService appVersionService;
    private final PermissionService permissionService;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionContributor(
        AppConnectionService appConnectionService, AppDeploymentService appDeploymentService,
        AppInstancePromotionPlanner appInstancePromotionPlanner,
        AppInstancePromotionService appInstancePromotionService, AppInstanceService appInstanceService,
        AppVersionService appVersionService, PermissionService permissionService) {

        this.appConnectionService = appConnectionService;
        this.appDeploymentService = appDeploymentService;
        this.appInstancePromotionPlanner = appInstancePromotionPlanner;
        this.appInstancePromotionService = appInstancePromotionService;
        this.appInstanceService = appInstanceService;
        this.appVersionService = appVersionService;
        this.permissionService = permissionService;
    }

    @Override
    public String getResourceType() {
        return RESOURCE_TYPE;
    }

    @Override
    public PlatformType getPlatformType() {
        return PlatformType.AUTOMATION;
    }

    @Override
    @PreAuthorize("@appInstancePromotionAuthorizer.canPreview(#sourceId, #targetEnvironment)")
    @Transactional(readOnly = true)
    public EnvironmentPromotionPreview preview(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        return previewSource(sourceId, sourceEnvironment, targetEnvironment, Map.of());
    }

    @Override
    @PreAuthorize("@appInstancePromotionAuthorizer.canPreview(#sourceId, #targetEnvironment)")
    @Transactional(readOnly = true)
    public EnvironmentPromotionPreview preview(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment, Map<String, String> parameters) {

        return previewSource(sourceId, sourceEnvironment, targetEnvironment, parameters);
    }

    @Override
    @PreAuthorize("@appInstancePromotionAuthorizer.canPromote(#sourceId, #targetEnvironment)")
    @Transactional
    public EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(
            getSourceConnectionIds(sourceId), connectionMappings);

        throw newPromoteUnsupportedException();
    }

    @Override
    @PreAuthorize("@appInstancePromotionAuthorizer.canPromote(#sourceId, #targetEnvironment)")
    @Transactional
    public EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash,
        Map<String, String> parameters) {

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(
            getSourceConnectionIds(sourceId), connectionMappings);

        throw newPromoteUnsupportedException();
    }

    private EnvironmentPromotionPreview previewSource(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment, Map<String, String> parameters) {

        AppInstance source = loadSource(sourceId, sourceEnvironment, targetEnvironment);

        AppVersion appVersion = resolveAppVersion(source, parameters);

        Optional<AppInstance> targetOptional =
            appInstanceService.fetchAppInstanceByLineage(source.getLineageUuid(), targetEnvironment);

        AppInstance target = targetOptional.orElse(null);

        AppInstancePromotionPlan appInstancePromotionPlan =
            appInstancePromotionPlanner.plan(source, target, targetEnvironment, appVersion, Map.of());

        checkConnectionEdit(appInstancePromotionPlan, target);

        List<String> warnings = new ArrayList<>(appInstancePromotionPlan.warnings());

        if (target != null && isDeploying(target)) {
            warnings.add(PROMOTION_IN_PROGRESS_WARNING);
        }

        return new EnvironmentPromotionPreview(
            RESOURCE_TYPE, sourceId, source.getEnvironment(), targetEnvironment,
            target == null ? null : target.getId(), target == null ? null : target.getName(),
            appInstancePromotionPlan.connections(), warnings, appInstancePromotionPlan.promotionChanges(),
            appInstancePromotionPlan.destructiveChangesHash());
    }

    private void checkConnectionEdit(AppInstancePromotionPlan appInstancePromotionPlan, @Nullable AppInstance target) {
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

    private Set<Long> getSourceConnectionIds(long sourceId) {
        Set<Long> sourceConnectionIds = new LinkedHashSet<>();

        for (AppConnection sourceBinding : appConnectionService.getBindings(sourceId)) {
            sourceConnectionIds.add(sourceBinding.getConnectionId());
        }

        return sourceConnectionIds;
    }

    private static boolean isConnectionBindingPart(PlannedChange plannedChange) {
        PromotionChange promotionChange = plannedChange.change();

        String assetType = promotionChange.assetType();

        return assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION_OPERATION) ||
            assetType.equals(AppInstancePromotionPlanner.APP_CONNECTION_PROXY);
    }

    private boolean isDeploying(AppInstance target) {
        Optional<AppInstancePromotion> openPromotion = appInstancePromotionService.fetchOpenPromotion(target.getId());

        return openPromotion
            .map(appInstancePromotion -> appInstancePromotion.getStatus() == AppInstancePromotionStatus.DEPLOYING)
            .orElse(false);
    }

    private AppInstance loadSource(long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {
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

        return source;
    }

    private AppVersion resolveAppVersion(AppInstance source, Map<String, String> parameters) {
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

    private static ConfigurationException newAppVersionNotFoundException(Object appVersionId) {
        return new ConfigurationException(
            "App version %s not found".formatted(appVersionId), AppErrorType.APP_VERSION_NOT_FOUND);
    }

    private static UnsupportedOperationException newPromoteUnsupportedException() {
        return new UnsupportedOperationException("Promoting an app instance is not supported yet");
    }

    private static long parseAppVersionId(String appVersionIdParameter) {
        try {
            return Long.parseLong(appVersionIdParameter);
        } catch (NumberFormatException numberFormatException) {
            throw newAppVersionNotFoundException(appVersionIdParameter);
        }
    }
}
