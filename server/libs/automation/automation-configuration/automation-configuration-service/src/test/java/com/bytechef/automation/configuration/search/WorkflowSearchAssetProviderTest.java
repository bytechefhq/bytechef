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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class WorkflowSearchAssetProviderTest {

    @Test
    void testReturnsOnlyWorkflowsOfCallerWorkspaceProjectsUpToLimit() {
        ProjectService projectService = mock(ProjectService.class);
        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
        WorkflowService workflowService = mock(WorkflowService.class);

        List<Project> projects = List.of(createProject(200L, "Shop"));

        when(projectService.getWorkspaceProjectIds(10L)).thenReturn(List.of(200L));
        when(projectService.getProjects(List.of(200L))).thenReturn(projects);

        List<ProjectWorkflow> projectWorkflows = List.of(
            createProjectWorkflow(1L, 100L, "w1"), createProjectWorkflow(2L, 100L, "w2"),
            createProjectWorkflow(3L, 200L, "w3"), createProjectWorkflow(4L, 200L, "w4"));
        List<Workflow> workflows = List.of(
            createWorkflow("w1", "Order foreign"), createWorkflow("w2", "Order foreign 2"),
            createWorkflow("w3", "Order own"), createWorkflow("w4", "Order own 2"));

        when(projectWorkflowService.getLatestProjectWorkflows()).thenReturn(projectWorkflows);
        when(workflowService.getWorkflows(anyList())).thenReturn(workflows);

        WorkflowSearchAssetProvider workflowSearchAssetProvider = new WorkflowSearchAssetProvider(
            projectService, permissiveProjectVisibilityFilter(), projectWorkflowService, workflowService);

        List<WorkflowSearchResult> results = workflowSearchAssetProvider.search("order", 1, Set.of(10L));

        assertThat(results).extracting(WorkflowSearchResult::id)
            .containsExactly(3L);
    }

    @Test
    void testSearchReturnsWorkflowsOfMatchingProjectAfterOwnMatches() {
        ProjectService projectService = mock(ProjectService.class);
        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
        WorkflowService workflowService = mock(WorkflowService.class);

        List<Project> projects = List.of(createProject(100L, "Orders"), createProject(200L, "Shop"));
        List<ProjectWorkflow> projectWorkflows = List.of(
            createProjectWorkflow(1L, 100L, "w1"), createProjectWorkflow(2L, 200L, "w2"),
            createProjectWorkflow(3L, 200L, "w3"));
        List<Workflow> workflows = List.of(
            createWorkflow("w1", "Send invoice"), createWorkflow("w2", "Import order"),
            createWorkflow("w3", "Clean up"));

        when(projectService.getWorkspaceProjectIds(10L)).thenReturn(List.of(100L, 200L));
        when(projectService.getProjects(anyList())).thenReturn(projects);
        when(projectWorkflowService.getLatestProjectWorkflows()).thenReturn(projectWorkflows);
        when(workflowService.getWorkflows(anyList())).thenReturn(workflows);

        WorkflowSearchAssetProvider workflowSearchAssetProvider = new WorkflowSearchAssetProvider(
            projectService, permissiveProjectVisibilityFilter(), projectWorkflowService, workflowService);

        List<WorkflowSearchResult> results = workflowSearchAssetProvider.search("order", 10, Set.of(10L));

        assertThat(results).containsExactly(
            new WorkflowSearchResult(2L, 200L, "Shop", "Import order", null),
            new WorkflowSearchResult(1L, 100L, "Orders", "Send invoice", null));
    }

    @Test
    void testSearchLeavesOutWorkflowsOfHiddenProjects() {
        ProjectService projectService = mock(ProjectService.class);
        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
        WorkflowService workflowService = mock(WorkflowService.class);

        List<Project> projects = List.of(createProject(100L, "Orders"), createProject(200L, "Shop"));
        List<ProjectWorkflow> projectWorkflows = List.of(
            createProjectWorkflow(1L, 100L, "w1"), createProjectWorkflow(2L, 100L, "w2"),
            createProjectWorkflow(3L, 200L, "w3"));
        List<Workflow> workflows = List.of(
            createWorkflow("w1", "Import order"), createWorkflow("w2", "Clean up"),
            createWorkflow("w3", "Export order"));

        when(projectService.getWorkspaceProjectIds(10L)).thenReturn(List.of(100L, 200L));
        when(projectService.getProjects(anyList())).thenReturn(projects);
        when(projectWorkflowService.getLatestProjectWorkflows()).thenReturn(projectWorkflows);
        when(workflowService.getWorkflows(anyList())).thenReturn(workflows);

        WorkflowSearchAssetProvider workflowSearchAssetProvider = new WorkflowSearchAssetProvider(
            projectService, projectVisibilityFilterHiding(Set.of(100L)), projectWorkflowService, workflowService);

        assertThat(workflowSearchAssetProvider.search("order", 10, Set.of(10L)))
            .extracting(WorkflowSearchResult::id)
            .containsExactly(3L);
    }

    @Test
    void testSearchSortsSameNamedWorkflowsByProjectNameBeforeLimit() {
        ProjectService projectService = mock(ProjectService.class);
        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
        WorkflowService workflowService = mock(WorkflowService.class);

        List<Project> projects = List.of(
            createProject(100L, "Webhook"), createProject(200L, "array error bug"), createProject(300L, "Slack"));
        List<ProjectWorkflow> projectWorkflows = List.of(
            createProjectWorkflow(1L, 100L, "w1"), createProjectWorkflow(2L, 200L, "w2"),
            createProjectWorkflow(3L, 300L, "w3"), createProjectWorkflow(4L, 200L, "w4"));
        List<Workflow> workflows = List.of(
            createWorkflow("w1", "workflow1"), createWorkflow("w2", "workflow1 (2)"),
            createWorkflow("w3", "workflow1"), createWorkflow("w4", "workflow1"));

        when(projectService.getWorkspaceProjectIds(10L)).thenReturn(List.of(100L, 200L, 300L));
        when(projectService.getProjects(anyList())).thenReturn(projects);
        when(projectWorkflowService.getLatestProjectWorkflows()).thenReturn(projectWorkflows);
        when(workflowService.getWorkflows(anyList())).thenReturn(workflows);

        WorkflowSearchAssetProvider workflowSearchAssetProvider = new WorkflowSearchAssetProvider(
            projectService, permissiveProjectVisibilityFilter(), projectWorkflowService, workflowService);

        assertThat(workflowSearchAssetProvider.search("workflow1", 10, Set.of(10L)))
            .extracting(WorkflowSearchResult::id)
            .containsExactly(4L, 3L, 1L, 2L);
        assertThat(workflowSearchAssetProvider.search("workflow1", 2, Set.of(10L)))
            .extracting(WorkflowSearchResult::id)
            .containsExactly(4L, 3L);
    }

    private static Project createProject(long id, String name) {
        Project project = mock(Project.class);

        when(project.getId()).thenReturn(id);
        when(project.getName()).thenReturn(name);

        return project;
    }

    private static ProjectWorkflow createProjectWorkflow(long id, long projectId, String workflowId) {
        ProjectWorkflow projectWorkflow = mock(ProjectWorkflow.class);

        when(projectWorkflow.getId()).thenReturn(id);
        when(projectWorkflow.getProjectId()).thenReturn(projectId);
        when(projectWorkflow.getWorkflowId()).thenReturn(workflowId);
        when(projectWorkflow.getType()).thenReturn(ProjectWorkflowType.WORKFLOW);

        return projectWorkflow;
    }

    private static Workflow createWorkflow(String id, String label) {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getId()).thenReturn(id);
        when(workflow.getLabel()).thenReturn(label);

        return workflow;
    }

    private static ProjectVisibilityFilter permissiveProjectVisibilityFilter() {
        return projectVisibilityFilterHiding(Set.of());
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
