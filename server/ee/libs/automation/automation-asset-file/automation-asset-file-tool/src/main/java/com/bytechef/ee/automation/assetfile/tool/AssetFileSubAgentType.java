/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.tool;

import com.bytechef.ai.agent.tool.AgentType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AssetFileSubAgentType implements AgentType {

    IMAGE_GENERATOR("image_generator"),
    SLIDE_BUILDER("slide_builder");

    private final String key;

    AssetFileSubAgentType(String key) {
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
