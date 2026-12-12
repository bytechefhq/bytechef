/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.tool.ApiConnectorToolCallbacksFactory;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiConnectorAgentToolCallbackContributorConfigurationTest {

    private static final List<String> READ_TOOL_NAMES = List.of(
        "getApiConnector", "getApiConnectorGenerationJob", "listApiConnectors");

    private static final List<String> WRITE_TOOL_NAMES = List.of(
        "createApiConnector", "generateApiConnectorSpecification", "getApiConnector", "getApiConnectorGenerationJob",
        "listApiConnectors", "updateApiConnector", "updateApiConnectorEndpoints");

    private final ApiConnectorToolCallbacksFactory apiConnectorToolCallbacksFactory =
        new ApiConnectorToolCallbacksFactory(mock(ApiConnectorFacade.class));

    @Test
    void testAskScopeGetsOnlyTheReadTools() {
        assertThat(toolNames(contributedToolCallbacks(present(), AgentToolScope.AI_HUB_ASK)))
            .containsExactlyInAnyOrderElementsOf(READ_TOOL_NAMES);
    }

    @Test
    void testBuildScopeGetsTheWriteTools() {
        assertThat(toolNames(contributedToolCallbacks(present(), AgentToolScope.AI_HUB)))
            .containsExactlyInAnyOrderElementsOf(WRITE_TOOL_NAMES);
    }

    @Test
    void testOtherScopesGetNothing() {
        assertThat(contributedToolCallbacks(present(), AgentToolScope.WORKFLOW_BUILDER)).isEmpty();
        assertThat(contributedToolCallbacks(present(), AgentToolScope.MANAGEMENT_MCP)).isEmpty();
    }

    @Test
    void testAbsentFactoryContributesNothing() {
        assertThat(contributedToolCallbacks(absent(), AgentToolScope.AI_HUB)).isEmpty();
        assertThat(contributedToolCallbacks(absent(), AgentToolScope.AI_HUB_ASK)).isEmpty();
    }

    @Test
    void testOnlyTheListAndCreateToolsArePinned() {
        List<String> pinnedToolNames = contributedToolCallbacks(present(), AgentToolScope.AI_HUB)
            .stream()
            .filter(ContributedToolCallback::pinned)
            .map(ContributedToolCallback::toolCallback)
            .map(ToolCallback::getToolDefinition)
            .map(toolDefinition -> toolDefinition.name())
            .toList();

        assertThat(pinnedToolNames).containsExactlyInAnyOrder("createApiConnector", "listApiConnectors");
    }

    @Test
    void testChangesToAnExistingConnectorRequireApproval() {
        List<String> approvalRequiredToolNames = contributedToolCallbacks(present(), AgentToolScope.AI_HUB)
            .stream()
            .filter(ContributedToolCallback::approvalRequired)
            .map(ContributedToolCallback::name)
            .toList();

        assertThat(approvalRequiredToolNames).containsExactlyInAnyOrder(
            "updateApiConnector", "updateApiConnectorEndpoints");
    }

    @Test
    void testManagementMcpServerGetsTheWriteTools() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new ApiConnectorToolConfiguration().apiConnectorMcpContributor(apiConnectorToolCallbacksFactory);

        assertThat(toolNames(mcpServerToolCallbackContributor.getToolCallbacks()))
            .containsExactlyInAnyOrderElementsOf(WRITE_TOOL_NAMES);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<ApiConnectorToolCallbacksFactory> absent() {
        return mock(ObjectProvider.class);
    }

    private static List<ContributedToolCallback> contributedToolCallbacks(
        ObjectProvider<ApiConnectorToolCallbacksFactory> provider, AgentToolScope agentToolScope) {

        AgentToolCallbackContributor agentToolCallbackContributor =
            new ApiConnectorAgentToolCallbackContributorConfiguration().apiConnectorAgentToolCallbackContributor(
                provider);

        return agentToolCallbackContributor.getToolCallbacks(agentToolScope);
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<ApiConnectorToolCallbacksFactory> present() {
        ObjectProvider<ApiConnectorToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(apiConnectorToolCallbacksFactory);

        return provider;
    }

    private static List<String> toolNames(List<?> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback instanceof ContributedToolCallback contributedToolCallback
                ? contributedToolCallback.toolCallback() : (ToolCallback) toolCallback)
            .map(ToolCallback::getToolDefinition)
            .map(toolDefinition -> toolDefinition.name())
            .toList();
    }
}
