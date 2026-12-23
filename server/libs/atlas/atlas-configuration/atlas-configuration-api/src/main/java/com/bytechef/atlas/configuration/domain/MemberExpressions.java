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

package com.bytechef.atlas.configuration.domain;

import com.bytechef.evaluator.Evaluator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the expressions that a container of agents can only evaluate while it runs.
 *
 * <p>
 * The members of a Spring Agent run inside one task, so an expression that refers to the output of a member, such as
 * {@code ${triage_1.category}}, has no value yet when the task is evaluated. Such an expression is left as it is and is
 * replaced by a map that holds the expression together with the context values it needs. Everything else is evaluated
 * as usual, exactly once, so text that comes from the context is never evaluated as an expression.
 *
 * <p>
 * A Spring Agent can also be a tool of another agent, inside a task of any type. Only the expressions within that tool
 * can refer to its members.
 *
 * @author Ivica Cardic
 */
public final class MemberExpressions {

    public static final String CONTEXT = "__memberExpressionContext";
    public static final String EXPRESSION = "__memberExpression";

    private static final Pattern ACCESSOR_PATTERN = Pattern.compile("\\$\\{([^}]*)}");
    private static final String AGENTS = "agents";
    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final Set<String> CONDITION_KEYS = Set.of("condition", "until");
    private static final String FORMULA_PREFIX = "=";
    private static final String NAME = "name";
    private static final String PARAMETERS = "parameters";
    private static final Pattern PATH_ACCESSOR_PATTERN = Pattern.compile("\\$\\{[\\w.\\[\\]' -]+}");
    private static final String TASK_TYPE_PREFIX = "springAgent/";
    private static final String TOOL_TYPE_SUFFIX = "/springAgent";
    private static final String TYPE = "type";

    private MemberExpressions() {
    }

    /**
     * Evaluates the map of a task, or the extensions of a task, and keeps the expressions that refer to a member.
     */
    public static Map<String, @Nullable Object> evaluate(
        String taskType, Map<String, ?> map, Map<String, ?> context, Evaluator evaluator) {

        Set<String> memberNames = isMemberContainer(taskType) ? getMemberNames(map) : Set.of();

        if (memberNames.isEmpty() && !holdsMembers(map)) {
            return evaluator.evaluate(map, context);
        }

        Map<String, Object> memberExpressions = new HashMap<>();
        String placeholderPrefix = "member-expression:" + UUID.randomUUID() + ":";

        Map<String, ?> mapWithPlaceholders = replaceMemberExpressions(
            map, memberNames, context, memberExpressions, placeholderPrefix);

        return restoreMemberExpressions(evaluator.evaluate(mapWithPlaceholders, context), memberExpressions);
    }

    /**
     * Keeps the expressions that refer to a member and leaves everything else as it is, for the extensions of a
     * container that is written in code.
     *
     * <p>
     * Code often puts text from outside into a parameter. So a text may only read the output of a member, such as
     * {@code ${triage_1.category}}, and only the condition of a group is a formula. A formula can call functions, which
     * text from outside must not be able to do.
     */
    public static Map<String, @Nullable Object> keep(String taskType, Map<String, ?> extensions) {
        Set<String> memberNames = isMemberContainer(taskType) ? getMemberNames(extensions) : Set.of();

        Map<String, @Nullable Object> keptExtensions = new LinkedHashMap<>(extensions);

        if (extensions.get(CLUSTER_ELEMENTS) instanceof Map<?, ?> clusterElements) {
            keptExtensions.put(CLUSTER_ELEMENTS, keepInClusterElements(clusterElements, memberNames));
        }

        return keptExtensions;
    }

    /**
     * Returns the names of all members of a container, the nested ones included.
     */
    public static Set<String> getMemberNames(Map<?, ?> map) {
        Set<String> memberNames = new HashSet<>();

        collectMemberNames(map, memberNames);

        return memberNames;
    }

    /**
     * Tells whether the expressions of a task of this type can refer to its members.
     */
    public static boolean isMemberContainer(@Nullable String taskType) {
        return taskType != null && taskType.startsWith(TASK_TYPE_PREFIX);
    }

    public static boolean isMemberExpression(@Nullable Object value) {
        return value instanceof Map<?, ?> map && map.containsKey(EXPRESSION);
    }

    /**
     * Tells whether the expression uses the name as a variable.
     */
    public static boolean isReferenced(String expression, String name) {
        if (Evaluator.isLiteral(expression)) {
            return false;
        }

        Pattern namePattern = Pattern.compile("(?<![\\w.])" + Pattern.quote(name) + "(?!\\w)");

        String trimmedExpression = expression.trim();

        if (trimmedExpression.startsWith(FORMULA_PREFIX)) {
            Matcher matcher = namePattern.matcher(expression);

            return matcher.find();
        }

        Matcher accessorMatcher = ACCESSOR_PATTERN.matcher(expression);

        while (accessorMatcher.find()) {
            Matcher matcher = namePattern.matcher(accessorMatcher.group(1));

            if (matcher.find()) {
                return true;
            }
        }

        return false;
    }

    /**
     * Adds the members of a Spring Agent that is a tool to the names that its expressions can use.
     */
    private static Set<String> addOwnMemberNames(Map<?, ?> map, Set<String> memberNames) {
        if (!(map.get(TYPE) instanceof String type) || !isMemberContainer(type) || !type.endsWith(TOOL_TYPE_SUFFIX)) {
            return memberNames;
        }

        Set<String> allMemberNames = new HashSet<>(memberNames);

        collectMemberNames(map, allMemberNames);

        return allMemberNames;
    }

    private static void collectMemberNames(Map<?, ?> map, Set<String> memberNames) {
        if (!(map.get(CLUSTER_ELEMENTS) instanceof Map<?, ?> clusterElements) ||
            !(clusterElements.get(AGENTS) instanceof List<?> members)) {

            return;
        }

        for (Object member : members) {
            if (member instanceof Map<?, ?> memberMap) {
                if (memberMap.get(NAME) instanceof String memberName) {
                    memberNames.add(memberName);
                }

                collectMemberNames(memberMap, memberNames);
            }
        }
    }

    private static Map<String, Object> createMemberExpression(
        String expression, Set<String> memberNames, Map<String, ?> context) {

        Map<String, @Nullable Object> expressionContext = new HashMap<>();

        for (Map.Entry<String, ?> entry : context.entrySet()) {
            String name = entry.getKey();

            if (Evaluator.DISABLED_TASK_NAMES.equals(name) ||
                (!memberNames.contains(name) && isReferenced(expression, name))) {

                expressionContext.put(name, entry.getValue());
            }
        }

        return Map.of(EXPRESSION, expression, CONTEXT, expressionContext);
    }

    /**
     * Tells whether one of the cluster elements, at any depth, is a container of members.
     */
    private static boolean holdsMembers(Map<?, ?> map) {
        if (!(map.get(CLUSTER_ELEMENTS) instanceof Map<?, ?> clusterElements)) {
            return false;
        }

        for (Object value : clusterElements.values()) {
            List<?> elements = value instanceof List<?> list ? list : Collections.singletonList(value);

            for (Object element : elements) {
                if (element instanceof Map<?, ?> elementMap &&
                    (!addOwnMemberNames(elementMap, Set.of()).isEmpty() || holdsMembers(elementMap))) {

                    return true;
                }
            }
        }

        return false;
    }

    private static boolean isAnyReferenced(String expression, Set<String> memberNames) {
        return memberNames.stream()
            .anyMatch(memberName -> isReferenced(expression, memberName));
    }

    /**
     * Tells whether the text refers to a member, and all it does is to read values: without a parenthesis or an at sign
     * it cannot call anything.
     */
    private static boolean isMemberText(String text, Set<String> memberNames) {
        String textWithoutPaths = PATH_ACCESSOR_PATTERN.matcher(text)
            .replaceAll("");

        String trimmedText = text.trim();

        return !trimmedText.startsWith(FORMULA_PREFIX) && !textWithoutPaths.contains("${") &&
            isAnyReferenced(text, memberNames);
    }

    private static Map<Object, @Nullable Object> keepInClusterElement(
        Map<?, ?> clusterElement, Set<String> memberNames) {

        Map<Object, @Nullable Object> keptClusterElement = new LinkedHashMap<>(clusterElement);
        Set<String> visibleMemberNames = addOwnMemberNames(clusterElement, memberNames);
        boolean member = clusterElement.get(TYPE) instanceof String type && isMemberContainer(type);

        if (clusterElement.get(PARAMETERS) instanceof Map<?, ?> parameters) {
            keptClusterElement.put(PARAMETERS, keepInValue(null, parameters, visibleMemberNames, member));
        }

        if (clusterElement.get(CLUSTER_ELEMENTS) instanceof Map<?, ?> clusterElements) {
            keptClusterElement.put(CLUSTER_ELEMENTS, keepInClusterElements(clusterElements, visibleMemberNames));
        }

        return keptClusterElement;
    }

    private static Map<Object, @Nullable Object> keepInClusterElements(
        Map<?, ?> clusterElements, Set<String> memberNames) {

        Map<Object, @Nullable Object> keptClusterElements = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : clusterElements.entrySet()) {
            Object value = entry.getValue();

            if (value instanceof List<?> list) {
                List<@Nullable Object> keptList = new ArrayList<>(list.size());

                for (Object item : list) {
                    keptList.add(item instanceof Map<?, ?> map ? keepInClusterElement(map, memberNames) : item);
                }

                keptClusterElements.put(entry.getKey(), keptList);
            } else {
                keptClusterElements.put(
                    entry.getKey(), value instanceof Map<?, ?> map ? keepInClusterElement(map, memberNames) : value);
            }
        }

        return keptClusterElements;
    }

    private static @Nullable Object keepInValue(
        @Nullable Object key, @Nullable Object value, Set<String> memberNames, boolean member) {

        if (value instanceof String string) {
            boolean condition = member && CONDITION_KEYS.contains(String.valueOf(key));

            if (isMemberText(string, memberNames) || (condition && isAnyReferenced(string, memberNames))) {
                return Map.of(EXPRESSION, string, CONTEXT, Map.of());
            }

            return string;
        }

        if (value instanceof Map<?, ?> map) {
            Map<Object, @Nullable Object> keptMap = new LinkedHashMap<>();

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!EXPRESSION.equals(entry.getKey())) {
                    keptMap.put(entry.getKey(), keepInValue(entry.getKey(), entry.getValue(), memberNames, member));
                }
            }

            return keptMap;
        }

        if (value instanceof List<?> list) {
            List<@Nullable Object> keptList = new ArrayList<>(list.size());

            for (Object item : list) {
                keptList.add(keepInValue(key, item, memberNames, member));
            }

            return keptList;
        }

        return value;
    }

    @SuppressWarnings("unchecked")
    private static <T> T replaceMemberExpressions(
        T value, Set<String> memberNames, Map<String, ?> context, Map<String, Object> memberExpressions,
        String placeholderPrefix) {

        if (value instanceof String string && isAnyReferenced(string, memberNames)) {
            return (T) addPlaceholder(
                createMemberExpression(string, memberNames, context), memberExpressions, placeholderPrefix);
        }

        if (isMemberExpression(value)) {
            return (T) addPlaceholder(value, memberExpressions, placeholderPrefix);
        }

        if (value instanceof Map<?, ?> map) {
            Map<Object, @Nullable Object> replacedMap = new LinkedHashMap<>();
            Set<String> visibleMemberNames = addOwnMemberNames(map, memberNames);

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                replacedMap.put(
                    entry.getKey(),
                    replaceMemberExpressions(
                        entry.getValue(), visibleMemberNames, context, memberExpressions, placeholderPrefix));
            }

            return (T) replacedMap;
        }

        if (value instanceof List<?> list) {
            List<@Nullable Object> replacedList = new ArrayList<>(list.size());

            for (Object item : list) {
                replacedList.add(
                    replaceMemberExpressions(item, memberNames, context, memberExpressions, placeholderPrefix));
            }

            return (T) replacedList;
        }

        return value;
    }

    /**
     * Drops what looks like a member expression in data, such as the answer of a model, because it would be evaluated.
     */
    public static <T extends @Nullable Object> T removeMemberExpressions(T value) {
        return restoreMemberExpressions(value, Map.of());
    }

    private static String addPlaceholder(
        Object memberExpression, Map<String, Object> memberExpressions, String placeholderPrefix) {

        String placeholder = placeholderPrefix + memberExpressions.size();

        memberExpressions.put(placeholder, memberExpression);

        return placeholder;
    }

    /**
     * A map in the evaluated values that looks like a member expression comes from the context, so its expression is
     * dropped.
     */
    @SuppressWarnings("unchecked")
    private static <T> T restoreMemberExpressions(T value, Map<String, Object> memberExpressions) {
        if (value instanceof String string) {
            return (T) memberExpressions.getOrDefault(string, string);
        }

        if (value instanceof Map<?, ?> map) {
            Map<Object, @Nullable Object> restoredMap = new LinkedHashMap<>();

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!EXPRESSION.equals(entry.getKey())) {
                    restoredMap.put(entry.getKey(), restoreMemberExpressions(entry.getValue(), memberExpressions));
                }
            }

            return (T) restoredMap;
        }

        if (value instanceof List<?> list) {
            List<@Nullable Object> restoredList = new ArrayList<>(list.size());

            for (Object item : list) {
                restoredList.add(restoreMemberExpressions(item, memberExpressions));
            }

            return (T) restoredList;
        }

        return value;
    }
}
