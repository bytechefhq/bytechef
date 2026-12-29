/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AutomationWorkflowSearchAssetProviderTest {

    private final AutomationProjectSearchSource automationProjectSearchSource =
        mock(AutomationProjectSearchSource.class);
    private final ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final AutomationWorkflowSearchAssetProvider searchAssetProvider =
        new AutomationWorkflowSearchAssetProvider(
            automationProjectSearchSource, projectCodeWorkflowService, projectWorkflowService, workflowService);

    @BeforeEach
    void beforeEach() {
        List<Project> projects = List.of(createProject(5L, "Acme"), createProject(6L, "Billing"));
        List<ProjectWorkflow> projectWorkflows = List.of(
            createProjectWorkflow(1L, 5L, 2, "w1"), createProjectWorkflow(2L, 6L, 2, "w2"),
            createProjectWorkflow(3L, 6L, 1, "w3"), createProjectWorkflow(4L, 7L, 2, "w4"));
        List<Workflow> workflows = List.of(
            createWorkflow("w1", "Send invoice", null), createWorkflow("w2", "Import", "From acme"));

        when(automationProjectSearchSource.getProjects()).thenReturn(projects);
        when(projectCodeWorkflowService.getCodeWorkflowProjectIds()).thenReturn(List.of(5L));
        when(projectWorkflowService.getLatestProjectWorkflows()).thenReturn(projectWorkflows);
        when(workflowService.getWorkflows(List.of("w1", "w2"))).thenReturn(workflows);
    }

    @Test
    void testReturnsMatchesOfTheWorkflowBeforeMatchesOfTheProject() {
        List<AutomationWorkflowSearchResult> results = searchAssetProvider.search("ACME", 10, 0L);

        assertThat(results).containsExactly(
            new AutomationWorkflowSearchResult(2L, "Import", "From acme", 6L, "Billing", "uuid-2", false),
            new AutomationWorkflowSearchResult(1L, "Send invoice", null, 5L, "Acme", "uuid-1", true));
        assertThat(searchAssetProvider.getAssetType()).isEqualTo(EmbeddedSearchAssetType.AUTOMATION_WORKFLOW);
    }

    @Test
    void testLeavesOutRemovedWorkflowsAndWorkflowsOfOtherProjects() {
        List<AutomationWorkflowSearchResult> results = searchAssetProvider.search("", 10, 0L);

        assertThat(results).extracting(AutomationWorkflowSearchResult::id)
            .containsExactly(2L, 1L);
    }

    private static Project createProject(long id, String name) {
        Project project = mock(Project.class);

        when(project.getId()).thenReturn(id);
        when(project.getLastProjectVersion()).thenReturn(2);
        when(project.getName()).thenReturn(name);

        return project;
    }

    private static ProjectWorkflow createProjectWorkflow(
        long id, long projectId, int projectVersion, String workflowId) {

        ProjectWorkflow projectWorkflow = mock(ProjectWorkflow.class);

        when(projectWorkflow.getId()).thenReturn(id);
        when(projectWorkflow.getProjectId()).thenReturn(projectId);
        when(projectWorkflow.getProjectVersion()).thenReturn(projectVersion);
        when(projectWorkflow.getUuidAsString()).thenReturn("uuid-" + id);
        when(projectWorkflow.getWorkflowId()).thenReturn(workflowId);

        return projectWorkflow;
    }

    private static Workflow createWorkflow(String id, String label, String description) {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getDescription()).thenReturn(description);
        when(workflow.getId()).thenReturn(id);
        when(workflow.getLabel()).thenReturn(label);

        return workflow;
    }
}
