/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAgentType;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationScopedToolCallback;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedAgentToolContributorConfigurationTest {

    private final EmbeddedAgentToolContributorConfiguration configuration =
        new EmbeddedAgentToolContributorConfiguration();

    @Test
    void testContributesOneDefinitionWithExpectedNameAndAgentTypeKey() {
        List<AgentToolDefinition> definitions = definitionsWithProviderPresent();

        assertThat(definitions).hasSize(2);

        AgentToolDefinition definition = definitions.get(0);

        assertThat(definition.name()).isEqualTo("buildEmbeddedIntegrationWorkflow");
        assertThat(definition.agentType()).isEqualTo(EmbeddedAgentType.BUILD_EMBEDDED_INTEGRATION_WORKFLOW);
        assertThat(definition.scopes()).containsExactly(AgentToolScope.MANAGEMENT_MCP);
        assertThat(definition.workspaceScoped()).isFalse();
        assertThat(definition.embedded()).isTrue();
        assertThat(definition.instructions(Set.of("updateIntegrationWorkflow")))
            .contains("Call buildEmbeddedIntegrationWorkflow only when the user asks for it");
        assertThat(definition.instructions(Set.of("buildEmbeddedIntegrationWorkflow"))).isNull();
    }

    @Test
    void testChatClientFactoryIsNullForAskButPresentForBuild() {
        List<AgentToolDefinition> definitions = definitionsWithProviderPresent();

        AgentToolDefinition definition = definitions.get(0);

        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testChatClientFactoryIsNullForBuildWhenProviderHasNoBean() {
        AgentToolContributor contributor =
            configuration.embeddedAgentToolContributor(
                emptyProvider(), emptyProvider(), present(mock(AutomationProjectFacade.class)), emptyProvider());

        List<AgentToolDefinition> definitions = contributor.getAgentToolDefinitions();

        AgentToolDefinition definition = definitions.get(0);

        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNull();
    }

    @Test
    void testCreateBuildsProjectWorkflowAgentToolCallbackWithTheEmbeddedToolName() {
        List<AgentToolDefinition> definitions = definitionsWithProviderPresent();

        AgentToolDefinition definition = definitions.get(0);

        ToolCallback toolCallback = definition.create(chatModel -> mock(ChatClient.class));

        assertThat(toolCallback.getToolDefinition()
            .name()).isEqualTo("buildEmbeddedIntegrationWorkflow");
    }

    @Test
    void testCreateBuildsProjectWorkflowAgentToolCallbackWithTheEmbeddedDescription() {
        List<AgentToolDefinition> definitions = definitionsWithProviderPresent();

        AgentToolDefinition definition = definitions.get(0);

        ToolCallback toolCallback = definition.create(chatModel -> mock(ChatClient.class));

        String description = toolCallback.getToolDefinition()
            .description();

        assertThat(description).isEqualTo(EmbeddedAgentToolContributorConfiguration.DESCRIPTION);
        assertThat(description).contains("buildWorkflow");
        assertThat(description).contains("embedded INTEGRATION workflows");
    }

    @Test
    void testContributesTheEmbeddedAutomationAgentConfinedToOneAutomation() {
        AgentToolDefinition definition = definitionsWithProviderPresent().get(1);

        assertThat(definition.name()).isEqualTo("buildEmbeddedAutomationWorkflow");
        assertThat(definition.agentType()).isEqualTo(EmbeddedAgentType.BUILD_EMBEDDED_AUTOMATION_WORKFLOW);
        assertThat(definition.scopes()).containsExactly(AgentToolScope.MANAGEMENT_MCP);
        assertThat(definition.workspaceScoped()).isFalse();
        assertThat(definition.embedded()).isTrue();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
        assertThat(definition.instructions(Set.of("updateEmbeddedAutomationWorkflow")))
            .contains("Call buildEmbeddedAutomationWorkflow only when the user asks for it");

        ToolCallback toolCallback = definition.create(chatModel -> mock(ChatClient.class));

        assertThat(toolCallback).isInstanceOf(EmbeddedAutomationScopedToolCallback.class);
        assertThat(toolCallback.getToolDefinition()
            .inputSchema()).contains("\"projectId\"");
    }

    @Test
    void testOmitsTheEmbeddedAutomationAgentWithoutTheAutomationFacade() {
        AgentToolContributor contributor = configuration.embeddedAgentToolContributor(
            present(mock(AgentToolChatClientFactory.class)), present(mock(AgentToolChatClientFactory.class)),
            emptyProvider(), present(mock(SubAgentChatModelResolver.class)));

        assertThat(contributor.getAgentToolDefinitions()).extracting(AgentToolDefinition::name)
            .containsExactly("buildEmbeddedIntegrationWorkflow");
    }

    private List<AgentToolDefinition> definitionsWithProviderPresent() {
        AgentToolContributor contributor = configuration.embeddedAgentToolContributor(
            present(mock(AgentToolChatClientFactory.class)), present(mock(AgentToolChatClientFactory.class)),
            present(mock(AutomationProjectFacade.class)), present(mock(SubAgentChatModelResolver.class)));

        return contributor.getAgentToolDefinitions();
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
