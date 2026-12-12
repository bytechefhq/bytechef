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

package com.bytechef.platform.ai.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.ai.util.ToolCallHolder.ToolCall;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ToolCallHolderTest {

    @AfterEach
    void afterEach() {
        ToolCallHolder.getAndClear();
    }

    @Test
    void testRecordWithoutStartRecordsNothing() {
        String result = ToolCallHolder.record("search", "{}", () -> "found");

        assertThat(result).isEqualTo("found");
        assertThat(ToolCallHolder.getAndClear()).isEmpty();
    }

    @Test
    void testRecordKeepsTheOrderOfTheCalls() {
        ToolCallHolder.start();

        ToolCallHolder.record("search", "{}", () -> "found");
        ToolCallHolder.record("createTicket", "{}", () -> "created");
        ToolCallHolder.record("search", "{}", () -> "found");

        assertThat(ToolCallHolder.getAndClear()).containsExactly(
            new ToolCall("search", "{}", "found"), new ToolCall("createTicket", "{}", "created"),
            new ToolCall("search", "{}", "found"));
    }

    @Test
    void testRecordSkipsCallsMadeInsideAnotherToolCall() {
        ToolCallHolder.start();

        ToolCallHolder.record("askSubagent", "{}", () -> ToolCallHolder.record("search", "{}", () -> "found"));
        ToolCallHolder.record("createTicket", "{}", () -> "created");

        assertThat(ToolCallHolder.getAndClear()).containsExactly(
            new ToolCall("askSubagent", "{}", "found"), new ToolCall("createTicket", "{}", "created"));
    }

    @Test
    void testRecordCountsAFailedCallAndRestoresTheDepth() {
        ToolCallHolder.start();

        assertThatThrownBy(() -> ToolCallHolder.record("search", "{}", () -> {
            throw new IllegalStateException("down");
        })).isInstanceOf(IllegalStateException.class);

        ToolCallHolder.record("createTicket", "{}", () -> "created");

        assertThat(ToolCallHolder.getAndClear()).containsExactly(
            new ToolCall("search", "{}", "Error: down"), new ToolCall("createTicket", "{}", "created"));
    }

    @Test
    void testGetAndClearStopsRecording() {
        ToolCallHolder.start();

        ToolCallHolder.record("search", "{}", () -> "found");

        List<ToolCall> toolCalls = ToolCallHolder.getAndClear();

        ToolCallHolder.record("createTicket", "{}", () -> "created");

        assertThat(toolCalls).containsExactly(new ToolCall("search", "{}", "found"));
        assertThat(ToolCallHolder.getAndClear()).isEmpty();
    }
}
