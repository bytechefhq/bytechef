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

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.embedded.configuration.domain.AutomationProject;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AutomationProjectSearchAssetProviderTest {

    private final AutomationProjectService automationProjectService = mock(AutomationProjectService.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final AutomationProjectSearchAssetProvider searchAssetProvider = new AutomationProjectSearchAssetProvider(
        new AutomationProjectSearchSource(automationProjectService, projectService));

    @BeforeEach
    void beforeEach() {
        List<Project> projects = List.of(
            createProject(1L, "sales sync", null, Workspace.DEFAULT_WORKSPACE_ID),
            createProject(2L, "Billing", "Sales invoices", Workspace.DEFAULT_WORKSPACE_ID),
            createProject(3L, "Support", null, Workspace.DEFAULT_WORKSPACE_ID),
            createProject(4L, "Sales elsewhere", null, Workspace.DEFAULT_WORKSPACE_ID + 1));

        when(automationProjectService.getAutomationProjects()).thenReturn(
            List.of(
                new AutomationProject(1L), new AutomationProject(2L), new AutomationProject(3L),
                new AutomationProject(4L)));
        when(projectService.getProjects(List.of(1L, 2L, 3L, 4L))).thenReturn(projects);
    }

    @Test
    void testMatchesNameAndDescriptionOfAutomationProjectsSortedByName() {
        List<AutomationProjectSearchResult> results = searchAssetProvider.search("SALES", 10, null);

        assertThat(results).extracting(AutomationProjectSearchResult::id)
            .containsExactly(2L, 1L);
        assertThat(searchAssetProvider.getAssetType()).isEqualTo(EmbeddedSearchAssetType.AUTOMATION_PROJECT);
    }

    @Test
    void testReturnsNoMoreThanTheLimit() {
        assertThat(searchAssetProvider.search("", 1, null)).hasSize(1);
    }

    @Test
    void testReturnsNothingWithoutAutomationProjects() {
        when(automationProjectService.getAutomationProjects()).thenReturn(List.of());

        assertThat(searchAssetProvider.search("", 10, null)).isEmpty();
    }

    private static Project createProject(long id, String name, String description, long workspaceId) {
        Project project = mock(Project.class);

        when(project.getDescription()).thenReturn(description);
        when(project.getId()).thenReturn(id);
        when(project.getName()).thenReturn(name);
        when(project.getWorkspaceId()).thenReturn(workspaceId);

        return project;
    }
}
