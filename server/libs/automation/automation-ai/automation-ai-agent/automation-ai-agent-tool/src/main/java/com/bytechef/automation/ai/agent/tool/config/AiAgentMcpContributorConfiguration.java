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

package com.bytechef.automation.ai.agent.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class AiAgentMcpContributorConfiguration {

    static final String AI_AGENT_VIEWER_URI = "ui://bytechef/ai-agent-viewer";

    private static final String GET_AI_AGENT_TOOL_NAME = "getAiAgent";

    private static final String AI_AGENT_INSTRUCTIONS = ToolInstructionsUtils.read("instructions_ai_agent_mcp.txt");

    private static final String BUILD_AI_AGENT_INSTRUCTIONS =
        ToolInstructionsUtils.read("instructions_build_ai_agent_mcp.txt");

    static final List<String> AI_AGENT_TOOL_NAMES = List.of(
        "listAiAgents", "getAiAgent", "createAiAgent", "updateAiAgent", "addAiAgentElement", "updateAiAgentElement",
        "deleteAiAgentElement", "addAiAgentChannel", "deleteAiAgentChannel", "searchAiAgentTools",
        "searchAiAgentReferences");

    private static final List<String> TOOL_PERMISSION_PARAMETER_NAMES = List.of(
        McpToolPermissions.TOOL_FILTER_TYPE, McpToolPermissions.READ_ONLY_TOOLS_PERMISSION,
        McpToolPermissions.WRITE_TOOLS_PERMISSION, McpToolPermissions.TOOL_PERMISSIONS);

    private static final Set<String> WORKSPACE_SCOPED_AI_AGENT_TOOL_NAMES = Set.of(
        "listAiAgents", "createAiAgent", "searchAiAgentReferences");

    @Bean
    McpServerToolCallbackContributor aiAgentFlatCrudMcpContributor(
        ObjectProvider<AiAgentToolCallbacksFactory> aiAgentToolCallbacksFactoryProvider,
        WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.AI_AGENTS;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                AiAgentToolCallbacksFactory aiAgentToolCallbacksFactory = aiAgentToolCallbacksFactoryProvider
                    .getIfAvailable();

                if (aiAgentToolCallbacksFactory == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : aiAgentToolCallbacksFactory.writeToolCallbacks()) {
                    String name = toolCallback.getToolDefinition()
                        .name();

                    toolCallbacks.add(
                        WORKSPACE_SCOPED_AI_AGENT_TOOL_NAMES.contains(name)
                            ? new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade)
                            : toolCallback);
                }

                return toolCallbacks;
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    GET_AI_AGENT_TOOL_NAME,
                    new McpAppUiDescriptor(
                        AI_AGENT_VIEWER_URI, "ByteChef AI Agent Viewer",
                        "Read-only AI agent configuration rendered while AI agents are read via MCP tools",
                        "getAiAgent shows an AI agent's model, instructions, channels, tools, skills and knowledge " +
                            "bases by its id (listAiAgents finds the id)",
                        AiAgentMcpContributorConfiguration::shapeAiAgent));
            }

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.containsAll(AI_AGENT_TOOL_NAMES)) {
                    return List.of();
                }

                return List.of(aiAgentInstructions(toolNames));
            }
        };
    }

    static String buildAiAgentInstructions(Set<String> toolNames) {
        if (toolNames.containsAll(AI_AGENT_TOOL_NAMES)) {
            return BUILD_AI_AGENT_INSTRUCTIONS + "; if it reports none, build the agent yourself with the agent tools.";
        }

        return BUILD_AI_AGENT_INSTRUCTIONS + ".";
    }

    private static String aiAgentInstructions(Set<String> toolNames) {
        if (toolNames.contains("listConnections")) {
            return AI_AGENT_INSTRUCTIONS + "; find one with listConnections.";
        }

        return AI_AGENT_INSTRUCTIONS + ".";
    }

    static @Nullable Map<String, Object> shapeAiAgent(String resultText) {
        Map<String, ?> result = JsonUtils.readMap(resultText);

        if (result.containsKey("error") || !(result.get("name") instanceof String) ||
            !(result.get("elements") instanceof List<?> elements)) {

            return null;
        }

        Map<String, Object> structuredContent = new LinkedHashMap<>();

        structuredContent.put("id", result.get("id"));
        structuredContent.put("name", result.get("name"));
        structuredContent.put("title", result.get("title"));
        structuredContent.put("description", result.get("description"));
        structuredContent.put("instructions", result.get("instructions"));
        structuredContent.put("lastPublishedVersion", result.get("lastPublishedVersion"));
        structuredContent.put("unpublishedChanges", result.get("unpublishedChanges"));
        structuredContent.put("channels", toChannels(result.get("channels")));

        List<Map<String, Object>> tools = new ArrayList<>();
        List<Map<String, Object>> skills = new ArrayList<>();
        List<Map<String, Object>> knowledgeBases = new ArrayList<>();
        List<Map<String, Object>> subAgents = new ArrayList<>();

        boolean approvalGate = false;
        boolean approvalTool = false;
        boolean chatMemory = false;

        for (Object element : elements) {
            if (!(element instanceof Map<?, ?> elementMap)) {
                continue;
            }

            Object kind = elementMap.get("kind");
            Map<?, ?> parameters = elementMap.get("parameters") instanceof Map<?, ?> map ? map : Map.of();

            switch (kind instanceof String string ? string : "") {
                case AiAgentElement.KIND_MODEL -> structuredContent.put("model", toModel(parameters));
                case AiAgentElement.KIND_TOOL -> tools.add(toTool(elementMap, parameters));
                case AiAgentElement.KIND_SKILL -> skills.add(toReference(elementMap));
                case AiAgentElement.KIND_KNOWLEDGE_BASE -> knowledgeBases.add(toReference(elementMap));
                case AiAgentElement.KIND_SUB_AGENT -> subAgents.add(toReference(elementMap));
                case AiAgentElement.KIND_CHAT_MEMORY -> chatMemory = true;
                case AiAgentElement.KIND_APPROVAL_GATE -> approvalGate = true;
                case AiAgentElement.KIND_APPROVAL_TOOL -> approvalTool = true;
                default -> {
                }
            }
        }

        structuredContent.put("tools", tools);
        structuredContent.put("skills", skills);
        structuredContent.put("knowledgeBases", knowledgeBases);
        structuredContent.put("subAgents", subAgents);
        structuredContent.put("chatMemory", chatMemory);
        structuredContent.put("approvalGate", approvalGate);
        structuredContent.put("approvalTool", approvalTool);

        return structuredContent;
    }

    private static List<Map<String, Object>> toChannels(@Nullable Object channels) {
        List<Map<String, Object>> channelMaps = new ArrayList<>();

        if (channels instanceof List<?> channelList) {
            for (Object channel : channelList) {
                if (channel instanceof Map<?, ?> channelMap) {
                    Map<String, Object> shapedChannel = new LinkedHashMap<>();

                    shapedChannel.put("id", channelMap.get("id"));
                    shapedChannel.put("channelType", channelMap.get("channelType"));

                    channelMaps.add(shapedChannel);
                }
            }
        }

        return channelMaps;
    }

    private static Map<String, Object> toModel(Map<?, ?> parameters) {
        Map<String, Object> model = new LinkedHashMap<>();

        model.put("provider", parameters.get("provider"));
        model.put("model", parameters.get("model"));

        return model;
    }

    private static Map<String, Object> toReference(Map<?, ?> element) {
        Map<String, Object> reference = new LinkedHashMap<>();

        reference.put("id", element.get("id"));
        reference.put("referenceId", element.get("referenceId"));

        return reference;
    }

    private static Map<String, Object> toTool(Map<?, ?> element, Map<?, ?> parameters) {
        Map<String, Object> tool = new LinkedHashMap<>();

        tool.put("id", element.get("id"));
        tool.put("componentName", parameters.get("componentName"));
        tool.put("actionName", parameters.get("actionName"));
        tool.put("requiresApproval", Boolean.TRUE.equals(parameters.get("requiresApproval")));

        Map<String, Object> toolPermissions = toToolPermissions(parameters.get("parameters"));

        if (!toolPermissions.isEmpty()) {
            tool.put("toolPermissions", toolPermissions);
        }

        return tool;
    }

    private static Map<String, Object> toToolPermissions(@Nullable Object toolParameters) {
        Map<String, Object> toolPermissions = new LinkedHashMap<>();

        if (!(toolParameters instanceof Map<?, ?> toolParameterMap) ||
            !McpToolPermissions.PERMISSIONS.equals(toolParameterMap.get(McpToolPermissions.TOOL_FILTER_TYPE))) {

            return toolPermissions;
        }

        for (String name : TOOL_PERMISSION_PARAMETER_NAMES) {
            Object value = toolParameterMap.get(name);

            if (value != null) {
                toolPermissions.put(name, value);
            }
        }

        return toolPermissions;
    }
}
