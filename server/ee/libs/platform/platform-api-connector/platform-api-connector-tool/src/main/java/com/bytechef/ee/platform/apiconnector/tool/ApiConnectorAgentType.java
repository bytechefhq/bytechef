/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum ApiConnectorAgentType implements AgentType {

    API_CONNECTOR_ASK(ApiConnectorCopilotSource.API_CONNECTOR, Mode.ASK),
    API_CONNECTOR_BUILD(ApiConnectorCopilotSource.API_CONNECTOR, Mode.BUILD);

    private final String key;

    ApiConnectorAgentType(ApiConnectorCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    ApiConnectorAgentType(String key) {
        this.key = key;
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
