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

package com.bytechef.automation.datasync.search;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.service.DataSyncService;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
class DataSyncSearchAssetProvider implements SearchAssetProvider {

    private final DataSyncService dataSyncService;
    private final ProjectService projectService;
    private final ProjectVisibilityFilter projectVisibilityFilter;

    DataSyncSearchAssetProvider(
        DataSyncService dataSyncService, ProjectService projectService,
        ProjectVisibilityFilter projectVisibilityFilter) {

        this.dataSyncService = dataSyncService;
        this.projectService = projectService;
        this.projectVisibilityFilter = projectVisibilityFilter;
    }

    @Override
    public List<DataSyncSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        String queryLower = query.toLowerCase(Locale.ROOT);

        List<DataSync> dataSyncs = workspaceIds.stream()
            .flatMap(workspaceId -> dataSyncService.getDataSyncs(workspaceId)
                .stream())
            .toList();

        if (dataSyncs.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> projectIds = dataSyncService.getProjectIds(dataSyncs);

        List<Long> distinctProjectIds = projectIds.values()
            .stream()
            .distinct()
            .toList();

        List<Project> visibleProjects = projectVisibilityFilter.filterVisible(
            projectService.getProjects(distinctProjectIds));

        Map<Long, String> projectNames = visibleProjects.stream()
            .collect(Collectors.toMap(Project::getId, Project::getName));

        Comparator<DataSync> dataSyncComparator = Comparator
            .comparing((DataSync dataSync) -> !matches(dataSync, queryLower))
            .thenComparing(DataSync::getTitle, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(
                dataSync -> projectNames.get(projectIds.get(dataSync.getId())), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(DataSync::getId);

        return dataSyncs.stream()
            .filter(dataSync -> projectNames.containsKey(projectIds.get(dataSync.getId())))
            .filter(
                dataSync -> matches(dataSync, queryLower) ||
                    containsIgnoreCase(projectNames.get(projectIds.get(dataSync.getId())), queryLower))
            .sorted(dataSyncComparator)
            .limit(limit)
            .map(dataSync -> {
                Long projectId = projectIds.get(dataSync.getId());

                return new DataSyncSearchResult(
                    dataSync.getId(), dataSync.getTitle(), dataSync.getDescription(), projectId,
                    projectNames.get(projectId));
            })
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.DATA_SYNC;
    }

    private static boolean containsIgnoreCase(@Nullable String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }

    private static boolean matches(DataSync dataSync, String query) {
        return containsIgnoreCase(dataSync.getTitle(), query) || containsIgnoreCase(dataSync.getDescription(), query);
    }
}
