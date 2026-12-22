/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.client;

import com.bytechef.ee.discovery.util.WorkerDiscoveryUtils;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

/**
 * Picks the worker instances that advertise components in their discovery metadata.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class WorkerInstances {

    private static final String WORKER_APP = "worker-app";

    private final DiscoveryClient discoveryClient;

    public WorkerInstances(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    public Optional<ServiceInstance> fetchInstance(String componentName) {
        List<ServiceInstance> serviceInstances = discoveryClient.getInstances(WORKER_APP);

        return WorkerDiscoveryUtils.fetchServiceInstance(serviceInstances, componentName)
            .or(() -> WorkerDiscoveryUtils.fetchDynamicComponentsServiceInstance(serviceInstances));
    }

    public ServiceInstance getInstance(String componentName) {
        return fetchInstance(componentName).orElseThrow(
            () -> new IllegalArgumentException("No worker instance offers component %s".formatted(componentName)));
    }

    public Set<ServiceInstance> getInstances() {
        return WorkerDiscoveryUtils.filterServiceInstances(discoveryClient.getInstances(WORKER_APP));
    }
}
