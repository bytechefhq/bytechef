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

import com.bytechef.ai.copilot.tool.ToolStateVisibilityMetrics;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceConnectionScopedToolCallback;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.connection.tool.ConnectionTools;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.LookupClusterElementPropertyOptionsToolCallback;
import com.bytechef.platform.component.tool.LookupComponentPropertyOptionsToolCallback;
import com.bytechef.platform.component.tool.PropertyOptionsResolver;
import com.bytechef.platform.component.tool.ScopedConnectionGuard;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.constant.PlatformType;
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
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * @author Ivica Cardic
 */
@Configuration
public class WorkflowAuthoringMcpContributorConfiguration {

    private static final Set<String> EXCLUDED_AUTHORING_TOOL_NAMES = Set.of("validateTask");

    private static final String WORKFLOW_BUILD_INSTRUCTIONS_TOOL_NAME = "getWorkflowBuildInstructions";

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 1)
    McpServerToolCallbackContributor workflowAuthoringMcpContributor(
        ObjectProvider<ComponentTools> componentToolsProvider, ObjectProvider<TaskTools> taskToolsProvider,
        ObjectProvider<WorkflowInstructionTools> workflowInstructionToolsProvider,
        ObjectProvider<ConnectionTools> connectionToolsProvider,
        ObjectProvider<ActionDefinitionService> actionDefinitionServiceProvider,
        ObjectProvider<ActionDefinitionFacade> actionDefinitionFacadeProvider,
        ObjectProvider<ClusterElementDefinitionService> clusterElementDefinitionServiceProvider,
        ObjectProvider<ClusterElementDefinitionFacade> clusterElementDefinitionFacadeProvider,
        ObjectProvider<TriggerDefinitionService> triggerDefinitionServiceProvider,
        ObjectProvider<TriggerDefinitionFacade> triggerDefinitionFacadeProvider,
        ObjectProvider<PropertyOptionsResolver> propertyOptionsResolverProvider,
        ObjectProvider<ScopedConnectionGuard> scopedConnectionGuardProvider,
        ObjectProvider<WorkspaceConnectionFacade> workspaceConnectionFacadeProvider, WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                ComponentTools componentTools = componentToolsProvider.getIfAvailable();
                TaskTools taskTools = taskToolsProvider.getIfAvailable();
                WorkflowInstructionTools workflowInstructionTools = workflowInstructionToolsProvider.getIfAvailable();

                if (componentTools == null || taskTools == null || workflowInstructionTools == null) {
                    return Set.of(PlatformType.AUTOMATION);
                }

                for (ToolCallback toolCallback : ToolCallbacks.from(
                    componentTools, taskTools, workflowInstructionTools)) {

                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    if (toolName.equals(toolDefinition.name())) {
                        return Set.of(PlatformType.AUTOMATION, PlatformType.EMBEDDED);
                    }
                }

                return Set.of(PlatformType.AUTOMATION);
            }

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

                ActionDefinitionService actionDefinitionService = actionDefinitionServiceProvider.getIfAvailable();
                ActionDefinitionFacade actionDefinitionFacade = actionDefinitionFacadeProvider.getIfAvailable();
                TriggerDefinitionService triggerDefinitionService = triggerDefinitionServiceProvider.getIfAvailable();
                TriggerDefinitionFacade triggerDefinitionFacade = triggerDefinitionFacadeProvider.getIfAvailable();
                PropertyOptionsResolver propertyOptionsResolver = propertyOptionsResolverProvider.getIfAvailable();
                ScopedConnectionGuard scopedConnectionGuard = scopedConnectionGuardProvider.getIfAvailable();
                WorkspaceConnectionFacade workspaceConnectionFacade =
                    workspaceConnectionFacadeProvider.getIfAvailable();

                if (actionDefinitionService != null && actionDefinitionFacade != null
                    && triggerDefinitionService != null &&
                    triggerDefinitionFacade != null && propertyOptionsResolver != null && scopedConnectionGuard != null
                    &&
                    workspaceConnectionFacade != null) {

                    ToolCallback lookupToolCallback = new LookupComponentPropertyOptionsToolCallback(
                        actionDefinitionService, actionDefinitionFacade, triggerDefinitionService,
                        triggerDefinitionFacade,
                        propertyOptionsResolver, ToolStateVisibilityMetrics.NOOP, scopedConnectionGuard);

                    toolCallbacks.add(
                        new WorkspaceScopedFlatToolCallback(
                            new WorkspaceConnectionScopedToolCallback(lookupToolCallback, workspaceConnectionFacade),
                            workspaceFacade));
                }

                ClusterElementDefinitionService clusterElementDefinitionService =
                    clusterElementDefinitionServiceProvider.getIfAvailable();
                ClusterElementDefinitionFacade clusterElementDefinitionFacade =
                    clusterElementDefinitionFacadeProvider.getIfAvailable();

                if (clusterElementDefinitionService != null && clusterElementDefinitionFacade != null
                    && propertyOptionsResolver != null && scopedConnectionGuard != null
                    && workspaceConnectionFacade != null) {

                    ToolCallback lookupClusterElementToolCallback =
                        new LookupClusterElementPropertyOptionsToolCallback(
                            clusterElementDefinitionService, clusterElementDefinitionFacade, propertyOptionsResolver,
                            ToolStateVisibilityMetrics.NOOP, scopedConnectionGuard);

                    toolCallbacks.add(
                        new WorkspaceScopedFlatToolCallback(
                            new WorkspaceConnectionScopedToolCallback(
                                lookupClusterElementToolCallback, workspaceConnectionFacade),
                            workspaceFacade));
                }

                return toolCallbacks;
            }
        };
    }

    static String authoringInstructions(Set<String> names) {
        List<String> steps = new ArrayList<>();

        steps.add("getWorkflowBuildInstructions for the workflow definition format");

        if (names.contains("getClusterElementsInstructions")) {
            steps.add(
                "getClusterElementsInstructions before you add an AI Agent, or a Spring Agent for several agents that "
                    +
                    "work together in one task");
        }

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

        if (names.contains("lookupPropertyOptions")) {
            steps.add(
                "lookupPropertyOptions for the real options of a property whose definition shows lookupRequired "
                    + "(pass the connectionId of one of the workspace's connections when the component needs one)");
        }

        if (names.contains("lookupClusterElementPropertyOptions")) {
            steps.add("lookupClusterElementPropertyOptions for the same on a cluster element, such as an agent's tool");
        }

        steps.add(
            "createProjectWorkflow with the complete definition to create the workflow in a project; it is the "
                + "authoritative check, so errors block the save: fix every reported error and call it again");

        steps.add("getWorkflow for the current version of a saved workflow");

        steps.add(
            "updateWorkflow to save a change, with the same checks: operations to set or delete parameters of "
                + "existing nodes and to add, replace or remove tasks and cluster elements, without the definition, and the whole "
                + "definition for anything else; "
                + "warnings such as a missing connection are fixed after saving");

        if (names.contains("saveWorkflowNodeSampleOutput")) {
            steps.add(
                "saveWorkflowNodeSampleOutput for a webhook trigger, script or HTTP client node whose fields are "
                    + "reported as possibly missing, so the editor knows its output before a test run");
        }

        if (names.contains("listConnections") && names.contains("saveWorkflowTestConnection")) {
            steps.add("listConnections and saveWorkflowTestConnection to bind a connection to the workflow");
        }

        if (names.contains("publishProject")) {
            steps.add("publishProject");
        }

        return "To author a workflow yourself: createProject (if needed) → " + String.join(" → ", steps) + ".";
    }
}
