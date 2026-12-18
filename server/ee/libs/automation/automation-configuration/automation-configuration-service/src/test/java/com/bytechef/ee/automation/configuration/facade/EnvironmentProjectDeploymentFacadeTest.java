/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.dto.WorkflowConfigurationDTO;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EnvironmentProjectDeploymentFacadeTest {

    private static final String NEW_WORKFLOW_ID = "workflow2";
    private static final long OTHER_WORKSPACE_ID = 200L;
    private static final long PROJECT_DEPLOYMENT_ID = 10L;
    private static final long PROJECT_ID = 1L;
    private static final String WORKFLOW_ID = "workflow1";
    private static final UUID WORKFLOW_UUID = UUID.fromString("7b1ea9a2-31ab-4f0c-9a25-9ea8e8a60001");
    private static final long WORKSPACE_ID = 100L;

    private final ComponentConnectionFacade componentConnectionFacade = mock(ComponentConnectionFacade.class);
    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService =
        mock(ProjectDeploymentWorkflowService.class);
    private final ProjectOwnershipService projectOwnershipService = mock(ProjectOwnershipService.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final WorkspaceConnectionFacade workspaceConnectionFacade = mock(WorkspaceConnectionFacade.class);

    private final EnvironmentProjectDeploymentFacade environmentProjectDeploymentFacade =
        new EnvironmentProjectDeploymentFacadeImpl(
            componentConnectionFacade, projectDeploymentFacade, projectDeploymentService,
            projectDeploymentWorkflowService, projectOwnershipService, projectService, projectWorkflowService,
            workflowService, workspaceConnectionFacade);

    private final ProjectDeployment projectDeployment = new ProjectDeployment();
    private final ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

    @BeforeEach
    void beforeEach() {
        Project project = new Project();

        project.setId(PROJECT_ID);
        project.setName("project");
        project.setWorkspaceId(WORKSPACE_ID);
        project.publish("first");
        project.publish("second");

        when(projectService.fetchProject(PROJECT_ID)).thenReturn(Optional.of(project));

        projectDeployment.setEnabled(true);
        projectDeployment.setEnvironment(Environment.STAGING);
        projectDeployment.setId(PROJECT_DEPLOYMENT_ID);
        projectDeployment.setName("deployment");
        projectDeployment.setProjectId(PROJECT_ID);
        projectDeployment.setProjectVersion(1);

        when(projectDeploymentService.fetchProjectDeployment(PROJECT_DEPLOYMENT_ID))
            .thenReturn(Optional.of(projectDeployment));
        when(
            projectDeploymentService.getProjectDeployments(
                false, Environment.STAGING, PROJECT_ID, null, WORKSPACE_ID))
                    .thenReturn(List.of(projectDeployment));

        projectDeploymentWorkflow.setEnabled(true);
        projectDeploymentWorkflow.setInputs(Map.of("channel", "general"));
        projectDeploymentWorkflow.setProjectDeploymentId(PROJECT_DEPLOYMENT_ID);
        projectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(PROJECT_DEPLOYMENT_ID))
            .thenReturn(List.of(projectDeploymentWorkflow));

        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 1))
            .thenReturn(List.of(new ProjectWorkflow(PROJECT_ID, 1, WORKFLOW_ID, WORKFLOW_UUID)));
        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 2))
            .thenReturn(List.of(new ProjectWorkflow(PROJECT_ID, 2, NEW_WORKFLOW_ID, WORKFLOW_UUID)));

        mockWorkflow(WORKFLOW_ID, "{\"tasks\": []}");
        mockWorkflow(NEW_WORKFLOW_ID, "{\"tasks\": []}");
    }

    @Test
    void testCreateProjectDeploymentDefaultsToTheLastPublishedVersionAndTheProjectName() {
        when(projectDeploymentFacade.createProjectDeployment(any(ProjectDeploymentDTO.class)))
            .thenReturn(PROJECT_DEPLOYMENT_ID);

        long projectDeploymentId = environmentProjectDeploymentFacade.createProjectDeployment(
            WORKSPACE_ID, Environment.STAGING, PROJECT_ID, null, null, null, true, List.of());

        assertThat(projectDeploymentId).isEqualTo(PROJECT_DEPLOYMENT_ID);

        ProjectDeploymentDTO projectDeploymentDTO = captureCreated();

        assertThat(projectDeploymentDTO.environment()).isEqualTo(Environment.STAGING);
        assertThat(projectDeploymentDTO.name()).isEqualTo("project");
        assertThat(projectDeploymentDTO.projectVersion()).isEqualTo(2);

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO = getSingleWorkflow(projectDeploymentDTO);

        assertThat(projectDeploymentWorkflowDTO.enabled()).isTrue();
        assertThat(projectDeploymentWorkflowDTO.workflowId()).isEqualTo(NEW_WORKFLOW_ID);

        verify(projectDeploymentFacade).enableProjectDeployment(PROJECT_DEPLOYMENT_ID, true);
    }

    @Test
    void testCreateProjectDeploymentLeavesAWorkflowWithAMissingRequiredInputDisabled() {
        mockWorkflow(
            NEW_WORKFLOW_ID,
            "{\"inputs\": [{\"name\": \"channel\", \"type\": \"string\", \"required\": true}], \"tasks\": []}");

        environmentProjectDeploymentFacade.createProjectDeployment(
            WORKSPACE_ID, Environment.STAGING, PROJECT_ID, 2, "name", null, false, List.of());

        assertThat(getSingleWorkflow(captureCreated()).enabled()).isFalse();

        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());
    }

    @Test
    void testCreateProjectDeploymentEnablesAWorkflowOnceItsRequiredInputIsGiven() {
        mockWorkflow(
            NEW_WORKFLOW_ID,
            "{\"inputs\": [{\"name\": \"channel\", \"type\": \"string\", \"required\": true}], \"tasks\": []}");

        environmentProjectDeploymentFacade.createProjectDeployment(
            WORKSPACE_ID, Environment.STAGING, PROJECT_ID, 2, "name", null, false,
            List.of(new WorkflowConfigurationDTO(WORKFLOW_UUID.toString(), Map.of("channel", "news"), List.of())));

        assertThat(getSingleWorkflow(captureCreated()).enabled()).isTrue();
    }

    @Test
    void testCreateProjectDeploymentOfAnUnpublishedVersionIsRefused() {
        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.createProjectDeployment(
                WORKSPACE_ID, Environment.STAGING, PROJECT_ID, 3, null, null, false, List.of()))
                    .isInstanceOf(ConfigurationException.class);

        verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testCreateProjectDeploymentOfAnotherWorkspaceProjectIsNotFound() {
        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.createProjectDeployment(
                OTHER_WORKSPACE_ID, Environment.STAGING, PROJECT_ID, null, null, null, false, List.of()))
                    .isInstanceOf(NotFoundException.class);

        verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testCreateProjectDeploymentOfAProjectOwnedByAnotherFeatureIsNotFound() {
        when(projectOwnershipService.getOwnedProjectIds(anyCollection(), anySet())).thenReturn(Set.of(PROJECT_ID));

        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.createProjectDeployment(
                WORKSPACE_ID, Environment.STAGING, PROJECT_ID, null, null, null, false, List.of()))
                    .isInstanceOf(NotFoundException.class);

        verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testCreateProjectDeploymentWithAConnectionOfAnotherEnvironmentIsNotFound() {
        when(workspaceConnectionFacade.getConnectionIds(WORKSPACE_ID, Environment.STAGING.ordinal()))
            .thenReturn(List.of());

        List<WorkflowConfigurationDTO> workflowConfigurations = List.of(
            new WorkflowConfigurationDTO(
                WORKFLOW_UUID.toString(), Map.of(),
                List.of(new ProjectDeploymentWorkflowConnection(5L, "slack", "slack_1"))));

        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.createProjectDeployment(
                WORKSPACE_ID, Environment.STAGING, PROJECT_ID, null, null, null, false, workflowConfigurations))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("5");

        verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testCreateProjectDeploymentWithAnUnknownWorkflowIsNotFound() {
        List<WorkflowConfigurationDTO> workflowConfigurations = List.of(
            new WorkflowConfigurationDTO("unknown", Map.of(), List.of()));

        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.createProjectDeployment(
                WORKSPACE_ID, Environment.STAGING, PROJECT_ID, null, null, null, false, workflowConfigurations))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("unknown");
    }

    @Test
    void testCreateWorkflowExecution() {
        when(projectDeploymentFacade.createProjectDeploymentWorkflowJob(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID))
            .thenReturn(99L);

        long workflowExecutionId = environmentProjectDeploymentFacade.createWorkflowExecution(
            WORKSPACE_ID, Environment.STAGING, PROJECT_DEPLOYMENT_ID, WORKFLOW_ID);

        assertThat(workflowExecutionId).isEqualTo(99L);
    }

    @Test
    void testCreateWorkflowExecutionOfADisabledDeploymentIsRefused() {
        projectDeployment.setEnabled(false);

        assertRunRefused(ConfigurationException.class, WORKFLOW_ID);
    }

    @Test
    void testCreateWorkflowExecutionOfADisabledWorkflowIsRefused() {
        projectDeploymentWorkflow.setEnabled(false);

        assertRunRefused(ConfigurationException.class, WORKFLOW_ID);
    }

    @Test
    void testCreateWorkflowExecutionOfAWorkflowOutsideTheDeploymentIsNotFound() {
        assertRunRefused(NotFoundException.class, "other");
    }

    @Test
    void testEveryOperationOnADeploymentOfAnotherEnvironmentOrWorkspaceIsNotFound() {
        assertNotFoundInScope(WORKSPACE_ID, Environment.PRODUCTION);
        assertNotFoundInScope(OTHER_WORKSPACE_ID, Environment.STAGING);

        verify(projectDeploymentFacade, never()).deleteProjectDeployment(anyLong());
        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());
        verify(projectDeploymentFacade, never()).getProjectDeployment(anyLong());
        verify(projectDeploymentFacade, never()).updateProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testGetProjectDeploymentsListsTheWorkspaceDeploymentsOfTheEnvironment() {
        environmentProjectDeploymentFacade.getProjectDeployments(WORKSPACE_ID, Environment.STAGING, PROJECT_ID);

        verify(projectDeploymentFacade).getWorkspaceProjectDeployments(
            WORKSPACE_ID, (long) Environment.STAGING.ordinal(), PROJECT_ID, null, true);
    }

    @Test
    void testUpdateProjectDeploymentVersionKeepsTheWorkflowConfiguration() {
        mockDeployedProjectDeployment();

        environmentProjectDeploymentFacade.updateProjectDeploymentVersion(
            WORKSPACE_ID, Environment.STAGING, PROJECT_DEPLOYMENT_ID, 2, List.of());

        ProjectDeploymentDTO projectDeploymentDTO = captureUpdated();

        assertThat(projectDeploymentDTO.enabled()).isTrue();
        assertThat(projectDeploymentDTO.projectVersion()).isEqualTo(2);

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO = getSingleWorkflow(projectDeploymentDTO);

        assertThat(projectDeploymentWorkflowDTO.enabled()).isTrue();
        assertThat(projectDeploymentWorkflowDTO.inputs()).isEqualTo(Map.of("channel", "general"));
        assertThat(projectDeploymentWorkflowDTO.workflowId()).isEqualTo(NEW_WORKFLOW_ID);
    }

    @Test
    void testUpdateProjectDeploymentVersionKeepsADisabledWorkflowDisabled() {
        projectDeploymentWorkflow.setEnabled(false);

        mockDeployedProjectDeployment();

        environmentProjectDeploymentFacade.updateProjectDeploymentVersion(
            WORKSPACE_ID, Environment.STAGING, PROJECT_DEPLOYMENT_ID, 2, List.of());

        assertThat(getSingleWorkflow(captureUpdated()).enabled()).isFalse();
    }

    private void assertNotFoundInScope(long workspaceId, Environment environment) {
        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.deleteProjectDeployment(
                workspaceId, environment, PROJECT_DEPLOYMENT_ID)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.enableProjectDeployment(
                workspaceId, environment, PROJECT_DEPLOYMENT_ID, false)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.getProjectDeployment(
                workspaceId, environment, PROJECT_DEPLOYMENT_ID)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.updateProjectDeploymentVersion(
                workspaceId, environment, PROJECT_DEPLOYMENT_ID, 2, List.of())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.createWorkflowExecution(
                workspaceId, environment, PROJECT_DEPLOYMENT_ID, WORKFLOW_ID)).isInstanceOf(NotFoundException.class);
    }

    private void assertRunRefused(Class<? extends Exception> exceptionClass, String workflowId) {
        assertThatThrownBy(
            () -> environmentProjectDeploymentFacade.createWorkflowExecution(
                WORKSPACE_ID, Environment.STAGING, PROJECT_DEPLOYMENT_ID, workflowId)).isInstanceOf(exceptionClass);

        verify(projectDeploymentFacade, never()).createProjectDeploymentWorkflowJob(anyLong(), anyString());
    }

    private ProjectDeploymentDTO captureCreated() {
        ArgumentCaptor<ProjectDeploymentDTO> argumentCaptor = ArgumentCaptor.forClass(ProjectDeploymentDTO.class);

        verify(projectDeploymentFacade).createProjectDeployment(argumentCaptor.capture());

        return argumentCaptor.getValue();
    }

    private ProjectDeploymentDTO captureUpdated() {
        ArgumentCaptor<ProjectDeploymentDTO> argumentCaptor = ArgumentCaptor.forClass(ProjectDeploymentDTO.class);

        verify(projectDeploymentFacade).updateProjectDeployment(argumentCaptor.capture());

        return argumentCaptor.getValue();
    }

    private static ProjectDeploymentWorkflowDTO getSingleWorkflow(ProjectDeploymentDTO projectDeploymentDTO) {
        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflowDTOs =
            projectDeploymentDTO.projectDeploymentWorkflows();

        assertThat(projectDeploymentWorkflowDTOs).hasSize(1);

        return projectDeploymentWorkflowDTOs.getFirst();
    }

    private void mockDeployedProjectDeployment() {
        ProjectDeploymentDTO.Builder builder = ProjectDeploymentDTO.builder();

        when(projectDeploymentFacade.getProjectDeployment(PROJECT_DEPLOYMENT_ID)).thenReturn(
            builder
                .enabled(true)
                .environment(Environment.STAGING)
                .id(PROJECT_DEPLOYMENT_ID)
                .name("deployment")
                .projectDeploymentWorkflows(
                    List.of(
                        new ProjectDeploymentWorkflowDTO(
                            projectDeploymentWorkflow, null, null, WORKFLOW_UUID.toString())))
                .projectId(PROJECT_ID)
                .projectVersion(1)
                .build());
    }

    private void mockWorkflow(String workflowId, String definition) {
        when(workflowService.getWorkflow(workflowId))
            .thenReturn(new Workflow(workflowId, definition, Workflow.Format.JSON));
    }
}
