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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.ai.tool.QuestionSuspension.Option;
import com.bytechef.platform.ai.tool.QuestionSuspension.Question;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class QuestionSuspensionTest {

    private static final Question CITY = new Question(
        "Which city?", List.of(new Option("Vienna", "Austria"), new Option("Zagreb", null)), false);
    private static final Question DAY = new Question(
        "Which day?", List.of(new Option("Monday", null), new Option("Friday", null)), false);
    private static final Question SINGLE = new Question(
        "Which customer?", List.of(new Option("Acme Ltd", "Zagreb"), new Option("Acme Inc", "Boston")), false);
    private static final Question MULTIPLE = new Question(
        "Which regions?", List.of(new Option("EU", null), new Option("US", null)), true);

    @Test
    void testInputsHaveGeneratedNamesAndValues() {
        assertThat(suspension(SINGLE).toInputs()).containsExactly(
            Map.of(
                "fieldName", "question_0", "fieldLabel", "Which customer?", "fieldType", 11, "required", false,
                "fieldOptions", List.of(
                    Map.of("label", "Acme Ltd: Zagreb", "value", "option_0"),
                    Map.of("label", "Acme Inc: Boston", "value", "option_1"))),
            Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6, "required", false));
    }

    @Test
    void testMultiSelectUsesAMultipleChoiceSelect() {
        List<Map<String, Object>> inputs = suspension(MULTIPLE).toInputs();

        assertThat(inputs.get(0))
            .containsEntry("fieldType", 7)
            .containsEntry("multipleChoice", true);
    }

    @Test
    void testTitleAndDescription() {
        assertThat(suspension(SINGLE).formTitle()).isEqualTo("The AI agent has a question");
        assertThat(suspension(SINGLE, MULTIPLE).formTitle()).isEqualTo("The AI agent has 2 questions");
        assertThat(suspension(SINGLE).formDescription())
            .isEqualTo("1. Which customer?\n- Acme Ltd: Zagreb\n- Acme Inc: Boston");
        assertThat(suspension(SINGLE, MULTIPLE).formDescription())
            .contains("2. Which regions?\n- EU\n- US");
    }

    @Test
    void testSingleAnswer() {
        assertThat(suspension(SINGLE).toResult(Map.of("question_0", "option_1")))
            .isEqualTo(Map.of("answers", Map.of("Which customer?", "Acme Inc")));
    }

    @Test
    void testMultipleAnswersAreJoined() {
        Map<String, Object> result =
            suspension(MULTIPLE).toResult(Map.of("question_0", List.of("option_0", "option_1")));

        assertThat(result).isEqualTo(Map.of("answers", Map.of("Which regions?", "EU, US")));
    }

    @Test
    void testOtherReplacesASingleChoice() {
        Map<String, Object> result = suspension(SINGLE)
            .toResult(Map.of("question_0", "option_0", "question_0_other", "Both"));

        assertThat(result).isEqualTo(Map.of("answers", Map.of("Which customer?", "Both")));
    }

    @Test
    void testOtherIsAddedToAMultipleChoice() {
        Map<String, Object> result = suspension(MULTIPLE)
            .toResult(Map.of("question_0", List.of("option_0"), "question_0_other", "Asia"));

        assertThat(result).isEqualTo(Map.of("answers", Map.of("Which regions?", "EU, Asia")));
    }

    @Test
    void testSkippedQuestionIsUnanswered() {
        Map<String, Object> result = suspension(SINGLE, MULTIPLE).toResult(Map.of("question_0", "option_0"));

        assertThat(result).isEqualTo(
            Map.of("answers", Map.of("Which customer?", "Acme Ltd"), "unanswered", List.of("Which regions?")));
    }

    @Test
    void testDuplicateQuestionTextGetsANumber() {
        Map<String, Object> result = suspension(SINGLE, SINGLE)
            .toResult(Map.of("question_0", "option_0", "question_1", "option_1"));

        assertThat(result).isEqualTo(
            Map.of("answers", Map.of("Which customer?", "Acme Ltd", "Which customer? (2)", "Acme Inc")));
    }

    @Test
    void testOptionsSharingAPrefixStayApart() {
        String prefix = "x".repeat(75);
        Question question =
            new Question("Which?", List.of(new Option(prefix + "a", null), new Option(prefix + "b", null)), false);

        assertThat(suspension(question).toResult(Map.of("question_0", "option_1")))
            .isEqualTo(Map.of("answers", Map.of("Which?", prefix + "b")));
    }

    @Test
    void testBlankOtherIsIgnored() {
        Map<String, Object> result = suspension(SINGLE).toResult(Map.of("question_0_other", "   "));

        assertThat(result).isEqualTo(Map.of("answers", Map.of(), "unanswered", List.of("Which customer?")));
    }

    @Test
    void testFreeTextIsCutAt4000Characters() {
        Map<String, Object> result = suspension(SINGLE).toResult(Map.of("question_0_other", "y".repeat(5000)));

        assertThat(result)
            .isEqualTo(Map.of("answers", Map.of("Which customer?", "y".repeat(4000) + " [answer shortened]")));
    }

    @Test
    void testCuttingFreeTextDoesNotSplitASurrogatePair() {
        String text = "y".repeat(3999);

        Map<String, Object> result = suspension(SINGLE).toResult(Map.of("question_0_other", text + "\uD83D\uDE00tail"));

        assertThat(result)
            .isEqualTo(Map.of("answers", Map.of("Which customer?", text + " [answer shortened]")));
    }

    @Test
    void testOptionThatWasNotOfferedIsUnanswered() {
        for (String value : List.of("option_2", "option_-1", "option_", "Acme Inc")) {
            Map<String, Object> result = suspension(SINGLE).toResult(Map.of("question_0", value));

            assertThat(result).isEqualTo(Map.of("answers", Map.of(), "unanswered", List.of("Which customer?")));
        }
    }

    @Test
    void testOptionThatWasNotOfferedIsLeftOutOfAMultipleChoice() {
        Map<String, Object> result = suspension(MULTIPLE)
            .toResult(Map.of("question_0", List.of("option_1", "option_2", "Asia")));

        assertThat(result).isEqualTo(Map.of("answers", Map.of("Which regions?", "US")));
    }

    @Test
    void testFromIsEmptyForMalformedQuestions() {
        List<Object> malformedQuestions = List.of(
            "Which customer?", List.of("Which customer?"), List.of(Map.of("options", List.of())),
            List.of(Map.of("question", "Which customer?")),
            List.of(Map.of("question", "Which customer?", "options", "Acme")),
            List.of(Map.of("question", "Which customer?", "options", List.of("Acme"))),
            List.of(Map.of("question", "Which customer?", "options", List.of(Map.of("description", "Zagreb")))));

        for (Object malformedQuestion : malformedQuestions) {
            assertThat(
                QuestionSuspension.from(
                    Map.of("__BYTECHEF_QUESTION_RESUME__", true, "askedQuestions", malformedQuestion)))
                        .isEmpty();
        }

        assertThat(QuestionSuspension.from(Map.of("__BYTECHEF_QUESTION_RESUME__", true))).isEmpty();
    }

    @Test
    void testUnknownKeysAreDropped() {
        Map<String, Object> result = suspension(SINGLE)
            .toResult(Map.of("question_0", "option_0", "approved", true, "question_9", "option_0"));

        assertThat(result).isEqualTo(Map.of("answers", Map.of("Which customer?", "Acme Ltd")));
    }

    @Test
    void testAnsweredByIsPassedOn() {
        Map<String, Object> result =
            suspension(SINGLE).toResult(Map.of("question_0", "option_0", "answeredBy", "@ana"));

        assertThat(result).containsEntry("answeredBy", "@ana");
    }

    @Test
    void testReplyEqualToAnOptionSelectsIt() {
        for (String reply : List.of("Vienna", " vienna ", "VIENNA\n")) {
            assertThat(suspension(CITY).toResult(Map.of("reply", reply, "answeredBy", "@ana")))
                .isEqualTo(Map.of("answers", Map.of("Which city?", "Vienna"), "answeredBy", "@ana"));
        }

        assertThat(suspension(MULTIPLE).toResult(Map.of("reply", "us")))
            .isEqualTo(Map.of("answers", Map.of("Which regions?", "US")));
    }

    @Test
    void testReplyThatIsNotAnOptionIsTheOtherText() {
        assertThat(suspension(CITY).toResult(Map.of("reply", " Graz ", "answeredBy", "@ana")))
            .isEqualTo(Map.of("answers", Map.of("Which city?", "Graz"), "answeredBy", "@ana"));
    }

    @Test
    void testReplyToSeveralQuestionsIsPassedOnWithTheQuestions() {
        assertThat(suspension(CITY, DAY).toResult(Map.of("reply", "Vienna, on Monday", "answeredBy", "@ana")))
            .isEqualTo(
                Map.of(
                    "reply", "Vienna, on Monday", "questions", List.of("Which city?", "Which day?"), "answeredBy",
                    "@ana"));
        assertThat(suspension(CITY, DAY).toResult(Map.of("reply", " vienna ")))
            .isEqualTo(Map.of("reply", "vienna", "questions", List.of("Which city?", "Which day?")));
    }

    @Test
    void testReplyIsCutAt4000Characters() {
        String reply = "y".repeat(5000);
        String shortenedReply = "y".repeat(4000) + " [answer shortened]";

        assertThat(suspension(CITY).toResult(Map.of("reply", reply)))
            .isEqualTo(Map.of("answers", Map.of("Which city?", shortenedReply)));
        assertThat(suspension(CITY, DAY).toResult(Map.of("reply", reply))).containsEntry("reply", shortenedReply);
    }

    @Test
    void testContinueParametersRoundTrip() {
        QuestionSuspension suspension = suspension(SINGLE, MULTIPLE);

        Map<String, ?> restored = JsonUtils.readMap(JsonUtils.write(suspension.toContinueParameters()));

        assertThat(QuestionSuspension.from(restored)).contains(suspension);
    }

    @Test
    void testContinueParametersCarryTheMarkerAndNotTheApprovalOne() {
        QuestionSuspension suspension = suspension(SINGLE);
        Map<String, Object> continueParameters = suspension.toContinueParameters();

        assertThat(continueParameters)
            .containsEntry("__BYTECHEF_QUESTION_RESUME__", true)
            .doesNotContainKey("__BYTECHEF_APPROVAL_RESUME__")
            .containsEntry(
                "approvalFormParameters",
                Map.of(
                    "formTitle", suspension.formTitle(), "formDescription", suspension.formDescription(),
                    "inputs", suspension.toInputs(), "requestKind", "QUESTION"));
    }

    @Test
    void testFromIsEmptyWithoutTheMarker() {
        assertThat(QuestionSuspension.from(Map.of("askedQuestions", List.of()))).isEmpty();
        assertThat(QuestionSuspension.from(Map.of())).isEmpty();
    }

    private static QuestionSuspension suspension(Question... questions) {
        return new QuestionSuspension(List.of(questions));
    }
}
