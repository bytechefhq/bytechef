/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum ApiCollectionAgentType implements AgentType {

    API_COLLECTION_ASK(ApiCollectionCopilotSource.API_COLLECTION, Mode.ASK),
    API_COLLECTION_BUILD(ApiCollectionCopilotSource.API_COLLECTION, Mode.BUILD);

    private final String key;

    ApiCollectionAgentType(ApiCollectionCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    ApiCollectionAgentType(String key) {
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
