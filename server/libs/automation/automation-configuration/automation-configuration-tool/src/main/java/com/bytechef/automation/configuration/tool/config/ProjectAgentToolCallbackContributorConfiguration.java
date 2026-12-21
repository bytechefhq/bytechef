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

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.configuration.tool.DeploymentToolCallbacksFactory;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.ReadProjectTools;
import com.bytechef.automation.configuration.tool.ReadProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.WorkflowTestTools;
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
public class ProjectAgentToolCallbackContributorConfiguration {

    private static final Set<String> APPROVAL_REQUIRED_TOOL_NAMES = Set.of(
        "createProjectDeployment", "deleteProject", "deleteProjectDeployment", "deleteWorkflow", "promoteWorkflow",
        "publishProject", "rollbackProjectDeployment", "testWorkflow", "toggleProjectDeployment",
        "updateProjectDeployment", "updateProjectDeploymentWorkflow");

    private static final Set<String> PINNED_TOOL_NAMES = Set.of(
        "checkWorkflow", "createProject", "createProjectWorkflow", "getWorkflow", "listProjects", "listWorkflows",
        "saveWorkflowTestConnection", "searchWorkflows");

    private static final String UPDATE_WORKFLOW_TOOL_NAME = "updateWorkflow";

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public AgentToolCallbackContributor projectAgentToolCallbackContributor(
        ObjectProvider<ReadProjectTools> readProjectToolsProvider,
        ObjectProvider<ReadProjectWorkflowTools> readProjectWorkflowToolsProvider,
        ObjectProvider<ProjectTools> projectToolsProvider,
        ObjectProvider<ProjectWorkflowLifecycleTools> projectWorkflowLifecycleToolsProvider,
        ObjectProvider<DeploymentToolCallbacksFactory> deploymentToolCallbacksFactoryProvider,
        ObjectProvider<WorkflowTestTools> workflowTestToolsProvider) {

        return scope -> switch (scope) {
            case AI_HUB -> {
                List<ToolCallback> toolCallbacks = new ArrayList<>(
                    toolCallbacks(projectToolsProvider, projectWorkflowLifecycleToolsProvider,
                        workflowTestToolsProvider));

                DeploymentToolCallbacksFactory deploymentToolCallbacksFactory =
                    deploymentToolCallbacksFactoryProvider.getIfAvailable();

                if (deploymentToolCallbacksFactory != null) {
                    toolCallbacks.addAll(deploymentToolCallbacksFactory.writeToolCallbacks());
                }

                yield ContributedToolCallback.of(toolCallbacks, PINNED_TOOL_NAMES, APPROVAL_REQUIRED_TOOL_NAMES);
            }
            case AI_HUB_ASK -> {
                List<ToolCallback> toolCallbacks = new ArrayList<>(
                    toolCallbacks(readProjectToolsProvider, readProjectWorkflowToolsProvider));

                DeploymentToolCallbacksFactory deploymentToolCallbacksFactory =
                    deploymentToolCallbacksFactoryProvider.getIfAvailable();

                if (deploymentToolCallbacksFactory != null) {
                    toolCallbacks.addAll(deploymentToolCallbacksFactory.readToolCallbacks());
                }

                yield ContributedToolCallback.of(toolCallbacks, PINNED_TOOL_NAMES, APPROVAL_REQUIRED_TOOL_NAMES);
            }
            default -> List.of();
        };
    }

    private static List<ToolCallback> toolCallbacks(ObjectProvider<?>... toolsProviders) {
        List<Object> tools = new ArrayList<>();

        for (ObjectProvider<?> toolsProvider : toolsProviders) {
            addIfAvailable(tools, toolsProvider);
        }

        if (tools.isEmpty()) {
            return List.of();
        }

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (ToolCallback toolCallback : ToolCallbacks.from(tools.toArray())) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            if (!UPDATE_WORKFLOW_TOOL_NAME.equals(toolDefinition.name())) {
                toolCallbacks.add(toolCallback);
            }
        }

        return toolCallbacks;
    }

    private static void addIfAvailable(List<Object> tools, ObjectProvider<?> toolsProvider) {
        Object tool = toolsProvider.getIfAvailable();

        if (tool != null) {
            tools.add(tool);
        }
    }
}
