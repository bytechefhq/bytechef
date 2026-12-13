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
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ProjectDeploymentSearchAssetProviderTest {

    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final ProjectDeploymentSearchAssetProvider projectDeploymentSearchAssetProvider =
        new ProjectDeploymentSearchAssetProvider(projectDeploymentService, projectService);

    @BeforeEach
    void beforeEach() {
        Project project = mock(Project.class);

        when(project.getId()).thenReturn(5L);
        when(project.getName()).thenReturn("Text helper");
        when(project.getWorkspaceId()).thenReturn(10L);

        List<ProjectDeployment> deployments = List.of(
            createProjectDeployment(1L, 0L), createProjectDeployment(2L, 1L), createProjectDeployment(3L, 2L));

        when(projectDeploymentService.getProjectDeployments(false, null, null, null, null)).thenReturn(deployments);
        when(projectService.getProjects(List.of(5L))).thenReturn(List.of(project));
    }

    @Test
    void testReturnsDeploymentsOfEveryEnvironmentWithoutEnvironment() {
        List<ProjectDeploymentSearchResult> results = projectDeploymentSearchAssetProvider.search(
            "text", 10, Set.of(10L));

        assertThat(results).extracting(ProjectDeploymentSearchResult::id)
            .containsExactly(1L, 2L, 3L);
    }

    @Test
    void testReturnsOnlyDeploymentsOfTheEnvironment() {
        List<ProjectDeploymentSearchResult> results = projectDeploymentSearchAssetProvider.search(
            "text", 10, Set.of(10L), 2L);

        assertThat(results).extracting(ProjectDeploymentSearchResult::id)
            .containsExactly(3L);
    }

    private static ProjectDeployment createProjectDeployment(long id, long environmentId) {
        ProjectDeployment projectDeployment = mock(ProjectDeployment.class);

        when(projectDeployment.getEnvironmentId()).thenReturn(environmentId);
        when(projectDeployment.getId()).thenReturn(id);
        when(projectDeployment.getProjectId()).thenReturn(5L);

        return projectDeployment;
    }
}
