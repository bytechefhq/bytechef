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

package com.bytechef.platform.component.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.platform.component.tool.ComponentTools;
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
public class ComponentAgentToolCallbackContributorConfiguration {

    private static final Set<String> COMPONENT_DEFINITION_TOOL_NAMES = Set.of(
        "getAction", "getClusterElement", "getTrigger");

    @Bean
    public AgentToolCallbackContributor componentAgentToolCallbackContributor(
        ObjectProvider<ComponentTools> componentToolsProvider) {

        return scope -> {
            if (scope != AgentToolScope.AI_HUB && scope != AgentToolScope.AI_HUB_ASK) {
                return List.of();
            }

            ComponentTools componentTools = componentToolsProvider.getIfAvailable();

            if (componentTools == null) {
                return List.of();
            }

            List<ToolCallback> toolCallbacks = new ArrayList<>();

            for (ToolCallback toolCallback : ToolCallbacks.from(componentTools)) {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                if (COMPONENT_DEFINITION_TOOL_NAMES.contains(toolDefinition.name())) {
                    toolCallbacks.add(toolCallback);
                }
            }

            return ContributedToolCallback.of(toolCallbacks);
        };
    }
}
