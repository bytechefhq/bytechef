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

package com.bytechef.platform.component.definition;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class QuestionFormInputs {

    public static final String ANSWERED = "answered";
    public static final String ANSWERED_BY = "answeredBy";
    public static final String REPLY = "reply";

    private static final String APPROVED = "approved";
    private static final String APPROVED_BY = "approvedBy";
    private static final String COMMENT = "comment";
    private static final String FIELD_LABEL = "fieldLabel";
    private static final String FIELD_NAME = "fieldName";
    private static final String FIELD_OPTIONS = "fieldOptions";
    private static final Set<String> FORM_RESERVED_FIELD_NAMES = Set.of(ANSWERED, ANSWERED_BY, APPROVED, APPROVED_BY);
    private static final String NO_ANSWER = "Answer at least one question";
    private static final Pattern OTHER_FIELD_NAME_PATTERN = Pattern.compile("question_(\\d{1,9})_other");
    private static final String OTHER_SUFFIX = "_other";
    private static final String VALUE = "value";

    private QuestionFormInputs() {
    }

    public static String questionFieldName(int index) {
        return "question_" + index;
    }

    public static String otherFieldName(int index) {
        return questionFieldName(index) + OTHER_SUFFIX;
    }

    public static boolean isFreeTextField(String fieldName) {
        Matcher matcher = OTHER_FIELD_NAME_PATTERN.matcher(fieldName);

        return REPLY.equals(fieldName) || matcher.matches();
    }

    public static String optionValue(int index) {
        return "option_" + index;
    }

    public static ApprovalFormInputs.Resolution resolve(@Nullable Object inputs, Map<String, ?> data) {
        Set<String> fieldNames = getFieldNames(inputs);

        ApprovalFormInputs.Resolution resolution = ApprovalFormInputs.resolve(
            inputs, getDeclaredData(fieldNames, data), true);

        if (!resolution.isValid()) {
            return resolution;
        }

        Map<String, Object> resolvedData = resolution.data();

        for (String fieldName : fieldNames) {
            if (!isBlank(resolvedData.get(fieldName))) {
                return resolution;
            }
        }

        return new ApprovalFormInputs.Resolution(resolvedData, List.of(NO_ANSWER));
    }

    public static ApprovalFormInputs.Resolution resolveReply(
        @Nullable Object inputs, String reply, Map<String, ?> data) {

        Map<String, Object> resolvedData = getDeclaredData(Set.of(), data);
        Set<String> fieldNames = getFieldNames(inputs);

        if (isBlank(reply) || !fieldNames.contains(questionFieldName(0))) {
            return new ApprovalFormInputs.Resolution(resolvedData, List.of(NO_ANSWER));
        }

        resolvedData.put(REPLY, reply);

        return new ApprovalFormInputs.Resolution(resolvedData, List.of());
    }

    public static ApprovalFormInputs.Resolution resolveForm(
        @Nullable Object inputs, Map<String, ?> data, BiFunction<String, byte[], ?> fileStorer) {

        if (!(inputs instanceof Collection<?> inputCollection) || inputCollection.stream()
            .noneMatch(Map.class::isInstance)) {

            return resolve(null, data);
        }

        List<?> formInputs = inputCollection.stream()
            .filter(input -> !isReservedField(input))
            .collect(Collectors.toList());

        return ApprovalFormInputs.resolve(formInputs, getDeclaredData(getFieldNames(formInputs), data), true,
            fileStorer);
    }

    public static boolean isDecision(@Nullable Object inputs, Map<String, ?> data) {
        if (!data.containsKey(APPROVED)) {
            return false;
        }

        for (String fieldName : getFieldNames(inputs)) {
            if (!COMMENT.equals(fieldName) && !FORM_RESERVED_FIELD_NAMES.contains(fieldName) &&
                !isBlank(data.get(fieldName))) {

                return false;
            }
        }

        return true;
    }

    public static Map<String, Object> toAnswers(
        @Nullable Object inputs, Map<Integer, List<Integer>> choices, boolean form) {

        Map<String, Object> answers = new HashMap<>();

        for (Map.Entry<Integer, List<Integer>> entry : choices.entrySet()) {
            Map<?, ?> input = findInput(inputs, entry.getKey(), form);

            if (input == null || !ApprovalFormInputs.isChoice(input)) {
                continue;
            }

            String fieldName = getFieldName(input);
            List<String> values = getOptionValues(input, entry.getValue());

            if (fieldName == null || values.isEmpty()) {
                continue;
            }

            answers.put(fieldName, values.size() == 1 ? values.getFirst() : values);
        }

        return answers;
    }

    public static Map<String, Object> toAnswers(
        @Nullable Object inputs, Map<Integer, List<Integer>> choices, Map<Integer, String> texts, boolean form) {

        Map<String, Object> answers = toAnswers(inputs, choices, form);

        for (Map.Entry<Integer, String> entry : texts.entrySet()) {
            String text = entry.getValue();

            if (isBlank(text)) {
                continue;
            }

            int index = entry.getKey();

            Map<?, ?> input = form ? findInput(inputs, index, true) : findOtherInput(inputs, index);

            String fieldName = getFieldName(input);

            if (input == null || fieldName == null || !ApprovalFormInputs.isText(input) || isReservedField(input)) {
                continue;
            }

            answers.put(fieldName, text);

            Map<?, ?> questionInput = form ? null : findInput(inputs, index, false);

            if (questionInput != null && !ApprovalFormInputs.isMultipleChoice(questionInput)) {
                answers.remove(questionFieldName(index));
            }
        }

        return answers;
    }

    public static Map<String, Object> splitCardValues(
        @Nullable Object inputs, Map<String, ?> cardValues, boolean form) {

        Map<String, Object> values = new HashMap<>(cardValues);

        if (!(inputs instanceof Collection<?> inputCollection)) {
            return values;
        }

        for (Object inputObject : inputCollection) {
            String fieldName = getFieldName(inputObject);

            if (!(inputObject instanceof Map<?, ?> input) || fieldName == null) {
                continue;
            }

            if (ApprovalFormInputs.isMultipleChoice(input)) {
                if (values.get(fieldName) instanceof String value) {
                    values.put(fieldName, splitValue(value));
                }

                continue;
            }

            if (!form && ApprovalFormInputs.isChoice(input) && !isBlank(values.get(fieldName + OTHER_SUFFIX))) {
                values.remove(fieldName);
            }
        }

        return values;
    }

    public static Map<Integer, String> getTextFieldLabels(@Nullable Object inputs, boolean form) {
        Map<Integer, String> textFieldLabels = new LinkedHashMap<>();

        if (!(inputs instanceof List<?> inputList)) {
            return textFieldLabels;
        }

        for (int position = 0; position < inputList.size(); position++) {
            if (!(inputList.get(position) instanceof Map<?, ?> input) || !ApprovalFormInputs.isText(input) ||
                isReservedField(input)) {

                continue;
            }

            String fieldName = getFieldName(input);

            if (fieldName == null) {
                continue;
            }

            if (form) {
                textFieldLabels.put(position, getLabel(input, fieldName));

                continue;
            }

            Matcher matcher = OTHER_FIELD_NAME_PATTERN.matcher(fieldName);

            if (!matcher.matches()) {
                continue;
            }

            int index = Integer.parseInt(matcher.group(1));

            Map<?, ?> questionInput = findInput(inputs, index, false);

            textFieldLabels.put(
                index, questionInput == null ? getLabel(input, fieldName) : getLabel(questionInput, fieldName));
        }

        return textFieldLabels;
    }

    private static @Nullable Map<?, ?> findOtherInput(@Nullable Object inputs, int index) {
        if (!(inputs instanceof List<?> inputList)) {
            return null;
        }

        String fieldName = otherFieldName(index);

        for (Object inputObject : inputList) {
            if (inputObject instanceof Map<?, ?> input && fieldName.equals(getFieldName(input))) {
                return input;
            }
        }

        return null;
    }

    private static String getLabel(Map<?, ?> input, String fieldName) {
        Object fieldLabel = input.get(FIELD_LABEL);

        if (fieldLabel instanceof String label && !label.isBlank()) {
            return label;
        }

        return fieldName;
    }

    private static @Nullable Map<?, ?> findInput(@Nullable Object inputs, int index, boolean form) {
        if (!(inputs instanceof List<?> inputList)) {
            return null;
        }

        if (form) {
            return index >= 0 && index < inputList.size() && inputList.get(index) instanceof Map<?, ?> input
                ? input : null;
        }

        String fieldName = questionFieldName(index);

        for (Object inputObject : inputList) {
            if (inputObject instanceof Map<?, ?> input && fieldName.equals(getFieldName(input))) {
                return input;
            }
        }

        return null;
    }

    private static List<String> getOptionValues(Map<?, ?> input, List<Integer> optionIndexes) {
        if (!(input.get(FIELD_OPTIONS) instanceof List<?> fieldOptions)) {
            return List.of();
        }

        return optionIndexes.stream()
            .distinct()
            .filter(optionIndex -> optionIndex >= 0 && optionIndex < fieldOptions.size())
            .map(fieldOptions::get)
            .filter(fieldOption -> fieldOption instanceof Map<?, ?> option && option.get(VALUE) != null)
            .map(fieldOption -> String.valueOf(((Map<?, ?>) fieldOption).get(VALUE)))
            .toList();
    }

    private static List<String> splitValue(String value) {
        return Arrays.stream(value.split(","))
            .filter(part -> !part.isBlank())
            .distinct()
            .toList();
    }

    private static Map<String, Object> getDeclaredData(Set<String> fieldNames, Map<String, ?> data) {
        Map<String, Object> declaredData = new HashMap<>();

        for (Map.Entry<String, ?> entry : data.entrySet()) {
            if (fieldNames.contains(entry.getKey()) || ANSWERED_BY.equals(entry.getKey())) {
                declaredData.put(entry.getKey(), entry.getValue());
            }
        }

        return declaredData;
    }

    private static @Nullable String getFieldName(@Nullable Object input) {
        if (!(input instanceof Map<?, ?> inputMap)) {
            return null;
        }

        Object fieldName = inputMap.get(FIELD_NAME);

        return fieldName == null ? null : String.valueOf(fieldName);
    }

    private static Set<String> getFieldNames(@Nullable Object inputs) {
        Set<String> fieldNames = new HashSet<>();

        if (inputs instanceof Collection<?> inputCollection) {
            for (Object input : inputCollection) {
                String fieldName = getFieldName(input);

                if (fieldName != null) {
                    fieldNames.add(fieldName);
                }
            }
        }

        return fieldNames;
    }

    private static boolean isReservedField(@Nullable Object input) {
        String fieldName = getFieldName(input);

        return fieldName != null && FORM_RESERVED_FIELD_NAMES.contains(fieldName);
    }

    private static boolean isBlank(@Nullable Object value) {
        if (value instanceof String string) {
            return string.isBlank();
        }

        if (value instanceof Collection<?> collection) {
            return collection.isEmpty();
        }

        if (value instanceof Map<?, ?> map) {
            return map.isEmpty();
        }

        return value == null;
    }
}
