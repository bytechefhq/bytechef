/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ReplyStream {

    private static final Pattern INCOMPLETE_JWT_PATTERN = Pattern.compile(
        "\\beyJ[0-9A-Za-z_-]*+(?:\\.[0-9A-Za-z_-]*+){0,2}$");
    private static final int MAX_SECRET_LENGTH = 16_384;
    private static final int MAX_TOKEN_LENGTH = 128;
    private static final int MIN_SCANNED_LENGTH = 128;
    private static final String PRIVATE_KEY_END = "-----END ";
    private static final String PRIVATE_KEY_START = "-----BEGIN ";
    private static final int SCAN_WINDOW = 512;

    private final StringBuilder buffer = new StringBuilder();
    private final StringBuilder emittedText = new StringBuilder();
    private boolean insideString;
    private final boolean json;
    private final boolean scanned;
    private final SensitiveTextGuard sensitiveTextGuard;

    ReplyStream(SensitiveTextGuard sensitiveTextGuard, boolean json, boolean scanned) {
        this.json = json;
        this.scanned = scanned;
        this.sensitiveTextGuard = sensitiveTextGuard;
    }

    String push(String text) {
        buffer.append(text);

        if (!scanned) {
            return sensitiveTextGuard.hasTokens() ? emit(getIncompleteTokenStart()) : emit(buffer.length());
        }

        if (buffer.length() < SCAN_WINDOW + MIN_SCANNED_LENGTH) {
            return "";
        }

        return emit(getScannedEnd());
    }

    String flush() {
        String text = emit(buffer.length());

        sensitiveTextGuard.reportChangedTokens(emittedText.toString());

        emittedText.setLength(0);

        return text;
    }

    private String emit(int end) {
        if (end <= 0) {
            return "";
        }

        String text = buffer.substring(0, end);

        buffer.delete(0, end);

        String scannedText = scanned ? sensitiveTextGuard.scanReply(text, json, insideString) : text;

        if (json) {
            insideString = SensitiveTextGuard.isInsideString(text, text.length(), insideString);
        }

        String restoredText = sensitiveTextGuard.restore(scannedText, json);

        emittedText.append(restoredText);

        return restoredText;
    }

    private static int getIncompleteSecretStart(String text) {
        int start = text.length();
        int keyIndex = text.lastIndexOf(PRIVATE_KEY_START);

        if (keyIndex >= 0 && text.indexOf(PRIVATE_KEY_END, keyIndex) < 0) {
            start = keyIndex;
        }

        Matcher matcher = INCOMPLETE_JWT_PATTERN.matcher(text);

        if (matcher.find()) {
            start = Math.min(start, matcher.start());
        }

        return text.length() - start > MAX_SECRET_LENGTH ? text.length() : start;
    }

    private int getIncompleteTokenStart() {
        int length = buffer.length();
        int openingIndex = buffer.lastIndexOf("[");
        int start = length;

        if (openingIndex >= 0 && length - openingIndex <= MAX_TOKEN_LENGTH) {
            int closingIndex = buffer.indexOf("]", openingIndex);

            if (closingIndex < 0 || (json && closingIndex == length - 1)) {
                start = openingIndex;
            }
        }

        while (start > 0 && isTokenLead(buffer.charAt(start - 1))) {
            start--;
        }

        return start;
    }

    private int getScannedEnd() {
        String text = buffer.toString();
        int end = Math.min(text.length() - SCAN_WINDOW, getIncompleteSecretStart(text));

        if (end == 0) {
            return 0;
        }

        List<int[]> ranges = sensitiveTextGuard.getReplyRanges(text);
        boolean moved = true;

        while (moved) {
            moved = false;

            for (int[] range : ranges) {
                if (range[0] < end && range[1] > end) {
                    end = range[0];
                    moved = true;
                }
            }
        }

        while (end > 0 && isTokenLead(text.charAt(end - 1))) {
            end--;
        }

        return end;
    }

    private boolean isTokenLead(char character) {
        return character == '\\' || (json && character == '"');
    }
}
