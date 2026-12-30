/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class SecretTokenSession {

    private static final String LABEL = "[REDACTED_SECRET]";
    private static final int SESSION_ID_LENGTH = 8;

    private final String sessionId;
    private final Pattern tokenPattern;
    private final Map<String, String> tokenToValue = new HashMap<>();
    private final Map<String, String> valueToToken = new HashMap<>();

    SecretTokenSession() {
        String randomId = String.valueOf(UUID.randomUUID());

        this.sessionId = randomId.substring(0, SESSION_ID_LENGTH);
        this.tokenPattern = Pattern.compile("\\[REDACTED_SECRET_\\d+_" + sessionId + "]");
    }

    boolean containsToken(String text) {
        Matcher matcher = tokenPattern.matcher(text);

        return matcher.find();
    }

    List<int[]> getTokenRanges(String text) {
        Matcher matcher = tokenPattern.matcher(text);
        List<int[]> ranges = new ArrayList<>();

        while (matcher.find()) {
            ranges.add(new int[] {
                matcher.start(), matcher.end()
            });
        }

        return ranges;
    }

    String label(String text) {
        Matcher matcher = tokenPattern.matcher(text);

        return matcher.replaceAll(LABEL);
    }

    synchronized String restore(String text) {
        Matcher matcher = tokenPattern.matcher(text);

        return matcher.replaceAll(
            matchResult -> {
                String token = matchResult.group();

                return Matcher.quoteReplacement(tokenToValue.getOrDefault(token, token));
            });
    }

    synchronized String tokenFor(String value) {
        String restoredValue = restore(value);

        String existingToken = valueToToken.get(restoredValue);

        if (existingToken != null) {
            return existingToken;
        }

        String token = "[REDACTED_SECRET_" + (tokenToValue.size() + 1) + "_" + sessionId + "]";

        tokenToValue.put(token, restoredValue);
        valueToToken.put(restoredValue, token);

        return token;
    }

    synchronized String withoutTokens(String text) {
        Matcher matcher = tokenPattern.matcher(text);

        return matcher.replaceAll(
            matchResult -> {
                String token = matchResult.group();

                return tokenToValue.containsKey(token) ? " " : Matcher.quoteReplacement(token);
            });
    }
}
