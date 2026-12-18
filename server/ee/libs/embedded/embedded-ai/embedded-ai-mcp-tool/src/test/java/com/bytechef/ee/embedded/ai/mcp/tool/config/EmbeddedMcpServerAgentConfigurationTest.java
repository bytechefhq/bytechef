/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.agent.tool.AgentTypeProvider;
import com.bytechef.ai.copilot.agent.SliceSpringAIAgent;
import com.bytechef.ai.copilot.util.SourceProvider;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationWorkflowFacade;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerAgentType;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerAgentTypeProvider;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerCopilotSource;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolCallbacksFactory;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EmbeddedMcpServerAgentConfigurationTest {

    private final EmbeddedMcpServerAgentConfiguration configuration = new EmbeddedMcpServerAgentConfiguration();
    private final EmbeddedMcpServerToolCallbacksFactory embeddedMcpServerToolCallbacksFactory = createFactory();
    private final SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

    @Test
    void testTheServiceLoaderFindsTheSourceAndAgentTypes() {
        ServiceLoader<AgentTypeProvider> agentTypeProviders = ServiceLoader.load(AgentTypeProvider.class);
        ServiceLoader<SourceProvider> sourceProviders = ServiceLoader.load(SourceProvider.class);

        assertThat(agentTypeProviders)
            .filteredOn(EmbeddedMcpServerAgentTypeProvider.class::isInstance)
            .flatExtracting(AgentTypeProvider::agentTypes)
            .containsExactlyInAnyOrder(EmbeddedMcpServerAgentType.values());
        assertThat(sourceProviders)
            .filteredOn(EmbeddedMcpServerAgentTypeProvider.class::isInstance)
            .flatExtracting(SourceProvider::sources)
            .containsExactly(EmbeddedMcpServerCopilotSource.MCP_SERVER_EMBEDDED);
    }

    @Test
    void testAgentIdsMatchTheEmbeddedMcpServerSource() throws AGUIException {
        SliceSpringAIAgent askAgent = configuration.embeddedMcpServerAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), present(),
            new ClassPathResource("prompt_mcp_server_embedded_ask.txt"), securityContextRehydrator,
            mock(OverrideChatClientResolver.class));
        SliceSpringAIAgent buildAgent = configuration.embeddedMcpServerBuildSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), present(),
            new ClassPathResource("prompt_mcp_server_embedded_build.txt"), securityContextRehydrator,
            mock(OverrideChatClientResolver.class));

        assertThat(askAgent.getAgentId()).isEqualTo("mcp_server_embedded_ask");
        assertThat(buildAgent.getAgentId()).isEqualTo("mcp_server_embedded_build");
    }

    @Test
    void testAskAgentToolsAreReadOnly() {
        assertThat(
            toolNames(configuration.askToolCallbacks(securityContextRehydrator, embeddedMcpServerToolCallbacksFactory)))
                .containsExactly(
                    "getEmbeddedMcpServer", "listEmbeddedMcpServerAutomationProjectConfigurations",
                    "listEmbeddedMcpServerIntegrationInstanceConfigurations",
                    "listEmbeddedMcpServerCandidateConfigurations", "listEmbeddedMcpServerEligibleWorkflows");
    }

    @Test
    void testBuildAgentToolsAddTheWriteTools() {
        assertThat(
            toolNames(
                configuration.buildToolCallbacks(securityContextRehydrator, embeddedMcpServerToolCallbacksFactory)))
                    .containsExactlyInAnyOrder(
                        "getEmbeddedMcpServer", "listEmbeddedMcpServerAutomationProjectConfigurations",
                        "listEmbeddedMcpServerIntegrationInstanceConfigurations",
                        "listEmbeddedMcpServerCandidateConfigurations", "listEmbeddedMcpServerEligibleWorkflows",
                        "updateEmbeddedMcpServer", "updateEmbeddedMcpToolEnabled",
                        "setEmbeddedMcpAutomationProjectConfigurationWorkflows",
                        "removeEmbeddedMcpAutomationProjectConfiguration",
                        "setEmbeddedMcpIntegrationInstanceConfigurationWorkflows",
                        "removeEmbeddedMcpIntegrationInstanceConfiguration");
    }

    @Test
    void testPanelToolCallbacksRehydrateTheSecurityContext() {
        assertThat(configuration.askToolCallbacks(securityContextRehydrator, embeddedMcpServerToolCallbacksFactory))
            .isNotEmpty()
            .allMatch(RehydrateContextToolCallback.class::isInstance);
        assertThat(configuration.buildToolCallbacks(securityContextRehydrator, embeddedMcpServerToolCallbacksFactory))
            .isNotEmpty()
            .allMatch(RehydrateContextToolCallback.class::isInstance);
    }

    @Test
    void testAbsentFactoryLeavesTheAgentsWithoutTools() {
        assertThat(configuration.askToolCallbacks(securityContextRehydrator, null)).isEmpty();
        assertThat(configuration.buildToolCallbacks(securityContextRehydrator, null)).isEmpty();
    }

    private ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> present() {
        @SuppressWarnings("unchecked")
        ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(embeddedMcpServerToolCallbacksFactory);

        return provider;
    }

    static EmbeddedMcpServerToolCallbacksFactory createFactory() {
        return new EmbeddedMcpServerToolCallbacksFactory(
            mock(AutomationProjectConfigurationFacade.class), mock(AutomationProjectFacade.class),
            mock(EmbeddedMcpServerFacade.class), mock(IntegrationInstanceConfigurationFacade.class),
            mock(McpAutomationProjectConfigurationFacade.class), mock(McpIntegrationInstanceConfigurationFacade.class),
            mock(McpIntegrationInstanceConfigurationWorkflowFacade.class));
    }

    static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }
}
