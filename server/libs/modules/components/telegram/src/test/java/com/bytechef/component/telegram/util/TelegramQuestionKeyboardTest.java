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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.definition.approval.QuestionButtonPayload;
import com.bytechef.component.telegram.util.TelegramQuestionKeyboard.Keyboard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class TelegramQuestionKeyboardTest {

    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final String QUESTION = "QUESTION";
    private static final String FORM = "FORM";
    private static final String LONGEST_TOKEN = "t".repeat(62);

    @Test
    void testOneChoiceIsOneTap() {
        Keyboard keyboard = keyboard(
            List.of(choice("question_0", "Which customer?", false, "Acme Ltd: Zagreb", "Beta Ltd: Split")), "id1",
            QUESTION);

        assertThat(keyboard.rows()).hasSize(3);
        assertThat(keyboard.rows()
            .get(0)).containsExactly(Map.of("text", "Acme Ltd: Zagreb", "callback_data", "p0.0:id1"));
        assertThat(keyboard.rows()
            .get(1)).containsExactly(Map.of("text", "Beta Ltd: Split", "callback_data", "p0.1:id1"));
        assertThat(keyboard.text()).contains("Which customer?");
    }

    @Test
    void testLongTokenUsesTicksAndSend() {
        Keyboard keyboard = keyboard(
            List.of(choice("question_0", "Which customer?", false, "Acme", "Beta")), LONGEST_TOKEN, QUESTION);

        assertThat(callbackData(keyboard)).containsExactly("r0.0", "r0.1", "s:" + LONGEST_TOKEN);
        assertThat(texts(keyboard)).contains("Send");
    }

    @Test
    void testSeveralChoicesUseTicks() {
        Keyboard keyboard =
            keyboard(List.of(choice("question_0", "Which ones?", true, "Red", "Blue")), "id1", QUESTION);

        assertThat(callbackData(keyboard)).containsExactly("t0.0", "t0.1", "s:id1");
    }

    @Test
    void testSingleChoiceQuestionsUseTickSingle() {
        Keyboard keyboard = keyboard(
            List.of(choice("question_0", "First?", false, "Red", "Blue"), choice("question_1", "Second?", true, "A")),
            "id1", QUESTION);

        assertThat(callbackData(keyboard)).containsExactly("r0.0", "r0.1", "t1.0", "s:id1");
    }

    @Test
    void testTextStaysUnderTheTelegramLimit() {
        List<Map<String, Object>> inputs = new ArrayList<>();

        for (int index = 0; index < 4; index++) {
            inputs.add(choice("question_" + index, "Question " + index, true, "Option " + "x".repeat(150), "Other"));
        }

        Keyboard keyboard = keyboard(inputs, "id1", QUESTION);

        assertThat(keyboard.text()).hasSizeLessThanOrEqualTo(4096);
    }

    @Test
    void testThreeQuestionsInOneMessage() {
        Keyboard keyboard = keyboard(
            List.of(
                choice("question_0", "First?", false, "Red", "Blue"), choice("question_1", "Second?", false, "Red"),
                choice("question_2", "Third?", false, "Red")),
            "id1", QUESTION);

        assertThat(texts(keyboard)).containsExactly("1.1 Red", "1.2 Blue", "2.1 Red", "3.1 Red", "Send",
            "Answer on a page");
        assertThat(callbackData(keyboard)).containsOnlyOnce("s:id1");
        assertThat(keyboard.text()).contains("1. First?")
            .contains("  1) Red")
            .contains("3. Third?");
    }

    @Test
    void testLongLabelIsCutButTheTextIsFull() {
        String option = "o".repeat(200);

        Keyboard keyboard = keyboard(List.of(choice("question_0", "Which?", false, option, "Short")), "id1", QUESTION);

        Map<String, String> button = keyboard.rows()
            .getFirst()
            .getFirst();

        assertThat(button.get("text")).hasSize(TelegramQuestionKeyboard.MAX_LABEL_LENGTH)
            .endsWith("...");
        assertThat(keyboard.text()).contains(option);
    }

    @Test
    void testOwnAnswerOnlyIsALink() {
        Optional<Keyboard> keyboard = TelegramQuestionKeyboard.of(
            List.of(Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6)), "summary", "id1", FORM_URL,
            FORM, null);

        assertThat(keyboard).isEmpty();
    }

    @Test
    void testCustomHtmlIsALink() {
        Optional<Keyboard> keyboard = TelegramQuestionKeyboard.of(
            List.of(
                choice("choice", "Which?", false, "Red"),
                Map.of("fieldName", "note", "fieldLabel", "Note", "fieldType", 12)),
            "summary", "id1", FORM_URL, FORM, null);

        assertThat(keyboard).isEmpty();
    }

    @Test
    void testOtherTextOfAnAgentQuestionIsLeftToTheLink() {
        Keyboard keyboard = keyboard(
            List.of(
                choice("question_0", "Which?", false, "Red", "Blue"),
                Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6)),
            "id1", QUESTION);

        assertThat(callbackData(keyboard)).containsExactly("p0.0:id1", "p0.1:id1");
    }

    @Test
    void testFiveQuestionsIsALink() {
        List<Map<String, Object>> inputs = new ArrayList<>();

        for (int index = 0; index < 5; index++) {
            inputs.add(choice("question_" + index, "Question?", false, "Red"));
        }

        assertThat(TelegramQuestionKeyboard.of(new ArrayList<>(inputs), "summary", "id1", FORM_URL, QUESTION, null))
            .isEmpty();
    }

    @Test
    void testDefaultValueIsALink() {
        Map<String, Object> input = new HashMap<>(choice("question_0", "Which?", false, "Red"));

        input.put("defaultValue", "Red");

        assertThat(TelegramQuestionKeyboard.of(List.of(input), "summary", "id1", FORM_URL, QUESTION, null)).isEmpty();
    }

    @Test
    void testBlankOrDuplicateOptionValuesAreALink() {
        Map<String, Object> blank = Map.of(
            "fieldName", "question_0", "fieldLabel", "Which?", "fieldType", 11, "fieldOptions",
            List.of(Map.of("label", "Red", "value", " ")));
        Map<String, Object> duplicate = Map.of(
            "fieldName", "question_0", "fieldLabel", "Which?", "fieldType", 11, "fieldOptions",
            List.of(Map.of("label", "Red", "value", "x"), Map.of("label", "Blue", "value", "x")));

        assertThat(TelegramQuestionKeyboard.of(List.of(blank), "summary", "id1", FORM_URL, QUESTION, null)).isEmpty();
        assertThat(TelegramQuestionKeyboard.of(List.of(duplicate), "summary", "id1", FORM_URL, QUESTION, null))
            .isEmpty();
    }

    @Test
    void testTextOverTheLimitIsALink() {
        List<Map<String, Object>> inputs = new ArrayList<>();

        for (int index = 0; index < 4; index++) {
            inputs
                .add(choice("question_" + index, "Question?", true, "o".repeat(500), "p".repeat(500), "q".repeat(500)));
        }

        assertThat(TelegramQuestionKeyboard.of(new ArrayList<>(inputs), "summary", "id1", FORM_URL, QUESTION, null))
            .isEmpty();
    }

    @Test
    void testFormUsesItsOwnSend() {
        List<Map<String, Object>> inputs = List.of(choice("question_0", "Which?", true, "Red"));

        assertThat(callbackData(keyboard(inputs, "id1", FORM))).contains("f:id1");
        assertThat(callbackData(keyboard(inputs, "id1", QUESTION))).doesNotContain("f:id1");
    }

    @Test
    void testFormIndexIsThePositionInInputsAndRequiredIsMarked() {
        Map<String, Object> required = new HashMap<>(choice("second", "Second?", true, "Red"));

        required.put("required", true);

        Keyboard keyboard = keyboard(List.of(choice("first", "First?", true, "Red"), required), "id1", FORM);

        assertThat(callbackData(keyboard)).containsExactly("t0.0", "t1.0", "f:id1");
        assertThat(keyboard.text()).contains("2. Second? (required)")
            .doesNotContain("First? (required)");
    }

    @Test
    void testNoShortIdIsALink() {
        assertThat(
            TelegramQuestionKeyboard.of(
                List.of(choice("question_0", "Which?", false, "Red")), "summary", null, FORM_URL, QUESTION, null))
                    .isEmpty();
    }

    @Test
    void testPageLinkIsAlwaysThere() {
        Keyboard keyboard = keyboard(List.of(choice("question_0", "Which?", true, "Red")), "id1", QUESTION);

        Map<String, String> last = keyboard.rows()
            .getLast()
            .getFirst();

        assertThat(last).containsEntry("text", "Answer on a page")
            .containsEntry("url", FORM_URL);
    }

    @Test
    void testTickMarkIsShared() {
        assertThat(QuestionButtonPayload.TICK_MARK).isEqualTo("✓ ");
    }

    private static final String OWN_ANSWER_HINT = "To write your own answer, use Answer on a page.";

    @Test
    void testOwnAnswerHintIsAddedOnlyWhenAnOtherFieldWasLeftOut() {
        Keyboard withOther = keyboard(
            List.of(
                choice("question_0", "Which?", false, "Red", "Blue"),
                Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6)),
            "id1", QUESTION);
        Keyboard withoutOther =
            keyboard(List.of(choice("question_0", "Which?", false, "Red", "Blue")), "id1", QUESTION);
        Keyboard ticksWithOther = keyboard(
            List.of(
                choice("question_0", "Which?", true, "Red", "Blue"),
                Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6)),
            "id1", QUESTION);

        assertThat(withOther.text()).endsWith(OWN_ANSWER_HINT);
        assertThat(ticksWithOther.text()).endsWith(OWN_ANSWER_HINT);
        assertThat(withoutOther.text()).doesNotContain(OWN_ANSWER_HINT);
    }

    @Test
    void testTheTypedAnswerHintReplacesTheOwnAnswerHint() {
        Map<String, Object> other = Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6);

        for (boolean multiple : List.of(false, true)) {
            Keyboard keyboard = TelegramQuestionKeyboard.of(
                List.of(choice("question_0", "Which?", multiple, "Red", "Blue"), other), "summary", "id1", FORM_URL,
                QUESTION, "Type here.")
                .orElseThrow();

            assertThat(keyboard.text()).endsWith("\nType here.")
                .doesNotContain(OWN_ANSWER_HINT);
        }
    }

    @Test
    void testOwnAnswerHintCountsTowardTheTextLimit() {
        Map<String, Object> other = Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6);

        boolean found = false;

        for (int length = 1500; length < 2100 && !found; length++) {
            Map<String, Object> choice = choice("question_0", "Q?", true, "o".repeat(length), "p".repeat(length));

            Optional<Keyboard> without = TelegramQuestionKeyboard.of(
                new ArrayList<>(List.of(choice)), "summary", "id1", FORM_URL, QUESTION, null);
            Optional<Keyboard> with = TelegramQuestionKeyboard.of(
                new ArrayList<>(List.of(choice, other)), "summary", "id1", FORM_URL, QUESTION, null);

            found = without.isPresent() && with.isEmpty();
        }

        assertThat(found).isTrue();
    }

    @Test
    void testOwnAnswerOnlyQuestionNextToAChoiceQuestionIsALink() {
        Optional<Keyboard> keyboard = TelegramQuestionKeyboard.of(
            List.of(
                choice("question_0", "Which?", false, "Red", "Blue"),
                Map.of("fieldName", "question_1_other", "fieldLabel", "Why?", "fieldType", 6)),
            "summary", "id1", FORM_URL, QUESTION, null);

        assertThat(keyboard).isEmpty();
    }

    @Test
    void testGapsAndOrderKeepThePayloadIndexAndNumberByOrder() {
        Keyboard keyboard = keyboard(
            List.of(
                choice("question_3", "Third?", true, "Red", "Blue"), choice("question_1", "First?", true, "Green")),
            "id1", QUESTION);

        assertThat(texts(keyboard)).containsExactly("1.1 Red", "1.2 Blue", "2.1 Green", "Send", "Answer on a page");
        assertThat(callbackData(keyboard)).containsExactly("t3.0", "t3.1", "t1.0", "s:id1");
        assertThat(keyboard.text()).contains("1. Third?")
            .contains("2. First?");
    }

    @Test
    void testSurrogatePairAtTheCutIsNotSplit() {
        String option = "a".repeat(32) + "\uD83D\uDE00" + "b".repeat(10);

        Keyboard ticks = keyboard(List.of(choice("question_0", "Which?", true, option)), "id1", QUESTION);
        Keyboard oneTap = keyboard(
            List.of(choice("question_0", "Which?", false, "a".repeat(36) + "\uD83D\uDE00" + "b".repeat(10), "x")),
            "id1", QUESTION);

        for (Keyboard keyboard : List.of(ticks, oneTap)) {
            String label = texts(keyboard).getFirst();

            assertThat(label).endsWith("...")
                .hasSizeLessThanOrEqualTo(TelegramQuestionKeyboard.MAX_LABEL_LENGTH);
            assertThat(Character.isHighSurrogate(label.charAt(label.length() - 4))).isFalse();
        }
    }

    @Test
    void testHundredButtonsAreTheMost() {
        String[] ninetyEight = new String[98];
        String[] ninetyNine = new String[99];

        for (int index = 0; index < ninetyNine.length; index++) {
            ninetyNine[index] = "o" + index;

            if (index < ninetyEight.length) {
                ninetyEight[index] = "o" + index;
            }
        }

        Keyboard keyboard = keyboard(List.of(choice("question_0", "Which?", true, ninetyEight)), "id1", QUESTION);

        assertThat(keyboard.rows()).hasSize(100);
        assertThat(
            TelegramQuestionKeyboard.of(
                new ArrayList<>(List.of(choice("question_0", "Which?", true, ninetyNine))), "summary", "id1", FORM_URL,
                QUESTION, null)).isEmpty();
    }

    @Test
    void testPickFitsExactlyAtSixtyFourBytes() {
        List<Map<String, Object>> inputs = List.of(choice("question_0", "Which?", false, "Red", "Blue"));

        assertThat(callbackData(keyboard(inputs, "t".repeat(59), QUESTION)).getFirst()).isEqualTo(
            "p0.0:" + "t".repeat(59));
        assertThat(callbackData(keyboard(inputs, "t".repeat(60), QUESTION)).getFirst()).isEqualTo("r0.0");
    }

    @Test
    void testEqualLabelsUseNumberedTicks() {
        Keyboard keyboard = keyboard(List.of(choice("question_0", "Which?", false, "Red", "Red")), "id1", QUESTION);

        assertThat(texts(keyboard)).containsExactly("1.1 Red", "1.2 Red", "Send", "Answer on a page");
        assertThat(callbackData(keyboard)).containsExactly("r0.0", "r0.1", "s:id1");
    }

    @Test
    void testOptionalFormFieldUsesTicksAndSend() {
        Map<String, Object> optional = choice("question_0", "Which?", false, "Red", "Blue");
        Map<String, Object> required = new HashMap<>(optional);

        required.put("required", true);

        assertThat(callbackData(keyboard(List.of(optional), "id1", FORM))).containsExactly("r0.0", "r0.1", "f:id1");
        assertThat(callbackData(keyboard(List.of(required), "id1", FORM))).containsExactly("p0.0:id1", "p0.1:id1");
    }

    private static Map<String, Object> choice(String fieldName, String label, boolean multiple, String... options) {
        List<Map<String, Object>> fieldOptions = new ArrayList<>();

        for (int index = 0; index < options.length; index++) {
            fieldOptions.add(Map.of("label", options[index], "value", "option_" + index));
        }

        return Map.of(
            "fieldName", fieldName, "fieldLabel", label, "fieldType", multiple ? 7 : 11, "multipleChoice", multiple,
            "fieldOptions", fieldOptions);
    }

    private static Keyboard keyboard(List<Map<String, Object>> inputs, String shortId, String requestKind) {
        List<Map<String, ?>> typedInputs = new ArrayList<>(inputs);

        return TelegramQuestionKeyboard.of(typedInputs, "summary", shortId, FORM_URL, requestKind, null)
            .orElseThrow();
    }

    private static List<String> callbackData(Keyboard keyboard) {
        return keyboard.rows()
            .stream()
            .flatMap(List::stream)
            .map(button -> button.get("callback_data"))
            .filter(Objects::nonNull)
            .toList();
    }

    private static List<String> texts(Keyboard keyboard) {
        return keyboard.rows()
            .stream()
            .flatMap(List::stream)
            .map(button -> button.get("text"))
            .toList();
    }
}
