/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.contributor;

import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.promotion.apply.AppInstancePromotionApplier;
import com.bytechef.ee.automation.app.promotion.apply.AppInstancePromotionApplier.StepAResult;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlan;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlanner;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPreconditions;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.configuration.promotion.connection.PromotionConnectionScope;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    public static final String APP_VERSION_ID_PARAMETER = AppInstancePromotionPreconditions.APP_VERSION_ID_PARAMETER;
    public static final String CONNECTION_MAPPING_PARAMETER_PREFIX = "connectionMapping:";
    public static final String DEPLOYMENT_NOT_STARTED = "The deployment could not be started";
    public static final String RESOURCE_TYPE = "APP_INSTANCE";

    private static final String APP_INSTANCE_PAGE_PATH = "/automation/apps/instances/";
    private static final String PROMOTION_IN_PROGRESS_WARNING = "A promotion of this instance is in progress";

    private static final Logger log = LoggerFactory.getLogger(AppInstancePromotionContributor.class);

    private final AppConnectionService appConnectionService;
    private final AppDeploymentFacade appDeploymentFacade;
    private final AppInstancePromotionApplier appInstancePromotionApplier;
    private final AppInstancePromotionPlanner appInstancePromotionPlanner;
    private final AppInstancePromotionPreconditions appInstancePromotionPreconditions;
    private final AppInstancePromotionService appInstancePromotionService;
    private final AppInstanceService appInstanceService;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionContributor(
        AppConnectionService appConnectionService, AppDeploymentFacade appDeploymentFacade,
        AppInstancePromotionApplier appInstancePromotionApplier,
        AppInstancePromotionPlanner appInstancePromotionPlanner,
        AppInstancePromotionPreconditions appInstancePromotionPreconditions,
        AppInstancePromotionService appInstancePromotionService, AppInstanceService appInstanceService) {

        this.appConnectionService = appConnectionService;
        this.appDeploymentFacade = appDeploymentFacade;
        this.appInstancePromotionApplier = appInstancePromotionApplier;
        this.appInstancePromotionPlanner = appInstancePromotionPlanner;
        this.appInstancePromotionPreconditions = appInstancePromotionPreconditions;
        this.appInstancePromotionService = appInstancePromotionService;
        this.appInstanceService = appInstanceService;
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
    public EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(
            getSourceConnectionIds(sourceId), connectionMappings);

        return promoteSource(
            sourceId, sourceEnvironment, targetEnvironment, connectionMappings, expectedDestructiveChangesHash,
            Map.of());
    }

    @Override
    @PreAuthorize("@appInstancePromotionAuthorizer.canPromote(#sourceId, #targetEnvironment)")
    public EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash,
        Map<String, String> parameters) {

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(
            getSourceConnectionIds(sourceId), connectionMappings);

        return promoteSource(
            sourceId, sourceEnvironment, targetEnvironment, connectionMappings, expectedDestructiveChangesHash,
            parameters);
    }

    private void deployTarget(StepAResult stepAResult) {
        long promotionId = stepAResult.promotionId();

        AppDeploymentDTO appDeployment;

        try {
            appDeployment = appDeploymentFacade.deploy(stepAResult.targetAppInstanceId(), stepAResult.appVersionId());
        } catch (RuntimeException exception) {
            Class<? extends RuntimeException> exceptionClass = exception.getClass();

            log.warn(
                "App instance promotion {} could not start its deployment ({})", promotionId,
                exceptionClass.getName());

            appInstancePromotionApplier.runFailurePath(promotionId, DEPLOYMENT_NOT_STARTED, true);

            return;
        }

        appInstancePromotionApplier.recordDeployment(promotionId, appDeployment);
    }

    private Set<Long> getSourceConnectionIds(long sourceId) {
        Set<Long> sourceConnectionIds = new LinkedHashSet<>();

        for (AppConnection sourceBinding : appConnectionService.getBindings(sourceId)) {
            sourceConnectionIds.add(sourceBinding.getConnectionId());
        }

        return sourceConnectionIds;
    }

    private boolean isDeploying(AppInstance target) {
        Optional<AppInstancePromotion> openPromotion = appInstancePromotionService.fetchOpenPromotion(target.getId());

        return openPromotion
            .map(appInstancePromotion -> appInstancePromotion.getStatus() == AppInstancePromotionStatus.DEPLOYING)
            .orElse(false);
    }

    private static long parseConnectionId(String connectionId, String parameterName) {
        try {
            return Long.parseLong(connectionId);
        } catch (NumberFormatException numberFormatException) {
            throw new ConfigurationException(
                "Connection mapping %s does not map a connection id to a connection id".formatted(parameterName),
                EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID);
        }
    }

    private static Map<Long, Long> parseConnectionMappings(Map<String, String> parameters) {
        Map<Long, Long> connectionMappings = new LinkedHashMap<>();

        for (Map.Entry<String, String> parameter : parameters.entrySet()) {
            String parameterName = parameter.getKey();

            if (!parameterName.startsWith(CONNECTION_MAPPING_PARAMETER_PREFIX)) {
                continue;
            }

            long sourceConnectionId = parseConnectionId(
                parameterName.substring(CONNECTION_MAPPING_PARAMETER_PREFIX.length()), parameterName);
            long targetConnectionId = parseConnectionId(parameter.getValue(), parameterName);

            if (connectionMappings.put(sourceConnectionId, targetConnectionId) != null) {
                throw new ConfigurationException(
                    "Connection %s is mapped more than once".formatted(sourceConnectionId),
                    EnvironmentPromotionErrorType.PARAMETER_DUPLICATED);
            }
        }

        return connectionMappings;
    }

    private EnvironmentPromotionPreview previewSource(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment, Map<String, String> parameters) {

        Map<Long, Long> connectionMappings = parseConnectionMappings(parameters);

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(
            getSourceConnectionIds(sourceId), connectionMappings);

        AppInstance source = appInstancePromotionPreconditions.loadSource(
            sourceId, sourceEnvironment, targetEnvironment);

        AppVersion appVersion = appInstancePromotionPreconditions.resolveAppVersion(source, parameters);

        Optional<AppInstance> targetOptional =
            appInstanceService.fetchAppInstanceByLineage(source.getLineageUuid(), targetEnvironment);

        AppInstance target = targetOptional.orElse(null);

        AppInstancePromotionPlan appInstancePromotionPlan =
            appInstancePromotionPlanner.plan(source, target, targetEnvironment, appVersion, connectionMappings);

        appInstancePromotionPreconditions.checkConnectionEdit(appInstancePromotionPlan, target);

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

    private EnvironmentPromotionResult promoteSource(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash,
        Map<String, String> parameters) {

        appInstancePromotionPreconditions.loadSource(sourceId, sourceEnvironment, targetEnvironment);

        StepAResult stepAResult = appInstancePromotionApplier.applyStepA(
            sourceId, targetEnvironment, connectionMappings, expectedDestructiveChangesHash, parameters);

        if (stepAResult.deployNeeded()) {
            deployTarget(stepAResult);
        }

        long targetId = stepAResult.targetAppInstanceId();

        return new EnvironmentPromotionResult(
            targetId, stepAResult.created(), APP_INSTANCE_PAGE_PATH + targetId,
            stepAResult.unresolvedConnectionIds(), stepAResult.warnings());
    }
}
