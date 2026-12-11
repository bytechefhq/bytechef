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

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowMcpTools;
import com.bytechef.automation.configuration.tool.WorkspaceTools;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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

    private static final String CREATE_PROJECT_WORKFLOW_TOOL_NAME = "createProjectWorkflow";

    private static final Set<String> EXCLUDED_TOOL_NAMES = Set.of("getProjectStatus", "searchProjects");

    private static final Set<String> ENVIRONMENT_SCOPED_TOOL_NAMES = Set.of(
        "checkWorkflow", "createProjectWorkflow", "saveWorkflowTestConnection", "updateWorkflow");

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    McpServerToolCallbackContributor projectMcpContributor(
        ObjectProvider<ProjectTools> projectToolsProvider,
        ObjectProvider<ProjectWorkflowLifecycleTools> projectWorkflowLifecycleToolsProvider,
        ObjectProvider<ProjectWorkflowMcpTools> projectWorkflowMcpToolsProvider,
        ObjectProvider<WorkspaceTools> workspaceToolsProvider) {

        return () -> {
            List<Object> tools = new ArrayList<>();

            ProjectWorkflowMcpTools projectWorkflowMcpTools = projectWorkflowMcpToolsProvider.getIfAvailable();

            projectToolsProvider.ifAvailable(tools::add);
            projectWorkflowLifecycleToolsProvider.ifAvailable(tools::add);
            workspaceToolsProvider.ifAvailable(tools::add);

            if (tools.isEmpty()) {
                return List.of();
            }

            List<ToolCallback> toolCallbacks = new ArrayList<>();

            for (ToolCallback toolCallback : ToolCallbacks.from(tools.toArray())) {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                String name = toolDefinition.name();

                if (EXCLUDED_TOOL_NAMES.contains(name) ||
                    (projectWorkflowMcpTools != null && CREATE_PROJECT_WORKFLOW_TOOL_NAME.equals(name))) {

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
        };
    }
}
