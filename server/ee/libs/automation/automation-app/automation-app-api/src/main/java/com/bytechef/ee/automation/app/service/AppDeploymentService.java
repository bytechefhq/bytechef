/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppDeploymentService {

    /**
     * Cancels the deployment in one read: the row that is checked is the row that is saved, so its version guards the
     * decision. Answers empty, without writing, when the row carries a provider deployment id other than
     * {@code handledProviderDeploymentId}, because that provider deployment was not canceled at the provider.
     */
    Optional<AppDeployment> cancel(long id, @Nullable String handledProviderDeploymentId);

    /**
     * Locks the instance row and refuses with {@code APP_DEPLOYMENT_IN_PROGRESS} while the instance has a deployment
     * that is not terminal.
     */
    void checkNoDeploymentInProgress(long appInstanceId);

    Optional<AppDeployment> claimQueued(long appInstanceId);

    /**
     * Refuses a waiting deployment with {@code APP_DEPLOYMENT_IN_PROGRESS} while the instance has another waiting one,
     * and a started deployment while the instance has another started one.
     */
    AppDeployment create(AppDeployment appDeployment);

    Optional<AppDeployment> fetchQueuedAppDeployment(long appInstanceId);

    Optional<AppDeployment> fetchStartedAppDeployment(long appInstanceId);

    AppDeployment getAppDeployment(long id);

    List<AppDeployment> getAppDeployments(Collection<Long> ids);

    List<AppDeployment> getAppDeployments(long appInstanceId, int limit);

    List<AppDeployment> getLatestAppDeployments(Collection<Long> appInstanceIds, int limit);

    List<AppDeployment> getNonTerminalAppDeployments();

    Set<Long> getUsedAppVersionIds(Collection<Long> appVersionIds);

    AppDeployment updateStatus(
        long id, AppDeploymentStatus status, @Nullable String url, @Nullable String errorMessage);

    AppDeployment updateStatus(
        long id, @Nullable String providerDeploymentId, AppDeploymentStatus status, @Nullable String url,
        @Nullable String errorMessage);
}
