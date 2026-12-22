/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.deployment;

import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppDeploymentStartException;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 */
@Component
@ConditionalOnEEVersion
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class AppReleaseStarter {

    static final String CONNECTION_REFUSED =
        "The hosting provider refused the deployment connection. Check its credentials and what they may access";
    static final String DEPLOYMENT_SETTINGS_INVALID =
        "The deployment settings of the app instance are not valid. Check and save them again";
    static final String DEPLOYMENT_START_FAILED = "The release could not be started";
    static final String NO_COMMIT = "The app version has no git commit to release";
    static final String NO_DEPLOYMENT_CONNECTION = "The app instance has no deployment connection";
    static final String NO_DEPLOYMENT_PROVIDER =
        "No deployment provider is available for the app instance's hosting target";
    static final String NO_GIT_REF =
        "The app version has no git ref, and the hosting provider needs one. Set the commit with its ref, then " +
            "publish and deploy again";
    static final String PROJECT_NOT_FOUND =
        "The hosting provider did not find the project or its repository. Check the deployment settings";
    static final String PROVIDER_RESPONSE_REJECTED =
        "The hosting provider returned a deployment that could not be stored";
    static final String PROVIDER_START_FAILED = "The hosting provider could not start the release";

    private static final Logger log = LoggerFactory.getLogger(AppReleaseStarter.class);

    private final AppAuditPublisher appAuditPublisher;
    private final AppDeploymentService appDeploymentService;
    private final AppDeploymentSynchronizer appDeploymentSynchronizer;
    private final AppInstanceService appInstanceService;
    private final AppVersionService appVersionService;

    @SuppressFBWarnings("EI")
    public AppReleaseStarter(
        AppAuditPublisher appAuditPublisher, AppDeploymentService appDeploymentService,
        AppDeploymentSynchronizer appDeploymentSynchronizer, AppInstanceService appInstanceService,
        AppVersionService appVersionService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appDeploymentService = appDeploymentService;
        this.appDeploymentSynchronizer = appDeploymentSynchronizer;
        this.appInstanceService = appInstanceService;
        this.appVersionService = appVersionService;
    }

    public void startQueued(long appInstanceId) {
        while (true) {
            Optional<AppDeployment> claimedAppDeployment;

            try {
                claimedAppDeployment = appDeploymentService.claimQueued(appInstanceId);
            } catch (TransientDataAccessException transientDataAccessException) {
                log.debug(
                    "The waiting release of app instance {} is being started by another sweep", appInstanceId);

                return;
            }

            if (claimedAppDeployment.isEmpty()) {
                return;
            }

            AppDeployment startedAppDeployment = start(claimedAppDeployment.get());

            AppDeploymentStatus status = startedAppDeployment.getStatus();

            if (!status.isTerminal()) {
                return;
            }
        }
    }

    private AppDeployment start(AppDeployment appDeployment) {
        long appDeploymentId = appDeployment.getId();

        ProviderStart providerStart = prepareProviderStart(appDeployment);

        if (providerStart.canceled()) {
            log.debug("App deployment {} no longer applies and is canceled", appDeploymentId);

            return cancelOrGet(appDeploymentId);
        }

        String startFailureMessage = providerStart.failureMessage();

        if (startFailureMessage != null) {
            return failOrGet(appDeploymentId, startFailureMessage);
        }

        AppDeploymentProvider appDeploymentProvider = providerStart.appDeploymentProvider();
        ProviderDeploymentRequest providerDeploymentRequest = providerStart.request();

        if (appDeploymentProvider == null || providerDeploymentRequest == null) {
            return failOrGet(appDeploymentId, DEPLOYMENT_START_FAILED);
        }

        ProviderDeployment providerDeployment;

        try {
            providerDeployment = appDeploymentProvider.deploy(providerDeploymentRequest);
        } catch (RuntimeException exception) {
            log.warn(
                "The deployment provider could not start app deployment {} ({})", appDeploymentId,
                exception.getClass()
                    .getName());

            return failOrGet(appDeploymentId, getStartFailureMessage(exception));
        }

        AppDeployment appliedAppDeployment;

        try {
            appliedAppDeployment = appDeploymentSynchronizer.applyProviderDeployment(
                appDeploymentId, providerDeployment);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not store what the deployment provider returned for app deployment {} ({})", appDeploymentId,
                exception.getClass()
                    .getName());

            appliedAppDeployment = failOrGet(appDeploymentId, PROVIDER_RESPONSE_REJECTED);
        }

        String answeredProviderDeploymentId = providerDeployment.id();
        AppDeploymentStatus appliedStatus = appliedAppDeployment.getStatus();

        if (appliedStatus.isTerminal() &&
            !answeredProviderDeploymentId.equals(appliedAppDeployment.getProviderDeploymentId())) {

            appDeploymentSynchronizer.cancelAtProvider(appliedAppDeployment, answeredProviderDeploymentId);
        }

        return appliedAppDeployment;
    }

    private AppDeployment cancelOrGet(long appDeploymentId) {
        return appDeploymentSynchronizer.cancel(appDeploymentId, null)
            .orElseGet(() -> appDeploymentService.getAppDeployment(appDeploymentId));
    }

    private AppDeployment failOrGet(long appDeploymentId, String errorMessage) {
        try {
            return appDeploymentSynchronizer.fail(appDeploymentId, errorMessage)
                .orElseGet(() -> appDeploymentService.getAppDeployment(appDeploymentId));
        } catch (RuntimeException exception) {
            log.warn(
                "Could not mark app deployment {} as failed ({})", appDeploymentId, exception.getClass()
                    .getName());

            throw exception;
        }
    }

    private static String getStartFailureMessage(RuntimeException exception) {
        if (exception instanceof AppDeploymentSettingsException) {
            return DEPLOYMENT_SETTINGS_INVALID;
        }

        if (exception instanceof AppDeploymentStartException appDeploymentStartException) {
            return switch (appDeploymentStartException.getReason()) {
                case CONNECTION_REFUSED -> CONNECTION_REFUSED;
                case GIT_REF_MISSING -> NO_GIT_REF;
                case PROJECT_NOT_FOUND -> PROJECT_NOT_FOUND;
            };
        }

        return PROVIDER_START_FAILED;
    }

    private ProviderStart prepareProviderStart(AppDeployment appDeployment) {
        long appDeploymentId = appDeployment.getId();

        try {
            AppInstance appInstance = appInstanceService.getAppInstance(appDeployment.getAppInstanceId());
            AppVersion appVersion = appVersionService.getAppVersion(appDeployment.getAppVersionId());
            AppDeploymentProviderType providerType = appDeployment.getProvider();

            if (!appInstance.isEnabled() || !appInstance.isInVersion() ||
                !Objects.equals(appVersion.getProjectVersion(), appInstance.getProjectVersion())) {

                return ProviderStart.CANCELED;
            }

            Map<String, Object> auditData = new HashMap<>();

            auditData.put("appInstanceId", appInstance.getId());
            auditData.put("appDeploymentId", appDeploymentId);
            auditData.put("appVersionId", appVersion.getId());
            auditData.put("projectVersion", appVersion.getProjectVersion());
            auditData.put("provider", providerType.name());

            appAuditPublisher.publish(AppAuditEvent.APP_DEPLOYMENT_INITIATED, appInstance.getAppId(), auditData);

            String gitCommitSha = appDeployment.getGitCommitSha();

            if (gitCommitSha == null) {
                return ProviderStart.failed(NO_COMMIT);
            }

            Long deploymentConnectionId = appInstance.getDeploymentConnectionId();

            if (deploymentConnectionId == null) {
                return ProviderStart.failed(NO_DEPLOYMENT_CONNECTION);
            }

            Optional<AppDeploymentProvider> appDeploymentProvider = appDeploymentSynchronizer.fetchProvider(
                providerType);

            if (appDeploymentProvider.isEmpty()) {
                return ProviderStart.failed(NO_DEPLOYMENT_PROVIDER);
            }

            AppDeploymentProvider provider = appDeploymentProvider.get();

            if (provider.getHostingTarget() != appInstance.getHostingTarget()) {
                return ProviderStart.failed(NO_DEPLOYMENT_PROVIDER);
            }

            if (!appDeploymentSynchronizer.isConnectionOfProviderComponent(provider, deploymentConnectionId)) {
                return ProviderStart.failed(AppDeploymentSynchronizer.CONNECTION_COMPONENT_MISMATCH_MESSAGE);
            }

            ProviderDeploymentRequest providerDeploymentRequest = new ProviderDeploymentRequest(
                deploymentConnectionId, appInstance.getDeploymentSettings(), appVersion.getGitRef(), gitCommitSha,
                appInstance.getEnvironment(), String.valueOf(appVersion.getProjectVersion()));

            return new ProviderStart(provider, providerDeploymentRequest, null, false);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not prepare app deployment {} for its provider ({})", appDeploymentId, exception.getClass()
                    .getName());

            return ProviderStart.failed(DEPLOYMENT_START_FAILED);
        }
    }

    private record ProviderStart(
        @Nullable AppDeploymentProvider appDeploymentProvider, @Nullable ProviderDeploymentRequest request,
        @Nullable String failureMessage, boolean canceled) {

        static final ProviderStart CANCELED = new ProviderStart(null, null, null, true);

        static ProviderStart failed(String failureMessage) {
            return new ProviderStart(null, null, failureMessage, false);
        }
    }
}
