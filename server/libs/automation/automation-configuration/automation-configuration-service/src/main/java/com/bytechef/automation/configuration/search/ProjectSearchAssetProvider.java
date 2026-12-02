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

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
class ProjectSearchAssetProvider implements SearchAssetProvider {

    private final ProjectService projectService;
    private final ProjectVisibilityFilter projectVisibilityFilter;
    private final ProjectWorkflowService projectWorkflowService;

    ProjectSearchAssetProvider(
        ProjectService projectService, ProjectVisibilityFilter projectVisibilityFilter,
        ProjectWorkflowService projectWorkflowService) {
        this.projectService = projectService;
        this.projectVisibilityFilter = projectVisibilityFilter;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public List<ProjectSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        String queryLower = query.toLowerCase(Locale.ROOT);

        List<Project> visibleProjects = projectVisibilityFilter.filterVisible(
            projectService.getProjects(null, null, null, null, null, null)
                .stream()
                .filter(project -> workspaceIds.contains(project.getWorkspaceId()))
                .toList());

        List<Project> projects = visibleProjects.stream()
            .filter(
                project -> containsIgnoreCase(project.getName(), queryLower) ||
                    containsIgnoreCase(project.getDescription(), queryLower))
            .limit(limit)
            .toList();

        Map<Long, Long> projectWorkflowIds = getFirstProjectWorkflowIds(projects);

        return projects.stream()
            .map(
                project -> new ProjectSearchResult(
                    project.getId(), project.getName(), project.getDescription(),
                    projectWorkflowIds.get(project.getId())))
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.PROJECT;
    }

    private boolean containsIgnoreCase(String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }

    private Map<Long, Long> getFirstProjectWorkflowIds(List<Project> projects) {
        if (projects.isEmpty()) {
            return Map.of();
        }

        Map<Long, Integer> lastProjectVersions = projects.stream()
            .collect(Collectors.toMap(Project::getId, Project::getLastProjectVersion));

        return projectWorkflowService.getProjectWorkflows(List.copyOf(lastProjectVersions.keySet()))
            .stream()
            .filter(
                projectWorkflow -> Objects.equals(
                    lastProjectVersions.get(projectWorkflow.getProjectId()), projectWorkflow.getProjectVersion()))
            .filter(projectWorkflow -> !projectWorkflow.getType()
                .isGenerated())
            .collect(Collectors.toMap(ProjectWorkflow::getProjectId, ProjectWorkflow::getId, Math::min));
    }
}
