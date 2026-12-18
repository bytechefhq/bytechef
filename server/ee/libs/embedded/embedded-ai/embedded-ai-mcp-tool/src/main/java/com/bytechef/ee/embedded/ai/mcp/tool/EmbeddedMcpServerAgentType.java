/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum EmbeddedMcpServerAgentType implements AgentType {

    MCP_SERVER_EMBEDDED_ASK(EmbeddedMcpServerCopilotSource.MCP_SERVER_EMBEDDED, Mode.ASK),
    MCP_SERVER_EMBEDDED_BUILD(EmbeddedMcpServerCopilotSource.MCP_SERVER_EMBEDDED, Mode.BUILD);

    private final String key;

    EmbeddedMcpServerAgentType(EmbeddedMcpServerCopilotSource source, Mode mode) {
        this.key = source.agentId(mode);
    }

    @Override
    public String key() {
        return key;
    }

    @Override
    public boolean isFallback() {
        return false;
    }
}
