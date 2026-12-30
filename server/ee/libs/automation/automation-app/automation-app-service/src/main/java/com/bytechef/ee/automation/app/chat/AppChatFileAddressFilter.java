/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import java.util.List;
import java.util.OptionalInt;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppChatFileAddressFilter {

    private static final int MAX_HELD_LENGTH = 2048;
    private static final List<String> STARTS = List.of(AppChatFileAddresses.FILE_PATH, "https://", "http://");

    private final StringBuilder heldText = new StringBuilder();
    private boolean insideAddress;

    String accept(String text) {
        heldText.append(text);

        StringBuilder sb = new StringBuilder();

        boolean goesOn = true;

        while (goesOn) {
            goesOn = insideAddress ? skipAddress(sb) : giveOutWord(sb);
        }

        return sb.toString();
    }

    String finish() {
        String text = heldText.toString();

        heldText.setLength(0);

        insideAddress = false;

        return text;
    }

    int getHeldLength() {
        return heldText.length();
    }

    private int findHeldStart() {
        String text = heldText.toString();
        int length = text.length();

        OptionalInt schemeIndexOptional = AppChatFileAddresses.findScheme(text);

        if (schemeIndexOptional.isPresent() && length - schemeIndexOptional.getAsInt() <= MAX_HELD_LENGTH) {
            return schemeIndexOptional.getAsInt();
        }

        for (int index = Math.max(0, length - AppChatFileAddresses.FILE_PATH.length()); index < length; index++) {
            if (isStart(text, index)) {
                return index;
            }
        }

        return length > 0 && Character.isHighSurrogate(text.charAt(length - 1)) ? length - 1 : length;
    }

    private int findWordEnd() {
        int index = 0;

        while (index < heldText.length() && AppChatFileAddresses.isAddressCharacter(heldText.charAt(index))) {
            index++;
        }

        return index;
    }

    private boolean giveOutWord(StringBuilder sb) {
        int wordEnd = findWordEnd();
        String word = heldText.substring(0, wordEnd);

        int pathIndex = word.indexOf(AppChatFileAddresses.FILE_PATH);

        if (pathIndex >= 0) {
            sb.append(word, 0, AppChatFileAddresses.findStart(word, 0, pathIndex));
            sb.append(AppChatFileAddresses.REPLACEMENT);

            heldText.delete(0, pathIndex + AppChatFileAddresses.FILE_PATH.length());

            insideAddress = true;

            return true;
        }

        if (wordEnd < heldText.length()) {
            sb.append(heldText, 0, wordEnd + 1);

            heldText.delete(0, wordEnd + 1);

            return true;
        }

        int heldStart = findHeldStart();

        sb.append(heldText, 0, heldStart);

        heldText.delete(0, heldStart);

        return false;
    }

    private static boolean isStart(String text, int index) {
        int length = text.length() - index;

        for (String start : STARTS) {
            if (text.regionMatches(true, index, start, 0, length)) {
                return true;
            }
        }

        return false;
    }

    private boolean skipAddress(StringBuilder sb) {
        int wordEnd = findWordEnd();
        int punctuationStart = wordEnd;

        while (punctuationStart > 0 &&
            AppChatFileAddresses.isTrailingPunctuation(heldText.charAt(punctuationStart - 1))) {

            punctuationStart--;
        }

        if (wordEnd < heldText.length()) {
            sb.append(heldText, punctuationStart, wordEnd);

            heldText.delete(0, wordEnd);

            insideAddress = false;

            return true;
        }

        heldText.delete(0, Math.max(punctuationStart, wordEnd - MAX_HELD_LENGTH));

        return false;
    }
}
