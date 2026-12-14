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
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.repository.jdbc.JdbcWorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableStringProperty;
import com.bytechef.evaluator.ExpressionEvaluationException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ObjectProperty;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.config.PlatformConfigurationIntTestConfiguration;
import com.bytechef.platform.configuration.config.PlatformConfigurationIntTestConfigurationSharedMocks;
import com.bytechef.platform.configuration.dto.ClusterElementOutputDTO;
import com.bytechef.platform.configuration.dto.WorkflowNodeOutputDTO;
import com.bytechef.platform.configuration.repository.WorkflowNodeTestOutputRepository;
import com.bytechef.platform.configuration.repository.WorkflowTestConfigurationRepository;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.domain.BaseProperty;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.workflow.task.dispatcher.definition.TaskDispatcherDsl;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.exception.TaskDispatcherDefinitionErrorType;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
@ActiveProfiles("testint")
@PlatformConfigurationIntTestConfigurationSharedMocks
@SpringBootTest(classes = PlatformConfigurationIntTestConfiguration.class)
class WorkflowNodeOutputFacadeIntTest {

    private static final long ENVIRONMENT_ID = 1L;
    private static final String UNPARSEABLE_FORMULA = "=range(1, config.linesPerRow";

    private static final String CLUSTER_ELEMENT_DEFINITION = """
        {
            "tasks": [
                {
                    "name": "aiAgent_1",
                    "type": "aiAgent/v1/chat",
                    "parameters": {},
                    "clusterElements": {
                        "tools": [
                            {"name": "hubspot_1", "type": "hubspot/v1/createContact", "parameters": {}}
                        ]
                    }
                }
            ]
        }
        """;

    private static final String LOOP_BODY_WORKFLOW = """
        {
            "tasks": [
                {"name": "action1", "type": "component/v1/action1", "parameters": {}},
                {"name": "loop1", "type": "loop/v1", "parameters": {"iteratee": [
                    {"name": "action2", "type": "component/v1/action2", "parameters": {}},
                    {"name": "action3", "type": "component/v1/action3", "parameters": {}}
                ]}}
            ]
        }
        """;

    private static final String NESTED_DISPATCHERS_WORKFLOW = """
        {
            "tasks": [
                {"name": "action1", "type": "component/v1/action1", "parameters": {}},
                {"name": "condition1", "type": "condition/v1", "parameters": {
                    "rawExpression": true,
                    "expression": "=size(${action1}) > 0",
                    "caseTrue": [
                        {"name": "loop1", "type": "loop/v1", "parameters": {
                            "items": "${action1}",
                            "iteratee": [
                                {"name": "action2", "type": "component/v1/action2", "parameters": {}}
                            ]
                        }}
                    ]
                }},
                {"name": "action3", "type": "component/v1/action3", "parameters": {}}
            ]
        }
        """;

    private static final String UNFINISHED_FORMULA_LOOP_WORKFLOW = """
        {
            "tasks": [
                {"name": "action1", "type": "component/v1/action1", "parameters": {}},
                {"name": "loop1", "type": "loop/v1", "parameters": {"items": "${action1}", "iteratee": [
                    {"name": "action2", "type": "component/v1/action2", "parameters": {"value": "=exists("}}
                ]}}
            ]
        }
        """;

    @Autowired
    private ActionDefinitionFacade actionDefinitionFacade;

    @Autowired
    private ActionDefinitionService actionDefinitionService;

    @Autowired
    private ClusterElementDefinitionFacade clusterElementDefinitionFacade;

    @Autowired
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @Autowired
    private JdbcWorkflowRepository jdbcWorkflowRepository;

    @Autowired
    private TaskDispatcherDefinitionService taskDispatcherDefinitionService;

    @Autowired
    private TriggerDefinitionFacade triggerDefinitionFacade;

    @Autowired
    private TriggerDefinitionService triggerDefinitionService;

    @Autowired
    private WorkflowNodeOutputFacade workflowNodeOutputFacade;

    @Autowired
    private WorkflowNodeTestOutputRepository workflowNodeTestOutputRepository;

    @Autowired
    private WorkflowNodeTestOutputService workflowNodeTestOutputService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkflowTestConfigurationRepository workflowTestConfigurationRepository;

    @Autowired
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    @AfterEach
    void afterEach() {
        workflowNodeTestOutputRepository.deleteAll();
        workflowTestConfigurationRepository.deleteAll();
        jdbcWorkflowRepository.deleteAll();
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsReturnsOutputsForPreviousNodes() {
        String workflowId = createWorkflow(tasksDefinition("action1", "action2"));

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value"), null));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1");
    }

    @Test
    void testGetPreviousWorkflowNodeSampleOutputsReturnsSampleOutputs() {
        String workflowId = createWorkflow(tasksDefinition("action1", "action2"));

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value"), null));

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(sampleOutputs).containsOnlyKeys("action1");
        assertThat(sampleOutputs.get("action1")).isEqualTo(Map.of("key", "value"));
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsIncludesLoopTaskDispatcherOutputForSiblings() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "loop1", "type": "loop/v1", "parameters": {"iteratee": []}},
                        {"name": "action2", "type": "component/v1/action2", "parameters": {}}
                    ]
                }
                """);

        TaskDispatcherDefinition taskDispatcherDefinition = mock(TaskDispatcherDefinition.class);

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("loop", 1))
            .thenReturn(taskDispatcherDefinition);
        when(taskDispatcherDefinitionService.isDynamicOutputDefined("loop", 1)).thenReturn(false);
        when(taskDispatcherDefinition.getOutputResponse()).thenReturn(mock(OutputResponse.class));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).hasSize(1);

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputDTOs.getFirst();

        assertThat(workflowNodeOutputDTO.workflowNodeName()).isEqualTo("loop1");
        assertThat(workflowNodeOutputDTO.taskDispatcherDefinition()).isSameAs(taskDispatcherDefinition);
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsIncludesEveryTaskOfTheLoopBodyForATaskInside() {
        String workflowId = createWorkflow(LOOP_BODY_WORKFLOW);

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value1"), null));
        stubStaticActionOutput("action2", new OutputResponse(null, Map.of("key", "value2"), null));
        stubStaticActionOutput("action3", new OutputResponse(null, Map.of("key", "value3"), null));
        stubLoopDispatcher();

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "loop1", "action2", "action3");
    }

    @Test
    void testGetPreviousWorkflowNodeSampleOutputsKeepsOnlyEarlierTasksOfTheLoopBody() {
        String workflowId = createWorkflow(LOOP_BODY_WORKFLOW);

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value1"), null));
        stubStaticActionOutput("action2", new OutputResponse(null, Map.of("key", "value2"), null));
        stubLoopDispatcher();

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(sampleOutputs).doesNotContainKeys("action2", "action3");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsTerminatesForALoopBodyWithDynamicTasks() {
        String workflowId = createWorkflow(LOOP_BODY_WORKFLOW);

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value1"), null));
        stubDynamicAction("action2");
        stubDynamicAction("action3");
        stubLoopDispatcher();

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), any(), anyMap(), anyMap(), eq(workflowId)))
            .thenReturn(new OutputResponse(null, Map.of("key", "value"), null));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action3", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "loop1", "action2", "action3");
    }

    @Test
    void testNodeWhoseDynamicOutputFailsDoesNotBreakTheOutputsOfTheNodesAfterIt() {
        String workflowId = createWorkflow(tasksDefinition("action1", "action2", "action3"));

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("field1", "value1"), null));
        stubDynamicAction("action2");

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), eq("action2"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenThrow(
                    new IllegalStateException("Table does not have primary key column 'id': dt_0_conversations"));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action3", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "action2");
        assertThat(workflowNodeOutputDTOs.getFirst()
            .getSampleOutput()).isNotNull();

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action3", ENVIRONMENT_ID);

        assertThat(sampleOutputs.get("action1")).isEqualTo(Map.of("field1", "value1"));
    }

    @Test
    void testLoopWhoseItemsCannotBeEvaluatedDoesNotBreakTheOutputsOfTheNodesAfterIt() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "loop1",
                            "type": "loop/v1",
                            "parameters": {"items": "%s", "iteratee": []}
                        },
                        {"name": "action2", "type": "component/v1/action2", "parameters": {}}
                    ]
                }
                """.formatted(UNPARSEABLE_FORMULA));

        TaskDispatcherDefinition taskDispatcherDefinition = mock(TaskDispatcherDefinition.class);
        OutputResponse loopOutputResponse = mock(OutputResponse.class);

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("loop", 1))
            .thenReturn(taskDispatcherDefinition);
        when(taskDispatcherDefinitionService.isDynamicOutputDefined("loop", 1)).thenReturn(true);
        when(taskDispatcherDefinition.getOutputResponse()).thenReturn(loopOutputResponse);

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).hasSize(1);

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputDTOs.getFirst();

        assertThat(workflowNodeOutputDTO.workflowNodeName()).isEqualTo("loop1");
        assertThat(workflowNodeOutputDTO.taskDispatcherDefinition()).isSameAs(taskDispatcherDefinition);
        assertThat(workflowNodeOutputDTO.outputResponse()).isSameAs(loopOutputResponse);
        assertThat(workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(workflowId, "action2", ENVIRONMENT_ID))
            .isEmpty();

        verify(taskDispatcherDefinitionService, never()).executeOutput(any(), anyInt(), anyMap());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "=exists(", "=exists()", "=exist('a')", "=10/0", "=${}"
    })
    void testGetPreviousWorkflowNodeOutputsKeepsTheLoopsAroundATaskWithAnUnfinishedFormula(String formula) {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "loop1", "type": "loop/v1", "parameters": {"items": [[1]], "iteratee": [
                            {"name": "loop2", "type": "loop/v1", "parameters": {"items": "${loop1.item}", "iteratee": [
                                {"name": "action1", "type": "component/v1/action1", "parameters": {"value": "%s"}}
                            ]}}
                        ]}}
                    ]
                }
                """.formatted(formula));

        OutputResponse variableOutputResponse = stubDispatcherVariableOutput("loop", "iteratee");

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value"), null));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs)
            .extracting(WorkflowNodeOutputDTO::workflowNodeName, WorkflowNodeOutputDTO::variableOutputResponse)
            .containsExactly(
                tuple("loop1", variableOutputResponse), tuple("loop2", variableOutputResponse),
                tuple("action1", null));

        verify(taskDispatcherDefinitionService, atLeastOnce()).executeVariableProperties(
            eq("loop"), eq(1), argThat(inputParameters -> Objects.equals(inputParameters.get("items"), "value")));
    }

    @Test
    void testGetPreviousWorkflowNodeSampleOutputsKeepsTheLoopAroundATaskWithAnUnfinishedFormula() {
        String workflowId = createWorkflow(UNFINISHED_FORMULA_LOOP_WORKFLOW);

        OutputResponse variableOutputResponse = stubDispatcherVariableOutput("loop", "iteratee");

        stubStaticActionOutput("action1", new OutputResponse(null, List.of("first", "second"), null));

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(sampleOutputs.get("loop1")).isEqualTo(variableOutputResponse.sampleOutput());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testLoopItemsAreEvaluatedWhenATaskInsideHasAnUnfinishedFormula() {
        String workflowId = createWorkflow(UNFINISHED_FORMULA_LOOP_WORKFLOW);

        OutputResponse variableOutputResponse = stubDispatcherVariableOutput("loop", "iteratee");

        stubStaticActionOutput("action1", new OutputResponse(null, List.of("first", "second"), null));

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "loop1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO.variableOutputResponse()).isEqualTo(variableOutputResponse);

        ArgumentCaptor<Map<String, ?>> inputParametersCaptor = ArgumentCaptor.forClass(Map.class);

        verify(taskDispatcherDefinitionService).executeVariableProperties(
            eq("loop"), eq(1), inputParametersCaptor.capture());

        Map<String, ?> inputParameters = inputParametersCaptor.getValue();

        assertThat(inputParameters.get("items")).isEqualTo(List.of("first", "second"));
        assertThat(inputParameters.get("iteratee")).asInstanceOf(InstanceOfAssertFactories.list(Map.class))
            .extracting(task -> task.get("name"), task -> task.get("parameters"))
            .containsExactly(tuple("action2", Map.of("value", "=exists(")));
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|', value = {
            "loop | iteratee | [%s]",
            "each | iteratee | %s",
            "map | iteratee | [%s]",
            "on-error | on-error-branch | [%s]"
        })
    void testGetPreviousWorkflowNodeOutputsKeepsTheVariablesOfTheDispatcherAroundATaskWithAnUnfinishedFormula(
        String dispatcherName, String taskPropertyName, String taskPropertyValue) {

        String workflowId = createWorkflow(
            unfinishedFormulaWorkflow(dispatcherName, taskPropertyName, taskPropertyValue));

        OutputResponse variableOutputResponse = stubDispatcherVariableOutput(dispatcherName, taskPropertyName);

        stubStaticActionOutput("action0", new OutputResponse(null, Map.of("key", "value"), null));
        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value"), null));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs)
            .extracting(WorkflowNodeOutputDTO::workflowNodeName, WorkflowNodeOutputDTO::variableOutputResponse)
            .contains(tuple("dispatcher1", variableOutputResponse));
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|', value = {
            "map | iteratee | [%s]",
            "condition | caseTrue | [%s]",
            "condition | caseFalse | [%s]",
            "branch | cases | [{\"key\": \"k1\", \"tasks\": [%s]}]",
            "branch | default | [%s]",
            "fork-join | branches | [[%s]]",
            "graph | nodes | [%s]"
        })
    void testGetPreviousWorkflowNodeOutputsKeepsTheOutputOfADispatcherWhoseLastTaskHasAnUnfinishedFormula(
        String dispatcherName, String taskPropertyName, String taskPropertyValue) {

        String workflowId = createWorkflow(
            unfinishedFormulaWorkflow(dispatcherName, taskPropertyName, taskPropertyValue));
        OutputResponse actionOutputResponse = new OutputResponse(null, Map.of("key", "value"), null);
        OutputResponse outputResponse = new OutputResponse(null, List.of("value"), null);

        stubDispatcherVariableOutput(dispatcherName, taskPropertyName);
        stubStaticActionOutput("action0", actionOutputResponse);
        stubDynamicAction("action1");
        stubDispatcherOutputOfLastTask(workflowId, dispatcherName, "action1", outputResponse);

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs)
            .extracting(WorkflowNodeOutputDTO::workflowNodeName, WorkflowNodeOutputDTO::outputResponse)
            .containsExactly(tuple("action0", actionOutputResponse), tuple("dispatcher1", outputResponse));
    }

    @Test
    void testGetPreviousWorkflowNodeSampleOutputsSkipsTheFailedOutputOfTheLastTaskOfADispatcher() {
        String workflowId = createWorkflow(unfinishedFormulaWorkflow("condition", "caseTrue", "[%s]"));

        stubDispatcherVariableOutput("condition", "caseTrue");
        stubStaticActionOutput("action0", new OutputResponse(null, Map.of("key", "value"), null));
        stubDynamicAction("action1");
        stubDispatcherOutputOfLastTask(workflowId, "condition", "action1", null);

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(sampleOutputs.get("action0")).isEqualTo(Map.of("key", "value"));
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsKeepsTheOtherNodesWhenTheOutputOfADispatcherFails() {
        String workflowId = createWorkflow(unfinishedFormulaWorkflow("condition", "caseTrue", "[%s]"));

        stubDispatcherVariableOutput("condition", "caseTrue");
        stubStaticActionOutput("action0", new OutputResponse(null, Map.of("key", "value"), null));

        when(taskDispatcherDefinitionService.executeOutput(eq("condition"), eq(1), anyMap()))
            .thenThrow(
                new ConfigurationException(
                    new IllegalStateException("connection refused"), Map.of(),
                    TaskDispatcherDefinitionErrorType.EXECUTE_OUTPUT));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action0", "dispatcher1");
    }

    @Test
    void testGetWorkflowNodeOutputOfADispatcherReportsTheFailedOutputOfItsLastTask() {
        String workflowId = createWorkflow(unfinishedFormulaWorkflow("condition", "caseTrue", "[%s]"));

        stubDispatcherVariableOutput("condition", "caseTrue");
        stubStaticActionOutput("action0", new OutputResponse(null, Map.of("key", "value"), null));
        stubDynamicAction("action1");
        stubDispatcherOutputOfLastTask(workflowId, "condition", "action1", null);

        assertThatThrownBy(
            () -> workflowNodeOutputFacade.getWorkflowNodeOutput(workflowId, "dispatcher1", ENVIRONMENT_ID))
                .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsOffersTheErrorOfAnErrorHandlerOnlyInItsErrorBranch() {
        String workflowId = createWorkflow(unfinishedFormulaWorkflow("on-error", "main-branch", "[%s]"));

        stubDispatcherVariableOutput("on-error", "main-branch");
        stubStaticActionOutput("action0", new OutputResponse(null, Map.of("key", "value"), null));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs)
            .extracting(WorkflowNodeOutputDTO::workflowNodeName, WorkflowNodeOutputDTO::variableOutputResponse)
            .containsExactly(tuple("action0", null), tuple("dispatcher1", null));
    }

    @Test
    void testGetWorkflowNodeOutputOfLoopThrowsExpressionEvaluationExceptionOnItemsEvaluationFailure() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "loop1",
                            "type": "loop/v1",
                            "parameters": {"items": "%s", "iteratee": []}
                        }
                    ]
                }
                """.formatted(UNPARSEABLE_FORMULA));

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("loop", 1))
            .thenReturn(mock(TaskDispatcherDefinition.class));
        when(taskDispatcherDefinitionService.isDynamicOutputDefined("loop", 1)).thenReturn(true);

        assertThatThrownBy(() -> workflowNodeOutputFacade.getWorkflowNodeOutput(workflowId, "loop1", ENVIRONMENT_ID))
            .isInstanceOf(ExpressionEvaluationException.class);
    }

    @Test
    void testTriggerWhoseDynamicOutputFailsDoesNotBreakTheOutputsOfTheNodesAfterIt() {
        String workflowId = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "dataTable/v1/recordUpdated", "parameters": {}}
                    ],
                    "tasks": [
                        {"name": "action1", "type": "component/v1/action1", "parameters": {}}
                    ]
                }
                """);

        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(triggerDefinitionService.getTriggerDefinition("dataTable", 1, "recordUpdated"))
            .thenReturn(triggerDefinition);
        when(triggerDefinition.getOutputResponse())
            .thenReturn(new OutputResponse(null, Map.of("row", "value"), null));
        when(triggerDefinitionFacade.executeOutput(eq("dataTable"), eq(1), eq("recordUpdated"), anyMap(), any(),
            eq(workflowId)))
                .thenThrow(
                    new IllegalStateException("Table does not have primary key column 'id': dt_0_conversations"));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("trigger_1");
        assertThat(workflowNodeOutputDTOs.getFirst()
            .getSampleOutput()).isEqualTo(Map.of("row", "value"));
    }

    @Test
    void testNodeWhoseActionDefinitionIsMissingDoesNotBreakTheOutputsOfTheNodesAfterIt() {
        String workflowId = createWorkflow(tasksDefinition("action1", "action2", "action3"));

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("field1", "value1"), null));

        when(actionDefinitionService.getActionDefinition("component", 1, "action2"))
            .thenThrow(
                new IllegalArgumentException("The component 'component' does not contain the 'action2' action."));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action3", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1");

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action3", ENVIRONMENT_ID);

        assertThat(sampleOutputs.get("action1")).isEqualTo(Map.of("field1", "value1"));
    }

    @Test
    void testTriggerWhoseComponentDefinitionIsMissingDoesNotBreakTheOutputsOfTheNodesAfterIt() {
        String workflowId = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "viber/v1/newMessage", "parameters": {}}
                    ],
                    "tasks": [
                        {"name": "action1", "type": "component/v1/action1", "parameters": {}},
                        {"name": "action2", "type": "component/v1/action2", "parameters": {}}
                    ]
                }
                """);

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("field1", "value1"), null));

        when(triggerDefinitionService.getTriggerDefinition("viber", 1, "newMessage"))
            .thenThrow(
                new IllegalArgumentException("Component definition with name 'viber' and version '1' not found"));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1");
    }

    @Test
    void testGetWorkflowNodeOutputReturnsNullWhenTheNodeActionDefinitionIsMissing() {
        String workflowId = createWorkflow(tasksDefinition("action1"));

        when(actionDefinitionService.getActionDefinition("component", 1, "action1"))
            .thenThrow(
                new IllegalArgumentException("The component 'component' does not contain the 'action1' action."));

        assertThat(workflowNodeOutputFacade.getWorkflowNodeOutput(workflowId, "action1", ENVIRONMENT_ID)).isNull();
    }

    @Test
    void testGetWorkflowNodeOutputReturnsNullWhenTheTriggerComponentDefinitionIsMissing() {
        String workflowId = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "viber/v1/newMessage", "parameters": {}}
                    ],
                    "tasks": []
                }
                """);

        when(triggerDefinitionService.getTriggerDefinition("viber", 1, "newMessage"))
            .thenThrow(
                new IllegalArgumentException("Component definition with name 'viber' and version '1' not found"));

        assertThat(workflowNodeOutputFacade.getWorkflowNodeOutput(workflowId, "trigger_1", ENVIRONMENT_ID)).isNull();
    }

    @Test
    void testTaskDispatcherWhoseDefinitionIsMissingDoesNotBreakTheOutputsOfTheNodesAfterIt() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "action1", "type": "component/v1/action1", "parameters": {}},
                        {"name": "unknown1", "type": "unknown/v1", "parameters": {}},
                        {"name": "action2", "type": "component/v1/action2", "parameters": {}}
                    ]
                }
                """);

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("field1", "value1"), null));

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("unknown", 1))
            .thenThrow(new IllegalArgumentException("Task dispatcher definition 'unknown' not found"));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1");
    }

    @Test
    void testOnlyTheNodesWhoseDefinitionIsMissingAreSkipped() {
        String workflowId = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "viber/v1/newMessage", "parameters": {}},
                        {"name": "trigger_2", "type": "infobip/v1/newMessage", "parameters": {}}
                    ],
                    "tasks": [
                        {"name": "viber_1", "type": "viber/v1/sendTextMessage", "parameters": {}},
                        {"name": "infobip_1", "type": "infobip/v1/sendViberBotTextMessage", "parameters": {}},
                        {"name": "action1", "type": "component/v1/action1", "parameters": {}},
                        {"name": "var_1", "type": "var/v1/set", "parameters": {}}
                    ]
                }
                """);

        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(triggerDefinitionService.getTriggerDefinition("viber", 1, "newMessage"))
            .thenThrow(
                new IllegalArgumentException("Component definition with name 'viber' and version '1' not found"));
        when(triggerDefinitionService.getTriggerDefinition("infobip", 1, "newMessage"))
            .thenReturn(triggerDefinition);
        when(triggerDefinition.getOutputResponse())
            .thenReturn(new OutputResponse(null, Map.of("message", "hello"), null));
        when(actionDefinitionService.getActionDefinition("viber", 1, "sendTextMessage"))
            .thenThrow(
                new IllegalArgumentException("Component definition with name 'viber' and version '1' not found"));
        when(actionDefinitionService.getActionDefinition("infobip", 1, "sendViberBotTextMessage"))
            .thenThrow(
                new IllegalArgumentException(
                    "The component 'infobip' does not contain the 'sendViberBotTextMessage' action."));

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("field1", "value1"), null));

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "var_1", ENVIRONMENT_ID);

        assertThat(sampleOutputs).containsOnlyKeys("trigger_2", "action1");
        assertThat(sampleOutputs.get("trigger_2")).isEqualTo(Map.of("message", "hello"));
        assertThat(sampleOutputs.get("action1")).isEqualTo(Map.of("field1", "value1"));
    }

    @Test
    void testSampleOutputsCachePreventsDuplicateComputation() {
        String workflowId = createWorkflow(tasksDefinition("action1", "action2", "action3"));

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("field1", "value1"), null));
        stubDynamicAction("action2");

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), eq("action2"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenReturn(new OutputResponse(null, Map.of("dynamic", "result"), null));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action3", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "action2");
        assertThat(workflowNodeOutputDTOs.get(1)
            .getSampleOutput()).isEqualTo(Map.of("dynamic", "result"));

        verify(actionDefinitionService, times(2)).getActionDefinition("component", 1, "action1");
    }

    @Test
    void testSampleOutputsCacheDeduplicatesAcrossMultipleDynamicNodes() {
        String workflowId = createWorkflow(tasksDefinition("action1", "action2", "action3", "action4"));

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("f1", "v1"), null));
        stubDynamicAction("action2");
        stubDynamicAction("action3");

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), eq("action2"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenReturn(new OutputResponse(null, Map.of("d2", "r2"), null));
        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), eq("action3"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenReturn(new OutputResponse(null, Map.of("d3", "r3"), null));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action4", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).hasSize(3);

        // Once for the top-level walk, once while computing action2's predecessors and once while computing
        // action3's predecessors. Without the per-call sample output cache, action3's walk would recompute action2's
        // predecessors and fetch action1 a fourth time.
        verify(actionDefinitionService, times(3)).getActionDefinition("component", 1, "action1");
    }

    @Test
    void testDynamicOutputOfANodeBeforeNestedDispatchersRunsOnceForATaskInside() {
        String workflowId = createWorkflow(NESTED_DISPATCHERS_WORKFLOW);

        stubDynamicAction("action1");
        stubDispatcherWithDynamicOutput("condition");
        stubDispatcherWithDynamicOutput("loop");

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), eq("action1"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenReturn(new OutputResponse(null, List.of(Map.of("email", "a@b.c")), null));

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(sampleOutputs).containsKey("action1");

        verify(actionDefinitionFacade, times(1)).executeOutput(
            eq("component"), eq(1), eq("action1"), anyMap(), anyMap(), eq(workflowId));
    }

    @Test
    void testDynamicOutputOfANodeBeforeADispatcherRunsOnceWhenTheDispatcherResolvesItsLastTask() {
        String workflowId = createWorkflow(NESTED_DISPATCHERS_WORKFLOW);

        stubDynamicAction("action1");
        stubDynamicAction("action3");
        stubDispatcherWithDynamicOutput("condition");
        stubDispatcherWithDynamicOutput("loop");

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), eq("action1"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenReturn(new OutputResponse(null, List.of(Map.of("email", "a@b.c")), null));

        when(taskDispatcherDefinitionService.executeOutput(eq("condition"), eq(1), anyMap()))
            .thenAnswer(invocation -> {
                workflowNodeOutputFacade.getWorkflowNodeOutput(workflowId, "loop1", ENVIRONMENT_ID);

                return null;
            });

        workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(workflowId, "action3", ENVIRONMENT_ID);

        verify(actionDefinitionFacade, times(1)).executeOutput(
            eq("component"), eq(1), eq("action1"), anyMap(), anyMap(), eq(workflowId));
    }

    @Test
    void testFailingDynamicOutputOfANodeBeforeNestedDispatchersRunsOnceAndIsSkipped() {
        String workflowId = createWorkflow(NESTED_DISPATCHERS_WORKFLOW);

        stubDynamicAction("action1");
        stubDispatcherWithDynamicOutput("condition");
        stubDispatcherWithDynamicOutput("loop");

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), eq("action1"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenThrow(new IllegalStateException("connection refused"));

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(sampleOutputs).doesNotContainKey("action1");

        verify(actionDefinitionFacade, times(1)).executeOutput(
            eq("component"), eq(1), eq("action1"), anyMap(), anyMap(), eq(workflowId));
    }

    @Test
    void testDynamicOutputIsResolvedAgainOnTheNextRequest() {
        String workflowId = createWorkflow(tasksDefinition("action1", "action2"));

        stubDynamicAction("action1");

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), eq("action1"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenReturn(new OutputResponse(null, Map.of("key", "first"), null))
                .thenReturn(new OutputResponse(null, Map.of("key", "second"), null));

        WorkflowNodeOutputDTO firstWorkflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "action1", ENVIRONMENT_ID);
        WorkflowNodeOutputDTO secondWorkflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "action1", ENVIRONMENT_ID);

        assertThat(firstWorkflowNodeOutputDTO.getSampleOutput()).isEqualTo(Map.of("key", "first"));
        assertThat(secondWorkflowNodeOutputDTO.getSampleOutput()).isEqualTo(Map.of("key", "second"));
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsReturnsEmptyListForFirstNode() {
        String workflowId = createWorkflow(tasksDefinition("action1"));

        assertThat(workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(workflowId, "action1", ENVIRONMENT_ID))
            .isEmpty();
    }

    @Test
    void testGetWorkflowNodeOutputThrowsExpressionEvaluationExceptionOnParameterEvaluationFailure() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "action1", "type": "component/v1/action1", "parameters": {"value": "%s"}}
                    ]
                }
                """.formatted(UNPARSEABLE_FORMULA));

        stubDynamicAction("action1");

        assertThatThrownBy(
            () -> workflowNodeOutputFacade.getWorkflowNodeOutput(workflowId, "action1", ENVIRONMENT_ID))
                .isInstanceOf(ExpressionEvaluationException.class);

        verify(actionDefinitionFacade, never()).executeOutput(any(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void testGetClusterElementOutputMarksSavedTestOutputAsTestOutputResponse() {
        String workflowId = createWorkflow(CLUSTER_ELEMENT_DEFINITION);
        ClusterElementDefinition clusterElementDefinition = stubClusterElementDefinitions();

        saveTestOutput(workflowId, "hubspot_1", "hubspot/v1/createContact", Map.of("id", "contact-42"), false);

        ClusterElementOutputDTO clusterElementOutputDTO = workflowNodeOutputFacade.getClusterElementOutput(
            workflowId, "aiAgent_1", "tools", "hubspot_1", ENVIRONMENT_ID);

        assertThat(clusterElementOutputDTO).isNotNull();
        assertThat(clusterElementOutputDTO.clusterElementDefinition()).isSameAs(clusterElementDefinition);
        assertThat(clusterElementOutputDTO.sampleOutput()).isEqualTo(Map.of("id", "contact-42"));
        assertThat(clusterElementOutputDTO.testOutputResponse()).isTrue();

        verify(clusterElementDefinitionFacade, never()).executeOutput(any(), anyInt(), any(), any(), any());
    }

    @Test
    void testGetClusterElementOutputDoesNotMarkDefinitionOutputAsTestOutputResponse() {
        String workflowId = createWorkflow(CLUSTER_ELEMENT_DEFINITION);
        ClusterElementDefinition clusterElementDefinition = stubClusterElementDefinitions();

        when(clusterElementDefinition.getOutputResponse())
            .thenReturn(new OutputResponse(null, Map.of("id", "sample id")));

        ClusterElementOutputDTO clusterElementOutputDTO = workflowNodeOutputFacade.getClusterElementOutput(
            workflowId, "aiAgent_1", "tools", "hubspot_1", ENVIRONMENT_ID);

        assertThat(clusterElementOutputDTO).isNotNull();
        assertThat(clusterElementOutputDTO.sampleOutput()).isEqualTo(Map.of("id", "sample id"));
        assertThat(clusterElementOutputDTO.testOutputResponse()).isFalse();
    }

    @Test
    void testGetClusterElementOutputMarksDynamicOutputAsTestOutputResponse() {
        String workflowId = createWorkflow(CLUSTER_ELEMENT_DEFINITION);

        stubClusterElementDefinitions();

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflowId, "hubspot_1", "hubspot_1", 5L, false, ENVIRONMENT_ID);

        when(clusterElementDefinitionFacade.executeOutput(eq("hubspot"), eq(1), eq("createContact"), anyMap(), eq(5L)))
            .thenReturn(new OutputResponse(null, Map.of("id", "contact-42")));

        ClusterElementOutputDTO clusterElementOutputDTO = workflowNodeOutputFacade.getClusterElementOutput(
            workflowId, "aiAgent_1", "tools", "hubspot_1", ENVIRONMENT_ID);

        assertThat(clusterElementOutputDTO).isNotNull();
        assertThat(clusterElementOutputDTO.sampleOutput()).isEqualTo(Map.of("id", "contact-42"));
        assertThat(clusterElementOutputDTO.testOutputResponse()).isTrue();
    }

    @Test
    void testGetClusterElementOutputDoesNotMarkGeneratedDynamicOutputAsTestOutputResponse() {
        String workflowId = createWorkflow(CLUSTER_ELEMENT_DEFINITION);

        stubClusterElementDefinitions();

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflowId, "hubspot_1", "hubspot_1", 5L, false, ENVIRONMENT_ID);

        when(clusterElementDefinitionFacade.executeOutput(eq("hubspot"), eq(1), eq("createContact"), anyMap(), eq(5L)))
            .thenReturn(new OutputResponse(null, Map.of("id", "sample id"), null, true));

        ClusterElementOutputDTO clusterElementOutputDTO = workflowNodeOutputFacade.getClusterElementOutput(
            workflowId, "aiAgent_1", "tools", "hubspot_1", ENVIRONMENT_ID);

        assertThat(clusterElementOutputDTO).isNotNull();
        assertThat(clusterElementOutputDTO.sampleOutput()).isEqualTo(Map.of("id", "sample id"));
        assertThat(clusterElementOutputDTO.testOutputResponse()).isFalse();
    }

    @Test
    void testGetWorkflowNodeOutputMarksDynamicOutputAsTestOutputResponse() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "var_1", "type": "var/v1/set", "parameters": {"value": "pero"}}
                    ]
                }
                """);

        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinitionService.getActionDefinition("var", 1, "set")).thenReturn(actionDefinition);
        when(actionDefinitionService.isDynamicOutputDefined("var", 1, "set")).thenReturn(true);

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflowId, "var_1", "connection", 7L, false, ENVIRONMENT_ID);

        when(actionDefinitionFacade.executeOutput(
            "var", 1, "set", Map.of("value", "pero"), Map.of("connection", 7L), workflowId))
                .thenReturn(new OutputResponse(null, "pero"));

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "var_1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO).isNotNull();
        assertThat(workflowNodeOutputDTO.getSampleOutput()).isEqualTo("pero");
        assertThat(workflowNodeOutputDTO.testOutputResponse()).isTrue();
    }

    @Test
    void testGetWorkflowNodeOutputDoesNotMarkGeneratedDynamicOutputAsTestOutputResponse() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "googleMail_1", "type": "googleMail/v1/getEmail", "parameters": {"id": "42"}}
                    ]
                }
                """);

        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinitionService.getActionDefinition("googleMail", 1, "getEmail")).thenReturn(actionDefinition);
        when(actionDefinitionService.isDynamicOutputDefined("googleMail", 1, "getEmail")).thenReturn(true);

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflowId, "googleMail_1", "connection", 7L, false, ENVIRONMENT_ID);

        when(actionDefinitionFacade.executeOutput(
            "googleMail", 1, "getEmail", Map.of("id", "42"), Map.of("connection", 7L), workflowId))
                .thenReturn(new OutputResponse(null, Map.of("id", "sample id"), null, true));

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "googleMail_1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO).isNotNull();
        assertThat(workflowNodeOutputDTO.getSampleOutput()).isEqualTo(Map.of("id", "sample id"));
        assertThat(workflowNodeOutputDTO.testOutputResponse()).isFalse();
    }

    @Test
    void testGetWorkflowNodeOutputDoesNotMarkDefinitionOutputAsTestOutputResponse() {
        String workflowId = createWorkflow(tasksDefinition("action_1"));

        stubStaticActionOutput("action_1", new OutputResponse(null, Map.of("id", "sample id")));

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "action_1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO).isNotNull();
        assertThat(workflowNodeOutputDTO.getSampleOutput()).isEqualTo(Map.of("id", "sample id"));
        assertThat(workflowNodeOutputDTO.testOutputResponse()).isFalse();
    }

    @Test
    void testGetWorkflowNodeOutputSkipsDynamicOutputWhenRequiredPropertyIsMissing() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "dataStorage_1", "type": "dataStorage/v1/getValue", "parameters": {}}
                    ]
                }
                """);

        stubDataStorageGetValue(requiredStringProperty("key", null));

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "dataStorage_1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO).isNotNull();
        assertThat(workflowNodeOutputDTO.outputResponse()).isNull();
        assertThat(workflowNodeOutputDTO.testOutputResponse()).isFalse();

        verify(actionDefinitionFacade, never()).executeOutput(any(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void testGetWorkflowNodeOutputRunsDynamicOutputWhenRequiredPropertiesAreSet() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "dataStorage_1", "type": "dataStorage/v1/getValue", "parameters": {"key": "counter"}}
                    ]
                }
                """);

        stubDataStorageGetValue(requiredStringProperty("key", null));

        when(actionDefinitionFacade.executeOutput(
            eq("dataStorage"), eq(1), eq("getValue"), eq(Map.of("key", "counter")), anyMap(), eq(workflowId)))
                .thenReturn(new OutputResponse(null, 42));

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "dataStorage_1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO).isNotNull();
        assertThat(workflowNodeOutputDTO.getSampleOutput()).isEqualTo(42);
        assertThat(workflowNodeOutputDTO.testOutputResponse()).isTrue();
    }

    @Test
    void testGetWorkflowNodeOutputIgnoresMissingRequiredPropertyHiddenByDisplayCondition() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "dataStorage_1", "type": "dataStorage/v1/getValue", "parameters": {"type": "NUMBER"}}
                    ]
                }
                """);

        stubDataStorageGetValue(requiredStringProperty("defaultValue", "type == 'STRING'"));

        when(actionDefinitionFacade.executeOutput(eq("dataStorage"), eq(1), eq("getValue"), anyMap(), anyMap(),
            eq(workflowId)))
                .thenReturn(new OutputResponse(null, 42));

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "dataStorage_1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO).isNotNull();
        assertThat(workflowNodeOutputDTO.getSampleOutput()).isEqualTo(42);
    }

    @Test
    void testGetWorkflowNodeOutputOfTriggerSkipsDynamicOutputWhenRequiredPropertyIsMissing() {
        String workflowId = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "dataTable/v1/recordUpdated", "parameters": {}}
                    ],
                    "tasks": []
                }
                """);

        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(triggerDefinitionService.getTriggerDefinition("dataTable", 1, "recordUpdated"))
            .thenReturn(triggerDefinition);
        doReturn(List.of(requiredStringProperty("table", null))).when(triggerDefinition)
            .getProperties();
        when(triggerDefinition.getOutputResponse())
            .thenReturn(new OutputResponse(null, Map.of("row", "value"), null));

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "trigger_1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO).isNotNull();
        assertThat(workflowNodeOutputDTO.getSampleOutput()).isEqualTo(Map.of("row", "value"));
        assertThat(workflowNodeOutputDTO.testOutputResponse()).isFalse();

        verify(triggerDefinitionFacade, never()).executeOutput(any(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void testGetClusterElementOutputReportsTruncatedSavedTestOutput() {
        String workflowId = createWorkflow(CLUSTER_ELEMENT_DEFINITION);

        stubClusterElementDefinitions();

        saveTestOutput(workflowId, "hubspot_1", "hubspot/v1/createContact", List.of(1, 2), true);

        ClusterElementOutputDTO clusterElementOutputDTO = workflowNodeOutputFacade.getClusterElementOutput(
            workflowId, "aiAgent_1", "tools", "hubspot_1", ENVIRONMENT_ID);

        assertThat(clusterElementOutputDTO).isNotNull();
        assertThat(clusterElementOutputDTO.sampleOutputTruncated()).isTrue();
        assertThat(clusterElementOutputDTO.sampleOutput()).isEqualTo(List.of(1, 2));
    }

    @Test
    void testGetWorkflowNodeOutputReportsTruncatedSavedTestOutput() {
        String workflowId = createWorkflow(tasksDefinition("action_1"));

        when(actionDefinitionService.getActionDefinition("component", 1, "action_1"))
            .thenReturn(mock(ActionDefinition.class));

        saveTestOutput(workflowId, "action_1", "component/v1/action_1", List.of(1, 2), true);

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
            workflowId, "action_1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTO).isNotNull();
        assertThat(workflowNodeOutputDTO.sampleOutputTruncated()).isTrue();
        assertThat(workflowNodeOutputDTO.testOutputResponse()).isTrue();
        assertThat(workflowNodeOutputDTO.getSampleOutput()).isEqualTo(List.of(1, 2));
    }

    private String createWorkflow(String definition) {
        Workflow workflow = workflowService.create(definition, Format.JSON, Workflow.SourceType.JDBC);

        return workflow.getId();
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsExcludesBranchAggregateOutputForNestedTask() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "branch1", "type": "branch/v1", "parameters": {"cases": [{"key": "k1", "tasks": [{"name": "nested1", "type": "component/v1/action1", "parameters": {}}]}], "default": []}}
                    ]
                }
                """);

        assertDispatcherAggregateOutputExcludedForNestedTask(workflowId, "branch1", "branch", "branch1");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsExcludesConditionAggregateOutputForNestedTask() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "condition1", "type": "condition/v1", "parameters": {"caseTrue": [{"name": "nested1", "type": "component/v1/action1", "parameters": {}}], "caseFalse": []}}
                    ]
                }
                """);

        assertDispatcherAggregateOutputExcludedForNestedTask(workflowId, "condition1", "condition", "condition1");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsExcludesForkJoinAggregateOutputForNestedTask() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "forkJoin1", "type": "fork-join/v1", "parameters": {"branches": [[{"name": "nested1", "type": "component/v1/action1", "parameters": {}}]]}}
                    ]
                }
                """);

        assertDispatcherAggregateOutputExcludedForNestedTask(workflowId, "forkJoin1", "fork-join", "forkJoin1");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsExcludesGraphAggregateOutputForNestedTask() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "graph1", "type": "graph/v1", "parameters": {"nodes": [{"name": "nested1", "type": "component/v1/action1", "parameters": {}}]}}
                    ]
                }
                """);

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value"), null));

        assertDispatcherAggregateOutputExcludedForNestedTask(workflowId, "graph1", "graph", "graph1");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsIncludesGraphMembersThatLoopBackToTheNode() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "action1", "type": "component/v1/action1", "parameters": {}},
                        {"name": "graph1", "type": "graph/v1", "parameters": {
                            "startNode": "action2",
                            "nodes": [
                                {"name": "action2", "type": "component/v1/action2", "parameters": {}},
                                {"name": "action3", "type": "component/v1/action3", "parameters": {}}
                            ],
                            "transitions": [
                                {"from": "action2", "to": "action3"},
                                {"from": "action3", "to": "action2"}
                            ]
                        }}
                    ]
                }
                """);

        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value1"), null));
        stubStaticActionOutput("action2", new OutputResponse(null, Map.of("key", "value2"), null));
        stubStaticActionOutput("action3", new OutputResponse(null, Map.of("key", "value3"), null));

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("graph", 1))
            .thenReturn(mock(TaskDispatcherDefinition.class));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "graph1", "action3", "action2");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsIncludesAGraphMemberDeclaredLaterThatRunsFirst() {
        String workflowId = createWorkflow(graphDefinition("action3", """
            [{"from": "action3", "to": "action2"}]"""));

        stubGraphMemberOutputs();

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "graph1", "action3");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsExcludesAGraphMemberThatRunsAfterTheNode() {
        String workflowId = createWorkflow(graphDefinition("action3", """
            [{"from": "action3", "to": "action2"}]"""));

        stubGraphMemberOutputs();

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action3", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "graph1");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsIncludesEveryGraphMemberWhenATransitionTargetIsDynamic() {
        String workflowId = createWorkflow(graphDefinition("action2", """
            [{"from": "action2", "to": "=${action2.key}"}]"""));

        stubGraphMemberOutputs();

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "graph1", "action3", "action2");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsIncludesEveryMemberForTheGraphItself() {
        String workflowId = createWorkflow(graphDefinition("action3", """
            [{"from": "action3", "to": "action2"}]"""));

        stubGraphMemberOutputs();

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "graph1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("action1", "action2", "action3");
    }

    @Test
    void testGetPreviousWorkflowNodeSampleOutputsIncludesAGraphMemberDeclaredLaterThatRunsFirst() {
        String workflowId = createWorkflow(graphDefinition("action3", """
            [{"from": "action3", "to": "action2"}]"""));

        stubGraphMemberOutputs();

        Map<String, ?> sampleOutputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, "action2", ENVIRONMENT_ID);

        assertThat(sampleOutputs).containsOnlyKeys("action1", "action3");
    }

    @Test
    void testGetPreviousWorkflowNodeOutputsTerminatesForALoopGraphWithDynamicMembers() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "graph1", "type": "graph/v1", "parameters": {
                            "startNode": "action2",
                            "nodes": [
                                {"name": "action2", "type": "component/v1/action2", "parameters": {}},
                                {"name": "action3", "type": "component/v1/action3", "parameters": {}}
                            ],
                            "transitions": [
                                {"from": "action2", "to": "action3"},
                                {"from": "action3", "to": "action2"}
                            ]
                        }}
                    ]
                }
                """);

        stubDynamicAction("action2");
        stubDynamicAction("action3");

        when(actionDefinitionFacade.executeOutput(eq("component"), eq(1), any(), anyMap(), anyMap(), eq(workflowId)))
            .thenReturn(new OutputResponse(null, Map.of("key", "value"), null));
        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("graph", 1))
            .thenReturn(mock(TaskDispatcherDefinition.class));

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "action3", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly("graph1", "action2", "action3");
    }

    private static String graphDefinition(String startNode, String transitions) {
        return """
            {
                "tasks": [
                    {"name": "action1", "type": "component/v1/action1", "parameters": {}},
                    {"name": "graph1", "type": "graph/v1", "parameters": {
                        "startNode": "%s",
                        "nodes": [
                            {"name": "action2", "type": "component/v1/action2", "parameters": {}},
                            {"name": "action3", "type": "component/v1/action3", "parameters": {}}
                        ],
                        "transitions": %s
                    }}
                ]
            }
            """.formatted(startNode, transitions);
    }

    private void stubGraphMemberOutputs() {
        stubStaticActionOutput("action1", new OutputResponse(null, Map.of("key", "value1"), null));
        stubStaticActionOutput("action2", new OutputResponse(null, Map.of("key", "value2"), null));
        stubStaticActionOutput("action3", new OutputResponse(null, Map.of("key", "value3"), null));

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("graph", 1))
            .thenReturn(mock(TaskDispatcherDefinition.class));
    }

    private void assertDispatcherAggregateOutputExcludedForNestedTask(
        String workflowId, String dispatcherWorkflowNodeName, String dispatcherName,
        String... expectedWorkflowNodeNames) {

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition(dispatcherName, 1))
            .thenReturn(mock(TaskDispatcherDefinition.class));
        when(taskDispatcherDefinitionService.isDynamicOutputDefined(dispatcherName, 1)).thenReturn(true);

        OutputResponse variableOutputResponse = new OutputResponse(null, Map.of("item", "value"), null);

        when(taskDispatcherDefinitionService.executeVariableProperties(eq(dispatcherName), eq(1), any()))
            .thenReturn(variableOutputResponse);

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(
            workflowId, "nested1", ENVIRONMENT_ID);

        assertThat(workflowNodeOutputDTOs).extracting(WorkflowNodeOutputDTO::workflowNodeName)
            .containsExactly(expectedWorkflowNodeNames);

        WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputDTOs.getFirst();

        assertThat(workflowNodeOutputDTO.workflowNodeName()).isEqualTo(dispatcherWorkflowNodeName);
        assertThat(workflowNodeOutputDTO.variableOutputResponse()).isEqualTo(variableOutputResponse);
        assertThat(workflowNodeOutputDTO.outputResponse()).isNull();

        verify(taskDispatcherDefinitionService, never()).executeOutput(eq(dispatcherName), eq(1), any());
        verify(taskDispatcherDefinitionService, times(1)).executeVariableProperties(eq(dispatcherName), eq(1), any());
    }

    private static StringProperty requiredStringProperty(String name, String displayCondition) {
        ModifiableStringProperty modifiableStringProperty = ComponentDsl.string(name)
            .required(true);

        if (displayCondition != null) {
            modifiableStringProperty.displayCondition(displayCondition);
        }

        return new StringProperty(modifiableStringProperty);
    }

    private void saveTestOutput(
        String workflowId, String workflowNodeName, String type, Object sampleOutput, boolean sampleOutputTruncated) {

        BaseProperty outputSchema = sampleOutput instanceof List
            ? new ArrayProperty(ComponentDsl.array()) : new ObjectProperty(ComponentDsl.object());

        workflowNodeTestOutputService.save(
            workflowId, workflowNodeName, WorkflowNodeType.ofType(type),
            new OutputResponse(outputSchema, sampleOutput, null), sampleOutputTruncated, ENVIRONMENT_ID);
    }

    private ClusterElementDefinition stubClusterElementDefinitions() {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinitionService.getClusterElementType("aiAgent", 1, "tools"))
            .thenReturn(new ClusterElementType("TOOLS", "tools", "Tools", true, false));
        when(clusterElementDefinitionService.getClusterElementDefinition("hubspot", 1, "createContact"))
            .thenReturn(clusterElementDefinition);

        return clusterElementDefinition;
    }

    private void stubDataStorageGetValue(StringProperty stringProperty) {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinitionService.getActionDefinition("dataStorage", 1, "getValue")).thenReturn(actionDefinition);
        doReturn(List.of(stringProperty)).when(actionDefinition)
            .getProperties();
        when(actionDefinitionService.isDynamicOutputDefined("dataStorage", 1, "getValue")).thenReturn(true);
    }

    private void stubLoopDispatcher() {
        TaskDispatcherDefinition taskDispatcherDefinition = mock(TaskDispatcherDefinition.class);

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("loop", 1))
            .thenReturn(taskDispatcherDefinition);
        when(taskDispatcherDefinition.getOutputResponse()).thenReturn(mock(OutputResponse.class));
    }

    private void stubDispatcherWithDynamicOutput(String dispatcherName) {
        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition(dispatcherName, 1))
            .thenReturn(mock(TaskDispatcherDefinition.class));
        when(taskDispatcherDefinitionService.isDynamicOutputDefined(dispatcherName, 1)).thenReturn(true);
    }

    private OutputResponse stubDispatcherVariableOutput(String dispatcherName, String taskPropertyName) {
        OutputResponse variableOutputResponse = new OutputResponse(null, Map.of("item", "value", "index", 0), null);

        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition(dispatcherName, 1))
            .thenReturn(
                new TaskDispatcherDefinition(
                    TaskDispatcherDsl.taskDispatcher(dispatcherName)
                        .taskProperties(
                            TaskDispatcherDsl.array(taskPropertyName)
                                .items(TaskDispatcherDsl.task()))));
        when(taskDispatcherDefinitionService.isDynamicOutputDefined(dispatcherName, 1)).thenReturn(true);
        when(taskDispatcherDefinitionService.executeVariableProperties(eq(dispatcherName), eq(1), anyMap()))
            .thenReturn(variableOutputResponse);

        return variableOutputResponse;
    }

    private void stubDispatcherOutputOfLastTask(
        String workflowId, String dispatcherName, String lastTaskName, OutputResponse outputResponse) {

        when(taskDispatcherDefinitionService.executeOutput(eq(dispatcherName), eq(1), anyMap()))
            .thenAnswer(invocation -> {
                try {
                    workflowNodeOutputFacade.getWorkflowNodeOutput(workflowId, lastTaskName, ENVIRONMENT_ID);
                } catch (Exception exception) {
                    throw new ConfigurationException(
                        exception, Map.of(), TaskDispatcherDefinitionErrorType.EXECUTE_OUTPUT);
                }

                return outputResponse;
            });
    }

    private void stubDynamicAction(String actionName) {
        when(actionDefinitionService.getActionDefinition("component", 1, actionName))
            .thenReturn(mock(ActionDefinition.class));
        when(actionDefinitionService.isDynamicOutputDefined("component", 1, actionName)).thenReturn(true);
    }

    private void stubStaticActionOutput(String actionName, OutputResponse outputResponse) {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinitionService.getActionDefinition("component", 1, actionName)).thenReturn(actionDefinition);
        when(actionDefinition.getOutputResponse()).thenReturn(outputResponse);
    }

    private static String unfinishedFormulaWorkflow(
        String dispatcherName, String taskPropertyName, String taskPropertyValue) {

        String nestedTask = """
            {"name": "action1", "type": "component/v1/action1", "parameters": {"value": "=exists("}}""";

        return """
            {
                "tasks": [
                    {"name": "action0", "type": "component/v1/action0", "parameters": {}},
                    {"name": "dispatcher1", "type": "%s/v1", "parameters": {"%s": %s}},
                    {"name": "action2", "type": "component/v1/action2", "parameters": {}}
                ]
            }
            """.formatted(dispatcherName, taskPropertyName, taskPropertyValue.formatted(nestedTask));
    }

    private static String tasksDefinition(String... taskNames) {
        List<String> tasks = Arrays.stream(taskNames)
            .map(taskName -> """
                {"name": "%s", "type": "component/v1/%s", "parameters": {}}""".formatted(taskName, taskName))
            .toList();

        return """
            {
                "tasks": [%s]
            }
            """.formatted(String.join(", ", tasks));
    }
}
