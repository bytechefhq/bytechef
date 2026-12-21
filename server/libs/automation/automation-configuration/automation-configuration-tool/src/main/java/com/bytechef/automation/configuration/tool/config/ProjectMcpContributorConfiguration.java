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

package com.bytechef.automation.configuration.tool.config;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowMcpTools;
import com.bytechef.automation.configuration.tool.WorkflowTestTools;
import com.bytechef.automation.configuration.tool.WorkspaceTools;
import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * @author Ivica Cardic
 */
@Configuration
public class ProjectMcpContributorConfiguration {

    private static final Logger log = LoggerFactory.getLogger(ProjectMcpContributorConfiguration.class);

    static final String WORKFLOW_VIEWER_URI = "ui://bytechef/workflow-viewer";

    private static final String DEFINITION = "definition";

    private static final String GET_WORKFLOW_TOOL_NAME = "getWorkflow";

    private static final String CREATE_PROJECT_WORKFLOW_TOOL_NAME = "createProjectWorkflow";

    private static final Set<String> ENVIRONMENT_SCOPED_TOOL_NAMES = Set.of(
        "checkWorkflow", "createProjectWorkflow", "saveWorkflowNodeSampleOutput", "saveWorkflowTestConnection",
        "updateWorkflow");

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    McpServerToolCallbackContributor projectMcpContributor(
        ObjectProvider<ProjectTools> projectToolsProvider,
        ObjectProvider<ProjectWorkflowLifecycleTools> projectWorkflowLifecycleToolsProvider,
        ObjectProvider<ProjectWorkflowMcpTools> projectWorkflowMcpToolsProvider,
        ObjectProvider<WorkspaceTools> workspaceToolsProvider,
        ObjectProvider<WorkflowTestTools> workflowTestToolsProvider,
        ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                List<Object> tools = new ArrayList<>();

                ProjectWorkflowMcpTools projectWorkflowMcpTools = projectWorkflowMcpToolsProvider.getIfAvailable();

                projectToolsProvider.ifAvailable(tools::add);
                projectWorkflowLifecycleToolsProvider.ifAvailable(tools::add);
                workspaceToolsProvider.ifAvailable(tools::add);
                workflowTestToolsProvider.ifAvailable(tools::add);

                if (tools.isEmpty()) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : ToolCallbacks.from(tools.toArray())) {
                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    String name = toolDefinition.name();

                    if (projectWorkflowMcpTools != null && CREATE_PROJECT_WORKFLOW_TOOL_NAME.equals(name)) {
                        continue;
                    }

                    toolCallbacks.add(
                        ENVIRONMENT_SCOPED_TOOL_NAMES.contains(name)
                            ? new EnvironmentScopedToolCallback(toolCallback)
                            : toolCallback);
                }

                if (projectWorkflowMcpTools != null) {
                    for (ToolCallback toolCallback : ToolCallbacks.from(projectWorkflowMcpTools)) {
                        toolCallbacks.add(new EnvironmentScopedToolCallback(toolCallback));
                    }
                }

                return toolCallbacks;
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    GET_WORKFLOW_TOOL_NAME,
                    new McpAppUiDescriptor(
                        WORKFLOW_VIEWER_URI, "ByteChef Workflow Viewer",
                        "Read-only workflow canvas rendered while workflows are built via MCP tools",
                        "getWorkflow shows a workflow's canvas (find its id by name with listWorkflows or " +
                            "searchWorkflows)",
                        resultText -> shapeWorkflow(
                            workflowId -> loadDefinition(projectWorkflowFacadeProvider, workflowId), resultText)));
            }
        };
    }

    static @Nullable Map<String, Object> shapeWorkflow(
        Function<String, @Nullable String> definitionLoader, String resultText) {

        Map<String, ?> result = JsonUtils.readMap(resultText);

        Object definitionValue = result.get(DEFINITION);

        if (definitionValue == null && result.get("id") instanceof String workflowId) {
            definitionValue = definitionLoader.apply(workflowId);
        }

        Map<String, ?> definition = toDefinition(definitionValue);

        if (definition == null) {
            return null;
        }

        return Map.of(DEFINITION, definition);
    }

    private static @Nullable String loadDefinition(
        ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider, String workflowId) {

        ProjectWorkflowFacade projectWorkflowFacade = projectWorkflowFacadeProvider.getIfAvailable();

        if (projectWorkflowFacade == null) {
            return null;
        }

        try {
            ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(workflowId);

            return projectWorkflowDTO.getDefinition();
        } catch (RuntimeException exception) {
            log.debug("Could not load the definition of workflow {} for the workflow viewer", workflowId, exception);

            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> toDefinition(@Nullable Object definition) {
        if (definition instanceof String string && StringUtils.isNotBlank(string)) {
            return JsonUtils.readMap(string);
        }

        if (definition instanceof Map<?, ?> map) {
            return (Map<String, ?>) map;
        }

        return null;
    }
}
