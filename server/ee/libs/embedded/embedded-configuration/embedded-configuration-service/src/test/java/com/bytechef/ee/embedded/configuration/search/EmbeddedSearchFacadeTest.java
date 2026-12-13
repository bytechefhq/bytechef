/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedSearchFacadeTest {

    private final EmbeddedSearchAssetProvider connectedUserProvider = mock(EmbeddedSearchAssetProvider.class);
    private final EmbeddedSearchAssetProvider integrationProvider = mock(EmbeddedSearchAssetProvider.class);
    private final EmbeddedSearchFacade embeddedSearchFacade = new EmbeddedSearchFacadeImpl(
        List.of(connectedUserProvider, integrationProvider));

    @Test
    void testAsksOnlyTheProvidersOfTheRequestedTypes() {
        IntegrationSearchResult integrationSearchResult = new IntegrationSearchResult(1L, "Slack", null);

        when(connectedUserProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.CONNECTED_USER);
        when(integrationProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.INTEGRATION);
        when(integrationProvider.search("slack", 5, 2L)).thenAnswer(invocation -> List.of(integrationSearchResult));

        List<EmbeddedSearchResult> results = embeddedSearchFacade.search(
            "slack", 5, Set.of(EmbeddedSearchAssetType.INTEGRATION), 2L);

        assertThat(results).containsExactly(integrationSearchResult);

        verify(connectedUserProvider, never()).search("slack", 5, 2L);
    }

    @Test
    void testCombinesTheResultsOfEveryRequestedType() {
        ConnectedUserResult connectedUserResult = new ConnectedUserResult();
        IntegrationSearchResult integrationSearchResult = new IntegrationSearchResult(1L, "Slack", null);

        when(connectedUserProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.CONNECTED_USER);
        when(connectedUserProvider.search("s", 5, null)).thenAnswer(invocation -> List.of(connectedUserResult));
        when(integrationProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.INTEGRATION);
        when(integrationProvider.search("s", 5, null)).thenAnswer(invocation -> List.of(integrationSearchResult));

        List<EmbeddedSearchResult> results = embeddedSearchFacade.search(
            "s", 5, Set.of(EmbeddedSearchAssetType.CONNECTED_USER, EmbeddedSearchAssetType.INTEGRATION), null);

        assertThat(results).containsExactly(connectedUserResult, integrationSearchResult);
    }

    private static final class ConnectedUserResult implements EmbeddedSearchResult {

        @Override
        public Long id() {
            return 7L;
        }

        @Override
        public String name() {
            return "Ann";
        }

        @Override
        public String description() {
            return null;
        }

        @Override
        public EmbeddedSearchAssetType type() {
            return EmbeddedSearchAssetType.CONNECTED_USER;
        }
    }
}
