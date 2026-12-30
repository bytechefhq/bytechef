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
    private static final Pattern CONDITION_PATTERN = Pattern.compile(
        "(username|externalid|emails\\[\\s*type\\s+eq\\s+\"work\"\\s*]\\.value)\\s+eq\\s+\"([^\"]*)\"",
        Pattern.CASE_INSENSITIVE);

    private ScimFilterParser() {
    }

    public static @Nullable ScimFilter parse(@Nullable String filterExpression) {
        if (filterExpression == null || filterExpression.isBlank()) {
            return null;
        }

        String expression = filterExpression.strip();
        List<Condition> conditions = new ArrayList<>();
        Matcher conditionMatcher = CONDITION_PATTERN.matcher(expression);
        Matcher andMatcher = AND_PATTERN.matcher(expression);

        int index = 0;

        while (true) {
            if (!conditionMatcher.region(index, expression.length())
                .lookingAt()) {

                return null;
            }

            conditions.add(new Condition(toAttribute(conditionMatcher.group(1)), conditionMatcher.group(2)));

            if (conditionMatcher.end() == expression.length()) {
                return new ScimFilter(conditions);
            }

            if (!andMatcher.region(conditionMatcher.end(), expression.length())
                .lookingAt()) {

                return null;
            }

            index = andMatcher.end();
        }
    }

    private static Attribute toAttribute(String attributeName) {
        if ("userName".equalsIgnoreCase(attributeName)) {
            return Attribute.USER_NAME;
        }

        return "externalId".equalsIgnoreCase(attributeName) ? Attribute.EXTERNAL_ID : Attribute.EMAIL;
    }

    public enum Attribute {
        EMAIL, EXTERNAL_ID, USER_NAME
    }

    public record Condition(Attribute attribute, String value) {
    }

    @SuppressFBWarnings("EI")
    public record ScimFilter(List<Condition> conditions) {
    }
}
