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

package com.bytechef.automation.connection.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.connection.tool.ConnectionTools;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class WorkflowAuthoringMcpContributorConfiguration {

    private static final Set<String> EXCLUDED_AUTHORING_TOOL_NAMES = Set.of("validateTask");

    private static final String WORKFLOW_BUILD_INSTRUCTIONS_TOOL_NAME = "getWorkflowBuildInstructions";

    @Bean
    McpServerToolCallbackContributor workflowAuthoringMcpContributor(
        ObjectProvider<ComponentTools> componentToolsProvider, ObjectProvider<TaskTools> taskToolsProvider,
        ObjectProvider<WorkflowInstructionTools> workflowInstructionToolsProvider,
        ObjectProvider<ConnectionTools> connectionToolsProvider, WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.contains(WORKFLOW_BUILD_INSTRUCTIONS_TOOL_NAME)) {
                    return List.of();
                }

                return List.of(authoringInstructions(toolNames));
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                List<ToolCallback> toolCallbacks = new ArrayList<>();

                ComponentTools componentTools = componentToolsProvider.getIfAvailable();
                TaskTools taskTools = taskToolsProvider.getIfAvailable();
                WorkflowInstructionTools workflowInstructionTools = workflowInstructionToolsProvider.getIfAvailable();

                if (componentTools != null && taskTools != null && workflowInstructionTools != null) {
                    for (ToolCallback toolCallback : ToolCallbacks.from(
                        componentTools, taskTools, workflowInstructionTools)) {

                        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                        if (!EXCLUDED_AUTHORING_TOOL_NAMES.contains(toolDefinition.name())) {
                            toolCallbacks.add(toolCallback);
                        }
                    }
                }

                ConnectionTools connectionTools = connectionToolsProvider.getIfAvailable();

                if (connectionTools != null) {
                    for (ToolCallback toolCallback : ToolCallbacks.from(connectionTools)) {
                        toolCallbacks.add(new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade));
                    }
                }

                return toolCallbacks;
            }
        };
    }

    static String authoringInstructions(Set<String> names) {
        List<String> steps = new ArrayList<>();

        steps.add("getWorkflowBuildInstructions for the workflow definition format");

        List<String> lookups = new ArrayList<>();

        for (String lookup : List.of("searchComponents", "getActionDefinition", "searchTriggers",
            "getTriggerDefinition")) {

            if (names.contains(lookup)) {
                lookups.add(lookup);
            }
        }

        if (!lookups.isEmpty()) {
            steps.add("look up components, actions and triggers with " + String.join(", ", lookups));
        }

        steps.add("createProjectWorkflow to create an empty workflow in a project");

        steps.add("getWorkflow for the current version");

        steps.add(
            "updateWorkflow to save the definition; it is the authoritative check, so errors block the save: fix "
                + "every reported error and save again; warnings such as a missing connection are fixed after "
                + "saving");

        if (names.contains("listConnections") && names.contains("saveWorkflowTestConnection")) {
            steps.add("listConnections and saveWorkflowTestConnection to bind a connection to the workflow");
        }

        if (names.contains("publishProject")) {
            steps.add("publishProject");
        }

        return "To author a workflow yourself: createProject (if needed) → " + String.join(" → ", steps) + ".";
    }
}
