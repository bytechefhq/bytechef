/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.security.ConnectedUserConnectionMembership;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedConnectionSearchAssetProviderTest {

    private final ConnectedUserConnectionMembership connectedUserConnectionMembership =
        mock(ConnectedUserConnectionMembership.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final EmbeddedConnectionSearchAssetProvider searchAssetProvider =
        new EmbeddedConnectionSearchAssetProvider(connectedUserConnectionMembership, connectionService);

    @BeforeEach
    void beforeEach() {
        List<Connection> connections = List.of(
            createConnection(1L, "Team chat", "slack", 2), createConnection(2L, "Slack main", "slack", 2),
            createConnection(3L, "Slack of Ann", "slack", 2), createConnection(4L, "Slack development", "slack", 0),
            createConnection(5L, "Mail", "gmail", 2));

        when(connectionService.getConnections(PlatformType.EMBEDDED)).thenReturn(connections);
    }

    @Test
    void testMatchesNameAndComponentWithoutConnectionsOwnedByConnectedUsers() {
        when(connectedUserConnectionMembership.getConnectedUserOwnedConnectionIds(Set.of(1L, 2L, 3L)))
            .thenReturn(Set.of(3L));

        List<EmbeddedConnectionSearchResult> results = searchAssetProvider.search("SLACK", 10, 2L);

        assertThat(results).containsExactly(
            new EmbeddedConnectionSearchResult(2L, "Slack main", "slack"),
            new EmbeddedConnectionSearchResult(1L, "Team chat", "slack"));
        assertThat(searchAssetProvider.getAssetType()).isEqualTo(EmbeddedSearchAssetType.CONNECTION);
    }

    @Test
    void testAppliesTheLimitAfterLeavingOutConnectionsOwnedByConnectedUsers() {
        when(connectedUserConnectionMembership.getConnectedUserOwnedConnectionIds(Set.of(1L, 2L, 3L)))
            .thenReturn(Set.of(2L));

        List<EmbeddedConnectionSearchResult> results = searchAssetProvider.search("slack", 1, 2L);

        assertThat(results).extracting(EmbeddedConnectionSearchResult::id)
            .containsExactly(3L);
    }

    private static Connection createConnection(long id, String name, String componentName, int environmentId) {
        Connection connection = mock(Connection.class);

        when(connection.getComponentName()).thenReturn(componentName);
        when(connection.getEnvironmentId()).thenReturn(environmentId);
        when(connection.getId()).thenReturn(id);
        when(connection.getName()).thenReturn(name);

        return connection;
    }
}
