/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.assetfile.search;

import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
class AssetFileSearchAssetProvider implements SearchAssetProvider {

    private final AssetFileService assetFileService;

    AssetFileSearchAssetProvider(AssetFileService assetFileService) {
        this.assetFileService = assetFileService;
    }

    @Override
    public List<AssetFileSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        return search(query, limit, workspaceIds, null);
    }

    @Override
    public List<AssetFileSearchResult> search(
        String query, int limit, Set<Long> workspaceIds, @Nullable Long environmentId) {

        Integer environment = environmentId == null ? null : environmentId.intValue();

        return assetFileService.searchByName(query, limit, workspaceIds, environment)
            .stream()
            .map(assetFile -> new AssetFileSearchResult(
                assetFile.getId(), assetFile.getName(), assetFile.getDescription(), assetFile.getWorkspaceId()))
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.ASSET_FILE;
    }
}
