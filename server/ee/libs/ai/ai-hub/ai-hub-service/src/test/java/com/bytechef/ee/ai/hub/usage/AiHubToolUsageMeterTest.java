/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.usage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.platform.ai.tool.usage.MeteredToolCallback;
import com.bytechef.ee.platform.ai.tool.usage.ToolUsageContext;
import com.bytechef.ee.platform.ai.tool.usage.ToolUsageRecorder;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiHubToolUsageMeterTest {

    private final AiHubChatService chatService = mock(AiHubChatService.class);
    private final ToolUsageRecorder toolUsageRecorder = mock(ToolUsageRecorder.class);

    @Test
    void testMeterLeavesTheToolCallbackUnmeteredWithoutARecorder() {
        ToolCallback toolCallback = toolCallback("{\"fileId\":\"1\"}");

        assertThat(newToolUsageMeter(null).meter(toolCallback, "pptx_generate", "title")).isSameAs(toolCallback);
    }

    @Test
    void testMeteredToolCallbackRecordsAUsageRowWithTheMetadataField() {
        when(chatService.findByThreadId("thread-1")).thenReturn(Optional.empty());

        ToolCallback meteredToolCallback = newToolUsageMeter(toolUsageRecorder).meter(
            toolCallback("{\"fileId\":\"1\"}"), "pptx_generate", "title");

        assertThat(meteredToolCallback).isInstanceOf(MeteredToolCallback.class);

        meteredToolCallback.call("{\"title\":\"Q3 roadmap\",\"slides\":[{\"title\":\"Goals\"}]}", toolContext());

        verify(toolUsageRecorder).recordTool(
            eq(new ToolUsageContext(3L, 7L, 2, null)), eq("pptx_generate"), eq(1), anyLong(),
            eq(Map.of("title", "Q3 roadmap")));
    }

    @Test
    void testMeteredToolCallbackSkipsErrorResults() {
        ToolCallback meteredToolCallback = newToolUsageMeter(toolUsageRecorder).meter(
            toolCallback("{\"error\":\"title is required\"}"), "pptx_generate", "title");

        meteredToolCallback.call("{\"slides\":[]}", toolContext());

        verify(toolUsageRecorder, never()).recordTool(any(), anyString(), eq(1), anyLong(), any());
    }

    @Test
    void testRecordRecordsAUsageRow() {
        when(chatService.findByThreadId("thread-1")).thenReturn(Optional.empty());

        newToolUsageMeter(toolUsageRecorder).record(toolContext(), "openai_image", 5L, Map.of("size", "1024x1792"));

        verify(toolUsageRecorder).recordTool(
            eq(new ToolUsageContext(3L, 7L, 2, null)), eq("openai_image"), eq(1), eq(5L),
            eq(Map.of("size", "1024x1792")));
    }

    @Test
    void testRecordSkipsACallWithoutAWorkspace() {
        newToolUsageMeter(toolUsageRecorder).record(null, "openai_image", 5L, Map.of("size", "1024x1024"));

        verify(toolUsageRecorder, never()).recordTool(any(), anyString(), eq(1), anyLong(), any());
    }

    @SuppressWarnings("unchecked")
    private AiHubToolUsageMeter newToolUsageMeter(ToolUsageRecorder toolUsageRecorder) {
        ObjectProvider<ToolUsageRecorder> toolUsageRecorderProvider = mock(ObjectProvider.class);

        when(toolUsageRecorderProvider.getIfAvailable()).thenReturn(toolUsageRecorder);

        return new AiHubToolUsageMeter(chatService, new JsonMapper(), toolUsageRecorderProvider);
    }

    private static ToolCallback toolCallback(String result) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("createSlideDeck")
                .description("Create a slide deck")
                .inputSchema("{}")
                .build());
        when(toolCallback.call(anyString(), any())).thenReturn(result);

        return toolCallback;
    }

    private static ToolContext toolContext() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(3L)
            .userId(7L)
            .environmentId(2L)
            .conversationId("thread-1")
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }
}
