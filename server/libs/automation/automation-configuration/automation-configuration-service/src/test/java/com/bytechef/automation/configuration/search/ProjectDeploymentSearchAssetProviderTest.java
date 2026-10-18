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

package com.bytechef.automation.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * A deployment is exactly as visible as the project it deploys, in search as everywhere else.
 *
 * @author Ivica Cardic
 */
class ProjectDeploymentSearchAssetProviderTest {

    private static final long HIDDEN_PROJECT_ID = 2L;
    private static final long VISIBLE_PROJECT_ID = 1L;

    @Test
    void testSearchDropsDeploymentsOfProjectsTheFilterHides() {
        ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
        ProjectService projectService = mock(ProjectService.class);

        when(projectDeploymentService.getProjectDeployments(false, null, null, null, null)).thenReturn(
            List.of(projectDeployment(10L, VISIBLE_PROJECT_ID), projectDeployment(11L, HIDDEN_PROJECT_ID)));
        when(projectService.getProjects(List.of(VISIBLE_PROJECT_ID, HIDDEN_PROJECT_ID)))
            .thenReturn(List.of(project(VISIBLE_PROJECT_ID), project(HIDDEN_PROJECT_ID)));

        ProjectDeploymentSearchAssetProvider projectDeploymentSearchAssetProvider =
            new ProjectDeploymentSearchAssetProvider(
                projectDeploymentService, projectService,
                new ProjectVisibilityFilter(objectProvider(visibleOnly(VISIBLE_PROJECT_ID))));

        List<ProjectDeploymentSearchResult> projectDeploymentSearchResults =
            projectDeploymentSearchAssetProvider.search("project", 10, Set.of(9L));

        assertThat(projectDeploymentSearchResults).extracting(ProjectDeploymentSearchResult::id)
            .containsExactly(10L);
    }

    @Test
    void testReturnsDeploymentsOfEveryEnvironmentWithoutEnvironment() {
        List<ProjectDeploymentSearchResult> results = createProvider().search("project", 10, Set.of(9L));

        assertThat(results).extracting(ProjectDeploymentSearchResult::id)
            .containsExactly(1L, 2L, 3L);
    }

    @Test
    void testReturnsOnlyDeploymentsOfTheEnvironment() {
        List<ProjectDeploymentSearchResult> results = createProvider().search("project", 10, Set.of(9L), 2L);

        assertThat(results).extracting(ProjectDeploymentSearchResult::id)
            .containsExactly(3L);
    }

    private static ProjectDeploymentSearchAssetProvider createProvider() {
        ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
        ProjectService projectService = mock(ProjectService.class);

        List<ProjectDeployment> projectDeployments = List.of(
            projectDeployment(1L, Environment.DEVELOPMENT), projectDeployment(2L, Environment.STAGING),
            projectDeployment(3L, Environment.PRODUCTION));

        when(projectDeploymentService.getProjectDeployments(false, null, null, null, null))
            .thenReturn(projectDeployments);
        when(projectService.getProjects(List.of(VISIBLE_PROJECT_ID))).thenReturn(List.of(project(VISIBLE_PROJECT_ID)));

        return new ProjectDeploymentSearchAssetProvider(
            projectDeploymentService, projectService,
            new ProjectVisibilityFilter(objectProvider(visibleOnly(VISIBLE_PROJECT_ID))));
    }

    private static ProjectDeployment projectDeployment(long id, Environment environment) {
        ProjectDeployment projectDeployment = projectDeployment(id, VISIBLE_PROJECT_ID);

        projectDeployment.setEnvironment(environment);

        return projectDeployment;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<ResourceVisibilityResolver> objectProvider(
        ResourceVisibilityResolver resourceVisibilityResolver) {

        ObjectProvider<ResourceVisibilityResolver> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable()).thenReturn(resourceVisibilityResolver);

        return objectProvider;
    }

    private static Project project(long id) {
        return project(id, "project-" + id);
    }

    private static Project project(long id, String name) {
        Project project = new Project();

        project.setId(id);
        project.setName(name);
        project.setWorkspaceId(9L);
        project.setVisibility(ResourceVisibility.WORKSPACE);

        return project;
    }

    private static ProjectDeployment projectDeployment(long id, long projectId) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setId(id);
        projectDeployment.setProjectId(projectId);

        return projectDeployment;
    }

    private static ResourceVisibilityResolver visibleOnly(long visibleId) {
        return (resourceType, workspaceId, candidates) -> candidates.stream()
            .map(VisibilityRecord::id)
            .filter(id -> id == visibleId)
            .collect(Collectors.toSet());
    }
}
