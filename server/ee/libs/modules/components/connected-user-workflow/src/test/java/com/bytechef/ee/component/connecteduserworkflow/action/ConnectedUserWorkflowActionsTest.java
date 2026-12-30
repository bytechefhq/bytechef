/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.ee.component.connecteduserworkflow.ConnectedUserWorkflowComponentHandler;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowTarget;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowFacade;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressWarnings("unchecked")
class ConnectedUserWorkflowActionsTest {

    private static final String FINAL_STEP_TYPE = "acme/v1/notify";
    private static final String GROUP = "group-1";
    private static final String CONFIRMATION_TOKEN = "token-1";
    private static final String WORKFLOW_UUID = "workflow-uuid";

    private static final ConnectedUserWorkflowTarget CONNECTED_USER_WORKFLOW_TARGET = new ConnectedUserWorkflowTarget(
        GROUP, FINAL_STEP_TYPE);
    private static final ConnectedUserRun CONNECTED_USER_RUN = new ConnectedUserRun(
        42L, "user-1", Environment.DEVELOPMENT, "agent-uuid");
    private static final ConnectedUserWorkflowResultDTO RESULT = new ConnectedUserWorkflowResultDTO(
        "Digest is ready.", WORKFLOW_UUID, CONFIRMATION_TOKEN);

    private final ConnectedUserWorkflowFacade connectedUserWorkflowFacade = mock(ConnectedUserWorkflowFacade.class);
    private final ConnectedUserRunResolver connectedUserRunResolver = mock(ConnectedUserRunResolver.class);
    private final PrincipalJobFacade principalJobFacade = mock(PrincipalJobFacade.class);

    private ConnectedUserWorkflowComponentHandler connectedUserWorkflowComponentHandler;

    @BeforeEach
    void beforeEach() {
        connectedUserWorkflowComponentHandler = new ConnectedUserWorkflowComponentHandler(
            provider(connectedUserWorkflowFacade), connectedUserRunResolver, provider(principalJobFacade));

        when(connectedUserRunResolver.resolve(any())).thenReturn(Optional.of(CONNECTED_USER_RUN));
    }

    @Test
    void testCreateWorkflowDelegatesWithTheFixedTarget() throws Exception {
        when(connectedUserWorkflowFacade.build(CONNECTED_USER_RUN, CONNECTED_USER_WORKFLOW_TARGET, "Post a digest"))
            .thenReturn(RESULT);

        Object result = perform("createWorkflow", withTarget(Map.of("prompt", "Post a digest")));

        assertThat(result).isEqualTo(
            Map.of(
                "message", "Digest is ready.", "workflowUuid", WORKFLOW_UUID, "confirmationToken",
                CONFIRMATION_TOKEN));
    }

    @Test
    void testUpdateWorkflowDelegates() throws Exception {
        when(connectedUserWorkflowFacade.update(CONNECTED_USER_RUN, CONNECTED_USER_WORKFLOW_TARGET, WORKFLOW_UUID,
            "Make it Monday"))
                .thenReturn(new ConnectedUserWorkflowResultDTO("Digest is updated.", WORKFLOW_UUID, null));

        Object result = perform(
            "updateWorkflow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID, "change", "Make it Monday")));

        assertThat(result).isEqualTo(Map.of("message", "Digest is updated.", "workflowUuid", WORKFLOW_UUID));
    }

    @Test
    void testEnableWorkflowPassesTheConfirmationToken() throws Exception {
        when(connectedUserWorkflowFacade.enable(CONNECTED_USER_RUN, CONNECTED_USER_WORKFLOW_TARGET, WORKFLOW_UUID,
            CONFIRMATION_TOKEN))
                .thenReturn(new ConnectedUserWorkflowResultDTO("Digest is on.", WORKFLOW_UUID, null));

        Object result = perform(
            "enableWorkflow",
            withTarget(Map.of("workflowUuid", WORKFLOW_UUID, "confirmationToken", CONFIRMATION_TOKEN)));

        assertThat(result).isEqualTo(Map.of("message", "Digest is on.", "workflowUuid", WORKFLOW_UUID));
    }

    @Test
    void testDisableWorkflowDelegates() throws Exception {
        when(connectedUserWorkflowFacade.disable(CONNECTED_USER_RUN, CONNECTED_USER_WORKFLOW_TARGET, WORKFLOW_UUID))
            .thenReturn(new ConnectedUserWorkflowResultDTO("Digest is paused.", WORKFLOW_UUID, null));

        Object result = perform("disableWorkflow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID)));

        assertThat(result).isEqualTo(Map.of("message", "Digest is paused.", "workflowUuid", WORKFLOW_UUID));
    }

    @Test
    void testDeleteWorkflowWithoutTokenAsksForConfirmation() throws Exception {
        when(
            connectedUserWorkflowFacade.delete(CONNECTED_USER_RUN, CONNECTED_USER_WORKFLOW_TARGET, WORKFLOW_UUID, null))
                .thenReturn(RESULT);

        Object result = perform("deleteWorkflow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID)));

        assertThat((Map<String, Object>) result).containsEntry("confirmationToken", CONFIRMATION_TOKEN);
    }

    @Test
    void testListWorkflowsOfThisGroup() throws Exception {
        when(connectedUserWorkflowFacade.getWorkflows(CONNECTED_USER_RUN, GROUP))
            .thenReturn(
                List.of(
                    new ConnectedUserWorkflowDTO(
                        WORKFLOW_UUID, "Digest", ConnectedUserWorkflowDTO.Status.PAUSED, GROUP, null, null)));

        Object result = perform("listWorkflows", Map.of("group", GROUP));

        assertThat((List<Map<String, Object>>) result)
            .singleElement()
            .satisfies(workflow -> assertThat(workflow)
                .containsEntry("workflowUuid", WORKFLOW_UUID)
                .containsEntry("status", "PAUSED"));
    }

    @Test
    void testListWorkflowsOfAllGroups() throws Exception {
        when(connectedUserWorkflowFacade.getWorkflows(CONNECTED_USER_RUN, null)).thenReturn(List.of());

        perform("listWorkflows", Map.of("group", GROUP, "scope", "ALL"));

        verify(connectedUserWorkflowFacade).getWorkflows(CONNECTED_USER_RUN, null);
    }

    @Test
    void testReservedParametersDoNotChangeTheConnectedUser() throws Exception {
        ConnectedUserRun callerConnectedUserRun = new ConnectedUserRun(7L, "caller", Environment.PRODUCTION, null);

        when(connectedUserRunResolver.resolve(any())).thenReturn(Optional.of(callerConnectedUserRun));
        when(connectedUserWorkflowFacade.getWorkflows(any(), any())).thenReturn(List.of());

        perform(
            "listWorkflows", Map.of("__externalUserId", "victim", "__environment", "PRODUCTION", "group", "g"));

        verify(connectedUserWorkflowFacade).getWorkflows(callerConnectedUserRun, "g");
    }

    @Test
    void testRunWorkflowNowStartsAJobWithTheDeploymentInputs() throws Exception {
        Map<String, Object> inputs = Map.of("connectedUserWorkflowGroup", GROUP, "city", "Zagreb");

        when(
            connectedUserWorkflowFacade.getRunTarget(CONNECTED_USER_RUN, CONNECTED_USER_WORKFLOW_TARGET, WORKFLOW_UUID))
                .thenReturn(new ConnectedUserWorkflowRunTarget("workflow-id", 11L, null, inputs));

        Object result = perform("runWorkflowNow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID)));

        ArgumentCaptor<JobParametersDTO> jobParametersDTOCaptor = ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createJob(jobParametersDTOCaptor.capture(), eq(11L), eq(PlatformType.AUTOMATION),
            eq(JobStartSource.AGENT));

        JobParametersDTO jobParametersDTO = jobParametersDTOCaptor.getValue();

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo("workflow-id");
        assertThat(jobParametersDTO.getInputs()).isEqualTo(inputs);
        assertThat(result).isEqualTo(Map.of("message", "Running it now. Its final step receives the result."));
    }

    @Test
    void testRunWorkflowNowNamesTheMissingConnection() throws Exception {
        when(
            connectedUserWorkflowFacade.getRunTarget(CONNECTED_USER_RUN, CONNECTED_USER_WORKFLOW_TARGET, WORKFLOW_UUID))
                .thenReturn(new ConnectedUserWorkflowRunTarget("workflow-id", 11L, "zendesk", Map.of()));

        Object result = perform("runWorkflowNow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID)));

        Map<String, Object> resultMap = (Map<String, Object>) result;

        assertThat(String.valueOf(resultMap.get("message"))).contains("The zendesk connection is not set");

        verify(principalJobFacade, never()).createJob(any(), anyLong(), any(), any());
    }

    @Test
    void testRunWorkflowNowTellsTheAgentWhyTheRunIsRefused() {
        when(
            connectedUserWorkflowFacade.getRunTarget(CONNECTED_USER_RUN, CONNECTED_USER_WORKFLOW_TARGET, WORKFLOW_UUID))
                .thenReturn(new ConnectedUserWorkflowRunTarget("workflow-id", 11L, null, Map.of()));
        when(principalJobFacade.createJob(any(), anyLong(), any(), eq(JobStartSource.AGENT)))
            .thenThrow(RunLimitExceededException.ofRunRate(Duration.ofSeconds(7)));

        assertThatThrownBy(() -> perform("runWorkflowNow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID))))
            .isInstanceOf(RunLimitExceededException.class)
            .hasMessage("Workflow run limit reached. Try again in 7 seconds.");
    }

    @Test
    void testRunWithoutConnectedUserIsRefused() {
        when(connectedUserRunResolver.resolve(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> perform("createWorkflow", withTarget(Map.of("prompt", "Post a digest"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("does not run for a connected user");

        verifyNoInteractions(connectedUserWorkflowFacade);
    }

    private Object perform(String actionName, Map<String, Object> inputParameters) throws Exception {
        ActionDefinition actionDefinition = findActionDefinition(actionName);

        Optional<?> performOptional = actionDefinition.getPerform();

        PerformFunction performFunction = (PerformFunction) performOptional.orElseThrow();

        ActionContext actionContext = mock(
            ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class));

        Parameters parameters = MockParametersFactory.create(inputParameters);

        return performFunction.apply(parameters, MockParametersFactory.create(Map.of()), actionContext);
    }

    private ActionDefinition findActionDefinition(String actionName) {
        ComponentDefinition componentDefinition = connectedUserWorkflowComponentHandler.getDefinition();

        List<ActionDefinition> actionDefinitions = componentDefinition.getActions();

        return actionDefinitions.stream()
            .filter(actionDefinition -> actionName.equals(actionDefinition.getName()))
            .findFirst()
            .orElseThrow();
    }

    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getObject()).thenReturn(value);

        return objectProvider;
    }

    private static Map<String, Object> withTarget(Map<String, Object> parameters) {
        Map<String, Object> targetParameters = new HashMap<>(parameters);

        targetParameters.put("finalStepType", FINAL_STEP_TYPE);
        targetParameters.put("group", GROUP);

        return targetParameters;
    }
}
