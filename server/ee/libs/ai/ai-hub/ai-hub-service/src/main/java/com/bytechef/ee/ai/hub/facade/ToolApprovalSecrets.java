/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.platform.ai.guardrails.EscapedForms;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ToolApprovalSecrets {

    static final String WITHHELD_TEXT = "The output of the tool is not shown because it can contain a secret";

    private static final Pattern LABEL_PATTERN = Pattern.compile("\\[REDACTED_SECRET_\\d+_[0-9a-f]+]");
    private static final String REPLACEMENT = "[REDACTED_SECRET]";

    private ToolApprovalSecrets() {
    }

    static @Nullable String hide(AiHubToolApproval aiHubToolApproval, @Nullable String text) {
        String labelledArguments = aiHubToolApproval.getLabelledArguments();

        if (labelledArguments == null || text == null) {
            return text;
        }

        Set<String> secrets = findSecrets(labelledArguments, aiHubToolApproval.getArguments());

        if (secrets.isEmpty()) {
            return WITHHELD_TEXT;
        }

        List<String> sortedSecrets = secrets.stream()
            .sorted(Comparator.comparingInt(String::length)
                .reversed())
            .toList();

        String hiddenText = text;

        for (String secret : sortedSecrets) {
            hiddenText = hiddenText.replace(secret, REPLACEMENT);
        }

        return hiddenText;
    }

    private static @Nullable List<Fragment> findFragments(String arguments, String labelledArguments) {
        List<Fragment> fragments = new ArrayList<>();

        return addFragments(fragments, JsonUtils.readTree(arguments), JsonUtils.readTree(labelledArguments))
            ? fragments : null;
    }

    private static boolean addFragments(List<Fragment> fragments, JsonNode jsonNode, JsonNode labelledJsonNode) {
        if (jsonNode.isObject() && labelledJsonNode.isObject()) {
            return addPropertyFragments(fragments, jsonNode, labelledJsonNode);
        }

        if (jsonNode.isArray() && labelledJsonNode.isArray()) {
            return addElementFragments(fragments, jsonNode, labelledJsonNode);
        }

        if (jsonNode.isString() && labelledJsonNode.isString()) {
            return addTextFragments(fragments, jsonNode.asString(), labelledJsonNode.asString());
        }

        return jsonNode.equals(labelledJsonNode);
    }

    private static boolean addElementFragments(
        List<Fragment> fragments, JsonNode jsonNode, JsonNode labelledJsonNode) {

        if (jsonNode.size() != labelledJsonNode.size()) {
            return false;
        }

        for (int index = 0; index < jsonNode.size(); index++) {
            if (!addFragments(fragments, jsonNode.get(index), labelledJsonNode.get(index))) {
                return false;
            }
        }

        return true;
    }

    private static boolean addPropertyFragments(
        List<Fragment> fragments, JsonNode jsonNode, JsonNode labelledJsonNode) {

        if (jsonNode.size() != labelledJsonNode.size()) {
            return false;
        }

        Set<Map.Entry<String, JsonNode>> labelledProperties = labelledJsonNode.properties();

        Iterator<Map.Entry<String, JsonNode>> labelledPropertyIterator = labelledProperties.iterator();

        for (Map.Entry<String, JsonNode> property : jsonNode.properties()) {
            Map.Entry<String, JsonNode> labelledProperty = labelledPropertyIterator.next();

            if (!addTextFragments(fragments, property.getKey(), labelledProperty.getKey()) ||
                !addFragments(fragments, property.getValue(), labelledProperty.getValue())) {

                return false;
            }
        }

        return true;
    }

    private static boolean addTextFragments(List<Fragment> fragments, String text, String labelledText) {
        if (text.equals(labelledText)) {
            return true;
        }

        JsonNode jsonNode = parse(text);
        JsonNode labelledJsonNode = parse(labelledText);

        if (jsonNode != null && labelledJsonNode != null) {
            return addFragments(fragments, jsonNode, labelledJsonNode);
        }

        return fragments.add(new Fragment(text, labelledText));
    }

    private static Set<String> findSecrets(String labelledArguments, String arguments) {
        List<Fragment> fragments = findFragments(arguments, labelledArguments);

        if (fragments == null) {
            return Set.of();
        }

        Map<String, String> values = new HashMap<>();
        List<Fragment> unreadFragments = fragments;
        int valueCount;

        do {
            valueCount = values.size();

            List<Fragment> ambiguousFragments = new ArrayList<>();

            for (Fragment fragment : unreadFragments) {
                Match match = match(fragment, values);

                if (match == Match.NONE) {
                    return Set.of();
                }

                if (match == Match.AMBIGUOUS) {
                    ambiguousFragments.add(fragment);
                }
            }

            unreadFragments = ambiguousFragments;
        } while (!unreadFragments.isEmpty() && values.size() > valueCount);

        if (!unreadFragments.isEmpty()) {
            return Set.of();
        }

        Set<String> secrets = new LinkedHashSet<>();

        for (String value : values.values()) {
            secrets.addAll(EscapedForms.of(value));
        }

        return secrets;
    }

    private static Match match(Fragment fragment, Map<String, String> values) {
        List<String> literals = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        split(fragment.labelledText(), values, literals, labels);

        String text = fragment.text();
        String firstLiteral = literals.getFirst();

        if (labels.isEmpty()) {
            return text.equals(firstLiteral) ? Match.UNIQUE : Match.NONE;
        }

        String lastLiteral = literals.getLast();

        int start = firstLiteral.length();
        int end = text.length() - lastLiteral.length();

        if (end <= start || !text.startsWith(firstLiteral) || !text.endsWith(lastLiteral)) {
            return Match.NONE;
        }

        int[] firstPositions = new int[labels.size() - 1];
        int position = start;

        for (int index = 0; index < firstPositions.length; index++) {
            String literal = literals.get(index + 1);

            firstPositions[index] = text.indexOf(literal, position + 1);

            position = firstPositions[index] + literal.length();

            if (firstPositions[index] < 0 || position >= end) {
                return Match.NONE;
            }
        }

        position = end;

        for (int index = firstPositions.length - 1; index >= 0; index--) {
            String literal = literals.get(index + 1);

            position = text.lastIndexOf(literal, position - 1 - literal.length());

            if (position != firstPositions[index]) {
                return Match.AMBIGUOUS;
            }
        }

        position = start;

        for (int index = 0; index < labels.size(); index++) {
            int valueEnd = index < firstPositions.length ? firstPositions[index] : end;

            String value = text.substring(position, valueEnd);
            String knownValue = values.putIfAbsent(labels.get(index), value);

            if (knownValue != null && !knownValue.equals(value)) {
                return Match.NONE;
            }

            String literal = literals.get(index + 1);

            position = valueEnd + literal.length();
        }

        return Match.UNIQUE;
    }

    private static @Nullable JsonNode parse(String text) {
        String strippedText = text.strip();

        if (!strippedText.startsWith("{") && !strippedText.startsWith("[")) {
            return null;
        }

        try {
            return JsonUtils.readTree(strippedText);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static void split(
        String labelledText, Map<String, String> values, List<String> literals, List<String> labels) {

        Matcher matcher = LABEL_PATTERN.matcher(labelledText);
        StringBuilder literalStringBuilder = new StringBuilder();
        StringBuilder labelStringBuilder = new StringBuilder();
        int start = 0;

        while (matcher.find()) {
            String value = values.get(matcher.group());

            literalStringBuilder.append(labelledText, start, matcher.start());

            start = matcher.end();

            if (value != null) {
                literalStringBuilder.append(value);

                continue;
            }

            if (!labelStringBuilder.isEmpty() && !literalStringBuilder.isEmpty()) {
                labels.add(labelStringBuilder.toString());

                labelStringBuilder.setLength(0);
            }

            if (labelStringBuilder.isEmpty()) {
                literals.add(literalStringBuilder.toString());

                literalStringBuilder.setLength(0);
            }

            labelStringBuilder.append(matcher.group());
        }

        if (!labelStringBuilder.isEmpty()) {
            labels.add(labelStringBuilder.toString());
        }

        literals.add(literalStringBuilder + labelledText.substring(start));
    }

    private enum Match {

        AMBIGUOUS, NONE, UNIQUE
    }

    private record Fragment(String text, String labelledText) {
    }
}
