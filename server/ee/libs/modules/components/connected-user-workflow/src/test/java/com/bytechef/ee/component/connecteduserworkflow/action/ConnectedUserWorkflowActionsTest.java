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
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.facade.ChatWorkflowFacade;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRunResolver;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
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

    private static final String CHAT_ID = "chat-1";
    private static final String CONFIRMATION_TOKEN = "token-1";
    private static final String DELIVERY_URL = "https://example.com/chat";
    private static final String POST_MESSAGE_TYPE = "crewline/v1/postMessage";
    private static final String SIGNING_SECRET = "secret";
    private static final String WORKFLOW_UUID = "workflow-uuid";

    private static final ChatWorkflowTarget CHAT_WORKFLOW_TARGET = new ChatWorkflowTarget(
        CHAT_ID, DELIVERY_URL, SIGNING_SECRET, POST_MESSAGE_TYPE);
    private static final ConnectedUserRun CONNECTED_USER_RUN = new ConnectedUserRun(
        42L, "user-1", Environment.DEVELOPMENT, "agent-uuid");
    private static final ChatWorkflowResultDTO RESULT = new ChatWorkflowResultDTO(
        "Digest is ready.", WORKFLOW_UUID, CONFIRMATION_TOKEN);

    private final ChatWorkflowFacade chatWorkflowFacade = mock(ChatWorkflowFacade.class);
    private final ConnectedUserRunResolver connectedUserRunResolver = mock(ConnectedUserRunResolver.class);
    private final PrincipalJobFacade principalJobFacade = mock(PrincipalJobFacade.class);

    private ConnectedUserWorkflowComponentHandler connectedUserWorkflowComponentHandler;

    @BeforeEach
    void beforeEach() {
        connectedUserWorkflowComponentHandler = new ConnectedUserWorkflowComponentHandler(
            provider(chatWorkflowFacade), connectedUserRunResolver, provider(principalJobFacade));

        when(connectedUserRunResolver.resolve(any())).thenReturn(Optional.of(CONNECTED_USER_RUN));
    }

    @Test
    void testCreateWorkflowDelegatesWithTheFixedTarget() throws Exception {
        when(chatWorkflowFacade.build(CONNECTED_USER_RUN, CHAT_WORKFLOW_TARGET, "Post a digest")).thenReturn(RESULT);

        Object result = perform("createWorkflow", withTarget(Map.of("prompt", "Post a digest")));

        assertThat(result).isEqualTo(
            Map.of(
                "message", "Digest is ready.", "workflowUuid", WORKFLOW_UUID, "confirmationToken",
                CONFIRMATION_TOKEN));
    }

    @Test
    void testUpdateWorkflowDelegates() throws Exception {
        when(chatWorkflowFacade.update(CONNECTED_USER_RUN, CHAT_WORKFLOW_TARGET, WORKFLOW_UUID, "Make it Monday"))
            .thenReturn(new ChatWorkflowResultDTO("Digest is updated.", WORKFLOW_UUID, null));

        Object result = perform(
            "updateWorkflow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID, "change", "Make it Monday")));

        assertThat(result).isEqualTo(Map.of("message", "Digest is updated.", "workflowUuid", WORKFLOW_UUID));
    }

    @Test
    void testEnableWorkflowPassesTheConfirmationToken() throws Exception {
        when(chatWorkflowFacade.enable(CONNECTED_USER_RUN, CHAT_WORKFLOW_TARGET, WORKFLOW_UUID, CONFIRMATION_TOKEN))
            .thenReturn(new ChatWorkflowResultDTO("Digest is on.", WORKFLOW_UUID, null));

        Object result = perform(
            "enableWorkflow",
            withTarget(Map.of("workflowUuid", WORKFLOW_UUID, "confirmationToken", CONFIRMATION_TOKEN)));

        assertThat(result).isEqualTo(Map.of("message", "Digest is on.", "workflowUuid", WORKFLOW_UUID));
    }

    @Test
    void testDisableWorkflowDelegates() throws Exception {
        when(chatWorkflowFacade.disable(CONNECTED_USER_RUN, CHAT_WORKFLOW_TARGET, WORKFLOW_UUID))
            .thenReturn(new ChatWorkflowResultDTO("Digest is paused.", WORKFLOW_UUID, null));

        Object result = perform("disableWorkflow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID)));

        assertThat(result).isEqualTo(Map.of("message", "Digest is paused.", "workflowUuid", WORKFLOW_UUID));
    }

    @Test
    void testDeleteWorkflowWithoutTokenAsksForConfirmation() throws Exception {
        when(chatWorkflowFacade.delete(CONNECTED_USER_RUN, CHAT_WORKFLOW_TARGET, WORKFLOW_UUID, null))
            .thenReturn(RESULT);

        Object result = perform("deleteWorkflow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID)));

        assertThat((Map<String, Object>) result).containsEntry("confirmationToken", CONFIRMATION_TOKEN);
    }

    @Test
    void testListWorkflowsOfThisChat() throws Exception {
        when(chatWorkflowFacade.getWorkflows(CONNECTED_USER_RUN, CHAT_ID))
            .thenReturn(
                List.of(
                    new ChatWorkflowDTO(
                        WORKFLOW_UUID, "Digest", ChatWorkflowDTO.Status.PAUSED, CHAT_ID, null, null, null)));

        Object result = perform("listWorkflows", Map.of("chatId", CHAT_ID));

        assertThat((List<Map<String, Object>>) result)
            .singleElement()
            .satisfies(workflow -> assertThat(workflow)
                .containsEntry("workflowUuid", WORKFLOW_UUID)
                .containsEntry("status", "PAUSED"));
    }

    @Test
    void testListWorkflowsOfAllChats() throws Exception {
        when(chatWorkflowFacade.getWorkflows(CONNECTED_USER_RUN, null)).thenReturn(List.of());

        perform("listWorkflows", Map.of("chatId", CHAT_ID, "scope", "ALL"));

        verify(chatWorkflowFacade).getWorkflows(CONNECTED_USER_RUN, null);
    }

    @Test
    void testRunWorkflowNowStartsAJobWithTheDeploymentInputs() throws Exception {
        Map<String, Object> inputs = Map.of("chatId", CHAT_ID, "deliveryUrl", DELIVERY_URL);

        when(chatWorkflowFacade.getRunTarget(CONNECTED_USER_RUN, CHAT_WORKFLOW_TARGET, WORKFLOW_UUID))
            .thenReturn(new ChatWorkflowRunTarget("workflow-id", 11L, null, inputs));

        Object result = perform("runWorkflowNow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID)));

        ArgumentCaptor<JobParametersDTO> jobParametersDTOCaptor = ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createJob(jobParametersDTOCaptor.capture(), eq(11L), eq(PlatformType.AUTOMATION));

        JobParametersDTO jobParametersDTO = jobParametersDTOCaptor.getValue();

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo("workflow-id");
        assertThat(jobParametersDTO.getInputs()).isEqualTo(inputs);
        assertThat(result).isEqualTo(Map.of("message", "Running it now. The result will post here."));
    }

    @Test
    void testRunWorkflowNowNamesTheMissingConnection() throws Exception {
        when(chatWorkflowFacade.getRunTarget(CONNECTED_USER_RUN, CHAT_WORKFLOW_TARGET, WORKFLOW_UUID))
            .thenReturn(new ChatWorkflowRunTarget("workflow-id", 11L, "zendesk", Map.of()));

        Object result = perform("runWorkflowNow", withTarget(Map.of("workflowUuid", WORKFLOW_UUID)));

        Map<String, Object> resultMap = (Map<String, Object>) result;

        assertThat(String.valueOf(resultMap.get("message"))).contains("The zendesk connection is not set");

        verify(principalJobFacade, never()).createJob(any(), anyLong(), any());
    }

    @Test
    void testRunWithoutConnectedUserIsRefused() {
        when(connectedUserRunResolver.resolve(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> perform("createWorkflow", withTarget(Map.of("prompt", "Post a digest"))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("does not run for a connected user");

        verifyNoInteractions(chatWorkflowFacade);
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

        targetParameters.put("chatId", CHAT_ID);
        targetParameters.put("deliveryUrl", DELIVERY_URL);
        targetParameters.put("postMessageType", POST_MESSAGE_TYPE);
        targetParameters.put("signingSecret", SIGNING_SECRET);

        return targetParameters;
    }
}
