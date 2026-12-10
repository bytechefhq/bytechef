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

import com.bytechef.automation.getting.started.signal.AutomationGettingStartedSignalRecorder;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;

/**
 * @author Ivica Cardic
 */
final class GettingStartedSignalToolSpecifications {

    private GettingStartedSignalToolSpecifications() {
    }

    static List<McpServerFeatures.AsyncToolSpecification> recordSuccessfulCalls(
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications,
        AutomationGettingStartedSignalRecorder signalRecorder) {

        return toolSpecifications.stream()
            .map(toolSpecification -> recordSuccessfulCalls(toolSpecification, signalRecorder))
            .toList();
    }

    private static McpServerFeatures.AsyncToolSpecification recordSuccessfulCalls(
        McpServerFeatures.AsyncToolSpecification toolSpecification,
        AutomationGettingStartedSignalRecorder signalRecorder) {

        return new McpServerFeatures.AsyncToolSpecification(
            toolSpecification.tool(),
            (exchange, callToolRequest) -> toolSpecification.callHandler()
                .apply(exchange, callToolRequest)
                .doOnNext(callToolResult -> recordSuccessfulCall(callToolResult, signalRecorder)));
    }

    private static void recordSuccessfulCall(
        McpSchema.CallToolResult callToolResult, AutomationGettingStartedSignalRecorder signalRecorder) {

        if (!Boolean.TRUE.equals(callToolResult.isError())) {
            signalRecorder.record();
        }
    }
}
