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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.repository.jdbc.JdbcWorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.domain.FileEntryProperty;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.facade.CodeEditorScriptInputFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.trigger.TriggerOutput;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.config.PlatformConfigurationIntTestConfiguration;
import com.bytechef.platform.configuration.config.PlatformConfigurationIntTestConfigurationSharedMocks;
import com.bytechef.platform.configuration.domain.WorkflowNodeTestOutput;
import com.bytechef.platform.configuration.repository.WorkflowNodeTestOutputRepository;
import com.bytechef.platform.configuration.repository.WorkflowTestConfigurationRepository;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@PlatformConfigurationIntTestConfigurationSharedMocks
@SpringBootTest(classes = PlatformConfigurationIntTestConfiguration.class)
class WorkflowNodeTestOutputFacadeIntTest {

    private static final long ENVIRONMENT_ID = 0L;
    private static final int MAX_SAMPLE_ITEMS = 5;
    private static final String WEBHOOK_TRIGGER_NAME = "autoRespondWithHTTP200";

    @Autowired
    private ActionDefinitionFacade actionDefinitionFacade;

    @Autowired
    private ActionDefinitionService actionDefinitionService;

    @Autowired
    private ClusterElementDefinitionFacade clusterElementDefinitionFacade;

    @Autowired
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @Autowired
    private CodeEditorScriptInputFacade codeEditorScriptInputFacade;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private EditorTempFileStorage editorTempFileStorage;

    @Autowired
    private JdbcWorkflowRepository jdbcWorkflowRepository;

    @Autowired
    private JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;

    @Autowired
    private TriggerDefinitionFacade triggerDefinitionFacade;

    @Autowired
    private TriggerDefinitionService triggerDefinitionService;

    @Autowired
    private WebhookTriggerTestFacade webhookTriggerTestFacade;

    @Autowired
    private WorkflowNodeTestOutputFacade workflowNodeTestOutputFacade;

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

    @MockitoBean
    private WorkflowVariablesResolver workflowVariablesResolver;

    @AfterEach
    void afterEach() {
        workflowNodeTestOutputRepository.deleteAll();
        workflowTestConfigurationRepository.deleteAll();
        jdbcWorkflowRepository.deleteAll();
    }

    @Test
    void testSaveWorkflowNodeTestOutputKeepsOutputFunctionSchemaWhenActionReturnsNoRows() {
        Workflow workflow = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "manual/v1/manual", "parameters": {}}
                    ],
                    "tasks": [
                        {"name": "postgresql_1", "type": "postgresql/v1/query", "parameters": {"query": "SELECT 1"}}
                    ]
                }
                """);

        when(triggerDefinitionService.getTriggerDefinition("manual", 1, "manual"))
            .thenReturn(mock(TriggerDefinition.class));
        when(actionDefinitionFacade.executePerform(
            eq("postgresql"), eq(1), eq("query"), isNull(), isNull(), isNull(), isNull(), eq(workflow.getId()),
            anyMap(),
            anyMap(),
            any(), eq(ENVIRONMENT_ID), isNull(), eq(true), anyMap(), isNull(), isNull()))
                .thenReturn(List.of());
        when(actionDefinitionFacade.executeOutput(
            eq("postgresql"), eq(1), eq("query"), anyMap(), anyMap(), eq(workflow.getId())))
                .thenReturn(new OutputResponse(new ArrayProperty(ComponentDsl.array("rows")), List.of()));

        workflowNodeTestOutputFacade.saveWorkflowNodeTestOutput(workflow.getId(), "postgresql_1", ENVIRONMENT_ID);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "postgresql_1");

        OutputResponse outputResponse = workflowNodeTestOutput.getOutput(Property.class);

        assertThat(outputResponse.outputSchema()).isInstanceOf(ArrayProperty.class);
        assertThat(outputResponse.outputSchema()
            .getName()).isEqualTo("rows");
        assertThat(outputResponse.sampleOutput()).isEqualTo(List.of());
    }

    @Test
    void testSaveWorkflowNodeSampleFileStoresFileAsFileEntrySampleOutput() {
        Workflow workflow = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "manual/v1/manual", "parameters": {}}
                    ],
                    "tasks": [
                        {"name": "awsS3_1", "type": "awsS3/v1/getObject", "parameters": {}}
                    ]
                }
                """);

        InputStream inputStream = new ByteArrayInputStream("a,b\n1,2".getBytes(StandardCharsets.UTF_8));

        when(editorTempFileStorage.storeFileContent("sample.csv", inputStream))
            .thenReturn(new FileEntry("sample.csv", "csv", "text/csv", "file:/editor/temp/sample.csv"));

        workflowNodeTestOutputFacade.saveWorkflowNodeSampleFile(
            workflow.getId(), "awsS3_1", "sample.csv", inputStream, ENVIRONMENT_ID);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "awsS3_1");

        OutputResponse outputResponse = workflowNodeTestOutput.getOutput(Property.class);

        assertThat(outputResponse.outputSchema()).isInstanceOf(FileEntryProperty.class);
        assertThat(outputResponse.sampleOutput()).isEqualTo(
            Map.of(
                "extension", "csv", "mimeType", "text/csv", "name", "sample.csv", "url",
                "file:/editor/temp/sample.csv"));
        assertThat(workflowNodeTestOutput.isSampleOutputTruncated()).isFalse();
    }

    @Test
    void testSaveWorkflowNodeTestOutputExecutesTriggerNamedInWorkflowExecutionId() {
        Workflow workflow = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "manual/v1/manual", "parameters": {}},
                        {"name": "trigger_2", "type": "webhook/v1/autoRespondWithHTTP200", "parameters": {}}
                    ],
                    "tasks": []
                }
                """);

        String workflowUuid = "workflow-uuid-" + workflow.getId();
        JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);
        TriggerDefinition webhookTriggerDefinition = mock(TriggerDefinition.class);
        WebhookRequest webhookRequest = mock(WebhookRequest.class);

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getLastWorkflowId(workflowUuid)).thenReturn(workflow.getId());
        when(jobPrincipalAccessor.getWorkflowUuid(workflow.getId())).thenReturn(workflowUuid);
        when(webhookTriggerDefinition.getType()).thenReturn(TriggerType.STATIC_WEBHOOK);
        when(triggerDefinitionService.getTriggerDefinition("webhook", 1, "autoRespondWithHTTP200"))
            .thenReturn(webhookTriggerDefinition);
        when(triggerDefinitionService.getWebhookTriggerFlags("webhook", 1, "autoRespondWithHTTP200"))
            .thenReturn(new WebhookTriggerFlags(false, false, false, false, false));
        when(triggerDefinitionFacade.executeTrigger(
            eq("webhook"), eq(1), eq("autoRespondWithHTTP200"), isNull(), eq(workflowUuid), isNull(), anyMap(),
            any(), eq(webhookRequest), isNull(), eq(ENVIRONMENT_ID), eq(PlatformType.AUTOMATION), eq(true)))
                .thenReturn(new TriggerOutput(Map.of("body", "ok"), null, false));

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, -1, workflowUuid, "trigger_2");

        webhookTriggerTestFacade.enableTrigger(workflow.getId(), "trigger_2", ENVIRONMENT_ID, PlatformType.AUTOMATION);

        assertThat(webhookTriggerTestFacade.isWorkflowEnabled(workflowExecutionId)).isTrue();

        workflowNodeTestOutputFacade.saveWorkflowNodeTestOutput(workflowExecutionId, ENVIRONMENT_ID, webhookRequest);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "trigger_2");

        assertThat(workflowNodeTestOutput.getSampleOutput()).isEqualTo(Map.of("body", "ok"));
        assertThat(workflowNodeTestOutputService.fetchWorkflowTestNodeOutput(
            workflow.getId(), "trigger_1", ENVIRONMENT_ID)).isEmpty();
        assertThat(webhookTriggerTestFacade.isWorkflowEnabled(workflowExecutionId)).isFalse();
    }

    @Test
    void testSaveWorkflowNodeTestOutputKeepsWaitingWhenTheWebhookCarriesNoEvent() {
        Workflow workflow = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "manual/v1/manual", "parameters": {}},
                        {"name": "trigger_2", "type": "webhook/v1/autoRespondWithHTTP200", "parameters": {}}
                    ],
                    "tasks": []
                }
                """);

        String workflowUuid = "workflow-uuid-" + workflow.getId();
        JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);
        TriggerDefinition webhookTriggerDefinition = mock(TriggerDefinition.class);
        WebhookRequest webhookRequest = mock(WebhookRequest.class);

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getLastWorkflowId(workflowUuid)).thenReturn(workflow.getId());
        when(jobPrincipalAccessor.getWorkflowUuid(workflow.getId())).thenReturn(workflowUuid);
        when(webhookTriggerDefinition.getType()).thenReturn(TriggerType.STATIC_WEBHOOK);
        when(triggerDefinitionService.getTriggerDefinition("webhook", 1, "autoRespondWithHTTP200"))
            .thenReturn(webhookTriggerDefinition);
        when(triggerDefinitionService.getWebhookTriggerFlags("webhook", 1, "autoRespondWithHTTP200"))
            .thenReturn(new WebhookTriggerFlags(false, false, false, false, false));
        when(triggerDefinitionFacade.executeTrigger(
            eq("webhook"), eq(1), eq("autoRespondWithHTTP200"), isNull(), eq(workflowUuid), isNull(), anyMap(),
            any(), eq(webhookRequest), isNull(), eq(ENVIRONMENT_ID), eq(PlatformType.AUTOMATION), eq(true)))
                .thenReturn(new TriggerOutput(List.of(), null, false));

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, -1, workflowUuid, "trigger_2");

        webhookTriggerTestFacade.enableTrigger(workflow.getId(), "trigger_2", ENVIRONMENT_ID, PlatformType.AUTOMATION);

        assertThat(webhookTriggerTestFacade.isWorkflowEnabled(workflowExecutionId)).isTrue();

        workflowNodeTestOutputFacade.saveWorkflowNodeTestOutput(workflowExecutionId, ENVIRONMENT_ID, webhookRequest);

        assertThat(workflowNodeTestOutputService.fetchWorkflowTestNodeOutput(
            workflow.getId(), "trigger_2", ENVIRONMENT_ID)).isEmpty();
        assertThat(webhookTriggerTestFacade.isWorkflowEnabled(workflowExecutionId)).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSaveClusterElementTestOutputResolvesVariablesInTheElementAndItsSource() {
        Workflow workflow = createClusterElementVariablesWorkflow();

        when(clusterElementDefinitionService.getClusterElementType("dataStream", 1, "PROCESSOR"))
            .thenReturn(new ClusterElementType("PROCESSOR", "processor", "Processor"));
        when(codeEditorScriptInputFacade.getScriptInputParameters(
            anyString(), anyInt(), anyString(), anyInt(), anyString(), any(), any()))
                .thenReturn(Map.of("row", "value"));

        workflowNodeTestOutputFacade.saveClusterElementTestOutput(
            workflow.getId(), "dataStream_1", "PROCESSOR", "script_1", ENVIRONMENT_ID);

        ArgumentCaptor<Map<String, Object>> inputParametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<String, Object>> sourceInputParametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(actionDefinitionFacade).executePerform(
            eq("script"), eq(1), eq("javascript"), any(), any(), any(), any(), any(),
            inputParametersArgumentCaptor.capture(), anyMap(), anyMap(), any(), any(), anyBoolean(), any(), any(),
            any());
        verify(codeEditorScriptInputFacade).getScriptInputParameters(
            eq("dataStream"), eq(1), eq("postgresql"), eq(1), eq("read"), sourceInputParametersArgumentCaptor.capture(),
            any());

        assertThat(inputParametersArgumentCaptor.getValue()).containsEntry("region", "eu-west-1");
        assertThat(sourceInputParametersArgumentCaptor.getValue()).containsEntry("schema", "sales");
    }

    @Test
    void testSaveWorkflowNodeTestOutputResolvesVariablesInTheClusterElements() {
        Workflow workflow = createClusterElementVariablesWorkflow();

        workflowNodeTestOutputFacade.saveWorkflowNodeTestOutput(workflow.getId(), "dataStream_1", ENVIRONMENT_ID);

        assertClusterElementVariablesResolved();
    }

    @Test
    void testSaveWorkflowNodeTestOutputWithInputParametersResolvesVariablesInTheClusterElements() {
        Workflow workflow = createClusterElementVariablesWorkflow();

        workflowNodeTestOutputFacade.saveWorkflowNodeTestOutput(
            workflow.getId(), "dataStream_1", Map.of("key", "value"), ENVIRONMENT_ID);

        assertClusterElementVariablesResolved();
    }

    @Test
    void testSaveClusterElementTestOutputPassesTheSourceConnectionIdOfTheRootTaskToTheScriptInputFacade() {
        Workflow workflow = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "dataStream_1",
                            "type": "dataStream/v1",
                            "parameters": {},
                            "clusterElements": {
                                "source": {"name": "postgresql_1", "type": "postgresql/v1/read", "parameters": {}},
                                "processor": {"name": "script_1", "type": "script/v1/javascript", "parameters": {}}
                            }
                        }
                    ]
                }
                """);

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflow.getId(), "dataStream_1", "script_1", 10L, false, ENVIRONMENT_ID);
        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflow.getId(), "dataStream_1", "postgresql_1", 20L, false, ENVIRONMENT_ID);

        Connection connection = mock(Connection.class);

        when(clusterElementDefinitionService.getClusterElementType("dataStream", 1, "PROCESSOR"))
            .thenReturn(new ClusterElementType("PROCESSOR", "processor", "Processor"));
        when(connectionService.getConnection(20L)).thenReturn(connection);
        when(connection.getId()).thenReturn(20L);
        when(codeEditorScriptInputFacade.getScriptInputParameters(
            anyString(), anyInt(), anyString(), anyInt(), anyString(), any(), any()))
                .thenReturn(Map.of("row", "value"));
        when(actionDefinitionFacade.executePerform(
            eq("script"), eq(1), eq("javascript"), any(), any(), any(), any(), any(), anyMap(), anyMap(), anyMap(),
            any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(Map.of("result", "ok"));

        workflowNodeTestOutputFacade.saveClusterElementTestOutput(
            workflow.getId(), "dataStream_1", "PROCESSOR", "script_1", ENVIRONMENT_ID);

        verify(codeEditorScriptInputFacade).getScriptInputParameters(
            eq("dataStream"), eq(1), eq("postgresql"), eq(1), eq("read"), any(), eq(20L));

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "script_1");

        assertThat(workflowNodeTestOutput.getSampleOutput()).isEqualTo(Map.of("result", "ok"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSaveWorkflowNodeSampleOutputTruncatesLargeLists() {
        Workflow workflow = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "oracle_1", "type": "oracle/v1/query", "parameters": {}}
                    ]
                }
                """);

        List<Map<String, Object>> rows = IntStream.range(0, 8)
            .mapToObj(index -> Map.<String, Object>of("id", index, "tags", List.of(IntStream.range(0, 8)
                .boxed()
                .toArray())))
            .toList();

        workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutput(
            workflow.getId(), "oracle_1", Map.of("rows", rows), ENVIRONMENT_ID);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "oracle_1");

        assertThat(workflowNodeTestOutput.isSampleOutputTruncated()).isTrue();

        Map<String, Object> sampleOutput = (Map<String, Object>) workflowNodeTestOutput.getSampleOutput();

        List<Map<String, Object>> sampleRows = (List<Map<String, Object>>) sampleOutput.get("rows");

        assertThat(sampleRows).hasSize(MAX_SAMPLE_ITEMS);
        assertThat((List<Object>) sampleRows.getFirst()
            .get("tags")).hasSize(MAX_SAMPLE_ITEMS);
        assertThat(sampleRows.getLast()).containsEntry("id", MAX_SAMPLE_ITEMS - 1);
    }

    @Test
    void testSaveWorkflowNodeSampleOutputKeepsSmallOutput() {
        Workflow workflow = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "oracle_1", "type": "oracle/v1/query", "parameters": {}}
                    ]
                }
                """);

        List<Map<String, Object>> rows = List.of(Map.of("id", 1), Map.of("id", 2));

        workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutput(workflow.getId(), "oracle_1", rows, ENVIRONMENT_ID);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "oracle_1");

        assertThat(workflowNodeTestOutput.isSampleOutputTruncated()).isFalse();
        assertThat(workflowNodeTestOutput.getSampleOutput()).isEqualTo(rows);
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedSaves() {
        Workflow workflow = createWebhookWorkflow();

        stubTriggerDefinition(WEBHOOK_TRIGGER_NAME, false, false);

        Map<String, Object> sampleOutput = Map.of("body", Map.of("name", "Ann"));

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "trigger_1", sampleOutput, ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.SAVED);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "trigger_1");

        assertThat(workflowNodeTestOutput.getSampleOutput()).isEqualTo(sampleOutput);
        assertThat(workflowNodeTestOutput.getTypeName()).isEqualTo("webhook");
        assertThat(workflowNodeTestOutput.getTypeOperationName()).isEqualTo(WEBHOOK_TRIGGER_NAME);
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedReplacesExistingOutput() {
        Workflow workflow = createWebhookWorkflow();

        stubTriggerDefinition(WEBHOOK_TRIGGER_NAME, false, false);

        Map<String, Object> existingSampleOutput = Map.of("body", Map.of("email", "ann@example.com"));

        workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutput(
            workflow.getId(), "trigger_1", existingSampleOutput, ENVIRONMENT_ID);

        Map<String, Object> sampleOutput = Map.of("body", Map.of("name", "Ann"));

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "trigger_1", sampleOutput, ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.REPLACED_EXISTING_OUTPUT);
        assertThat(getTestOutput(workflow.getId(), "trigger_1").getSampleOutput()).isEqualTo(sampleOutput);
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedReplacesOutputOfAnotherType() {
        Workflow workflow = createWebhookWorkflow();

        stubTriggerDefinition(WEBHOOK_TRIGGER_NAME, false, false);

        workflowNodeTestOutputService.save(
            workflow.getId(), "trigger_1", WorkflowNodeType.ofType("schedule/v1/everyDay"),
            new OutputResponse(new ArrayProperty(ComponentDsl.array("rows")), List.of()), false, ENVIRONMENT_ID);

        Map<String, Object> sampleOutput = Map.of("body", Map.of("name", "Ann"));

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "trigger_1", sampleOutput, ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.REPLACED_EXISTING_OUTPUT);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "trigger_1");

        assertThat(workflowNodeTestOutput.getTypeName()).isEqualTo("webhook");
        assertThat(workflowNodeTestOutput.getSampleOutput()).isEqualTo(sampleOutput);
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedKeepsTheDefinitionOutputSchema() {
        Workflow workflow = createOracleWorkflow();

        stubActionDefinitionWithOutputSchema("oracle", "query", createRowsOutputSchema());

        List<Map<String, Object>> sampleOutput = List.of(Map.of("id", 1, "name", "Ann"));

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "oracle_1", sampleOutput, ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.SAVED);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "oracle_1");

        assertThat(workflowNodeTestOutput.getSampleOutput()).isEqualTo(sampleOutput);
        assertThat(workflowNodeTestOutput.getOutputSchema(Property.class)).isEqualTo(createRowsOutputSchema());
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedRefusesSampleThatDoesNotMatchTheOutputSchema() {
        Workflow workflow = createOracleWorkflow();

        stubActionDefinitionWithOutputSchema("oracle", "query", createRowsOutputSchema());

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "oracle_1", List.of(Map.of("name", 5, "email", "ann@example.com")), ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.SAMPLE_DOES_NOT_MATCH_OUTPUT_SCHEMA);
        assertThat(sampleOutputSaveResult.mismatches()).containsExactlyInAnyOrder(
            "field '[0].name' must be a string, not a number", "required field '[0].id' is missing",
            "field '[0].email' is not in the output schema");
        assertThat(workflowNodeTestOutputRepository.findByWorkflowIdAndWorkflowNodeNameAndEnvironmentId(
            workflow.getId(), "oracle_1", ENVIRONMENT_ID)).isEmpty();
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedRefusesOutputFunction() {
        Workflow workflow = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "googleSheets_1", "type": "googleSheets/v1/getRow", "parameters": {}}
                    ]
                }
                """);

        stubActionDefinition("googleSheets", "getRow", false, true);

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "googleSheets_1", Map.of("name", "Ann"), ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.OUTPUT_FUNCTION_DEFINED);
        assertThat(workflowNodeTestOutputService.fetchWorkflowTestNodeOutput(
            workflow.getId(), "googleSheets_1", ENVIRONMENT_ID)).isEmpty();

        verify(actionDefinitionFacade, never()).executeOutput(
            anyString(), anyInt(), anyString(), anyMap(), anyMap(), any());
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedRefusesTaskDispatcher() {
        Workflow workflow = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "loop_1", "type": "loop/v1", "parameters": {"items": [], "iteratee": []}}
                    ]
                }
                """);

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "loop_1", Map.of("item", 1), ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.UNSUPPORTED_NODE);
        assertThat(workflowNodeTestOutputService.fetchWorkflowTestNodeOutput(
            workflow.getId(), "loop_1", ENVIRONMENT_ID)).isEmpty();
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedAcceptsNestedTask() {
        Workflow workflow = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "loop_1",
                            "type": "loop/v1",
                            "parameters": {
                                "items": [1, 2],
                                "iteratee": [
                                    {"name": "script_1", "type": "script/v1/javascript", "parameters": {}}
                                ]
                            }
                        }
                    ]
                }
                """);

        stubActionDefinition("script", "javascript", false, false);

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "script_1", List.of(Map.of("total", 3)), ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.SAVED);
        assertThat(getTestOutput(workflow.getId(), "script_1").getSampleOutput())
            .isEqualTo(List.of(Map.of("total", 3)));
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedRefusesActionWithoutOutput() {
        Workflow workflow = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "slack_1", "type": "slack/v1/sendMessage", "parameters": {}}
                    ]
                }
                """);

        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinition.isOutputDefined()).thenReturn(false);
        when(actionDefinitionService.getActionDefinition("slack", 1, "sendMessage")).thenReturn(actionDefinition);

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "slack_1", Map.of("ok", true), ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.OUTPUT_NOT_DEFINED);
        assertThat(workflowNodeTestOutputRepository.findByWorkflowIdAndWorkflowNodeNameAndEnvironmentId(
            workflow.getId(), "slack_1", ENVIRONMENT_ID)).isEmpty();
    }

    @Test
    void testSaveWorkflowNodeSampleOutputIfSupportedReportsUnknownNode() {
        Workflow workflow = createWebhookWorkflow();

        WorkflowNodeTestOutputFacade.SampleOutputSaveResult sampleOutputSaveResult =
            workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
                workflow.getId(), "model_1", Map.of("text", "hi"), ENVIRONMENT_ID);

        assertThat(sampleOutputSaveResult.status())
            .isEqualTo(WorkflowNodeTestOutputFacade.SampleOutputSaveStatus.NODE_NOT_FOUND);
    }

    private Workflow createOracleWorkflow() {
        return createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "oracle_1", "type": "oracle/v1/query", "parameters": {}}
                    ]
                }
                """);
    }

    private static ArrayProperty createRowsOutputSchema() {
        return new ArrayProperty(
            ComponentDsl.array("rows")
                .items(
                    ComponentDsl.object()
                        .properties(ComponentDsl.integer("id")
                            .required(true), ComponentDsl.string("name"))));
    }

    private void stubActionDefinitionWithOutputSchema(
        String componentName, String actionName, Property outputSchema) {

        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinition.isOutputDefined()).thenReturn(true);
        when(actionDefinition.isOutputSchemaDefined()).thenReturn(true);
        when(actionDefinition.getOutputResponse()).thenReturn(new OutputResponse(outputSchema, null));
        when(actionDefinitionService.getActionDefinition(componentName, 1, actionName)).thenReturn(actionDefinition);
    }

    private Workflow createWebhookWorkflow() {
        return createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "webhook/v1/autoRespondWithHTTP200", "parameters": {}}
                    ],
                    "tasks": []
                }
                """);
    }

    private void stubActionDefinition(
        String componentName, String actionName, boolean outputSchemaDefined, boolean outputFunctionDefined) {

        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinition.isOutputDefined()).thenReturn(true);
        when(actionDefinition.isOutputSchemaDefined()).thenReturn(outputSchemaDefined);
        when(actionDefinition.isOutputFunctionDefined()).thenReturn(outputFunctionDefined);
        when(actionDefinitionService.getActionDefinition(componentName, 1, actionName)).thenReturn(actionDefinition);
    }

    private void stubTriggerDefinition(
        String triggerName, boolean outputSchemaDefined, boolean outputFunctionDefined) {

        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(triggerDefinition.isOutputDefined()).thenReturn(true);
        when(triggerDefinition.isOutputSchemaDefined()).thenReturn(outputSchemaDefined);
        when(triggerDefinition.isOutputFunctionDefined()).thenReturn(outputFunctionDefined);
        when(triggerDefinitionService.getTriggerDefinition("webhook", 1, triggerName)).thenReturn(triggerDefinition);
    }

    @Test
    void testSaveClusterElementTestOutputExecutesToolByConnectionIdInEditorEnvironment() {
        Workflow workflow = createWorkflow(
            """
                {
                    "triggers": [
                        {"name": "trigger_1", "type": "manual/v1/manual", "parameters": {}}
                    ],
                    "tasks": [
                        {
                            "name": "aiAgent_1",
                            "type": "aiAgent/v1/chat",
                            "parameters": {},
                            "clusterElements": {
                                "tools": [
                                    {"name": "googleMail_1", "type": "googleMail/v1/getEmail", "parameters": {"id": "m1"}}
                                ]
                            }
                        }
                    ]
                }
                """);

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            workflow.getId(), "aiAgent_1", "googleMail_1", 21L, false, ENVIRONMENT_ID);

        when(triggerDefinitionService.getTriggerDefinition("manual", 1, "manual"))
            .thenReturn(mock(TriggerDefinition.class));
        when(clusterElementDefinitionService.getClusterElementType("aiAgent", 1, "tools"))
            .thenReturn(new ClusterElementType("tools", "tools", "Tools", true, false));
        when(clusterElementDefinitionFacade.executeTool(
            eq("googleMail"), eq(1), eq("getEmail"), anyMap(), eq(21L), eq(ENVIRONMENT_ID), isNull(), eq(true)))
                .thenReturn(Map.of("id", "m1"));

        workflowNodeTestOutputFacade.saveClusterElementTestOutput(
            workflow.getId(), "aiAgent_1", "tools", "googleMail_1", ENVIRONMENT_ID);

        WorkflowNodeTestOutput workflowNodeTestOutput = getTestOutput(workflow.getId(), "googleMail_1");

        assertThat(workflowNodeTestOutput.getSampleOutput()).isEqualTo(Map.of("id", "m1"));

        verifyNoInteractions(connectionService);
    }

    @SuppressWarnings("unchecked")
    private void assertClusterElementVariablesResolved() {
        ArgumentCaptor<Map<String, ?>> extensionsArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(actionDefinitionFacade).executePerform(
            eq("dataStream"), eq(1), eq("sync"), any(), any(), any(), any(), any(), anyMap(), anyMap(),
            extensionsArgumentCaptor.capture(), any(), any(), anyBoolean(), any(), any(), any());

        assertThat(String.valueOf(extensionsArgumentCaptor.getValue()))
            .contains("schema=sales", "region=eu-west-1")
            .doesNotContain("vars.");
    }

    private Workflow createClusterElementVariablesWorkflow() {
        Workflow workflow = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "dataStream_1",
                            "type": "dataStream/v1/sync",
                            "parameters": {},
                            "clusterElements": {
                                "source": {
                                    "name": "postgresql_1",
                                    "type": "postgresql/v1/read",
                                    "parameters": {"schema": "${vars.SCHEMA}"}
                                },
                                "processor": {
                                    "name": "script_1",
                                    "type": "script/v1/javascript",
                                    "parameters": {"region": "${vars.REGION}"}
                                }
                            }
                        }
                    ]
                }
                """);

        when(workflowVariablesResolver.resolveForWorkflow(workflow.getId(), ENVIRONMENT_ID))
            .thenReturn(Map.of("REGION", "eu-west-1", "SCHEMA", "sales"));

        return workflow;
    }

    private Workflow createWorkflow(String definition) {
        return workflowService.create(definition, Format.JSON, Workflow.SourceType.JDBC);
    }

    private WorkflowNodeTestOutput getTestOutput(String workflowId, String workflowNodeName) {
        return workflowNodeTestOutputRepository
            .findByWorkflowIdAndWorkflowNodeNameAndEnvironmentId(workflowId, workflowNodeName, ENVIRONMENT_ID)
            .orElseThrow();
    }
}
