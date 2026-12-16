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

package com.bytechef.automation.ai.mcp.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.ai.mcp.tool.McpServerToolCallbacksFactory;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class McpServerAgentToolCallbackContributorConfiguration {

    @Bean
    public AgentToolCallbackContributor mcpServerAgentToolCallbackContributor(
        ObjectProvider<McpServerToolCallbacksFactory> mcpServerToolCallbacksFactoryProvider) {

        return scope -> {
            McpServerToolCallbacksFactory mcpServerToolCallbacksFactory =
                mcpServerToolCallbacksFactoryProvider.getIfAvailable();

            if (mcpServerToolCallbacksFactory == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB, AI_HUB_ASK -> ContributedToolCallback.of(
                    mcpServerToolCallbacksFactory.readToolCallbacks());
                default -> List.of();
            };
        };
    }
}
