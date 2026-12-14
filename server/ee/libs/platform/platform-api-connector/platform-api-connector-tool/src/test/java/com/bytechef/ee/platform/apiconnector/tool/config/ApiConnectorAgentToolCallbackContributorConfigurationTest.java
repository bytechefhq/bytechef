/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.tool.ApiConnectorToolCallbacksFactory;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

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
        new ApiConnectorToolCallbacksFactory(mock(ApiConnectorFacade.class), true);

    @Test
    void testAskScopeGetsOnlyTheReadTools() {
        assertThat(toolNames(contributedToolCallbacks(apiConnectorToolCallbacksFactory, AgentToolScope.AI_HUB_ASK)))
            .containsExactlyInAnyOrderElementsOf(READ_TOOL_NAMES);
    }

    @Test
    void testBuildScopeGetsTheWriteTools() {
        assertThat(toolNames(contributedToolCallbacks(apiConnectorToolCallbacksFactory, AgentToolScope.AI_HUB)))
            .containsExactlyInAnyOrderElementsOf(WRITE_TOOL_NAMES);
    }

    @Test
    void testOtherScopesGetNothing() {
        assertThat(contributedToolCallbacks(apiConnectorToolCallbacksFactory, AgentToolScope.WORKFLOW_BUILDER))
            .isEmpty();
        assertThat(contributedToolCallbacks(apiConnectorToolCallbacksFactory, AgentToolScope.MANAGEMENT_MCP)).isEmpty();
    }

    @Test
    void testManagementMcpServerGetsTheWriteTools() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new ApiConnectorToolConfiguration().apiConnectorMcpContributor(apiConnectorToolCallbacksFactory);

        assertThat(toolNames(mcpServerToolCallbackContributor.getToolCallbacks()))
            .containsExactlyInAnyOrderElementsOf(WRITE_TOOL_NAMES);
    }

    private static List<ContributedToolCallback> contributedToolCallbacks(
        ApiConnectorToolCallbacksFactory apiConnectorToolCallbacksFactory, AgentToolScope agentToolScope) {

        AgentToolCallbackContributor agentToolCallbackContributor =
            new ApiConnectorAgentToolCallbackContributorConfiguration().apiConnectorAgentToolCallbackContributor(
                apiConnectorToolCallbacksFactory);

        return agentToolCallbackContributor.getToolCallbacks(agentToolScope);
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
