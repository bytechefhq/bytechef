/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ee.platform.ai.tool.usage.service.ToolUsageMeter;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ResearchToolCallbackFactory {

    private final AgentToolChatClientFactory chatClientFactory;
    private final @Nullable SubAgentChatModelResolver chatModelResolver;
    private final @Nullable ToolUsageMeter toolUsageMeter;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ResearchToolCallbackFactory(
        AgentToolChatClientFactory chatClientFactory, @Nullable SubAgentChatModelResolver chatModelResolver,
        @Nullable ToolUsageMeter toolUsageMeter) {

        this.chatClientFactory = chatClientFactory;
        this.chatModelResolver = chatModelResolver;
        this.toolUsageMeter = toolUsageMeter;
    }

    public ToolCallback create(List<ToolCallback> webSearchToolCallbacks) {
        return new ResearchToolCallback(chatClientFactory, chatModelResolver, meter(webSearchToolCallbacks));
    }

    List<ToolCallback> meter(List<ToolCallback> webSearchToolCallbacks) {
        List<ToolCallback> meteredToolCallbacks = new ArrayList<>(webSearchToolCallbacks.size());

        for (ToolCallback webSearchToolCallback : webSearchToolCallbacks) {
            meteredToolCallbacks.add(meter(webSearchToolCallback));
        }

        return meteredToolCallbacks;
    }

    static @Nullable String mapMeteredToolName(String toolName) {
        return switch (toolName) {
            case "webSearch" -> "firecrawl_search";
            case "webpageScrape" -> "firecrawl_scrape";
            case "braveWebSearch" -> "brave_search";
            default -> null;
        };
    }

    private ToolCallback meter(ToolCallback webSearchToolCallback) {
        String toolName = webSearchToolCallback.getToolDefinition()
            .name();

        String meteredToolName = mapMeteredToolName(toolName);

        if (meteredToolName == null || toolUsageMeter == null) {
            return webSearchToolCallback;
        }

        return toolUsageMeter.meter(
            webSearchToolCallback, meteredToolName, "webpageScrape".equals(toolName) ? "url" : "query");
    }
}
