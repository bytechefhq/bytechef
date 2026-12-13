/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentAgentType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentAgentToolContributorConfigurationTest {

    @Test
    void testContributesTheBuildAndReadOnlyDefinitionsWithExpectedNamesAndAgentTypeKeys() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitions).extracting(AgentToolDefinition::name)
            .containsExactly("buildCustomComponent", "explainCustomComponent");

        assertThat(definitionNamed(definitions, "buildCustomComponent").agentType())
            .isEqualTo(CustomComponentAgentType.BUILD_CUSTOM_COMPONENT);
        assertThat(definitionNamed(definitions, "explainCustomComponent").agentType())
            .isEqualTo(CustomComponentAgentType.EXPLAIN_CUSTOM_COMPONENT);
    }

    @Test
    void testBuildAgentIsOnTheManagementMcpServerAndTheAiHubAndExplainAgentOnTheAiHubAsk() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitionNamed(definitions, "buildCustomComponent").scopes())
            .isEqualTo(Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP));
        assertThat(definitionNamed(definitions, "explainCustomComponent").scopes())
            .isEqualTo(Set.of(AgentToolScope.AI_HUB_ASK));
    }

    @Test
    void testBuildAgentRequiresAnAdmin() {
        AgentToolDefinition definition = definitionNamed(definitionsWithAllProvidersPresent(), "buildCustomComponent");

        assertThat(definition.adminRequired()).isTrue();
        assertThat(definition.embedded()).isFalse();
    }

    @Test
    void testChatClientFactoryIsPresentForBothVariantsOfTheBuildDefinitionWhenBeansPresent() {
        AgentToolDefinition definition = definitionNamed(definitionsWithAllProvidersPresent(), "buildCustomComponent");

        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNotNull();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testReadOnlyDefinitionRoutesOnlyToTheAskSubAgent() {
        AgentToolChatClientFactory askFactory = mock(AgentToolChatClientFactory.class);

        List<AgentToolDefinition> definitions = new CustomComponentAgentToolContributorConfiguration()
            .customComponentAgentToolContributor(
                present(askFactory), present(mock(AgentToolChatClientFactory.class)),
                mock(SubAgentChatModelResolver.class))
            .getAgentToolDefinitions();

        AgentToolDefinition definition = definitionNamed(definitions, "explainCustomComponent");

        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isSameAs(askFactory);
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNull();
    }

    @Test
    void testChatClientFactoryIsNullWhenProviderHasNoBean() {
        List<AgentToolDefinition> definitions = new CustomComponentAgentToolContributorConfiguration()
            .customComponentAgentToolContributor(
                emptyProvider(), present(mock(AgentToolChatClientFactory.class)),
                mock(SubAgentChatModelResolver.class))
            .getAgentToolDefinitions();

        AgentToolDefinition definition = definitionNamed(definitions, "buildCustomComponent");

        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testCreateBuildsNamedToolCallbacks() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitionNamed(definitions, "buildCustomComponent").create(chatModel -> mock(ChatClient.class))
            .getToolDefinition()
            .name()).isEqualTo("buildCustomComponent");
        assertThat(definitionNamed(definitions, "explainCustomComponent").create(chatModel -> mock(ChatClient.class))
            .getToolDefinition()
            .name()).isEqualTo("explainCustomComponent");
    }

    @Test
    void testOnlyTheBuildAgentServedOnTheManagementMcpServerIsOutsideAWorkspace() {
        Map<String, Boolean> workspaceScopedByName = definitionsWithAllProvidersPresent().stream()
            .collect(Collectors.toMap(AgentToolDefinition::name, AgentToolDefinition::workspaceScoped));

        assertThat(workspaceScopedByName)
            .containsEntry("buildCustomComponent", false)
            .containsEntry("explainCustomComponent", true);
    }

    private static List<AgentToolDefinition> definitionsWithAllProvidersPresent() {
        return new CustomComponentAgentToolContributorConfiguration()
            .customComponentAgentToolContributor(
                present(mock(AgentToolChatClientFactory.class)), present(mock(AgentToolChatClientFactory.class)),
                mock(SubAgentChatModelResolver.class))
            .getAgentToolDefinitions();
    }

    private static AgentToolDefinition definitionNamed(List<AgentToolDefinition> definitions, String name) {
        return definitions.stream()
            .filter(definition -> name.equals(definition.name()))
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
}
