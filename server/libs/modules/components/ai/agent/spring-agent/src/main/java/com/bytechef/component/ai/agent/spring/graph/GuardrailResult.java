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

package com.bytechef.component.ai.agent.spring.graph;

import java.util.HashMap;
import java.util.Map;

/**
 * What the guardrails say about a text.
 *
 * @param text     the text to go on with, or the blocked message when the text has not passed
 * @param metadata the violations as the guardrails report them on an answer, empty when the text has passed
 * @author Ivica Cardic
 */
public record GuardrailResult(String text, Map<String, Object> metadata) {

    private static final String METADATA = "metadata";
    private static final String MESSAGE = "message";
    private static final String PASSED = "passed";

    public GuardrailResult {
        metadata = Map.copyOf(metadata);
    }

    boolean isPassed() {
        return metadata.isEmpty();
    }

    /**
     * What conditions and prompts can use.
     *
     * @param passedOnText the text that the next member gets
     */
    Map<String, Object> toOutput(String passedOnText) {
        Map<String, Object> output = new HashMap<>();

        output.put(PASSED, isPassed());
        output.put("text", passedOnText);

        if (!isPassed()) {
            output.put(MESSAGE, text);
            output.put(METADATA, metadata);
        }

        return output;
    }

    @SuppressWarnings("unchecked")
    static GuardrailResult ofOutput(String passedOnText, Map<String, ?> output) {
        if (Boolean.TRUE.equals(output.get(PASSED))) {
            return new GuardrailResult(passedOnText, Map.of());
        }

        return new GuardrailResult(String.valueOf(output.get(MESSAGE)), (Map<String, Object>) output.get(METADATA));
    }
}
