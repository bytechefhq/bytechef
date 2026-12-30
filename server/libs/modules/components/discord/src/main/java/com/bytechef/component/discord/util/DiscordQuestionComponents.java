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

package com.bytechef.component.discord.util;

import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.QuestionButtonPayload;
import com.bytechef.component.discord.cluster.DiscordApprovalChannel;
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
public final class DiscordQuestionComponents {

    public static final int MAX_MODAL_FIELDS = 5;
    public static final int MAX_OPTION_LABEL_LENGTH = 100;
    public static final int MAX_QUESTIONS = 4;

    private static final int BUTTONS_PER_ROW = 5;
    private static final int MAX_BUTTON_LABEL_LENGTH = 80;
    private static final int MAX_CONTENT_LENGTH = 2_000;
    private static final int MAX_CUSTOM_ID_LENGTH = 100;
    private static final int MAX_ONE_TAP_OPTIONS = 20;
    private static final int MAX_PLACEHOLDER_LENGTH = 150;
    private static final int MAX_SELECT_OPTIONS = 25;
    private static final int RADIO_FIELD_TYPE = 11;
    private static final int SELECT_FIELD_TYPE = 7;
    private static final int TEXTAREA_FIELD_TYPE = 5;
    private static final int TEXT_FIELD_TYPE = 6;

    private static final Pattern QUESTION_NAME = Pattern.compile("question_(\\d{1,9})");
    private static final Pattern QUESTION_OTHER_NAME = Pattern.compile("question_(\\d{1,9})_other");

    private static final String COMPONENTS = "components";
    private static final String CUSTOM_ID = "custom_id";
    private static final String ELLIPSIS = "...";
    private static final String LABEL = "label";
    private static final String OWN_ANSWER_HINT = "To write your own answer, use Write an answer, or Answer on a page.";
    private static final String TEXT_FIELDS_HINT = "Fill in the text fields with Write an answer.";
    private static final String TYPE = "type";
    private static final String ZERO_WIDTH_SPACE = "​";

    private DiscordQuestionComponents() {
    }

    public static Optional<List<Map<String, Object>>> of(
        List<Map<String, ?>> inputs, @Nullable String shortId, String formUrl) {

        boolean form = false;

        for (Map<String, ?> input : inputs) {
            Object fieldName = input.get("fieldName");

            if (!(fieldName instanceof String name) || !QUESTION_NAME.matcher(name)
                .matches()
                && !QUESTION_OTHER_NAME.matcher(name)
                    .matches()) {

                form = true;
            }
        }

        String requestKind =
            form ? ApprovalChannelFunction.REQUEST_KIND_FORM : ApprovalChannelFunction.REQUEST_KIND_QUESTION;

        Optional<Message> message = of(inputs, "", shortId, formUrl, requestKind, null);

        return message.map(Message::rows);
    }

    public static Optional<Message> of(
        List<Map<String, ?>> inputs, String summaryText, @Nullable String shortId, @Nullable String formUrl,
        @Nullable String requestKind, @Nullable String typedAnswerHint) {

        if (shortId == null || shortId.length() < 2 || formUrl == null || formUrl.isBlank()) {
            return Optional.empty();
        }

        boolean form = ApprovalChannelFunction.REQUEST_KIND_FORM.equals(requestKind);

        List<Field> fields = toFields(inputs, form);

        if (fields == null) {
            return Optional.empty();
        }

        List<Field> choices = new ArrayList<>();
        List<Field> texts = new ArrayList<>();

        for (Field field : fields) {
            if (field.text()) {
                texts.add(field);
            } else {
                choices.add(field);
            }
        }

        if (choices.isEmpty() || choices.size() > MAX_QUESTIONS || texts.size() > MAX_MODAL_FIELDS) {
            return Optional.empty();
        }

        for (Field choice : choices) {
            if (choice.options()
                .size() > MAX_SELECT_OPTIONS) {

                return Optional.empty();
            }
        }

        String sendPayload = form ? QuestionButtonPayload.sendForm(shortId) : QuestionButtonPayload.send(shortId);

        if (!QuestionButtonPayload.fits(sendPayload, MAX_CUSTOM_ID_LENGTH)) {
            return Optional.empty();
        }

        boolean ownAnswer = false;
        boolean freeText = false;

        for (Field text : texts) {
            ownAnswer = ownAnswer || text.other();
            freeText = freeText || !text.other();
        }

        List<Map<String, Object>> rows = toOneTapRows(choices, texts, shortId, formUrl, form);

        boolean oneTap = rows != null;

        if (!oneTap) {
            rows = toMenuRows(fields, choices, texts, sendPayload, shortId, formUrl);
        }

        String content = toContent(fields, summaryText, oneTap, ownAnswer, freeText, form);

        if (typedAnswerHint != null) {
            content = content + "\n\n" + typedAnswerHint;
        }

        if (content.length() > MAX_CONTENT_LENGTH) {
            return Optional.empty();
        }

        return Optional.of(new Message(content, rows));
    }

    private static @Nullable List<Map<String, Object>> toOneTapRows(
        List<Field> choices, List<Field> texts, String shortId, String formUrl, boolean form) {

        if (choices.size() != 1) {
            return null;
        }

        Field choice = choices.getFirst();

        List<String> options = choice.options();

        if (choice.multiple() || options.size() > MAX_ONE_TAP_OPTIONS
            || form && (!choice.required() || !texts.isEmpty())
            || new HashSet<>(options).size() != options.size()) {

            return null;
        }

        for (Field text : texts) {
            if (!text.other()) {
                return null;
            }
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        List<Map<String, Object>> buttons = new ArrayList<>();

        for (int optionIndex = 0; optionIndex < options.size(); optionIndex++) {
            String payload = QuestionButtonPayload.pick(choice.index(), optionIndex, shortId);

            if (!QuestionButtonPayload.fits(payload, MAX_CUSTOM_ID_LENGTH)) {
                return null;
            }

            buttons.add(interactionButton(cut(options.get(optionIndex), MAX_BUTTON_LABEL_LENGTH), 1, payload));

            if (buttons.size() == BUTTONS_PER_ROW) {
                rows.add(actionRow(buttons));

                buttons = new ArrayList<>();
            }
        }

        if (!buttons.isEmpty()) {
            rows.add(actionRow(buttons));
        }

        List<Map<String, Object>> lastRow = new ArrayList<>();

        if (!texts.isEmpty()) {
            lastRow.add(interactionButton("Write an answer", 2, QuestionButtonPayload.write(shortId)));
        }

        lastRow.add(linkButton(formUrl));

        rows.add(actionRow(lastRow));

        return rows;
    }

    private static List<Map<String, Object>> toMenuRows(
        List<Field> fields, List<Field> choices, List<Field> texts, String sendPayload, String shortId,
        String formUrl) {

        List<Map<String, Object>> rows = new ArrayList<>();

        for (Field choice : choices) {
            List<Map<String, Object>> options = new ArrayList<>();

            List<String> optionLabels = choice.options();

            for (int optionIndex = 0; optionIndex < optionLabels.size(); optionIndex++) {
                Map<String, Object> option = new LinkedHashMap<>();

                option.put(LABEL, cut(optionLabels.get(optionIndex), MAX_OPTION_LABEL_LENGTH));
                option.put("value", String.valueOf(optionIndex));

                options.add(option);
            }

            Map<String, Object> select = new LinkedHashMap<>();

            select.put(TYPE, 3);
            select.put(CUSTOM_ID, "m" + choice.index());
            select.put("placeholder", cut(shownNumber(fields, choice) + ". " + choice.label(), MAX_PLACEHOLDER_LENGTH));
            select.put("min_values", 0);
            select.put("max_values", choice.multiple() ? options.size() : 1);
            select.put("options", options);

            rows.add(actionRow(List.of(select)));
        }

        List<Map<String, Object>> lastRow = new ArrayList<>();

        lastRow.add(interactionButton("Send", 1, sendPayload));

        if (!texts.isEmpty()) {
            lastRow.add(interactionButton("Write an answer", 2, QuestionButtonPayload.write(shortId)));
        }

        lastRow.add(linkButton(formUrl));

        rows.add(actionRow(lastRow));

        return rows;
    }

    private static String toContent(
        List<Field> fields, String summaryText, boolean oneTap, boolean ownAnswer, boolean freeText, boolean form) {

        StringBuilder builder = new StringBuilder(summaryText);

        if (!builder.isEmpty()) {
            builder.append("\n\n");
        }

        for (Field field : fields) {
            if (field.other()) {
                continue;
            }

            if (!oneTap) {
                builder.append(shownNumber(fields, field))
                    .append(". ");
            }

            builder.append(escape(field.label()));

            if (form && field.required()) {
                builder.append(" (required)");
            }

            builder.append("\n");

            if (!field.text()) {
                List<String> options = field.options();

                for (int optionIndex = 0; optionIndex < options.size(); optionIndex++) {
                    builder.append("  ")
                        .append(optionIndex + 1)
                        .append(") ")
                        .append(escape(options.get(optionIndex)))
                        .append("\n");
                }
            }
        }

        if (!oneTap) {
            builder.append("Choose from the menus, then press Send.\n");
        }

        if (ownAnswer) {
            builder.append(OWN_ANSWER_HINT)
                .append("\n");
        }

        if (freeText) {
            builder.append(TEXT_FIELDS_HINT)
                .append("\n");
        }

        return builder.toString()
            .stripTrailing();
    }

    private static int shownNumber(List<Field> fields, Field target) {
        int number = 0;

        for (Field field : fields) {
            if (field.other()) {
                continue;
            }

            number++;

            if (field == target) {
                break;
            }
        }

        return number;
    }

    private static String escape(String text) {
        String escaped = DiscordApprovalChannel.escapeMarkdown(text);

        return escaped.replace("@", "@" + ZERO_WIDTH_SPACE);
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

    private static @Nullable List<Field> toFields(List<Map<String, ?>> inputs, boolean form) {
        List<Field> fields = new ArrayList<>();
        Set<String> fieldNames = new HashSet<>();
        Set<Integer> indexes = new HashSet<>();
        Set<Integer> ownAnswerIndexes = new HashSet<>();

        for (int position = 0; position < inputs.size(); position++) {
            Map<String, ?> input = inputs.get(position);

            if (!(input.get("fieldName") instanceof String fieldName) || !fieldNames.add(fieldName)) {
                return null;
            }

            int index = position;
            boolean other = false;

            if (!form) {
                Matcher otherMatcher = QUESTION_OTHER_NAME.matcher(fieldName);

                if (otherMatcher.matches()) {
                    index = Integer.parseInt(otherMatcher.group(1));
                    other = true;

                    ownAnswerIndexes.add(index);
                } else {
                    Matcher matcher = QUESTION_NAME.matcher(fieldName);

                    if (!matcher.matches()) {
                        return null;
                    }

                    index = Integer.parseInt(matcher.group(1));
                }
            }

            Field field = toField(input, index, other);

            if (field == null || !other && !indexes.add(index)) {
                return null;
            }

            if (other && !field.text()) {
                return null;
            }

            fields.add(field);
        }

        if (!indexes.containsAll(ownAnswerIndexes)) {
            return null;
        }

        return fields;
    }

    private static @Nullable Field toField(Map<String, ?> input, int index, boolean other) {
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
        boolean required = isTrue(input.get("required"));

        if (fieldType == TEXT_FIELD_TYPE || fieldType == TEXTAREA_FIELD_TYPE) {
            return new Field(index, label, required, false, true, other, List.of());
        }

        if (fieldType != RADIO_FIELD_TYPE && fieldType != SELECT_FIELD_TYPE) {
            return null;
        }

        List<String> optionLabels = toOptionLabels(input.get("fieldOptions"));

        if (optionLabels == null) {
            return null;
        }

        boolean multiple = fieldType == SELECT_FIELD_TYPE && isTrue(input.get("multipleChoice"));

        return new Field(index, label, required, multiple, false, false, optionLabels);
    }

    private static @Nullable List<String> toOptionLabels(Object fieldOptions) {
        if (!(fieldOptions instanceof List<?> optionList) || optionList.isEmpty()) {
            return null;
        }

        List<String> labels = new ArrayList<>();
        Set<String> values = new HashSet<>();

        for (Object optionObject : optionList) {
            if (!(optionObject instanceof Map<?, ?> option) || !(option.get(LABEL) instanceof String label) ||
                !(option.get("value") instanceof String value) || label.isBlank() || value.isBlank() ||
                !values.add(value)) {

                return null;
            }

            labels.add(label);
        }

        return labels;
    }

    private static Map<String, Object> actionRow(List<Map<String, Object>> components) {
        Map<String, Object> row = new LinkedHashMap<>();

        row.put(TYPE, 1);
        row.put(COMPONENTS, List.copyOf(components));

        return row;
    }

    private static Map<String, Object> interactionButton(String label, int style, String customId) {
        Map<String, Object> button = new LinkedHashMap<>();

        button.put(TYPE, 2);
        button.put("style", style);
        button.put(LABEL, label);
        button.put(CUSTOM_ID, customId);

        return button;
    }

    private static Map<String, Object> linkButton(String url) {
        Map<String, Object> button = new LinkedHashMap<>();

        button.put(TYPE, 2);
        button.put("style", 5);
        button.put(LABEL, "Answer on a page");
        button.put("url", url);

        return button;
    }

    public record Message(String content, List<Map<String, Object>> rows) {

        public Message {
            rows = List.copyOf(rows);
        }
    }

    private record Field(
        int index, String label, boolean required, boolean multiple, boolean text, boolean other,
        List<String> options) {
    }
}
