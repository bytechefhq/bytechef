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

package com.bytechef.automation.ai.mcp.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ListMcpProjectWorkflowsToolCallbackTest {

    private McpProjectWorkflowFacade mcpProjectWorkflowFacade;
    private WorkspaceMcpServerFacade workspaceMcpServerFacade;
    private ListMcpProjectWorkflowsToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        mcpProjectWorkflowFacade = mock(McpProjectWorkflowFacade.class);
        workspaceMcpServerFacade = mock(WorkspaceMcpServerFacade.class);
        toolCallback = new ListMcpProjectWorkflowsToolCallback(mcpProjectWorkflowFacade, workspaceMcpServerFacade);
    }

    @Test
    void testToolDefinitionName() {
        assertThat(toolCallback.getToolDefinition()
            .name()).isEqualTo("listMcpProjectWorkflows");
    }

    @Test
    void testMissingMcpServerIdReturnsError() {
        String result = toolCallback.call("{}");

        assertThat(result)
            .contains("error")
            .contains("mcpServerId is required");
    }

    @Test
    void testListsAttachedWorkflowsWithToolMappingState() {
        McpProjectWorkflow mcpProjectWorkflow = new McpProjectWorkflow();

        mcpProjectWorkflow.setId(400L);
        mcpProjectWorkflow.setMcpProjectId(300L);
        mcpProjectWorkflow.setProjectDeploymentWorkflowId(500L);
        mcpProjectWorkflow.setParameters(Map.of("toolName", "get_weather", "toolDescription", "Fetch weather"));

        Workflow workflow = mock(Workflow.class);

        when(workflow.getId()).thenReturn("workflow-1");
        when(workflow.getLabel()).thenReturn("Weather Lookup");

        mockWorkspaceMcpServer(7L, 5L);

        when(mcpProjectWorkflowFacade.getMcpServerMcpProjectWorkflows(5L)).thenReturn(List.of(mcpProjectWorkflow));
        when(mcpProjectWorkflowFacade.getMcpProjectWorkflowWorkflow(400L)).thenReturn(workflow);

        String result = toolCallback.call("{\"mcpServerId\": 5}", workspaceToolContext(7L));

        assertThat(result)
            .contains("\"mcpProjectId\":300")
            .contains("\"mcpProjectWorkflowId\":400")
            .contains("get_weather")
            .contains("Weather Lookup")
            .contains("\"toolCallable\":false");
    }

    @Test
    void testOmitsWorkflowWhoseMcpTriggerIsDisabled() {
        McpProjectWorkflow mcpProjectWorkflow = new McpProjectWorkflow();

        mcpProjectWorkflow.setId(400L);
        mcpProjectWorkflow.setMcpProjectId(300L);
        mcpProjectWorkflow.setProjectDeploymentWorkflowId(500L);
        mcpProjectWorkflow.setParameters(Map.of("toolName", "get_weather"));

        Workflow workflow = mock(Workflow.class);

        when(workflow.getId()).thenReturn("workflow-1");
        when(workflow.getLabel()).thenReturn("Weather Lookup");
        when(workflow.getExtensions(eq(WorkflowExtConstants.TRIGGERS), eq(WorkflowTrigger.class), any()))
            .thenReturn(
                List.of(
                    new WorkflowTrigger(
                        Map.of(
                            "name", "newWorkflowCall_1", "type", "workflow/v1/newWorkflowCall", "disabled", true))));

        mockWorkspaceMcpServer(7L, 5L);

        when(mcpProjectWorkflowFacade.getMcpServerMcpProjectWorkflows(5L)).thenReturn(List.of(mcpProjectWorkflow));
        when(mcpProjectWorkflowFacade.getMcpProjectWorkflowWorkflow(400L)).thenReturn(workflow);

        String result = toolCallback.call("{\"mcpServerId\": 5}", workspaceToolContext(7L));

        assertThat(result).contains("\"toolCallable\":false");
    }

    @Nested
    class WorkspaceScopeTest {

        @Test
        void testRejectsAnInvocationWithoutWorkspaceContext() {
            String result = toolCallback.call("{\"mcpServerId\": 5}");

            assertThat(result).contains("Workspace context unavailable");
            verify(mcpProjectWorkflowFacade, never()).getMcpServerMcpProjectWorkflows(anyLong());
        }

        @Test
        void testRejectsAnMcpServerOutsideTheWorkspace() {
            mockWorkspaceMcpServer(7L, 6L);

            String result = toolCallback.call("{\"mcpServerId\": 5}", workspaceToolContext(7L));

            assertThat(result).contains("MCP server 5 not found in the current workspace");
            verify(mcpProjectWorkflowFacade, never()).getMcpServerMcpProjectWorkflows(anyLong());
        }

        @Test
        void testListsAnMcpServerOfTheWorkspace() {
            mockWorkspaceMcpServer(7L, 5L);

            when(mcpProjectWorkflowFacade.getMcpServerMcpProjectWorkflows(5L)).thenReturn(List.of());

            String result = toolCallback.call("{\"mcpServerId\": 5}", workspaceToolContext(7L));

            assertThat(result).isEqualTo("[]");
            verify(mcpProjectWorkflowFacade).getMcpServerMcpProjectWorkflows(5L);
        }
    }

    private void mockWorkspaceMcpServer(long workspaceId, long mcpServerId) {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getId()).thenReturn(mcpServerId);
        when(workspaceMcpServerFacade.getWorkspaceMcpServers(workspaceId)).thenReturn(List.of(mcpServer));
    }

    private static ToolContext workspaceToolContext(long workspaceId) {
        return new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId));
    }
}
