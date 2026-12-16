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

package com.bytechef.automation.knowledgebase.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.knowledgebase.tool.knowledgebase.KnowledgeBaseToolCallbacksFactory;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class KnowledgeBaseAgentToolCallbackContributorConfiguration {

    private static final Set<String> PINNED_TOOL_NAMES = Set.of(
        "addKnowledgeBaseDocument", "cloneKnowledgeBase", "createKnowledgeBase", "listKnowledgeBases",
        "queryKnowledgeBase", "updateKnowledgeBase");

    @Bean
    public AgentToolCallbackContributor knowledgeBaseAgentToolCallbackContributor(
        ObjectProvider<KnowledgeBaseToolCallbacksFactory> knowledgeBaseToolCallbacksFactoryProvider) {
        return scope -> {
            KnowledgeBaseToolCallbacksFactory knowledgeBaseToolCallbacksFactory =
                knowledgeBaseToolCallbacksFactoryProvider.getIfAvailable();

            if (knowledgeBaseToolCallbacksFactory == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB -> ContributedToolCallback.of(knowledgeBaseToolCallbacksFactory.writeToolCallbacks(),
                    PINNED_TOOL_NAMES, Set.of());
                case AI_HUB_ASK -> ContributedToolCallback.of(knowledgeBaseToolCallbacksFactory.readToolCallbacks(),
                    PINNED_TOOL_NAMES, Set.of());
                default -> List.of();
            };
        };
    }
}
