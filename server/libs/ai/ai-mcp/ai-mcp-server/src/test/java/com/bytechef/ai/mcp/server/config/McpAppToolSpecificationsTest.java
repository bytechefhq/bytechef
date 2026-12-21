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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class McpAppToolSpecificationsTest {

    @Test
    void testAttachMcpAppUiDecoratesContributedDescriptorTool() {
        McpAppUiDescriptor descriptor = new McpAppUiDescriptor(
            "ui://bytechef/data-table-viewer", "Data Table Viewer", "Data table", "Data table viewer",
            text -> Map.of("rows", List.of()));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications =
            McpAppToolSpecifications.attachMcpAppUi(
                List.of(toolSpecification("queryDataTable"), toolSpecification("otherTool")),
                Map.of("queryDataTable", descriptor));

        McpSchema.Tool queryDataTableTool = toolSpecifications.getFirst()
            .tool();

        assertThat(queryDataTableTool.meta())
            .containsEntry("ui", Map.of("resourceUri", "ui://bytechef/data-table-viewer"));
        assertThat(queryDataTableTool.annotations()).satisfies(toolAnnotations -> {
            assertThat(toolAnnotations.title()).isEqualTo("Query Data Table");
            assertThat(toolAnnotations.readOnlyHint()).isNull();
        });
        assertThat(queryDataTableTool.title()).isEqualTo("Query Data Table");

        assertThat(toolSpecifications.getLast()
            .tool()
            .meta()).isNull();
    }

    @Test
    void testWithShapedStructuredContentAppliesShaper() {
        McpAppUiDescriptor descriptor = new McpAppUiDescriptor(
            "ui://bytechef/file-viewer", "File Viewer", "File", "File viewer", text -> Map.of("content", "hello"));

        McpSchema.CallToolResult callToolResult = McpAppToolSpecifications.withShapedStructuredContent(
            textResult("{\"name\":\"a.txt\",\"content\":\"hello\"}"), descriptor);

        assertThat(callToolResult.structuredContent()).isEqualTo(Map.of("content", "hello"));
    }

    @Test
    void testWithShapedStructuredContentLeavesErrorAndNullShapeUntouched() {
        McpAppUiDescriptor descriptor =
            new McpAppUiDescriptor("ui://bytechef/file-viewer", "File Viewer", "File", "File viewer", text -> null);

        McpSchema.CallToolResult nullShapeResult = textResult("{}");

        assertThat(McpAppToolSpecifications.withShapedStructuredContent(nullShapeResult, descriptor))
            .isSameAs(nullShapeResult);

        McpSchema.CallToolResult errorResult = McpSchema.CallToolResult.builder()
            .content(List.of(McpSchema.TextContent.builder("boom")
                .build()))
            .isError(true)
            .build();

        assertThat(McpAppToolSpecifications.withShapedStructuredContent(
            errorResult,
            new McpAppUiDescriptor("ui://bytechef/file-viewer", "File Viewer", "File", "File viewer",
                text -> Map.of("x", "y"))))
                    .isSameAs(errorResult);
    }

    @Test
    void testWithShapedStructuredContentLeavesTheResultUntouchedWhenTheShaperFails() {
        McpAppUiDescriptor descriptor = new McpAppUiDescriptor(
            "ui://bytechef/workflow-viewer", "Workflow Viewer", "Workflow", "Workflow viewer",
            text -> {
                throw new IllegalArgumentException("not json");
            });

        McpSchema.CallToolResult plainTextResult = textResult("not json at all");

        assertThat(McpAppToolSpecifications.withShapedStructuredContent(plainTextResult, descriptor))
            .isSameAs(plainTextResult);
    }

    private static McpSchema.CallToolResult textResult(String text) {
        return McpSchema.CallToolResult.builder()
            .content(List.of(McpSchema.TextContent.builder(text)
                .build()))
            .build();
    }

    private static McpServerFeatures.AsyncToolSpecification toolSpecification(String toolName) {
        McpSchema.Tool tool = McpSchema.Tool.builder(toolName, Map.of("type", "object"))
            .description(toolName + " description")
            .build();

        return new McpServerFeatures.AsyncToolSpecification(
            tool,
            (exchange, callToolRequest) -> Mono.just(McpSchema.CallToolResult.builder()
                .content(List.of())
                .build()));
    }
}
