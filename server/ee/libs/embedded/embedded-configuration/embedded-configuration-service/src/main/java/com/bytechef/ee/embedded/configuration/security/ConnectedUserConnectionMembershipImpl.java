/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.security;

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserConnectionService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ConnectedUserConnectionMembershipImpl implements ConnectedUserConnectionMembership {

    private final ConnectedUserConnectionService connectedUserConnectionService;
    private final ConnectionService connectionService;
    private final IntegrationInstanceService integrationInstanceService;

    @SuppressFBWarnings("EI")
    public ConnectedUserConnectionMembershipImpl(
        ConnectedUserConnectionService connectedUserConnectionService, ConnectionService connectionService,
        IntegrationInstanceService integrationInstanceService) {

        this.connectedUserConnectionService = connectedUserConnectionService;
        this.connectionService = connectionService;
        this.integrationInstanceService = integrationInstanceService;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getConnectionIds(long connectedUserId, Environment environment) {
        Set<Long> connectionIds = getUnfilteredOwnedConnectionIds(connectedUserId, environment);

        connectionIds.addAll(
            connectedUserConnectionService.getSharedConnectionIds()
                .stream()
                .sorted(Comparator.reverseOrder())
                .toList());

        return filterByEnvironment(connectionIds, environment);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getOwnedConnectionIds(long connectedUserId, Environment environment) {
        return filterByEnvironment(getUnfilteredOwnedConnectionIds(connectedUserId, environment), environment);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isOwnedByConnectedUser(long connectionId) {
        return connectedUserConnectionService.existsByConnectionId(connectionId) ||
            integrationInstanceService.existsByConnectionId(connectionId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getConnectedUserOwnedConnectionIds(Set<Long> connectionIds) {
        Set<Long> ownedConnectionIds = new HashSet<>(connectedUserConnectionService.getConnectionIdsIn(connectionIds));

        ownedConnectionIds.addAll(integrationInstanceService.getConnectionIdsIn(connectionIds));

        return ownedConnectionIds;
    }

    private Set<Long> filterByEnvironment(Set<Long> connectionIds, Environment environment) {
        Set<Long> filteredConnectionIds = new LinkedHashSet<>();

        if (connectionIds.isEmpty()) {
            return filteredConnectionIds;
        }

        Set<Long> sameEnvironmentConnectionIds = new HashSet<>();

        for (Connection connection : connectionService.getConnections(new ArrayList<>(connectionIds))) {
            if (connection.getType() == PlatformType.EMBEDDED &&
                connection.getEnvironmentId() == environment.ordinal()) {

                sameEnvironmentConnectionIds.add(connection.getId());
            }
        }

        for (Long connectionId : connectionIds) {
            if (sameEnvironmentConnectionIds.contains(connectionId)) {
                filteredConnectionIds.add(connectionId);
            }
        }

        return filteredConnectionIds;
    }

    private Set<Long> getUnfilteredOwnedConnectionIds(long connectedUserId, Environment environment) {
        List<IntegrationInstance> integrationInstances = integrationInstanceService
            .getConnectedUserIntegrationInstances(connectedUserId, environment)
            .stream()
            .sorted(Comparator.comparing(IntegrationInstance::getId, Comparator.reverseOrder()))
            .toList();

        Set<Long> connectionIds = new LinkedHashSet<>();

        for (IntegrationInstance integrationInstance : integrationInstances) {
            if (integrationInstance.isEnabled()) {
                connectionIds.add(integrationInstance.getConnectionId());
            }
        }

        connectionIds.addAll(
            connectedUserConnectionService.getConnectionIds(connectedUserId)
                .stream()
                .sorted(Comparator.reverseOrder())
                .toList());

        for (IntegrationInstance integrationInstance : integrationInstances) {
            if (!integrationInstance.isEnabled()) {
                connectionIds.add(integrationInstance.getConnectionId());
            }
        }

        return connectionIds;
    }
}
