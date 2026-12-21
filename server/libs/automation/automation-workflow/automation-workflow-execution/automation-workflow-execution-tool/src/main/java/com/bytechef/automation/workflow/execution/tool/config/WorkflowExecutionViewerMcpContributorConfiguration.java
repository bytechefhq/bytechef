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

package com.bytechef.automation.workflow.execution.tool.config;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.workflow.execution.tool.WorkflowExecutionTools;
import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
public class WorkflowExecutionViewerMcpContributorConfiguration {

    static final String WORKFLOW_EXECUTION_VIEWER_URI = "ui://bytechef/workflow-execution-viewer";

    private static final String GET_WORKFLOW_EXECUTION_TOOL_NAME = "getWorkflowExecution";

    private static final String TEST_WORKFLOW_TOOL_NAME = "testWorkflow";

    private static final Set<String> TOOL_NAMES = Set.of(GET_WORKFLOW_EXECUTION_TOOL_NAME, "listWorkflowExecutions");

    @Bean
    McpServerToolCallbackContributor workflowExecutionViewerMcpContributor(
        ObjectProvider<WorkflowExecutionTools> workflowExecutionToolsProvider,
        ObjectProvider<WorkspaceFacade> workspaceFacadeProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                WorkflowExecutionTools workflowExecutionTools = workflowExecutionToolsProvider.getIfAvailable();
                WorkspaceFacade workspaceFacade = workspaceFacadeProvider.getIfAvailable();

                if (workflowExecutionTools == null || workspaceFacade == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : ToolCallbacks.from(workflowExecutionTools)) {
                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    if (TOOL_NAMES.contains(toolDefinition.name())) {
                        toolCallbacks.add(new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade));
                    }
                }

                return toolCallbacks;
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    GET_WORKFLOW_EXECUTION_TOOL_NAME, getWorkflowExecutionDescriptor(),
                    TEST_WORKFLOW_TOOL_NAME,
                    new McpAppUiDescriptor(
                        WORKFLOW_EXECUTION_VIEWER_URI, "ByteChef Workflow Execution Viewer",
                        "Read-only workflow execution timeline rendered while a workflow is test-run via MCP tools",
                        "testWorkflow shows the run it just made: status, timing and the input, output and error " +
                            "of each task",
                        WorkflowExecutionViewerMcpContributorConfiguration::shapeWorkflowTestResult));
            }

            private McpAppUiDescriptor getWorkflowExecutionDescriptor() {
                return new McpAppUiDescriptor(
                    WORKFLOW_EXECUTION_VIEWER_URI, "ByteChef Workflow Execution Viewer",
                    "Read-only workflow execution timeline rendered while executions are read via MCP tools",
                    "getWorkflowExecution shows a workflow run's status, timing and the input, output and error " +
                        "of each task by its workflowExecutionId (listWorkflowExecutions finds the id; both take a "
                        +
                        "workspaceId and an environment)",
                    WorkflowExecutionViewerMcpContributorConfiguration::shapeWorkflowExecution);
            }
        };
    }

    static @Nullable Map<String, Object> shapeWorkflowExecution(String resultText) {
        Map<String, ?> result = JsonUtils.readMap(resultText);

        if (!(result.get("taskExecutions") instanceof List<?>)) {
            return null;
        }

        return new LinkedHashMap<>(result);
    }

    static @Nullable Map<String, Object> shapeWorkflowTestResult(String resultText) {
        Map<String, ?> result = JsonUtils.readMap(resultText);

        if (!(result.get("taskExecutions") instanceof List<?>)) {
            return null;
        }

        Map<String, Object> shaped = new LinkedHashMap<>(result);

        shaped.put("id", shaped.remove("testJobId"));
        shaped.put("status", shaped.remove("outcome"));

        Object triggerOutput = shaped.remove("triggerOutput");

        if (triggerOutput != null) {
            Map<String, Object> trigger = new LinkedHashMap<>();

            trigger.put("output", triggerOutput);
            trigger.put("status", "COMPLETED");

            shaped.put("trigger", trigger);
        }

        return shaped;
    }
}
