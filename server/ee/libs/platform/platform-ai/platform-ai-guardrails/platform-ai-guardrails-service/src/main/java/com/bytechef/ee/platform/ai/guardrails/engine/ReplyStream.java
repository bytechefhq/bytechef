/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ReplyStream {

    private static final int MAX_TOKEN_LENGTH = 128;
    private static final int MIN_SCANNED_LENGTH = 128;
    private static final int SCAN_WINDOW = 512;

    private final StringBuilder buffer = new StringBuilder();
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
        return emit(buffer.length());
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

        return sensitiveTextGuard.restore(scannedText, json);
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
        int end = text.length() - SCAN_WINDOW;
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
