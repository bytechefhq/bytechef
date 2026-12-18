/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record EmbeddedMcpServerInfo(
    @Nullable Long id, String name, String environment, boolean enabled, boolean enforceToolAuthorization,
    boolean authenticationRequired) {

    static EmbeddedMcpServerInfo of(McpServer mcpServer) {
        Environment environment = mcpServer.getEnvironment();

        return new EmbeddedMcpServerInfo(
            mcpServer.getId(), mcpServer.getName(), environment.name(), mcpServer.isEnabled(),
            mcpServer.isEnforceToolAuthorization(), mcpServer.isAuthenticationRequired());
    }
}
