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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
@SuppressWarnings("unchecked")
class SlackQuestionBlocksTest {

    private static final String FORM_URL = "https://example.com/approval/resume/abc";

    @Test
    void testSingleChoiceBecomesRadioButtons() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "Which one?", 11, false, "Red", "Blue")), "summary", "resume-1", FORM_URL);

        Map<String, Object> block = blocks.get(1);
        Map<String, Object> element = (Map<String, Object>) block.get("element");
        List<Map<String, Object>> options = (List<Map<String, Object>>) element.get("options");

        assertThat(block)
            .containsEntry("type", "input")
            .containsEntry("block_id", "answer:question_0")
            .containsEntry("optional", true);
        assertThat(element)
            .containsEntry("type", "radio_buttons")
            .containsEntry("action_id", "value");
        assertThat(options).hasSize(2);
        assertThat(options.get(0)).containsEntry("value", "option_0");
        assertThat(options.get(1)).containsEntry("value", "option_1");
        assertThat(options.get(1)
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Blue"));
    }

    @Test
    void testMultipleChoiceBecomesCheckboxes() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "Which ones?", 7, true, "Red", "Blue")), "summary", "resume-1", FORM_URL);

        Map<String, Object> element = (Map<String, Object>) blocks.get(1)
            .get("element");

        assertThat(element)
            .containsEntry("type", "checkboxes")
            .containsEntry("action_id", "value");
    }

    @Test
    void testOtherBecomesATextField() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(Map.of("fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6, "required", false)),
            "summary", "resume-1", FORM_URL);

        Map<String, Object> block = blocks.get(1);
        Map<String, Object> element = (Map<String, Object>) block.get("element");

        assertThat(block)
            .containsEntry("block_id", "answer:question_0_other")
            .containsEntry("optional", true);
        assertThat(block.get("label")).isEqualTo(Map.of("type", "plain_text", "text", "Other"));
        assertThat(element)
            .containsEntry("type", "plain_text_input")
            .containsEntry("action_id", "value")
            .containsEntry("max_length", 3000);
    }

    @Test
    void testOneSubmitButtonCarriesTheResumeId() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "Which one?", 11, false, "Red")), "summary", "resume-1", FORM_URL);

        Map<String, Object> section = blocks.getFirst();
        Map<String, Object> actions = blocks.get(2);
        List<Map<String, Object>> elements = (List<Map<String, Object>>) actions.get("elements");

        assertThat(section.get("text")).isEqualTo(Map.of("type", "mrkdwn", "text", "summary"));
        assertThat(actions).containsEntry("type", "actions");
        assertThat(elements).hasSize(1);
        assertThat(elements.getFirst())
            .containsEntry("type", "button")
            .containsEntry("action_id", "question_submit")
            .containsEntry("value", "resume-1")
            .containsEntry("style", "primary");
        assertThat(elements.getFirst()
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Send answer"));
    }

    @Test
    void testPageLinkFollowsTheButton() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "Which one?", 11, false, "Red")), "summary", "resume-1", FORM_URL);

        Map<String, Object> context = blocks.get(3);
        List<Map<String, Object>> elements = (List<Map<String, Object>>) context.get("elements");

        assertThat(blocks).hasSize(4);
        assertThat(context).containsEntry("type", "context");
        assertThat(elements.getFirst()).isEqualTo(
            Map.of("type", "mrkdwn", "text", "<" + FORM_URL + "|Answer on a page instead>"));
    }

    @Test
    void testTypedAnswerHintStandsBetweenTheButtonAndThePageLink() {
        List<Map<String, ?>> inputs = List.of(choice("question_0", "Which one?", 11, false, "Red"));

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            inputs, "summary", "resume-1", FORM_URL, SlackQuestionBlocks.SUBMIT_ACTION_ID, "Type here.");
        List<Map<String, Object>> blocksWithoutHint = SlackQuestionBlocks.of(
            inputs, "summary", "resume-1", FORM_URL, SlackQuestionBlocks.SUBMIT_ACTION_ID, null);

        assertThat(blocks).hasSize(5);
        assertThat(blocks.get(2)).containsEntry("type", "actions");
        assertThat(blocks.get(3)).isEqualTo(
            Map.of("type", "context", "elements", List.of(Map.of("type", "plain_text", "text", "Type here."))));
        assertThat(blocks.get(4)).isEqualTo(SlackQuestionBlocks.pageLink(FORM_URL));
        assertThat(blocksWithoutHint).isEqualTo(SlackQuestionBlocks.of(inputs, "summary", "resume-1", FORM_URL));
    }

    @Test
    void testTypedAnswerHintKeepsTheMessageWithinTheBlockLimit() {
        List<Map<String, ?>> inputs = new ArrayList<>();

        for (int index = 0; index < 60; index++) {
            inputs.add(choice("question_" + index, "Which one?", 11, false, "Red"));
        }

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            inputs, "summary", "resume-1", FORM_URL, SlackQuestionBlocks.SUBMIT_ACTION_ID, "Type here.");

        assertThat(blocks).hasSize(50);
        assertThat(blocks.getLast()).isEqualTo(SlackQuestionBlocks.pageLink(FORM_URL));
    }

    @Test
    void testPageLinkCannotBreakOutOfTheLink() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "Which one?", 11, false, "Red")), "summary", "resume-1",
            "https://example.com/a|b>c<d&e f");

        Map<String, Object> context = blocks.get(3);
        List<Map<String, Object>> elements = (List<Map<String, Object>>) context.get("elements");

        assertThat(elements.getFirst()
            .get("text")).isEqualTo(
                "<https://example.com/a%7Cb%3Ec%3Cd&amp;e%20f|Answer on a page instead>");
    }

    @Test
    void testLongOptionIsCutTo75Characters() {
        String prefix = "x".repeat(80);

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "Which one?", 11, false, prefix + "a", prefix + "b")), "summary", "resume-1",
            FORM_URL);

        Map<String, Object> element = (Map<String, Object>) blocks.get(1)
            .get("element");
        List<Map<String, Object>> options = (List<Map<String, Object>>) element.get("options");
        Map<String, String> firstText = (Map<String, String>) options.get(0)
            .get("text");
        Map<String, String> secondText = (Map<String, String>) options.get(1)
            .get("text");

        assertThat(firstText.get("text")).hasSizeLessThanOrEqualTo(75)
            .endsWith("...");
        assertThat(secondText.get("text")).isEqualTo(firstText.get("text"));
        assertThat(options.get(0)).containsEntry("value", "option_0");
        assertThat(options.get(1)).containsEntry("value", "option_1");
    }

    @Test
    void testCuttingDoesNotSplitASurrogatePair() {
        String emojis = "😀".repeat(40);

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "Which one?", 11, false, emojis)), "summary", "resume-1", FORM_URL);

        Map<String, Object> element = (Map<String, Object>) blocks.get(1)
            .get("element");
        List<Map<String, Object>> options = (List<Map<String, Object>>) element.get("options");
        String text = ((Map<String, String>) options.getFirst()
            .get("text")).get("text");
        String withoutEllipsis = text.substring(0, text.length() - 3);

        assertThat(text).hasSizeLessThanOrEqualTo(75);
        assertThat(Character.isHighSurrogate(withoutEllipsis.charAt(withoutEllipsis.length() - 1))).isFalse();
    }

    @Test
    void testLongQuestionFitsTheLabelLimit() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "q".repeat(5000), 11, false, "Red")), "summary", "resume-1", FORM_URL);

        Map<String, String> label = (Map<String, String>) blocks.get(1)
            .get("label");

        assertThat(label.get("text")).hasSizeLessThanOrEqualTo(2000)
            .endsWith("...");
    }

    @Test
    void testLabelAtTheLimitIsKept() {
        String label = "q".repeat(2000);

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", label, 11, false, "Red")), "summary", "resume-1", FORM_URL);

        assertThat(blocks.get(1)
            .get("label")).isEqualTo(Map.of("type", "plain_text", "text", label));
    }

    @Test
    void testOptionsSlackWouldRejectAreSkipped() {
        Map<String, Object> input = Map.of(
            "fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 11, "fieldOptions",
            List.of(
                "Red", Map.of("label", "No value"), Map.of("value", "option_1"),
                Map.of("label", " ", "value", "option_2"), Map.of("label", "Long", "value", "v".repeat(151)),
                Map.of("label", "Longest", "value", "v".repeat(150)), Map.of("label", "Blue", "value", "option_5")));

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(List.of(input), "summary", "resume-1", FORM_URL);

        Map<String, Object> element = (Map<String, Object>) blocks.get(1)
            .get("element");
        List<Map<String, Object>> options = (List<Map<String, Object>>) element.get("options");

        assertThat(options)
            .extracting(option -> option.get("value"))
            .containsExactly("v".repeat(150), "option_5");
    }

    @Test
    void testTheFirstOfTwoInputsWithTheSameBlockIdIsKept() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(
                choice("question_0", "First?", 11, false, "Red"), choice("question_0", "Second?", 11, false, "Blue")),
            "summary", "resume-1", FORM_URL);

        assertThat(blocks).hasSize(4);
        assertThat(blocks.get(1)
            .get("label")).isEqualTo(Map.of("type", "plain_text", "text", "First?"));
    }

    @Test
    void testInputWithATooLongBlockIdIsSkipped() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(
                choice("f".repeat(249), "Too long?", 11, false, "Red"),
                choice("f".repeat(248), "Longest?", 11, false, "Red")),
            "summary", "resume-1", FORM_URL);

        assertThat(blocks).hasSize(4);
        assertThat(blocks.get(1)).containsEntry("block_id", "answer:" + "f".repeat(248));
    }

    @Test
    void testNoBlocksWithoutAUsableInput() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(
                choice("question_0", "Which one?", 11, false), choice("question_1", " ", 11, false, "Red"),
                choice("question_2", "Which day?", 99, false, "Monday")),
            "summary", "resume-1", FORM_URL);

        assertThat(blocks).isEmpty();
        assertThat(SlackQuestionBlocks.of(List.of(), "summary", "resume-1", FORM_URL)).isEmpty();
    }

    @Test
    void testIdsMatchTheOnesTheInteractivityEndpointReads() {
        assertThat(SlackQuestionBlocks.ANSWER_BLOCK_ID_PREFIX).isEqualTo("answer:");
        assertThat(SlackQuestionBlocks.ANSWER_ACTION_ID).isEqualTo("value");
        assertThat(SlackQuestionBlocks.SUBMIT_ACTION_ID).isEqualTo("question_submit");
    }

    @Test
    void testPlainTextIsNotEscaped() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "A & B <C>?", 11, false, "Fish & chips")), "summary", "resume-1", FORM_URL);

        Map<String, Object> element = (Map<String, Object>) blocks.get(1)
            .get("element");
        List<Map<String, Object>> options = (List<Map<String, Object>>) element.get("options");

        assertThat(blocks.get(1)
            .get("label")).isEqualTo(Map.of("type", "plain_text", "text", "A & B <C>?"));
        assertThat(options.getFirst()
            .get("text")).isEqualTo(Map.of("type", "plain_text", "text", "Fish & chips"));
    }

    @Test
    void testUnknownFieldTypeIsIgnored() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(
                Map.of("fieldName", "date", "fieldLabel", "Date", "fieldType", 99),
                choice("question_0", "Which one?", 11, false, "Red")),
            "summary", "resume-1", FORM_URL);

        assertThat(blocks).hasSize(4);
        assertThat(blocks.get(1)).containsEntry("block_id", "answer:question_0");
    }

    @Test
    void testMoreThanTenOptionsAreCutToTen() {
        String[] labels = new String[12];

        for (int index = 0; index < labels.length; index++) {
            labels[index] = "Option " + index;
        }

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("question_0", "Which one?", 11, false, labels)), "summary", "resume-1", FORM_URL);

        Map<String, Object> element = (Map<String, Object>) blocks.get(1)
            .get("element");

        assertThat((List<Object>) element.get("options")).hasSize(10);
    }

    @Test
    void testNeverMoreThanFiftyBlocks() {
        List<Map<String, ?>> inputs = new ArrayList<>();

        for (int index = 0; index < 60; index++) {
            inputs.add(choice("question_" + index, "Which one?", 11, false, "Red"));
        }

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(inputs, "summary", "resume-1", FORM_URL);

        assertThat(blocks).hasSize(50);
        assertThat(blocks.getLast()).containsEntry("type", "context");
    }

    @Test
    void testRequiredFieldIsNotOptional() {
        Map<String, Object> required = choice("size", "Size?", 11, false, "Small");

        required.put("required", true);

        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(required,
                Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "required", "true")),
            "summary", "resume-1", FORM_URL);

        assertThat(blocks.get(1)).containsEntry("block_id", "answer:size")
            .containsEntry("optional", false);
        assertThat(blocks.get(2)).containsEntry("block_id", "answer:reason")
            .containsEntry("optional", false);
    }

    @Test
    void testSingleSelectBecomesAStaticSelect() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("color", "Color?", 7, false, "Red", "Blue")), "summary", "resume-1", FORM_URL);

        Map<String, Object> element = (Map<String, Object>) blocks.get(1)
            .get("element");

        assertThat(element)
            .containsEntry("type", "static_select")
            .containsEntry("action_id", "value");
        assertThat((List<Object>) element.get("options")).hasSize(2);
    }

    @Test
    void testTextareaBecomesATextField() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 5)), "summary", "resume-1",
            FORM_URL);

        Map<String, Object> element = (Map<String, Object>) blocks.get(1)
            .get("element");

        assertThat(element)
            .containsEntry("type", "plain_text_input")
            .containsEntry("action_id", "value");
    }

    @Test
    void testSupportsTextRadioAndSelectFields() {
        List<Map<String, ?>> inputs = List.of(
            Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 5),
            Map.of("fieldName", "name", "fieldLabel", "Name", "fieldType", 6L),
            choice("size", "Size?", 11, false, "Small", "Large"), choice("color", "Color?", 7, false, "Red"),
            choice("toppings", "Toppings?", 7, true, "Ham", "Olives"));

        assertThat(SlackQuestionBlocks.supportsAll(inputs)).isTrue();
    }

    @Test
    void testDoesNotSupportOtherFieldTypes() {
        for (int fieldType : List.of(1, 2, 3, 4, 8, 9, 10, 12, 13, 99)) {
            List<Map<String, ?>> inputs = List.of(
                Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6),
                Map.of("fieldName", "other", "fieldLabel", "Other", "fieldType", fieldType));

            assertThat(SlackQuestionBlocks.supportsAll(inputs)).as("field type %d", fieldType)
                .isFalse();
        }
    }

    @Test
    void testDoesNotSupportMoreThanTenOptions() {
        String[] labels = new String[11];

        for (int index = 0; index < labels.length; index++) {
            labels[index] = "Option " + index;
        }

        assertThat(SlackQuestionBlocks.supportsAll(List.of(choice("pick", "Pick?", 7, false, labels)))).isFalse();
        assertThat(SlackQuestionBlocks.supportsAll(List.of(choice("pick", "Pick?", 11, false, labels)))).isFalse();
        assertThat(
            SlackQuestionBlocks.supportsAll(
                List.of(choice("pick", "Pick?", 7, false, Arrays.copyOf(labels, 10))))).isTrue();
    }

    @Test
    void testDoesNotSupportFieldsSlackWouldChange() {
        Map<String, Object> unnamed = new HashMap<>(Map.of("fieldLabel", "Reason", "fieldType", 6));
        Map<String, Object> unlabeled = new HashMap<>(Map.of("fieldName", "reason", "fieldType", 6));
        Map<String, Object> longOption = choice("size", "Size?", 11, false, "s".repeat(76));
        Map<String, Object> badOption = choice("size", "Size?", 11, false, "Small");

        badOption.put("fieldOptions", List.of(Map.of("label", "Small", "value", "v".repeat(151))));

        for (Map<String, Object> input : List.of(
            unnamed, unlabeled, longOption, badOption, choice("size", "Size?", 11, false),
            choice("f".repeat(249), "Long?", 6, false))) {

            assertThat(SlackQuestionBlocks.supportsAll(List.of(input))).as("input %s", input)
                .isFalse();
        }

        assertThat(SlackQuestionBlocks.supportsAll(List.of(choice("size", "Size?", 11, false, "s".repeat(75)))))
            .isTrue();
    }

    @Test
    void testDoesNotSupportADefaultValue() {
        Map<String, Object> input = choice("size", "Size?", 11, false, "Small");

        input.put("defaultValue", " ");

        assertThat(SlackQuestionBlocks.supportsAll(List.of(input))).isTrue();

        input.put("defaultValue", "option_0");

        assertThat(SlackQuestionBlocks.supportsAll(List.of(input))).isFalse();
    }

    @Test
    void testDoesNotSupportBlankOrRepeatedOptionValues() {
        for (List<String> values : List.of(List.of(" ", "l"), List.of("s", "s"))) {
            Map<String, Object> input = choice("size", "Size?", 11, false);

            input.put(
                "fieldOptions",
                List.of(
                    Map.of("label", "Small", "value", values.get(0)),
                    Map.of("label", "Large", "value", values.get(1))));

            assertThat(SlackQuestionBlocks.supportsAll(List.of(input))).as("values %s", values)
                .isFalse();
        }
    }

    @Test
    void testFormHasItsOwnSubmitButton() {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(choice("size", "Size?", 11, false, "Small")), "summary", "resume-1", FORM_URL,
            SlackQuestionBlocks.FORM_SUBMIT_ACTION_ID);

        List<Map<String, Object>> elements = (List<Map<String, Object>>) blocks.get(2)
            .get("elements");

        assertThat(elements.getFirst()).containsEntry("action_id", "form_submit")
            .containsEntry("value", "resume-1");
    }

    @Test
    void testFieldDescriptionIsTheHintOfAFormField() {
        Map<String, Object> input = choice("size", "Size?", 11, false, "Small");

        input.put("fieldDescription", "Pick <one> & send");

        assertThat(formBlock(input).get("hint"))
            .isEqualTo(Map.of("type", "plain_text", "text", "Pick <one> & send"));
        assertThat(
            SlackQuestionBlocks.of(List.of(input), "summary", "resume-1", FORM_URL)
                .get(1)).doesNotContainKey("hint");

        input.put("fieldDescription", " ");

        assertThat(formBlock(input)).doesNotContainKey("hint");

        input.put("fieldDescription", "x".repeat(1996) + "\uD83D\uDE00".repeat(10));

        assertThat(formBlock(input).get("hint"))
            .isEqualTo(Map.of("type", "plain_text", "text", "x".repeat(1996) + "..."));
    }

    private static Map<String, Object> formBlock(Map<String, Object> input) {
        List<Map<String, Object>> blocks = SlackQuestionBlocks.of(
            List.of(input), "summary", "resume-1", FORM_URL, SlackQuestionBlocks.FORM_SUBMIT_ACTION_ID);

        return blocks.get(1);
    }

    @Test
    void testDoesNotSupportTwoFieldsWithTheSameName() {
        assertThat(
            SlackQuestionBlocks.supportsAll(
                List.of(choice("size", "Size?", 11, false, "Small"), choice("size", "Again?", 11, false, "Large"))))
                    .isFalse();
    }

    @Test
    void testDoesNotSupportMoreFieldsThanFitInAMessage() {
        List<Map<String, ?>> inputs = new ArrayList<>();

        for (int index = 0; index < 47; index++) {
            inputs.add(choice("question_" + index, "Which one?", 11, false, "Red"));
        }

        assertThat(SlackQuestionBlocks.supportsAll(inputs)).isTrue();

        inputs.add(choice("question_47", "Which one?", 11, false, "Red"));

        assertThat(SlackQuestionBlocks.supportsAll(inputs)).isFalse();
        assertThat(SlackQuestionBlocks.supportsAll(List.of())).isFalse();
    }

    private static Map<String, Object> choice(
        String fieldName, String label, int fieldType, boolean multiple, String... optionLabels) {

        List<Map<String, Object>> options = new ArrayList<>();

        for (int index = 0; index < optionLabels.length; index++) {
            options.add(Map.of("label", optionLabels[index], "value", "option_" + index));
        }

        Map<String, Object> input = new HashMap<>();

        input.put("fieldName", fieldName);
        input.put("fieldLabel", label);
        input.put("fieldType", fieldType);
        input.put("required", false);
        input.put("fieldOptions", options);

        if (multiple) {
            input.put("multipleChoice", true);
        }

        return input;
    }
}
