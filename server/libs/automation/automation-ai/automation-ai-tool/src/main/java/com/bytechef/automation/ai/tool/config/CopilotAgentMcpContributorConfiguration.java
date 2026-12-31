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

package com.bytechef.automation.ai.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ai.tool.ask.SubAgentQuestionRenderer;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.automation.ai.tool.WorkspaceScopedSubAgentToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.workflow.WorkflowKindChecker;
import com.bytechef.platform.ai.skill.tool.ReadSkillsTools;
import com.bytechef.platform.constant.PlatformType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class CopilotAgentMcpContributorConfiguration {

    private static final Map<String, ManagementMcpToolArea> TOOL_AREAS = Map.ofEntries(
        Map.entry("buildAiAgent", ManagementMcpToolArea.AI_AGENTS),
        Map.entry("buildCustomComponent", ManagementMcpToolArea.CUSTOM_COMPONENTS),
        Map.entry("configureMcpServer", ManagementMcpToolArea.MCP_AND_A2A_SERVERS));

    private static final String AGENT_TOOLS_INSTRUCTIONS =
        ToolInstructionsUtils.read("instructions_agent_tools_mcp.txt");

    private static final String BUILD_WORKFLOW_TOOL_NAME = "buildWorkflow";

    @Bean
    McpServerToolCallbackContributor copilotAgentToolCallbackContributor(
        ObjectProvider<ReadSkillsTools> readSkillsToolsProvider, AgentToolCatalog agentToolCatalog,
        ObjectProvider<WorkflowKindChecker> workflowKindCheckerProvider, WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea(String toolName) {
                return TOOL_AREAS.getOrDefault(toolName, ManagementMcpToolArea.CORE);
            }

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return hasDefinition(toolName, AgentToolDefinition::embedded) ? Set.of(PlatformType.EMBEDDED)
                    : Set.of(PlatformType.AUTOMATION);
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return hasDefinition(toolName, AgentToolDefinition::adminRequired);
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                List<ToolCallback> toolCallbacks = new ArrayList<>();
                List<WorkflowKindChecker> workflowKindCheckers = workflowKindCheckerProvider.orderedStream()
                    .toList();

                readSkillsToolsProvider.ifAvailable(
                    readSkillsTools -> toolCallbacks.addAll(List.of(ToolCallbacks.from(readSkillsTools))));

                toolCallbacks.addAll(
                    agentToolCatalog.getByScope(
                        AgentToolScope.MANAGEMENT_MCP, AgentToolVariant.BUILD,
                        (chatClient, definition) -> chatClient,
                        (toolCallback, definition) -> definition.workspaceScoped()
                            ? new WorkspaceScopedSubAgentToolCallback(
                                toolCallback, workspaceFacade,
                                BUILD_WORKFLOW_TOOL_NAME.equals(definition.name()) ? workflowKindCheckers : List.of())
                            : new EnvironmentScopedToolCallback(toolCallback),
                        SubAgentQuestionRenderer.PLAIN_TEXT));

                return toolCallbacks;
            }

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                List<AgentToolDefinition> servedDefinitions = agentToolCatalog
                    .getDefinitions(AgentToolScope.MANAGEMENT_MCP)
                    .stream()
                    .filter(definition -> toolNames.contains(definition.name()))
                    .toList();

                if (servedDefinitions.isEmpty()) {
                    return List.of();
                }

                List<String> instructions = new ArrayList<>();

                instructions.add(agentToolsInstructions(servedDefinitions));

                for (AgentToolDefinition definition : servedDefinitions) {
                    String definitionInstructions = definition.instructions(toolNames);

                    if (definitionInstructions != null) {
                        instructions.add(definitionInstructions);
                    }
                }

                return instructions;
            }

            private boolean hasDefinition(String toolName, Predicate<AgentToolDefinition> definitionPredicate) {
                return agentToolCatalog.getDefinitions(AgentToolScope.MANAGEMENT_MCP)
                    .stream()
                    .filter(definition -> toolName.equals(definition.name()))
                    .anyMatch(definitionPredicate);
            }
        };
    }

    private static String agentToolsInstructions(List<AgentToolDefinition> definitions) {
        String names = definitions.stream()
            .map(AgentToolDefinition::name)
            .collect(Collectors.joining(", "));

        return AGENT_TOOLS_INSTRUCTIONS.formatted(names);
    }
}
