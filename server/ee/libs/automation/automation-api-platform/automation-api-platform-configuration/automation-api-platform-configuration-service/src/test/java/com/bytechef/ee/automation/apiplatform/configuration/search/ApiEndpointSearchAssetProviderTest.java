/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiEndpointSearchAssetProviderTest {

    private final ApiCollectionEndpointService apiCollectionEndpointService = mock(ApiCollectionEndpointService.class);
    private final ApiCollectionService apiCollectionService = mock(ApiCollectionService.class);
    private final ApiEndpointSearchAssetProvider apiEndpointSearchAssetProvider =
        new ApiEndpointSearchAssetProvider(apiCollectionEndpointService, apiCollectionService);

    @BeforeEach
    void beforeEach() {
        ApiCollection developmentApiCollection = mockApiCollection(1L, 11L);
        ApiCollection productionApiCollection = mockApiCollection(2L, 12L);

        when(apiCollectionService.getApiCollections(10L, null, null, null))
            .thenReturn(List.of(developmentApiCollection, productionApiCollection));
        when(apiCollectionService.getApiCollections(10L, Environment.PRODUCTION, null, null))
            .thenReturn(List.of(productionApiCollection));
    }

    @Test
    void testFindsEndpointsOfEveryEnvironmentWithoutEnvironment() {
        List<ApiEndpointSearchResult> results = apiEndpointSearchAssetProvider.search("orders", 10, Set.of(10L));

        assertThat(results).extracting(ApiEndpointSearchResult::id)
            .containsExactly(11L, 12L);
    }

    @Test
    void testFindsOnlyEndpointsOfTheEnvironment() {
        List<ApiEndpointSearchResult> results = apiEndpointSearchAssetProvider.search(
            "orders", 10, Set.of(10L), (long) Environment.PRODUCTION.ordinal());

        assertThat(results).extracting(ApiEndpointSearchResult::id)
            .containsExactly(12L);
    }

    private ApiCollection mockApiCollection(long id, long endpointId) {
        ApiCollection apiCollection = mock(ApiCollection.class);
        ApiCollectionEndpoint apiCollectionEndpoint = mock(ApiCollectionEndpoint.class);

        when(apiCollection.getId()).thenReturn(id);
        when(apiCollectionEndpoint.getId()).thenReturn(endpointId);
        when(apiCollectionEndpoint.getName()).thenReturn("List orders");
        when(apiCollectionEndpointService.getApiEndpoints(id)).thenReturn(List.of(apiCollectionEndpoint));

        return apiCollection;
    }
}
