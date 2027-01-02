/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import com.bytechef.ai.tool.ToolArgumentCheck;
import com.bytechef.ee.automation.app.domain.AppColumnTypes;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.plan.ByteChefAppPlans;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ByteChefAppToolArgumentChecks {

    private static final String CALL_AGAIN = ". Call the tool again.";
    private static final String HIDDEN_KEY = "__proto__";
    private static final Pattern ID_PATTERN = Pattern.compile("[0-9]{1,19}");
    private static final double MAX_SAFE_INTEGER = 9007199254740991d;
    private static final String PLAN_ARGUMENT = "plan";
    private static final String PUBLISH_KEYS_MISSING =
        "publishProjectWithApps needs contentKeys and unreadKeys. getProjectPublishReview answers both, and either " +
            "may be []. Call the tool again in this form: {\"projectId\": 1, \"contentKeys\": [], \"unreadKeys\": [\"key\"]}";
    private static final Pattern VISIBLE_TEXT_PATTERN = Pattern.compile(
        "[^\\t\\n\\x0B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]");

    private static final Rule ID = (location, value) -> isId(value) ? null : new Problem(location, "an id");
    private static final Rule SCALAR = (location, value) -> isScalar(value)
        ? null : new Problem(location, "text, a number or true or false");
    private static final Rule TEXT =
        (location, value) -> value instanceof String ? null : new Problem(location, "text");
    private static final Rule VISIBLE_TEXT = (location, value) -> isVisibleText(value)
        ? null : new Problem(location, "text that is not empty");

    private static final Rule PLAN = object(
        new Field("name", TEXT), new Field("description", optional(TEXT)), new Field("projectId", optional(ID)),
        new Field("screens", list(TEXT, "a JSON array such as [\"My requests\"]")),
        new Field(
            "tables",
            list(
                object(
                    new Field("key", TEXT), new Field("dataTableId", optional(ID)),
                    new Field("newTableName", optional(TEXT)),
                    new Field(
                        "newColumns",
                        list(
                            object(
                                new Field("name", TEXT),
                                new Field("type", oneOf(AppColumnTypes.TYPES.toArray(ColumnType[]::new))),
                                new Field(
                                    "linkTo",
                                    optional(
                                        object(
                                            new Field("tableKey", optional(TEXT)),
                                            new Field("dataTableId", optional(ID)))))),
                            "a JSON array of objects")),
                    new Field("columns", list(TEXT, "a JSON array such as [\"title\"]")),
                    new Field(
                        "operations", list(oneOf(AppDataTableOperation.values()), "a JSON array such as [\"READ\"]")),
                    new Field("ownerColumn", optional(TEXT)),
                    new Field("writableColumns", list(TEXT, "a JSON array such as [\"title\"]")),
                    new Field(
                        "serverSetValues",
                        optional(
                            mapOf(
                                object(
                                    new Field("type", oneOf(AppServerSetValueType.values())),
                                    new Field("value", optional(SCALAR)))))),
                    new Field(
                        "links",
                        optional(
                            mapOf(
                                object(
                                    new Field("dataTableId", optional(ID)),
                                    new Field("columns", list(TEXT, "a JSON array such as [\"name\"]")),
                                    new Field("labelColumn", optional(TEXT))))))),
                "a JSON array of objects")),
        new Field(
            "workflows",
            list(
                object(
                    new Field("key", TEXT), new Field("purpose", optional(TEXT)),
                    new Field("workflowUuid", optional(TEXT)), new Field("projectDeploymentId", optional(ID))),
                "a JSON array of objects")),
        new Field(
            "agents",
            list(
                object(
                    new Field("key", TEXT), new Field("workflowUuid", TEXT),
                    new Field("projectDeploymentId", optional(ID))),
                "a JSON array of objects")));

    private static final Rule KEYS = list(TEXT, "a JSON array such as [\"key\"]");

    private static final Rule CREATE_ARGUMENTS = object(new Field(PLAN_ARGUMENT, PLAN));
    private static final Rule PUBLISH_ARGUMENTS = object(
        new Field("projectId", ID), new Field("description", optional(TEXT)), new Field("contentKeys", KEYS),
        new Field("unreadKeys", KEYS));
    private static final Rule REQUEST_CHANGE_ARGUMENTS = object(
        new Field("appId", ID), new Field("request", VISIBLE_TEXT));
    private static final Rule UPDATE_ARGUMENTS = object(
        new Field("appId", ID), new Field(PLAN_ARGUMENT, PLAN), new Field("expectedPlanSha256", TEXT));

    private ByteChefAppToolArgumentChecks() {
    }

    public static Map<String, ToolArgumentCheck> getArgumentChecks(ToolArgumentCheck publishReviewCheck) {
        return Map.of(
            "createByteChefApp", arguments -> findPlanProblem(CREATE_ARGUMENTS, arguments),
            "publishProjectWithApps", arguments -> findPublishProblem(arguments, publishReviewCheck),
            "requestByteChefAppChange", arguments -> findProblem(REQUEST_CHANGE_ARGUMENTS, arguments),
            "updateByteChefAppPlan", arguments -> findPlanProblem(UPDATE_ARGUMENTS, arguments));
    }

    @SuppressWarnings("unchecked")
    private static @Nullable String findPlanProblem(Rule rule, Map<String, Object> arguments) {
        String problem = findProblem(rule, arguments);

        if (problem != null) {
            return problem;
        }

        try {
            ByteChefAppPlans.parse((Map<String, Object>) arguments.get(PLAN_ARGUMENT));

            return null;
        } catch (ConfigurationException configurationException) {
            return configurationException.getMessage() + CALL_AGAIN;
        }
    }

    private static @Nullable String findProblem(Rule rule, Map<String, Object> arguments) {
        Problem problem = rule.findProblem("", arguments);

        return problem == null ? null : problem.toMessage() + CALL_AGAIN;
    }

    private static @Nullable String findPublishProblem(
        Map<String, Object> arguments, ToolArgumentCheck publishReviewCheck) {

        if (arguments.get("contentKeys") == null || arguments.get("unreadKeys") == null) {
            return PUBLISH_KEYS_MISSING;
        }

        String problem = findProblem(PUBLISH_ARGUMENTS, arguments);

        return problem == null ? publishReviewCheck.findProblem(arguments) : problem;
    }

    private static boolean isId(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.doubleValue() >= 0 && isWholeNumber(number);
        }

        if (!(value instanceof String text)) {
            return false;
        }

        Matcher matcher = ID_PATTERN.matcher(text);

        return matcher.matches() && isLong(text);
    }

    private static boolean isLong(String text) {
        try {
            Long.parseLong(text);

            return true;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static boolean isScalar(@Nullable Object value) {
        if (value instanceof Number number) {
            double doubleValue = number.doubleValue();

            return Double.isFinite(doubleValue) && (doubleValue != Math.rint(doubleValue) || isWholeNumber(number));
        }

        return value instanceof String || value instanceof Boolean;
    }

    private static boolean isVisibleText(@Nullable Object value) {
        if (!(value instanceof String text)) {
            return false;
        }

        Matcher matcher = VISIBLE_TEXT_PATTERN.matcher(text);

        return matcher.find();
    }

    private static boolean isWholeNumber(Number number) {
        double doubleValue = number.doubleValue();

        return doubleValue == Math.rint(doubleValue) && Math.abs(doubleValue) <= MAX_SAFE_INTEGER;
    }

    private static Rule list(Rule itemRule, String expectation) {
        return optional((location, value) -> {
            if (!(value instanceof List<?> items)) {
                return new Problem(location, value instanceof String ? expectation + ", not text" : expectation);
            }

            for (int index = 0; index < items.size(); index++) {
                Problem problem = itemRule.findProblem(location + "[" + index + "]", items.get(index));

                if (problem != null) {
                    return problem;
                }
            }

            return null;
        });
    }

    private static Rule mapOf(Rule valueRule) {
        return (location, value) -> {
            if (!(value instanceof Map<?, ?> map)) {
                return newObjectProblem(location, value);
            }

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String entryLocation = toLocation(location, entry.getKey());

                Problem problem = HIDDEN_KEY.equals(entry.getKey())
                    ? new Problem(entryLocation, null) : valueRule.findProblem(entryLocation, entry.getValue());

                if (problem != null) {
                    return problem;
                }
            }

            return null;
        };
    }

    private static Problem newObjectProblem(String location, @Nullable Object value) {
        return new Problem(location, value instanceof String ? "a JSON object, not text" : "a JSON object");
    }

    private static Rule object(Field... fields) {
        List<String> names = Arrays.stream(fields)
            .map(Field::name)
            .toList();

        return (location, value) -> {
            if (!(value instanceof Map<?, ?> map)) {
                return newObjectProblem(location, value);
            }

            for (Object key : map.keySet()) {
                if (!names.contains(key)) {
                    return new Problem(toLocation(location, key), null);
                }
            }

            return Arrays.stream(fields)
                .map(field -> {
                    Rule rule = field.rule();

                    return rule.findProblem(toLocation(location, field.name()), map.get(field.name()));
                })
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        };
    }

    private static Rule oneOf(Enum<?>... constants) {
        List<String> names = Arrays.stream(constants)
            .map(Enum::name)
            .toList();

        return (location, value) -> value instanceof String && names.contains(value)
            ? null : new Problem(location, "one of " + String.join(", ", names));
    }

    private static Rule optional(Rule rule) {
        return (location, value) -> value == null ? null : rule.findProblem(location, value);
    }

    private static String toLocation(String location, Object key) {
        return location.isEmpty() ? String.valueOf(key) : location + "." + key;
    }

    @FunctionalInterface
    private interface Rule {

        @Nullable
        Problem findProblem(String location, @Nullable Object value);
    }

    private record Field(String name, Rule rule) {
    }

    private record Problem(String location, @Nullable String expectation) {

        String toMessage() {
            if (!location.startsWith(PLAN_ARGUMENT + ".")) {
                return expectation == null
                    ? "The tool has no argument " + location : location + " must be " + expectation;
            }

            String planLocation = location.substring(PLAN_ARGUMENT.length() + 1);

            return expectation == null
                ? "The plan has an unknown field at " + planLocation
                : "The plan is not valid at " + planLocation + ": it must be " + expectation;
        }
    }
}
