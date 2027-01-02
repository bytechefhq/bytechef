/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EnvironmentProjectFacadeTest {

    private static final long OTHER_WORKSPACE_ID = 200L;
    private static final long PROJECT_ID = 1L;
    private static final String WORKFLOW_ID = "workflow";
    private static final long WORKSPACE_ID = 100L;

    private final ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectFacade projectFacade = mock(ProjectFacade.class);
    private final ProjectOwnershipService projectOwnershipService = mock(ProjectOwnershipService.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

    private final EnvironmentProjectFacade environmentProjectFacade = new EnvironmentProjectFacadeImpl(
        projectCodeWorkflowService, projectDeploymentService, projectFacade, projectOwnershipService, projectService,
        projectWorkflowFacade, projectWorkflowService);

    @BeforeEach
    void beforeEach() {
        Project project = new Project();

        project.setId(PROJECT_ID);
        project.setName("project");
        project.setWorkspaceId(WORKSPACE_ID);
        project.publish("first");

        when(projectService.fetchProject(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectService.getProject(PROJECT_ID)).thenReturn(project);
    }

    @Test
    void testDeleteProject() {
        when(projectDeploymentService.getAllProjectDeployments(PROJECT_ID))
            .thenReturn(List.of(createProjectDeployment(Environment.STAGING)));

        environmentProjectFacade.deleteProject(WORKSPACE_ID, Environment.STAGING, PROJECT_ID);

        verify(projectFacade).deleteProject(PROJECT_ID);
    }

    @Test
    void testDeleteProjectDeployedToAnotherEnvironmentIsRefused() {
        when(projectDeploymentService.getAllProjectDeployments(PROJECT_ID)).thenReturn(
            List.of(
                createProjectDeployment(Environment.STAGING), createProjectDeployment(Environment.PRODUCTION)));

        assertThatThrownBy(
            () -> environmentProjectFacade.deleteProject(WORKSPACE_ID, Environment.STAGING, PROJECT_ID))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("PRODUCTION");

        verify(projectFacade, never()).deleteProject(anyLong());
    }

    @Test
    void testDeleteProjectOfAnotherWorkspaceIsNotFound() {
        assertThatThrownBy(
            () -> environmentProjectFacade.deleteProject(OTHER_WORKSPACE_ID, Environment.STAGING, PROJECT_ID))
                .isInstanceOf(NotFoundException.class);

        verify(projectFacade, never()).deleteProject(anyLong());
    }

    @Test
    void testDeleteWorkflow() {
        mockWorkflow(2);

        environmentProjectFacade.deleteWorkflow(WORKSPACE_ID, WORKFLOW_ID);

        verify(projectWorkflowFacade).deleteWorkflow(WORKFLOW_ID);
    }

    @Test
    void testDeleteWorkflowOfACodeProjectIsRefused() {
        mockWorkflow(2);

        when(projectCodeWorkflowService.getCodeWorkflowProjectIds()).thenReturn(List.of(PROJECT_ID));

        assertThatThrownBy(() -> environmentProjectFacade.deleteWorkflow(WORKSPACE_ID, WORKFLOW_ID))
            .isInstanceOf(ConfigurationException.class);

        verify(projectWorkflowFacade, never()).deleteWorkflow(anyString());
    }

    @Test
    void testDeleteWorkflowOfAPublishedVersionIsRefused() {
        mockWorkflow(1);

        assertThatThrownBy(() -> environmentProjectFacade.deleteWorkflow(WORKSPACE_ID, WORKFLOW_ID))
            .isInstanceOf(ConfigurationException.class);

        verify(projectWorkflowFacade, never()).deleteWorkflow(anyString());
    }

    @Test
    void testDeleteWorkflowOfAnotherWorkspaceIsNotFound() {
        mockWorkflow(2);

        assertThatThrownBy(() -> environmentProjectFacade.deleteWorkflow(OTHER_WORKSPACE_ID, WORKFLOW_ID))
            .isInstanceOf(NotFoundException.class);

        verify(projectWorkflowFacade, never()).deleteWorkflow(anyString());
    }

    @Test
    void testGetProjectOwnedByAnotherFeatureIsNotFound() {
        when(projectOwnershipService.getOwnedProjectIds(List.of(PROJECT_ID), EnumSet.allOf(ProjectOwner.class)))
            .thenReturn(Set.of(PROJECT_ID));

        assertThatThrownBy(() -> environmentProjectFacade.getProject(WORKSPACE_ID, PROJECT_ID))
            .isInstanceOf(NotFoundException.class);

        verify(projectFacade, never()).getProject(anyLong());
    }

    @Test
    void testGetProjectWorkflowsOfAnotherWorkspaceIsNotFound() {
        assertThatThrownBy(() -> environmentProjectFacade.getProjectWorkflows(OTHER_WORKSPACE_ID, PROJECT_ID))
            .isInstanceOf(NotFoundException.class);

        verify(projectWorkflowFacade, never()).getProjectWorkflows(anyLong());
    }

    @Test
    void testGetProjectsMarksTheCodeWorkflowProjectsWithOneLookup() {
        Project codeProject = new Project();

        codeProject.setId(PROJECT_ID + 1);
        codeProject.setName("code project");
        codeProject.setWorkspaceId(WORKSPACE_ID);

        Project visualProject = projectService.getProject(PROJECT_ID);

        when(projectFacade.getWorkspaceProjects(null, null, false, null, null, null, WORKSPACE_ID))
            .thenReturn(List.of(new ProjectDTO(visualProject), new ProjectDTO(codeProject)));
        when(projectCodeWorkflowService.getCodeWorkflowProjectIds()).thenReturn(List.of(PROJECT_ID + 1));

        assertThat(environmentProjectFacade.getProjects(WORKSPACE_ID))
            .extracting(ProjectDTO::id, ProjectDTO::codeWorkflow)
            .containsExactly(tuple(PROJECT_ID, false), tuple(PROJECT_ID + 1, true));

        verify(projectCodeWorkflowService, times(1)).getCodeWorkflowProjectIds();
    }

    private static ProjectDeployment createProjectDeployment(Environment environment) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(environment);
        projectDeployment.setProjectId(PROJECT_ID);

        return projectDeployment;
    }

    private void mockWorkflow(int projectVersion) {
        when(projectWorkflowService.fetchWorkflowProjectWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(new ProjectWorkflow(PROJECT_ID, projectVersion, WORKFLOW_ID)));
    }
}
