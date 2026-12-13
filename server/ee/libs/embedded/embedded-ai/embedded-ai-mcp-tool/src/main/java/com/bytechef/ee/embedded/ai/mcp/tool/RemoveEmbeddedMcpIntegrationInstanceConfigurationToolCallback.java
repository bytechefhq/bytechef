/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class RemoveEmbeddedMcpIntegrationInstanceConfigurationToolCallback
    extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "removeEmbeddedMcpIntegrationInstanceConfiguration";

    private static final String DESCRIPTION = """
        Unlink an integration instance configuration from an Embedded MCP server, removing all of its workflow
        tools from the server. The integration instance configuration itself is not deleted. Supply mcpServerId and
        mcpIntegrationInstanceConfigurationId (the link id from
        listEmbeddedMcpServerIntegrationInstanceConfigurations). Returns {removedId}.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."},
                "mcpIntegrationInstanceConfigurationId": {
                    "type": "integer",
                    "description": "The id of the link between the server and the integration instance configuration."
                }
            },
            "required": ["mcpServerId", "mcpIntegrationInstanceConfigurationId"]
        }""";

    private final McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public RemoveEmbeddedMcpIntegrationInstanceConfigurationToolCallback(
        EmbeddedMcpServerFacade embeddedMcpServerFacade,
        McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.mcpIntegrationInstanceConfigurationFacade = mcpIntegrationInstanceConfigurationFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        long mcpIntegrationInstanceConfigurationId = requireLong(inputNode, "mcpIntegrationInstanceConfigurationId");

        List<McpIntegrationInstanceConfiguration> mcpIntegrationInstanceConfigurations =
            mcpIntegrationInstanceConfigurationFacade.getMcpServerMcpIntegrationInstanceConfigurations(
                mcpServer.getId());

        boolean linked = mcpIntegrationInstanceConfigurations.stream()
            .anyMatch(link -> Objects.equals(link.getId(), mcpIntegrationInstanceConfigurationId));

        if (!linked) {
            throw new IllegalArgumentException(
                "Integration instance configuration link " + mcpIntegrationInstanceConfigurationId +
                    " does not belong to MCP server " + mcpServer.getId() + ".");
        }

        mcpIntegrationInstanceConfigurationFacade.deleteMcpIntegrationInstanceConfiguration(
            mcpIntegrationInstanceConfigurationId);

        return new Removed(mcpIntegrationInstanceConfigurationId);
    }

    public record Removed(long removedId) {
    }
}
