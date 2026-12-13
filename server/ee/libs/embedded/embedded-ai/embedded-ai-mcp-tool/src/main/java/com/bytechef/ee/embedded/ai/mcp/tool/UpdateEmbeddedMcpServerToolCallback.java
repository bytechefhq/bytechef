/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class UpdateEmbeddedMcpServerToolCallback extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "updateEmbeddedMcpServer";

    private static final String DESCRIPTION = """
        Update the settings of an Embedded MCP server. Supply mcpServerId and at least one of name, enabled,
        enforceToolAuthorization (callers see only the components whose requiredAuthorities they hold; needs
        authenticationRequired) or authenticationRequired (MCP clients must authenticate as a connected user).
        Settings left out stay as they are.
        Returns the updated server {id, name, environment, enabled, enforceToolAuthorization,
        authenticationRequired}. This tool cannot delete the server or rotate its secret key.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."},
                "name": {"type": "string", "description": "The new name of the server."},
                "enabled": {"type": "boolean", "description": "Whether the server accepts MCP clients."},
                "enforceToolAuthorization": {
                    "type": "boolean",
                    "description": "Whether tool calls are checked against the connected user's authorities."
                },
                "authenticationRequired": {
                    "type": "boolean",
                    "description": "Whether MCP clients must authenticate as a connected user."
                }
            },
            "required": ["mcpServerId"]
        }""";

    private final EmbeddedMcpServerFacade embeddedMcpServerFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateEmbeddedMcpServerToolCallback(EmbeddedMcpServerFacade embeddedMcpServerFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.embeddedMcpServerFacade = embeddedMcpServerFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        String name = readString(inputNode, "name");
        Boolean enabled = readBoolean(inputNode, "enabled");
        Boolean enforceToolAuthorization = readBoolean(inputNode, "enforceToolAuthorization");
        Boolean authenticationRequired = readBoolean(inputNode, "authenticationRequired");

        if (name != null && StringUtils.isBlank(name)) {
            throw new IllegalArgumentException("name must not be blank.");
        }

        if (name == null && enabled == null && enforceToolAuthorization == null && authenticationRequired == null) {
            throw new IllegalArgumentException(
                "Supply at least one of name, enabled, enforceToolAuthorization or authenticationRequired.");
        }

        McpServer updatedMcpServer = embeddedMcpServerFacade.updateEmbeddedMcpServer(
            mcpServer.getId(), StringUtils.trim(name), enabled, enforceToolAuthorization, authenticationRequired);

        return EmbeddedMcpServerInfo.of(updatedMcpServer);
    }
}
