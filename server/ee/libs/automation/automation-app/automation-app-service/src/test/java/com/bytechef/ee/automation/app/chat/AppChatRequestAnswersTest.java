/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.chat.AppChatRequestDecision.Answer;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.AnswerWay;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.Option;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.Question;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.QuestionFormInputs;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppChatRequestAnswersTest {

    private static final Question CITIES =
        new Question("Cities", "Which cities?", List.of(new Option("Split", null), new Option("Zadar", null)), true);
    private static final Question COLOR =
        new Question(null, "Which color?", List.of(new Option("Red", null), new Option("Blue", null)), false);

    @ParameterizedTest
    @CsvSource({
        "true", "false"
    })
    void testDecisionOfAnApproval(boolean approved) {
        assertThat(toData(approval(), new AppChatRequestDecision(approved, null))).isEqualTo(
            Map.of("approved", approved));
    }

    @Test
    void testAnswersBecomeFields() {
        Map<String, Object> data = toData(
            questions(AnswerWay.FIELDS, COLOR, CITIES, COLOR),
            answers(
                new Answer(List.of(1), null), new Answer(List.of(0, 1), " Rijeka "), new Answer(List.of(), " ")));

        assertThat(data).isEqualTo(
            Map.of(
                QuestionFormInputs.questionFieldName(0), QuestionFormInputs.optionValue(1),
                QuestionFormInputs.questionFieldName(1),
                List.of(QuestionFormInputs.optionValue(0), QuestionFormInputs.optionValue(1)),
                QuestionFormInputs.otherFieldName(1), "Rijeka"));
    }

    @Test
    void testAnswersInTheStreamBecomeTexts() {
        Map<String, Object> data = toData(
            questions(AnswerWay.IN_STREAM, COLOR, CITIES, COLOR),
            answers(
                new Answer(List.of(1), null), new Answer(List.of(0, 1), "Rijeka"), new Answer(List.of(), "Green")));

        assertThat(data).isEqualTo(
            Map.of(
                "answers",
                Map.of(
                    "Which color?", "Blue", "Which cities?", "Split, Zadar, Rijeka", "Which color? (2)", "Green")));
    }

    static Stream<Arguments> wrongDecisions() {
        AppConversationRequest question = questions(AnswerWay.FIELDS, COLOR);
        AppConversationRequest multipleQuestion = questions(AnswerWay.FIELDS, CITIES);

        return Stream.of(
            Arguments.of(approval(), new AppChatRequestDecision(null, null)),
            Arguments.of(approval(), new AppChatRequestDecision(true, List.of())),
            Arguments.of(question, new AppChatRequestDecision(true, null)),
            Arguments.of(question, new AppChatRequestDecision(true, List.of(new Answer(List.of(0), null)))),
            Arguments.of(question, answers()),
            Arguments.of(question, answers(new Answer(List.of(0), null), new Answer(List.of(0), null))),
            Arguments.of(question, answers(new Answer(List.of(), " "))),
            Arguments.of(question, answers(new Answer(List.of(2), null))),
            Arguments.of(question, answers(new Answer(List.of(-1), null))),
            Arguments.of(question, answers(new Answer(List.of(0, 1), null))),
            Arguments.of(question, answers(new Answer(List.of(0), "Green"))),
            Arguments.of(question, answers(new Answer(List.of(), "a".repeat(4001)))),
            Arguments.of(multipleQuestion, answers(new Answer(List.of(0, 0), null))));
    }

    @ParameterizedTest
    @MethodSource("wrongDecisions")
    void testWrongDecisionIsRefused(
        AppConversationRequest appConversationRequest, AppChatRequestDecision appChatRequestDecision) {

        assertThatThrownBy(() -> toData(appConversationRequest, appChatRequestDecision))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_CHAT_REQUEST_INVALID.getErrorKey()));
    }

    private static AppChatRequestDecision answers(Answer... answers) {
        return new AppChatRequestDecision(null, List.of(answers));
    }

    private static AppConversationRequest approval() {
        return new AppConversationRequest(
            71L, AppConversationRequestKind.APPROVAL, AppConversationRequestDecider.PERSON,
            new AppConversationRequestContent("Send it?", null, false, List.of(), null), "f1", null);
    }

    private static AppConversationRequest questions(AnswerWay answerWay, Question... questions) {
        return new AppConversationRequest(
            71L, AppConversationRequestKind.QUESTION, AppConversationRequestDecider.PERSON,
            new AppConversationRequestContent(null, null, false, List.of(questions), answerWay), "f1", null);
    }

    private static Map<String, Object> toData(
        AppConversationRequest appConversationRequest, AppChatRequestDecision appChatRequestDecision) {

        return AppChatRequestAnswers.toData(appConversationRequest, appChatRequestDecision);
    }
}
