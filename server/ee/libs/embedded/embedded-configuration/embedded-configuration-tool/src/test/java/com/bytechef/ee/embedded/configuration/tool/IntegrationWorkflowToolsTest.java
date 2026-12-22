/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.configuration.tool.PersistedWorkflowChecker;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationType;
import com.bytechef.automation.configuration.tool.model.WorkflowView;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.model.CreatedIntegrationWorkflowInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowSaveInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowSummaryInfo;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.SetParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.WorkflowEditResult;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveStatus;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class IntegrationWorkflowToolsTest {

    private static final String DEFINITION = """
        {"label": "My Flow", "triggers": [], "tasks": []}""";

    private static final String WORKFLOW_DTO_DEFINITION = """
        {"label": "My Flow", "tasks": []}""";

    private static final String NODES_DEFINITION = """
        {"label": "My Flow", "tasks": [{"name": "slack_1", "type": "slack/v1/send"},
            {"name": "gmail_1", "type": "gmail/v1/send"}]}""";

    private static final String EDITED = """
        {"label": "My Flow", "tasks": [{"name": "slack_1", "type": "slack/v1/send", "parameters": {"text": "Hi"}},
            {"name": "gmail_1", "type": "gmail/v1/send"}]}""";

    private static final List<WorkflowOperationInput> OPERATIONS = List.of(
        new WorkflowOperationInput(
            WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), null, null, null, null, null));

    @Mock
    private IntegrationWorkflowFacade integrationWorkflowFacade;

    @Mock
    private PersistedWorkflowChecker persistedWorkflowChecker;

    @Mock
    private ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider;

    @Mock
    private WorkflowEditFacade workflowEditFacade;

    @Mock
    private ObjectProvider<WorkflowEditFacade> workflowEditFacadeProvider;

    @Mock
    private WorkflowValidatorFacade workflowValidatorFacade;

    @BeforeEach
    void beforeEach() {
        EnvironmentContext.set(Environment.DEVELOPMENT);
    }

    @AfterEach
    void afterEach() {
        EnvironmentContext.clear();
    }

    @Test
    void testGetWorkflow() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenReturn(buildDto("wf-1", 55L, 2, 3));

        IntegrationWorkflowInfo result = createTools().getWorkflow("wf-1", null, null);

        assertThat(result.workflowId()).isEqualTo("wf-1");
        assertThat(result.integrationWorkflowId()).isEqualTo(55L);
        assertThat(result.name()).isEqualTo("My Flow");
        assertThat(result.version()).isEqualTo(3);
    }

    @Test
    void testGetWorkflowThrowsOnFailure() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenThrow(new RuntimeException("boom"));

        assertThatThrownBy(() -> createTools().getWorkflow("wf-1", null, null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Failed to get workflow: RuntimeException");
    }

    @Test
    void testListWorkflows() {
        when(integrationWorkflowFacade.getIntegrationWorkflows(7L))
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 1), buildDto("wf-2", 2L, 1, 1)));

        List<IntegrationWorkflowSummaryInfo> result = createTools().listWorkflows(7L);

        assertThat(result).hasSize(2);
        assertThat(result.get(0)
            .workflowId()).isEqualTo("wf-1");
    }

    @Test
    void testListAndSearchWorkflowsLeaveOutTheDefinitions() {
        when(integrationWorkflowFacade.getIntegrationWorkflows(7L))
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 4)));

        IntegrationWorkflowTools integrationWorkflowTools = createTools();

        List<IntegrationWorkflowSummaryInfo> listed = integrationWorkflowTools.listWorkflows(7L);
        List<IntegrationWorkflowSummaryInfo> found = integrationWorkflowTools.searchWorkflows("flow", 7L);

        assertThat(JsonUtils.write(listed)).contains("\"workflow_id\":\"wf-1\"", "\"version\":4")
            .doesNotContain("definition", "trigger");
        assertThat(found).isEqualTo(listed);
    }

    @Test
    void testSearchWorkflowsScopedToIntegration() {
        when(integrationWorkflowFacade.getIntegrationWorkflows(7L))
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 1)));

        List<IntegrationWorkflowSummaryInfo> result = createTools().searchWorkflows("flow", 7L);

        assertThat(result).hasSize(1);

        verify(integrationWorkflowFacade, never()).getIntegrationWorkflows();
    }

    @Test
    void testSearchWorkflowsAcrossTenantWhenNoIntegrationId() {
        when(integrationWorkflowFacade.getIntegrationWorkflows())
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 1), buildDto("wf-2", 2L, 1, 1)));

        List<IntegrationWorkflowSummaryInfo> result = createTools().searchWorkflows("my flow", null);

        assertThat(result).hasSize(2);
    }

    @Test
    void testSearchWorkflowsFiltersByQuery() {
        when(integrationWorkflowFacade.getIntegrationWorkflows())
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 1)));

        List<IntegrationWorkflowSummaryInfo> result = createTools().searchWorkflows("nomatch", null);

        assertThat(result).isEmpty();
    }

    @Test
    void testCreateIntegrationWorkflow() {
        when(integrationWorkflowFacade.addWorkflow(7L, DEFINITION)).thenReturn(55L);
        when(integrationWorkflowFacade.getIntegrationWorkflow(55L)).thenReturn(buildDto("wf-1", 55L, 2, 1));

        CreatedIntegrationWorkflowInfo result = createTools().createIntegrationWorkflow(7L, DEFINITION);

        assertThat(result.integrationWorkflowId()).isEqualTo(55L);
        assertThat(result.integrationId()).isEqualTo(7L);
        assertThat(result.integrationVersion()).isEqualTo(2);
        assertThat(result.workflowId()).isEqualTo("wf-1");
    }

    @Test
    void testCreateIntegrationWorkflowReturnsTheWarnings() {
        when(integrationWorkflowFacade.addWorkflow(7L, DEFINITION)).thenReturn(55L);
        when(integrationWorkflowFacade.getIntegrationWorkflow(55L)).thenReturn(buildDto("wf-1", 55L, 2, 1));
        when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), isNull(), anyLong())).thenReturn(
            new WorkflowValidatorFacade.WorkflowValidationResult(
                List.of(), List.of("[slack_1] Property 'webhook_1.body' might not exist")));

        CreatedIntegrationWorkflowInfo result =
            createTools(workflowValidatorFacade).createIntegrationWorkflow(7L, DEFINITION);

        assertThat(result.warnings()).containsExactly("[slack_1] Property 'webhook_1.body' might not exist");
    }

    @Test
    void testCreateIntegrationWorkflowThrowsOnFailure() {
        when(integrationWorkflowFacade.addWorkflow(7L, DEFINITION)).thenThrow(new RuntimeException("boom"));

        assertThatThrownBy(() -> createTools().createIntegrationWorkflow(7L, DEFINITION))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Failed to create integration workflow");
    }

    @Test
    void testDeleteWorkflow() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 1));

        String result = createTools().deleteWorkflow("wf-1");

        verify(integrationWorkflowFacade).deleteWorkflow("wf-1");
        assertThat(result).contains("My Flow", "wf-1");
    }

    @Test
    void testUpdateWorkflow() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 3));
        when(integrationWorkflowFacade.updateWorkflow("wf-1", DEFINITION, 3))
            .thenReturn(buildDto("wf-1", 55L, 1, 4));

        IntegrationWorkflowSaveInfo result = createTools().updateWorkflow("wf-1", DEFINITION, 3, null);

        verify(integrationWorkflowFacade).updateWorkflow("wf-1", DEFINITION, 3);
        assertThat(result.version()).isEqualTo(4);
    }

    @Test
    void testUpdateWorkflowSavesNothingWhenTheDefinitionHasErrors() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 3));
        when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), eq("wf-1"), anyLong())).thenReturn(
            new WorkflowValidatorFacade.WorkflowValidationResult(
                List.of("[slack_1] Field 'channel' is required"), List.of()));

        assertThatThrownBy(() -> createTools(workflowValidatorFacade).updateWorkflow("wf-1", DEFINITION, 3, null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Nothing was saved")
            .hasMessageContaining("[slack_1] Field 'channel' is required");

        verify(integrationWorkflowFacade, never()).updateWorkflow("wf-1", DEFINITION, 3);
    }

    @Test
    void testCreateIntegrationWorkflowSavesNothingWhenTheDefinitionHasErrors() {
        when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), isNull(), anyLong())).thenReturn(
            new WorkflowValidatorFacade.WorkflowValidationResult(
                List.of("[slack_1] Field 'channel' is required"), List.of()));

        assertThatThrownBy(() -> createTools(workflowValidatorFacade).createIntegrationWorkflow(7L, DEFINITION))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Nothing was saved");

        verify(integrationWorkflowFacade, never()).addWorkflow(7L, DEFINITION);
    }

    @Test
    void testUpdateWorkflowRefusesOperationsWithoutTheEditFacade() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 3));

        List<WorkflowOperationInput> operations = List.of(
            new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, "slack_1", null, null, null, null, null,
                null));

        assertThatThrownBy(() -> createTools().updateWorkflow("wf-1", null, 3, operations))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Operations are not available here; send the whole definition");
    }

    @Test
    void testUpdateWorkflowRejectsStaleVersion() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 5));

        assertThatThrownBy(() -> createTools().updateWorkflow("wf-1", DEFINITION, 3, null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("was modified after version 3 was read")
            .hasMessageContaining("getWorkflow");

        verify(integrationWorkflowFacade, never()).updateWorkflow("wf-1", DEFINITION, 3);
        verify(integrationWorkflowFacade, never()).updateWorkflow("wf-1", DEFINITION, 5);
    }

    @Test
    void testUpdateWorkflowReportsConcurrentModification() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 3));
        when(integrationWorkflowFacade.updateWorkflow("wf-1", DEFINITION, 3))
            .thenThrow(new OptimisticLockingFailureException("stale"));

        assertThatThrownBy(() -> createTools().updateWorkflow("wf-1", DEFINITION, 3, null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("was modified after version 3 was read")
            .hasCauseInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void testSaveWorkflowNodeSampleOutputSavesInTheCurrentEnvironment() {
        when(integrationWorkflowFacade.saveWorkflowNodeSampleOutput(
            "wf-1", "trigger_1", Map.of("body", Map.of("name", "Ann")), Environment.DEVELOPMENT.ordinal()))
                .thenReturn(new SampleOutputSaveResult(SampleOutputSaveStatus.SAVED));
        when(workflowValidatorFacade.validateWorkflowById("wf-1", Environment.DEVELOPMENT.ordinal()))
            .thenReturn(new WorkflowValidatorFacade.WorkflowValidationResult(List.of(), List.of()));

        String result = createTools(workflowValidatorFacade).saveWorkflowNodeSampleOutput(
            "wf-1", "trigger_1", "{\"body\": {\"name\": \"Ann\"}}", null);

        assertThat(result).contains("Saved a sample output for node 'trigger_1'")
            .contains("no remaining validation issues");
    }

    @Test
    void testSaveWorkflowNodeSampleOutputRefusesInvalidJson() {
        assertThatThrownBy(() -> createTools().saveWorkflowNodeSampleOutput("wf-1", "trigger_1", "{body", null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("is not valid JSON");

        verify(integrationWorkflowFacade, never()).saveWorkflowNodeSampleOutput(
            eq("wf-1"), eq("trigger_1"), any(), anyLong());
    }

    @Test
    void testSaveWorkflowNodeSampleOutputListsSchemaMismatches() {
        when(integrationWorkflowFacade.saveWorkflowNodeSampleOutput(eq("wf-1"), eq("oracle_1"), any(), anyLong()))
            .thenReturn(
                new SampleOutputSaveResult(
                    SampleOutputSaveStatus.SAMPLE_DOES_NOT_MATCH_OUTPUT_SCHEMA,
                    List.of("required field '[0].id' is missing")));

        assertThatThrownBy(
            () -> createTools().saveWorkflowNodeSampleOutput("wf-1", "oracle_1", "[{\"name\": \"Ann\"}]", null))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("nothing was written")
                .hasMessageContaining("- required field '[0].id' is missing");
    }

    @Test
    void testSaveWorkflowNodeSampleOutputNamesNoToolTheIntegrationAgentLacks() {
        when(integrationWorkflowFacade.saveWorkflowNodeSampleOutput(eq("wf-1"), eq("query_1"), any(), anyLong()))
            .thenReturn(new SampleOutputSaveResult(SampleOutputSaveStatus.OUTPUT_FUNCTION_DEFINED));

        assertThatThrownBy(
            () -> createTools().saveWorkflowNodeSampleOutput("wf-1", "query_1", "{\"id\": 1}", null))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("a test run will confirm it")
                .hasMessageNotContaining("saveWorkflowTestConnection");
    }

    @Test
    void testGetWorkflowWithoutViewReturnsTheSameJsonAsBefore() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 3));

        IntegrationWorkflowInfo result = createTools().getWorkflow("wf-1", null, null);

        assertThat(result.definition()).isEqualTo(WORKFLOW_DTO_DEFINITION);
        assertThat(JsonUtils.readMap(JsonUtils.write(result))).containsOnlyKeys(
            "workflow_id", "integration_workflow_id", "workflow_uuid", "name", "description", "definition", "version",
            "created_date", "last_modified_date");
    }

    @Test
    void testGetWorkflowOutlineHasNoDefinition() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenReturn(buildDto("wf-1", 55L, 1, 3, NODES_DEFINITION));

        IntegrationWorkflowInfo result = createTools().getWorkflow("wf-1", WorkflowView.OUTLINE, null);

        assertThat(result.definition()).isNull();
        assertThat(result.nodes()).isNull();
        assertThat(result.version()).isEqualTo(3);
        assertThat(result.outline()).startsWith("version 3 | label \"My Flow\"")
            .contains("task  slack_1  slack/v1/send");
    }

    @Test
    void testGetWorkflowOutlineNamesNoToolTheIntegrationAgentLacks() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenReturn(buildDto("wf-1", 55L, 1, 3, NODES_DEFINITION));
        when(persistedWorkflowCheckerProvider.getIfAvailable()).thenReturn(persistedWorkflowChecker);
        when(persistedWorkflowChecker.check("wf-1"))
            .thenThrow(new UnknownEnvironmentException("environment is required"))
            .thenThrow(new IllegalStateException("broken"));

        IntegrationWorkflowTools integrationWorkflowTools = createTools();

        assertThat(integrationWorkflowTools.getWorkflow("wf-1", WorkflowView.OUTLINE, null)
            .outline()).endsWith("\nnot checked for errors: no environment is set");
        assertThat(integrationWorkflowTools.getWorkflow("wf-1", WorkflowView.OUTLINE, null)
            .outline()).endsWith("\nnot checked for errors: the check failed");
    }

    @Test
    void testGetWorkflowNodeNamesReturnsOnlyThoseNodes() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenReturn(buildDto("wf-1", 55L, 1, 3, NODES_DEFINITION));

        IntegrationWorkflowInfo result = new ReadIntegrationWorkflowTools(createTools()).getWorkflow(
            "wf-1", null, List.of("slack_1"));

        assertThat(result.definition()).isNull();
        assertThat(result.outline()).contains("gmail_1");
        assertThat(result.nodes()).containsOnlyKeys("slack_1");
    }

    @Test
    void testGetWorkflowUnknownNodeNameNamesTheClosest() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenReturn(buildDto("wf-1", 55L, 1, 3, NODES_DEFINITION));

        assertThatThrownBy(() -> createTools().getWorkflow("wf-1", null, List.of("slak_1")))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("did you mean 'slack_1'?");
    }

    @Test
    void testUpdateWorkflowSavesTheResultOfTheOperations() {
        stubOperations(true);

        when(integrationWorkflowFacade.updateWorkflow("wf-1", EDITED, 3)).thenReturn(buildDto("wf-1", 55L, 1, 4));

        IntegrationWorkflowSaveInfo result = createTools(workflowValidatorFacade).updateWorkflow(
            "wf-1", null, 3, OPERATIONS);

        assertThat(result.version()).isEqualTo(4);
        assertThat(result.changed()).containsExactly("slack_1");
        assertThat(result.created()).isNull();
        assertThat(result.removed()).isNull();
        assertThat(result.warnings()).containsExactly("slack_1: 'text' changed");
        assertThat(result.otherWarnings()).isZero();

        verify(workflowEditFacade).applyOperations(
            NODES_DEFINITION, List.of(new SetParameters("slack_1", Map.of("text", "Hi"))));
        verify(workflowValidatorFacade).validateWorkflow(
            EDITED, "wf-1", Environment.DEVELOPMENT.ordinal());
    }

    @Test
    void testUpdateWorkflowCountsTheEarlierWarningsOfOtherNodes() {
        stubOperations(true);

        when(integrationWorkflowFacade.updateWorkflow("wf-1", EDITED, 3)).thenReturn(buildDto("wf-1", 55L, 1, 4));
        when(workflowValidatorFacade.validateWorkflow(anyString(), eq("wf-1"), anyLong())).thenReturn(
            new WorkflowValidatorFacade.WorkflowValidationResult(
                List.of("[gmail_1] Missing connection for gmail"), List.of(),
                List.of(
                    new WorkflowValidatorFacade.NodeValidationIssue(
                        "gmail_1", null, WorkflowValidatorFacade.WorkflowIssueKind.MISSING_CONNECTION,
                        WorkflowValidatorFacade.WorkflowIssueSeverity.ERROR, "Missing connection for gmail"))));

        IntegrationWorkflowSaveInfo result = createTools(workflowValidatorFacade).updateWorkflow(
            "wf-1", null, 3, OPERATIONS);

        assertThat(result.warnings()).containsExactly("slack_1: 'text' changed");
        assertThat(result.otherWarnings()).isEqualTo(1);
    }

    @Test
    void testUpdateWorkflowSavesNothingWhenTheOperationsChangeNothing() {
        stubOperations(false);

        IntegrationWorkflowSaveInfo result = createTools(workflowValidatorFacade).updateWorkflow(
            "wf-1", null, 3, OPERATIONS);

        assertThat(result.version()).isEqualTo(3);

        verifyNothingSaved();
    }

    @Test
    void testUpdateWorkflowSavesNothingWhenTheOperationsLeaveErrors() {
        stubOperations(true);

        when(workflowValidatorFacade.validateWorkflow(eq(EDITED), eq("wf-1"), anyLong())).thenReturn(
            new WorkflowValidatorFacade.WorkflowValidationResult(
                List.of("[gmail_1] Field 'to' is required"), List.of()));

        assertThatThrownBy(
            () -> createTools(workflowValidatorFacade).updateWorkflow("wf-1", null, 3, OPERATIONS))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Nothing was saved")
                .hasMessageContaining("send the operations again")
                .hasMessageContaining("[gmail_1] Field 'to' is required");

        verifyNothingSaved();
    }

    @Test
    void testUpdateWorkflowReportsAFailedOperation() {
        stubOperations(true);

        when(workflowEditFacade.applyOperations(eq(NODES_DEFINITION), any())).thenThrow(
            new IllegalArgumentException("operations[0]: node 'slak_1' not found; did you mean 'slack_1'?"));

        assertRefused(
            "Nothing was saved: operations[0]: node 'slak_1' not found; did you mean 'slack_1'?", null, 3, OPERATIONS);
    }

    @Test
    void testUpdateWorkflowRefusesAStaleVersionOfOperations() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenReturn(buildDto("wf-1", 55L, 1, 5, NODES_DEFINITION));
        when(workflowEditFacadeProvider.getIfAvailable()).thenReturn(workflowEditFacade);

        assertRefused(
            "Workflow wf-1 was modified after version 3 was read (current version 5), so nothing was written. Send " +
                "the same operations again with version 5. If they depend on what changed, read those nodes first " +
                "with getWorkflow and nodeNames.",
            null, 3, OPERATIONS);

        verify(workflowEditFacade, never()).applyOperations(anyString(), any());
    }

    @Test
    void testUpdateWorkflowReportsAConcurrentModificationOfOperations() {
        stubOperations(true);

        when(integrationWorkflowFacade.updateWorkflow("wf-1", EDITED, 3))
            .thenThrow(new OptimisticLockingFailureException("stale"));

        assertThatThrownBy(() -> createTools().updateWorkflow("wf-1", null, 3, OPERATIONS))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("was modified after version 3 was read")
            .hasMessageContaining("send the operations again")
            .hasMessageNotContaining("current definition")
            .hasCauseInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void testUpdateWorkflowRefusesBothOrNeitherDefinitionAndOperations() {
        assertRefused("Pass either definition or operations, not both", DEFINITION, 3, OPERATIONS);
        assertRefused("Pass definition or operations", null, 3, null);
        assertRefused("Pass definition or operations", " ", 3, List.of());

        verify(integrationWorkflowFacade, never()).getIntegrationWorkflow("wf-1");
    }

    @Test
    void testUpdateWorkflowSchemaRequiresOnlyTheWorkflowAndItsVersion() {
        JsonNode schemaJsonNode = Arrays.stream(ToolCallbacks.from(createTools()))
            .map(ToolCallback::getToolDefinition)
            .filter(toolDefinition -> "updateWorkflow".equals(toolDefinition.name()))
            .map(toolDefinition -> JsonUtils.readTree(toolDefinition.inputSchema()))
            .findFirst()
            .orElseThrow();

        assertThat(JsonUtils.write(schemaJsonNode.get("required"))).isEqualTo("[\"workflowId\",\"version\"]");
        assertThat(schemaJsonNode.toString()).contains("PUT_CLUSTER_ELEMENT")
            .doesNotContain("anyOf", "$ref");
    }

    @Test
    void testUpdateWorkflowReturnsAMissingConnectionOfTheSavedDefinitionAsAWarning() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 3));
        when(integrationWorkflowFacade.updateWorkflow("wf-1", DEFINITION, 3))
            .thenReturn(buildDto("wf-1", 55L, 1, 4));
        when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), eq("wf-1"), anyLong())).thenReturn(
            new WorkflowValidatorFacade.WorkflowValidationResult(
                List.of("[slack_1] Missing connection for slack"), List.of(),
                List.of(
                    new WorkflowValidatorFacade.NodeValidationIssue(
                        "slack_1", null, WorkflowValidatorFacade.WorkflowIssueKind.MISSING_CONNECTION,
                        WorkflowValidatorFacade.WorkflowIssueSeverity.ERROR, "Missing connection for slack"))));

        IntegrationWorkflowSaveInfo result = createTools(workflowValidatorFacade).updateWorkflow(
            "wf-1", DEFINITION, 3, null);

        assertThat(result.warnings()).containsExactly("[slack_1] Missing connection for slack");
        assertThat(JsonUtils.readMap(JsonUtils.write(result))).containsOnlyKeys(
            "workflow_id", "integration_workflow_id", "name", "version", "warnings");
    }

    private void assertRefused(
        String message, @Nullable String definition, int version, @Nullable List<WorkflowOperationInput> operations) {

        assertThatThrownBy(() -> createTools().updateWorkflow("wf-1", definition, version, operations))
            .isInstanceOf(ExecutionException.class)
            .hasMessage(message);

        verifyNothingSaved();
    }

    private void stubOperations(boolean modified) {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenReturn(buildDto("wf-1", 55L, 1, 3, NODES_DEFINITION));
        when(workflowEditFacadeProvider.getIfAvailable()).thenReturn(workflowEditFacade);
        lenient().when(workflowEditFacade.applyOperations(eq(NODES_DEFINITION), any()))
            .thenReturn(
                new WorkflowEditResult(
                    EDITED, modified, List.of(), modified ? List.of("slack_1") : List.of(), List.of(),
                    modified ? List.of("slack_1: 'text' changed") : List.of()));
        lenient().when(workflowValidatorFacade.validateWorkflow(anyString(), eq("wf-1"), anyLong()))
            .thenReturn(new WorkflowValidatorFacade.WorkflowValidationResult(List.of(), List.of()));
    }

    private void verifyNothingSaved() {
        verify(integrationWorkflowFacade, never()).updateWorkflow(anyString(), anyString(), anyInt());
    }

    private IntegrationWorkflowTools createTools() {
        return createTools(null);
    }

    @SuppressWarnings("unchecked")
    private IntegrationWorkflowTools createTools(WorkflowValidatorFacade workflowValidatorFacade) {
        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider = mock(ObjectProvider.class);

        if (workflowValidatorFacade != null) {
            when(workflowValidatorFacadeProvider.getIfAvailable()).thenReturn(workflowValidatorFacade);
        }

        return new IntegrationWorkflowTools(
            integrationWorkflowFacade, persistedWorkflowCheckerProvider, workflowEditFacadeProvider,
            workflowValidatorFacadeProvider);
    }

    private static IntegrationWorkflowDTO buildDto(
        String workflowId, long integrationWorkflowId, int integrationVersion, int version) {

        return buildDto(workflowId, integrationWorkflowId, integrationVersion, version, WORKFLOW_DTO_DEFINITION);
    }

    private static IntegrationWorkflowDTO buildDto(
        String workflowId, long integrationWorkflowId, int integrationVersion, int version, String definition) {

        Workflow workflow = new Workflow(workflowId, definition, Workflow.Format.JSON);

        workflow.setVersion(version);

        IntegrationWorkflow integrationWorkflow =
            new IntegrationWorkflow(1L, integrationVersion, workflowId, UUID.randomUUID());

        ReflectionTestUtils.setField(integrationWorkflow, "id", integrationWorkflowId);

        return new IntegrationWorkflowDTO(workflow, integrationWorkflow);
    }
}
