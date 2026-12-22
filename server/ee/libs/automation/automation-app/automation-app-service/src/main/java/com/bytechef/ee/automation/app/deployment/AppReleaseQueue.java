/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.deployment;

import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.reach.AppLiveVersions;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 */
@Component
@ConditionalOnEEVersion
@Transactional
public class AppReleaseQueue {

    private final AppDeploymentService appDeploymentService;
    private final AppDeploymentStatusJob appDeploymentStatusJob;
    private final AppDeploymentSynchronizer appDeploymentSynchronizer;
    private final AppLiveVersions appLiveVersions;

    @SuppressFBWarnings("EI")
    public AppReleaseQueue(
        AppDeploymentService appDeploymentService, AppDeploymentStatusJob appDeploymentStatusJob,
        AppDeploymentSynchronizer appDeploymentSynchronizer, AppLiveVersions appLiveVersions) {

        this.appDeploymentService = appDeploymentService;
        this.appDeploymentStatusJob = appDeploymentStatusJob;
        this.appDeploymentSynchronizer = appDeploymentSynchronizer;
        this.appLiveVersions = appLiveVersions;
    }

    public static Optional<AppDeploymentProviderType> toProviderType(AppHostingTarget hostingTarget) {
        return switch (hostingTarget) {
            case VERCEL -> Optional.of(AppDeploymentProviderType.VERCEL);
            case SELF_HOSTED -> Optional.of(AppDeploymentProviderType.DEPLOY_HOOK);
            case BYTECHEF -> Optional.empty();
        };
    }

    public static boolean isReleasable(AppInstance appInstance) {
        return !appInstance.isPreview() && appInstance.getDeploymentConnectionId() != null &&
            toProviderType(appInstance.getHostingTarget()).isPresent();
    }

    public AppDeployment queue(AppInstance appInstance, AppVersion appVersion) {
        long appInstanceId = appInstance.getId();

        AppDeploymentProviderType providerType = toProviderType(appInstance.getHostingTarget())
            .orElseThrow(() -> new IllegalArgumentException(
                "App instance %s is not released by a hosting provider".formatted(appInstanceId)));

        cancelWaitingRelease(appInstanceId);

        String gitCommitSha = appVersion.getGitCommitSha();

        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setGitCommitSha(gitCommitSha);
        appDeployment.setProvider(providerType);
        appDeployment.setStatus(AppDeploymentStatus.QUEUED);

        AppDeployment queuedAppDeployment = appDeploymentService.create(appDeployment);

        if (gitCommitSha == null) {
            return appDeploymentSynchronizer.fail(queuedAppDeployment.getId(), AppReleaseStarter.NO_COMMIT)
                .orElse(queuedAppDeployment);
        }

        scheduleStart(appInstanceId);

        return queuedAppDeployment;
    }

    public Optional<AppDeployment> queueIfNotOnline(AppInstance appInstance, AppVersion appVersion) {
        if (!isReleasable(appInstance)) {
            return Optional.empty();
        }

        Optional<AppDeployment> startedAppDeployment = appDeploymentService.fetchStartedAppDeployment(
            appInstance.getId());

        if (startedAppDeployment.isPresent()) {
            if (!isOfCommit(startedAppDeployment.get(), appVersion)) {
                return Optional.of(queue(appInstance, appVersion));
            }

            cancelWaitingRelease(appInstance.getId());

            return Optional.empty();
        }

        Optional<AppDeployment> onlineAppDeployment = appLiveVersions.fetchOnlineAppDeployment(appInstance)
            .filter(appDeployment -> isOfHostingTarget(appDeployment, appInstance));

        if (onlineAppDeployment.isEmpty() || !isOfCommit(onlineAppDeployment.get(), appVersion)) {
            return Optional.of(queue(appInstance, appVersion));
        }

        cancelWaitingRelease(appInstance.getId());

        appDeploymentSynchronizer.putOnline(onlineAppDeployment.get(), appVersion);

        return Optional.empty();
    }

    public void cancelWaitingRelease(long appInstanceId) {
        appDeploymentService.fetchQueuedAppDeployment(appInstanceId)
            .ifPresent(waitingAppDeployment -> appDeploymentSynchronizer.cancel(waitingAppDeployment.getId(), null));
    }

    public void scheduleStart(long appInstanceId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    appDeploymentStatusJob.requestStart(appInstanceId);
                }
            });
        } else {
            appDeploymentStatusJob.requestStart(appInstanceId);
        }
    }

    @SuppressFBWarnings(value = "UNSAFE_HASH_EQUALS", justification = "A git commit is public, not a secret")
    static boolean isOfCommit(AppDeployment appDeployment, AppVersion appVersion) {
        String gitCommitSha = appVersion.getGitCommitSha();

        return gitCommitSha != null && gitCommitSha.equals(appDeployment.getGitCommitSha());
    }

    private static boolean isOfHostingTarget(AppDeployment appDeployment, AppInstance appInstance) {
        AppDeploymentProviderType provider = appDeployment.getProvider();

        return provider == AppDeploymentProviderType.EXTERNAL ||
            Optional.of(provider)
                .equals(toProviderType(appInstance.getHostingTarget()));
    }
}
