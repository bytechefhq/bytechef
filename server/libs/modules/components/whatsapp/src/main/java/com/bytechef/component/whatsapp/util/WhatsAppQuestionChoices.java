/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.whatsapp.util;

import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BODY;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TEXT;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TYPE;

import com.bytechef.component.definition.approval.QuestionButtonPayload;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class WhatsAppQuestionChoices {

    private static final String ELLIPSIS = "...";
    private static final int MAX_BODY_LENGTH = 1024;
    private static final int MAX_BUTTON_COUNT = 3;
    private static final int MAX_BUTTON_TITLE_LENGTH = 20;
    private static final int MAX_ROW_COUNT = 10;
    private static final int MAX_ROW_DESCRIPTION_LENGTH = 72;
    private static final int MAX_ROW_TITLE_LENGTH = 24;
    private static final Pattern QUESTION_NAME = Pattern.compile("question_(\\d{1,9})");
    private static final Pattern QUESTION_OTHER_NAME = Pattern.compile("question_\\d{1,9}_other");
    private static final int RADIO_FIELD_TYPE = 11;
    private static final String TITLE = "title";

    private WhatsAppQuestionChoices() {
    }

    public static Optional<Map<String, Object>> of(
        List<Map<String, ?>> inputs, String bodyText, @Nullable String shortResumeId) {

        if (shortResumeId == null || shortResumeId.isBlank() || bodyText.length() > MAX_BODY_LENGTH) {
            return Optional.empty();
        }

        Question question = fetchOnlyQuestion(inputs);

        if (question == null) {
            return Optional.empty();
        }

        List<Choice> choices = new ArrayList<>();
        List<String> labels = question.labels();

        for (int optionIndex = 0; optionIndex < labels.size(); optionIndex++) {
            choices.add(
                new Choice(
                    QuestionButtonPayload.pick(question.index(), optionIndex, shortResumeId),
                    labels.get(optionIndex)));
        }

        boolean fitsButtons = choices.size() <= MAX_BUTTON_COUNT && labels.stream()
            .allMatch(label -> label.length() <= MAX_BUTTON_TITLE_LENGTH);

        return Optional.of(fitsButtons ? toButtons(choices, bodyText) : toList(choices, bodyText));
    }

    private static String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }

        int end = maxLength - ELLIPSIS.length();

        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }

        String start = text.substring(0, end);

        return start.stripTrailing() + ELLIPSIS;
    }

    private static @Nullable Question fetchOnlyQuestion(List<Map<String, ?>> inputs) {
        Question question = null;

        for (Map<String, ?> input : inputs) {
            String fieldName = String.valueOf(input.get("fieldName"));

            Matcher otherMatcher = QUESTION_OTHER_NAME.matcher(fieldName);

            if (otherMatcher.matches()) {
                continue;
            }

            Matcher matcher = QUESTION_NAME.matcher(fieldName);

            if (question != null || !matcher.matches()) {
                return null;
            }

            List<String> labels = fetchLabels(input);

            if (labels == null) {
                return null;
            }

            question = new Question(Integer.parseInt(matcher.group(1)), labels);
        }

        return question;
    }

    private static @Nullable List<String> fetchLabels(Map<String, ?> input) {
        if (!(input.get("fieldType") instanceof Number fieldType) || fieldType.intValue() != RADIO_FIELD_TYPE ||
            !(input.get("fieldOptions") instanceof List<?> options) || options.isEmpty() ||
            options.size() > MAX_ROW_COUNT) {

            return null;
        }

        List<String> labels = new ArrayList<>();
        Set<String> distinctTitles = new HashSet<>();

        for (Object option : options) {
            if (!(option instanceof Map<?, ?> optionMap) || !(optionMap.get("label") instanceof String label)) {
                return null;
            }

            String singleLineLabel = label.replaceAll("\\s+", " ")
                .strip();

            if (singleLineLabel.isEmpty() || !distinctTitles.add(cut(singleLineLabel, MAX_ROW_TITLE_LENGTH))) {
                return null;
            }

            labels.add(singleLineLabel);
        }

        return labels;
    }

    private static Map<String, Object> toButtons(List<Choice> choices, String bodyText) {
        List<Map<String, Object>> buttons = choices.stream()
            .map(choice -> Map.<String, Object>of(
                TYPE, "reply", "reply", Map.of(ID, choice.id(), TITLE, choice.label())))
            .toList();

        return Map.of(TYPE, "button", BODY, Map.of(TEXT, bodyText), "action", Map.of("buttons", buttons));
    }

    private static Map<String, Object> toList(List<Choice> choices, String bodyText) {
        List<Map<String, Object>> rows = new ArrayList<>();

        for (Choice choice : choices) {
            String label = choice.label();
            Map<String, Object> row = new LinkedHashMap<>();

            row.put(ID, choice.id());
            row.put(TITLE, cut(label, MAX_ROW_TITLE_LENGTH));

            if (label.length() > MAX_ROW_TITLE_LENGTH) {
                row.put("description", cut(label, MAX_ROW_DESCRIPTION_LENGTH));
            }

            rows.add(row);
        }

        return Map.of(
            TYPE, "list", BODY, Map.of(TEXT, bodyText), "action",
            Map.of("button", "Choose", "sections", List.of(Map.of("rows", rows))));
    }

    private record Choice(String id, String label) {
    }

    private record Question(int index, List<String> labels) {
    }
}
