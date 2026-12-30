/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableSet;
import java.util.TreeSet;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class KnownValues {

    private static final int MIN_LENGTH = 2;

    private final Map<String, KnownValue> knownValues = new HashMap<>();
    private final Map<Integer, NavigableSet<Integer>> lengthsByPrefix = new HashMap<>();

    synchronized void add(String value, String replacement, boolean partOfWord) {
        if (value.length() < MIN_LENGTH) {
            return;
        }

        knownValues.merge(
            value, new KnownValue(replacement, partOfWord),
            (knownValue, newKnownValue) -> new KnownValue(
                knownValue.replacement(), knownValue.partOfWord() || newKnownValue.partOfWord()));

        lengthsByPrefix.computeIfAbsent(prefixOf(value, 0), _ -> new TreeSet<>(Comparator.reverseOrder()))
            .add(value.length());
    }

    synchronized String replaceIn(String text, Consumer<String> replacementConsumer) {
        StringBuilder sb = new StringBuilder(text.length());
        int position = 0;
        int index = 0;

        while (index <= text.length() - MIN_LENGTH) {
            int length = findLengthAt(text, index);

            if (length == 0) {
                index++;

                continue;
            }

            KnownValue knownValue = knownValues.get(text.substring(index, index + length));

            sb.append(text, position, index)
                .append(knownValue.replacement());

            replacementConsumer.accept(knownValue.replacement());

            index += length;
            position = index;
        }

        if (position == 0) {
            return text;
        }

        sb.append(text, position, text.length());

        return sb.toString();
    }

    static boolean isInsideWord(String text, int index) {
        return index > 0 && index < text.length() && Character.isLetterOrDigit(text.charAt(index - 1)) &&
            Character.isLetterOrDigit(text.charAt(index));
    }

    private int findLengthAt(String text, int index) {
        NavigableSet<Integer> lengths = lengthsByPrefix.get(prefixOf(text, index));

        if (lengths == null) {
            return 0;
        }

        for (int length : lengths) {
            int end = index + length;

            if (end > text.length()) {
                continue;
            }

            @Nullable
            KnownValue knownValue = knownValues.get(text.substring(index, end));

            if (knownValue != null &&
                (knownValue.partOfWord() || (!isInsideWord(text, index) && !isInsideWord(text, end)))) {

                return length;
            }
        }

        return 0;
    }

    private static int prefixOf(String text, int index) {
        return (text.charAt(index) << 16) | text.charAt(index + 1);
    }

    private record KnownValue(String replacement, boolean partOfWord) {
    }
}
