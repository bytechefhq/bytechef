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

import com.bytechef.component.mcp.client.util.McpClientUtils;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProvider;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Map;
import org.springframework.ai.mcp.McpConnectionInfo;
import org.springframework.ai.mcp.McpToolFilter;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;

/**
 * @author Ivica Cardic
 */
class McpClientToolsProvider implements McpToolsProvider {

    private static final TypeRef<Map<String, Object>> MAP_TYPE_REF = new TypeRef<>() {};

    private final McpSyncClient mcpSyncClient;
    private final ToolCallbackProvider toolCallbackProvider;
    private final McpToolFilter toolFilter;

    McpClientToolsProvider(McpSyncClient mcpSyncClient, McpToolFilter toolFilter) {
        this.mcpSyncClient = mcpSyncClient;
        this.toolCallbackProvider = McpClientTool.createToolCallbackProvider(mcpSyncClient, toolFilter);
        this.toolFilter = toolFilter;
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return toolCallbackProvider.getToolCallbacks();
    }

    @Override
    public List<McpRemoteTool> listTools() {
        McpConnectionInfo mcpConnectionInfo = McpConnectionInfo.builder()
            .clientCapabilities(mcpSyncClient.getClientCapabilities())
            .clientInfo(mcpSyncClient.getClientInfo())
            .initializeResult(mcpSyncClient.getCurrentInitializationResult())
            .build();

        McpSchema.ListToolsResult listToolsResult = McpClientUtils.translateAuthorizationErrors(
            mcpSyncClient::listTools);

        List<McpSchema.Tool> tools = listToolsResult.tools();

        return tools.stream()
            .filter(tool -> toolFilter.test(mcpConnectionInfo, tool))
            .map(McpClientToolsProvider::toMcpRemoteTool)
            .toList();
    }

    @Override
    public Map<String, Object> callTool(String name, Map<String, Object> arguments) {
        List<McpRemoteTool> mcpRemoteTools = listTools();

        boolean toolListed = mcpRemoteTools.stream()
            .anyMatch(mcpRemoteTool -> name.equals(mcpRemoteTool.name()));

        if (!toolListed) {
            throw new IllegalArgumentException("The MCP server does not provide a tool named " + name);
        }

        McpSchema.CallToolResult callToolResult = McpClientUtils.translateAuthorizationErrors(
            () -> mcpSyncClient.callTool(new McpSchema.CallToolRequest(name, arguments)));

        McpJsonMapper mcpJsonMapper = McpJsonDefaults.getMapper();

        return mcpJsonMapper.convertValue(callToolResult, MAP_TYPE_REF);
    }

    @Override
    public void close() {
        mcpSyncClient.closeGracefully();
    }

    private static McpRemoteTool toMcpRemoteTool(McpSchema.Tool tool) {
        McpSchema.ToolAnnotations toolAnnotations = tool.annotations();

        Map<String, Object> annotations = null;

        if (toolAnnotations != null) {
            McpJsonMapper mcpJsonMapper = McpJsonDefaults.getMapper();

            annotations = mcpJsonMapper.convertValue(toolAnnotations, MAP_TYPE_REF);
        }

        return new McpRemoteTool(
            tool.name(), tool.title(), tool.description(), tool.inputSchema(), tool.outputSchema(), annotations);
    }
}
