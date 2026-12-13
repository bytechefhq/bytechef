/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiCollectionSearchAssetProviderTest {

    private final ApiCollectionService apiCollectionService = mock(ApiCollectionService.class);
    private final ApiCollectionSearchAssetProvider apiCollectionSearchAssetProvider =
        new ApiCollectionSearchAssetProvider(apiCollectionService);

    @Test
    void testAsksForEveryEnvironmentWithoutEnvironment() {
        List<ApiCollection> apiCollections = List.of(createApiCollection(1L, "Public API"));

        when(apiCollectionService.getApiCollections(10L, null, null, null)).thenReturn(apiCollections);

        List<ApiCollectionSearchResult> results = apiCollectionSearchAssetProvider.search("public", 10, Set.of(10L));

        assertThat(results).extracting(ApiCollectionSearchResult::id)
            .containsExactly(1L);

        verify(apiCollectionService).getApiCollections(10L, null, null, null);
    }

    @Test
    void testAsksForTheCollectionsOfTheEnvironment() {
        List<ApiCollection> apiCollections = List.of(createApiCollection(2L, "Public API"));

        when(apiCollectionService.getApiCollections(10L, Environment.PRODUCTION, null, null))
            .thenReturn(apiCollections);

        List<ApiCollectionSearchResult> results = apiCollectionSearchAssetProvider.search(
            "public", 10, Set.of(10L), 2L);

        assertThat(results).extracting(ApiCollectionSearchResult::id)
            .containsExactly(2L);

        verify(apiCollectionService).getApiCollections(10L, Environment.PRODUCTION, null, null);
    }

    private static ApiCollection createApiCollection(long id, String name) {
        ApiCollection apiCollection = mock(ApiCollection.class);

        when(apiCollection.getId()).thenReturn(id);
        when(apiCollection.getName()).thenReturn(name);

        return apiCollection;
    }
}
