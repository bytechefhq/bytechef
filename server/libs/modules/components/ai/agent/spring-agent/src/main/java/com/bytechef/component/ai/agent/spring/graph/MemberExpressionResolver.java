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

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.evaluator.Evaluator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Evaluates the expressions that refer to the output of a member, once that output is known. Only the expressions that
 * the author of the workflow wrote are evaluated, never a value that they produce. An expression that refers to a
 * member of a Spring Agent that is a tool is kept for that Spring Agent.
 *
 * @author Ivica Cardic
 */
public class MemberExpressionResolver {

    private static final Pattern ACCESSOR_PATTERN = Pattern.compile("\\$\\{([^}]*)}");
    private static final String FORMULA_PREFIX = "=";
    private static final String VALUE = "value";

    private final Evaluator evaluator;
    private final Set<String> memberNames;

    public MemberExpressionResolver(Evaluator evaluator, Set<String> memberNames) {
        this.evaluator = evaluator;
        this.memberNames = Set.copyOf(memberNames);
    }

    public @Nullable Object resolve(@Nullable Object value, MemberOutputs memberOutputs) {
        return resolve(value, memberOutputs, Set.of());
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> resolveMap(Map<String, ?> map, MemberOutputs memberOutputs) {
        return (Map<String, Object>) Objects.requireNonNull(resolve(map, memberOutputs));
    }

    private @Nullable Object resolve(
        @Nullable Object value, MemberOutputs memberOutputs, Set<String> toolMemberNames) {

        if (value instanceof Map<?, ?> map) {
            if (MemberExpressions.isMemberExpression(map)) {
                return evaluate(map, memberOutputs, toolMemberNames);
            }

            Map<Object, @Nullable Object> resolvedMap = new LinkedHashMap<>();
            Set<String> visibleToolMemberNames = addToolMemberNames(map, toolMemberNames);

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                resolvedMap.put(entry.getKey(), resolve(entry.getValue(), memberOutputs, visibleToolMemberNames));
            }

            return resolvedMap;
        }

        if (value instanceof List<?> list) {
            List<@Nullable Object> resolvedList = new ArrayList<>(list.size());

            for (Object item : list) {
                resolvedList.add(resolve(item, memberOutputs, toolMemberNames));
            }

            return resolvedList;
        }

        return value;
    }

    private Set<String> addToolMemberNames(Map<?, ?> map, Set<String> toolMemberNames) {
        Set<String> allToolMemberNames = MemberExpressions.getMemberNames(map);

        allToolMemberNames.removeAll(memberNames);
        allToolMemberNames.addAll(toolMemberNames);

        return allToolMemberNames;
    }

    private @Nullable Object evaluate(
        Map<?, ?> memberExpression, MemberOutputs memberOutputs, Set<String> toolMemberNames) {

        String expression = String.valueOf(memberExpression.get(MemberExpressions.EXPRESSION));

        Map<String, Object> context = new HashMap<>();

        if (memberExpression.get(MemberExpressions.CONTEXT) instanceof Map<?, ?> expressionContext) {
            expressionContext.forEach((name, value) -> context.put(String.valueOf(name), value));
        }

        Map<String, Object> outputs = memberOutputs.getOutputs();

        context.putAll(outputs);

        // a member that has not run has no output, like a disabled task

        Set<String> namesWithoutOutput = new HashSet<>(memberNames);

        namesWithoutOutput.removeAll(outputs.keySet());

        if (context.get(Evaluator.DISABLED_TASK_NAMES) instanceof Collection<?> disabledTaskNames) {
            disabledTaskNames.forEach(disabledTaskName -> namesWithoutOutput.add(String.valueOf(disabledTaskName)));
        }

        // what the expression does not use would make the same tool call look like another one after a pause
        context.keySet()
            .removeIf(name -> !MemberExpressions.isReferenced(expression, name));
        namesWithoutOutput.removeIf(name -> !MemberExpressions.isReferenced(expression, name));

        context.put(Evaluator.DISABLED_TASK_NAMES, List.copyOf(new TreeSet<>(namesWithoutOutput)));

        boolean toolMemberReferenced = toolMemberNames.stream()
            .anyMatch(name -> MemberExpressions.isReferenced(expression, name));

        if (toolMemberReferenced) {
            return Map.of(MemberExpressions.EXPRESSION, expression, MemberExpressions.CONTEXT, context);
        }

        Map<String, @Nullable Object> evaluated = evaluator.evaluate(
            Map.of(VALUE, removeAccessorsWithoutOutput(expression, namesWithoutOutput)), context);

        return MemberExpressions.removeMemberExpressions(evaluated.get(VALUE));
    }

    /**
     * In a text, a reference to a member that has not run becomes empty instead of the word null.
     */
    private static String removeAccessorsWithoutOutput(String expression, Set<String> namesWithoutOutput) {
        String trimmedExpression = expression.trim();

        if (trimmedExpression.startsWith(FORMULA_PREFIX)) {
            return expression;
        }

        Matcher matcher = ACCESSOR_PATTERN.matcher(expression);

        return matcher.replaceAll(matchResult -> {
            String accessor = matchResult.group();

            boolean withoutOutput = namesWithoutOutput.stream()
                .anyMatch(name -> MemberExpressions.isReferenced(accessor, name));

            return withoutOutput ? "" : Matcher.quoteReplacement(accessor);
        });
    }
}
