/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppInvocationTexts {

    private static final Pattern CONTROL_CHARACTER_PATTERN = Pattern.compile("\\p{Cc}");
    private static final int MAX_NAME_LENGTH = 100;

    private AppInvocationTexts() {
    }

    static String toName(String name) {
        String shortName = name;

        if (name.length() > MAX_NAME_LENGTH) {
            boolean splitsCharacter = Character.isSurrogatePair(
                name.charAt(MAX_NAME_LENGTH - 1), name.charAt(MAX_NAME_LENGTH));

            shortName = name.substring(0, splitsCharacter ? MAX_NAME_LENGTH - 1 : MAX_NAME_LENGTH);
        }

        return CONTROL_CHARACTER_PATTERN.matcher(shortName)
            .replaceAll("?");
    }

    static @Nullable String withoutNul(@Nullable String text) {
        return text == null ? null : text.replace('\u0000', '?');
    }
}
