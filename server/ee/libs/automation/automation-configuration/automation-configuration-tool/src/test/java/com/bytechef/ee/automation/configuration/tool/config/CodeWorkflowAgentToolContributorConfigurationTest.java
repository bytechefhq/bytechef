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
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowAgentType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CodeWorkflowAgentToolContributorConfigurationTest {

    @Test
    void testContributesTheBuildAndReadOnlyDefinitionsWithExpectedNamesAndAgentTypeKeys() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitions).extracting(AgentToolDefinition::name)
            .containsExactly("buildCodeWorkflow", "explainCodeWorkflow");

        assertThat(definitionNamed(definitions, "buildCodeWorkflow").agentType())
            .isEqualTo(CodeWorkflowAgentType.BUILD_CODE_WORKFLOW);
        assertThat(definitionNamed(definitions, "explainCodeWorkflow").agentType())
            .isEqualTo(CodeWorkflowAgentType.EXPLAIN_CODE_WORKFLOW);
    }

    @Test
    void testBuildAgentIsOnTheManagementMcpServerAndTheAiHubAndExplainAgentOnTheAiHubAsk() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitionNamed(definitions, "buildCodeWorkflow").scopes())
            .isEqualTo(Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP));
        assertThat(definitionNamed(definitions, "explainCodeWorkflow").scopes())
            .isEqualTo(Set.of(AgentToolScope.AI_HUB_ASK));
    }

    @Test
    void testBuildAgentRequiresAnAdmin() {
        AgentToolDefinition definition = definitionNamed(definitionsWithAllProvidersPresent(), "buildCodeWorkflow");

        assertThat(definition.adminRequired()).isTrue();
        assertThat(definition.embedded()).isFalse();
    }

    @Test
    void testChatClientFactoryIsPresentForBothVariantsOfTheBuildDefinitionWhenBeansPresent() {
        AgentToolDefinition definition = definitionNamed(definitionsWithAllProvidersPresent(), "buildCodeWorkflow");

        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNotNull();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testReadOnlyDefinitionRoutesOnlyToTheAskSubAgent() {
        AgentToolChatClientFactory askFactory = mock(AgentToolChatClientFactory.class);

        List<AgentToolDefinition> definitions = new CodeWorkflowAgentToolContributorConfiguration()
            .codeWorkflowAgentToolContributor(
                present(askFactory), present(mock(AgentToolChatClientFactory.class)),
                mock(SubAgentChatModelResolver.class))
            .getAgentToolDefinitions();

        AgentToolDefinition definition = definitionNamed(definitions, "explainCodeWorkflow");

        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isSameAs(askFactory);
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNull();
    }

    @Test
    void testChatClientFactoryIsNullWhenProviderHasNoBean() {
        List<AgentToolDefinition> definitions = new CodeWorkflowAgentToolContributorConfiguration()
            .codeWorkflowAgentToolContributor(
                emptyProvider(), present(mock(AgentToolChatClientFactory.class)),
                mock(SubAgentChatModelResolver.class))
            .getAgentToolDefinitions();

        AgentToolDefinition definition = definitionNamed(definitions, "buildCodeWorkflow");

        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testCreateBuildsNamedToolCallbacks() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitionNamed(definitions, "buildCodeWorkflow").create(chatModel -> mock(ChatClient.class))
            .getToolDefinition()
            .name()).isEqualTo("buildCodeWorkflow");
        assertThat(definitionNamed(definitions, "explainCodeWorkflow").create(chatModel -> mock(ChatClient.class))
            .getToolDefinition()
            .name()).isEqualTo("explainCodeWorkflow");
    }

    @Test
    void testBuildCodeWorkflowPointsAtTheSourceToolsWhenTheyAreServed() {
        AgentToolDefinition definition = definitionNamed(definitionsWithAllProvidersPresent(), "buildCodeWorkflow");

        assertThat(definition.instructions(Set.of("updateCodeWorkflowSource")))
            .contains("createCodeWorkflow", "updateCodeWorkflowSource", "buildCodeWorkflow");
        assertThat(definition.instructions(Set.of("listProjects"))).isNull();
    }

    @Test
    void testExplainCodeWorkflowHasNoInstructions() {
        assertThat(definitionNamed(definitionsWithAllProvidersPresent(), "explainCodeWorkflow")
            .instructions(Set.of("updateCodeWorkflowSource"))).isNull();
    }

    private static List<AgentToolDefinition> definitionsWithAllProvidersPresent() {
        return new CodeWorkflowAgentToolContributorConfiguration()
            .codeWorkflowAgentToolContributor(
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
