/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppChatFileAddresses {

    static final String FILE_PATH = "/file-entries/";
    static final String REPLACEMENT = "[file]";

    private static final String DELIMITERS = "\"'<>()[]{}|\\";
    private static final Pattern SCHEME_PATTERN = Pattern.compile("https?://", Pattern.CASE_INSENSITIVE);
    private static final String TRAILING_PUNCTUATION = ".,;:!?*_`";

    private AppChatFileAddresses() {
    }

    static OptionalInt findScheme(String text) {
        Matcher matcher = SCHEME_PATTERN.matcher(text);

        return matcher.find() ? OptionalInt.of(matcher.start()) : OptionalInt.empty();
    }

    static int findStart(String text, int fromIndex, int pathIndex) {
        int startIndex = pathIndex;

        while (startIndex > fromIndex && isAddressCharacter(text.charAt(startIndex - 1))) {
            startIndex--;
        }

        OptionalInt schemeIndexOptional = findScheme(text.substring(startIndex, pathIndex));

        return schemeIndexOptional.isPresent() ? startIndex + schemeIndexOptional.getAsInt() : pathIndex;
    }

    static boolean isAddressCharacter(char character) {
        return !Character.isWhitespace(character) && !Character.isISOControl(character) &&
            DELIMITERS.indexOf(character) < 0;
    }

    static boolean isTrailingPunctuation(char character) {
        return TRAILING_PUNCTUATION.indexOf(character) >= 0;
    }

    static String replace(String text) {
        int pathIndex = text.indexOf(FILE_PATH);

        if (pathIndex < 0) {
            return text;
        }

        StringBuilder sb = new StringBuilder();
        int copiedIndex = 0;

        while (pathIndex >= 0) {
            int endIndex = findEnd(text, pathIndex + FILE_PATH.length());

            sb.append(text, copiedIndex, findStart(text, copiedIndex, pathIndex));
            sb.append(REPLACEMENT);

            copiedIndex = endIndex;
            pathIndex = text.indexOf(FILE_PATH, copiedIndex);
        }

        sb.append(text, copiedIndex, text.length());

        return sb.toString();
    }

    private static int findEnd(String text, int fromIndex) {
        int endIndex = fromIndex;

        while (endIndex < text.length() && isAddressCharacter(text.charAt(endIndex))) {
            endIndex++;
        }

        while (endIndex > fromIndex && isTrailingPunctuation(text.charAt(endIndex - 1))) {
            endIndex--;
        }

        return endIndex;
    }
}
