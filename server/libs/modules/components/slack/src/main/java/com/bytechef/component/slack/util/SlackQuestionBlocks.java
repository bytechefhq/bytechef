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

package com.bytechef.component.slack.util;

import static com.bytechef.component.slack.constant.SlackConstants.TEXT;
import static com.bytechef.component.slack.constant.SlackConstants.TYPE;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class SlackQuestionBlocks {

    public static final String ANSWER_BLOCK_ID_PREFIX = "answer:";
    public static final String ANSWER_ACTION_ID = "value";
    public static final String FORM_SUBMIT_ACTION_ID = "form_submit";
    public static final String SUBMIT_ACTION_ID = "question_submit";

    private static final String ELLIPSIS = "...";
    private static final int INPUT_FIELD_TYPE = 6;
    private static final int MAX_BLOCK_COUNT = 50;
    private static final int MAX_BLOCK_ID_LENGTH = 255;
    private static final int MAX_HINT_LENGTH = 2000;
    private static final int MAX_INPUT_LENGTH = 3000;
    private static final int MAX_LABEL_LENGTH = 2000;
    private static final int MAX_OPTION_COUNT = 10;
    private static final int MAX_OPTION_TEXT_LENGTH = 75;
    private static final int MAX_OPTION_VALUE_LENGTH = 150;
    private static final int RADIO_FIELD_TYPE = 11;
    private static final int SELECT_FIELD_TYPE = 7;
    private static final int STATIC_BLOCK_COUNT = 3;
    private static final int TEXTAREA_FIELD_TYPE = 5;

    private static final String DEFAULT_VALUE = "defaultValue";
    private static final String FIELD_DESCRIPTION = "fieldDescription";
    private static final String FIELD_LABEL = "fieldLabel";
    private static final String FIELD_NAME = "fieldName";
    private static final String FIELD_OPTIONS = "fieldOptions";
    private static final String FIELD_TYPE = "fieldType";
    private static final String LABEL = "label";
    private static final String MRKDWN = "mrkdwn";
    private static final String MULTIPLE_CHOICE = "multipleChoice";
    private static final String PLAIN_TEXT = "plain_text";
    private static final String REQUIRED = "required";
    private static final String VALUE = "value";

    private SlackQuestionBlocks() {
    }

    public static List<Map<String, Object>> of(
        List<Map<String, ?>> inputs, String summaryText, String resumeId, String formUrl) {

        return of(inputs, summaryText, resumeId, formUrl, SUBMIT_ACTION_ID);
    }

    public static List<Map<String, Object>> of(
        List<Map<String, ?>> inputs, String summaryText, String resumeId, String formUrl, String submitActionId) {

        return of(inputs, summaryText, resumeId, formUrl, submitActionId, null);
    }

    public static List<Map<String, Object>> of(
        List<Map<String, ?>> inputs, String summaryText, String resumeId, String formUrl, String submitActionId,
        @Nullable String typedAnswerHint) {

        boolean form = FORM_SUBMIT_ACTION_ID.equals(submitActionId);

        List<Map<String, Object>> blocks = new ArrayList<>();

        blocks.add(Map.of(TYPE, "section", TEXT, Map.of(TYPE, MRKDWN, TEXT, summaryText)));

        int staticBlockCount = typedAnswerHint == null ? STATIC_BLOCK_COUNT : STATIC_BLOCK_COUNT + 1;
        Set<String> blockIds = new HashSet<>();

        for (Map<String, ?> input : inputs) {
            if (blocks.size() >= MAX_BLOCK_COUNT - staticBlockCount + 1) {
                break;
            }

            Map<String, Object> block = toInputBlock(input);

            if (block != null && blockIds.add((String) block.get("block_id"))) {
                blocks.add(form ? withHint(block, input) : block);
            }
        }

        if (blockIds.isEmpty()) {
            return List.of();
        }

        blocks.add(
            Map.of(
                TYPE, "actions", "block_id", "actions", "elements",
                List.of(
                    Map.of(
                        TYPE, "button", TEXT, Map.of(TYPE, PLAIN_TEXT, TEXT, "Send answer"), "style", "primary",
                        "action_id", submitActionId, VALUE, resumeId))));

        if (typedAnswerHint != null) {
            blocks.add(
                Map.of(TYPE, "context", "elements", List.of(Map.of(TYPE, PLAIN_TEXT, TEXT, typedAnswerHint))));
        }

        blocks.add(pageLink(formUrl));

        return blocks;
    }

    public static Map<String, Object> pageLink(String formUrl) {
        return Map.of(
            TYPE, "context", "elements",
            List.of(Map.of(TYPE, MRKDWN, TEXT, "<" + escapeUrl(formUrl) + "|Answer on a page instead>")));
    }

    public static boolean supportsAll(List<Map<String, ?>> inputs) {
        if (inputs.isEmpty() || inputs.size() > MAX_BLOCK_COUNT - STATIC_BLOCK_COUNT) {
            return false;
        }

        Set<String> fieldNames = new HashSet<>();

        for (Map<String, ?> input : inputs) {
            if (!isSupported(input) || !fieldNames.add((String) input.get(FIELD_NAME))) {
                return false;
            }
        }

        return true;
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

    private static String escapeUrl(String url) {
        return url.replace("&", "&amp;")
            .replace("<", "%3C")
            .replace(">", "%3E")
            .replace("|", "%7C")
            .replace(" ", "%20");
    }

    private static int getFieldType(Map<String, ?> input) {
        return input.get(FIELD_TYPE) instanceof Number fieldType ? fieldType.intValue() : 0;
    }

    private static boolean hasDefaultValue(Map<String, ?> input) {
        Object defaultValue = input.get(DEFAULT_VALUE);

        if (defaultValue == null) {
            return false;
        }

        String text = String.valueOf(defaultValue);

        return !text.isBlank();
    }

    private static boolean isSupported(Map<String, ?> input) {
        if (toInputBlock(input) == null || hasDefaultValue(input)) {
            return false;
        }

        int fieldType = getFieldType(input);

        if (fieldType != RADIO_FIELD_TYPE && fieldType != SELECT_FIELD_TYPE) {
            return true;
        }

        if (!(input.get(FIELD_OPTIONS) instanceof List<?> optionList) || optionList.size() > MAX_OPTION_COUNT) {
            return false;
        }

        Set<String> optionValues = new HashSet<>();

        for (Object optionObject : optionList) {
            if (!(optionObject instanceof Map<?, ?> option) || !(option.get(LABEL) instanceof String label) ||
                !(option.get(VALUE) instanceof String value) || label.isBlank() ||
                label.length() > MAX_OPTION_TEXT_LENGTH || value.length() > MAX_OPTION_VALUE_LENGTH ||
                value.isBlank() || !optionValues.add(value)) {

                return false;
            }
        }

        return true;
    }

    private static boolean isTrue(@Nullable Object value) {
        if (value == null) {
            return false;
        }

        String text = String.valueOf(value);

        return Boolean.parseBoolean(text.trim());
    }

    private static Map<String, Object> toChoiceElement(String type, Object fieldOptions) {
        if (!(fieldOptions instanceof List<?> optionList)) {
            return null;
        }

        List<Map<String, Object>> options = new ArrayList<>();

        for (Object optionObject : optionList) {
            if (options.size() >= MAX_OPTION_COUNT) {
                break;
            }

            if (optionObject instanceof Map<?, ?> option && option.get(LABEL) instanceof String label &&
                option.get(VALUE) instanceof String value && !label.isBlank() &&
                value.length() <= MAX_OPTION_VALUE_LENGTH) {

                options.add(
                    Map.of(TEXT, Map.of(TYPE, PLAIN_TEXT, TEXT, cut(label, MAX_OPTION_TEXT_LENGTH)), VALUE, value));
            }
        }

        if (options.isEmpty()) {
            return null;
        }

        return Map.of(TYPE, type, "action_id", ANSWER_ACTION_ID, "options", options);
    }

    private static Map<String, Object> toElement(Map<String, ?> input) {
        int fieldType = getFieldType(input);

        if (fieldType == RADIO_FIELD_TYPE) {
            return toChoiceElement("radio_buttons", input.get(FIELD_OPTIONS));
        }

        if (fieldType == SELECT_FIELD_TYPE) {
            return toChoiceElement(
                isTrue(input.get(MULTIPLE_CHOICE)) ? "checkboxes" : "static_select", input.get(FIELD_OPTIONS));
        }

        if (fieldType == INPUT_FIELD_TYPE || fieldType == TEXTAREA_FIELD_TYPE) {
            return Map.of(
                TYPE, "plain_text_input", "action_id", ANSWER_ACTION_ID, "multiline", true, "max_length",
                MAX_INPUT_LENGTH);
        }

        return null;
    }

    private static Map<String, Object> toInputBlock(Map<String, ?> input) {
        if (!(input.get(FIELD_NAME) instanceof String fieldName) ||
            !(input.get(FIELD_LABEL) instanceof String fieldLabel) || fieldLabel.isBlank()) {

            return null;
        }

        String blockId = ANSWER_BLOCK_ID_PREFIX + fieldName;

        if (blockId.length() > MAX_BLOCK_ID_LENGTH) {
            return null;
        }

        Map<String, Object> element = toElement(input);

        if (element == null) {
            return null;
        }

        return Map.of(
            TYPE, "input", "block_id", blockId, LABEL,
            Map.of(TYPE, PLAIN_TEXT, TEXT, cut(fieldLabel, MAX_LABEL_LENGTH)),
            "optional", !isTrue(input.get(REQUIRED)), "element", element);
    }

    private static Map<String, Object> withHint(Map<String, Object> block, Map<String, ?> input) {
        if (!(input.get(FIELD_DESCRIPTION) instanceof String fieldDescription) || fieldDescription.isBlank()) {
            return block;
        }

        Map<String, Object> blockWithHint = new HashMap<>(block);

        blockWithHint.put("hint", Map.of(TYPE, PLAIN_TEXT, TEXT, cut(fieldDescription, MAX_HINT_LENGTH)));

        return blockWithHint;
    }
}
