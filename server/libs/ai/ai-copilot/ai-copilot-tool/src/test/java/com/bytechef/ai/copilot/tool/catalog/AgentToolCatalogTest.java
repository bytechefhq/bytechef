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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class AgentToolCatalogTest {

    @Test
    void testGetByNamesSkipsDefinitionWithNoFactoryForVariant() {
        FakeAgentToolDefinition projectWorkflowAgent = buildDefinition("buildWorkflow", mock(ChatClient.class));
        FakeAgentToolDefinition mcpAgent = buildDefinition("mcp_agent", mock(ChatClient.class));
        FakeAgentToolDefinition unavailableAgent = new FakeAgentToolDefinition("importWorkflow", Map.of());

        AgentToolCatalog catalog = catalogOf(projectWorkflowAgent, mcpAgent, unavailableAgent);

        List<ToolCallback> toolCallbacks = catalog.getByNames(
            Set.of(projectWorkflowAgent.name, mcpAgent.name, unavailableAgent.name), AgentToolVariant.BUILD,
            identityChatClientDecorator(), identityToolCallbackDecorator());

        assertThat(toolCallbacks).containsExactly(projectWorkflowAgent.toolCallback, mcpAgent.toolCallback);
    }

    @Test
    void testGetByNamesReturnsOnlyTheMatchingDefinition() {
        FakeAgentToolDefinition projectWorkflowAgent = buildDefinition("buildWorkflow", mock(ChatClient.class));
        FakeAgentToolDefinition mcpAgent = buildDefinition("mcp_agent", mock(ChatClient.class));
        FakeAgentToolDefinition converterAgent = buildDefinition("importWorkflow", mock(ChatClient.class));

        AgentToolCatalog catalog = catalogOf(projectWorkflowAgent, mcpAgent, converterAgent);

        List<ToolCallback> toolCallbacks = catalog.getByNames(
            Set.of(mcpAgent.name), AgentToolVariant.BUILD,
            identityChatClientDecorator(), identityToolCallbackDecorator());

        assertThat(toolCallbacks).containsExactly(mcpAgent.toolCallback);
    }

    @Test
    void testDecoratorsAreInvokedWithTheMatchingDefinition() {
        FakeAgentToolDefinition projectWorkflowAgent = buildDefinition("buildWorkflow", mock(ChatClient.class));

        AgentToolCatalog catalog = catalogOf(projectWorkflowAgent);

        List<AgentToolDefinition> chatClientDecoratorCalls = new ArrayList<>();
        List<AgentToolDefinition> toolCallbackDecoratorCalls = new ArrayList<>();

        BiFunction<ChatClient, AgentToolDefinition, ChatClient> chatClientDecorator =
            (chatClient, definition) -> {
                chatClientDecoratorCalls.add(definition);

                return chatClient;
            };

        BiFunction<ToolCallback, AgentToolDefinition, ToolCallback> toolCallbackDecorator =
            (toolCallback, definition) -> {
                toolCallbackDecoratorCalls.add(definition);

                return toolCallback;
            };

        catalog.getByNames(
            Set.of(projectWorkflowAgent.name), AgentToolVariant.BUILD, chatClientDecorator,
            toolCallbackDecorator);

        assertThat(chatClientDecoratorCalls).containsExactly(projectWorkflowAgent);
        assertThat(toolCallbackDecoratorCalls).containsExactly(projectWorkflowAgent);
    }

    @Test
    void testChatClientDecoratorResultIsPassedToDefinitionCreate() {
        ChatClient rawChatClient = mock(ChatClient.class);
        ChatClient decoratedChatClient = mock(ChatClient.class);

        FakeAgentToolDefinition projectWorkflowAgent = buildDefinition("buildWorkflow", rawChatClient);

        AgentToolCatalog catalog = catalogOf(projectWorkflowAgent);

        BiFunction<ChatClient, AgentToolDefinition, ChatClient> chatClientDecorator =
            (chatClient, definition) -> decoratedChatClient;

        catalog.getByNames(
            Set.of(projectWorkflowAgent.name), AgentToolVariant.BUILD, chatClientDecorator,
            identityToolCallbackDecorator());

        assertThat(projectWorkflowAgent.capturedChatClient).isSameAs(decoratedChatClient);
    }

    @Test
    void testBuildToolCallbackDoesNotResolveTheRawChatClientFactoryEagerly() {
        AtomicInteger rawFactoryResolutionCount = new AtomicInteger();
        AgentToolChatClientFactory rawChatClientFactory = chatModel -> {
            rawFactoryResolutionCount.incrementAndGet();

            return mock(ChatClient.class);
        };

        ToolCallback toolCallback = mock(ToolCallback.class);
        LazyAgentToolDefinition converterAgent = new LazyAgentToolDefinition(
            "importWorkflow", rawChatClientFactory, toolCallback);

        AgentToolCatalog catalog = catalogOf(converterAgent);

        List<ToolCallback> toolCallbacks = catalog.getByNames(
            Set.of(converterAgent.name), AgentToolVariant.BUILD, identityChatClientDecorator(),
            identityToolCallbackDecorator());

        assertThat(toolCallbacks).containsExactly(toolCallback);
        assertThat(rawFactoryResolutionCount)
            .as("the catalog must hand definition.create() an unresolved factory — resolving it eagerly would"
                + " defeat importWorkflow's deliberately lazy ChatClient construction")
            .hasValue(0);
    }

    private static FakeAgentToolDefinition buildDefinition(String name, ChatClient chatClient) {
        return new FakeAgentToolDefinition(
            name, Map.of(AgentToolVariant.BUILD, (AgentToolChatClientFactory) chatModel -> chatClient));
    }

    private static BiFunction<ChatClient, AgentToolDefinition, ChatClient> identityChatClientDecorator() {
        return (chatClient, definition) -> chatClient;
    }

    private static BiFunction<ToolCallback, AgentToolDefinition, ToolCallback> identityToolCallbackDecorator() {
        return (toolCallback, definition) -> toolCallback;
    }

    @SuppressWarnings("unchecked")
    private static AgentToolCatalog catalogOf(AgentToolDefinition... definitions) {
        AgentToolContributor contributor = () -> List.of(definitions);

        ObjectProvider<AgentToolContributor> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.orderedStream()).thenReturn(Stream.of(contributor));

        return new AgentToolCatalog(objectProvider);
    }

    private static final class FakeAgentToolDefinition implements AgentToolDefinition {

        private final String name;
        private final Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant;
        private final ToolCallback toolCallback = mock(ToolCallback.class);

        @Nullable
        private ChatClient capturedChatClient;

        private FakeAgentToolDefinition(
            String name, Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant) {

            this.name = name;
            this.chatClientFactoriesByVariant = chatClientFactoriesByVariant;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        @Nullable
        public AgentToolChatClientFactory chatClientFactory(AgentToolVariant variant) {
            return chatClientFactoriesByVariant.get(variant);
        }

        @Override
        public ToolCallback create(AgentToolChatClientFactory chatClientFactory) {
            capturedChatClient = chatClientFactory.get(null);

            return toolCallback;
        }
    }

    private static final class LazyAgentToolDefinition implements AgentToolDefinition {

        private final String name;
        private final AgentToolChatClientFactory rawChatClientFactory;
        private final ToolCallback toolCallback;

        private LazyAgentToolDefinition(
            String name, AgentToolChatClientFactory rawChatClientFactory, ToolCallback toolCallback) {

            this.name = name;
            this.rawChatClientFactory = rawChatClientFactory;
            this.toolCallback = toolCallback;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public AgentToolChatClientFactory chatClientFactory(AgentToolVariant variant) {
            return rawChatClientFactory;
        }

        @Override
        public ToolCallback create(AgentToolChatClientFactory chatClientFactory) {
            return toolCallback;
        }
    }
}
