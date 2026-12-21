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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.model.CreatedIntegrationWorkflowInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowSaveInfo;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveStatus;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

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

    @Mock
    private IntegrationWorkflowFacade integrationWorkflowFacade;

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

        IntegrationWorkflowInfo result = createTools().getWorkflow("wf-1");

        assertThat(result.workflowId()).isEqualTo("wf-1");
        assertThat(result.integrationWorkflowId()).isEqualTo(55L);
        assertThat(result.name()).isEqualTo("My Flow");
        assertThat(result.version()).isEqualTo(3);
    }

    @Test
    void testGetWorkflowThrowsOnFailure() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1"))
            .thenThrow(new RuntimeException("boom"));

        assertThatThrownBy(() -> createTools().getWorkflow("wf-1"))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Failed to get workflow: RuntimeException");
    }

    @Test
    void testListWorkflows() {
        when(integrationWorkflowFacade.getIntegrationWorkflows(7L))
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 1), buildDto("wf-2", 2L, 1, 1)));

        List<IntegrationWorkflowInfo> result = createTools().listWorkflows(7L);

        assertThat(result).hasSize(2);
        assertThat(result.get(0)
            .workflowId()).isEqualTo("wf-1");
    }

    @Test
    void testSearchWorkflowsScopedToIntegration() {
        when(integrationWorkflowFacade.getIntegrationWorkflows(7L))
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 1)));

        List<IntegrationWorkflowInfo> result = createTools().searchWorkflows("flow", 7L);

        assertThat(result).hasSize(1);

        verify(integrationWorkflowFacade, never()).getIntegrationWorkflows();
    }

    @Test
    void testSearchWorkflowsAcrossTenantWhenNoIntegrationId() {
        when(integrationWorkflowFacade.getIntegrationWorkflows())
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 1), buildDto("wf-2", 2L, 1, 1)));

        List<IntegrationWorkflowInfo> result = createTools().searchWorkflows("my flow", null);

        assertThat(result).hasSize(2);
    }

    @Test
    void testSearchWorkflowsFiltersByQuery() {
        when(integrationWorkflowFacade.getIntegrationWorkflows())
            .thenReturn(List.of(buildDto("wf-1", 1L, 1, 1)));

        List<IntegrationWorkflowInfo> result = createTools().searchWorkflows("nomatch", null);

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

        IntegrationWorkflowSaveInfo result = createTools().updateWorkflow("wf-1", DEFINITION, 3);

        verify(integrationWorkflowFacade).updateWorkflow("wf-1", DEFINITION, 3);
        assertThat(result.version()).isEqualTo(4);
    }

    @Test
    void testUpdateWorkflowSavesNothingWhenTheDefinitionHasErrors() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 3));
        when(workflowValidatorFacade.validateWorkflow(eq(DEFINITION), eq("wf-1"), anyLong())).thenReturn(
            new WorkflowValidatorFacade.WorkflowValidationResult(
                List.of("[slack_1] Field 'channel' is required"), List.of()));

        assertThatThrownBy(() -> createTools(workflowValidatorFacade).updateWorkflow("wf-1", DEFINITION, 3))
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
    void testUpdateWorkflowRejectsStaleVersion() {
        when(integrationWorkflowFacade.getIntegrationWorkflow("wf-1")).thenReturn(buildDto("wf-1", 55L, 1, 5));

        assertThatThrownBy(() -> createTools().updateWorkflow("wf-1", DEFINITION, 3))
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

        assertThatThrownBy(() -> createTools().updateWorkflow("wf-1", DEFINITION, 3))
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

    private IntegrationWorkflowTools createTools() {
        return createTools(null);
    }

    @SuppressWarnings("unchecked")
    private IntegrationWorkflowTools createTools(WorkflowValidatorFacade workflowValidatorFacade) {
        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider = mock(ObjectProvider.class);

        if (workflowValidatorFacade != null) {
            when(workflowValidatorFacadeProvider.getIfAvailable()).thenReturn(workflowValidatorFacade);
        }

        return new IntegrationWorkflowTools(integrationWorkflowFacade, workflowValidatorFacadeProvider);
    }

    private static IntegrationWorkflowDTO buildDto(
        String workflowId, long integrationWorkflowId, int integrationVersion, int version) {

        Workflow workflow = new Workflow(workflowId, WORKFLOW_DTO_DEFINITION, Workflow.Format.JSON);

        workflow.setVersion(version);

        IntegrationWorkflow integrationWorkflow =
            new IntegrationWorkflow(1L, integrationVersion, workflowId, UUID.randomUUID());

        ReflectionTestUtils.setField(integrationWorkflow, "id", integrationWorkflowId);

        return new IntegrationWorkflowDTO(workflow, integrationWorkflow);
    }
}
