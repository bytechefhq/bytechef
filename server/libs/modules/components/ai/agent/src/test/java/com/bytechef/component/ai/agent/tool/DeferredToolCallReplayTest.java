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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;

/**
 * @author Ivica Cardic
 */
class DeferredToolCallReplayTest {

    private static final String SAVED_BEFORE_UPGRADE_NOT_EXECUTED_RESULT =
        "Not executed: another tool call in this turn paused the conversation for a human response. Call this " +
            "tool again if it is still needed.";

    @Test
    void testReplaysCallSavedWithTheMarkerOfEarlierVersions() {
        DeferredToolCallReplay deferredToolCallReplay = DeferredToolCallReplay.of(
            List.of(
                new UserMessage("Book Paris and look up Rome"),
                AssistantMessage.builder()
                    .content("")
                    .toolCalls(
                        List.of(
                            new AssistantMessage.ToolCall("call-1", "function", "approve", "{}"),
                            new AssistantMessage.ToolCall("call-2", "function", "lookUp", "{\"city\":\"Rome\"}")))
                    .build(),
                ToolResponseMessage.builder()
                    .responses(
                        List.of(
                            new ToolResponseMessage.ToolResponse("call-1", "approve", "{\"approved\":true}"),
                            new ToolResponseMessage.ToolResponse(
                                "call-2", "lookUp", SAVED_BEFORE_UPGRADE_NOT_EXECUTED_RESULT)))
                    .build()));

        assertThat(deferredToolCallReplay.toolCalls())
            .extracting(AssistantMessage.ToolCall::name)
            .containsExactly("lookUp");
    }

    @Test
    void testNotExecutedMarkerMatchesEarlierVersions() {
        assertThat(SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT)
            .isEqualTo(SAVED_BEFORE_UPGRADE_NOT_EXECUTED_RESULT);
    }
}
