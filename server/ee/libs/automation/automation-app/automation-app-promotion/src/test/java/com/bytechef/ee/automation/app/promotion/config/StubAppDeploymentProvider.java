/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.config;

import com.bytechef.ee.automation.app.deployment.AppDeploymentProvider;
import com.bytechef.ee.automation.app.deployment.ProviderDeployment;
import com.bytechef.ee.automation.app.deployment.ProviderDeploymentRef;
import com.bytechef.ee.automation.app.deployment.ProviderDeploymentRequest;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class StubAppDeploymentProvider implements AppDeploymentProvider {

    public static final String DEPLOYMENT_CONNECTION_COMPONENT_NAME = "appDeployHook";

    private final AtomicInteger cancelCount = new AtomicInteger();
    private final AtomicInteger deployCount = new AtomicInteger();

    private volatile AppDeploymentStatus answeredStatus = AppDeploymentStatus.QUEUED;
    private volatile boolean throwing;

    public void answer(AppDeploymentStatus status) {
        answeredStatus = status;
        throwing = false;
    }

    public void throwOnDeploy() {
        throwing = true;
    }

    public int getCancelCount() {
        return cancelCount.get();
    }

    public int getDeployCount() {
        return deployCount.get();
    }

    public void reset() {
        answer(AppDeploymentStatus.QUEUED);

        cancelCount.set(0);
        deployCount.set(0);
    }

    @Override
    public AppHostingTarget getHostingTarget() {
        return AppHostingTarget.SELF_HOSTED;
    }

    @Override
    public String getDeploymentConnectionComponentName() {
        return DEPLOYMENT_CONNECTION_COMPONENT_NAME;
    }

    @Override
    public ProviderDeployment deploy(ProviderDeploymentRequest request) {
        int count = deployCount.incrementAndGet();

        if (throwing) {
            throw new IllegalStateException("The stub provider refused the deployment");
        }

        return new ProviderDeployment("stub-" + count, answeredStatus, null);
    }

    @Override
    public ProviderDeployment getDeployment(ProviderDeploymentRef ref) {
        return new ProviderDeployment(ref.providerDeploymentId(), answeredStatus, null);
    }

    @Override
    public void cancel(ProviderDeploymentRef ref) {
        cancelCount.incrementAndGet();
    }
}
