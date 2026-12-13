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
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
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
class RemoveEmbeddedMcpIntegrationInstanceConfigurationToolCallbackIntTest
    extends AbstractEmbeddedMcpServerToolIntTest {

    private long integrationInstanceConfigurationId;
    private McpServer mcpServer;
    private RemoveEmbeddedMcpIntegrationInstanceConfigurationToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new RemoveEmbeddedMcpIntegrationInstanceConfigurationToolCallback(
            embeddedMcpServerFacade, mcpIntegrationInstanceConfigurationFacade);

        mcpServer = createMcpServer(Environment.DEVELOPMENT);
        integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            createIntegration(), Environment.DEVELOPMENT);
    }

    @Test
    void testUnlinksAConfigurationOfTheServerAndKeepsTheConfiguration() {
        McpIntegrationInstanceConfiguration link = createLink(mcpServer);

        JsonNode resultNode = callTool(link);

        IntegrationInstanceConfiguration integrationInstanceConfiguration =
            integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(
                integrationInstanceConfigurationId);

        assertThat(resultNode.path("removedId")
            .asLong()).isEqualTo(link.getId());
        assertThat(getLinks(mcpServer)).isEmpty();
        assertThat(integrationInstanceConfiguration.getId()).isEqualTo(integrationInstanceConfigurationId);
    }

    @Test
    void testRefusesALinkOfAnotherServer() {
        McpServer otherMcpServer = createMcpServer("Sales", Environment.DEVELOPMENT);

        McpIntegrationInstanceConfiguration otherLink = createLink(otherMcpServer);

        JsonNode resultNode = callTool(otherLink);

        assertThat(resultNode.path("error")
            .asString()).contains("does not belong to MCP server " + mcpServer.getId());
        assertThat(getLinks(otherMcpServer)).hasSize(1);
    }

    private JsonNode callTool(McpIntegrationInstanceConfiguration link) {
        return readResult(
            toolCallback.call(
                "{\"mcpServerId\": " + mcpServer.getId() + ", \"mcpIntegrationInstanceConfigurationId\": " +
                    link.getId() + "}",
                toolContext(Environment.DEVELOPMENT)));
    }

    private McpIntegrationInstanceConfiguration createLink(McpServer linkedMcpServer) {
        return mcpIntegrationInstanceConfigurationFacade.createMcpIntegrationInstanceConfiguration(
            linkedMcpServer.getId(), integrationInstanceConfigurationId, List.of(FIRST_WORKFLOW_ID));
    }

    private List<McpIntegrationInstanceConfiguration> getLinks(McpServer linkedMcpServer) {
        return mcpIntegrationInstanceConfigurationFacade.getMcpServerMcpIntegrationInstanceConfigurations(
            linkedMcpServer.getId());
    }
}
