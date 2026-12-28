/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.ee.embedded.configuration.security.ConnectedUserConnectionMembership;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class EmbeddedConnectionSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final ConnectedUserConnectionMembership connectedUserConnectionMembership;
    private final ConnectionService connectionService;

    EmbeddedConnectionSearchAssetProvider(
        ConnectedUserConnectionMembership connectedUserConnectionMembership, ConnectionService connectionService) {

        this.connectedUserConnectionMembership = connectedUserConnectionMembership;
        this.connectionService = connectionService;
    }

    @Override
    public List<EmbeddedConnectionSearchResult> search(String query, int limit, @Nullable Long environmentId) {
        List<Connection> connections = connectionService.getConnections(PlatformType.EMBEDDED)
            .stream()
            .filter(connection -> environmentId == null || connection.getEnvironmentId() == environmentId)
            .filter(connection -> Strings.CI.contains(connection.getName(), query) ||
                Strings.CI.contains(connection.getComponentName(), query))
            .toList();

        if (connections.isEmpty()) {
            return List.of();
        }

        Set<Long> connectionIds = connections.stream()
            .map(Connection::getId)
            .collect(Collectors.toSet());

        Set<Long> connectedUserOwnedConnectionIds =
            connectedUserConnectionMembership.getConnectedUserOwnedConnectionIds(connectionIds);

        return connections.stream()
            .filter(connection -> !connectedUserOwnedConnectionIds.contains(connection.getId()))
            .sorted(
                Comparator.comparing(Connection::getName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Connection::getId))
            .limit(limit)
            .map(connection -> new EmbeddedConnectionSearchResult(
                connection.getId(), connection.getName(), connection.getComponentName()))
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.CONNECTION;
    }
}
