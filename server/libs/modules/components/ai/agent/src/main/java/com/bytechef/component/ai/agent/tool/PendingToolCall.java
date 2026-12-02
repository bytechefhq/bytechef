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

package com.bytechef.component.ai.agent.tool;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One tool call of the model round that is waiting for its result.
 *
 * @param requestId            the marker-based request id of a sub-workflow call; {@code null} for human and gated
 *                             calls, and for a sub-workflow call read from the legacy single-call shape. It is the
 *                             call's own suspended tool result, except for a gated sub-workflow tool that was approved:
 *                             that call keeps the gate's suspended tool result and gets the sub-workflow's request id
 * @param clusterElementCallId the recorded call of the tool that suspended; set together with {@code workflowNodeName}
 *                             or not at all
 * @author Ivica Cardic
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PendingToolCall(
    String toolCallId, String suspendedToolResult, @Nullable String requestId, @Nullable String clusterElementCallId,
    @Nullable String workflowNodeName) {

    public PendingToolCall {
        Objects.requireNonNull(toolCallId, "The stored agent tool suspension has no pending tool call id");
        Objects.requireNonNull(suspendedToolResult, "The stored agent tool suspension has no suspended tool result");

        if (requestId != null && requestId.isBlank()) {
            throw new IllegalArgumentException(
                "The pending tool call '" + toolCallId + "' has a blank sub-workflow request id");
        }

        if ((clusterElementCallId == null) != (workflowNodeName == null)) {
            throw new IllegalArgumentException(
                "The pending tool call '" + toolCallId + "' has a cluster element call id and workflow node name " +
                    "that are not set together: " + clusterElementCallId + ", " + workflowNodeName);
        }
    }
}
