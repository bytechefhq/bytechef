/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.tool.usage.service;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ToolUsageMeter {

    ToolCallback meter(ToolCallback toolCallback, String meteredToolName, String metadataFieldName);

    void record(
        @Nullable ToolContext toolContext, String meteredToolName, long durationMs, Map<String, Object> metadata);
}
