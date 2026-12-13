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

import com.bytechef.ee.embedded.ai.mcp.domain.McpAutomationProjectConfiguration;
import com.bytechef.ee.embedded.ai.mcp.dto.McpAutomationProjectConfigurationDTO;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoveEmbeddedMcpAutomationProjectConfigurationToolCallbackIntTest
    extends AbstractEmbeddedMcpServerToolIntTest {

    private long automationProjectConfigurationId;
    private McpServer mcpServer;
    private RemoveEmbeddedMcpAutomationProjectConfigurationToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new RemoveEmbeddedMcpAutomationProjectConfigurationToolCallback(
            embeddedMcpServerFacade, mcpAutomationProjectConfigurationFacade);

        mcpServer = createMcpServer(Environment.DEVELOPMENT);
        automationProjectConfigurationId = createAutomationProjectConfiguration();
    }

    @Test
    void testUnlinksAConfigurationOfTheServer() {
        McpAutomationProjectConfiguration mcpAutomationProjectConfiguration = createLink(mcpServer);

        String result = toolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"mcpAutomationProjectConfigurationId\": " +
                mcpAutomationProjectConfiguration.getId() + "}",
            toolContext(Environment.DEVELOPMENT));

        assertThat(readResult(result).path("removedId")
            .asLong()).isEqualTo(mcpAutomationProjectConfiguration.getId());
        assertThat(getMcpAutomationProjectConfigurations(mcpServer.getId())).isEmpty();
    }

    @Test
    void testRefusesALinkOfAnotherServer() {
        createLink(mcpServer);

        McpServer otherMcpServer = createMcpServer("Sales", Environment.DEVELOPMENT);

        McpAutomationProjectConfiguration otherMcpAutomationProjectConfiguration = createLink(otherMcpServer);

        String result = toolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"mcpAutomationProjectConfigurationId\": " +
                otherMcpAutomationProjectConfiguration.getId() + "}",
            toolContext(Environment.DEVELOPMENT));

        assertThat(readResult(result).path("error")
            .asString()).contains("does not belong to MCP server " + mcpServer.getId());

        List<McpAutomationProjectConfigurationDTO> otherMcpAutomationProjectConfigurations =
            getMcpAutomationProjectConfigurations(otherMcpServer.getId());

        assertThat(otherMcpAutomationProjectConfigurations)
            .extracting(McpAutomationProjectConfigurationDTO::id)
            .containsExactly(otherMcpAutomationProjectConfiguration.getId());
        assertThat(getMcpAutomationProjectConfigurations(mcpServer.getId())).hasSize(1);
    }

    private McpAutomationProjectConfiguration createLink(McpServer linkedMcpServer) {
        return mcpAutomationProjectConfigurationFacade.createMcpAutomationProjectConfiguration(
            linkedMcpServer.getId(), automationProjectConfigurationId, List.of(FIRST_WORKFLOW_UUID), List.of());
    }
}
