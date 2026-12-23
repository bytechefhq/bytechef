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

import static com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction.GUARDRAILS;
import static com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailCheckFunction.CHECK_FOR_VIOLATIONS;
import static com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailSanitizerFunction.SANITIZE_TEXT;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * Checks and sanitizers can run on the input and on the output of a model. Between two agents there is only one text,
 * so each of them runs once, whatever is set on it.
 *
 * @author Ivica Cardic
 */
public final class GuardrailSides {

    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final String PARAMETERS = "parameters";
    private static final String VALIDATE_INPUT = "validateInput";
    private static final String VALIDATE_OUTPUT = "validateOutput";

    private GuardrailSides() {
    }

    /**
     * @param extensions the extensions of the member that holds the guardrails
     */
    public static Map<String, Object> withInputOnly(Map<String, ?> extensions) {
        return withElements(
            extensions, List.of(GUARDRAILS.key()),
            guardrail -> withElements(
                guardrail, List.of(CHECK_FOR_VIOLATIONS.key(), SANITIZE_TEXT.key()),
                GuardrailSides::withInputOnlyCheck));
    }

    private static Map<String, Object> toMap(@Nullable Object value) {
        Map<String, Object> map = new HashMap<>();

        if (value instanceof Map<?, ?> valueMap) {
            valueMap.forEach((key, mapValue) -> map.put(String.valueOf(key), mapValue));
        }

        return map;
    }

    private static Map<String, Object> withElements(
        Map<String, ?> element, List<String> keys, UnaryOperator<Map<String, Object>> operator) {

        Map<String, Object> newElement = toMap(element);
        Map<String, Object> clusterElements = toMap(element.get(CLUSTER_ELEMENTS));

        for (String key : keys) {
            if (clusterElements.get(key) instanceof List<?> elements) {
                clusterElements.put(
                    key,
                    elements.stream()
                        .map(item -> operator.apply(toMap(item)))
                        .toList());
            }
        }

        newElement.put(CLUSTER_ELEMENTS, clusterElements);

        return newElement;
    }

    private static Map<String, Object> withInputOnlyCheck(Map<String, Object> check) {
        Map<String, Object> parameters = toMap(check.get(PARAMETERS));

        parameters.put(VALIDATE_INPUT, true);
        parameters.put(VALIDATE_OUTPUT, false);

        check.put(PARAMETERS, parameters);

        return check;
    }
}
