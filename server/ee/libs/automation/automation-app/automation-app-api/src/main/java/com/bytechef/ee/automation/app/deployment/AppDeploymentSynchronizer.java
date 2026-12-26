/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.deployment;

import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppVersion;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppDeploymentSynchronizer {

    String CONNECTION_COMPONENT_MISMATCH_MESSAGE =
        "The deployment connection does not belong to the component the hosting provider uses";

    AppDeployment applyProviderDeployment(long appDeploymentId, ProviderDeployment providerDeployment);

    Optional<AppDeployment> cancel(long appDeploymentId, @Nullable String canceledProviderDeploymentId);

    void cancelAtProvider(AppDeployment appDeployment, String providerDeploymentId);

    Optional<AppDeployment> fail(long appDeploymentId, String errorMessage);

    Optional<AppDeploymentProvider> fetchProvider(AppDeploymentProviderType providerType);

    Optional<AppDeploymentProvider> fetchProvider(AppHostingTarget hostingTarget);

    boolean isConnectionOfProviderComponent(AppDeploymentProvider provider, long connectionId);

    void putOnline(AppDeployment onlineAppDeployment, AppVersion appVersion);

    void markCurrent(long appId, AppDeployment appDeployment, AppVersion appVersion);
}
