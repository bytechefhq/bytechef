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
import com.bytechef.platform.component.tool.TaskTools;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class ComponentAgentToolCallbackContributorConfiguration {

    @Bean
    public AgentToolCallbackContributor componentAgentToolCallbackContributor(
        ObjectProvider<ComponentTools> componentToolsProvider,
        ObjectProvider<TaskTools> taskToolsProvider) {

        return scope -> {
            if (scope != AgentToolScope.AI_HUB && scope != AgentToolScope.AI_HUB_ASK) {
                return List.of();
            }

            List<Object> tools = new ArrayList<>();

            addIfAvailable(tools, componentToolsProvider);
            addIfAvailable(tools, taskToolsProvider);

            if (tools.isEmpty()) {
                return List.of();
            }

            return ContributedToolCallback.of(List.of(ToolCallbacks.from(tools.toArray())));
        };
    }

    private static void addIfAvailable(List<Object> tools, ObjectProvider<?> toolsProvider) {
        Object tool = toolsProvider.getIfAvailable();

        if (tool != null) {
            tools.add(tool);
        }
    }
}
