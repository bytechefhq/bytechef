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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class ToolCallHolder {

    private static final ThreadLocal<Integer> DEPTH = new ThreadLocal<>();
    private static final ThreadLocal<List<ToolCall>> TOOL_CALLS = new ThreadLocal<>();

    private ToolCallHolder() {
    }

    public static void start() {
        TOOL_CALLS.set(new ArrayList<>());

        DEPTH.remove();
    }

    public static String record(String toolName, @Nullable String input, Supplier<String> toolCall) {
        List<ToolCall> toolCalls = TOOL_CALLS.get();

        if (toolCalls == null) {
            return toolCall.get();
        }

        Integer depth = DEPTH.get();

        int currentDepth = depth == null ? 0 : depth;

        if (currentDepth > 0) {
            return toolCall.get();
        }

        int toolCallIndex = toolCalls.size();

        toolCalls.add(new ToolCall(toolName, input, null));

        DEPTH.set(1);

        try {
            String output = toolCall.get();

            toolCalls.set(toolCallIndex, new ToolCall(toolName, input, output));

            return output;
        } catch (RuntimeException exception) {
            toolCalls.set(toolCallIndex, new ToolCall(toolName, input, "Error: " + exception.getMessage()));

            throw exception;
        } finally {
            DEPTH.set(currentDepth);
        }
    }

    public static List<ToolCall> getAndClear() {
        List<ToolCall> toolCalls = TOOL_CALLS.get();

        TOOL_CALLS.remove();
        DEPTH.remove();

        return toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public record ToolCall(String name, @Nullable String input, @Nullable String output) {
    }
}
