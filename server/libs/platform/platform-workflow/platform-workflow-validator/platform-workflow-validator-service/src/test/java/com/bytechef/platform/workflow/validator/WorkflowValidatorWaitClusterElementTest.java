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

package com.bytechef.platform.workflow.validator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade.WorkflowValidationResult;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowValidatorWaitClusterElementTest {

    private static final String WAIT_STEP_WITHOUT_CHANNELS_WORKFLOW = """
        {
            "label": "workflow1",
            "description": "",
            "triggers": [],
            "tasks": [
                {
                    "label": "Wait",
                    "name": "wait_1",
                    "type": "wait/v1/afterTimeInterval",
                    "parameters": {}
                }
            ]
        }
        """;

    private static final String WAIT_STEP_WITH_CHANNELS_WORKFLOW = """
        {
            "label": "workflow1",
            "description": "",
            "triggers": [],
            "tasks": [
                {
                    "label": "Wait",
                    "name": "wait_1",
                    "type": "wait/v1/afterTimeInterval",
                    "parameters": {},
                    "clusterElements": {
                        "approvalChannels": [
                            {"label": "Chat", "name": "chat_1", "type": "chat/v1/chat", "parameters": {}}
                        ]
                    }
                }
            ]
        }
        """;

    private static final String ASK_AND_WAIT_WORKFLOW = """
        {
            "label": "workflow1",
            "description": "",
            "triggers": [],
            "tasks": [
                {
                    "label": "Ask and Wait",
                    "name": "wait_1",
                    "type": "wait/v1/askAndWait",
                    "parameters": {},
                    "clusterElements": {
                        "approvalChannels": [
                            {"label": "Chat", "name": "chat_1", "type": "chat/v1/chat", "parameters": {}}
                        ]
                    }
                }
            ]
        }
        """;

    private final ActionDefinitionService actionDefinitionService = mock(ActionDefinitionService.class);
    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);

    private final WorkflowValidatorFacadeImpl workflowValidatorFacade = new WorkflowValidatorFacadeImpl(
        mock(ActionDefinitionFacade.class), actionDefinitionService, mock(ClusterElementDefinitionService.class),
        componentDefinitionService, mock(ConnectionService.class), SpelEvaluator.create(),
        mock(TaskDispatcherDefinitionService.class), mock(TriggerDefinitionFacade.class),
        mock(TriggerDefinitionService.class), mock(WorkflowNodeTestOutputService.class),
        mock(WorkflowService.class),
        mock(WorkflowTestConfigurationService.class), List.of(), List.of());

    @BeforeEach
    void beforeEach() {
        doAnswer(invocation -> {
            ActionDefinition actionDefinition = mock(ActionDefinition.class);

            when(actionDefinition.getName()).thenReturn(invocation.getArgument(2));

            return actionDefinition;
        }).when(actionDefinitionService)
            .getActionDefinition(anyString(), anyInt(), anyString());

        ComponentDefinition waitComponentDefinition = mock(ComponentDefinition.class);

        when(waitComponentDefinition.isClusterRoot()).thenReturn(true);
        when(waitComponentDefinition.isClusterRoot("afterTimeInterval")).thenReturn(false);
        when(waitComponentDefinition.isClusterRoot("askAndWait")).thenReturn(true);
        when(waitComponentDefinition.getTitle()).thenReturn("Wait");

        ComponentDefinition chatComponentDefinition = mock(ComponentDefinition.class);
        ClusterElementDefinition chatClusterElementDefinition = mock(ClusterElementDefinition.class);

        when(chatClusterElementDefinition.getName()).thenReturn("chat");
        when(chatClusterElementDefinition.getType()).thenReturn(
            new ClusterElementType("APPROVAL_CHANNELS", "approvalChannels", "Channels", false));
        when(chatComponentDefinition.getClusterElements()).thenReturn(List.of(chatClusterElementDefinition));
        when(chatComponentDefinition.getTitle()).thenReturn("Chat");

        when(componentDefinitionService.hasComponentDefinition(any(), any())).thenReturn(true);
        when(componentDefinitionService.getComponentDefinition("chat", 1)).thenReturn(chatComponentDefinition);
        when(componentDefinitionService.getComponentDefinition("wait", 1)).thenReturn(waitComponentDefinition);
        when(componentDefinitionService.fetchComponentDefinition("chat", 1))
            .thenReturn(Optional.of(chatComponentDefinition));
        when(componentDefinitionService.fetchComponentDefinition("wait", 1))
            .thenReturn(Optional.of(waitComponentDefinition));
    }

    @Test
    void validateWorkflowWaitStepWithoutChannelsIsValid() {
        WorkflowValidationResult result = workflowValidatorFacade.validateWorkflow(
            WAIT_STEP_WITHOUT_CHANNELS_WORKFLOW, 3L);

        assertEquals(List.of(), result.errors());
    }

    @Test
    void validateWorkflowWaitStepThatTakesNoChannelsRejectsChannels() {
        WorkflowValidationResult result = workflowValidatorFacade.validateWorkflow(
            WAIT_STEP_WITH_CHANNELS_WORKFLOW, 3L);

        assertTrue(
            result.errors()
                .stream()
                .anyMatch(error -> error.contains("approvalChannels")),
            result.errors()
                .toString());
    }

    @Test
    void validateWorkflowAskAndWaitAcceptsChannels() {
        WorkflowValidationResult result = workflowValidatorFacade.validateWorkflow(ASK_AND_WAIT_WORKFLOW, 3L);

        assertEquals(List.of(), result.errors());
    }
}
