/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.connected.user.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetType;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserSearchAssetProviderTest {

    private final ConnectedUserService connectedUserService = mock(ConnectedUserService.class);
    private final ConnectedUserSearchAssetProvider connectedUserSearchAssetProvider =
        new ConnectedUserSearchAssetProvider(connectedUserService);

    @Test
    void testSearchesTheEnvironmentAndFallsBackToTheExternalId() {
        List<ConnectedUser> connectedUsers = List.of(
            createConnectedUser(1L, "Ann", "ann-1"), createConnectedUser(2L, " ", "bob-2"),
            createConnectedUser(3L, "Cid", "cid-3"));

        when(connectedUserService.getConnectedUsers(Environment.PRODUCTION, "a", null, null, null, null, 0))
            .thenReturn(new PageImpl<>(connectedUsers));

        List<ConnectedUserSearchResult> results = connectedUserSearchAssetProvider.search(" a ", 2, 2L);

        assertThat(results).extracting(ConnectedUserSearchResult::id)
            .containsExactly(1L, 2L);
        assertThat(results).extracting(ConnectedUserSearchResult::name)
            .containsExactly("Ann", "bob-2");
        assertThat(results).extracting(ConnectedUserSearchResult::description)
            .containsExactly("ann-1@example.com", "bob-2@example.com");
    }

    @Test
    void testSearchesEveryEnvironmentWithNoNameForABlankQuery() {
        List<ConnectedUser> connectedUsers = List.of(createConnectedUser(1L, "Ann", "ann-1"));

        when(connectedUserService.getConnectedUsers(null, null, null, null, null, null, 0))
            .thenReturn(new PageImpl<>(connectedUsers));

        List<ConnectedUserSearchResult> results = connectedUserSearchAssetProvider.search("  ", 10, null);

        assertThat(results).extracting(ConnectedUserSearchResult::id)
            .containsExactly(1L);
        assertThat(connectedUserSearchAssetProvider.getAssetType()).isEqualTo(EmbeddedSearchAssetType.CONNECTED_USER);
    }

    private static ConnectedUser createConnectedUser(long id, String name, String externalId) {
        ConnectedUser connectedUser = mock(ConnectedUser.class);

        when(connectedUser.getEmail()).thenReturn(externalId + "@example.com");
        when(connectedUser.getExternalId()).thenReturn(externalId);
        when(connectedUser.getId()).thenReturn(id);
        when(connectedUser.getName()).thenReturn(name);

        return connectedUser;
    }
}
