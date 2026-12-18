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

package com.bytechef.component.ai.llm.util;

import java.util.List;

/**
 * @author Ivica Cardic
 */
public final class AnthropicThinkingUtils {

    private static final List<String> ALWAYS_THINKING_MODEL_PREFIXES = List.of(
        "claude-fable-", "claude-mythos-", "claude-opus-5-5");

    private static final List<String> BETWEEN_TOOLS_THINKING_MODEL_PREFIXES = List.of("claude-sonnet-5-5");

    private AnthropicThinkingUtils() {
    }

    public static boolean canDisableThinking(String model) {
        return !isAlwaysThinking(model) && !isBetweenToolsThinking(model);
    }

    public static boolean isAlwaysThinking(String model) {
        return ALWAYS_THINKING_MODEL_PREFIXES.stream()
            .anyMatch(model::startsWith);
    }

    public static boolean isBetweenToolsThinking(String model) {
        return BETWEEN_TOOLS_THINKING_MODEL_PREFIXES.stream()
            .anyMatch(model::startsWith);
    }
}
