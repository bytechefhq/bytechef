/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.contributor.ProjectContentChangeChecker;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.MissingInput;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.UnresolvedConnection;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO.Outcome;
import com.bytechef.ee.automation.app.facade.ByteChefAppWorkflowDeployer.WorkflowDeployment;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppWorkflowDeployerTest {

    private static final long PROJECT_ID = 6L;
    private static final UUID PROJECT_UUID = UUID.randomUUID();
    private static final String WORKFLOW_UUID = "0b5e5a3e-7c3c-4a51-8a0f-2f8d7a4f6f01";

    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService = mock(
        ProjectDeploymentWorkflowService.class);
    private final ProjectFacade projectFacade = mock(ProjectFacade.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    @Test
    void testDeployStopsWhenAWorkflowWasAddedBeforeThePublish() {
        Project draftProject = newProject(1, null);
        Project publishedProject = newProject(2, 1);

        when(projectService.getProject(PROJECT_ID)).thenReturn(draftProject, publishedProject);

        ProjectWorkflow plannedWorkflow = newProjectWorkflow(WORKFLOW_UUID, "Approve");
        ProjectWorkflow addedWorkflow = newProjectWorkflow(String.valueOf(UUID.randomUUID()), "Added meanwhile");

        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 1))
            .thenReturn(List.of(plannedWorkflow), List.of(plannedWorkflow), List.of(plannedWorkflow, addedWorkflow));

        App app = newApp();

        AppBuilderPlan appBuilderPlan = mock(AppBuilderPlan.class);

        when(appBuilderPlan.isProjectCreated()).thenReturn(true);

        WorkflowDeployment workflowDeployment = newDeployer().deploy(
            app, mock(AppInstance.class), appBuilderPlan, Set.of(WORKFLOW_UUID));

        assertThat(workflowDeployment.outcome()).isEqualTo(Outcome.DEPLOYMENT_NEEDS_APPROVAL);
        assertThat(workflowDeployment.message()).contains("the workflow 'Added meanwhile'");
        verify(projectFacade).publishProjectWithDraftWorkflows(PROJECT_ID, null, false);
        verify(projectDeploymentFacade, never()).deployProject(anyLong(), any(), any(), any(), anyMap());
    }

    @Test
    void testUnpublishedProjectNamesCreateWithTheVersionToBePublished() {
        assertMessage(
            true, Outcome.PUBLISH_NEEDS_APPROVAL,
            "Call getProjectPublishReview with projectId 6, then publishProjectWithApps with the publishArguments it " +
                "answers, then createProjectDeployment with projectId 6, projectVersion set to the publishedVersion that publishProjectWithApps answers "
                +
                "and environment DEVELOPMENT, then toggleProjectDeployment with the projectDeploymentId it answers " +
                "and enabled true. After that, deploy the workflows again");
    }

    @Test
    void testUnpublishedProjectNamesRollbackWithTheVersionToBePublished() {
        assertMessage(
            true, Outcome.PUBLISH_NEEDS_APPROVAL,
            "the publishArguments it answers, then rollbackProjectDeployment with projectDeploymentId 11 " +
                "and projectVersion set to the publishedVersion that publishProjectWithApps answers. After that",
            newProjectDeployment(11, 1, true));
    }

    @Test
    void testUnpublishedProjectNamesToggleOfADeploymentThatIsSwitchedOff() {
        assertMessage(
            true, Outcome.PUBLISH_NEEDS_APPROVAL,
            "publishProjectWithApps answers, then toggleProjectDeployment with projectDeploymentId 11 and enabled " +
                "true. After that",
            newProjectDeployment(11, 1, false));
    }

    @Test
    void testPublishedProjectNamesCreateWithItsVersion() {
        assertMessage(
            false, Outcome.DEPLOYMENT_NEEDS_APPROVAL,
            "Call createProjectDeployment with projectId 6, projectVersion 2 and environment DEVELOPMENT, then " +
                "toggleProjectDeployment with the projectDeploymentId it answers and enabled true. After that");
    }

    @Test
    void testOlderDeploymentsNameRollback() {
        assertMessage(
            false, Outcome.DEPLOYMENT_NEEDS_APPROVAL,
            "Call rollbackProjectDeployment with projectDeploymentId 11 and projectVersion 2, or " +
                "rollbackProjectDeployment with projectDeploymentId 12 and projectVersion 2, then " +
                "toggleProjectDeployment with projectDeploymentId 12 and enabled true. After that",
            newProjectDeployment(11, 1, true), newProjectDeployment(12, 1, false));
    }

    @Test
    void testCurrentDeploymentThatIsSwitchedOffNamesOnlyToggle() {
        givenDeployedWorkflow(true);

        assertMessage(
            false, Outcome.DEPLOYMENT_NEEDS_APPROVAL,
            "Call toggleProjectDeployment with projectDeploymentId 11 and enabled true. After that",
            newProjectDeployment(11, 2, false));
    }

    @Test
    void testCurrentDeploymentWithASwitchedOffWorkflowNamesTheWorkflow() {
        givenDeployedWorkflow(false);

        assertMessage(
            false, Outcome.DEPLOYMENT_NEEDS_APPROVAL,
            "Call updateProjectDeploymentWorkflow with projectDeploymentId 11, workflowId workflow-1 and enabled " +
                "true. After that",
            newProjectDeployment(11, 2, true));
    }

    @Test
    void testCurrentDeploymentWithEverythingSwitchedOffNamesTheWorkflowFirst() {
        givenDeployedWorkflow(false);

        assertMessage(
            false, Outcome.DEPLOYMENT_NEEDS_APPROVAL,
            "workflowId workflow-1 and enabled true, then toggleProjectDeployment with projectDeploymentId 11 and " +
                "enabled true. After that",
            newProjectDeployment(11, 2, false));
    }

    @Test
    void testDeploymentThatWasNotWrittenNamesWhatIsMissing() {
        Project draftProject = newProject(1, null);
        Project publishedProject = newProject(2, 1);

        when(projectService.getProject(PROJECT_ID)).thenReturn(draftProject, publishedProject);

        ProjectWorkflow plannedWorkflow = newProjectWorkflow(WORKFLOW_UUID, "Approve");

        when(projectWorkflowService.getProjectWorkflows(anyLong(), anyInt())).thenReturn(List.of(plannedWorkflow));
        when(projectDeploymentFacade.deployProject(anyLong(), any(), any(), any(), anyMap())).thenReturn(
            new DeployProjectResultDTO(
                null, 1, List.of(), List.of(),
                List.of(
                    new UnresolvedConnection(
                        WORKFLOW_UUID, "Approve", "slack_1", "slack", "slack", true, List.of())),
                List.of(new MissingInput(WORKFLOW_UUID, "channel"))));

        AppBuilderPlan appBuilderPlan = mock(AppBuilderPlan.class);

        when(appBuilderPlan.isProjectCreated()).thenReturn(true);

        WorkflowDeployment workflowDeployment = newDeployer().deploy(
            newApp(), mock(AppInstance.class), appBuilderPlan, Set.of(WORKFLOW_UUID));

        assertThat(workflowDeployment.outcome()).isEqualTo(Outcome.DEPLOYMENT_NEEDS_APPROVAL);
        assertThat(workflowDeployment.message()).contains(
            "'Approve' needs a slack connection in the step 'slack_1'", "the input 'channel'",
            "createProjectDeployment");
    }

    private void assertMessage(
        boolean draftChanged, Outcome outcome, String message, ProjectDeployment... projectDeployments) {

        Project project = newProject(3, 2);

        when(projectService.getProject(PROJECT_ID)).thenReturn(project);

        ProjectWorkflow draftWorkflow = newProjectWorkflow(WORKFLOW_UUID, "Approve");
        ProjectWorkflow publishedWorkflow = draftChanged
            ? newProjectWorkflow(String.valueOf(UUID.randomUUID()), "Approve") : draftWorkflow;

        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 3)).thenReturn(List.of(draftWorkflow));
        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 2)).thenReturn(List.of(publishedWorkflow));
        when(
            projectDeploymentService.getProjectDeployments(false, Environment.DEVELOPMENT, PROJECT_ID, null, null))
                .thenReturn(List.of(projectDeployments));

        WorkflowDeployment workflowDeployment = newDeployer().deploy(
            newApp(), mock(AppInstance.class), null, Set.of(WORKFLOW_UUID));

        assertThat(workflowDeployment.outcome()).isEqualTo(outcome);
        assertThat(workflowDeployment.message()).contains(message);
        verifyNoInteractions(projectDeploymentFacade, projectFacade);
    }

    private void givenDeployedWorkflow(boolean enabled) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = mock(ProjectDeploymentWorkflow.class);

        when(projectDeploymentWorkflow.isEnabled()).thenReturn(enabled);
        when(projectDeploymentWorkflow.getWorkflowId()).thenReturn(WORKFLOW_UUID);
        when(projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(11, "workflow-1"))
            .thenReturn(Optional.of(projectDeploymentWorkflow));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(11, WORKFLOW_UUID))
            .thenReturn(Optional.of("workflow-1"));
    }

    private static App newApp() {
        App app = mock(App.class);
        WorkflowNeed workflowNeed = new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, null, null);

        when(app.getAcceptedNeeds()).thenReturn(
            new AppNeeds(Map.of("approve", workflowNeed), Map.of(), Map.of(), Map.of()));
        when(app.getProjectId()).thenReturn(PROJECT_ID);

        return app;
    }

    private ByteChefAppWorkflowDeployer newDeployer() {
        return new ByteChefAppWorkflowDeployer(
            mock(AppService.class), mock(AppVersionService.class), newProvider(mock(ComponentConnectionFacade.class)),
            newProvider(mock(ProjectContentChangeChecker.class)), newProvider(projectDeploymentFacade),
            projectDeploymentService, projectDeploymentWorkflowService, newProvider(projectFacade),
            mock(ProjectOwnershipService.class), projectService, projectWorkflowService, workflowService);
    }

    private static ProjectDeployment newProjectDeployment(long id, int projectVersion, boolean enabled) {
        ProjectDeployment projectDeployment = mock(ProjectDeployment.class);

        when(projectDeployment.getId()).thenReturn(id);
        when(projectDeployment.getProjectVersion()).thenReturn(projectVersion);
        when(projectDeployment.isEnabled()).thenReturn(enabled);

        return projectDeployment;
    }

    private static Project newProject(int lastProjectVersion, Integer publishedProjectVersion) {
        Project project = mock(Project.class);

        when(project.getId()).thenReturn(PROJECT_ID);
        when(project.getLastProjectVersion()).thenReturn(lastProjectVersion);
        when(project.getUuid()).thenReturn(String.valueOf(PROJECT_UUID));

        if (publishedProjectVersion != null) {
            ProjectVersion projectVersion = mock(ProjectVersion.class);

            when(projectVersion.getVersion()).thenReturn(publishedProjectVersion);
            when(project.getLastPublishedProjectVersion()).thenReturn(projectVersion);
        }

        return project;
    }

    private ProjectWorkflow newProjectWorkflow(String workflowUuid, String label) {
        ProjectWorkflow projectWorkflow = mock(ProjectWorkflow.class);
        Workflow workflow = mock(Workflow.class);

        when(projectWorkflow.getType()).thenReturn(ProjectWorkflowType.WORKFLOW);
        when(projectWorkflow.getUuidAsString()).thenReturn(workflowUuid);
        when(projectWorkflow.getWorkflowId()).thenReturn(workflowUuid);
        when(workflow.getDefinition()).thenReturn("{}");
        when(workflow.getLabel()).thenReturn(label);
        when(workflowService.getWorkflow(workflowUuid)).thenReturn(workflow);

        return projectWorkflow;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> newProvider(T bean) {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getObject()).thenReturn(bean);

        return objectProvider;
    }
}
