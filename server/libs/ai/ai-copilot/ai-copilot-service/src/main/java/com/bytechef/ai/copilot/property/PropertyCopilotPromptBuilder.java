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

package com.bytechef.ai.copilot.property;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class PropertyCopilotPromptBuilder {

    private static final String DEFAULT_PROMPT =
        "Infer the most appropriate value for the target property from its name, type, and the " +
            "available previous step outputs.";

    public String build(PropertyCopilotRequest request, String availableOutputs, String functionCatalog) {
        return build(request, availableOutputs, functionCatalog, null);
    }

    public String build(
        PropertyCopilotRequest request, String availableOutputs, String functionCatalog,
        @Nullable String currentValueError) {

        StringBuilder builder = new StringBuilder();

        String prompt = request.prompt();

        if (prompt == null || prompt.isBlank()) {
            prompt = DEFAULT_PROMPT;
        }

        builder.append(
            "You generate the value for a single workflow property based on the user's request.\n\n");
        builder.append("User request: ")
            .append(prompt)
            .append("\n\n");
        builder.append("Target property: ")
            .append(request.propertyPath());

        if (request.propertyType() != null) {
            builder.append(" (type ")
                .append(request.propertyType())
                .append(")");
        }

        builder.append("\n\n");

        appendCurrentValue(builder, request, currentValueError);

        builder.append("Available previous step outputs (reference these as ${nodeName.path}):\n")
            .append(availableOutputs)
            .append("\n");

        if (request.mode() == PropertyCopilotMode.FORMULA) {
            builder.append("Available functions (use ONLY these):\n")
                .append(functionCatalog)
                .append("\n");
            builder.append(
                "Return ONLY a single SpEL expression beginning with '='. Reference outputs as " +
                    "${nodeName.path}. Use only the listed functions. No explanation, no code fences.");
        } else if (request.dynamic() && "STRING".equals(request.propertyType())) {
            builder.append(
                "First, look through the available previous step outputs above and try to find a value that " +
                    "satisfies the user's request. If a matching output exists, return it as a data pill " +
                    "reference ${nodeName.path} (embed multiple pills inline within surrounding text when the " +
                    "request calls for it). Only if no available output matches, propose a constant literal " +
                    "value. Return ONLY the value itself. No explanation, no code fences.");
        } else {
            builder.append(
                "Return ONLY a single constant literal value that satisfies the user's request. Do not " +
                    "reference previous step outputs and do not use ${...} data pill references. No " +
                    "explanation, no code fences.");
        }

        return builder.toString();
    }

    public String buildExplanation(
        PropertyCopilotRequest request, String availableOutputs, String functionCatalog, @Nullable String error) {

        StringBuilder builder = new StringBuilder();

        builder.append("You explain a workflow formula to a non-technical user.\n\n");
        builder.append("Target property: ")
            .append(request.propertyPath());

        if (request.propertyType() != null) {
            builder.append(" (type ")
                .append(request.propertyType())
                .append(")");
        }

        builder.append("\n\nFormula:\n")
            .append(request.currentValue())
            .append("\n\n");

        if (error != null) {
            builder.append("Evaluating the formula against the sample outputs fails with: ")
                .append(error)
                .append("\n\n");
        }

        builder.append("Available previous step outputs (formulas reference these as ${nodeName.path}):\n")
            .append(availableOutputs)
            .append("\n");
        builder.append("Available functions:\n")
            .append(functionCatalog)
            .append("\n");

        if (error == null) {
            builder.append(
                "In two to four short sentences of plain language, explain what the formula computes and which " +
                    "step outputs it uses.");
        } else {
            builder.append(
                "In two to four short sentences of plain language, explain what the formula is meant to compute, " +
                    "why it fails, and how to fix it.");
        }

        builder.append(" No code fences, no headings.");

        return builder.toString();
    }

    private static void appendCurrentValue(
        StringBuilder builder, PropertyCopilotRequest request, @Nullable String currentValueError) {

        if (!request.hasCurrentValue()) {
            return;
        }

        builder.append("Current value of the target property:\n")
            .append(request.currentValue())
            .append("\n\n");

        if (currentValueError != null) {
            builder.append("Evaluating the current value fails with: ")
                .append(currentValueError)
                .append("\nThe result must not have this problem.\n\n");
        }

        builder.append(
            "If the user's request asks to change, fix or extend the current value, modify it and keep every " +
                "part the request does not mention. Otherwise replace it.\n\n");
    }
}
