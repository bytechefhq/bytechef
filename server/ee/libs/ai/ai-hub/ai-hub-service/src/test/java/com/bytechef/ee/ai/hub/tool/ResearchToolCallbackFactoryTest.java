/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.tool.usage.service.ToolUsageMeter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ResearchToolCallbackFactoryTest {

    @Test
    void testMapMeteredToolName() {
        assertThat(ResearchToolCallbackFactory.mapMeteredToolName("webSearch")).isEqualTo("firecrawl_search");
        assertThat(ResearchToolCallbackFactory.mapMeteredToolName("webpageScrape")).isEqualTo("firecrawl_scrape");
        assertThat(ResearchToolCallbackFactory.mapMeteredToolName("braveWebSearch")).isEqualTo("brave_search");
        assertThat(ResearchToolCallbackFactory.mapMeteredToolName("websiteMap")).isNull();
    }

    @Test
    void testCreateReturnsTheResearchTool() {
        ToolCallback toolCallback = newFactory(null).create(List.of(webSearchToolCallback("webSearch")));

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("research");
        assertThat(toolDefinition.description()).containsIgnoringCase("report");
    }

    @Test
    void testMeterWrapsOnlyTheBilledWebSearchTools() {
        ToolUsageMeter toolUsageMeter = mock(ToolUsageMeter.class);
        ToolCallback meteredToolCallback = mock(ToolCallback.class);

        when(toolUsageMeter.meter(any(), anyString(), anyString())).thenReturn(meteredToolCallback);

        ToolCallback webSearchToolCallback = webSearchToolCallback("webSearch");
        ToolCallback webpageScrapeToolCallback = webSearchToolCallback("webpageScrape");
        ToolCallback braveWebSearchToolCallback = webSearchToolCallback("braveWebSearch");
        ToolCallback websiteMapToolCallback = webSearchToolCallback("websiteMap");

        List<ToolCallback> toolCallbacks = newFactory(toolUsageMeter).meter(
            List.of(
                webSearchToolCallback, webpageScrapeToolCallback, braveWebSearchToolCallback, websiteMapToolCallback));

        assertThat(toolCallbacks).containsExactly(
            meteredToolCallback, meteredToolCallback, meteredToolCallback, websiteMapToolCallback);

        verify(toolUsageMeter).meter(webSearchToolCallback, "firecrawl_search", "query");
        verify(toolUsageMeter).meter(webpageScrapeToolCallback, "firecrawl_scrape", "url");
        verify(toolUsageMeter).meter(braveWebSearchToolCallback, "brave_search", "query");
        verifyNoMoreInteractions(toolUsageMeter);
    }

    @Test
    void testMeterLeavesToolsUnwrappedWithoutAToolUsageMeter() {
        ToolCallback webSearchToolCallback = webSearchToolCallback("webSearch");

        List<ToolCallback> toolCallbacks = newFactory(null).meter(List.of(webSearchToolCallback));

        assertThat(toolCallbacks).containsExactly(webSearchToolCallback);
    }

    private static ResearchToolCallbackFactory newFactory(ToolUsageMeter toolUsageMeter) {
        return new ResearchToolCallbackFactory(candidateChatModel -> mock(ChatClient.class), null, toolUsageMeter);
    }

    private static ToolCallback webSearchToolCallback(String name) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(name)
                .description("Search the web")
                .inputSchema("{}")
                .build());
        when(toolCallback.call(anyString(), any())).thenReturn("{\"results\":[]}");

        return toolCallback;
    }
}
