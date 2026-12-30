/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class XmlTextUtils {

    private XmlTextUtils() {
    }

    static String toLine(@Nullable String text) {
        String validText = toValidText(text);

        String line = validText.replaceAll("\\s+", " ");

        return line.trim();
    }

    static String toValidText(@Nullable String text) {
        if (text == null) {
            return "";
        }

        StringBuilder sb = new StringBuilder(text.length());

        text.codePoints()
            .filter(XmlTextUtils::isValidCodePoint)
            .forEach(sb::appendCodePoint);

        return sb.toString();
    }

    private static boolean isValidCodePoint(int codePoint) {
        return codePoint == '\t' || codePoint == '\n' || codePoint == '\r' ||
            (codePoint >= 0x20 && codePoint <= 0xD7FF) || (codePoint >= 0xE000 && codePoint <= 0xFFFD) ||
            (codePoint >= 0x10000 && codePoint <= 0x10FFFF);
    }
}
