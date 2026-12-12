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

package com.bytechef.evaluator;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Strategy interface for evaluating a map.
 *
 * @author Ivica Cardic
 */
public interface Evaluator {

    /**
     * Context key listing the names of disabled workflow tasks. Property and index access on these names resolves to
     * {@code null} instead of leaving the expression unresolved.
     */
    String DISABLED_TASK_NAMES = "__disabledTaskNames";

    String LITERAL_PREFIX = "=literal:";

    static boolean isLiteral(String expression) {
        return expression.startsWith(LITERAL_PREFIX);
    }

    /**
     * Returns an expression that evaluates to exactly the given text, even if the text contains {@code ${...}}
     * accessors or reads as a formula.
     */
    static String toLiteral(String text) {
        String trimmedText = text.trim();

        return text.contains("${") || trimmedText.startsWith("=") ? LITERAL_PREFIX + text : text;
    }

    /**
     * Evaluate the {@link java.util.Map} against the provided {@link java.util.Map}.}
     *
     * @param map     The {@link java.util.Map} instance to evaluate
     * @param context The context to evaluate the task against
     * @return the evaluate {@link java.util.Map}.
     */
    Map<String, @Nullable Object> evaluate(Map<String, ?> map, Map<String, ?> context);

    /**
     * Evaluate the {@link java.util.Map} against the provided {@link java.util.Map}.}
     *
     * @param map     The {@link java.util.Map} instance to evaluate
     * @param context The context to evaluate the task against
     * @param lenient When {@code true} (editor preview), a formula expression that is invalid or fails to evaluate
     *                returns the original value. When {@code false} (workflow execution), it throws an exception. Plain
     *                {@code ${...}} accessors always return the original value when they cannot be resolved, in either
     *                mode.
     * @return the evaluate {@link java.util.Map}.
     */
    default Map<String, @Nullable Object> evaluate(Map<String, ?> map, Map<String, ?> context, boolean lenient) {
        return evaluate(map, context);
    }

    default @Nullable String findFormulaSyntaxError(String expression) {
        return null;
    }

    default List<String> getUnknownFunctionNames(String expression) {
        return List.of();
    }
}
