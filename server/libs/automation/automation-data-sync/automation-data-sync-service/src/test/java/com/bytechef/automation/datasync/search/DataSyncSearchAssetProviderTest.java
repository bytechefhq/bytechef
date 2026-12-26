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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.service.DataSyncService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class DataSyncSearchAssetProviderTest {

    private final DataSyncService dataSyncService = mock(DataSyncService.class);
    private final ProjectService projectService = mock(ProjectService.class);

    private DataSyncSearchAssetProvider searchAssetProvider;

    @BeforeEach
    void beforeEach() {
        searchAssetProvider = new DataSyncSearchAssetProvider(
            dataSyncService, projectService, projectVisibilityFilterHiding(Set.of()));

        List<DataSync> dataSyncs = List.of(
            createDataSync(1L, "Support helper"), createDataSync(2L, "Order lookup"),
            createDataSync(3L, "Order orphan"));
        List<Project> projects = List.of(createProject(100L, "Orders"), createProject(200L, "Helpdesk"));

        when(dataSyncService.getDataSyncs(10L)).thenReturn(dataSyncs);
        when(dataSyncService.getProjectIds(anyCollection())).thenReturn(Map.of(1L, 100L, 2L, 200L));
        when(projectService.getProjects(anyList())).thenReturn(projects);
    }

    @Test
    void testSearchPutsOwnMatchesBeforeProjectMatches() {
        List<DataSyncSearchResult> results = searchAssetProvider.search("ORDER", 10, Set.of(10L));

        assertThat(results).containsExactly(
            new DataSyncSearchResult(2L, "Order lookup", null, 200L, "Helpdesk"),
            new DataSyncSearchResult(1L, "Support helper", null, 100L, "Orders"));
    }

    @Test
    void testSearchAppliesLimit() {
        assertThat(searchAssetProvider.search("order", 1, Set.of(10L)))
            .extracting(DataSyncSearchResult::id)
            .containsExactly(2L);
    }

    @Test
    void testSearchLeavesOutHiddenProjects() {
        DataSyncSearchAssetProvider hidingSearchAssetProvider = new DataSyncSearchAssetProvider(
            dataSyncService, projectService, projectVisibilityFilterHiding(Set.of(200L)));

        assertThat(hidingSearchAssetProvider.search("order", 10, Set.of(10L)))
            .extracting(DataSyncSearchResult::id)
            .containsExactly(1L);
        assertThat(hidingSearchAssetProvider.search("helpdesk", 10, Set.of(10L))).isEmpty();
    }

    @Test
    void testSearchReturnsNothingForOtherWorkspace() {
        assertThat(searchAssetProvider.search("order", 10, Set.of(20L))).isEmpty();
    }

    @Test
    void testSearchSortsSameNamedResultsByProjectNameBeforeLimit() {
        List<DataSync> dataSyncs = List.of(
            createDataSync(1L, "Daily"), createDataSync(2L, "Daily report"), createDataSync(3L, "Daily"),
            createDataSync(4L, "daily"));
        List<Project> projects = List.of(
            createProject(100L, "Webhook"), createProject(200L, "array error bug"), createProject(300L, "Slack"));

        when(dataSyncService.getDataSyncs(10L)).thenReturn(dataSyncs);
        when(dataSyncService.getProjectIds(anyCollection())).thenReturn(Map.of(1L, 100L, 2L, 200L, 3L, 300L, 4L, 200L));
        when(projectService.getProjects(anyList())).thenReturn(projects);

        assertThat(searchAssetProvider.search("daily", 10, Set.of(10L)))
            .extracting(DataSyncSearchResult::id)
            .containsExactly(4L, 3L, 1L, 2L);
        assertThat(searchAssetProvider.search("daily", 2, Set.of(10L)))
            .extracting(DataSyncSearchResult::id)
            .containsExactly(4L, 3L);
    }

    private static DataSync createDataSync(long id, String title) {
        DataSync dataSync = mock(DataSync.class);

        when(dataSync.getId()).thenReturn(id);
        when(dataSync.getTitle()).thenReturn(title);

        return dataSync;
    }

    private static Project createProject(long id, String name) {
        Project project = mock(Project.class);

        when(project.getId()).thenReturn(id);
        when(project.getName()).thenReturn(name);

        return project;
    }

    private static ProjectVisibilityFilter projectVisibilityFilterHiding(Set<Long> hiddenProjectIds) {
        ResourceVisibilityResolver resourceVisibilityResolver = (resourceType, workspaceId, candidates) -> candidates
            .stream()
            .map(VisibilityRecord::id)
            .filter(projectId -> !hiddenProjectIds.contains(projectId))
            .collect(Collectors.toSet());

        @SuppressWarnings("unchecked")
        ObjectProvider<ResourceVisibilityResolver> resourceVisibilityResolverProvider = mock(ObjectProvider.class);

        when(resourceVisibilityResolverProvider.getIfAvailable()).thenReturn(resourceVisibilityResolver);

        return new ProjectVisibilityFilter(resourceVisibilityResolverProvider);
    }
}
