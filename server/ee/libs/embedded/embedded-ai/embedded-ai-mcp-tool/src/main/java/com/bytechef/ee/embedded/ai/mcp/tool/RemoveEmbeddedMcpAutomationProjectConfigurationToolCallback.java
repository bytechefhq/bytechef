/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.dto.McpAutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class RemoveEmbeddedMcpAutomationProjectConfigurationToolCallback
    extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "removeEmbeddedMcpAutomationProjectConfiguration";

    private static final String DESCRIPTION = """
        Unlink an automation project configuration from an Embedded MCP server, removing all of its workflow tools
        from the server. The automation project configuration itself is not changed. Supply mcpServerId and
        mcpAutomationProjectConfigurationId (the link id from listEmbeddedMcpServerAutomationProjectConfigurations).
        Returns {removedId}.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."},
                "mcpAutomationProjectConfigurationId": {
                    "type": "integer",
                    "description": "The id of the link between the server and the automation project configuration."
                }
            },
            "required": ["mcpServerId", "mcpAutomationProjectConfigurationId"]
        }""";

    private final McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public RemoveEmbeddedMcpAutomationProjectConfigurationToolCallback(
        EmbeddedMcpServerFacade embeddedMcpServerFacade,
        McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.mcpAutomationProjectConfigurationFacade = mcpAutomationProjectConfigurationFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        long mcpAutomationProjectConfigurationId = requireLong(inputNode, "mcpAutomationProjectConfigurationId");

        List<McpAutomationProjectConfigurationDTO> mcpAutomationProjectConfigurations =
            mcpAutomationProjectConfigurationFacade.getMcpServerMcpAutomationProjectConfigurations(mcpServer.getId());

        boolean linked = mcpAutomationProjectConfigurations.stream()
            .anyMatch(link -> link.id() == mcpAutomationProjectConfigurationId);

        if (!linked) {
            throw new IllegalArgumentException(
                "Automation project configuration link " + mcpAutomationProjectConfigurationId +
                    " does not belong to MCP server " + mcpServer.getId() + ".");
        }

        mcpAutomationProjectConfigurationFacade.deleteMcpAutomationProjectConfiguration(
            mcpAutomationProjectConfigurationId);

        return new Removed(mcpAutomationProjectConfigurationId);
    }

    public record Removed(long removedId) {
    }
}
