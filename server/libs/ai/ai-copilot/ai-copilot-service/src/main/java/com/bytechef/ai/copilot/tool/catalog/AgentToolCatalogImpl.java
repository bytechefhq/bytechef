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

package com.bytechef.ai.copilot.tool.catalog;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.advisor.BuildingRulesAdvisor;
import com.bytechef.ai.tool.ask.SubAgentAskRelay;
import com.bytechef.ai.tool.ask.SubAgentAskRelayToolCallback;
import com.bytechef.ai.tool.ask.SubAgentQuestionRenderer;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.rule.BuildingRulePromptProvider;
import com.bytechef.ai.tool.rule.BuildingRuleToolCallbacks;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class AgentToolCatalogImpl implements AgentToolCatalog {

    private final List<AgentToolDefinition> definitions;
    private final @Nullable SubAgentAskRelay askRelay;
    private final @Nullable BuildingRulePromptProvider buildingRulePromptProvider;
    private final @Nullable BuildingRuleToolCallbacks buildingRuleToolCallbacks;

    public AgentToolCatalogImpl(ObjectProvider<AgentToolContributor> contributors) {
        this(contributors, null, null, (SubAgentAskRelay) null);
    }

    @Autowired
    public AgentToolCatalogImpl(
        ObjectProvider<AgentToolContributor> contributors, ObjectProvider<SubAgentAskRelay> askRelayProvider,
        ObjectProvider<BuildingRulePromptProvider> buildingRulePromptProviderProvider,
        ObjectProvider<BuildingRuleToolCallbacks> buildingRuleToolCallbacksProvider) {

        this(
            contributors, buildingRulePromptProviderProvider.getIfAvailable(),
            buildingRuleToolCallbacksProvider.getIfAvailable(), askRelayProvider.getIfAvailable());
    }

    private AgentToolCatalogImpl(
        ObjectProvider<AgentToolContributor> contributors,
        @Nullable BuildingRulePromptProvider buildingRulePromptProvider,
        @Nullable BuildingRuleToolCallbacks buildingRuleToolCallbacks, @Nullable SubAgentAskRelay askRelay) {

        this.definitions = contributors.orderedStream()
            .flatMap(contributor -> contributor.getAgentToolDefinitions()
                .stream())
            .toList();
        this.askRelay = askRelay;
        this.buildingRulePromptProvider = buildingRulePromptProvider;
        this.buildingRuleToolCallbacks = buildingRuleToolCallbacks;
    }

    @Override
    public List<ToolCallback> getByScope(
        AgentToolScope scope,
        AgentToolVariant variant,
        BiFunction<ChatClient, AgentToolDefinition, ChatClient> chatClientDecorator,
        BiFunction<ToolCallback, AgentToolDefinition, ToolCallback> callbackDecorator) {

        return getByScope(scope, variant, chatClientDecorator, callbackDecorator, SubAgentQuestionRenderer.JSON);
    }

    @Override
    public List<ToolCallback> getByScope(
        AgentToolScope scope,
        AgentToolVariant variant,
        BiFunction<ChatClient, AgentToolDefinition, ChatClient> chatClientDecorator,
        BiFunction<ToolCallback, AgentToolDefinition, ToolCallback> callbackDecorator,
        SubAgentQuestionRenderer questionRenderer) {

        return buildToolCallbacks(
            getDefinitions(scope), variant, chatClientDecorator, callbackDecorator, questionRenderer);
    }

    @Override
    public List<AgentToolDefinition> getDefinitions(AgentToolScope scope) {
        return definitions.stream()
            .filter(definition -> definition.scopes()
                .contains(scope))
            .toList();
    }

    private List<ToolCallback> buildToolCallbacks(
        List<AgentToolDefinition> candidateDefinitions,
        AgentToolVariant variant,
        BiFunction<ChatClient, AgentToolDefinition, ChatClient> chatClientDecorator,
        BiFunction<ToolCallback, AgentToolDefinition, ToolCallback> callbackDecorator,
        SubAgentQuestionRenderer questionRenderer) {

        return candidateDefinitions.stream()
            .map(
                definition -> buildToolCallback(
                    definition, variant, chatClientDecorator, callbackDecorator, questionRenderer))
            .filter(Objects::nonNull)
            .toList();
    }

    @Nullable
    private ToolCallback buildToolCallback(
        AgentToolDefinition definition,
        AgentToolVariant variant,
        BiFunction<ChatClient, AgentToolDefinition, ChatClient> chatClientDecorator,
        BiFunction<ToolCallback, AgentToolDefinition, ToolCallback> callbackDecorator,
        SubAgentQuestionRenderer questionRenderer) {

        AgentToolChatClientFactory rawChatClientFactory = definition.chatClientFactory(variant);

        if (rawChatClientFactory == null) {
            return null;
        }

        boolean askCapable = definition.askCapable();

        AgentToolChatClientFactory decoratedChatClientFactory =
            chatModel -> chatClientDecorator.apply(
                withBuildingRules(withAskTool(rawChatClientFactory.get(chatModel), askCapable)), definition);

        ToolCallback toolCallback = definition.create(decoratedChatClientFactory);

        return callbackDecorator.apply(withAskRelay(toolCallback, questionRenderer, askCapable), definition);
    }

    private ChatClient withAskTool(ChatClient chatClient, boolean askCapable) {
        if (askRelay == null || !askCapable) {
            return chatClient;
        }

        return chatClient.mutate()
            .defaultTools(askRelay.askUserQuestionToolCallback())
            .build();
    }

    private ChatClient withBuildingRules(ChatClient chatClient) {
        if (buildingRulePromptProvider == null || buildingRuleToolCallbacks == null) {
            return chatClient;
        }

        List<ToolCallback> toolCallbacks = buildingRuleToolCallbacks.getSubAgentToolCallbacks();

        return chatClient.mutate()
            .defaultAdvisors(new BuildingRulesAdvisor(buildingRulePromptProvider))
            .defaultTools(toolCallbacks.toArray())
            .build();
    }

    private ToolCallback withAskRelay(
        ToolCallback toolCallback, SubAgentQuestionRenderer questionRenderer, boolean askCapable) {

        if (askRelay == null || !askCapable) {
            return toolCallback;
        }

        return new SubAgentAskRelayToolCallback(toolCallback, askRelay, questionRenderer);
    }
}
