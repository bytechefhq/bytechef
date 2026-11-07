/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowAgentToolContributorConfiguration;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowAgentType;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentAgentToolContributorConfiguration;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentAgentType;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AutomationAgentToolContributorConfigurationTest {

    @Test
    void testContributesTheBuildAndReadOnlyDefinitionsWithExpectedNamesAndAgentTypeKeys() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitions).extracting(AgentToolDefinition::name)
            .containsExactly("buildCustomComponent", "buildCodeWorkflow", "explainCustomComponent",
                "explainCodeWorkflow");

        assertThat(definitionNamed(definitions, "explainCustomComponent").agentType())
            .isEqualTo(CustomComponentAgentType.EXPLAIN_CUSTOM_COMPONENT);
        assertThat(definitionNamed(definitions, "explainCodeWorkflow").agentType())
            .isEqualTo(CodeWorkflowAgentType.EXPLAIN_CODE_WORKFLOW);

        assertThat(definitionNamed(definitions, "buildCustomComponent").agentType())
            .isEqualTo(CustomComponentAgentType.BUILD_CUSTOM_COMPONENT);
        assertThat(definitionNamed(definitions, "buildCodeWorkflow").agentType())
            .isEqualTo(CodeWorkflowAgentType.BUILD_CODE_WORKFLOW);
    }

    @Test
    void testBuildAgentsAreOnTheManagementMcpServerAndTheAiHubAndExplainAgentsOnTheAiHubAsk() {
        for (AgentToolDefinition definition : definitionsWithAllProvidersPresent()) {
            String name = definition.name();

            assertThat(definition.scopes())
                .as(name)
                .isEqualTo(
                    name.startsWith("build")
                        ? Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP)
                        : Set.of(AgentToolScope.AI_HUB_ASK));
        }
    }

    @Test
    void testChatClientFactoryIsPresentForBothVariantsOfTheBuildDefinitionsWhenBeansPresent() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        for (String name : List.of("buildCustomComponent", "buildCodeWorkflow")) {
            AgentToolDefinition definition = definitionNamed(definitions, name);

            assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNotNull();
            assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
        }
    }

    @Test
    void testReadOnlyDefinitionsRouteOnlyToTheAskSubAgents() {
        AgentToolChatClientFactory customComponentAskFactory = mock(AgentToolChatClientFactory.class);
        AgentToolChatClientFactory codeWorkflowAskFactory = mock(AgentToolChatClientFactory.class);

        AgentToolContributor contributor = automationAgentToolContributor(
            present(customComponentAskFactory), present(mock(AgentToolChatClientFactory.class)),
            present(codeWorkflowAskFactory), present(mock(AgentToolChatClientFactory.class)),
            present(mock(SubAgentChatModelResolver.class)));

        List<AgentToolDefinition> definitions = contributor.getAgentToolDefinitions();

        AgentToolDefinition explainCustomComponent = definitionNamed(definitions, "explainCustomComponent");

        assertThat(explainCustomComponent.chatClientFactory(AgentToolVariant.ASK))
            .isSameAs(customComponentAskFactory);
        assertThat(explainCustomComponent.chatClientFactory(AgentToolVariant.BUILD)).isNull();

        AgentToolDefinition explainCodeWorkflow = definitionNamed(definitions, "explainCodeWorkflow");

        assertThat(explainCodeWorkflow.chatClientFactory(AgentToolVariant.ASK)).isSameAs(codeWorkflowAskFactory);
        assertThat(explainCodeWorkflow.chatClientFactory(AgentToolVariant.BUILD)).isNull();
    }

    @Test
    void testReadOnlyDefinitionsCreateReadOnlyNamedToolCallbacks() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitionNamed(definitions, "explainCustomComponent").create(chatModel -> mock(ChatClient.class))
            .getToolDefinition()
            .name()).isEqualTo("explainCustomComponent");
        assertThat(definitionNamed(definitions, "explainCodeWorkflow").create(chatModel -> mock(ChatClient.class))
            .getToolDefinition()
            .name()).isEqualTo("explainCodeWorkflow");
    }

    @Test
    void testChatClientFactoryIsNullWhenProviderHasNoBean() {
        AgentToolContributor contributor = automationAgentToolContributor(
            emptyProvider(), present(mock(AgentToolChatClientFactory.class)), emptyProvider(),
            present(mock(AgentToolChatClientFactory.class)), present(mock(SubAgentChatModelResolver.class)));

        List<AgentToolDefinition> definitions = contributor.getAgentToolDefinitions();

        AgentToolDefinition customComponentDefinition = definitionNamed(definitions, "buildCustomComponent");

        assertThat(customComponentDefinition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(customComponentDefinition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();

        AgentToolDefinition codeWorkflowDefinition = definitionNamed(definitions, "buildCodeWorkflow");

        assertThat(codeWorkflowDefinition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(codeWorkflowDefinition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testCustomComponentCreateBuildsCustomComponentAgentToolCallback() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        AgentToolDefinition customComponentDefinition = definitionNamed(definitions, "buildCustomComponent");

        assertThat(customComponentDefinition.create(chatModel -> mock(ChatClient.class))
            .getToolDefinition()
            .name()).isEqualTo("buildCustomComponent");
    }

    @Test
    void testCodeWorkflowCreateBuildsCodeWorkflowAgentToolCallback() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        AgentToolDefinition codeWorkflowDefinition = definitionNamed(definitions, "buildCodeWorkflow");

        assertThat(codeWorkflowDefinition.create(chatModel -> mock(ChatClient.class))
            .getToolDefinition()
            .name()).isEqualTo("buildCodeWorkflow");
    }

    private List<AgentToolDefinition> definitionsWithAllProvidersPresent() {
        AgentToolContributor contributor = automationAgentToolContributor(
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)), present(mock(SubAgentChatModelResolver.class)));

        return contributor.getAgentToolDefinitions();
    }

    private static AgentToolDefinition definitionNamed(
        List<AgentToolDefinition> definitions, String name) {

        return definitions.stream()
            .filter(definition -> definition.name()
                .equals(name))
            .findFirst()
            .orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> present(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(value);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }

    private static AgentToolContributor automationAgentToolContributor(
        ObjectProvider<AgentToolChatClientFactory> customComponentAskFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> customComponentBuildFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> codeWorkflowAskFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> codeWorkflowBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        AgentToolContributor contributor1 =
            new CustomComponentAgentToolContributorConfiguration().customComponentAgentToolContributor(
                customComponentAskFactoryProvider, customComponentBuildFactoryProvider, chatModelResolverProvider);
        AgentToolContributor contributor2 =
            new CodeWorkflowAgentToolContributorConfiguration().codeWorkflowAgentToolContributor(
                codeWorkflowAskFactoryProvider, codeWorkflowBuildFactoryProvider, chatModelResolverProvider);

        List<String> order = List.of(
            "buildCustomComponent", "buildCodeWorkflow", "explainCustomComponent", "explainCodeWorkflow");

        return () -> Stream.of(contributor1, contributor2)
            .flatMap(contributor -> contributor.getAgentToolDefinitions()
                .stream())
            .sorted(Comparator.comparingInt(definition -> order.indexOf(definition.name())))
            .toList();
    }
}
