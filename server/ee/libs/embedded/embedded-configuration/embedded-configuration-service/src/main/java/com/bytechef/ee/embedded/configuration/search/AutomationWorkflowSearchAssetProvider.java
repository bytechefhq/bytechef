/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AutomationWorkflowSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final AutomationProjectSearchSource automationProjectSearchSource;
    private final ProjectCodeWorkflowService projectCodeWorkflowService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    AutomationWorkflowSearchAssetProvider(
        AutomationProjectSearchSource automationProjectSearchSource,
        ProjectCodeWorkflowService projectCodeWorkflowService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.automationProjectSearchSource = automationProjectSearchSource;
        this.projectCodeWorkflowService = projectCodeWorkflowService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public List<AutomationWorkflowSearchResult> search(String query, int limit, @Nullable Long environmentId) {
        Map<Long, Project> projects = automationProjectSearchSource.getProjects()
            .stream()
            .collect(Collectors.toMap(Project::getId, Function.identity()));

        if (projects.isEmpty()) {
            return List.of();
        }

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getLatestProjectWorkflows()
            .stream()
            .filter(projectWorkflow -> isInDraft(projectWorkflow, projects.get(projectWorkflow.getProjectId())))
            .toList();

        if (projectWorkflows.isEmpty()) {
            return List.of();
        }

        List<String> workflowIds = projectWorkflows.stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        Map<String, Workflow> workflows = workflowService.getWorkflows(workflowIds)
            .stream()
            .collect(Collectors.toMap(Workflow::getId, Function.identity()));

        Set<Long> codeWorkflowProjectIds = Set.copyOf(projectCodeWorkflowService.getCodeWorkflowProjectIds());

        return projectWorkflows.stream()
            .filter(projectWorkflow -> workflows.containsKey(projectWorkflow.getWorkflowId()))
            .map(projectWorkflow -> toSearchResult(
                projectWorkflow, projects.get(projectWorkflow.getProjectId()),
                workflows.get(projectWorkflow.getWorkflowId()), codeWorkflowProjectIds))
            .filter(result -> matches(result, query) || Strings.CI.contains(result.projectName(), query))
            .sorted(
                Comparator.comparing((AutomationWorkflowSearchResult result) -> !matches(result, query))
                    .thenComparing(AutomationWorkflowSearchResult::name, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(AutomationWorkflowSearchResult::projectName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(AutomationWorkflowSearchResult::id))
            .limit(limit)
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.AUTOMATION_WORKFLOW;
    }

    private static boolean isInDraft(ProjectWorkflow projectWorkflow, @Nullable Project project) {
        return project != null && projectWorkflow.getProjectVersion() == project.getLastProjectVersion();
    }

    private static boolean matches(AutomationWorkflowSearchResult result, String query) {
        return Strings.CI.contains(result.name(), query) || Strings.CI.contains(result.description(), query);
    }

    private static AutomationWorkflowSearchResult toSearchResult(
        ProjectWorkflow projectWorkflow, Project project, Workflow workflow, Set<Long> codeWorkflowProjectIds) {

        String label = workflow.getLabel();

        return new AutomationWorkflowSearchResult(
            projectWorkflow.getId(), label == null ? workflow.getId() : label, workflow.getDescription(),
            project.getId(), project.getName(), projectWorkflow.getUuidAsString(),
            codeWorkflowProjectIds.contains(project.getId()));
    }
}
