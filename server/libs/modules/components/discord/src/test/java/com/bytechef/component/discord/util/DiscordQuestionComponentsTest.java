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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.discord.util.DiscordQuestionComponents.Message;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DiscordQuestionComponentsTest {

    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final String QUESTION = "QUESTION";
    private static final String FORM = "FORM";

    @Test
    void testOneChoiceIsButtons() {
        Message message = message(
            List.of(choice("question_0", "Which customer?", false, "Acme", "Beta")), "id1", QUESTION);

        List<Map<String, Object>> buttons = components(message, 0);

        assertThat(rows(message)).hasSize(2);
        assertThat(buttons).extracting(button -> button.get("custom_id"))
            .containsExactly("p0.0:id1", "p0.1:id1");
        assertThat(buttons).extracting(button -> button.get("style"))
            .containsExactly(1, 1);
        assertThat(buttons).extracting(button -> button.get("label"))
            .containsExactly("Acme", "Beta");
        assertThat(components(message, 1)).extracting(button -> button.get("url"))
            .containsExactly(FORM_URL);
    }

    @Test
    void testThreeQuestionsAreThreeMenus() {
        Message message = message(
            List.of(
                choice("question_0", "First?", false, "Red", "Blue"), choice("question_1", "Second?", false, "Red"),
                choice("question_2", "Third?", false, "Red")),
            "id1", QUESTION);

        assertThat(rows(message)).hasSize(4);
        assertThat(components(message, 0)).extracting(select -> select.get("custom_id"))
            .containsExactly("m0");
        assertThat(components(message, 1)).extracting(select -> select.get("custom_id"))
            .containsExactly("m1");
        assertThat(components(message, 2)).extracting(select -> select.get("custom_id"))
            .containsExactly("m2");
        assertThat(components(message, 0)
            .getFirst()).containsEntry("min_values", 0)
                .containsEntry("max_values", 1);
        assertThat(components(message, 3)).extracting(button -> button.get("custom_id"))
            .containsExactly("s:id1", null);
        assertThat(message.content()).contains("1. First?")
            .contains("  1) Red")
            .contains("3. Third?");
    }

    @Test
    void testSeveralChoicesMenuAllowsMany() {
        Message message = message(List.of(choice("question_0", "Which ones?", true, "Red", "Blue", "Green")), "id1",
            QUESTION);

        assertThat(components(message, 0)
            .getFirst()).containsEntry("max_values", 3);
        assertThat(components(message, 1)).extracting(button -> button.get("custom_id"))
            .containsExactly("s:id1", null);
    }

    @Test
    void testLongOptionIsCutToOneHundred() {
        String option = "o".repeat(200);

        Message message = message(
            List.of(choice("question_0", "First?", true, option, "Short"), choice("question_1", "Second?", true, "A")),
            "id1", QUESTION);

        List<Map<String, Object>> options = options(components(message, 0)
            .getFirst());

        String label = (String) options.getFirst()
            .get("label");

        assertThat(label).hasSize(DiscordQuestionComponents.MAX_OPTION_LABEL_LENGTH)
            .endsWith("...");
        assertThat(message.content()).contains(option);
    }

    @Test
    void testWriteAnAnswerOnlyWhenThereIsText() {
        Message withoutText = message(
            List.of(choice("question_0", "First?", true, "Red"), choice("question_1", "Second?", true, "A")), "id1",
            QUESTION);
        Message withText = message(
            List.of(
                choice("question_0", "First?", true, "Red"), choice("question_1", "Second?", true, "A"),
                text("question_1_other", "Other")),
            "id1", QUESTION);

        assertThat(components(withoutText, 2)).extracting(button -> button.get("custom_id"))
            .containsExactly("s:id1", null);
        assertThat(components(withText, 2)).extracting(button -> button.get("custom_id"))
            .containsExactly("s:id1", "w:id1", null);
        assertThat(withText.content()).contains("Write an answer");
        assertThat(withoutText.content()).doesNotContain("Write an answer");
    }

    @Test
    void testSixTextFieldsIsALink() {
        List<Map<String, Object>> inputs = new ArrayList<>();

        inputs.add(choice("choice", "Which?", false, "Red", "Blue"));

        for (int index = 0; index < 6; index++) {
            inputs.add(text("field" + index, "Field " + index));
        }

        assertThat(DiscordQuestionComponents.of(toInputs(inputs), "summary", "id1", FORM_URL, FORM, null)).isEmpty();

        inputs.removeLast();

        assertThat(DiscordQuestionComponents.of(toInputs(inputs), "summary", "id1", FORM_URL, FORM, null)).isPresent();
    }

    @Test
    void testDefaultValueIsALink() {
        Map<String, Object> input = new HashMap<>(choice("question_0", "Which?", false, "Red", "Blue"));

        input.put("defaultValue", "Red");

        assertThat(DiscordQuestionComponents.of(toInputs(List.of(input)), "summary", "id1", FORM_URL, QUESTION, null))
            .isEmpty();
    }

    @Test
    void testContentOverTheLimitIsALink() {
        List<Map<String, Object>> inputs = new ArrayList<>();

        for (int index = 0; index < 4; index++) {
            inputs.add(choice("question_" + index, "Question " + index, true, "Option " + "x".repeat(600), "Other"));
        }

        assertThat(DiscordQuestionComponents.of(toInputs(inputs), "summary", "id1", FORM_URL, QUESTION, null))
            .isEmpty();
    }

    @Test
    void testFormUsesItsOwnSend() {
        Message message = message(
            List.of(choice("topic", "Topic?", false, "Red", "Blue"), text("note", "Note")), "id1", FORM);

        assertThat(components(message, 1)).extracting(button -> button.get("custom_id"))
            .containsExactly("f:id1", "w:id1", null);
        assertThat(components(message, 0)
            .getFirst()).containsEntry("custom_id", "m0");
    }

    @Test
    void testMenuUsesTheFieldPositionInAForm() {
        Message message = message(
            List.of(text("note", "Note"), choice("topic", "Topic?", false, "Red", "Blue")), "id1", FORM);

        assertThat(components(message, 0)
            .getFirst()).containsEntry("custom_id", "m1");
    }

    @Test
    void testRequiredFormFieldIsMarked() {
        Map<String, Object> input = new HashMap<>(choice("topic", "Topic?", false, "Red", "Blue"));

        input.put("required", true);

        Message message = message(List.of(input), "id1", FORM);

        assertThat(message.content()).contains("Topic? (required)");
        assertThat(components(message, 0)).extracting(button -> button.get("custom_id"))
            .containsExactly("p0.0:id1", "p0.1:id1");
    }

    @Test
    void testOptionalFormChoiceIsNotOneTap() {
        Message message = message(List.of(choice("topic", "Topic?", false, "Red", "Blue")), "id1", FORM);

        assertThat(components(message, 0)
            .getFirst()).containsEntry("custom_id", "m0");
    }

    @Test
    void testNeitherKindShowsApproveOrDiscard() {
        Message message = message(List.of(choice("question_0", "Which?", false, "Red", "Blue")), "id1", QUESTION);

        assertThat(message.content()).doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testMentionsAreEscaped() {
        Message message = message(
            List.of(choice("question_0", "Ping @everyone?", false, "@here", "Beta")), "id1", QUESTION);

        assertThat(message.content()).doesNotContain("@everyone")
            .doesNotContain("@here");
    }

    @Test
    void testDuplicateValuesAreALink() {
        Map<String, Object> input = choice("question_0", "Which?", false, "Red", "Blue");

        input.put("fieldOptions", List.of(Map.of("label", "Red", "value", "x"), Map.of("label", "Blue", "value", "x")));

        assertThat(DiscordQuestionComponents.of(toInputs(List.of(input)), "summary", "id1", FORM_URL, QUESTION, null))
            .isEmpty();
    }

    @Test
    void testMissingShortIdOrUrlIsALink() {
        List<Map<String, ?>> inputs = toInputs(List.of(choice("question_0", "Which?", false, "Red", "Blue")));

        assertThat(DiscordQuestionComponents.of(inputs, "summary", null, FORM_URL, QUESTION, null)).isEmpty();
        assertThat(DiscordQuestionComponents.of(inputs, "summary", "id1", "", QUESTION, null)).isEmpty();
    }

    @Test
    void testFiveQuestionsIsALink() {
        List<Map<String, Object>> inputs = new ArrayList<>();

        for (int index = 0; index < 5; index++) {
            inputs.add(choice("question_" + index, "Question " + index, false, "Red", "Blue"));
        }

        assertThat(DiscordQuestionComponents.of(toInputs(inputs), "summary", "id1", FORM_URL, QUESTION, null))
            .isEmpty();
    }

    @Test
    void testTwentyOneOptionsUseAMenu() {
        String[] options = new String[21];

        for (int index = 0; index < options.length; index++) {
            options[index] = "Option " + index;
        }

        Message message = message(List.of(choice("question_0", "Which?", false, options)), "id1", QUESTION);

        assertThat(components(message, 0)
            .getFirst()).containsEntry("custom_id", "m0");
    }

    @Test
    void testOnlyTextFieldsIsALink() {
        assertThat(
            DiscordQuestionComponents.of(
                toInputs(List.of(text("question_0", "Reason"))), "summary", "id1", FORM_URL, QUESTION, null)).isEmpty();
    }

    @Test
    void testTheThreeArgumentFactoryReturnsTheRows() {
        Optional<List<Map<String, Object>>> rows = DiscordQuestionComponents.of(
            toInputs(List.of(choice("question_0", "Which?", false, "Red", "Blue"))), "id1", FORM_URL);

        assertThat(rows).isPresent();
    }

    private static Message message(List<Map<String, Object>> inputs, String shortId, String requestKind) {
        Optional<Message> message =
            DiscordQuestionComponents.of(toInputs(inputs), "summary", shortId, FORM_URL, requestKind, null);

        assertThat(message).isPresent();

        return message.get();
    }

    private static List<Map<String, ?>> toInputs(List<Map<String, Object>> inputs) {
        return new ArrayList<>(inputs);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Message message) {
        return (List<Map<String, Object>>) (List<?>) message.rows();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> components(Message message, int rowIndex) {
        return (List<Map<String, Object>>) rows(message).get(rowIndex)
            .get("components");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> options(Map<String, Object> select) {
        return (List<Map<String, Object>>) select.get("options");
    }

    private static Map<String, Object> choice(
        String fieldName, String label, boolean multiple, String... optionLabels) {

        List<Map<String, String>> options = new ArrayList<>();

        for (String optionLabel : optionLabels) {
            options.add(Map.of("label", optionLabel, "value", optionLabel));
        }

        return new HashMap<>(
            Map.of(
                "fieldName", fieldName, "fieldLabel", label, "fieldType", multiple ? 7 : 11, "fieldOptions", options,
                "multipleChoice", multiple, "required", false));
    }

    private static Map<String, Object> text(String fieldName, String label) {
        return new HashMap<>(Map.of("fieldName", fieldName, "fieldLabel", label, "fieldType", 6));
    }
}
