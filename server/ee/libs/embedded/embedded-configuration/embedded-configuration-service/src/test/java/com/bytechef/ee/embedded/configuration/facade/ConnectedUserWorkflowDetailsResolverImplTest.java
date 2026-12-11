/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowDetails;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowReference;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ConnectedUserWorkflowDetailsResolverImplTest {

    private static final long CONNECTED_USER_ID = 42;
    private static final long PROJECT_DEPLOYMENT_ID = 11;
    private static final long PROJECT_ID = 5;
    private static final String WORKFLOW_ID = "workflow-id";
    private static final String GROUP = "group-1";
    private static final String SCHEDULED_DEFINITION =
        "{\"label\":\"Monday digest\",\"triggers\":[{\"name\":\"trigger_1\",\"type\":\"schedule/v1/cron\"," +
            "\"parameters\":{\"expression\":\"0 9 * * *\",\"timezone\":\"UTC\"}}],\"tasks\":[]}";
    private static final String WORKFLOW_UUID = "workflow-uuid";

    private final ConnectedUserProjectService connectedUserProjectService = mock(ConnectedUserProjectService.class);
    private final JobService jobService = mock(JobService.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService = mock(
        ProjectDeploymentWorkflowService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WorkflowConnectionSlot workflowConnectionSlot = mock(WorkflowConnectionSlot.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private final ConnectedUserRun connectedUserRun = new ConnectedUserRun(
        CONNECTED_USER_ID, "user-1", Environment.DEVELOPMENT, "agent-uuid");

    private ConnectedUserWorkflowDetailsResolverImpl connectedUserWorkflowDetailsResolver;

    @BeforeEach
    void beforeEach() {
        ConnectedUserProject connectedUserProject = mock(ConnectedUserProject.class);

        when(connectedUserProject.getProjectId()).thenReturn(PROJECT_ID);
        when(connectedUserProjectService.fetchConnectUserProject("user-1", Environment.DEVELOPMENT))
            .thenReturn(Optional.of(connectedUserProject));
        when(projectWorkflowService.getProjectWorkflows(eq(PROJECT_ID), anyString())).thenReturn(List.of());
        when(jobService.fetchLastWorkflowJob(any(List.class))).thenReturn(Optional.empty());

        connectedUserWorkflowDetailsResolver = new ConnectedUserWorkflowDetailsResolverImpl(
            connectedUserProjectService, jobService, projectDeploymentService,
            projectDeploymentWorkflowService, projectWorkflowService, workflowConnectionSlot, workflowService);
    }

    @Test
    void testEnabledScheduledWorkflowHasNextRun() {
        givenWorkflow(SCHEDULED_DEFINITION);

        ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
            connectedUserWorkflowDetailsResolver.getDetails(createReference(true));

        assertThat(connectedUserWorkflowDetails.name()).isEqualTo("Monday digest");
        assertThat(connectedUserWorkflowDetails.nextRun()).isNotNull()
            .isAfter(Instant.now());
    }

    @Test
    void testDisabledWorkflowHasNoNextRun() {
        givenWorkflow(SCHEDULED_DEFINITION);

        ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
            connectedUserWorkflowDetailsResolver.getDetails(createReference(false));

        assertThat(connectedUserWorkflowDetails.nextRun()).isNull();
    }

    @Test
    void testBlankLabelFallsBackToDefaultName() {
        givenWorkflow("{\"triggers\":[],\"tasks\":[]}");

        ConnectedUserWorkflowDetails connectedUserWorkflowDetails =
            connectedUserWorkflowDetailsResolver.getDetails(createReference(false));

        assertThat(connectedUserWorkflowDetails.name()).isEqualTo("Untitled workflow");
    }

    @Test
    void testUserWithoutProjectHasNoConnectedUserWorkflows() {
        when(connectedUserProjectService.fetchConnectUserProject("user-1", Environment.DEVELOPMENT))
            .thenReturn(Optional.empty());

        assertThat(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)).isEmpty();
    }

    @Test
    void testNoDeploymentHasNoConnectedUserWorkflows() {
        when(projectDeploymentService.fetchProjectDeployment(PROJECT_ID, Environment.DEVELOPMENT))
            .thenReturn(Optional.empty());

        assertThat(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)).isEmpty();
    }

    @Test
    void testOnlyWorkflowsWithAGroupAreConnectedUserWorkflows() {
        givenDeployment(true);

        ProjectDeploymentWorkflow groupDeploymentWorkflow = givenDeploymentWorkflow(
            WORKFLOW_ID, WORKFLOW_UUID, Map.of("connectedUserWorkflowGroup", GROUP), true);
        ProjectDeploymentWorkflow plainDeploymentWorkflow = givenDeploymentWorkflow(
            "plain-workflow-id", "plain-workflow-uuid", Map.of(), true);
        ProjectDeploymentWorkflow blankGroupDeploymentWorkflow = givenDeploymentWorkflow(
            "blank-workflow-id", "blank-workflow-uuid", Map.of("connectedUserWorkflowGroup", " "), true);

        givenGroupInputDefinition(WORKFLOW_ID, true);

        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(PROJECT_DEPLOYMENT_ID))
            .thenReturn(List.of(groupDeploymentWorkflow, plainDeploymentWorkflow, blankGroupDeploymentWorkflow));

        assertThat(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun))
            .containsExactly(
                new ConnectedUserWorkflowReference(
                    WORKFLOW_UUID, WORKFLOW_ID, PROJECT_ID, PROJECT_DEPLOYMENT_ID, GROUP, true, null));
    }

    @Test
    void testGroupInputThatIsNotInternalOnlyIsNotAConnectedUserWorkflow() {
        givenDeployment(true);

        ProjectDeploymentWorkflow userDeploymentWorkflow = givenDeploymentWorkflow(
            WORKFLOW_ID, WORKFLOW_UUID, Map.of("connectedUserWorkflowGroup", GROUP), true);

        givenGroupInputDefinition(WORKFLOW_ID, false);

        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(PROJECT_DEPLOYMENT_ID))
            .thenReturn(List.of(userDeploymentWorkflow));

        assertThat(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)).isEmpty();
    }

    @Test
    void testAgentWorkflowIsNotAConnectedUserWorkflow() {
        givenDeployment(true);

        ProjectDeploymentWorkflow agentDeploymentWorkflow = givenDeploymentWorkflow(
            "agent-workflow-id", connectedUserRun.agentWorkflowUuid(), Map.of("connectedUserWorkflowGroup", GROUP),
            true);

        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(PROJECT_DEPLOYMENT_ID))
            .thenReturn(List.of(agentDeploymentWorkflow));

        assertThat(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)).isEmpty();
    }

    @Test
    void testDisabledDeploymentMakesItsWorkflowsDisabled() {
        givenDeployment(false);

        ProjectDeploymentWorkflow groupDeploymentWorkflow = givenDeploymentWorkflow(
            WORKFLOW_ID, WORKFLOW_UUID, Map.of("connectedUserWorkflowGroup", GROUP), true);

        givenGroupInputDefinition(WORKFLOW_ID, true);

        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(PROJECT_DEPLOYMENT_ID))
            .thenReturn(List.of(groupDeploymentWorkflow));

        assertThat(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun))
            .extracting(ConnectedUserWorkflowReference::enabled)
            .containsExactly(false);
    }

    @Test
    void testWorkflowMissingFromDeploymentHasNoRunTarget() {
        when(projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID))
            .thenReturn(Optional.empty());

        assertThat(connectedUserWorkflowDetailsResolver.fetchRunTarget(createReference(true))).isEmpty();
    }

    @Test
    void testRunTargetPassesMissingConnectionAndInputsThrough() {
        Map<String, Object> inputs = Map.of("connectedUserWorkflowGroup", GROUP, "city", "Zagreb");

        givenDeploymentWorkflow(WORKFLOW_ID, WORKFLOW_UUID, inputs, true);

        when(workflowConnectionSlot.findMissingRequiredComponentName(anyString(), any())).thenReturn("zendesk");

        Optional<ConnectedUserWorkflowRunTarget> connectedUserWorkflowRunTargetOptional =
            connectedUserWorkflowDetailsResolver.fetchRunTarget(
                createReference(true));

        assertThat(connectedUserWorkflowRunTargetOptional)
            .contains(new ConnectedUserWorkflowRunTarget(WORKFLOW_ID, PROJECT_DEPLOYMENT_ID, "zendesk", inputs));
    }

    private static ConnectedUserWorkflowReference createReference(boolean enabled) {
        return new ConnectedUserWorkflowReference(
            WORKFLOW_UUID, WORKFLOW_ID, PROJECT_ID, PROJECT_DEPLOYMENT_ID, GROUP, enabled, null);
    }

    private void givenGroupInputDefinition(String workflowId, boolean internalOnly) {
        String definition =
            "{\"inputs\":[{\"name\":\"connectedUserWorkflowGroup\",\"type\":\"string\",\"internalOnly\":" +
                internalOnly + "}],\"tasks\":[]}";

        when(workflowService.getWorkflow(workflowId)).thenReturn(new Workflow(definition, Workflow.Format.JSON));
    }

    private void givenDeployment(boolean enabled) {
        ProjectDeployment projectDeployment = mock(ProjectDeployment.class);

        when(projectDeployment.getId()).thenReturn(PROJECT_DEPLOYMENT_ID);
        when(projectDeployment.isEnabled()).thenReturn(enabled);
        when(projectDeploymentService.fetchProjectDeployment(PROJECT_ID, Environment.DEVELOPMENT))
            .thenReturn(Optional.of(projectDeployment));
    }

    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    private ProjectDeploymentWorkflow givenDeploymentWorkflow(
        String workflowId, String workflowUuid, Map<String, ?> inputs, boolean enabled) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow = mock(ProjectDeploymentWorkflow.class);

        when(projectDeploymentWorkflow.getConnections()).thenReturn(List.of());
        when(projectDeploymentWorkflow.getInputs()).thenReturn((Map) inputs);
        when(projectDeploymentWorkflow.getWorkflowId()).thenReturn(workflowId);
        when(projectDeploymentWorkflow.isEnabled()).thenReturn(enabled);
        when(projectWorkflowService.getProjectWorkflowUuid(PROJECT_DEPLOYMENT_ID, workflowId)).thenReturn(workflowUuid);
        when(projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, workflowId))
            .thenReturn(Optional.of(projectDeploymentWorkflow));

        return projectDeploymentWorkflow;
    }

    private void givenWorkflow(String definition) {
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(new Workflow(definition, Workflow.Format.JSON));
    }
}
