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

package com.bytechef.platform.ai.tool;

import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_QUESTION;

import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.QuestionFormInputs;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record QuestionSuspension(List<Question> questions) {

    private static final String ANSWERS = "answers";
    private static final String ASKED_QUESTIONS = "askedQuestions";
    private static final String DESCRIPTION = "description";
    private static final String FIELD_LABEL = "fieldLabel";
    private static final String FIELD_NAME = "fieldName";
    private static final String FIELD_OPTIONS = "fieldOptions";
    private static final String FIELD_TYPE = "fieldType";
    private static final String LABEL = "label";
    private static final int MAX_FREE_TEXT_LENGTH = 4000;
    private static final String SHORTENED_SUFFIX = " [answer shortened]";
    private static final String MULTI_SELECT = "multiSelect";
    private static final String MULTIPLE_CHOICE = "multipleChoice";
    private static final String OPTIONS = "options";
    private static final String OTHER_LABEL = "Other";
    private static final String QUESTION = "question";
    private static final String QUESTIONS = "questions";
    private static final String REQUIRED = "required";
    private static final String UNANSWERED = "unanswered";
    private static final String VALUE = "value";

    private static final int INPUT_FIELD_TYPE = 6;
    private static final int RADIO_FIELD_TYPE = 11;
    private static final int SELECT_FIELD_TYPE = 7;

    public QuestionSuspension {
        questions = List.copyOf(Objects.requireNonNull(questions, "questions"));
    }

    public static Optional<QuestionSuspension> from(Map<String, ?> continueParameters) {
        Object marker = continueParameters.get(MetadataConstants.QUESTION_RESUME);

        if (!Boolean.TRUE.equals(marker) && !"true".equals(marker)) {
            return Optional.empty();
        }

        if (!(continueParameters.get(ASKED_QUESTIONS) instanceof Collection<?> questionCollection)) {
            return Optional.empty();
        }

        List<Question> questions = new ArrayList<>();

        for (Object questionObject : questionCollection) {
            Question question = Question.from(questionObject);

            if (question == null) {
                return Optional.empty();
            }

            questions.add(question);
        }

        return Optional.of(new QuestionSuspension(questions));
    }

    public String formTitle() {
        if (questions.size() == 1) {
            return "The AI agent has a question";
        }

        return "The AI agent has " + questions.size() + " questions";
    }

    public String formDescription() {
        List<String> blocks = new ArrayList<>();

        for (int index = 0; index < questions.size(); index++) {
            Question question = questions.get(index);
            StringBuilder sb = new StringBuilder();

            sb.append(index + 1);
            sb.append(". ");
            sb.append(question.question());

            for (Option option : question.options()) {
                sb.append("\n- ");
                sb.append(option.toText());
            }

            blocks.add(sb.toString());
        }

        return String.join("\n\n", blocks);
    }

    public List<Map<String, Object>> toInputs() {
        List<Map<String, Object>> inputs = new ArrayList<>();

        for (int index = 0; index < questions.size(); index++) {
            Question question = questions.get(index);
            List<Map<String, Object>> fieldOptions = new ArrayList<>();

            List<Option> options = question.options();

            for (int optionIndex = 0; optionIndex < options.size(); optionIndex++) {
                Option option = options.get(optionIndex);

                fieldOptions.add(
                    Map.of(LABEL, option.toText(), VALUE, QuestionFormInputs.optionValue(optionIndex)));
            }

            Map<String, Object> input = new HashMap<>();

            input.put(FIELD_NAME, QuestionFormInputs.questionFieldName(index));
            input.put(FIELD_LABEL, question.question());
            input.put(FIELD_TYPE, question.multiSelect() ? SELECT_FIELD_TYPE : RADIO_FIELD_TYPE);
            input.put(REQUIRED, false);
            input.put(FIELD_OPTIONS, fieldOptions);

            if (question.multiSelect()) {
                input.put(MULTIPLE_CHOICE, true);
            }

            inputs.add(input);
            inputs.add(
                Map.of(
                    FIELD_NAME, QuestionFormInputs.otherFieldName(index), FIELD_LABEL, OTHER_LABEL,
                    FIELD_TYPE, INPUT_FIELD_TYPE, REQUIRED, false));
        }

        return inputs;
    }

    public Map<String, Object> toContinueParameters() {
        Map<String, Object> continueParameters = new HashMap<>();
        List<Map<String, Object>> questionMaps = new ArrayList<>();

        for (Question question : questions) {
            questionMaps.add(question.toMap());
        }

        continueParameters.put(MetadataConstants.QUESTION_RESUME, true);
        continueParameters.put(ASKED_QUESTIONS, questionMaps);
        continueParameters.put(
            MetadataConstants.APPROVAL_FORM_PARAMETERS,
            Map.of(
                FORM_TITLE, formTitle(), FORM_DESCRIPTION, formDescription(), INPUTS, toInputs(),
                REQUEST_KIND, REQUEST_KIND_QUESTION));

        return continueParameters;
    }

    public Map<String, Object> toResult(Map<String, ?> data) {
        String reply = toFreeText(data.get(QuestionFormInputs.REPLY));

        Map<String, Object> result = reply == null ? toAnswersResult(data) : toReplyResult(reply);

        if (data.get(QuestionFormInputs.ANSWERED_BY) instanceof String answeredBy) {
            result.put(QuestionFormInputs.ANSWERED_BY, answeredBy);
        }

        return result;
    }

    private Map<String, Object> toReplyResult(String reply) {
        Map<String, Object> result = new LinkedHashMap<>();

        if (questions.size() == 1) {
            Question question = questions.getFirst();

            result.put(ANSWERS, Map.of(question.question(), getMatchingLabel(question, reply)));

            return result;
        }

        List<String> questionTexts = new ArrayList<>();

        for (Question question : questions) {
            questionTexts.add(question.question());
        }

        result.put(QuestionFormInputs.REPLY, reply);
        result.put(QUESTIONS, questionTexts);

        return result;
    }

    private static String getMatchingLabel(Question question, String reply) {
        for (Option option : question.options()) {
            String label = option.label();

            if (reply.equalsIgnoreCase(label.trim())) {
                return label;
            }
        }

        return reply;
    }

    private Map<String, Object> toAnswersResult(Map<String, ?> data) {
        Map<String, String> answers = new LinkedHashMap<>();
        List<String> unanswered = new ArrayList<>();
        Map<String, Integer> occurrences = new HashMap<>();

        for (int index = 0; index < questions.size(); index++) {
            Question question = questions.get(index);
            int occurrence = occurrences.merge(question.question(), 1, Integer::sum);
            String key = occurrence == 1 ? question.question() : question.question() + " (" + occurrence + ")";
            List<String> selectedLabels =
                getSelectedLabels(question, QuestionFormInputs.questionFieldName(index), data);
            String other = toFreeText(data.get(QuestionFormInputs.otherFieldName(index)));

            if (other != null) {
                if (question.multiSelect()) {
                    selectedLabels.add(other);
                } else {
                    selectedLabels = new ArrayList<>(List.of(other));
                }
            }

            if (selectedLabels.isEmpty()) {
                unanswered.add(key);
            } else {
                answers.put(key, String.join(", ", selectedLabels));
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();

        result.put(ANSWERS, answers);

        if (!unanswered.isEmpty()) {
            result.put(UNANSWERED, unanswered);
        }

        return result;
    }

    private static List<String> getSelectedLabels(Question question, String fieldName, Map<String, ?> data) {
        List<String> selectedValues = new ArrayList<>();
        Object value = data.get(fieldName);

        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                selectedValues.add(String.valueOf(item));
            }
        } else if (value instanceof String string && !string.isBlank()) {
            selectedValues.add(string);
        }

        List<String> selectedLabels = new ArrayList<>();

        List<Option> options = question.options();

        for (int optionIndex = 0; optionIndex < options.size(); optionIndex++) {
            if (selectedValues.contains(QuestionFormInputs.optionValue(optionIndex))) {
                Option option = options.get(optionIndex);

                selectedLabels.add(option.label());
            }
        }

        return selectedLabels;
    }

    private static @Nullable String toFreeText(@Nullable Object value) {
        if (!(value instanceof String string) || string.isBlank()) {
            return null;
        }

        String trimmed = string.trim();

        if (trimmed.length() <= MAX_FREE_TEXT_LENGTH) {
            return trimmed;
        }

        int end = MAX_FREE_TEXT_LENGTH;

        if (Character.isHighSurrogate(trimmed.charAt(end - 1))) {
            end--;
        }

        return trimmed.substring(0, end) + SHORTENED_SUFFIX;
    }

    public record Question(String question, List<Option> options, boolean multiSelect) {

        public Question {
            Objects.requireNonNull(question, "question");

            options = List.copyOf(Objects.requireNonNull(options, "options"));
        }

        private static @Nullable Question from(@Nullable Object questionObject) {
            if (!(questionObject instanceof Map<?, ?> questionMap) ||
                !(questionMap.get(QUESTION) instanceof String question) ||
                !(questionMap.get(OPTIONS) instanceof Collection<?> optionCollection)) {

                return null;
            }

            List<Option> options = new ArrayList<>();

            for (Object optionObject : optionCollection) {
                if (!(optionObject instanceof Map<?, ?> optionMap) || !(optionMap.get(LABEL) instanceof String label)) {
                    return null;
                }

                options.add(
                    new Option(label, optionMap.get(DESCRIPTION) instanceof String description ? description : null));
            }

            return new Question(question, options, Boolean.TRUE.equals(questionMap.get(MULTI_SELECT)));
        }

        private Map<String, Object> toMap() {
            List<Map<String, Object>> optionMaps = new ArrayList<>();

            for (Option option : options) {
                optionMaps.add(option.toMap());
            }

            return Map.of(QUESTION, question, OPTIONS, optionMaps, MULTI_SELECT, multiSelect);
        }
    }

    public record Option(String label, @Nullable String description) {

        public Option {
            Objects.requireNonNull(label, "label");
        }

        private String toText() {
            return description == null || description.isBlank() ? label : label + ": " + description;
        }

        private Map<String, Object> toMap() {
            Map<String, Object> optionMap = new HashMap<>();

            optionMap.put(LABEL, label);

            if (description != null) {
                optionMap.put(DESCRIPTION, description);
            }

            return optionMap;
        }
    }
}
