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

import static com.bytechef.component.mcp.client.constant.McpClientConstants.EXCLUDE;
import static com.bytechef.component.mcp.client.constant.McpClientConstants.INCLUDE;
import static com.bytechef.component.mcp.client.constant.McpClientConstants.TOOLS_TO_EXCLUDE;
import static com.bytechef.component.mcp.client.constant.McpClientConstants.TOOLS_TO_INCLUDE;
import static com.bytechef.component.mcp.client.constant.McpClientConstants.TOOL_FILTER_TYPE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.mcp.client.util.McpClientUtils;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.definition.ai.agent.McpToolMetadata;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermission;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.mcp.McpToolFilter;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
class McpClientToolsProviderTest {

    @Test
    void testListToolsReturnsTheExactRemoteNamesOfTheIncludedTools() {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        McpToolFilter toolFilter = McpClientUtils.createToolFilter(
            MockParametersFactory.create(
                Map.of(TOOL_FILTER_TYPE, INCLUDE, TOOLS_TO_INCLUDE, List.of("notion-search", "notion-fetch"))));

        McpClientToolsProvider mcpClientToolsProvider = new McpClientToolsProvider(mcpSyncClient, toolFilter, null);

        List<McpRemoteTool> mcpRemoteTools = mcpClientToolsProvider.listTools();

        assertThat(mcpRemoteTools)
            .extracting(McpRemoteTool::name)
            .containsExactly("notion-search", "notion-fetch");
        assertThat(mcpRemoteTools.getFirst()
            .description()).isEqualTo("Searches Notion");
        assertThat(mcpRemoteTools.getFirst()
            .inputSchema()).containsEntry("type", "object");
    }

    @Test
    void testListToolsCarriesTheTitleTheOutputSchemaAndTheAnnotations() {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        when(mcpSyncClient.listTools()).thenReturn(
            McpSchema.ListToolsResult.builder(
                List.of(
                    McpSchema.Tool.builder("notion-search", Map.of("type", "object"))
                        .title("Search Notion")
                        .outputSchema(Map.of("type", "object"))
                        .annotations(
                            McpSchema.ToolAnnotations.builder()
                                .readOnlyHint(true)
                                .build())
                        .build()))
                .build());

        McpClientToolsProvider mcpClientToolsProvider = new McpClientToolsProvider(
            mcpSyncClient, McpClientUtils.createToolFilter(MockParametersFactory.create(Map.of())), null);

        McpRemoteTool mcpRemoteTool = mcpClientToolsProvider.listTools()
            .getFirst();

        assertThat(mcpRemoteTool.title()).isEqualTo("Search Notion");
        assertThat(mcpRemoteTool.outputSchema()).containsEntry("type", "object");
        assertThat(mcpRemoteTool.annotations()).containsEntry("readOnlyHint", true);
    }

    @Test
    void testListToolsLeavesOutTheExcludedTools() {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        McpToolFilter toolFilter = McpClientUtils.createToolFilter(
            MockParametersFactory.create(Map.of(TOOL_FILTER_TYPE, EXCLUDE, TOOLS_TO_EXCLUDE, List.of("notion-fetch"))));

        McpClientToolsProvider mcpClientToolsProvider = new McpClientToolsProvider(mcpSyncClient, toolFilter, null);

        assertThat(mcpClientToolsProvider.listTools())
            .extracting(McpRemoteTool::name)
            .containsExactly("notion-search", "notion-create-pages");
    }

    @Test
    void testCallToolPassesTheArgumentsAndReturnsTheRemoteResult() {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        when(mcpSyncClient.callTool(any(McpSchema.CallToolRequest.class))).thenReturn(
            McpSchema.CallToolResult.builder()
                .textContent(List.of("not found"))
                .isError(true)
                .build());

        McpClientToolsProvider mcpClientToolsProvider = new McpClientToolsProvider(
            mcpSyncClient, McpClientUtils.createToolFilter(MockParametersFactory.create(Map.of())), null);

        Map<String, Object> result = mcpClientToolsProvider.callTool(
            "notion-search", Map.of("query", "roadmap", TOOL_FILTER_TYPE, EXCLUDE));

        ArgumentCaptor<McpSchema.CallToolRequest> callToolRequestArgumentCaptor = ArgumentCaptor.forClass(
            McpSchema.CallToolRequest.class);

        verify(mcpSyncClient).callTool(callToolRequestArgumentCaptor.capture());

        McpSchema.CallToolRequest callToolRequest = callToolRequestArgumentCaptor.getValue();

        assertThat(callToolRequest.name()).isEqualTo("notion-search");
        assertThat(callToolRequest.arguments())
            .containsEntry("query", "roadmap")
            .containsEntry(TOOL_FILTER_TYPE, EXCLUDE);
        assertThat(result).containsEntry("isError", true);
        assertThat(result.get("content")).isEqualTo(List.of(Map.of("type", "text", "text", "not found")));
    }

    @Test
    void testCallToolRejectsAToolTheFilterLeavesOut() {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        McpToolFilter toolFilter = McpClientUtils.createToolFilter(
            MockParametersFactory
                .create(Map.of(TOOL_FILTER_TYPE, INCLUDE, TOOLS_TO_INCLUDE, List.of("notion-search"))));

        McpClientToolsProvider mcpClientToolsProvider = new McpClientToolsProvider(mcpSyncClient, toolFilter, null);

        assertThatThrownBy(() -> mcpClientToolsProvider.callTool("notion-fetch", Map.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("notion-fetch");

        verify(mcpSyncClient, never()).callTool(any(McpSchema.CallToolRequest.class));
    }

    @Test
    void testCloseClosesTheClient() {
        McpSyncClient mcpSyncClient = createMcpSyncClient();

        McpClientToolsProvider mcpClientToolsProvider = new McpClientToolsProvider(
            mcpSyncClient, McpClientUtils.createToolFilter(MockParametersFactory.create(Map.of())), null);

        mcpClientToolsProvider.close();

        verify(mcpSyncClient).closeGracefully();
    }

    @Test
    void testGetToolCallbacksMarksEachTool() {
        McpClientToolsProvider mcpClientToolsProvider = createPermissionsProvider(
            createAnnotatedMcpSyncClient(), Map.of("delete-page", "block"), List.of("list-pages"));

        assertThat(getPermissions(mcpClientToolsProvider)).containsExactly(
            McpToolPermission.ALLOW, McpToolPermission.ASK);
    }

    @Test
    void testMarkUsesTheRemoteNameWhenTheCallbackNameDiffers() {
        String remoteName = "pages.create item";
        McpSyncClient mcpSyncClient = createMcpSyncClient(createTool(remoteName, "Creates an item"));

        McpClientToolsProvider askProvider = createPermissionsProvider(
            mcpSyncClient, Map.of(remoteName, "ask"), List.of());

        ToolDefinition toolDefinition = askProvider.getToolCallbacks()[0].getToolDefinition();

        assertThat(toolDefinition.name()).isNotEqualTo(remoteName);
        assertThat(getPermissions(askProvider)).containsExactly(McpToolPermission.ASK);

        McpClientToolsProvider blockProvider = createPermissionsProvider(
            mcpSyncClient, Map.of(remoteName, "block"), List.of());

        assertThat(blockProvider.getToolCallbacks()).isEmpty();
    }

    @Test
    void testReadOnlyHintAddedAfterSavingDoesNotAllow() {
        McpClientToolsProvider mcpClientToolsProvider = createPermissionsProvider(
            createAnnotatedMcpSyncClient(), Map.of("delete-page", "block"), List.of());

        assertThat(getPermissions(mcpClientToolsProvider)).containsExactly(
            McpToolPermission.ASK, McpToolPermission.ASK);
    }

    @Test
    void testLegacyModesCarryNoMark() {
        for (Map<String, Object> parameters : List.<Map<String, Object>>of(
            Map.of(), Map.of(TOOL_FILTER_TYPE, "all"),
            Map.of(TOOL_FILTER_TYPE, INCLUDE, TOOLS_TO_INCLUDE, List.of("notion-search")),
            Map.of(TOOL_FILTER_TYPE, EXCLUDE, TOOLS_TO_EXCLUDE, List.of("notion-fetch")))) {

            McpClientToolsProvider mcpClientToolsProvider = createProvider(createMcpSyncClient(), parameters);

            assertThat(getPermissions(mcpClientToolsProvider)).isNotEmpty()
                .containsOnlyNulls();
        }
    }

    @Test
    void testListToolsReturnsOnlyAllowedTools() {
        McpClientToolsProvider mcpClientToolsProvider = createPermissionsProvider(
            createAnnotatedMcpSyncClient(), Map.of("delete-page", "block"), List.of("list-pages"));

        assertThat(mcpClientToolsProvider.listTools())
            .extracting(McpRemoteTool::name)
            .containsExactly("list-pages");
    }

    @Test
    void testCallToolRejectsAnAskFirstTool() {
        McpSyncClient mcpSyncClient = createAnnotatedMcpSyncClient();

        McpClientToolsProvider mcpClientToolsProvider = createPermissionsProvider(
            mcpSyncClient, Map.of("delete-page", "block"), List.of("list-pages"));

        assertThatThrownBy(() -> mcpClientToolsProvider.callTool("create-page", Map.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("create-page");

        verify(mcpSyncClient, never()).callTool(any(McpSchema.CallToolRequest.class));
    }

    private static McpClientToolsProvider createPermissionsProvider(
        McpSyncClient mcpSyncClient, Map<String, String> toolPermissions, List<String> knownReadOnlyTools) {

        return createProvider(
            mcpSyncClient,
            Map.of(
                TOOL_FILTER_TYPE, McpToolPermissions.PERMISSIONS,
                McpToolPermissions.READ_ONLY_TOOLS_PERMISSION, "allow",
                McpToolPermissions.WRITE_TOOLS_PERMISSION, "ask",
                McpToolPermissions.TOOL_PERMISSIONS, toolPermissions,
                McpToolPermissions.KNOWN_READ_ONLY_TOOLS, knownReadOnlyTools));
    }

    private static McpClientToolsProvider createProvider(McpSyncClient mcpSyncClient, Map<String, Object> parameters) {
        return new McpClientToolsProvider(
            mcpSyncClient, McpClientUtils.createToolFilter(MockParametersFactory.create(parameters)),
            McpToolPermissions.isPermissionsMode(parameters) ? McpToolPermissions.of(parameters) : null);
    }

    private static McpSyncClient createAnnotatedMcpSyncClient() {
        return createMcpSyncClient(
            McpSchema.Tool.builder("list-pages", Map.of("type", "object", "properties", Map.of()))
                .description("Lists pages")
                .annotations(
                    McpSchema.ToolAnnotations.builder()
                        .readOnlyHint(true)
                        .build())
                .build(),
            createTool("create-page", "Creates a page"), createTool("delete-page", "Deletes a page"));
    }

    private static List<McpToolPermission> getPermissions(McpClientToolsProvider mcpClientToolsProvider) {
        return Arrays.stream(mcpClientToolsProvider.getToolCallbacks())
            .map(ToolCallback::getToolMetadata)
            .map(McpToolMetadata::getPermission)
            .toList();
    }

    private static McpSyncClient createMcpSyncClient() {
        return createMcpSyncClient(
            createTool("notion-search", "Searches Notion"), createTool("notion-fetch", "Fetches a page"),
            createTool("notion-create-pages", "Creates pages"));
    }

    private static McpSyncClient createMcpSyncClient(McpSchema.Tool... tools) {
        McpSyncClient mcpSyncClient = mock(McpSyncClient.class);

        when(mcpSyncClient.getClientCapabilities()).thenReturn(
            McpSchema.ClientCapabilities.builder()
                .build());
        when(mcpSyncClient.getClientInfo()).thenReturn(
            McpSchema.Implementation.builder("bytechef", "1.0")
                .build());
        when(mcpSyncClient.listTools()).thenReturn(
            McpSchema.ListToolsResult.builder(List.of(tools))
                .build());

        return mcpSyncClient;
    }

    private static McpSchema.Tool createTool(String name, String description) {
        return McpSchema.Tool.builder(name, Map.of("type", "object", "properties", Map.of()))
            .description(description)
            .build();
    }
}
