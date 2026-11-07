/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.usage;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.tool.AiHubToolUsageContextResolver;
import com.bytechef.ee.platform.ai.tool.usage.ToolUsageMeter;
import com.bytechef.ee.platform.ai.tool.usage.service.ToolUsageRecorder;
import com.bytechef.ee.platform.ai.tool.usage.tool.MeteredToolCallback;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubToolUsageMeter implements ToolUsageMeter {

    private final AiHubChatService chatService;
    private final JsonMapper jsonMapper;
    private final ObjectProvider<ToolUsageRecorder> toolUsageRecorderProvider;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubToolUsageMeter(
        AiHubChatService chatService, JsonMapper jsonMapper,
        ObjectProvider<ToolUsageRecorder> toolUsageRecorderProvider) {

        this.chatService = chatService;
        this.jsonMapper = jsonMapper;
        this.toolUsageRecorderProvider = toolUsageRecorderProvider;
    }

    @Override
    public ToolCallback meter(ToolCallback toolCallback, String meteredToolName, String metadataFieldName) {
        ToolUsageRecorder toolUsageRecorder = toolUsageRecorderProvider.getIfAvailable();

        if (toolUsageRecorder == null) {
            return toolCallback;
        }

        return new MeteredToolCallback(
            toolCallback, meteredToolName, 1, toolUsageRecorder,
            AiHubToolUsageContextResolver.create(chatService, meteredToolName),
            MeteredToolCallback.singleStringField(metadataFieldName), jsonMapper);
    }

}
