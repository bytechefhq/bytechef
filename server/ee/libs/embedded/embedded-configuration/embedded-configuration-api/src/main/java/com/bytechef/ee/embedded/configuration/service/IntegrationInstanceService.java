/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface IntegrationInstanceService {

    IntegrationInstance create(IntegrationInstance integrationInstance);

    default IntegrationInstance create(
        long connectedUserId, long connectionId, long integrationInstanceConfigurationId) {

        return create(connectedUserId, connectionId, integrationInstanceConfigurationId, null);
    }

    IntegrationInstance create(
        long connectedUserId, long connectionId, long integrationInstanceConfigurationId,
        @Nullable String provisionedBy);

    void delete(long id);

    boolean existsByConnectionId(long connectionId);

    Set<Long> getConnectionIdsIn(Set<Long> connectionIds);

    Optional<IntegrationInstance> fetchIntegrationInstance(long id);

    Optional<IntegrationInstance> fetchIntegrationInstance(
        long connectedUserId, String componentName, Environment environment);

    Optional<IntegrationInstance> fetchIntegrationInstance(
        long connectedUserId, long integrationInstanceConfigurationId);

    Optional<IntegrationInstance> fetchFirstRunnableIntegrationInstance(Environment environment);

    Optional<IntegrationInstance> fetchIntegrationInstanceByIntegrationId(
        long connectedUserId, long integrationId, Environment environment);

    IntegrationInstance getIntegrationInstance(
        long connectedUserId, List<String> componentNames, Environment environment);

    List<IntegrationInstance> getConnectedUserIntegrationInstances(long connectedUserId);

    List<IntegrationInstance> getConnectedUserIntegrationInstances(long connectedUserId, boolean enabled);

    List<IntegrationInstance> getConnectedUserIntegrationInstances(long connectedUserId, Environment environment);

    List<IntegrationInstance> getIntegrationInstances(
        long connectedUserId, String componentName, Environment environment);

    /**
     * Returns the instances a user has of one integration, the oldest first.
     */
    List<IntegrationInstance> getConnectedUserIntegrationInstancesByIntegrationId(
        long connectedUserId, long integrationId, Environment environment);

    List<IntegrationInstance> getConnectedUserIntegrationInstances(List<Long> connectedUserIds);

    IntegrationInstance getIntegrationInstance(long id);

    IntegrationInstance lockIntegrationInstance(long id);

    List<IntegrationInstance> getIntegrationInstanceConfigurationIntegrationInstances(
        List<Long> integrationInstanceConfigurationIds);

    IntegrationInstance getIntegrationInstance(long connectedUserId, String workflowId, Environment environment);

    List<IntegrationInstance> getIntegrationInstances(List<Long> ids);

    List<IntegrationInstance> getIntegrationInstancesByWorkflowUuid(
        long connectedUserId, String workflowUuid, Environment environment);

    List<IntegrationInstance> getIntegrationInstances(long integrationInstanceConfigurationId);

    IntegrationInstance updateIntegrationInstanceConfigurationId(long id, long integrationInstanceConfigurationId);

    void updateConnectionId(long id, long connectionId);

    void updateEnabled(long id, boolean enable);
}
