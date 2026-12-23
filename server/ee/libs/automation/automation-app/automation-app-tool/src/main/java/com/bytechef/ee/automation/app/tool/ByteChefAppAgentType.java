/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import com.bytechef.ai.agent.tool.AgentType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum ByteChefAppAgentType implements AgentType {

    BUILD_BYTECHEF_APP_UI("buildByteChefAppUi");

    private final String key;

    ByteChefAppAgentType(String key) {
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
