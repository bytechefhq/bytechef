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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
class WorkflowSearchAssetProvider implements SearchAssetProvider {

    private final ProjectService projectService;
    private final ProjectVisibilityFilter projectVisibilityFilter;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    WorkflowSearchAssetProvider(
        ProjectService projectService, ProjectVisibilityFilter projectVisibilityFilter,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService) {

        this.projectService = projectService;
        this.projectVisibilityFilter = projectVisibilityFilter;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    public List<WorkflowSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        String queryLower = query.toLowerCase(Locale.ROOT);

        Set<Long> projectIds = workspaceIds.stream()
            .flatMap(workspaceId -> projectService.getWorkspaceProjectIds(workspaceId)
                .stream())
            .collect(Collectors.toSet());

        if (projectIds.isEmpty()) {
            return List.of();
        }

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getLatestProjectWorkflows()
            .stream()
            .filter(projectWorkflow -> !projectWorkflow.getType()
                .isGenerated())
            .filter(projectWorkflow -> projectIds.contains(projectWorkflow.getProjectId()))
            .toList();

        if (projectWorkflows.isEmpty()) {
            return List.of();
        }

        List<String> workflowIds = projectWorkflows.stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        List<Workflow> workflows = workflowService.getWorkflows(workflowIds);

        Map<String, Workflow> workflowIdToWorkflow = workflows.stream()
            .collect(Collectors.toMap(Workflow::getId, Function.identity()));

        List<Project> projects = projectService.getProjects(List.copyOf(projectIds));

        Set<Long> visibleProjectIds = projectVisibilityFilter.visibleProjectIds(projects);

        Map<Long, String> projectNames = projects.stream()
            .filter(project -> visibleProjectIds.contains(project.getId()))
            .collect(Collectors.toMap(Project::getId, Project::getName));

        Comparator<ProjectWorkflow> projectWorkflowComparator = Comparator
            .comparing(
                (ProjectWorkflow projectWorkflow) -> !matches(
                    workflowIdToWorkflow.get(projectWorkflow.getWorkflowId()), queryLower))
            .thenComparing(
                projectWorkflow -> getName(workflowIdToWorkflow.get(projectWorkflow.getWorkflowId())),
                String.CASE_INSENSITIVE_ORDER)
            .thenComparing(
                projectWorkflow -> projectNames.get(projectWorkflow.getProjectId()), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(ProjectWorkflow::getId);

        return projectWorkflows.stream()
            .filter(projectWorkflow -> workflowIdToWorkflow.containsKey(projectWorkflow.getWorkflowId()))
            .filter(projectWorkflow -> projectNames.containsKey(projectWorkflow.getProjectId()))
            .filter(
                projectWorkflow -> matches(workflowIdToWorkflow.get(projectWorkflow.getWorkflowId()), queryLower) ||
                    containsIgnoreCase(projectNames.get(projectWorkflow.getProjectId()), queryLower))
            .sorted(projectWorkflowComparator)
            .limit(limit)
            .map(projectWorkflow -> {
                Workflow workflow = workflowIdToWorkflow.get(projectWorkflow.getWorkflowId());

                return new WorkflowSearchResult(
                    projectWorkflow.getId(), projectWorkflow.getProjectId(),
                    projectNames.get(projectWorkflow.getProjectId()), getName(workflow), workflow.getDescription());
            })
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.WORKFLOW;
    }

    private boolean containsIgnoreCase(String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }

    private String getName(Workflow workflow) {
        return workflow.getLabel() != null ? workflow.getLabel() : workflow.getId();
    }

    private boolean matches(Workflow workflow, String query) {
        return containsIgnoreCase(workflow.getLabel(), query) || containsIgnoreCase(workflow.getDescription(), query);
    }
}
