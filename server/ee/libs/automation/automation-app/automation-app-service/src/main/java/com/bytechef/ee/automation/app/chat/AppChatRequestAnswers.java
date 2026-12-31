/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.ee.automation.app.chat.AppChatRequestDecision.Answer;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.AnswerWay;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.Option;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.Question;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.QuestionFormInputs;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppChatRequestAnswers {

    private static final String ANSWERS = "answers";
    private static final String APPROVED = "approved";
    private static final int MAX_OTHER_LENGTH = 4000;

    private AppChatRequestAnswers() {
    }

    static Map<String, Object> toData(
        AppConversationRequest appConversationRequest, AppChatRequestDecision appChatRequestDecision) {

        Boolean approved = appChatRequestDecision.approved();
        List<Answer> answers = appChatRequestDecision.answers();

        if (appConversationRequest.getKind() == AppConversationRequestKind.APPROVAL) {
            if (approved == null || answers != null) {
                throw newInvalidException("The request takes 'approved' only");
            }

            return Map.of(APPROVED, approved);
        }

        if (approved != null || answers == null) {
            throw newInvalidException("The request takes 'answers' only");
        }

        AppConversationRequestContent content = appConversationRequest.getContent();

        List<Question> questions = content.questions();

        checkAnswers(questions, answers);

        return content.answerWay() == AnswerWay.FIELDS
            ? toFields(questions, answers) : Map.of(ANSWERS, toTexts(questions, answers));
    }

    private static void checkAnswer(Question question, Answer answer) {
        List<Integer> optionIndexes = answer.optionIndexes();
        List<Option> options = question.options();

        if (optionIndexes.stream()
            .anyMatch(optionIndex -> optionIndex < 0 || optionIndex >= options.size())) {

            throw newInvalidException("An answer names an option that does not exist");
        }

        Set<Integer> uniqueOptionIndexes = new HashSet<>(optionIndexes);

        if (uniqueOptionIndexes.size() < optionIndexes.size()) {
            throw newInvalidException("An answer names an option twice");
        }

        String other = getOther(answer);

        if (other != null && other.length() > MAX_OTHER_LENGTH) {
            throw newInvalidException("An answer is longer than %s characters".formatted(MAX_OTHER_LENGTH));
        }

        int choiceCount = optionIndexes.size() + (other == null ? 0 : 1);

        if (!question.multiple() && choiceCount > 1) {
            throw newInvalidException("A question takes one answer only");
        }
    }

    private static void checkAnswers(List<Question> questions, List<Answer> answers) {
        if (answers.size() != questions.size()) {
            throw newInvalidException("The number of answers is not the number of questions");
        }

        for (int index = 0; index < questions.size(); index++) {
            checkAnswer(questions.get(index), answers.get(index));
        }

        if (answers.stream()
            .allMatch(answer -> isEmpty(answer))) {

            throw newInvalidException("Answer at least one question");
        }
    }

    private static @Nullable String getOther(Answer answer) {
        return StringUtils.trimToNull(answer.other());
    }

    private static boolean isEmpty(Answer answer) {
        List<Integer> optionIndexes = answer.optionIndexes();

        return optionIndexes.isEmpty() && getOther(answer) == null;
    }

    private static ConfigurationException newInvalidException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_CHAT_REQUEST_INVALID);
    }

    private static Map<String, Object> toFields(List<Question> questions, List<Answer> answers) {
        Map<String, Object> fields = new HashMap<>();

        for (int index = 0; index < questions.size(); index++) {
            Question question = questions.get(index);
            Answer answer = answers.get(index);

            List<String> optionValues = answer.optionIndexes()
                .stream()
                .map(QuestionFormInputs::optionValue)
                .toList();

            if (!optionValues.isEmpty()) {
                fields.put(
                    QuestionFormInputs.questionFieldName(index),
                    question.multiple() ? optionValues : optionValues.getFirst());
            }

            String other = getOther(answer);

            if (other != null) {
                fields.put(QuestionFormInputs.otherFieldName(index), other);
            }
        }

        return fields;
    }

    private static Map<String, String> toTexts(List<Question> questions, List<Answer> answers) {
        Map<String, Integer> occurrences = new HashMap<>();
        Map<String, String> texts = new LinkedHashMap<>();

        for (int index = 0; index < questions.size(); index++) {
            Question question = questions.get(index);
            Answer answer = answers.get(index);

            int occurrence = occurrences.merge(question.text(), 1, Integer::sum);

            if (isEmpty(answer)) {
                continue;
            }

            List<Option> options = question.options();
            List<String> choices = new ArrayList<>();

            for (int optionIndex : answer.optionIndexes()) {
                Option option = options.get(optionIndex);

                choices.add(option.label());
            }

            String other = getOther(answer);

            if (other != null) {
                choices.add(other);
            }

            texts.put(
                occurrence == 1 ? question.text() : "%s (%s)".formatted(question.text(), occurrence),
                String.join(", ", choices));
        }

        return texts;
    }
}
