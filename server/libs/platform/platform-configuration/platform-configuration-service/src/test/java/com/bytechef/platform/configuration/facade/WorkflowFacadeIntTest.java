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

package com.bytechef.platform.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.jdbc.JdbcWorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.voice.VoiceAgentFunction;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.config.PlatformConfigurationIntTestConfiguration;
import com.bytechef.platform.configuration.config.PlatformConfigurationIntTestConfigurationSharedMocks;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.dto.WorkflowDTO;
import com.bytechef.platform.configuration.dto.WorkflowTaskDTO;
import com.bytechef.platform.configuration.dto.WorkflowTriggerDTO;
import com.bytechef.platform.workflow.validator.exception.WorkflowValidatorErrorType;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@PlatformConfigurationIntTestConfigurationSharedMocks
@SpringBootTest(classes = PlatformConfigurationIntTestConfiguration.class)
class WorkflowFacadeIntTest {

    private static final String TEST_WORKFLOW_DEFINITION = """
        {
            "label": "Test Workflow",
            "description": "Test Description",
            "tasks": []
        }
        """;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private JdbcWorkflowRepository jdbcWorkflowRepository;

    @Autowired
    private WorkflowFacade workflowFacade;

    @Autowired
    private WorkflowService workflowService;

    @AfterEach
    void afterEach() {
        jdbcWorkflowRepository.deleteAll();
    }

    @Test
    void testGetWorkflow() {
        Workflow workflow = createWorkflow(TEST_WORKFLOW_DEFINITION);

        WorkflowDTO workflowDTO = workflowFacade.getWorkflow(workflow.getId());

        assertThat(workflowDTO).isNotNull();
        assertThat(workflowDTO.getId()).isEqualTo(workflow.getId());
        assertThat(workflowDTO.getLabel()).isEqualTo("Test Workflow");
        assertThat(workflowDTO.getDescription()).isEqualTo("Test Description");
        assertThat(workflowDTO.getTasks()).isEmpty();
        assertThat(workflowDTO.getTriggers()).isEmpty();
    }

    @Test
    void testGetWorkflowWithClusterRoot() {
        Workflow workflow = createWorkflow(
            """
                {
                    "label": "Test Workflow",
                    "description": "Test Description",
                    "tasks": [
                        {
                            "name": "testTask",
                            "type": "testComponent/v1/testOperation"
                        }
                    ]
                }
                """);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isClusterRoot("testOperation")).thenReturn(true);
        when(componentDefinitionService.fetchComponentDefinition("testComponent", 1))
            .thenReturn(Optional.of(componentDefinition));

        WorkflowDTO workflowDTO = workflowFacade.getWorkflow(workflow.getId());

        verify(componentDefinitionService, atLeastOnce()).fetchComponentDefinition("testComponent", 1);

        assertThat(workflowDTO).isNotNull();

        List<WorkflowTaskDTO> workflowTaskDTOs = workflowDTO.getTasks();

        assertThat(workflowTaskDTOs).hasSize(1);

        WorkflowTaskDTO workflowTaskDTO = workflowTaskDTOs.getFirst();

        assertThat(workflowTaskDTO.getName()).isEqualTo("testTask");
        assertThat(workflowTaskDTO.isClusterRoot()).isTrue();
    }

    @Test
    void testGetWorkflowWithClusterRootTrigger() {
        Workflow workflow = createWorkflow(
            """
                {
                    "label": "Test Workflow",
                    "description": "Test Description",
                    "triggers": [
                        {
                            "name": "trigger_1",
                            "type": "browser/v1/voiceSession",
                            "clusterElements": {
                                "voiceAgent": {
                                    "name": "voiceAgent_1",
                                    "type": "deepgram/v1/voiceAgent",
                                    "parameters": {
                                        "prompt": "hi"
                                    }
                                }
                            }
                        }
                    ],
                    "tasks": []
                }
                """);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isClusterRoot()).thenReturn(true);
        when(componentDefinitionService.fetchComponentDefinition("browser", 1))
            .thenReturn(Optional.of(componentDefinition));

        ComponentDefinition voiceAgentComponentDefinition = mock(ComponentDefinition.class);

        when(componentDefinitionService.getComponentDefinition("deepgram", 1))
            .thenReturn(voiceAgentComponentDefinition);

        WorkflowDTO workflowDTO = workflowFacade.getWorkflow(workflow.getId());

        List<WorkflowTriggerDTO> workflowTriggerDTOs = workflowDTO.getTriggers();

        assertThat(workflowTriggerDTOs).hasSize(1);

        WorkflowTriggerDTO workflowTriggerDTO = workflowTriggerDTOs.getFirst();

        assertThat(workflowTriggerDTO.clusterRoot()).isTrue();

        ClusterElementMap clusterElementMap = workflowTriggerDTO.clusterElements();

        ClusterElement clusterElement = clusterElementMap.getClusterElement(VoiceAgentFunction.VOICE_AGENT);

        assertThat(clusterElement.getType()).isEqualTo("deepgram/v1/voiceAgent");
    }

    @Test
    void testUpdateRejectsDuplicateNodeNamesAndDoesNotPersist() {
        Workflow workflow = createWorkflow(TEST_WORKFLOW_DEFINITION);

        String duplicateNodeNamesDefinition = """
            {
                "label": "Duplicate Workflow",
                "tasks": [
                    {
                        "name": "task_1",
                        "type": "testComponent/v1/testOperation"
                    },
                    {
                        "name": "task_1",
                        "type": "testComponent/v1/testOperation"
                    }
                ]
            }
            """;

        assertThatThrownBy(
            () -> workflowFacade.update(workflow.getId(), duplicateNodeNamesDefinition, workflow.getVersion()))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("task_1");

        Workflow persistedWorkflow = workflowService.getWorkflow(workflow.getId());

        assertThat(persistedWorkflow.getLabel()).isEqualTo("Test Workflow");
        assertThat(persistedWorkflow.getTasks(true)).isEmpty();
        assertThat(persistedWorkflow.getVersion()).isEqualTo(workflow.getVersion());
    }

    @Test
    void testUpdateRejectsWorkflowWithoutEnabledTrigger() {
        Workflow workflow = createWorkflow(TEST_WORKFLOW_DEFINITION);

        String allTriggersDisabledDefinition = """
            {
                "label": "Disabled Triggers Workflow",
                "triggers": [
                    {
                        "name": "trigger_1",
                        "type": "webhook/v1/webhook",
                        "disabled": true
                    }
                ],
                "tasks": []
            }
            """;

        assertThatThrownBy(
            () -> workflowFacade.update(workflow.getId(), allTriggersDisabledDefinition, workflow.getVersion()))
                .isInstanceOf(ConfigurationException.class)
                .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(WorkflowValidatorErrorType.NO_ENABLED_TRIGGER.getErrorKey());

        Workflow persistedWorkflow = workflowService.getWorkflow(workflow.getId());

        assertThat(persistedWorkflow.getLabel()).isEqualTo("Test Workflow");
        assertThat(persistedWorkflow.getVersion()).isEqualTo(workflow.getVersion());
    }

    @Test
    void testUpdateRejectsInvalidInputNameAndDoesNotPersist() {
        Workflow workflow = createWorkflow(TEST_WORKFLOW_DEFINITION);

        String invalidInputNameDefinition = """
            {
                "label": "Invalid Input Workflow",
                "inputs": [
                    {
                        "name": "my input",
                        "type": "string"
                    }
                ],
                "tasks": []
            }
            """;

        assertThatThrownBy(
            () -> workflowFacade.update(workflow.getId(), invalidInputNameDefinition, workflow.getVersion()))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("my input");

        Workflow persistedWorkflow = workflowService.getWorkflow(workflow.getId());

        assertThat(persistedWorkflow.getLabel()).isEqualTo("Test Workflow");
        assertThat(persistedWorkflow.getInputs()).isEmpty();
        assertThat(persistedWorkflow.getVersion()).isEqualTo(workflow.getVersion());
    }

    @Test
    void testUpdatePersistsWhenValidationPasses() {
        Workflow workflow = createWorkflow(TEST_WORKFLOW_DEFINITION);

        int version = workflow.getVersion();

        workflowFacade.update(
            workflow.getId(),
            """
                {
                    "label": "Updated Workflow",
                    "inputs": [
                        {
                            "name": "my_input",
                            "type": "string"
                        }
                    ],
                    "tasks": []
                }
                """,
            version);

        Workflow persistedWorkflow = workflowService.getWorkflow(workflow.getId());

        assertThat(persistedWorkflow.getLabel()).isEqualTo("Updated Workflow");
        assertThat(persistedWorkflow.getInputs()).hasSize(1);
        assertThat(persistedWorkflow.getVersion()).isGreaterThan(version);
    }

    @Test
    void testWorkflowThatCanPauseHasSseStreamResponse() {
        Workflow workflow = createWorkflow(
            """
                {
                    "label": "Agent With Approval Gate",
                    "tasks": [
                        {
                            "name": "agent",
                            "type": "aiAgent/v1/chat",
                            "clusterElements": {
                                "tools": [
                                    {
                                        "name": "gate",
                                        "type": "aiAgentUtils/v1/approvalToolGate",
                                        "clusterElements": {
                                            "tools": [
                                                {
                                                    "name": "send",
                                                    "type": "gmail/v1/sendEmail"
                                                }
                                            ]
                                        }
                                    }
                                ]
                            }
                        }
                    ]
                }
                """);

        assertThat(workflowFacade.hasSseStreamResponse(workflow.getId())).isTrue();
    }

    @Test
    void testWorkflowWithARequestApprovalStepHasSseStreamResponse() {
        Workflow workflow = createWorkflow(
            """
                {
                    "label": "Request Approval",
                    "tasks": [
                        {
                            "name": "approval",
                            "type": "approval/v1/requestApproval"
                        }
                    ]
                }
                """);

        assertThat(workflowFacade.hasSseStreamResponse(workflow.getId())).isTrue();
    }

    @Test
    void testWorkflowThatNeitherStreamsNorPausesHasNoSseStreamResponse() {
        Workflow workflow = createWorkflow(
            """
                {
                    "label": "Agent",
                    "tasks": [
                        {
                            "name": "agent",
                            "type": "aiAgent/v1/chat"
                        }
                    ]
                }
                """);

        assertThat(workflowFacade.hasSseStreamResponse(workflow.getId())).isFalse();
    }

    private Workflow createWorkflow(String definition) {
        return workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);
    }
}
