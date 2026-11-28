/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.mcp.client.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.mcp.client.util.McpClientUtils;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProvider;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;

/**
 * @author Ivica Cardic
 */
class McpClientToolTest {

    @Test
    void testToolCallKeepsTheConversationIdAndTheAgentToolContextOutOfTheMcpMeta() throws Exception {
        McpSyncClient mcpSyncClient = mock(McpSyncClient.class);

        McpSchema.Tool tool = McpSchema.Tool.builder("search", Map.of("type", "object"))
            .build();

        when(mcpSyncClient.getClientCapabilities()).thenReturn(
            McpSchema.ClientCapabilities.builder()
                .build());
        when(mcpSyncClient.getClientInfo()).thenReturn(
            McpSchema.Implementation.builder("bytechef", "1.0")
                .build());
        when(mcpSyncClient.listTools()).thenReturn(
            McpSchema.ListToolsResult.builder(List.of(tool))
                .build());
        when(mcpSyncClient.callTool(any(McpSchema.CallToolRequest.class))).thenReturn(
            McpSchema.CallToolResult.builder()
                .textContent(List.of("found"))
                .build());

        Parameters inputParameters = MockParametersFactory.create(Map.of());
        Parameters connectionParameters = MockParametersFactory.create(Map.of());
        Context context = mock(Context.class);

        ToolCallbackProvider toolCallbackProvider;

        try (MockedStatic<McpClientUtils> mcpClientUtilsMockedStatic = mockStatic(
            McpClientUtils.class, CALLS_REAL_METHODS)) {

            mcpClientUtilsMockedStatic.when(() -> McpClientUtils.createMcpSyncClient(any(), any(), any()))
                .thenReturn(mcpSyncClient);

            ToolCallbackProviderFunction toolCallbackProviderFunction = new McpClientTool(null)
                .getClusterElementDefinition()
                .getElement();

            toolCallbackProvider = toolCallbackProviderFunction.apply(inputParameters, connectionParameters, context);
        }

        ToolCallback[] toolCallbacks = toolCallbackProvider.getToolCallbacks();

        assertThat(toolCallbacks).hasSize(1);

        toolCallbacks[0].call(
            "{}",
            new ToolContext(createToolContext()));

        ArgumentCaptor<McpSchema.CallToolRequest> callToolRequestArgumentCaptor = ArgumentCaptor.forClass(
            McpSchema.CallToolRequest.class);

        verify(mcpSyncClient).callTool(callToolRequestArgumentCaptor.capture());

        McpSchema.CallToolRequest callToolRequest = callToolRequestArgumentCaptor.getValue();

        assertThat(callToolRequest.meta())
            .doesNotContainKeys(ChatMemory.CONVERSATION_ID, AiAgentToolContext.KEY)
            .containsEntry("tenantHint", "tenant-1");
    }

    @Test
    void testApplyReturnsAnMcpToolsProvider() throws Exception {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        try (MockedStatic<McpClientUtils> mcpClientUtilsMockedStatic = mockStatic(
            McpClientUtils.class, CALLS_REAL_METHODS)) {

            mcpClientUtilsMockedStatic.when(() -> McpClientUtils.createMcpSyncClient(any(), any(), any()))
                .thenReturn(mcpSyncClient);

            McpToolsProviderFunction mcpToolsProviderFunction = new McpClientTool(null)
                .getClusterElementDefinition()
                .getElement();

            McpToolsProvider mcpToolsProvider = mcpToolsProviderFunction.apply(
                MockParametersFactory.create(Map.of()), MockParametersFactory.create(Map.of()), mock(Context.class));

            assertThat(mcpToolsProvider.listTools()).hasSize(3);
        }
    }

    @Test
    void testApplyClosesTheClientWhenInitializeFails() {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        when(mcpSyncClient.initialize()).thenThrow(new IllegalStateException("connection refused"));

        try (MockedStatic<McpClientUtils> mcpClientUtilsMockedStatic = mockStatic(
            McpClientUtils.class, CALLS_REAL_METHODS)) {

            mcpClientUtilsMockedStatic.when(() -> McpClientUtils.createMcpSyncClient(any(), any(), any()))
                .thenReturn(mcpSyncClient);

            McpToolsProviderFunction mcpToolsProviderFunction = new McpClientTool(null)
                .getClusterElementDefinition()
                .getElement();

            assertThatThrownBy(() -> mcpToolsProviderFunction.apply(
                MockParametersFactory.create(Map.of()), MockParametersFactory.create(Map.of()), mock(Context.class)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("connection refused");
        }

        verify(mcpSyncClient).closeGracefully();
    }

    @Test
    void testApplyClosesTheClientWhenTheToolFilterCannotBeCreated() {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        try (MockedStatic<McpClientUtils> mcpClientUtilsMockedStatic = mockStatic(
            McpClientUtils.class, CALLS_REAL_METHODS)) {

            mcpClientUtilsMockedStatic.when(() -> McpClientUtils.createMcpSyncClient(any(), any(), any()))
                .thenReturn(mcpSyncClient);
            mcpClientUtilsMockedStatic.when(() -> McpClientUtils.createToolFilter(any()))
                .thenThrow(new IllegalArgumentException("invalid tool filter"));

            McpToolsProviderFunction mcpToolsProviderFunction = new McpClientTool(null)
                .getClusterElementDefinition()
                .getElement();

            assertThatThrownBy(() -> mcpToolsProviderFunction.apply(
                MockParametersFactory.create(Map.of()), MockParametersFactory.create(Map.of()), mock(Context.class)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("invalid tool filter");
        }

        verify(mcpSyncClient).closeGracefully();
    }

    private static McpSyncClient createMcpSyncClient() {
        McpSyncClient mcpSyncClient = mock(McpSyncClient.class);

        when(mcpSyncClient.getClientCapabilities()).thenReturn(
            McpSchema.ClientCapabilities.builder()
                .build());
        when(mcpSyncClient.getClientInfo()).thenReturn(
            McpSchema.Implementation.builder("bytechef", "1.0")
                .build());
        when(mcpSyncClient.listTools()).thenReturn(
            McpSchema.ListToolsResult.builder(
                List.of(
                    createTool("notion-search", "Searches Notion"), createTool("notion-fetch", "Fetches a page"),
                    createTool("notion-create-pages", "Creates pages")))
                .build());

        return mcpSyncClient;
    }

    private static McpSchema.Tool createTool(String name, String description) {
        return McpSchema.Tool.builder(name, Map.of("type", "object", "properties", Map.of()))
            .description(description)
            .build();
    }

    private static Map<String, Object> createToolContext() {
        Map<String, Object> toolContext = new HashMap<>(
            new AiAgentToolContext(mock(ActionContext.class), new AiAgentToolContext.SseTransport()).toMap());

        toolContext.put(ChatMemory.CONVERSATION_ID, "conversation-1");
        toolContext.put("tenantHint", "tenant-1");

        return toolContext;
    }
}
