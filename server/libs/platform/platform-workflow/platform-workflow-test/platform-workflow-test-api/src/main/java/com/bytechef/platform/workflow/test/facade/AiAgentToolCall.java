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

package com.bytechef.platform.workflow.test.facade;

import org.jspecify.annotations.Nullable;

/**
 * @param agentName the agent that called the tool, {@code null} when the run has one agent only
 *
 * @author Ivica Cardic
 */
public record AiAgentToolCall(
    @Nullable String agentName, String name, @Nullable String input, @Nullable String output) {

    public AiAgentToolCall(String name, @Nullable String input, @Nullable String output) {
        this(null, name, input, output);
    }
}
