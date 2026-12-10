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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.getting.started.signal.AutomationGettingStartedSignalRecorder;
import io.modelcontextprotocol.server.McpAsyncServerExchange;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
class GettingStartedSignalToolSpecificationsTest {

    private final AutomationGettingStartedSignalRecorder signalRecorder =
        mock(AutomationGettingStartedSignalRecorder.class);

    @Test
    void testSuccessfulCallIsRecorded() {
        McpSchema.CallToolResult callToolResult = callTool(false);

        assertThat(callToolResult.isError()).isFalse();

        verify(signalRecorder).record();
    }

    @Test
    void testFailedCallIsNotRecorded() {
        McpSchema.CallToolResult callToolResult = callTool(true);

        assertThat(callToolResult.isError()).isTrue();

        verify(signalRecorder, never()).record();
    }

    private McpSchema.CallToolResult callTool(boolean error) {
        McpSchema.Tool tool = McpSchema.Tool.builder()
            .name("listProjects")
            .inputSchema(Map.of("type", "object"))
            .build();

        McpSchema.CallToolResult result = McpSchema.CallToolResult.builder()
            .addTextContent("[]")
            .isError(error)
            .build();

        McpServerFeatures.AsyncToolSpecification toolSpecification = new McpServerFeatures.AsyncToolSpecification(
            tool, (exchange, callToolRequest) -> Mono.just(result));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications =
            GettingStartedSignalToolSpecifications.recordSuccessfulCalls(List.of(toolSpecification), signalRecorder);

        McpServerFeatures.AsyncToolSpecification recordingToolSpecification = toolSpecifications.getFirst();

        McpSchema.CallToolRequest callToolRequest = McpSchema.CallToolRequest.builder()
            .name("listProjects")
            .arguments(Map.of())
            .build();

        return recordingToolSpecification.callHandler()
            .apply(mock(McpAsyncServerExchange.class), callToolRequest)
            .block();
    }
}
