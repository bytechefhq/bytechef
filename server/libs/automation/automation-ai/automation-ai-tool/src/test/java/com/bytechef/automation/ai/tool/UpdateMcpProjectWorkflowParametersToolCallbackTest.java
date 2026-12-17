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

package com.bytechef.automation.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowAccessFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class UpdateMcpProjectWorkflowParametersToolCallbackTest {

    private McpProjectWorkflowAccessFacade mcpProjectWorkflowAccessFacade;
    private UpdateMcpProjectWorkflowParametersToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        mcpProjectWorkflowAccessFacade = mock(McpProjectWorkflowAccessFacade.class);
        toolCallback = new UpdateMcpProjectWorkflowParametersToolCallback(mcpProjectWorkflowAccessFacade);
    }

    @Test
    void testToolDefinitionName() {
        assertThat(toolCallback.getToolDefinition()
            .name()).isEqualTo("updateMcpProjectWorkflowParameters");
    }

    @Test
    void testMissingIdReturnsError() {
        String result = toolCallback.call("{\"toolName\": \"get_weather\"}");

        assertThat(result)
            .contains("error")
            .contains("mcpProjectWorkflowId is required");

        verify(mcpProjectWorkflowAccessFacade, never()).updateParameters(anyLong(), anyMap());
    }

    @Test
    void testBlankToolNameReturnsError() {
        String result = toolCallback.call("{\"mcpProjectWorkflowId\": 1, \"toolName\": \"  \"}");

        assertThat(result)
            .contains("error")
            .contains("toolName must not be blank");

        verify(mcpProjectWorkflowAccessFacade, never()).updateParameters(anyLong(), anyMap());
    }

    @Test
    void testUnknownIdReturnsError() {
        when(mcpProjectWorkflowAccessFacade.fetchMcpProjectWorkflow(99L)).thenReturn(Optional.empty());

        String result = toolCallback.call("{\"mcpProjectWorkflowId\": 99, \"toolName\": \"get_weather\"}");

        assertThat(result)
            .contains("error")
            .contains("McpProjectWorkflow not found");

        verify(mcpProjectWorkflowAccessFacade, never()).updateParameters(anyLong(), anyMap());
    }

    @Test
    void testMergePreservesExistingParameters() {
        McpProjectWorkflow existingMcpProjectWorkflow = new McpProjectWorkflow();

        existingMcpProjectWorkflow.setParameters(
            Map.of("toolName", "old_name", "city", "fromAi('city', 'STRING', {required: true})"));

        McpProjectWorkflow updatedMcpProjectWorkflow = new McpProjectWorkflow();

        when(mcpProjectWorkflowAccessFacade.fetchMcpProjectWorkflow(7L))
            .thenReturn(Optional.of(existingMcpProjectWorkflow));
        when(mcpProjectWorkflowAccessFacade.updateParameters(eq(7L), anyMap())).thenAnswer(invocation -> {
            updatedMcpProjectWorkflow.setParameters(invocation.getArgument(1));

            return updatedMcpProjectWorkflow;
        });

        String result = toolCallback.call(
            "{\"mcpProjectWorkflowId\": 7, \"toolName\": \"get_weather\", \"toolDescription\": \"Fetch weather\"}");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> parametersCaptor = ArgumentCaptor.forClass(Map.class);

        verify(mcpProjectWorkflowAccessFacade).updateParameters(eq(7L), parametersCaptor.capture());

        Map<String, Object> mergedParameters = parametersCaptor.getValue();

        assertThat(mergedParameters)
            .containsEntry("toolName", "get_weather")
            .containsEntry("toolDescription", "Fetch weather")
            .containsEntry("city", "fromAi('city', 'STRING', {required: true})");

        assertThat(result).contains("get_weather");
    }

    @Test
    void testParametersOverlayReplacesOnlySuppliedKeys() {
        McpProjectWorkflow existingMcpProjectWorkflow = new McpProjectWorkflow();

        existingMcpProjectWorkflow.setParameters(Map.of("toolName", "get_weather", "city", "Berlin", "unit", "C"));

        when(mcpProjectWorkflowAccessFacade.fetchMcpProjectWorkflow(7L))
            .thenReturn(Optional.of(existingMcpProjectWorkflow));
        when(mcpProjectWorkflowAccessFacade.updateParameters(eq(7L), anyMap()))
            .thenAnswer(invocation -> {
                McpProjectWorkflow updatedMcpProjectWorkflow = new McpProjectWorkflow();

                updatedMcpProjectWorkflow.setParameters(invocation.getArgument(1));

                return updatedMcpProjectWorkflow;
            });

        toolCallback.call(
            "{\"mcpProjectWorkflowId\": 7, \"parameters\": {\"city\": " +
                "\"fromAi('city', 'STRING', {description: 'City name', required: true})\"}}");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> parametersCaptor = ArgumentCaptor.forClass(Map.class);

        verify(mcpProjectWorkflowAccessFacade).updateParameters(eq(7L), parametersCaptor.capture());

        Map<String, Object> mergedParameters = parametersCaptor.getValue();

        assertThat(mergedParameters)
            .containsEntry("city", "fromAi('city', 'STRING', {description: 'City name', required: true})")
            .containsEntry("unit", "C")
            .containsEntry("toolName", "get_weather");
    }
}
