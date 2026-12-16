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

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class AiAgentAgentToolCallbackContributorConfiguration {

    private static final Set<String> PINNED_TOOL_NAMES = Set.of(
        "addAiAgentChannel", "addAiAgentElement", "createAiAgent", "getAiAgent", "listAiAgents",
        "searchAiAgentReferences", "searchAiAgentTools", "updateAiAgent", "updateAiAgentElement");

    private static final Set<String> WORKFLOW_BUILDER_TOOL_NAMES = Set.of("listAiAgents");

    @Bean
    public AgentToolCallbackContributor aiAgentAgentToolCallbackContributor(
        ObjectProvider<AiAgentToolCallbacksFactory> aiAgentToolCallbacksFactoryProvider) {
        return scope -> {
            AiAgentToolCallbacksFactory aiAgentToolCallbacksFactory =
                aiAgentToolCallbacksFactoryProvider.getIfAvailable();

            if (aiAgentToolCallbacksFactory == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB -> ContributedToolCallback.of(aiAgentToolCallbacksFactory.writeToolCallbacks(),
                    PINNED_TOOL_NAMES, Set.of());
                case AI_HUB_ASK -> ContributedToolCallback.of(aiAgentToolCallbacksFactory.readToolCallbacks(),
                    PINNED_TOOL_NAMES, Set.of());
                case WORKFLOW_BUILDER -> ContributedToolCallback.of(
                    getWorkflowBuilderToolCallbacks(aiAgentToolCallbacksFactory));
                default -> List.of();
            };
        };
    }

    private static List<ToolCallback> getWorkflowBuilderToolCallbacks(
        AiAgentToolCallbacksFactory aiAgentToolCallbacksFactory) {

        return aiAgentToolCallbacksFactory.readToolCallbacks()
            .stream()
            .filter(AiAgentAgentToolCallbackContributorConfiguration::isWorkflowBuilderTool)
            .toList();
    }

    private static boolean isWorkflowBuilderTool(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return WORKFLOW_BUILDER_TOOL_NAMES.contains(toolDefinition.name());
    }
}
