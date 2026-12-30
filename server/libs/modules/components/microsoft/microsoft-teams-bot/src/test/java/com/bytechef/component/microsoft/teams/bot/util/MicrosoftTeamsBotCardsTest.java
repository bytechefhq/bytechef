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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.microsoft.teams.bot.util.MicrosoftTeamsBotCards.Request;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotCardsTest {

    private static final String FORM_URL = "https://bytechef.example/resume/signed-id";
    private static final String ZERO_WIDTH_SPACE = "​";

    @Test
    void testApprovalCardHasApproveAndDiscard() {
        Map<String, Object> card = MicrosoftTeamsBotCards.approval(createRequest(null, "Pay", "Pay the invoice?"));

        List<Map<String, Object>> actions = getActions(card);

        assertEquals(List.of("Approve", "Discard", "Answer on a page"), getTitles(actions));
        assertEquals(createExecuteAction("Approve", "approve"), actions.getFirst());
        assertEquals(createExecuteAction("Discard", "discard"), actions.get(1));
        assertEquals(createOpenUrlAction("Answer on a page"), actions.get(2));
        assertEquals("AdaptiveCard", card.get("type"));
        assertEquals("1.5", card.get("version"));
        assertEquals(List.of("Pay", "Pay the invoice?"), getTexts(card));
        assertTrue(getInputs(card).isEmpty());
        assertFalse(MicrosoftTeamsBotCards.isLinkOnly(card));
    }

    @Test
    void testCardTellsAnOldClientWhereToAnswer() {
        Map<String, Object> card = MicrosoftTeamsBotCards.approval(createRequest(null, "Pay", "Pay the invoice?"));

        assertEquals("This card cannot be shown here. Answer on a page: " + FORM_URL, card.get("fallbackText"));
    }

    @Test
    void testExpiryIsShown() {
        Request request = new Request("Pay", "Pay?", "2027-01-01T00:00:00Z", null, "signed-id", FORM_URL, null);

        assertEquals(
            List.of("Pay", "Pay?", "Expires: 2027-01-01T00:00:00Z"),
            getTexts(MicrosoftTeamsBotCards.approval(request)));
    }

    @Test
    void testQuestionCardHoldsAllQuestions() {
        Map<String, Object> card = MicrosoftTeamsBotCards.question(
            createRequest(ApprovalChannelFunction.REQUEST_KIND_QUESTION, "The AI agent has 3 questions", "1. Size?"),
            createQuestions(3));

        List<Map<String, Object>> inputs = getInputs(card);

        assertEquals(
            List.of(
                "Input.ChoiceSet", "Input.Text", "Input.ChoiceSet", "Input.Text", "Input.ChoiceSet", "Input.Text"),
            getValues(inputs, "type"));
        assertEquals(
            List.of("Question 0?", "Other", "Question 1?", "Other", "Question 2?", "Other"),
            getValues(inputs, "label"));
        assertEquals(
            Map.of(
                "type", "Input.ChoiceSet", "id", "question_0", "label", "Question 0?", "style", "expanded",
                "isMultiSelect", false, "wrap", true, "choices",
                List.of(
                    Map.of("title", "Small", "value", "option_0"), Map.of("title", "Large", "value", "option_1"))),
            inputs.getFirst());
        assertEquals(createExecuteAction("Send", "answer"), getActions(card).getFirst());
        assertEquals(List.of("Send", "Answer on a page"), getTitles(getActions(card)));
        assertEquals(List.of("The AI agent has 3 questions"), getTexts(card));
        assertFalse(MicrosoftTeamsBotCards.isLinkOnly(card));
    }

    @Test
    void testQuestionWithSeveralChoicesIsMultiSelect() {
        List<Map<String, ?>> inputs = createQuestions(1);
        Map<String, Object> question = new HashMap<>(inputs.getFirst());

        question.put("fieldType", 7);
        question.put("multipleChoice", true);

        inputs.set(0, question);

        Map<String, Object> choiceSet = getInputs(
            MicrosoftTeamsBotCards.question(createQuestionRequest(), inputs)).getFirst();

        assertEquals(true, choiceSet.get("isMultiSelect"));
    }

    @Test
    void testFiveQuestionsIsALink() {
        Map<String, Object> fourQuestionsCard = MicrosoftTeamsBotCards.question(
            createQuestionRequest(), createQuestions(4));

        assertEquals(8, getInputs(fourQuestionsCard).size());

        assertLink("Answer", MicrosoftTeamsBotCards.question(createQuestionRequest(), createQuestions(5)));
    }

    @Test
    void testFormCardShowsTextNumberDateAndChoice() {
        Map<String, Object> textField = createField("note", "Note", 6);

        textField.put("required", true);
        textField.put("placeholder", "Write a note");
        textField.put("fieldDescription", "Shown to *everyone*");

        Map<String, Object> card = MicrosoftTeamsBotCards.question(
            createFormRequest(),
            List.of(
                textField, createField("details", "Details", 5), createField("amount", "Amount", 9),
                createField("day", "Day", 2), createChoiceField("color", "Color", 11, "red", "blue")));

        List<Map<String, Object>> inputs = getInputs(card);

        assertEquals(
            List.of("Input.Text", "Input.Text", "Input.Number", "Input.Date", "Input.ChoiceSet"),
            getValues(inputs, "type"));
        assertEquals(
            Map.of(
                "type", "Input.Text", "id", "note", "label", "Note", "isRequired", true, "errorMessage",
                "This field is required.", "isMultiline", false, "placeholder", "Write a note"),
            inputs.getFirst());
        assertEquals(
            Map.of("type", "Input.Text", "id", "details", "label", "Details", "isMultiline", true), inputs.get(1));
        assertEquals(Map.of("type", "Input.Number", "id", "amount", "label", "Amount"), inputs.get(2));
        assertEquals(Map.of("type", "Input.Date", "id", "day", "label", "Day"), inputs.get(3));
        assertEquals(List.of("Form", "Fill it in", "Shown to \\*everyone\\*"), getTexts(card));
        assertEquals(List.of("Send", "Open the form"), getTitles(getActions(card)));
        assertEquals(createExecuteAction("Send", "answer"), getActions(card).getFirst());
    }

    @Test
    void testFormWithAFileIsALink() {
        assertLink(
            "Answer",
            MicrosoftTeamsBotCards.question(
                createFormRequest(), List.of(createField("note", "Note", 6), createField("file", "File", 4))));
    }

    @ParameterizedTest
    @ValueSource(ints = {
        0, 1, 3, 4, 8, 10, 12, 13, 99
    })
    void testFieldTypeTheCardCannotShowIsALink(int fieldType) {
        assertLink(
            "Answer",
            MicrosoftTeamsBotCards.question(createFormRequest(), List.of(createField("field", "Field", fieldType))));
    }

    @Test
    void testFieldWithADefaultValueOrALimitIsALink() {
        Map<String, Object> limits = Map.of(
            "defaultValue", "x", "minSelection", 1, "maxSelection", "2", "maxLength", 10, "pattern", "[a-z]+");

        for (Map.Entry<String, Object> limit : limits.entrySet()) {
            Map<String, Object> field = createChoiceField("color", "Color", 7, "red", "blue");

            field.put("multipleChoice", true);

            assertFalse(
                MicrosoftTeamsBotCards.isLinkOnly(
                    MicrosoftTeamsBotCards.question(createFormRequest(), List.of(field))));

            field.put(limit.getKey(), limit.getValue());

            assertLink("Answer", MicrosoftTeamsBotCards.question(createFormRequest(), List.of(field)));
        }
    }

    @Test
    void testEmptyDefaultValueAndLimitsAreNoLimits() {
        Map<String, Object> field = createChoiceField("color", "Color", 7, "red", "blue");

        field.put("defaultValue", "");
        field.put("minSelection", 0);
        field.put("maxSelection", null);

        assertFalse(
            MicrosoftTeamsBotCards.isLinkOnly(MicrosoftTeamsBotCards.question(createFormRequest(), List.of(field))));
    }

    @Test
    void testBlankOrDuplicateOptionsAreALink() {
        assertFormIsALink(createChoiceField("color", "Color", 11));
        assertFormIsALink(createChoiceField("color", "Color", 11, "red", " "));
        assertFormIsALink(createChoiceField("color", "Color", 11, "red", "red"));

        Map<String, Object> field = createField("color", "Color", 11);

        field.put(
            "fieldOptions",
            List.of(Map.of("label", "Red", "value", "red"), Map.of("label", "Red", "value", "crimson")));

        assertFormIsALink(field);

        field.put("fieldOptions", List.of("red", "blue"));

        assertFormIsALink(field);
    }

    @Test
    void testCommaInAMultipleChoiceValueIsALink() {
        Map<String, Object> field = createChoiceField("city", "City", 7, "Paris, France", "Rome");

        assertFalse(
            MicrosoftTeamsBotCards.isLinkOnly(MicrosoftTeamsBotCards.question(createFormRequest(), List.of(field))));

        field.put("multipleChoice", true);

        assertFormIsALink(field);
    }

    @Test
    void testUnusableFieldNamesAreALink() {
        for (String fieldName : List.of(
            "", "bytechef", "resumeId", "msteams", "approved", "approvedBy", "answeredBy")) {

            assertFormIsALink(createField(fieldName, "Field", 6));
        }

        assertLink(
            "Answer",
            MicrosoftTeamsBotCards.question(
                createFormRequest(), List.of(createField("note", "Note", 6), createField("note", "Again", 6))));
        assertLink("Answer", MicrosoftTeamsBotCards.question(createFormRequest(), List.of()));
    }

    @Test
    void testQuestionWithUnknownFieldNamesIsALink() {
        assertLink(
            "Answer",
            MicrosoftTeamsBotCards.question(
                createQuestionRequest(), List.of(createChoiceField("color", "Color", 11, "red", "blue"))));
        assertLink(
            "Answer",
            MicrosoftTeamsBotCards.question(
                createQuestionRequest(), List.of(createField("question_0_other", "Other", 6))));
    }

    @Test
    void testInputIdsAreTheFieldNames() {
        assertEquals(
            List.of("question_0", "question_0_other"),
            getValues(
                getInputs(MicrosoftTeamsBotCards.question(createQuestionRequest(), createQuestions(1))), "id"));
        assertEquals(
            List.of("delivery note"),
            getValues(
                getInputs(
                    MicrosoftTeamsBotCards.question(
                        createFormRequest(), List.of(createField("delivery note", "Note", 6)))),
                "id"));
    }

    @Test
    void testQuestionIsNeverAnApproval() {
        Map<String, Object> questionCard = MicrosoftTeamsBotCards.question(
            createQuestionRequest(), createQuestions(1));
        Map<String, Object> approvalCard = MicrosoftTeamsBotCards.approval(createRequest(null, "Pay", "Pay?"));

        assertEquals(List.of("answer"), getKinds(questionCard));
        assertEquals(List.of("approve", "discard"), getKinds(approvalCard));
    }

    @Test
    void testMissingResumeIdIsALink() {
        Request approvalRequest = new Request("Pay", "Pay?", null, null, " ", FORM_URL, null);
        Request questionRequest = new Request(
            "Question", "Size?", null, ApprovalChannelFunction.REQUEST_KIND_QUESTION, null, FORM_URL, null);

        assertLink("Open Approval Form", MicrosoftTeamsBotCards.approval(approvalRequest));
        assertLink("Answer", MicrosoftTeamsBotCards.question(questionRequest, createQuestions(1)));
    }

    @Test
    void testMissingPageAddressIsSaid() {
        Request request = new Request("Pay", "Pay?", null, null, "signed-id", null, null);

        Map<String, Object> card = MicrosoftTeamsBotCards.approval(request);

        assertFalse(card.containsKey("actions"));
        assertTrue(MicrosoftTeamsBotCards.isLinkOnly(card));
        assertEquals(
            List.of(
                "Pay", "Pay?", "The approval form link is unavailable because no public URL is configured."),
            getTexts(card));
    }

    @Test
    void testTextIsEscaped() {
        Map<String, Object> card = MicrosoftTeamsBotCards.approval(
            createRequest(null, "`rm` ~~x~~", "**x** [y](z) ![i](u) <at>Ana</at> a_b_ c\\*d &lt;"));

        assertEquals(
            List.of(
                "\\`rm\\` \\~\\~x\\~\\~",
                "\\*\\*x\\*\\* \\[y\\](z) !\\[i\\](u) \\<at\\>Ana\\</at\\> a_b\\_ c\\\\\\*d \\&lt;"),
            getTexts(card));
    }

    @Test
    void testLinesKeepTheirPlaceAndAreNoLists() {
        Map<String, Object> card = MicrosoftTeamsBotCards.approval(
            createRequest(null, "T", "1. one\r\n- two\n\n# three\n  four"));

        assertEquals(
            ZERO_WIDTH_SPACE + "1. one\n\n" + ZERO_WIDTH_SPACE + "- two\n\n" + ZERO_WIDTH_SPACE +
                "# three\n\n  four",
            getTexts(card).get(1));
    }

    @Test
    void testDateFunctionsAndTemplatesStayText() {
        Map<String, Object> card = MicrosoftTeamsBotCards.approval(
            createRequest(null, "{{DATE(2026-01-01T00:00:00Z)}}", "${title}"));

        assertEquals(
            List.of("{" + ZERO_WIDTH_SPACE + "{DATE(2026-01-01T00:00:00Z)}}", "${title}"), getTexts(card));
    }

    @Test
    void testAddressesStayAsWrittenAndMarkdownLinksAreEscaped() {
        Map<String, Object> card = MicrosoftTeamsBotCards.approval(
            createRequest(
                null, "Links", "https://a.example/b_c?d=e www.a.example a_b@c.example mailto:a@b.example\n" +
                    "_x_ [x](https://a.example) ![i](https://a.example/i.png)"));

        assertEquals(
            "https://a.example/b_c?d=e www.a.example a_b@c.example mailto:a@b.example\n\n" +
                "\\_x\\_ \\[x\\](https://a.example) !\\[i\\](https://a.example/i.png)",
            getTexts(card).get(1));
    }

    @Test
    void testButtonsAreInAnActionSetAndThePageLinkIsNot() {
        Map<String, Object> approvalCard = MicrosoftTeamsBotCards.approval(createRequest(null, "Pay", "Pay?"));
        Map<String, Object> questionCard = MicrosoftTeamsBotCards.question(
            createQuestionRequest(), createQuestions(1));

        assertEquals(
            Map.of(
                "type", "ActionSet", "actions",
                List.of(createExecuteAction("Approve", "approve"), createExecuteAction("Discard", "discard"))),
            getBody(approvalCard).getLast());
        assertEquals(
            Map.of("type", "ActionSet", "actions", List.of(createExecuteAction("Send", "answer"))),
            getBody(questionCard).getLast());
        assertEquals(List.of(createOpenUrlAction("Answer on a page")), approvalCard.get("actions"));
        assertEquals(List.of(createOpenUrlAction("Answer on a page")), questionCard.get("actions"));
    }

    @Test
    void testFieldWithoutALabelUsesItsName() {
        Map<String, Object> missingLabelField = createField("note", "Note", 6);

        missingLabelField.remove("fieldLabel");

        assertEquals(
            List.of("note", "amount"),
            getValues(
                getInputs(
                    MicrosoftTeamsBotCards.question(
                        createFormRequest(), List.of(missingLabelField, createField("amount", " ", 9)))),
                "label"));
    }

    @Test
    void testSingleChoiceWithManyOptionsIsCompact() {
        String[] values = IntStream.range(0, 11)
            .mapToObj(index -> "a*" + index)
            .toArray(String[]::new);

        Map<String, Object> tenOptionsField = createChoiceField("ten", "Ten", 11, Arrays.copyOf(values, 10));
        Map<String, Object> field = createChoiceField("eleven", "Eleven", 11, values);
        Map<String, Object> multipleChoiceField = createChoiceField("several", "Several", 7, values);

        field.put("placeholder", "Choose");
        multipleChoiceField.put("multipleChoice", true);

        List<Map<String, Object>> inputs = getInputs(
            MicrosoftTeamsBotCards.question(
                createFormRequest(), List.of(tenOptionsField, field, multipleChoiceField)));

        assertEquals(List.of("expanded", "compact", "expanded"), getValues(inputs, "style"));
        assertEquals(List.of("a\\*0", "a*0", "a\\*0"), inputs.stream()
            .map(input -> (List<?>) input.get("choices"))
            .map(choices -> ((Map<?, ?>) choices.getFirst()).get("title"))
            .toList());
        assertEquals("Choose", inputs.get(1)
            .get("placeholder"));
    }

    @Test
    void testChoiceTitlesAreEscapedAndPlainPlacesAreNot() {
        Map<String, Object> field = createField("color", "**Color** {{DATE(x)}}", 11);

        field.put("fieldOptions", List.of(Map.of("label", "- [red](u)\nnow", "value", "*red*")));

        Map<String, Object> textField = createField("note", "Note", 6);

        textField.put("placeholder", "a_b {{TIME(x)}}");

        List<Map<String, Object>> inputs = getInputs(
            MicrosoftTeamsBotCards.question(createFormRequest(), List.of(field, textField)));

        Map<String, Object> choiceSet = inputs.getFirst();

        assertEquals("**Color** {" + ZERO_WIDTH_SPACE + "{DATE(x)}}", choiceSet.get("label"));
        assertEquals(
            List.of(Map.of("title", ZERO_WIDTH_SPACE + "- \\[red\\](u) now", "value", "*red*")),
            choiceSet.get("choices"));
        assertEquals("a_b {" + ZERO_WIDTH_SPACE + "{TIME(x)}}", inputs.get(1)
            .get("placeholder"));
    }

    @Test
    void testLongDescriptionIsShortenedAndSaysSo() {
        Map<String, Object> card = MicrosoftTeamsBotCards.approval(createRequest(null, "T", "\\".repeat(200_000)));

        List<String> texts = getTexts(card);

        assertTrue(texts.get(1)
            .endsWith("...\n\nThis request is shortened."));
        assertEquals("Read all of it on the page before you decide.", texts.get(2));
        assertTrue(MicrosoftTeamsBotCards.getJsonLength(card) < MicrosoftTeamsBotCards.MAX_CARD_LENGTH);
        assertEquals(List.of("Approve", "Discard", "Answer on a page"), getTitles(getActions(card)));
    }

    @Test
    void testCardThatIsTooLargeIsALink() {
        Map<String, Object> field = createField("color", "Color", 11);
        List<Map<String, String>> options = new ArrayList<>();

        for (int index = 0; index < 1_000; index++) {
            options.add(Map.of("label", "A long name of the option " + index, "value", "option " + index));
        }

        field.put("fieldOptions", options);

        assertFormIsALink(field);
    }

    @Test
    void testJsonLength() {
        assertEquals(2, MicrosoftTeamsBotCards.getJsonLength(Map.of()));
        assertEquals("{\"a\":[\"x\",true,1]}".length(), MicrosoftTeamsBotCards.getJsonLength(
            Map.of("a", List.of("x", true, 1))));
        assertEquals("\"\\\"\\\\\\n\"".length(), MicrosoftTeamsBotCards.getJsonLength("\"\\\n"));
    }

    @Test
    void testAnsweredCardHasNoActions() {
        Map<String, Object> card = MicrosoftTeamsBotCards.answered("Ana <at>*x*</at>");

        assertEquals(List.of("Answered by Ana \\<at\\>\\*x\\*\\</at\\>"), getTexts(card));
        assertFalse(card.containsKey("actions"));
        assertEquals(List.of("Answered"), getTexts(MicrosoftTeamsBotCards.answered(" ")));
    }

    private static void assertFormIsALink(Map<String, Object> field) {
        assertLink("Answer", MicrosoftTeamsBotCards.question(createFormRequest(), List.of(field)));
    }

    private static void assertLink(String title, Map<String, Object> card) {
        assertEquals(List.of(createOpenUrlAction(title)), getActions(card));
        assertTrue(getInputs(card).isEmpty());
        assertTrue(MicrosoftTeamsBotCards.isLinkOnly(card));
    }

    private static Map<String, Object> createChoiceField(
        String fieldName, String fieldLabel, int fieldType, String... values) {

        Map<String, Object> field = createField(fieldName, fieldLabel, fieldType);
        List<Map<String, String>> options = new ArrayList<>();

        for (String value : values) {
            options.add(Map.of("label", value, "value", value));
        }

        field.put("fieldOptions", options);

        return field;
    }

    private static Map<String, Object> createExecuteAction(String title, String kind) {
        return Map.of(
            "type", "Action.Execute", "title", title, "verb", "bytechef", "fallback", "drop", "data",
            Map.of("bytechef", kind, "resumeId", "signed-id"));
    }

    private static Map<String, Object> createField(String fieldName, String fieldLabel, int fieldType) {
        Map<String, Object> field = new HashMap<>();

        field.put("fieldName", fieldName);
        field.put("fieldLabel", fieldLabel);
        field.put("fieldType", fieldType);

        return field;
    }

    private static Request createFormRequest() {
        return createRequest(ApprovalChannelFunction.REQUEST_KIND_FORM, "Form", "Fill it in");
    }

    private static Map<String, Object> createOpenUrlAction(String title) {
        return Map.of("type", "Action.OpenUrl", "title", title, "url", FORM_URL);
    }

    private static Request createQuestionRequest() {
        return createRequest(ApprovalChannelFunction.REQUEST_KIND_QUESTION, "Question", "1. Size?");
    }

    private static List<Map<String, ?>> createQuestions(int count) {
        List<Map<String, ?>> inputs = new ArrayList<>();

        for (int index = 0; index < count; index++) {
            inputs.add(
                Map.of(
                    "fieldName", "question_" + index, "fieldLabel", "Question " + index + "?", "fieldType", 11,
                    "required", false, "fieldOptions",
                    List.of(
                        Map.of("label", "Small", "value", "option_0"),
                        Map.of("label", "Large", "value", "option_1"))));
            inputs.add(
                Map.of(
                    "fieldName", "question_" + index + "_other", "fieldLabel", "Other", "fieldType", 6, "required",
                    false));
        }

        return inputs;
    }

    private static Request createRequest(String requestKind, String title, String description) {
        return new Request(title, description, null, requestKind, "signed-id", FORM_URL, null);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getActions(Map<String, Object> card) {
        List<Map<String, Object>> actions = new ArrayList<>();

        for (Map<String, Object> element : getBody(card)) {
            if ("ActionSet".equals(element.get("type"))) {
                actions.addAll((List<Map<String, Object>>) element.get("actions"));
            }
        }

        actions.addAll((List<Map<String, Object>>) card.get("actions"));

        return actions;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getBody(Map<String, Object> card) {
        return (List<Map<String, Object>>) card.get("body");
    }

    private static List<Map<String, Object>> getInputs(Map<String, Object> card) {
        return getBody(card).stream()
            .filter(element -> String.valueOf(element.get("type"))
                .startsWith("Input."))
            .toList();
    }

    private static List<Object> getKinds(Map<String, Object> card) {
        return getActions(card).stream()
            .filter(action -> action.get("data") instanceof Map<?, ?>)
            .map(action -> (Object) ((Map<?, ?>) action.get("data")).get("bytechef"))
            .toList();
    }

    private static List<String> getTexts(Map<String, Object> card) {
        return getBody(card).stream()
            .filter(element -> "TextBlock".equals(element.get("type")))
            .peek(element -> assertEquals(true, element.get("wrap")))
            .map(element -> (String) element.get("text"))
            .toList();
    }

    private static List<Object> getTitles(List<Map<String, Object>> actions) {
        return getValues(actions, "title");
    }

    private static List<Object> getValues(List<Map<String, Object>> elements, String key) {
        return elements.stream()
            .map(element -> element.get(key))
            .toList();
    }
}
