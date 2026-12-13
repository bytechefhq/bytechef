/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import static com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolTestUtils.readResult;
import static com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolTestUtils.toolContext;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SetEmbeddedMcpIntegrationInstanceConfigurationWorkflowsToolCallbackIntTest
    extends AbstractEmbeddedMcpServerToolIntTest {

    private long integrationId;
    private McpServer mcpServer;
    private SetEmbeddedMcpIntegrationInstanceConfigurationWorkflowsToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new SetEmbeddedMcpIntegrationInstanceConfigurationWorkflowsToolCallback(
            embeddedMcpServerFacade, integrationInstanceConfigurationFacade,
            mcpIntegrationInstanceConfigurationFacade);

        mcpServer = createMcpServer(Environment.DEVELOPMENT);
        integrationId = createIntegration();
    }

    @Test
    void testLinksAConfigurationOfTheServerEnvironment() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            integrationId, Environment.DEVELOPMENT);

        String result = callTool(integrationInstanceConfigurationId, FIRST_WORKFLOW_ID);

        JsonNode resultNode = readResult(result);

        McpIntegrationInstanceConfiguration mcpIntegrationInstanceConfiguration = getOnlyLink();

        assertThat(resultNode.path("mcpIntegrationInstanceConfigurationId")
            .asLong()).isEqualTo(mcpIntegrationInstanceConfiguration.getId());
        assertThat(resultNode.path("created")
            .asBoolean()).isTrue();
        assertThat(mcpIntegrationInstanceConfiguration.getIntegrationInstanceConfigurationId())
            .isEqualTo(integrationInstanceConfigurationId);
        assertThat(getMcpIntegrationInstanceConfigurationWorkflowIds(mcpIntegrationInstanceConfiguration.getId()))
            .containsExactly(
                getIntegrationInstanceConfigurationWorkflowId(integrationInstanceConfigurationId, FIRST_WORKFLOW_ID));
    }

    @Test
    void testUpdatesAnExistingLink() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            integrationId, Environment.DEVELOPMENT);

        McpIntegrationInstanceConfiguration existingLink =
            mcpIntegrationInstanceConfigurationFacade.createMcpIntegrationInstanceConfiguration(
                mcpServer.getId(), integrationInstanceConfigurationId, List.of(FIRST_WORKFLOW_ID));

        String result = callTool(integrationInstanceConfigurationId, SECOND_WORKFLOW_ID);

        JsonNode resultNode = readResult(result);

        McpIntegrationInstanceConfiguration mcpIntegrationInstanceConfiguration = getOnlyLink();

        assertThat(resultNode.path("created")
            .asBoolean()).isFalse();
        assertThat(resultNode.path("mcpIntegrationInstanceConfigurationId")
            .asLong()).isEqualTo(existingLink.getId());
        assertThat(mcpIntegrationInstanceConfiguration.getId()).isEqualTo(existingLink.getId());
        assertThat(getMcpIntegrationInstanceConfigurationWorkflowIds(existingLink.getId()))
            .containsExactly(
                getIntegrationInstanceConfigurationWorkflowId(integrationInstanceConfigurationId, SECOND_WORKFLOW_ID));
    }

    @Test
    void testRefusesAConfigurationOfAnotherEnvironment() {
        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            integrationId, Environment.PRODUCTION);

        String result = callTool(integrationInstanceConfigurationId, FIRST_WORKFLOW_ID);

        assertThat(readResult(result).path("error")
            .asString()).contains("is not in the environment of MCP server " + mcpServer.getId());
        assertThat(mcpIntegrationInstanceConfigurationFacade.getMcpServerMcpIntegrationInstanceConfigurations(
            mcpServer.getId())).isEmpty();
    }

    private String callTool(long integrationInstanceConfigurationId, String workflowId) {
        return toolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"integrationInstanceConfigurationId\": " +
                integrationInstanceConfigurationId + ", \"workflowIds\": [\"" + workflowId + "\"]}",
            toolContext(Environment.DEVELOPMENT));
    }

    private McpIntegrationInstanceConfiguration getOnlyLink() {
        List<McpIntegrationInstanceConfiguration> mcpIntegrationInstanceConfigurations =
            mcpIntegrationInstanceConfigurationFacade.getMcpServerMcpIntegrationInstanceConfigurations(
                mcpServer.getId());

        assertThat(mcpIntegrationInstanceConfigurations).hasSize(1);

        return mcpIntegrationInstanceConfigurations.getFirst();
    }
}
