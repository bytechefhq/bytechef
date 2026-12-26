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

package com.bytechef.automation.ai.agent.search;

import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.ProjectService;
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
class AiAgentSearchAssetProvider implements SearchAssetProvider {

    private final AiAgentService aiAgentService;
    private final ProjectService projectService;
    private final ProjectVisibilityFilter projectVisibilityFilter;

    AiAgentSearchAssetProvider(
        AiAgentService aiAgentService, ProjectService projectService,
        ProjectVisibilityFilter projectVisibilityFilter) {

        this.aiAgentService = aiAgentService;
        this.projectService = projectService;
        this.projectVisibilityFilter = projectVisibilityFilter;
    }

    @Override
    public List<AiAgentSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        String queryLower = query.toLowerCase(Locale.ROOT);

        List<AiAgent> aiAgents = workspaceIds.stream()
            .flatMap(workspaceId -> aiAgentService.getAgents(workspaceId)
                .stream())
            .toList();

        if (aiAgents.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> projectIds = aiAgentService.getProjectIds(aiAgents);

        List<Long> distinctProjectIds = projectIds.values()
            .stream()
            .distinct()
            .toList();

        List<Project> visibleProjects = projectVisibilityFilter.filterVisible(
            projectService.getProjects(distinctProjectIds));

        Map<Long, String> projectNames = visibleProjects.stream()
            .collect(Collectors.toMap(Project::getId, Project::getName));

        Comparator<AiAgent> aiAgentComparator = Comparator
            .comparing((AiAgent aiAgent) -> !matches(aiAgent, queryLower))
            .thenComparing(AiAgent::getTitle, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(
                aiAgent -> projectNames.get(projectIds.get(aiAgent.getId())), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(AiAgent::getId);

        return aiAgents.stream()
            .filter(aiAgent -> projectNames.containsKey(projectIds.get(aiAgent.getId())))
            .filter(
                aiAgent -> matches(aiAgent, queryLower) ||
                    containsIgnoreCase(projectNames.get(projectIds.get(aiAgent.getId())), queryLower))
            .sorted(aiAgentComparator)
            .limit(limit)
            .map(aiAgent -> {
                Long projectId = projectIds.get(aiAgent.getId());

                return new AiAgentSearchResult(
                    aiAgent.getId(), aiAgent.getTitle(), aiAgent.getDescription(), projectId,
                    projectNames.get(projectId));
            })
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.AI_AGENT;
    }

    private static boolean containsIgnoreCase(@Nullable String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }

    private static boolean matches(AiAgent aiAgent, String query) {
        return containsIgnoreCase(aiAgent.getTitle(), query) || containsIgnoreCase(aiAgent.getDescription(), query);
    }
}
