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

package com.bytechef.component.microsoft.teams.bot.util;

import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TEXT;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TYPE;

import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotCards {

    static final int MAX_CARD_LENGTH = 38_000;

    private static final String ACTIONS = "actions";
    private static final String ACTION_SET = "ActionSet";
    private static final String ANSWER = "answer";
    private static final String BODY = "body";
    private static final String BYTECHEF = "bytechef";
    private static final int DATE_FIELD_TYPE = 2;
    private static final String FIELD_DESCRIPTION = "fieldDescription";
    private static final String FIELD_LABEL = "fieldLabel";
    private static final String FIELD_NAME = "fieldName";
    private static final String FIELD_OPTIONS = "fieldOptions";
    private static final String FIELD_TYPE = "fieldType";
    private static final String LABEL = "label";
    private static final int MAX_DESCRIPTION_LENGTH = 8_000;
    private static final int MAX_EXPANDED_OPTIONS = 10;
    private static final int MAX_QUESTIONS = 4;
    private static final String MAX_SELECTION = "maxSelection";
    private static final String MIN_SELECTION = "minSelection";
    private static final String MULTIPLE_CHOICE = "multipleChoice";
    private static final int NUMBER_FIELD_TYPE = 9;
    private static final String PLACEHOLDER = "placeholder";
    private static final int RADIO_FIELD_TYPE = 11;
    private static final String REQUIRED = "required";
    private static final String RESUME_ID = "resumeId";
    private static final int SELECT_FIELD_TYPE = 7;
    private static final int TEXTAREA_FIELD_TYPE = 5;
    private static final int TEXT_FIELD_TYPE = 6;
    private static final String TITLE = "title";
    private static final String VALUE = "value";
    private static final String VERSION = "1.5";
    private static final String ZERO_WIDTH_SPACE = "\u200B";

    private static final Pattern BRACE_BEFORE_BRACE = Pattern.compile("\\{(?=\\{)");
    private static final Pattern CONTROL_CHARACTER = Pattern.compile("[\\p{Cc}&&[^\\n\\t]]");
    private static final Pattern ENTITY_START = Pattern.compile("&(?=#?\\w+;)");
    private static final Pattern LINE_INDENT = Pattern.compile("(?m)^[ \\t]+");
    private static final Pattern LINE_MARKER = Pattern.compile("(?m)^(?=[-+#=]|\\d+[.)])");
    private static final Pattern MARKDOWN_CHARACTER = Pattern.compile(
        "[\\\\`*\\[\\]<>~]|(?<![A-Za-z0-9])_|_(?![A-Za-z0-9])");
    private static final Pattern QUESTION_NAME = Pattern.compile("question_(\\d{1,9})");
    private static final Pattern QUESTION_OTHER_NAME = Pattern.compile("question_(\\d{1,9})_other");

    private static final Set<String> KNOWN_FIELD_KEYS = Set.of(
        FIELD_DESCRIPTION, FIELD_LABEL, FIELD_NAME, FIELD_OPTIONS, FIELD_TYPE, MULTIPLE_CHOICE, PLACEHOLDER, REQUIRED);
    private static final Set<String> RESERVED_FIELD_NAMES = Set.of(
        "answeredBy", "approved", "approvedBy", BYTECHEF, "msteams", RESUME_ID);

    private MicrosoftTeamsBotCards() {
    }

    public static Map<String, Object> answered(@Nullable String byName) {
        String text = StringUtils.isBlank(byName) ? "Answered" : "Answered by " + escape(byName.trim());

        return toCard(List.of(toTextBlock(text)), List.of(), "Answered");
    }

    public static Map<String, Object> approval(Request request) {
        if (!request.canBeAnsweredInPlace()) {
            return link(request);
        }

        List<Map<String, Object>> elements = toHeading(request, true);

        elements.add(
            toActionSet(
                toExecuteAction("Approve", "approve", request), toExecuteAction("Discard", "discard", request)));

        return toCard(elements, List.of(toOpenUrlAction("Answer on a page", request)), toFallbackText(request));
    }

    public static boolean isLinkOnly(Map<String, Object> card) {
        return !(card.get(BODY) instanceof List<?> elements) ||
            elements.stream()
                .noneMatch(element -> element instanceof Map<?, ?> map && ACTION_SET.equals(map.get(TYPE)));
    }

    public static Map<String, Object> link(Request request) {
        List<Map<String, Object>> elements = toHeading(request, true);

        if (StringUtils.isBlank(request.formUrl())) {
            elements.add(toTextBlock(ApprovalMessageUtils.unavailableLinkText(request.requestKind())));

            addTypedAnswerHint(elements, request);

            return toCard(elements, List.of(), "This card cannot be shown here.");
        }

        addTypedAnswerHint(elements, request);

        return toCard(
            elements, List.of(toOpenUrlAction(ApprovalMessageUtils.formLinkLabel(request.requestKind()), request)),
            toFallbackText(request));
    }

    public static Map<String, Object> question(Request request, List<Map<String, ?>> inputs) {
        boolean form = ApprovalChannelFunction.REQUEST_KIND_FORM.equals(request.requestKind());

        if (!request.isAnswerRequest() || !request.canBeAnsweredInPlace() || !isSupported(inputs, form)) {
            return link(request);
        }

        List<Map<String, Object>> elements = toHeading(request, form);

        for (Map<String, ?> input : inputs) {
            elements.add(toInput(input));

            if (input.get(FIELD_DESCRIPTION) instanceof String fieldDescription && !fieldDescription.isBlank()) {
                elements.add(toTextBlock(escape(fieldDescription.trim())));
            }
        }

        addTypedAnswerHint(elements, request);

        elements.add(toActionSet(toExecuteAction("Send", ANSWER, request)));

        Map<String, Object> card = toCard(
            elements, List.of(toOpenUrlAction(form ? "Open the form" : "Answer on a page", request)),
            toFallbackText(request));

        return getJsonLength(card) > MAX_CARD_LENGTH ? link(request) : card;
    }

    static int getJsonLength(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            int length = 2 + Math.max(0, map.size() - 1);

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                length += getJsonLength(String.valueOf(entry.getKey())) + 1 + getJsonLength(entry.getValue());
            }

            return length;
        }

        if (value instanceof Collection<?> collection) {
            int length = 2 + Math.max(0, collection.size() - 1);

            for (Object item : collection) {
                length += getJsonLength(item);
            }

            return length;
        }

        String text = String.valueOf(value);

        if (!(value instanceof String)) {
            return text.length();
        }

        int length = 2 + text.length();

        for (char character : text.toCharArray()) {
            if (character == '"' || character == '\\' || character == '\n' || character == '\t') {
                length++;
            }
        }

        return length;
    }

    private static void addTypedAnswerHint(List<Map<String, Object>> elements, Request request) {
        if (request.typedAnswerHint() != null) {
            elements.add(toTextBlock(request.typedAnswerHint()));
        }
    }

    private static String escape(String text) {
        String escapedText = toPlainText(text);

        escapedText = MARKDOWN_CHARACTER.matcher(escapedText)
            .replaceAll("\\\\$0");
        escapedText = ENTITY_START.matcher(escapedText)
            .replaceAll("\\\\&");
        escapedText = escapedText.lines()
            .filter(StringUtils::isNotBlank)
            .map(String::stripTrailing)
            .collect(Collectors.joining("\n\n"));
        escapedText = LINE_MARKER.matcher(escapedText)
            .replaceAll(ZERO_WIDTH_SPACE);

        return LINE_INDENT.matcher(escapedText)
            .replaceAll(matchResult -> "\u00A0".repeat(matchResult.end() - matchResult.start()));
    }

    private static int getFieldType(Map<String, ?> input) {
        return input.get(FIELD_TYPE) instanceof Number fieldType ? fieldType.intValue() : 0;
    }

    private static boolean hasUnknownRule(Map<String, ?> input) {
        for (Map.Entry<String, ?> entry : input.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue() == null ? "" : String.valueOf(entry.getValue());

            boolean noLimit = value.isBlank() ||
                (key.equals(MIN_SELECTION) || key.equals(MAX_SELECTION)) && value.equals("0");

            if (!noLimit && !KNOWN_FIELD_KEYS.contains(key)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isChoice(Map<String, ?> input) {
        int fieldType = getFieldType(input);

        return fieldType == RADIO_FIELD_TYPE || fieldType == SELECT_FIELD_TYPE;
    }

    private static boolean isMultipleChoice(Map<String, ?> input) {
        return getFieldType(input) == SELECT_FIELD_TYPE && isTrue(input.get(MULTIPLE_CHOICE));
    }

    private static boolean isSupported(List<Map<String, ?>> inputs, boolean form) {
        Set<String> fieldNames = new HashSet<>();
        Set<String> otherQuestionIndexes = new HashSet<>();
        Set<String> questionIndexes = new HashSet<>();

        for (Map<String, ?> input : inputs) {
            if (!isSupported(input) || !fieldNames.add((String) input.get(FIELD_NAME))) {
                return false;
            }

            if (form) {
                continue;
            }

            String fieldName = (String) input.get(FIELD_NAME);

            Matcher otherMatcher = QUESTION_OTHER_NAME.matcher(fieldName);
            Matcher matcher = QUESTION_NAME.matcher(fieldName);

            if (otherMatcher.matches()) {
                otherQuestionIndexes.add(otherMatcher.group(1));
            } else if (matcher.matches()) {
                questionIndexes.add(matcher.group(1));
            } else {
                return false;
            }
        }

        return !inputs.isEmpty() && questionIndexes.size() <= MAX_QUESTIONS &&
            questionIndexes.containsAll(otherQuestionIndexes);
    }

    private static boolean isSupported(Map<String, ?> input) {
        if (!(input.get(FIELD_NAME) instanceof String fieldName) || fieldName.isBlank() ||
            RESERVED_FIELD_NAMES.contains(fieldName) || hasUnknownRule(input)) {

            return false;
        }

        return switch (getFieldType(input)) {
            case DATE_FIELD_TYPE, NUMBER_FIELD_TYPE, TEXTAREA_FIELD_TYPE, TEXT_FIELD_TYPE -> true;
            case RADIO_FIELD_TYPE, SELECT_FIELD_TYPE -> isSupportedChoice(input);
            default -> false;
        };
    }

    private static boolean isSupportedChoice(Map<String, ?> input) {
        if (!(input.get(FIELD_OPTIONS) instanceof List<?> options) || options.isEmpty()) {
            return false;
        }

        boolean multipleChoice = isMultipleChoice(input);

        Set<String> labels = new HashSet<>();
        Set<String> values = new HashSet<>();

        for (Object optionObject : options) {
            if (!(optionObject instanceof Map<?, ?> option) || !(option.get(LABEL) instanceof String label) ||
                !(option.get(VALUE) instanceof String value) || label.isBlank() || value.isBlank() ||
                !labels.add(label.trim()) || !values.add(value) || multipleChoice && value.contains(",")) {

                return false;
            }
        }

        return true;
    }

    private static boolean isTrue(@Nullable Object value) {
        String text = String.valueOf(value);

        return Boolean.parseBoolean(text.trim());
    }

    @SafeVarargs
    private static Map<String, Object> toActionSet(Map<String, Object>... actions) {
        return Map.of(TYPE, ACTION_SET, ACTIONS, List.of(actions));
    }

    private static Map<String, Object> toCard(
        List<Map<String, Object>> elements, List<Map<String, Object>> actions, String fallbackText) {

        Map<String, Object> card = new LinkedHashMap<>();

        card.put(TYPE, "AdaptiveCard");
        card.put("$schema", "https://adaptivecards.io/schemas/adaptive-card.json");
        card.put("version", VERSION);
        card.put("fallbackText", fallbackText);
        card.put(BODY, elements);

        if (!actions.isEmpty()) {
            card.put(ACTIONS, actions);
        }

        return card;
    }

    private static List<Map<String, Object>> toChoices(List<?> options, boolean compact) {
        List<Map<String, Object>> choices = new ArrayList<>();

        for (Object optionObject : options) {
            Map<?, ?> option = (Map<?, ?>) optionObject;

            String label = StringUtils.normalizeSpace((String) option.get(LABEL));

            choices.add(Map.of(TITLE, compact ? toPlainText(label) : escape(label), VALUE, option.get(VALUE)));
        }

        return choices;
    }

    private static Map<String, Object> toExecuteAction(String title, String kind, Request request) {
        return Map.of(
            TYPE, "Action.Execute", TITLE, title, "verb", BYTECHEF, "fallback", "drop", "data",
            Map.of(BYTECHEF, kind, RESUME_ID, request.resumeId()));
    }

    private static String toFallbackText(Request request) {
        return "This card cannot be shown here. Answer on a page: " + request.formUrl();
    }

    private static List<Map<String, Object>> toHeading(Request request, boolean descriptionShown) {
        List<Map<String, Object>> elements = new ArrayList<>();

        String title = StringUtils.normalizeSpace(StringUtils.defaultString(request.title()));

        if (!title.isEmpty()) {
            Map<String, Object> titleBlock = new LinkedHashMap<>(
                toTextBlock(escape(ApprovalMessageUtils.shortenTitle(title))));

            titleBlock.put("size", "Medium");
            titleBlock.put("weight", "Bolder");

            elements.add(titleBlock);
        }

        String description = StringUtils.trimToEmpty(request.description());

        if (descriptionShown && !description.isEmpty()) {
            elements.add(
                toTextBlock(
                    escape(ApprovalMessageUtils.shortenDescription(description, MAX_DESCRIPTION_LENGTH, null))));

            if (description.length() > MAX_DESCRIPTION_LENGTH && StringUtils.isNotBlank(request.formUrl())) {
                elements.add(toTextBlock("Read all of it on the page before you decide."));
            }
        }

        if (elements.isEmpty()) {
            elements.add(
                toTextBlock(
                    request.isAnswerRequest() ? "You have a new question." : "You have a new approval request."));
        }

        String expiresAt = StringUtils.trimToEmpty(request.expiresAt());

        if (!expiresAt.isEmpty()) {
            elements.add(toTextBlock("Expires: " + escape(expiresAt)));
        }

        return elements;
    }

    private static Map<String, Object> toInput(Map<String, ?> input) {
        Map<String, Object> element = new LinkedHashMap<>();
        String label = input.get(FIELD_LABEL) instanceof String fieldLabel && !fieldLabel.isBlank()
            ? fieldLabel : (String) input.get(FIELD_NAME);

        element.put(TYPE, toInputType(input));
        element.put(ID, input.get(FIELD_NAME));
        element.put(LABEL, toPlainText(label));

        if (isTrue(input.get(REQUIRED))) {
            element.put("isRequired", true);
            element.put("errorMessage", "This field is required.");
        }

        if (isChoice(input)) {
            List<?> options = (List<?>) input.get(FIELD_OPTIONS);
            boolean multipleChoice = isMultipleChoice(input);

            boolean compact = !multipleChoice && options.size() > MAX_EXPANDED_OPTIONS;

            element.put("style", compact ? "compact" : "expanded");
            element.put("isMultiSelect", multipleChoice);
            element.put("wrap", true);
            element.put("choices", toChoices(options, compact));

            if (!compact) {
                return element;
            }
        }

        int fieldType = getFieldType(input);

        if (fieldType == TEXT_FIELD_TYPE || fieldType == TEXTAREA_FIELD_TYPE) {
            element.put("isMultiline", fieldType == TEXTAREA_FIELD_TYPE);
        }

        if (input.get(PLACEHOLDER) instanceof String placeholder && !placeholder.isBlank()) {
            element.put(PLACEHOLDER, toPlainText(placeholder));
        }

        return element;
    }

    private static String toInputType(Map<String, ?> input) {
        return switch (getFieldType(input)) {
            case DATE_FIELD_TYPE -> "Input.Date";
            case NUMBER_FIELD_TYPE -> "Input.Number";
            case RADIO_FIELD_TYPE, SELECT_FIELD_TYPE -> "Input.ChoiceSet";
            default -> "Input.Text";
        };
    }

    private static Map<String, Object> toOpenUrlAction(String title, Request request) {
        return Map.of(TYPE, "Action.OpenUrl", TITLE, title, "url", String.valueOf(request.formUrl()));
    }

    private static String toPlainText(String text) {
        String plainText = text.replace("\r\n", "\n")
            .replace('\r', '\n');

        plainText = CONTROL_CHARACTER.matcher(plainText)
            .replaceAll("");

        return BRACE_BEFORE_BRACE.matcher(plainText)
            .replaceAll("{" + ZERO_WIDTH_SPACE);
    }

    private static Map<String, Object> toTextBlock(String text) {
        return Map.of(TYPE, "TextBlock", TEXT, text, "wrap", true);
    }

    public record Request(
        @Nullable String title, @Nullable String description, @Nullable String expiresAt, @Nullable String requestKind,
        @Nullable String resumeId, @Nullable String formUrl, @Nullable String typedAnswerHint) {

        private boolean canBeAnsweredInPlace() {
            return StringUtils.isNotBlank(resumeId) && StringUtils.isNotBlank(formUrl);
        }

        private boolean isAnswerRequest() {
            return ApprovalChannelFunction.isAnswerRequest(requestKind);
        }
    }
}
