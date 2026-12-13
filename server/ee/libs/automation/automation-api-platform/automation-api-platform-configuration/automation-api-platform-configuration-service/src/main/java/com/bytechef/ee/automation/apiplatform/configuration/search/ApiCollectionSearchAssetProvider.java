/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.search;

import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class ApiCollectionSearchAssetProvider implements SearchAssetProvider {

    private final ApiCollectionService apiCollectionService;

    ApiCollectionSearchAssetProvider(ApiCollectionService apiCollectionService) {
        this.apiCollectionService = apiCollectionService;
    }

    @Override
    public List<ApiCollectionSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        return search(query, limit, workspaceIds, null);
    }

    @Override
    public List<ApiCollectionSearchResult> search(
        String query, int limit, Set<Long> workspaceIds, @Nullable Long environmentId) {

        String queryLower = query.toLowerCase(Locale.ROOT);

        Environment environment = environmentId == null ? null : Environment.values()[environmentId.intValue()];

        return workspaceIds.stream()
            .flatMap(workspaceId -> apiCollectionService.getApiCollections(workspaceId, environment, null, null)
                .stream())
            .filter(
                apiCollection -> containsIgnoreCase(apiCollection.getName(), queryLower) ||
                    containsIgnoreCase(apiCollection.getDescription(), queryLower))
            .limit(limit)
            .map(
                apiCollection -> new ApiCollectionSearchResult(
                    apiCollection.getId(), apiCollection.getName(), apiCollection.getDescription()))
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.API_COLLECTION;
    }

    private boolean containsIgnoreCase(String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }
}
