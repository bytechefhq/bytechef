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

package com.bytechef.component.ai.llm.grok.constant;

import static com.bytechef.component.ai.llm.constant.LLMConstants.MAX_COMPLETION_TOKENS;
import static com.bytechef.component.ai.llm.constant.LLMConstants.MODEL;
import static com.bytechef.component.ai.llm.constant.LLMConstants.THINKING;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableBooleanProperty;
import com.bytechef.component.definition.ComponentDsl.ModifiableIntegerProperty;
import com.bytechef.component.definition.ComponentDsl.ModifiableStringProperty;

/**
 * @author Ivica Cardic
 */
public class GrokConstants {

    public static final String BASE_URL = "https://api.x.ai/v1";

    public static final ModifiableStringProperty CHAT_MODEL_PROPERTY = string(MODEL)
        .label("Model")
        .description("ID of the model to use, for example grok-4.7.")
        .required(true);

    public static final ModifiableIntegerProperty MAX_COMPLETION_TOKENS_PROPERTY = integer(MAX_COMPLETION_TOKENS)
        .label("Max Completion Tokens")
        .description(
            "An upper bound for the number of visible output tokens that can be generated for a completion. Reasoning "
                +
                "tokens and function calls do not count towards it.")
        .advancedOption(true);

    public static final ModifiableBooleanProperty THINKING_PROPERTY = bool(THINKING)
        .label("Thinking")
        .description(
            "Choose how much the model reasons with Reasoning effort. When off, a reasoning model still reasons, with "
                +
                "its own default effort.")
        .defaultValue(false)
        .advancedOption(true);

    private GrokConstants() {
    }
}
