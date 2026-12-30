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

package com.bytechef.component.telegram.util;

import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.QuestionButtonPayload;
import java.util.ArrayList;
import java.util.HashSet;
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
public final class TelegramQuestionKeyboard {

    public static final int MAX_LABEL_LENGTH = 40;

    private static final int MAX_BUTTON_COUNT = 100;
    private static final int MAX_CALLBACK_DATA_BYTES = 64;
    private static final int MAX_QUESTION_COUNT = 4;
    private static final int MAX_TEXT_LENGTH = 4096;
    private static final int RADIO_FIELD_TYPE = 11;
    private static final int SELECT_FIELD_TYPE = 7;

    private static final Pattern QUESTION_NAME = Pattern.compile("question_(\\d{1,9})");
    private static final Pattern QUESTION_OTHER_NAME = Pattern.compile("question_(\\d{1,9})_other");

    private static final String ELLIPSIS = "...";
    private static final String OWN_ANSWER_HINT = "To write your own answer, use Answer on a page.";
    private static final String TEXT = "text";

    private TelegramQuestionKeyboard() {
    }

    public static Optional<Keyboard> of(
        List<Map<String, ?>> inputs, String summaryText, @Nullable String shortId, String formUrl,
        @Nullable String requestKind, @Nullable String typedAnswerHint) {

        if (shortId == null || shortId.isBlank() || formUrl == null || formUrl.isBlank()) {
            return Optional.empty();
        }

        boolean form = ApprovalChannelFunction.REQUEST_KIND_FORM.equals(requestKind);

        Questions parsed = toQuestions(inputs, form);

        if (parsed == null) {
            return Optional.empty();
        }

        List<Question> questions = parsed.questions();

        if (questions.isEmpty() || questions.size() > MAX_QUESTION_COUNT) {
            return Optional.empty();
        }

        int optionCount = 0;

        for (Question question : questions) {
            List<String> questionOptions = question.options();

            optionCount += questionOptions.size();
        }

        if (optionCount + 2 > MAX_BUTTON_COUNT) {
            return Optional.empty();
        }

        String ownAnswerHint = typedAnswerHint;

        if (ownAnswerHint == null && parsed.hasOwnAnswer()) {
            ownAnswerHint = OWN_ANSWER_HINT;
        }

        Keyboard keyboard = null;

        Question firstQuestion = questions.getFirst();

        if (questions.size() == 1 && isOneTap(firstQuestion, form)) {
            keyboard = toOneTapKeyboard(firstQuestion, summaryText, shortId, formUrl, form, ownAnswerHint);
        }

        if (keyboard == null) {
            keyboard = toTickKeyboard(questions, summaryText, shortId, formUrl, form, ownAnswerHint);
        }

        String text = keyboard.text();

        if (text.length() > MAX_TEXT_LENGTH) {
            return Optional.empty();
        }

        return Optional.of(keyboard);
    }

    private static boolean isOneTap(Question question, boolean form) {
        if (question.multiple() || form && !question.required()) {
            return false;
        }

        List<String> options = question.options();
        Set<String> distinctLabels = new HashSet<>(options);

        return distinctLabels.size() == options.size();
    }

    private static String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }

        int end = maxLength - ELLIPSIS.length();

        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }

        return text.substring(0, end) + ELLIPSIS;
    }

    private static boolean isTrue(@Nullable Object value) {
        if (value == null) {
            return false;
        }

        String text = String.valueOf(value);

        return Boolean.parseBoolean(text.trim());
    }

    private static @Nullable List<String> toOptionLabels(Object fieldOptions) {
        if (!(fieldOptions instanceof List<?> optionList) || optionList.isEmpty()) {
            return null;
        }

        List<String> labels = new ArrayList<>();
        Set<String> values = new HashSet<>();

        for (Object optionObject : optionList) {
            if (!(optionObject instanceof Map<?, ?> option) || !(option.get("label") instanceof String label) ||
                !(option.get("value") instanceof String value) || label.isBlank() || value.isBlank() ||
                !values.add(value)) {

                return null;
            }

            labels.add(label);
        }

        return labels;
    }

    private static @Nullable Questions toQuestions(List<Map<String, ?>> inputs, boolean form) {
        List<Question> questions = new ArrayList<>();
        Set<String> fieldNames = new HashSet<>();
        Set<Integer> indexes = new HashSet<>();
        Set<Integer> ownAnswerIndexes = new HashSet<>();

        for (int position = 0; position < inputs.size(); position++) {
            Map<String, ?> input = inputs.get(position);

            if (!(input.get("fieldName") instanceof String fieldName) || !fieldNames.add(fieldName)) {
                return null;
            }

            int index = position;

            if (!form) {
                Matcher otherMatcher = QUESTION_OTHER_NAME.matcher(fieldName);

                if (otherMatcher.matches()) {
                    ownAnswerIndexes.add(Integer.parseInt(otherMatcher.group(1)));

                    continue;
                }

                Matcher matcher = QUESTION_NAME.matcher(fieldName);

                if (!matcher.matches()) {
                    return null;
                }

                index = Integer.parseInt(matcher.group(1));
            }

            Question question = toQuestion(input, index);

            if (question == null || !indexes.add(index)) {
                return null;
            }

            questions.add(question);
        }

        if (!indexes.containsAll(ownAnswerIndexes)) {
            return null;
        }

        return new Questions(questions, !ownAnswerIndexes.isEmpty());
    }

    private static @Nullable Question toQuestion(Map<String, ?> input, int index) {
        Object defaultValue = input.get("defaultValue");

        if (defaultValue != null) {
            String defaultText = String.valueOf(defaultValue);

            if (!defaultText.isBlank()) {
                return null;
            }
        }

        if (!(input.get("fieldLabel") instanceof String label) || label.isBlank() ||
            !(input.get("fieldType") instanceof Number fieldTypeNumber)) {

            return null;
        }

        int fieldType = fieldTypeNumber.intValue();

        if (fieldType != RADIO_FIELD_TYPE && fieldType != SELECT_FIELD_TYPE) {
            return null;
        }

        List<String> optionLabels = toOptionLabels(input.get("fieldOptions"));

        if (optionLabels == null) {
            return null;
        }

        boolean multiple = fieldType == SELECT_FIELD_TYPE && isTrue(input.get("multipleChoice"));

        return new Question(index, label, isTrue(input.get("required")), multiple, optionLabels);
    }

    private static @Nullable Keyboard toOneTapKeyboard(
        Question question, String summaryText, String shortId, String formUrl, boolean form,
        @Nullable String ownAnswerHint) {

        List<List<Map<String, String>>> rows = new ArrayList<>();
        boolean labelCut = false;

        List<String> options = question.options();

        for (int optionIndex = 0; optionIndex < options.size(); optionIndex++) {
            String payload = QuestionButtonPayload.pick(question.index(), optionIndex, shortId);

            if (!QuestionButtonPayload.fits(payload, MAX_CALLBACK_DATA_BYTES)) {
                return null;
            }

            String label = options.get(optionIndex);

            labelCut = labelCut || label.length() > MAX_LABEL_LENGTH;

            rows.add(List.of(Map.of(TEXT, cut(label, MAX_LABEL_LENGTH), "callback_data", payload)));
        }

        rows.add(List.of(pageButton(formUrl)));

        StringBuilder builder = new StringBuilder(summaryText);

        builder.append("\n\n");
        appendQuestion(builder, null, question, form);

        if (labelCut) {
            appendOptions(builder, question);
        }

        appendOwnAnswerHint(builder, ownAnswerHint);

        String text = builder.toString();

        return new Keyboard(text.stripTrailing(), rows);
    }

    private static Keyboard toTickKeyboard(
        List<Question> questions, String summaryText, String shortId, String formUrl, boolean form,
        @Nullable String ownAnswerHint) {

        List<List<Map<String, String>>> rows = new ArrayList<>();

        StringBuilder builder = new StringBuilder(summaryText);

        builder.append("\n\n");

        for (int questionPosition = 0; questionPosition < questions.size(); questionPosition++) {
            Question question = questions.get(questionPosition);

            appendQuestion(builder, questionPosition + 1, question, form);
            appendOptions(builder, question);

            List<String> options = question.options();

            for (int optionIndex = 0; optionIndex < options.size(); optionIndex++) {
                String payload = question.multiple()
                    ? QuestionButtonPayload.tick(question.index(), optionIndex)
                    : QuestionButtonPayload.tickSingle(question.index(), optionIndex);

                String label = (questionPosition + 1) + "." + (optionIndex + 1) + " " + options.get(optionIndex);

                rows.add(List.of(Map.of(TEXT, cut(label, MAX_LABEL_LENGTH), "callback_data", payload)));
            }
        }

        builder.append("Tap your choices, then press Send.");

        appendOwnAnswerHint(builder, ownAnswerHint);

        rows.add(
            List.of(
                Map.of(
                    TEXT, "Send", "callback_data",
                    form ? QuestionButtonPayload.sendForm(shortId) : QuestionButtonPayload.send(shortId))));
        rows.add(List.of(pageButton(formUrl)));

        return new Keyboard(builder.toString(), rows);
    }

    private static void appendQuestion(
        StringBuilder builder, @Nullable Integer number, Question question, boolean form) {
        if (number != null) {
            builder.append(number)
                .append(". ");
        }

        builder.append(question.label());

        if (form && question.required()) {
            builder.append(" (required)");
        }

        builder.append("\n");
    }

    private static void appendOwnAnswerHint(StringBuilder builder, @Nullable String ownAnswerHint) {
        if (ownAnswerHint != null) {
            builder.append("\n")
                .append(ownAnswerHint);
        }
    }

    private static void appendOptions(StringBuilder builder, Question question) {
        List<String> options = question.options();

        for (int optionIndex = 0; optionIndex < options.size(); optionIndex++) {
            builder.append("  ")
                .append(optionIndex + 1)
                .append(") ")
                .append(options.get(optionIndex))
                .append("\n");
        }
    }

    private static Map<String, String> pageButton(String formUrl) {
        return Map.of(TEXT, "Answer on a page", "url", formUrl);
    }

    public record Keyboard(String text, List<List<Map<String, String>>> rows) {

        public Keyboard {
            rows = List.copyOf(rows);
        }
    }

    private record Questions(List<Question> questions, boolean hasOwnAnswer) {
    }

    private record Question(int index, String label, boolean required, boolean multiple, List<String> options) {
    }
}
