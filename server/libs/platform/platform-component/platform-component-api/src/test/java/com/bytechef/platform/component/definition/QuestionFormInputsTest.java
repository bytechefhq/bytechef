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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.component.definition.ApprovalFormInputs.Resolution;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class QuestionFormInputsTest {

    private static final List<Map<String, Object>> INPUTS = List.of(
        Map.of(
            "fieldName", "question_0", "fieldLabel", "Which customer?", "fieldType", 11, "required", false,
            "fieldOptions", List.of(
                Map.of("label", "Acme Ltd", "value", "option_0"), Map.of("label", "Acme Inc", "value", "option_1"))),
        Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6, "required", false));

    private static final List<Map<String, Object>> FORM_INPUTS = List.of(
        Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "required", true),
        Map.of(
            "fieldName", "plan", "fieldLabel", "Plan", "fieldType", 11, "required", false, "fieldOptions",
            List.of(Map.of("label", "Basic", "value", "basic"), Map.of("label", "Pro", "value", "pro"))),
        Map.of("fieldName", "amount", "fieldLabel", "Amount", "fieldType", 9, "required", false));

    @Test
    void testNamesAreGeneratedFromTheIndex() {
        assertThat(QuestionFormInputs.questionFieldName(0)).isEqualTo("question_0");
        assertThat(QuestionFormInputs.otherFieldName(0)).isEqualTo("question_0_other");
        assertThat(QuestionFormInputs.optionValue(0)).isEqualTo("option_0");
    }

    @Test
    void testChoicesOfAQuestionAreReadByTheQuestionNumber() {
        List<Map<String, Object>> inputs = List.of(
            Map.of(
                "fieldName", "question_1", "fieldLabel", "Colors", "fieldType", 7, "multipleChoice", true,
                "fieldOptions",
                List.of(Map.of("label", "Red", "value", "option_0"), Map.of("label", "Blue", "value", "option_1"))),
            INPUTS.get(0), INPUTS.get(1));

        assertThat(
            QuestionFormInputs.toAnswers(
                inputs, Map.of(0, List.of(1), 1, List.of(1, 0, 1), 7, List.of(0), 2, List.of(0)), false))
                    .isEqualTo(Map.of("question_0", "option_1", "question_1", List.of("option_1", "option_0")));
    }

    @Test
    void testChoicesOfAFormAreReadByThePositionOfTheField() {
        assertThat(QuestionFormInputs.toAnswers(FORM_INPUTS, Map.of(0, List.of(0), 1, List.of(1)), true))
            .isEqualTo(Map.of("plan", "pro"));
    }

    @Test
    void testUnknownChoicesAreDropped() {
        assertThat(QuestionFormInputs.toAnswers(FORM_INPUTS, Map.of(1, List.of(2), -1, List.of(0)), true))
            .isEmpty();
        assertThat(QuestionFormInputs.toAnswers(INPUTS, Map.of(0, List.of(-1)), false)).isEmpty();
        assertThat(QuestionFormInputs.toAnswers(null, Map.of(0, List.of(0)), false)).isEmpty();
        assertThat(QuestionFormInputs.toAnswers("unreadable", Map.of(0, List.of(0)), true)).isEmpty();
    }

    @Test
    void testTextOfAQuestionReplacesItsChoice() {
        assertThat(QuestionFormInputs.toAnswers(INPUTS, Map.of(0, List.of(1)), Map.of(0, "Both", 3, "x"), false))
            .isEqualTo(Map.of("question_0_other", "Both"));
    }

    @Test
    void testTextOfAMultipleChoiceQuestionIsAddedToItsChoices() {
        for (Object multipleChoice : List.of(true, "true")) {
            List<Map<String, Object>> inputs = List.of(
                Map.of(
                    "fieldName", "question_0", "fieldLabel", "Colors", "fieldType", 7, "multipleChoice",
                    multipleChoice, "fieldOptions",
                    List.of(
                        Map.of("label", "Red", "value", "option_0"), Map.of("label", "Blue", "value", "option_1"))),
                INPUTS.get(1));

            assertThat(QuestionFormInputs.toAnswers(inputs, Map.of(0, List.of(0, 1)), Map.of(0, "Green"), false))
                .isEqualTo(Map.of("question_0", List.of("option_0", "option_1"), "question_0_other", "Green"));
        }
    }

    @Test
    void testBlankTextKeepsTheChoice() {
        assertThat(QuestionFormInputs.toAnswers(INPUTS, Map.of(0, List.of(1)), Map.of(0, "  "), false))
            .isEqualTo(Map.of("question_0", "option_1"));
    }

    @Test
    void testTextOfAFormGoesOnlyToTextFields() {
        assertThat(
            QuestionFormInputs.toAnswers(
                FORM_INPUTS, Map.of(1, List.of(0)), Map.of(0, "Because", 1, "x", 2, "5", -1, "x", 9, "x"), true))
                    .isEqualTo(Map.of("reason", "Because", "plan", "basic"));
        assertThat(QuestionFormInputs.toAnswers(null, Map.of(), Map.of(0, "x"), true)).isEmpty();
    }

    @Test
    void testCardValuesOfAMultipleChoiceAreSplit() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "colors", "fieldType", 7, "multipleChoice", true),
            Map.of("fieldName", "size", "fieldType", 7), Map.of("fieldName", "note", "fieldType", 6));

        assertThat(
            QuestionFormInputs.splitCardValues(
                inputs, Map.of("colors", "red,,light blue,red", "size", "a,b", "note", "c,d", "other", "e,f"), true))
                    .isEqualTo(
                        Map.of(
                            "colors", List.of("red", "light blue"), "size", "a,b", "note", "c,d", "other", "e,f"));
        assertThat(QuestionFormInputs.splitCardValues(inputs, Map.of("colors", List.of("red")), true))
            .isEqualTo(Map.of("colors", List.of("red")));
        assertThat(QuestionFormInputs.splitCardValues(null, Map.of("colors", "red,blue"), true))
            .isEqualTo(Map.of("colors", "red,blue"));
    }

    @Test
    void testCardTextOfAQuestionReplacesASingleChoiceOnly() {
        List<Map<String, Object>> multipleChoiceInputs = List.of(
            Map.of("fieldName", "question_0", "fieldType", 7, "multipleChoice", true), INPUTS.get(1));

        assertThat(
            QuestionFormInputs.splitCardValues(
                INPUTS, Map.of("question_0", "option_1", "question_0_other", "Both"), false))
                    .isEqualTo(Map.of("question_0_other", "Both"));
        assertThat(
            QuestionFormInputs.splitCardValues(
                INPUTS, Map.of("question_0", "option_1", "question_0_other", " "), false))
                    .isEqualTo(Map.of("question_0", "option_1", "question_0_other", " "));
        assertThat(
            QuestionFormInputs.splitCardValues(
                multipleChoiceInputs, Map.of("question_0", "option_0,option_1", "question_0_other", "Both"), false))
                    .isEqualTo(
                        Map.of("question_0", List.of("option_0", "option_1"), "question_0_other", "Both"));
        assertThat(
            QuestionFormInputs.splitCardValues(
                INPUTS, Map.of("question_0", "option_1", "question_0_other", "Both"), true))
                    .isEqualTo(Map.of("question_0", "option_1", "question_0_other", "Both"));
    }

    @Test
    void testTextFieldsAreLabelledByTheQuestion() {
        assertThat(QuestionFormInputs.getTextFieldLabels(INPUTS, false)).isEqualTo(Map.of(0, "Which customer?"));
        assertThat(QuestionFormInputs.getTextFieldLabels(FORM_INPUTS, true)).isEqualTo(Map.of(0, "Reason"));
        assertThat(QuestionFormInputs.getTextFieldLabels(null, true)).isEmpty();
    }

    @Test
    void testAnswerIsAccepted() {
        Resolution resolution = QuestionFormInputs.resolve(
            INPUTS, Map.of("question_0", "option_1", "answeredBy", "@ana", "approved", true, "question_9", "x"));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data())
            .containsEntry("question_0", "option_1")
            .containsEntry("question_0_other", "")
            .containsEntry("answeredBy", "@ana")
            .doesNotContainKeys("approved", "question_9");
    }

    @Test
    void testNoAnswerIsRefused() {
        Resolution resolution = QuestionFormInputs.resolve(INPUTS, Map.of());

        assertThat(resolution.errors()).containsExactly("Answer at least one question");
    }

    @Test
    void testApprovedAloneIsRefused() {
        Resolution resolution = QuestionFormInputs.resolve(INPUTS, Map.of("approved", true));

        assertThat(resolution.errors()).containsExactly("Answer at least one question");
    }

    @Test
    void testBlankTextIsRefused() {
        Resolution resolution = QuestionFormInputs.resolve(INPUTS, Map.of("question_0_other", "  "));

        assertThat(resolution.errors()).containsExactly("Answer at least one question");
    }

    @Test
    void testValueOutsideTheOptionsIsRefused() {
        Resolution resolution = QuestionFormInputs.resolve(INPUTS, Map.of("question_0", "option_9"));

        assertThat(resolution.isValid()).isFalse();
    }

    @Test
    void testMissingInputsAreRefused() {
        Resolution resolution = QuestionFormInputs.resolve(null, Map.of("question_0", "option_0"));

        assertThat(resolution.isValid()).isFalse();
    }

    @Test
    void testReplyIsKeptWithThePersonOnly() {
        Resolution resolution = QuestionFormInputs.resolveReply(
            INPUTS, " Both ", Map.of("answeredBy", "@ana", "approved", true, "question_0", "option_1"));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data()).isEqualTo(Map.of("reply", " Both ", "answeredBy", "@ana"));
    }

    @Test
    void testBlankReplyIsRefused() {
        Resolution resolution = QuestionFormInputs.resolveReply(INPUTS, " \n ", Map.of("answeredBy", "@ana"));

        assertThat(resolution.errors()).containsExactly("Answer at least one question");
    }

    @Test
    void testReplyWithoutAStoredQuestionIsRefused() {
        for (Object inputs : new Object[] {
            null, "unreadable", List.of(), FORM_INPUTS
        }) {
            Resolution resolution = QuestionFormInputs.resolveReply(inputs, "Both", Map.of());

            assertThat(resolution.errors()).containsExactly("Answer at least one question");
        }
    }

    @Test
    void testSubmittedReplyIsDropped() {
        Resolution resolution = QuestionFormInputs.resolve(INPUTS, Map.of("question_0", "option_1", "reply", "forged"));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data()).doesNotContainKey("reply");

        assertThat(QuestionFormInputs.resolve(INPUTS, Map.of("reply", "forged"))
            .errors()).containsExactly("Answer at least one question");
        assertThat(resolveForm(FORM_INPUTS, Map.of("reason", "ok", "reply", "forged"))
            .data()).doesNotContainKey("reply");
    }

    @Test
    void testFormFieldNamedReplyIsKept() {
        Resolution resolution = resolveForm(
            List.of(Map.of("fieldName", "reply", "fieldLabel", "Reply", "fieldType", 5)), Map.of("reply", "ok"));

        assertThat(resolution.data()).isEqualTo(Map.of("reply", "ok"));
    }

    @Test
    void testFormNeedsItsRequiredFields() {
        Resolution resolution = resolveForm(FORM_INPUTS, Map.of("plan", "pro"));

        assertThat(resolution.errors()).containsExactly("'Reason' is required");
    }

    @Test
    void testFormAllowsEmptyOptionalFields() {
        Resolution resolution = resolveForm(FORM_INPUTS, Map.of("reason", "ok"));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data())
            .containsEntry("reason", "ok")
            .containsEntry("plan", "")
            .containsEntry("amount", null)
            .hasSize(3);
    }

    @Test
    void testFormWithOnlyOptionalFieldsMayBeSentEmpty() {
        Resolution resolution = resolveForm(INPUTS, Map.of());

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data()).containsOnlyKeys("question_0", "question_0_other");
    }

    @Test
    void testFormKeepsOnlyDeclaredFields() {
        Resolution resolution = resolveForm(
            FORM_INPUTS,
            Map.of("reason", "ok", "approved", true, "answered", false, "x", "y", "answeredBy", "@ana"));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data())
            .containsEntry("reason", "ok")
            .containsEntry("answeredBy", "@ana")
            .containsOnlyKeys("reason", "plan", "amount", "answeredBy");
    }

    @Test
    void testFormRefusesAnOptionOutsideTheList() {
        Resolution resolution = resolveForm(
            FORM_INPUTS, Map.of("reason", "ok", "plan", "enterprise"));

        assertThat(resolution.errors()).containsExactly("'Plan' must be one of basic, pro");
    }

    @Test
    void testFormFieldCannotStandForTheDecisionOrThePerson() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "approved", "fieldType", 1, "required", true),
            Map.of("fieldName", "approvedBy", "fieldType", 6, "required", true),
            Map.of("fieldName", "answeredBy", "fieldType", 13, "defaultValue", "@boss"),
            Map.of("fieldName", "reason", "fieldType", 6));

        Resolution resolution = resolveForm(
            inputs, Map.of("reason", "ok", "approved", true, "approvedBy", "@ana"));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data()).containsExactlyEntriesOf(Map.of("reason", "ok"));
    }

    @Test
    void testFormAcceptsAFieldWithoutAName() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldType", 12, "fieldLabel", "Info"),
            Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "required", true));

        Resolution resolution = resolveForm(inputs, Map.of("reason", "ok"));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data()).containsExactlyEntriesOf(Map.of("reason", "ok"));
        assertThat(resolveForm(inputs, Map.of())
            .errors()).containsExactly("'Reason' is required");
    }

    @Test
    void testFormAcceptsAFieldWhoseNameIsNotAString() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", 7, "fieldLabel", "Lucky number", "fieldType", 6, "required", true));

        Resolution resolution = resolveForm(inputs, Map.of("7", "ok"));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data()).containsExactlyEntriesOf(Map.of("7", "ok"));
    }

    @Test
    void testFormKeepsSeveralSelections() {
        List<Map<String, Object>> inputs = List.of(
            Map.of(
                "fieldName", "teams", "fieldLabel", "Teams", "fieldType", 7, "required", true, "multipleChoice", true,
                "fieldOptions", List.of(
                    Map.of("label", "Sales", "value", "sales"), Map.of("label", "Support", "value", "support"))));

        Resolution resolution = resolveForm(inputs, Map.of("teams", List.of("sales", "support")));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data()).containsEntry("teams", List.of("sales", "support"));
        assertThat(resolveForm(inputs, Map.of("teams", List.of("sales", "legal")))
            .errors()).containsExactly("'Teams' must be one of sales, support");
        assertThat(resolveForm(inputs, Map.of("teams", List.of()))
            .errors()).containsExactly("'Teams' is required");
    }

    @Test
    void testFormStoresAnUploadedFile() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "contract", "fieldLabel", "Contract", "fieldType", 4, "required", true));

        Resolution resolution = QuestionFormInputs.resolveForm(
            inputs, Map.of("contract", Map.of("name", "contract.txt", "content", "aGVsbG8=")),
            (name, content) -> name + ":" + new String(content, StandardCharsets.UTF_8));

        assertThat(resolution.isValid()).isTrue();
        assertThat(resolution.data()).containsEntry("contract", "contract.txt:hello");
        assertThat(resolveForm(inputs, Map.of())
            .errors()).containsExactly("'Contract' is required");
    }

    @Test
    void testFormRejectsAReferenceToAStoredFile() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "contract", "fieldLabel", "Contract", "fieldType", 4, "required", true));

        Resolution resolution = resolveForm(
            inputs, Map.of("contract", Map.of("name", "contract.pdf", "url", "file:///contract.pdf")));

        assertThat(resolution.errors()).contains("'Contract' must be a file");
    }

    @Test
    void testApprovedWithoutAnAnswerIsADecision() {
        Map<String, Object> nullAnswer = new HashMap<>();

        nullAnswer.put("approved", true);
        nullAnswer.put("reason", null);

        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, Map.of("approved", true))).isTrue();
        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, Map.of("approved", false, "undeclared", "x"))).isTrue();
        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, Map.of("approved", false, "reason", " "))).isTrue();
        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, Map.of("approved", true, "plan", List.of()))).isTrue();
        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, nullAnswer)).isTrue();
        assertThat(QuestionFormInputs.isDecision(null, Map.of("approved", true, "reason", "ok"))).isTrue();
    }

    @Test
    void testEmptyFileIsNotAnAnswer() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldName", "file", "fieldLabel", "File", "fieldType", 4, "required", false));

        assertThat(QuestionFormInputs.isDecision(inputs, Map.of("approved", true, "file", Map.of()))).isTrue();
    }

    @Test
    void testDecisionFieldsAreNotAnAnswer() {
        List<Map<String, Object>> inputs = List.of(
            Map.of("fieldType", 12, "fieldLabel", "Info"), Map.of("fieldName", "approved", "fieldType", 1),
            Map.of("fieldName", "approvedBy", "fieldType", 6), Map.of("fieldName", "answeredBy", "fieldType", 6),
            Map.of("fieldName", "comment", "fieldType", 5));

        assertThat(
            QuestionFormInputs.isDecision(
                inputs, Map.of("approved", false, "approvedBy", "@ana", "answeredBy", "@ana", "comment", "Not now")))
                    .isTrue();
    }

    @Test
    void testAnswerIsNotADecision() {
        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, Map.of())).isFalse();
        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, Map.of("reason", ""))).isFalse();
        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, Map.of("approved", true, "reason", "ok"))).isFalse();
        assertThat(QuestionFormInputs.isDecision(FORM_INPUTS, Map.of("approved", true, "amount", 0))).isFalse();
    }

    @Test
    void testMissingFormIsRefusedAsAMissingQuestionIs() {
        for (Object inputs : new Object[] {
            null, "unreadable", List.of(), List.of("unreadable")
        }) {
            Resolution resolution = resolveForm(inputs, Map.of("reason", "ok"));

            assertThat(resolution.errors()).containsExactly("Answer at least one question");
        }
    }

    private static Resolution resolveForm(@Nullable Object inputs, Map<String, ?> data) {
        return QuestionFormInputs.resolveForm(inputs, data, (name, content) -> {
            throw new AssertionError("No file expected");
        });
    }
}
