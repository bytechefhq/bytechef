/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.filter;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ScimFilterParser {

    private static final Pattern AND_PATTERN = Pattern.compile("\\s+and\\s+", Pattern.CASE_INSENSITIVE);
    private static final String EXTERNAL_ID = "externalId";
    private static final Pattern GROUP_CONDITION_PATTERN = Pattern.compile(
        "(displayname|externalid)\\s+eq\\s+\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern USER_CONDITION_PATTERN = Pattern.compile(
        "(username|externalid|emails\\[\\s*type\\s+eq\\s+\"work\"\\s*]\\.value)\\s+eq\\s+\"",
        Pattern.CASE_INSENSITIVE);

    private ScimFilterParser() {
    }

    public static @Nullable ScimFilter parse(@Nullable String filterExpression) {
        List<AttributeValue> attributeValues = parse(filterExpression, USER_CONDITION_PATTERN);

        if (attributeValues == null) {
            return null;
        }

        return new ScimFilter(
            attributeValues.stream()
                .map(attributeValue -> new Condition(
                    toAttribute(attributeValue.attributeName()), attributeValue.value()))
                .toList());
    }

    public static @Nullable ScimGroupFilter parseGroupFilter(@Nullable String filterExpression) {
        List<AttributeValue> attributeValues = parse(filterExpression, GROUP_CONDITION_PATTERN);

        if (attributeValues == null) {
            return null;
        }

        String displayName = null;
        String externalId = null;

        for (AttributeValue attributeValue : attributeValues) {
            boolean externalIdCondition = EXTERNAL_ID.equalsIgnoreCase(attributeValue.attributeName());

            if ((externalIdCondition ? externalId : displayName) != null) {
                return null;
            }

            if (externalIdCondition) {
                externalId = attributeValue.value();
            } else {
                displayName = attributeValue.value();
            }
        }

        return new ScimGroupFilter(displayName, externalId);
    }

    private static @Nullable List<AttributeValue> parse(@Nullable String filterExpression, Pattern conditionPattern) {
        if (filterExpression == null || filterExpression.isBlank()) {
            return null;
        }

        String expression = filterExpression.strip();
        List<AttributeValue> attributeValues = new ArrayList<>();
        Matcher conditionMatcher = conditionPattern.matcher(expression);
        Matcher andMatcher = AND_PATTERN.matcher(expression);

        int index = 0;

        while (true) {
            if (!conditionMatcher.region(index, expression.length())
                .lookingAt()) {

                return null;
            }

            StringBuilder valueBuilder = new StringBuilder();

            index = readValue(expression, conditionMatcher.end(), valueBuilder);

            if (index < 0) {
                return null;
            }

            attributeValues.add(new AttributeValue(conditionMatcher.group(1), valueBuilder.toString()));

            if (index == expression.length()) {
                return attributeValues;
            }

            if (!andMatcher.region(index, expression.length())
                .lookingAt()) {

                return null;
            }

            index = andMatcher.end();
        }
    }

    private static int readValue(String expression, int startIndex, StringBuilder valueBuilder) {
        for (int index = startIndex; index < expression.length(); index++) {
            char character = expression.charAt(index);

            if (character == '"') {
                return index + 1;
            }

            if (character == '\\' && index + 1 < expression.length()) {
                char nextCharacter = expression.charAt(index + 1);

                if (nextCharacter == '"' || nextCharacter == '\\') {
                    character = nextCharacter;

                    index++;
                }
            }

            valueBuilder.append(character);
        }

        return -1;
    }

    private static Attribute toAttribute(String attributeName) {
        if ("userName".equalsIgnoreCase(attributeName)) {
            return Attribute.USER_NAME;
        }

        return EXTERNAL_ID.equalsIgnoreCase(attributeName) ? Attribute.EXTERNAL_ID : Attribute.EMAIL;
    }

    public enum Attribute {
        EMAIL, EXTERNAL_ID, USER_NAME
    }

    public record Condition(Attribute attribute, String value) {
    }

    @SuppressFBWarnings("EI")
    public record ScimFilter(List<Condition> conditions) {
    }

    private record AttributeValue(String attributeName, String value) {
    }
}
