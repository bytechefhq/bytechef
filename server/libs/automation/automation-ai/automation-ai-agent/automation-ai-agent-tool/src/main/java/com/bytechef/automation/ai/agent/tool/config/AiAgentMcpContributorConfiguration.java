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

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class AiAgentMcpContributorConfiguration {

    static final List<String> AI_AGENT_TOOL_NAMES = List.of(
        "listAiAgents", "getAiAgent", "createAiAgent", "updateAiAgent", "addAiAgentElement", "updateAiAgentElement",
        "deleteAiAgentElement", "addAiAgentChannel", "deleteAiAgentChannel", "searchAiAgentTools",
        "searchAiAgentReferences");

    private static final Set<String> WORKSPACE_SCOPED_AI_AGENT_TOOL_NAMES = Set.of(
        "listAiAgents", "createAiAgent", "searchAiAgentReferences");

    @Bean
    McpServerToolCallbackContributor aiAgentFlatCrudMcpContributor(
        ObjectProvider<AiAgentToolCallbacksFactory> aiAgentToolCallbacksFactoryProvider,
        WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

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
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.containsAll(AI_AGENT_TOOL_NAMES)) {
                    return List.of();
                }

                return List.of(aiAgentInstructions(toolNames));
            }
        };
    }

    static String buildAiAgentInstructions(Set<String> toolNames) {
        String text =
            """
                To have the server build an AI Agent: createProject (if needed) → buildAiAgent with a \
                plain-language instruction and the projectId for a new agent or the aiAgentId for an existing \
                one; it looks up tools and connections itself. buildAiAgent runs a server-side AI model and needs \
                an AI provider enabled""";

        if (toolNames.containsAll(AI_AGENT_TOOL_NAMES)) {
            return text + "; if it reports none, build the agent yourself with the agent tools.";
        }

        return text + ".";
    }

    private static String aiAgentInstructions(Set<String> toolNames) {
        String text =
            """
                To build an AI Agent (a chat-first automation that runs on a model instead of a hand-built \
                workflow) yourself, use the agent tools: listAiAgents and createAiAgent take a workspaceId; \
                getAiAgent and updateAiAgent (which also changes the settings) act on an agent by id; \
                addAiAgentElement and addAiAgentChannel take its agentId, while updateAiAgentElement, \
                deleteAiAgentElement and deleteAiAgentChannel take the elementId or channelId. \
                searchAiAgentTools finds the componentName, componentVersion and actionName of a TOOL element and \
                searchAiAgentReferences finds the referenceId of a skill or knowledge base. An agent's MODEL \
                element needs a connectionId""";

        if (toolNames.contains("listConnections")) {
            return text + "; find one with listConnections.";
        }

        return text + ".";
    }
}
