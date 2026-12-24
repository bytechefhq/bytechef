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

package com.bytechef.automation.data.table.search;

import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
class DataTableSearchAssetProvider implements SearchAssetProvider {

    private final DataTableService dataTableService;

    DataTableSearchAssetProvider(DataTableService dataTableService) {
        this.dataTableService = dataTableService;
    }

    @Override
    public List<DataTableSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        return search(query, limit, workspaceIds, null);
    }

    @Override
    public List<DataTableSearchResult> search(
        String query, int limit, Set<Long> workspaceIds, @Nullable Long environmentId) {

        String queryLower = query.toLowerCase(Locale.ROOT);

        return workspaceIds.stream()
            .sorted()
            .flatMap(workspaceId -> getMatchingDataTables(workspaceId, queryLower, environmentId).stream())
            .limit(limit)
            .map(dataTable -> new DataTableSearchResult(dataTable.getId(), dataTable.getName()))
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.DATA_TABLE;
    }

    private boolean containsIgnoreCase(String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }

    private List<DataTable> getMatchingDataTables(
        long workspaceId, String query, @Nullable Long environmentId) {

        List<DataTable> dataTables = dataTableService.getWorkspaceDataTables(workspaceId)
            .stream()
            .filter(dataTable -> containsIgnoreCase(dataTable.getName(), query))
            .toList();

        if (environmentId == null || dataTables.isEmpty()) {
            return dataTables;
        }

        Set<Long> environmentDataTableIds = dataTableService.listTables(workspaceId, environmentId)
            .stream()
            .map(DataTableInfo::id)
            .collect(Collectors.toSet());

        return dataTables.stream()
            .filter(dataTable -> environmentDataTableIds.contains(dataTable.getId()))
            .toList();
    }
}
