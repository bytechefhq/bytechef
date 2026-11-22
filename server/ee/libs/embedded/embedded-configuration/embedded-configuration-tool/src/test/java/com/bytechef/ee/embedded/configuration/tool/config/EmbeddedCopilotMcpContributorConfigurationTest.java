/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.tool.ask.SubAgentQuestionRenderer;
import com.bytechef.ai.copilot.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.copilot.tool.catalog.AgentToolCatalogImpl;
import com.bytechef.ai.copilot.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.copilot.tool.catalog.AgentToolContributor;
import com.bytechef.ai.copilot.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.copilot.tool.catalog.AgentToolScope;
import com.bytechef.ai.copilot.tool.catalog.AgentToolVariant;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.tool.AutomationConfigurationAgentType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EmbeddedCopilotMcpContributorConfigurationTest {

    private final EmbeddedCopilotMcpContributorConfiguration configuration =
        new EmbeddedCopilotMcpContributorConfiguration();

    @Test
    void testContributesWorkspaceScopedEmbeddedAgent() {
        AgentToolCatalog agentToolCatalog = catalogOf(intelligentDefinition("buildIntegrationWorkflow"));

        McpServerToolCallbackContributor contributor =
            configuration.embeddedWorkflowEditorMcpToolCallbackContributor(agentToolCatalog,
                mock(WorkspaceFacade.class));

        assertThat(contributor.getToolCallbacks()).singleElement()
            .satisfies(toolCallback -> {
                assertThat(toolCallback.getToolDefinition()
                    .name()).isEqualTo("buildIntegrationWorkflow");
                assertThat(toolCallback.getToolDefinition()
                    .inputSchema()).contains("workspaceId");
            });
    }

    @Test
    void testRendersSpecialistQuestionsAsPlainText() {
        AgentToolCatalog agentToolCatalog = mock(AgentToolCatalog.class);

        McpServerToolCallbackContributor contributor =
            configuration.embeddedWorkflowEditorMcpToolCallbackContributor(agentToolCatalog,
                mock(WorkspaceFacade.class));

        contributor.getToolCallbacks();

        verify(agentToolCatalog).getByNames(
            eq(EmbeddedCopilotMcpContributorConfiguration.AGENT_TOOL_NAMES), eq(AgentToolVariant.BUILD),
            any(), any(), eq(SubAgentQuestionRenderer.PLAIN_TEXT));
    }

    private static AgentToolDefinition intelligentDefinition(String name) {
        ChatClient chatClient = mock(ChatClient.class);
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition())
            .thenReturn(ToolDefinition.builder()
                .name(name)
                .description(name)
                .inputSchema("{}")
                .build());

        return new FakeAgentToolDefinition(
            name, Map.of(AgentToolVariant.BUILD, (AgentToolChatClientFactory) chatModel -> chatClient),
            toolCallback);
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
        private final Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant;
        private final ToolCallback toolCallback;

        private FakeAgentToolDefinition(
            String name, Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant,
            ToolCallback toolCallback) {

            this.name = name;
            this.chatClientFactoriesByVariant = chatClientFactoriesByVariant;
            this.toolCallback = toolCallback;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public AgentType agentType() {
            return AutomationConfigurationAgentType.BUILD_WORKFLOW;
        }

        @Override
        public Set<AgentToolScope> panelScopes() {
            return Set.of();
        }

        @Override
        @Nullable
        public AgentToolChatClientFactory chatClientFactory(AgentToolVariant variant) {
            return chatClientFactoriesByVariant.get(variant);
        }

        @Override
        public ToolCallback create(AgentToolChatClientFactory chatClientFactory) {
            return toolCallback;
        }
    }
}
