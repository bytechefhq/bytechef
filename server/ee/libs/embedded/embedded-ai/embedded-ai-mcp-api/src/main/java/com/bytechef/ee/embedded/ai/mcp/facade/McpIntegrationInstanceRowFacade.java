/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.facade;

import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface McpIntegrationInstanceRowFacade {

    void addMissingRows(long connectedUserId, long mcpServerId);

    void addMissingRowsForConnectedUsers(long mcpServerId);

    void addMissingRowsForIntegrationInstance(long integrationInstanceId);

    /**
     * Adds the rows of an integration instance the user connected because a tool of the MCP server asked for it. They
     * are switched on, unless the server is switched off for the user.
     */
    void addMissingRowsForIntegrationInstance(long integrationInstanceId, long mcpServerId);

    void addMissingRowsForIntegrationInstanceConfiguration(long integrationInstanceConfigurationId);

    Set<Long> getConnectedUserIds(long mcpServerId);

    Set<Long> getMcpServerIds(long connectedUserId);

    void provisionMcpServer(long connectedUserId, long mcpServerId);

    void remapIntegrationInstance(long integrationInstanceId);
}
