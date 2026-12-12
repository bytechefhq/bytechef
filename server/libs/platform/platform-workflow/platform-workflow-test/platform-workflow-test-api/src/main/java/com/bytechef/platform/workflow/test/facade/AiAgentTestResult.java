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

import java.util.List;
import java.util.Objects;

/**
 * Wraps the result of an AI agent action execution along with token usage metadata.
 *
 * @param output           the action execution result, typically a String or a Map containing the agent response
 * @param promptTokens     the number of tokens used in the prompt (input)
 * @param completionTokens the number of tokens used in the completion (output)
 * @param toolCalls        the tools the agent called, in call order
 * @author Ivica Cardic
 */
public record AiAgentTestResult(Object output, int promptTokens, int completionTokens,
    List<AiAgentToolCall> toolCalls) {

    public AiAgentTestResult {
        Objects.requireNonNull(output, "output must not be null");

        toolCalls = List.copyOf(toolCalls);
    }

}
