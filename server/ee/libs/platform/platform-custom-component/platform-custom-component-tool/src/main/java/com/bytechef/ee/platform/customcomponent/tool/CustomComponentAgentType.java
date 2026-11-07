/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum CustomComponentAgentType implements AgentType {

    CUSTOM_COMPONENT_ASK(CustomComponentCopilotSource.CUSTOM_COMPONENT, Mode.ASK),
    CUSTOM_COMPONENT_BUILD(CustomComponentCopilotSource.CUSTOM_COMPONENT, Mode.BUILD),
    BUILD_CUSTOM_COMPONENT("buildCustomComponent"),
    EXPLAIN_CUSTOM_COMPONENT("explainCustomComponent");

    private final String key;

    CustomComponentAgentType(CustomComponentCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    CustomComponentAgentType(String key) {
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
