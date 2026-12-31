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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationType;
import com.bytechef.automation.configuration.tool.model.WorkflowSaveInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowView;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ProjectWorkflowLifecycleToolsTest {

    @Test
    void testExposesNoToolThatCreatesAWorkflowWithADefinition() {
        ToolCallback[] toolCallbacks = ToolCallbacks.from(new ProjectWorkflowLifecycleTools(
            mock(ProjectWorkflowTools.class)));

        List<String> toolNames = Arrays.stream(toolCallbacks)
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();

        assertThat(toolNames).containsExactlyInAnyOrder(
            "checkWorkflow", "getWorkflow", "listWorkflows", "searchWorkflows", "createProjectWorkflow",
            "deleteWorkflow", "updateWorkflow", "saveWorkflowNodeSampleOutput", "saveWorkflowTestConnection");

        String createInputSchema = Arrays.stream(toolCallbacks)
            .filter(toolCallback -> "createProjectWorkflow".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow()
            .getToolDefinition()
            .inputSchema();

        assertThat(JsonUtils.readMap(createInputSchema)).extractingByKey("properties")
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsKeys("projectId", "name")
            .doesNotContainKey("definition");
    }

    @Test
    void testListWorkflowsPassesTheQueryThrough() {
        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
        ToolContext toolContext = new ToolContext(Map.of());

        new ProjectWorkflowLifecycleTools(projectWorkflowTools).listWorkflows(7L, "email", toolContext);

        verify(projectWorkflowTools).listWorkflows(7L, "email", toolContext);
    }

    @Test
    void testGetWorkflowTakesOptionalViewAndNodeNames() {
        String getWorkflowInputSchema =
            Arrays.stream(ToolCallbacks.from(new ProjectWorkflowLifecycleTools(mock(ProjectWorkflowTools.class))))
                .filter(toolCallback -> "getWorkflow".equals(toolCallback.getToolDefinition()
                    .name()))
                .findFirst()
                .orElseThrow()
                .getToolDefinition()
                .inputSchema();

        Map<String, ?> inputSchema = JsonUtils.readMap(getWorkflowInputSchema);

        assertThat(inputSchema).extractingByKey("properties")
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsKeys("workflowId", "view", "nodeNames");
        assertThat(inputSchema).extractingByKey("required")
            .asInstanceOf(InstanceOfAssertFactories.LIST)
            .containsExactly("workflowId");
    }

    @Test
    void testGetWorkflowPassesViewAndNodeNames() {
        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
        ToolContext toolContext = new ToolContext(Map.of());

        new ProjectWorkflowLifecycleTools(projectWorkflowTools).getWorkflow(
            "wf-1", WorkflowView.OUTLINE, List.of("slack_1"), toolContext);

        verify(projectWorkflowTools).getWorkflow("wf-1", WorkflowView.OUTLINE, List.of("slack_1"), toolContext);
    }

    @Test
    void testListWorkflowsTakesAnOptionalQuery() {
        ToolCallback[] toolCallbacks = ToolCallbacks.from(new ProjectWorkflowLifecycleTools(
            mock(ProjectWorkflowTools.class)));

        String listInputSchema = Arrays.stream(toolCallbacks)
            .filter(toolCallback -> "listWorkflows".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow()
            .getToolDefinition()
            .inputSchema();

        Map<String, ?> inputSchema = JsonUtils.readMap(listInputSchema);

        assertThat(inputSchema).extractingByKey("properties")
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsKeys("projectId", "query");
        assertThat(inputSchema).extractingByKey("required")
            .asInstanceOf(InstanceOfAssertFactories.LIST)
            .containsExactly("projectId");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testCreateProjectWorkflowDelegatesWithAnEmptyDefinition() {
        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
        ToolContext toolContext = new ToolContext(Map.of());

        new ProjectWorkflowLifecycleTools(projectWorkflowTools).createProjectWorkflow(
            7L, "Send welcome email", "Greets new users", toolContext);

        ArgumentCaptor<String> definitionCaptor = ArgumentCaptor.forClass(String.class);

        verify(projectWorkflowTools).createProjectWorkflow(eq(7L), definitionCaptor.capture(), eq(toolContext));

        Map<String, Object> definition = new HashMap<>(JsonUtils.readMap(definitionCaptor.getValue()));

        assertThat(definition)
            .containsEntry("label", "Send welcome email")
            .containsEntry("description", "Greets new users")
            .containsEntry("tasks", List.of());
        assertThat((List<Map<String, Object>>) definition.get("triggers"))
            .singleElement()
            .satisfies(trigger -> assertThat(trigger).containsEntry("type", "manual/v1/manual"));
    }

    @Test
    void testUpdateWorkflowDelegates() {
        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
        List<WorkflowOperationInput> operations = List.of(
            new WorkflowOperationInput(WorkflowOperationType.DELETE_PARAMETERS, "slack_1", null, List.of("text"), null,
                null, null, null));
        ToolContext toolContext = new ToolContext(Map.of());
        WorkflowSaveInfo workflowSaveInfo = new WorkflowSaveInfo("wf", 5L, "name", 3, List.of());

        when(projectWorkflowTools.updateWorkflow("wf", null, 2, operations, WorkflowKind.API_ENDPOINT, toolContext))
            .thenReturn(workflowSaveInfo);

        WorkflowSaveInfo result = new ProjectWorkflowLifecycleTools(projectWorkflowTools)
            .updateWorkflow("wf", null, 2, operations, WorkflowKind.API_ENDPOINT, toolContext);

        assertThat(result).isSameAs(workflowSaveInfo);

        verify(projectWorkflowTools).updateWorkflow("wf", null, 2, operations, WorkflowKind.API_ENDPOINT, toolContext);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testUpdateWorkflowTakesAnOptionalKind() {
        ToolCallback[] toolCallbacks = ToolCallbacks.from(new ProjectWorkflowLifecycleTools(
            mock(ProjectWorkflowTools.class)));

        ToolCallback updateToolCallback = Arrays.stream(toolCallbacks)
            .filter(toolCallback -> "updateWorkflow".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();

        ToolDefinition updateToolDefinition = updateToolCallback.getToolDefinition();

        Map<String, ?> inputSchema = JsonUtils.readMap(updateToolDefinition.inputSchema());

        Map<String, Map<String, Object>> properties =
            (Map<String, Map<String, Object>>) inputSchema.get("properties");

        assertThat(properties.get("kind")).containsEntry("description", ProjectWorkflowTools.KIND_DESCRIPTION);
        assertThat((List<String>) inputSchema.get("required")).doesNotContain("kind");
    }

    @Test
    void testToolNamesIncludeUpdateWorkflowOnce() {
        ToolCallback[] toolCallbacks = ToolCallbacks.from(new ProjectWorkflowLifecycleTools(
            mock(ProjectWorkflowTools.class)));

        List<String> toolNames = Arrays.stream(toolCallbacks)
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();

        assertThat(toolNames).filteredOn("updateWorkflow"::equals)
            .hasSize(1);
    }

    @Test
    void testListAndSearchDescriptionsPointToGetWorkflow() {
        Map<String, String> descriptions =
            Arrays.stream(ToolCallbacks.from(new ProjectWorkflowLifecycleTools(mock(ProjectWorkflowTools.class))))
                .collect(Collectors.toMap(
                    toolCallback -> toolCallback.getToolDefinition()
                        .name(),
                    toolCallback -> toolCallback.getToolDefinition()
                        .description()));

        assertThat(descriptions.get("listWorkflows"))
            .contains("Definitions are not included: call getWorkflow with a workflow id to read one.");
        assertThat(descriptions.get("searchWorkflows"))
            .contains("Definitions are not included: call getWorkflow with a workflow id to read one.");
    }
}
