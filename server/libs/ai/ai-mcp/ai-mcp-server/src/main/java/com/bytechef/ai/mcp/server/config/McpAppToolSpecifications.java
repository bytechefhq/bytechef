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

package com.bytechef.ai.mcp.server.config;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.platform.mcp.server.McpApps;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
final class McpAppToolSpecifications {

    private static final Logger log = LoggerFactory.getLogger(McpAppToolSpecifications.class);

    private McpAppToolSpecifications() {
    }

    static List<McpServerFeatures.AsyncToolSpecification> attachMcpAppUi(
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications,
        Map<String, McpAppUiDescriptor> descriptors) {

        return toolSpecifications.stream()
            .map(toolSpecification -> {
                McpSchema.Tool tool = toolSpecification.tool();

                McpAppUiDescriptor descriptor = descriptors.get(tool.name());

                return descriptor == null
                    ? toolSpecification
                    : toMcpAppToolSpecification(toolSpecification, descriptor);
            })
            .toList();
    }

    private static McpServerFeatures.AsyncToolSpecification toMcpAppToolSpecification(
        McpServerFeatures.AsyncToolSpecification toolSpecification, McpAppUiDescriptor descriptor) {

        McpSchema.Tool tool = toolSpecification.tool();

        McpSchema.Tool.Builder toolBuilder = McpSchema.Tool.builder(tool.name(), tool.inputSchema())
            .description(tool.description())
            .meta(McpApps.getToolMeta(descriptor.resourceUri()));

        String title = tool.title() == null ? toToolTitle(tool.name()) : tool.title();

        toolBuilder.title(title);

        if (tool.outputSchema() != null) {
            toolBuilder.outputSchema(tool.outputSchema());
        }

        if (tool.icons() != null) {
            toolBuilder.icons(tool.icons());
        }

        toolBuilder.annotations(McpSchema.ToolAnnotations.builder()
            .title(title)
            .readOnlyHint(true)
            .build());

        var delegateCallHandler = toolSpecification.callHandler();

        return new McpServerFeatures.AsyncToolSpecification(
            toolBuilder.build(),
            (exchange, callToolRequest) -> delegateCallHandler.apply(exchange, callToolRequest)
                .map(callToolResult -> withShapedStructuredContent(callToolResult, descriptor)));
    }

    private static String toToolTitle(String toolName) {
        String words = toolName.replaceAll("([a-z0-9])([A-Z])", "$1 $2");

        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static McpSchema.CallToolResult withShapedStructuredContent(
        McpSchema.CallToolResult callToolResult, McpAppUiDescriptor descriptor) {

        if (Boolean.TRUE.equals(callToolResult.isError()) || callToolResult.structuredContent() != null) {
            return callToolResult;
        }

        McpSchema.TextContent firstTextContent = callToolResult.content()
            .stream()
            .filter(McpSchema.TextContent.class::isInstance)
            .map(McpSchema.TextContent.class::cast)
            .findFirst()
            .orElse(null);

        if (firstTextContent == null) {
            return callToolResult;
        }

        Map<String, Object> structuredContent;

        try {
            structuredContent = descriptor.structuredContentShaper()
                .apply(firstTextContent.text());
        } catch (RuntimeException exception) {
            log.warn("MCP App structuredContent shaper failed for {}; structuredContent omitted",
                descriptor.resourceUri(), exception);

            return callToolResult;
        }

        if (structuredContent == null) {
            return callToolResult;
        }

        return McpSchema.CallToolResult.builder()
            .content(callToolResult.content())
            .structuredContent(structuredContent)
            .build();
    }
}
