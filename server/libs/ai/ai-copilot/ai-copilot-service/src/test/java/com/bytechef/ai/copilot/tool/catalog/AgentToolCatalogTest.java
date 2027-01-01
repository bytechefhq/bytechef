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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.advisor.BuildingRulesAdvisor;
import com.bytechef.ai.tool.ask.SubAgentAskRelay;
import com.bytechef.ai.tool.ask.SubAgentAskRelayToolCallback;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.rule.BuildingRulePromptProvider;
import com.bytechef.ai.tool.rule.BuildingRuleToolCallbacks;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class AgentToolCatalogTest {

    @Test
    void testGetByScopeSkipsDefinitionWithNoSupplierForAskVariant() {
        FakeAgentToolDefinition projectWorkflowAgent = projectScopedDefinition();
        FakeAgentToolDefinition mcpAgent = managementMcpScopedDefinition();
        FakeAgentToolDefinition converterAgent = buildOnlyDefinition();

        AgentToolCatalog catalog = catalogOf(projectWorkflowAgent, mcpAgent, converterAgent);

        List<ToolCallback> toolCallbacks = catalog.getByScope(
            AgentToolScope.MANAGEMENT_MCP, AgentToolVariant.ASK, identityChatClientDecorator(),
            identityToolCallbackDecorator());

        assertThat(toolCallbacks).containsExactly(mcpAgent.toolCallback);
    }

    @Test
    void testGetByScopeReturnsOnlyDefinitionsOfTheGivenScope() {
        FakeAgentToolDefinition projectWorkflowAgent = projectScopedDefinition();
        FakeAgentToolDefinition mcpAgent = managementMcpScopedDefinition();
        FakeAgentToolDefinition converterAgent = buildOnlyDefinition();

        AgentToolCatalog catalog = catalogOf(projectWorkflowAgent, mcpAgent, converterAgent);

        List<ToolCallback> toolCallbacks = catalog.getByScope(
            AgentToolScope.PROJECT, AgentToolVariant.BUILD,
            identityChatClientDecorator(), identityToolCallbackDecorator());

        assertThat(toolCallbacks).containsExactly(projectWorkflowAgent.toolCallback);
    }

    @Test
    void testGetByScopeReturnsEveryBuildDefinitionOfTheScope() {
        FakeAgentToolDefinition projectWorkflowAgent = projectScopedDefinition();
        FakeAgentToolDefinition mcpAgent = managementMcpScopedDefinition();
        FakeAgentToolDefinition converterAgent = buildOnlyDefinition();

        AgentToolCatalog catalog = catalogOf(projectWorkflowAgent, mcpAgent, converterAgent);

        List<ToolCallback> toolCallbacks = catalog.getByScope(
            AgentToolScope.MANAGEMENT_MCP, AgentToolVariant.BUILD, identityChatClientDecorator(),
            identityToolCallbackDecorator());

        assertThat(toolCallbacks).containsExactly(mcpAgent.toolCallback, converterAgent.toolCallback);
    }

    @Test
    void testDecoratorsAreInvokedWithTheMatchingDefinition() {
        FakeAgentToolDefinition projectWorkflowAgent = projectScopedDefinition();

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

        catalog.getByScope(
            AgentToolScope.PROJECT, AgentToolVariant.BUILD, chatClientDecorator, toolCallbackDecorator);

        assertThat(chatClientDecoratorCalls).containsExactly(projectWorkflowAgent);
        assertThat(toolCallbackDecoratorCalls).containsExactly(projectWorkflowAgent);
    }

    @Test
    void testSubAgentsGetTheBuildingRulesAndTheToolToReadThem() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class, Answers.RETURNS_SELF);
        ChatClient rawChatClient = mock(ChatClient.class);
        ChatClient ruledChatClient = mock(ChatClient.class);
        BuildingRuleToolCallbacks buildingRuleToolCallbacks = mock(BuildingRuleToolCallbacks.class);
        List<ToolCallback> toolCallbacks = List.of(mock(ToolCallback.class));

        when(rawChatClient.mutate()).thenReturn(chatClientBuilder);
        when(chatClientBuilder.build()).thenReturn(ruledChatClient);
        when(buildingRuleToolCallbacks.getSubAgentToolCallbacks()).thenReturn(toolCallbacks);

        FakeAgentToolDefinition projectWorkflowAgent = projectScopedDefinition(rawChatClient);
        AgentToolContributor contributor = () -> List.of(projectWorkflowAgent);

        AgentToolCatalog catalog = new AgentToolCatalogImpl(
            fixedObjectProvider(contributor), fixedProvider(null),
            fixedProvider(mock(BuildingRulePromptProvider.class)), fixedProvider(buildingRuleToolCallbacks));

        catalog.getByScope(
            AgentToolScope.PROJECT, AgentToolVariant.BUILD, identityChatClientDecorator(),
            identityToolCallbackDecorator());

        assertThat(projectWorkflowAgent.capturedChatClient).isSameAs(ruledChatClient);

        verify(chatClientBuilder).defaultAdvisors(any(BuildingRulesAdvisor.class));
        verify(chatClientBuilder).defaultTools(toolCallbacks.toArray());
    }

    @Test
    void testChatClientDecoratorResultIsPassedToDefinitionCreate() {
        ChatClient rawChatClient = mock(ChatClient.class);
        ChatClient decoratedChatClient = mock(ChatClient.class);

        FakeAgentToolDefinition projectWorkflowAgent = projectScopedDefinition(rawChatClient);

        AgentToolCatalog catalog = catalogOf(projectWorkflowAgent);

        BiFunction<ChatClient, AgentToolDefinition, ChatClient> chatClientDecorator =
            (chatClient, definition) -> decoratedChatClient;

        catalog.getByScope(
            AgentToolScope.PROJECT, AgentToolVariant.BUILD, chatClientDecorator,
            identityToolCallbackDecorator());

        assertThat(projectWorkflowAgent.capturedChatClient).isSameAs(decoratedChatClient);
    }

    @Test
    void testBuildToolCallbackDoesNotResolveTheRawChatClientSupplierEagerly() {
        AtomicInteger rawFactoryResolutionCount = new AtomicInteger();
        AgentToolChatClientFactory rawChatClientFactory = chatModel -> {
            rawFactoryResolutionCount.incrementAndGet();

            return mock(ChatClient.class);
        };

        ToolCallback toolCallback = mock(ToolCallback.class);
        LazyAgentToolDefinition converterAgent = new LazyAgentToolDefinition(
            "importWorkflow", rawChatClientFactory, toolCallback);

        AgentToolCatalog catalog = catalogOf(converterAgent);

        List<ToolCallback> toolCallbacks = catalog.getByScope(
            AgentToolScope.PROJECT, AgentToolVariant.BUILD, identityChatClientDecorator(),
            identityToolCallbackDecorator());

        assertThat(toolCallbacks).containsExactly(toolCallback);
        assertThat(rawFactoryResolutionCount)
            .as("the catalog must hand definition.create() an unresolved factory — resolving it eagerly would"
                + " defeat importWorkflow's deliberately lazy ChatClient construction")
            .hasValue(0);
    }

    @Test
    void testTheChatModelReachesTheDefinitionFactory() {
        AtomicReference<ChatModel> received = new AtomicReference<>();

        AgentToolDefinition definition = definitionWithFactory(
            candidate -> {
                received.set(candidate);

                return mock(ChatClient.class);
            });

        List<ToolCallback> toolCallbacks = catalogOf(definition)
            .getByScope(
                AgentToolScope.PROJECT, AgentToolVariant.BUILD, (chatClient, current) -> chatClient,
                (toolCallback, current) -> toolCallback);

        assertThat(toolCallbacks).hasSize(1);

        assertThat(received.get()).isNull();
    }

    @Test
    void testWithoutRelayDelegateIsNotWrappedAndChatClientIsNotMutated() {
        ChatClient chatClient = mock(ChatClient.class);
        FakeAgentToolDefinition definition = projectScopedDefinition(chatClient);

        List<ToolCallback> toolCallbacks = catalogOf(definition).getByScope(
            AgentToolScope.PROJECT, AgentToolVariant.BUILD, identityChatClientDecorator(),
            identityToolCallbackDecorator());

        assertThat(toolCallbacks.getFirst()).isNotInstanceOf(SubAgentAskRelayToolCallback.class);

        verify(chatClient, never()).mutate();
    }

    @Test
    void testWithRelayAskCapableDelegateIsWrappedAndGetsAskTool() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.Builder builder = mock(ChatClient.Builder.class);

        when(chatClient.mutate()).thenReturn(builder);
        when(builder.defaultTools(any(Object[].class))).thenReturn(builder);
        when(builder.build()).thenReturn(chatClient);

        SubAgentAskRelay relay = fakeRelay();
        ToolCallback askToolCallback = relay.askUserQuestionToolCallback();

        FakeAgentToolDefinition definition = projectScopedDefinition(chatClient);

        List<ToolCallback> toolCallbacks = catalogOf(relay, definition).getByScope(
            AgentToolScope.PROJECT, AgentToolVariant.BUILD, identityChatClientDecorator(),
            identityToolCallbackDecorator());

        assertThat(toolCallbacks.getFirst()).isInstanceOf(SubAgentAskRelayToolCallback.class);

        verify(builder).defaultTools(askToolCallback);
    }

    @Test
    void testWithRelayNonAskCapableDelegateIsLeftAlone() {
        ChatClient chatClient = mock(ChatClient.class);
        FakeAgentToolDefinition definition = new FakeAgentToolDefinition(
            "importWorkflow", TestAgentType.IMPORT_WORKFLOW,
            Set.of(AgentToolScope.PROJECT),
            Map.of(AgentToolVariant.BUILD, (AgentToolChatClientFactory) chatModel -> chatClient), false);

        List<ToolCallback> toolCallbacks = catalogOf(fakeRelay(), definition).getByScope(
            AgentToolScope.PROJECT, AgentToolVariant.BUILD, identityChatClientDecorator(),
            identityToolCallbackDecorator());

        assertThat(toolCallbacks.getFirst()).isNotInstanceOf(SubAgentAskRelayToolCallback.class);

        verify(chatClient, never()).mutate();
    }

    private static SubAgentAskRelay fakeRelay() {
        ToolCallback askToolCallback = mock(ToolCallback.class);

        return new SubAgentAskRelay() {

            @Override
            public ToolCallback askUserQuestionToolCallback() {
                return askToolCallback;
            }

            @Override
            public <T> AskOutcome<T> runWithChannel(Supplier<T> supplier) {
                return new AskOutcome<>(supplier.get(), null);
            }
        };
    }

    private static AgentToolCatalog catalogOf(SubAgentAskRelay relay, AgentToolDefinition... definitions) {
        AgentToolContributor contributor = () -> List.of(definitions);

        return new AgentToolCatalogImpl(
            fixedObjectProvider(contributor), fixedProvider(relay), fixedProvider(null), fixedProvider(null));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> fixedProvider(@Nullable T object) {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable()).thenReturn(object);

        return objectProvider;
    }

    private static FakeAgentToolDefinition projectScopedDefinition() {
        return projectScopedDefinition(mock(ChatClient.class));
    }

    private static FakeAgentToolDefinition projectScopedDefinition(ChatClient chatClient) {
        return new FakeAgentToolDefinition(
            "buildWorkflow", TestAgentType.BUILD_WORKFLOW, Set.of(AgentToolScope.PROJECT),
            Map.of(
                AgentToolVariant.ASK, (AgentToolChatClientFactory) chatModel -> chatClient,
                AgentToolVariant.BUILD, (AgentToolChatClientFactory) chatModel -> chatClient));
    }

    private static FakeAgentToolDefinition managementMcpScopedDefinition() {
        ChatClient chatClient = mock(ChatClient.class);

        return new FakeAgentToolDefinition(
            "mcp_agent", TestAgentType.CONFIGURE_MCP_SERVER, Set.of(AgentToolScope.MANAGEMENT_MCP),
            Map.of(
                AgentToolVariant.ASK, (AgentToolChatClientFactory) chatModel -> chatClient,
                AgentToolVariant.BUILD, (AgentToolChatClientFactory) chatModel -> chatClient));
    }

    private static FakeAgentToolDefinition buildOnlyDefinition() {
        ChatClient chatClient = mock(ChatClient.class);

        return new FakeAgentToolDefinition(
            "importWorkflow", TestAgentType.IMPORT_WORKFLOW, Set.of(AgentToolScope.MANAGEMENT_MCP),
            Map.of(AgentToolVariant.BUILD, (AgentToolChatClientFactory) chatModel -> chatClient));
    }

    private static AgentToolDefinition definitionWithFactory(AgentToolChatClientFactory chatClientFactory) {
        return new LazyAgentToolDefinition("test_tool", chatClientFactory, mock(ToolCallback.class));
    }

    private static BiFunction<ChatClient, AgentToolDefinition, ChatClient> identityChatClientDecorator() {
        return (chatClient, definition) -> chatClient;
    }

    private static BiFunction<ToolCallback, AgentToolDefinition, ToolCallback> identityToolCallbackDecorator() {
        return (toolCallback, definition) -> toolCallback;
    }

    private static AgentToolCatalog catalogOf(AgentToolDefinition... definitions) {
        AgentToolContributor contributor = () -> List.of(definitions);

        return new AgentToolCatalogImpl(fixedObjectProvider(contributor));
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AgentToolContributor> fixedObjectProvider(
        AgentToolContributor contributor) {

        ObjectProvider<AgentToolContributor> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.orderedStream()).thenReturn(Stream.of(contributor));

        return objectProvider;
    }

    private static final class FakeAgentToolDefinition implements AgentToolDefinition {

        private final String name;
        private final AgentType agentType;
        private final Set<AgentToolScope> scopes;
        private final Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant;
        private final ToolCallback toolCallback = mock(ToolCallback.class);
        private final boolean askCapable;

        @Nullable
        private ChatClient capturedChatClient;

        private FakeAgentToolDefinition(
            String name, AgentType agentType, Set<AgentToolScope> scopes,
            Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant) {

            this(name, agentType, scopes, chatClientFactoriesByVariant, true);
        }

        private FakeAgentToolDefinition(
            String name, AgentType agentType, Set<AgentToolScope> scopes,
            Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant,
            boolean askCapable) {

            this.askCapable = askCapable;
            this.name = name;
            this.agentType = agentType;
            this.scopes = scopes;
            this.chatClientFactoriesByVariant = chatClientFactoriesByVariant;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public AgentType agentType() {
            return agentType;
        }

        @Override
        @SuppressFBWarnings("EI_EXPOSE_REP")
        public Set<AgentToolScope> scopes() {
            return scopes;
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

        @Override
        public boolean askCapable() {
            return askCapable;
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
        public AgentType agentType() {
            return TestAgentType.BUILD_WORKFLOW;
        }

        @Override
        public Set<AgentToolScope> scopes() {
            return Set.of(AgentToolScope.PROJECT);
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

    private enum TestAgentType implements AgentType {

        BUILD_WORKFLOW, CONFIGURE_MCP_SERVER, IMPORT_WORKFLOW;

        @Override
        public String key() {
            return name();
        }

        @Override
        public boolean isFallback() {
            return false;
        }
    }
}
