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

import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
class ManagementMcpServerApprovalHintsTest {

    @Test
    void testAttachApprovalHintsMarksGatedToolsDestructiveAndReadToolsReadOnly() {
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications =
            ManagementMcpServerConfiguration.attachApprovalHints(
                List.of(
                    toolSpecification("publishProject", null), toolSpecification("deleteWorkflow", null),
                    toolSpecification("searchWorkflows", null), toolSpecification("createProject", null)),
                Set.of("publishProject"));

        Map<String, McpSchema.ToolAnnotations> annotations = toolSpecifications.stream()
            .map(McpServerFeatures.AsyncToolSpecification::tool)
            .collect(Collectors.toMap(McpSchema.Tool::name, McpSchema.Tool::annotations));

        assertThat(List.of(annotations.get("publishProject"), annotations.get("deleteWorkflow")))
            .allSatisfy(toolAnnotations -> {
                assertThat(toolAnnotations.readOnlyHint()).isFalse();
                assertThat(toolAnnotations.destructiveHint()).isTrue();
            });
        assertThat(annotations.get("searchWorkflows")
            .readOnlyHint()).isTrue();
        assertThat(annotations.get("createProject")).satisfies(toolAnnotations -> {
            assertThat(toolAnnotations.readOnlyHint()).isFalse();
            assertThat(toolAnnotations.destructiveHint()).isFalse();
        });
    }

    @Test
    void testAttachApprovalHintsKeepsAnnotationsAToolAlreadyCarries() {
        McpServerFeatures.AsyncToolSpecification annotatedToolSpecification = toolSpecification(
            "deleteWorkflow", McpSchema.ToolAnnotations.builder()
                .readOnlyHint(true)
                .build());

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications =
            ManagementMcpServerConfiguration.attachApprovalHints(
                List.of(annotatedToolSpecification), Set.of("deleteWorkflow"));

        assertThat(toolSpecifications.getFirst()).isSameAs(annotatedToolSpecification);
    }

    @Test
    void testAttachApprovalHintsKeepsTheTitleAndAddsHintsToAViewerTool() {
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications =
            ManagementMcpServerConfiguration.attachApprovalHints(
                List.of(
                    toolSpecification("testWorkflow", titleAnnotations("Test Workflow")),
                    toolSpecification("getWorkflowExecution", titleAnnotations("Get Workflow Execution"))),
                Set.of("testWorkflow"));

        Map<String, McpSchema.ToolAnnotations> annotations = toolSpecifications.stream()
            .map(McpServerFeatures.AsyncToolSpecification::tool)
            .collect(Collectors.toMap(McpSchema.Tool::name, McpSchema.Tool::annotations));

        assertThat(annotations.get("testWorkflow")).satisfies(toolAnnotations -> {
            assertThat(toolAnnotations.title()).isEqualTo("Test Workflow");
            assertThat(toolAnnotations.readOnlyHint()).isFalse();
            assertThat(toolAnnotations.destructiveHint()).isTrue();
        });
        assertThat(annotations.get("getWorkflowExecution")).satisfies(toolAnnotations -> {
            assertThat(toolAnnotations.title()).isEqualTo("Get Workflow Execution");
            assertThat(toolAnnotations.readOnlyHint()).isTrue();
        });
    }

    private static McpSchema.ToolAnnotations titleAnnotations(String title) {
        return McpSchema.ToolAnnotations.builder()
            .title(title)
            .build();
    }

    private static McpServerFeatures.AsyncToolSpecification toolSpecification(
        String toolName, McpSchema.ToolAnnotations toolAnnotations) {

        McpSchema.Tool tool = McpSchema.Tool.builder(toolName, Map.of("type", "object"))
            .description(toolName + " description")
            .annotations(toolAnnotations)
            .build();

        return new McpServerFeatures.AsyncToolSpecification(
            tool,
            (exchange, callToolRequest) -> Mono.just(McpSchema.CallToolResult.builder()
                .content(List.of())
                .build()));
    }
}
