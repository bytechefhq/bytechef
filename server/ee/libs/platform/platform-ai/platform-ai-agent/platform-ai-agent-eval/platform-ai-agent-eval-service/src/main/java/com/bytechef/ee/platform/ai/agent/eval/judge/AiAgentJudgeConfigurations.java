/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.judge;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiAgentJudgeConfigurations {

    private static final Set<String> MODEL_KEYS = Set.of("componentName", "componentVersion", "connectionId", "model");

    private AiAgentJudgeConfigurations() {
    }

    public static Map<String, Object> toConfiguration(
        AiAgentJudgeType type, Map<String, ?> configuration, Map<String, ?> existingConfiguration) {

        return toConfiguration(type, configuration, existingConfiguration, false);
    }

    public static Map<String, Object> toConfiguration(
        AiAgentJudgeType type, Map<String, ?> configuration, Map<String, ?> existingConfiguration,
        boolean judgeModelEditable) {

        if (!judgeModelEditable) {
            for (String modelKey : MODEL_KEYS) {
                Object modelValue = configuration.get(modelKey);

                if (modelValue != null && !Objects.equals(modelValue, existingConfiguration.get(modelKey))) {
                    throw new IllegalArgumentException(
                        "'" + modelKey + "' cannot be set here - a judge model is picked in the judge dialog");
                }
            }
        }

        return switch (type) {
            case CONTAINS_TEXT -> toContainsTextConfiguration(configuration);
            case JSON_SCHEMA -> toJsonSchemaConfiguration(configuration);
            case LLM_RULE -> toLlmRuleConfiguration(
                configuration, judgeModelEditable ? configuration : existingConfiguration);
            case REGEX_MATCH -> toRegexMatchConfiguration(configuration);
            case RESPONSE_LENGTH -> toResponseLengthConfiguration(configuration);
            case SIMILARITY -> toSimilarityConfiguration(configuration);
            case STRING_EQUALS -> toStringEqualsConfiguration(configuration);
            case TOOL_USAGE -> toToolUsageConfiguration(configuration);
        };
    }

    private static Map<String, Object> toContainsTextConfiguration(Map<String, ?> configuration) {
        Map<String, Object> result = new LinkedHashMap<>();

        String mode = getContainsTextMode(configuration);

        result.put("text", getRequiredText(configuration, "text", AiAgentJudgeType.CONTAINS_TEXT));
        result.put("mode", mode);
        result.put("mustNotContain", mode.equals("MUST_NOT_CONTAIN"));

        return result;
    }

    private static Map<String, Object> toJsonSchemaConfiguration(Map<String, ?> configuration) {
        if (!(configuration.get("schema") instanceof Map<?, ?> schema)) {
            throw new IllegalArgumentException("A JSON_SCHEMA judge needs 'schema', a JSON object");
        }

        Object required = schema.get("required");

        if (required != null && !(required instanceof List<?>)) {
            throw new IllegalArgumentException("'schema.required' must be a list of field names");
        }

        return new LinkedHashMap<>(Map.of("schema", schema));
    }

    private static Map<String, Object> toLlmRuleConfiguration(
        Map<String, ?> configuration, Map<String, ?> modelConfiguration) {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("rule", getRequiredText(configuration, "rule", AiAgentJudgeType.LLM_RULE));

        if (Boolean.TRUE.equals(configuration.get("truncateLongConversations"))) {
            result.put("truncateLongConversations", true);
        }

        for (String modelKey : MODEL_KEYS) {
            Object modelValue = modelConfiguration.get(modelKey);

            if (modelValue != null) {
                result.put(modelKey, modelValue);
            }
        }

        return result;
    }

    private static Map<String, Object> toRegexMatchConfiguration(Map<String, ?> configuration) {
        Map<String, Object> result = new LinkedHashMap<>();

        String mode = getRegexMatchMode(configuration);
        String pattern = getRequiredText(configuration, "pattern", AiAgentJudgeType.REGEX_MATCH);

        try {
            Pattern.compile(pattern);
        } catch (PatternSyntaxException exception) {
            throw new IllegalArgumentException(
                "'pattern' is not a valid regular expression: " + exception.getDescription(), exception);
        }

        result.put("pattern", pattern);
        result.put("mode", mode);
        result.put("mustNotMatch", mode.equals("MUST_NOT_MATCH"));

        return result;
    }

    private static Map<String, Object> toResponseLengthConfiguration(Map<String, ?> configuration) {
        Map<String, Object> result = new LinkedHashMap<>();

        Integer minLength = getInteger(configuration, "minLength", 0);
        Integer maxLength = getInteger(configuration, "maxLength", 0);

        if (minLength == null && maxLength == null) {
            throw new IllegalArgumentException("A RESPONSE_LENGTH judge needs 'minLength', 'maxLength' or both");
        }

        if (minLength != null && maxLength != null && minLength > maxLength) {
            throw new IllegalArgumentException("'minLength' must not be greater than 'maxLength'");
        }

        if (minLength != null) {
            result.put("minLength", minLength);
        }

        if (maxLength != null) {
            result.put("maxLength", maxLength);
        }

        return result;
    }

    private static Map<String, Object> toSimilarityConfiguration(Map<String, ?> configuration) {
        Map<String, Object> result = new LinkedHashMap<>();

        double threshold = 0.8;
        Object thresholdValue = configuration.get("threshold");

        if (thresholdValue instanceof Number number) {
            threshold = number.doubleValue();
        } else if (thresholdValue != null) {
            throw new IllegalArgumentException("'threshold' must be a number between 0 and 1");
        }

        if (threshold < 0 || threshold > 1) {
            throw new IllegalArgumentException("'threshold' must be a number between 0 and 1");
        }

        if (configuration.get("expectedOutput") instanceof String expectedOutput && !expectedOutput.isBlank()) {
            result.put("expectedOutput", expectedOutput);
        }

        result.put("threshold", threshold);
        result.put("algorithm", getChoice(configuration, "algorithm", List.of("COSINE", "EDIT_DISTANCE")));

        return result;
    }

    private static Map<String, Object> toStringEqualsConfiguration(Map<String, ?> configuration) {
        Map<String, Object> result = new LinkedHashMap<>();

        result.put(
            "expectedValue", getRequiredText(configuration, "expectedValue", AiAgentJudgeType.STRING_EQUALS));
        result.put("caseSensitive", !Boolean.FALSE.equals(configuration.get("caseSensitive")));

        return result;
    }

    private static Map<String, Object> toToolUsageConfiguration(Map<String, ?> configuration) {
        Map<String, Object> result = new LinkedHashMap<>();

        Integer count = getInteger(configuration, "count", 0);

        result.put("toolName", getRequiredText(configuration, "toolName", AiAgentJudgeType.TOOL_USAGE));
        result.put("position", getChoice(configuration, "position", List.of("ANYWHERE", "FIRST", "LAST")));
        result.put("comparison", getChoice(configuration, "comparison", List.of("AT_LEAST", "AT_MOST", "EXACTLY")));
        result.put("count", Objects.requireNonNullElse(count, 1));

        return result;
    }

    private static String getChoice(Map<String, ?> configuration, String key, List<String> choices) {
        Object value = configuration.get(key);

        if (value == null) {
            return choices.getFirst();
        }

        String choice = value.toString();

        if (!choices.contains(choice)) {
            throw new IllegalArgumentException("'" + key + "' must be one of " + choices + ", got '" + choice + "'");
        }

        return choice;
    }

    @Nullable
    private static Integer getInteger(Map<String, ?> configuration, String key, int minimum) {
        Object value = configuration.get(key);

        if (value == null) {
            return null;
        }

        if (!(value instanceof Number number) || number.intValue() < minimum) {
            throw new IllegalArgumentException("'" + key + "' must be a whole number of at least " + minimum);
        }

        return number.intValue();
    }

    public static String getContainsTextMode(Map<String, ?> configuration) {
        return getMode(configuration, "mustNotContain", "MUST_CONTAIN", "MUST_NOT_CONTAIN");
    }

    public static String getRegexMatchMode(Map<String, ?> configuration) {
        return getMode(configuration, "mustNotMatch", "MUST_MATCH", "MUST_NOT_MATCH");
    }

    private static String getMode(
        Map<String, ?> configuration, String negatedKey, String requiredMode, String prohibitedMode) {

        if (configuration.get("mode") == null) {
            return Boolean.TRUE.equals(configuration.get(negatedKey)) ? prohibitedMode : requiredMode;
        }

        return getChoice(configuration, "mode", List.of(requiredMode, prohibitedMode));
    }

    private static String getRequiredText(Map<String, ?> configuration, String key, AiAgentJudgeType type) {
        if (!(configuration.get(key) instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException("A " + type + " judge needs '" + key + "'");
        }

        return text;
    }
}
