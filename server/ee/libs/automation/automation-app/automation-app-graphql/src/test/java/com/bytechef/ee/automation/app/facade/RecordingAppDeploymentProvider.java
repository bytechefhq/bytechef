/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.deployment.AppDeploymentProvider;
import com.bytechef.ee.automation.app.deployment.ProviderDeployment;
import com.bytechef.ee.automation.app.deployment.ProviderDeploymentRef;
import com.bytechef.ee.automation.app.deployment.ProviderDeploymentRequest;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 */
class RecordingAppDeploymentProvider implements AppDeploymentProvider {

    static final String COMPONENT_NAME = "vercel";

    private final AtomicInteger counter = new AtomicInteger();
    private final List<ProviderDeploymentRequest> requests = new CopyOnWriteArrayList<>();
    private final Map<String, AppDeploymentStatus> statuses = new ConcurrentHashMap<>();
    private volatile Duration delay = Duration.ZERO;
    private volatile @Nullable RuntimeException failure;
    private volatile AppDeploymentStatus startStatus = AppDeploymentStatus.BUILDING;

    @Override
    public void cancel(ProviderDeploymentRef ref) {
        statuses.put(ref.providerDeploymentId(), AppDeploymentStatus.CANCELED);
    }

    @Override
    public ProviderDeployment deploy(ProviderDeploymentRequest request) {
        requests.add(request);

        try {
            Thread.sleep(delay);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();
        }

        RuntimeException currentFailure = failure;

        if (currentFailure != null) {
            throw currentFailure;
        }

        String id = "dpl_" + counter.incrementAndGet();

        statuses.put(id, startStatus);

        return new ProviderDeployment(id, startStatus, "https://" + id + ".example.com");
    }

    @Override
    public ProviderDeployment getDeployment(ProviderDeploymentRef ref) {
        String id = ref.providerDeploymentId();

        return new ProviderDeployment(id, statuses.getOrDefault(id, AppDeploymentStatus.BUILDING), null);
    }

    @Override
    public String getDeploymentConnectionComponentName() {
        return COMPONENT_NAME;
    }

    @Override
    public AppHostingTarget getHostingTarget() {
        return AppHostingTarget.VERCEL;
    }

    void finish(String providerDeploymentId, AppDeploymentStatus status) {
        statuses.put(providerDeploymentId, status);
    }

    List<String> getCommits() {
        return requests.stream()
            .map(ProviderDeploymentRequest::gitCommitSha)
            .toList();
    }

    List<ProviderDeploymentRequest> getRequests() {
        return List.copyOf(requests);
    }

    void reset() {
        delay = Duration.ZERO;
        failure = null;
        requests.clear();
        startStatus = AppDeploymentStatus.BUILDING;
        statuses.clear();
    }

    void setDelay(Duration delay) {
        this.delay = delay;
    }

    void setFailure(@Nullable RuntimeException failure) {
        this.failure = failure;
    }

    void setStartStatus(AppDeploymentStatus startStatus) {
        this.startStatus = startStatus;
    }
}
