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

import com.bytechef.ai.copilot.tool.InteractivePickerToolCallbacks;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class InteractivePickerAgentToolCallbackContributorConfiguration {

    private static final Set<String> ASK_PINNED_TOOL_NAMES = Set.of("askUserQuestion");

    private static final Set<String> BUILD_PINNED_TOOL_NAMES = Set.of(
        "askUserQuestion", "createConnection", "listConnectionsForComponent", "selectClusterElementPropertyOption",
        "selectConnection", "selectPropertyOption", "selectTriggerPropertyOption");

    @Bean
    public AgentToolCallbackContributor interactivePickerAgentToolCallbackContributor(
        ObjectProvider<InteractivePickerToolCallbacks> interactivePickerToolCallbacksProvider) {

        return scope -> {
            InteractivePickerToolCallbacks interactivePickerToolCallbacks =
                interactivePickerToolCallbacksProvider.getIfAvailable();

            if (interactivePickerToolCallbacks == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB -> ContributedToolCallback.of(
                    interactivePickerToolCallbacks.write(), BUILD_PINNED_TOOL_NAMES, Set.of());
                case AI_HUB_ASK -> ContributedToolCallback.of(
                    interactivePickerToolCallbacks.read(), ASK_PINNED_TOOL_NAMES, Set.of());
                default -> List.of();
            };
        };
    }
}
