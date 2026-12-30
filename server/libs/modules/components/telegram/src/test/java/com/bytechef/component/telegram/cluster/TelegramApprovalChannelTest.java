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

package com.bytechef.component.telegram.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class TelegramApprovalChannelTest {

    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final List<Map<String, Object>> ONE_INPUT = List.of(
        Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false));

    private static final List<Map<String, Object>> CHOICE_INPUT = List.of(
        Map.of(
            "fieldName", "question_0", "fieldLabel", "Which customer? *bold*", "fieldType", 11, "fieldOptions",
            List.of(
                Map.of("label", "Acme Ltd: Zagreb", "value", "option_0"),
                Map.of("label", "Beta Ltd: Split", "value", "option_1"))));

    private final ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
    private final ClusterElementContext context = mock(ClusterElementContext.class);

    private String chatId = "7";
    private String formUrl = FORM_URL;
    private Object result;
    private String personId;
    private List<String> respondentPlaces;
    private Map<String, ?> response = Map.of();
    private boolean answeredThroughTrigger;

    @BeforeEach
    void setUp() {
        Http.Executor executor = mock(Http.Executor.class);
        Http.Response httpResponse = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(httpResponse);
        when(httpResponse.getBody(any(TypeReference.class))).thenAnswer(invocation -> this.response);
    }

    @Test
    void testShortResumeIdIsEncodedIntoCallbackButtons() throws Exception {
        perform("short-1");

        assertThat(buttons()).extracting(button -> button.get("callback_data"))
            .containsExactly("short-1:a", "short-1:d");
    }

    @Test
    void testMissingShortResumeIdFallsBackToFormLinks() throws Exception {
        perform(null);

        assertThat(buttons()).extracting(button -> button.get("url"))
            .containsExactly(FORM_URL + "?approved=true", FORM_URL + "?approved=false");
    }

    @Test
    void testLongDescriptionIsShortenedToFitAMessage() throws Exception {
        perform("short-1", "word ".repeat(2000));

        assertThat(text()).hasSizeLessThanOrEqualTo(4096)
            .contains("This request is shortened. Read all of it before you decide: " + FORM_URL);
    }

    @Test
    void testFormLinkSaysAnswer() throws Exception {
        perform("short-1", "Send the report", "FORM", ONE_INPUT);

        assertThat(buttons()).extracting(button -> button.get("text"))
            .containsExactly("Answer");
    }

    @Test
    void testQuestionWithoutAPublicUrlSaysTheLinkToAnswerIsUnavailable() throws Exception {
        formUrl = null;

        perform("short-1", "Send the report", "QUESTION", ONE_INPUT);

        assertThat(text()).endsWith("\nThe link to answer is unavailable because no public URL is configured.")
            .doesNotContain("approval form link");
    }

    @Test
    void testApprovalWithoutAPublicUrlKeepsItsText() throws Exception {
        formUrl = null;

        perform("short-1", "Send the report", null, ONE_INPUT);

        assertThat(text()).endsWith("\nThe approval form link is unavailable because no public URL is configured.");
    }

    @Test
    void testQuestionLinkSaysAnswer() throws Exception {
        perform("short-1", "Send the report", "QUESTION", ONE_INPUT);

        assertThat(buttons()).extracting(button -> button.get("text"))
            .containsExactly("Answer");
    }

    @Test
    void testApprovalWithInputsStillSaysOpenApprovalForm() throws Exception {
        perform("short-1", "Send the report", null, ONE_INPUT);

        assertThat(buttons()).extracting(button -> button.get("text"))
            .containsExactly("Open Approval Form");
    }

    @Test
    void testFormWithoutInputsHasTheAnswerLinkAndNoApprovalButtons() throws Exception {
        perform("short-1", "Send the report", "FORM", List.of());

        assertThat(buttons()).extracting(button -> button.get("text"))
            .containsExactly("Answer");
        assertThat(buttons()).extracting(button -> button.get("callback_data"))
            .containsOnlyNulls();
        assertThat(text()).doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testApprovalWithoutInputsStillHasBothButtons() throws Exception {
        perform("short-1", "Send the report", null, List.of());

        assertThat(buttons()).extracting(button -> button.get("text"))
            .containsExactly("Approve", "Discard");
    }

    @Test
    void testQuestionWithASecretIsAnsweredInTheMessage() throws Exception {
        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT);

        assertThat(keyboardRows().stream()
            .flatMap(List::stream)
            .map(button -> button.get("callback_data"))
            .filter(Objects::nonNull)).containsExactly("p0.0:short-1", "p0.1:short-1");
        assertThat(text()).contains("Which customer?");
        assertThat(buttonTexts()).isNotEmpty()
            .doesNotContain("Approve", "Discard");
    }

    @Test
    void testQuestionWithoutASecretSaysAnswer() throws Exception {
        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

        assertThat(keyboardRows()).hasSize(1);
        assertThat(buttons()).extracting(button -> button.get("text"))
            .containsExactly("Answer");
        assertThat(buttons()).extracting(button -> button.get("url"))
            .containsExactly(FORM_URL);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testOptionTextIsNotParsed() throws Exception {
        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT);

        Map<String, ?> content = (Map<String, ?>) bodyArgumentCaptor.getValue()
            .getContent();

        assertThat(content).doesNotContainKey("parse_mode");
        assertThat(text()).contains("*bold*");
    }

    @Test
    void testQuestionWithATextFieldIsALink() throws Exception {
        perform("short-1", "Pick one", "QUESTION", ONE_INPUT);

        assertThat(buttons()).extracting(button -> button.get("text"))
            .containsExactly("Answer");
    }

    @Test
    void testApprovalIsUnchanged() throws Exception {
        perform("short-1", "Send the report", null, List.of());

        assertThat(buttons()).extracting(button -> button.get("callback_data"))
            .containsExactly("short-1:a", "short-1:d");
    }

    @Test
    void testQuestionAndFormSwitchLinkPreviewsOff() throws Exception {
        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT);

        assertThat(linkPreviewOptions()).isEqualTo(Map.of("is_disabled", true));

        perform("short-1", "Pick one", "FORM", ONE_INPUT);

        assertThat(linkPreviewOptions()).isEqualTo(Map.of("is_disabled", true));

        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

        assertThat(linkPreviewOptions()).isEqualTo(Map.of("is_disabled", true));
    }

    @Test
    void testApprovalKeepsLinkPreviews() throws Exception {
        perform("short-1", "Send the report", null, List.of());

        assertThat(linkPreviewOptions()).isNull();

        perform("short-1", "Send the report", null, ONE_INPUT);

        assertThat(linkPreviewOptions()).isNull();
    }

    @Test
    void testRestrictedWithoutTheSecretRefusesToDeliver() {
        respondentPlaces = List.of("TELEGRAM");

        for (String webhookSecretToken : List.of("", " ")) {
            for (String requestKind : List.of("APPROVAL", "QUESTION")) {
                assertThatThrownBy(
                    () -> perform("short-1", "Pick one", requestKind, CHOICE_INPUT, webhookSecretToken))
                        .hasMessage(
                            "Who Can Answer needs the Webhook Secret Token on this connection, so the people on the " +
                                "list can be recognized.");
            }
        }

        assertThatThrownBy(() -> perform("short-1", "Send the report", null, List.of(), null))
            .hasMessageStartingWith("Who Can Answer needs the Webhook Secret Token");

        verifyNoInteractions(context);
    }

    @Test
    void testRestrictedMessageThatCanOnlyCarryALinkNeedsAByteChefAccount() throws Exception {
        List<LinkOnlyRequest> linkOnlyRequests = List.of(
            new LinkOnlyRequest("short-1", null, ONE_INPUT, "Open Approval Form"),
            new LinkOnlyRequest(null, null, List.of(), "Open Approval Form"),
            new LinkOnlyRequest("short-1", "QUESTION", ONE_INPUT, "Answer"),
            new LinkOnlyRequest(null, "QUESTION", CHOICE_INPUT, "Answer"),
            new LinkOnlyRequest("short-1", "FORM", ONE_INPUT, "Answer"));

        for (LinkOnlyRequest request : linkOnlyRequests) {
            respondentPlaces = List.of("SLACK", "TELEGRAM");

            assertThatThrownBy(
                () -> perform(request.shortResumeId, "Send the report", request.requestKind, request.inputs))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage(
                        "The people on the Who Can Answer list cannot answer this request in a Telegram message. " +
                            "Add a ByteChef account, which can answer on the page.");
        }

        verifyNoInteractions(context);

        for (LinkOnlyRequest request : linkOnlyRequests) {
            respondentPlaces = List.of("TELEGRAM", "BYTECHEF");

            perform(request.shortResumeId, "Send the report", request.requestKind, request.inputs);

            assertOnlyTheFormLink(request.label);
        }
    }

    @Test
    void testRestrictedMessageForOtherPlacesHasOnlyThePageLinkAndNeedsNoSecret() throws Exception {
        for (List<String> places : List.of(List.of("SLACK"), List.of("BYTECHEF"), List.of("WHATSAPP", "BYTECHEF"))) {
            respondentPlaces = places;

            for (String secret : Arrays.asList(null, "abcdef")) {
                perform("short-1", "Send the report", null, List.of(), secret);

                assertOnlyTheFormLink("Open Approval Form");

                perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, secret);

                assertOnlyTheFormLink("Answer");
            }
        }
    }

    private void assertOnlyTheFormLink(String label) {
        assertThat(keyboardRows()).containsExactly(List.of(Map.of("text", label, "url", FORM_URL)));
        assertThat(text()).doesNotContain("approved=")
            .doesNotContain("below");
    }

    @Test
    void testRestrictedMessageCarriesThePageLink() throws Exception {
        respondentPlaces = List.of("TELEGRAM");

        perform("short-1", "Send the report", null, List.of());

        assertThat(buttons()).extracting(button -> button.get("callback_data"))
            .containsExactly("short-1:a", "short-1:d");
        assertThat(text()).endsWith("or open the form: " + FORM_URL);

        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT);

        assertThat(keyboardRows().getLast()).extracting(button -> button.get("url"))
            .containsExactly(FORM_URL);
    }

    @SuppressWarnings("unchecked")
    private Object linkPreviewOptions() {
        Map<String, ?> content = (Map<String, ?>) bodyArgumentCaptor.getValue()
            .getContent();

        return content.get("link_preview_options");
    }

    @Test
    void testAnApprovalOfAnAgentBotHasItsButtonsWithoutASecret() throws Exception {
        answeredThroughTrigger = true;

        perform("short-1", "Send the report", null, List.of(), null);

        assertThat(buttons()).extracting(button -> button.get("callback_data"))
            .containsExactly("short-1:a", "short-1:d");
        assertThat(text()).contains(FORM_URL)
            .doesNotContain("type your answer");
    }

    @Test
    void testAQuestionOfAnAgentBotHasButtonsAndAReceipt() throws Exception {
        givenAgentQuestion("7");

        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

        assertThat(buttonTexts()).contains("Answer on a page");
        assertThat(buttons().getFirst()).containsEntry("callback_data", "p0.0:short-1");
        assertThat(text()).endsWith("You can also type your answer here.");
        assertThat(result).isEqualTo(new DeliveryReceipt("7", null, "42"));
    }

    @Test
    void testAQuestionInAGroupAsksForAReply() throws Exception {
        givenAgentQuestion("-1001234567890");

        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

        assertThat(text()).endsWith("You can also type your answer: reply to this message.");
        assertThat(result).isEqualTo(new DeliveryReceipt("-1001234567890", null, "42"));

        chatId = "@team";

        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

        assertThat(text()).endsWith("You can also type your answer: reply to this message.");
        assertThat(result).isEqualTo(new DeliveryReceipt("-1001234567890", null, "42"));
    }

    @Test
    void testAQuestionWithOnlyAPageLinkCanBeAnsweredByTyping() throws Exception {
        givenAgentQuestion("7");

        perform("short-1", "Pick one", "QUESTION", ONE_INPUT, null);

        assertThat(buttonTexts()).containsExactly("Answer");
        assertThat(text()).endsWith("You can also type your answer here.");
        assertThat(result).isEqualTo(new DeliveryReceipt("7", null, "42"));

        formUrl = null;

        perform("short-1", "Pick one", "QUESTION", ONE_INPUT, null);

        assertThat(text()).endsWith("You can also type your answer here.");
        assertThat(result).isEqualTo(new DeliveryReceipt("7", null, "42"));
    }

    @Test
    void testARestrictedQuestionOfAnAgentBotNeedsNoSecret() throws Exception {
        givenAgentQuestion("7");

        respondentPlaces = List.of("TELEGRAM");

        for (List<Map<String, Object>> inputs : List.of(CHOICE_INPUT, ONE_INPUT)) {
            perform("short-1", "Pick one", "QUESTION", inputs, null);

            assertThat(text()).endsWith("You can also type your answer here.");
            assertThat(result).isEqualTo(new DeliveryReceipt("7", null, "42"));
        }

        formUrl = null;

        perform("short-1", "Pick one", "QUESTION", ONE_INPUT, null);

        assertThat(result).isEqualTo(new DeliveryReceipt("7", null, "42"));
    }

    @Test
    void testNoHintAndNoReceiptWhenATypedAnswerIsNotExpected() throws Exception {
        givenAgentQuestion("7");

        perform("short-1", "Pick one", "FORM", CHOICE_INPUT, null);
        assertNoTypedAnswer();

        perform("short-1", "Send the report", null, List.of(), null);
        assertNoTypedAnswer();

        respondentPlaces = List.of("BYTECHEF");

        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);
        assertNoTypedAnswer();

        respondentPlaces = null;
        personId = " ";

        perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);
        assertNoTypedAnswer();
    }

    @Test
    void testNoReceiptWhenTelegramDoesNotNameTheMessage() throws Exception {
        givenAgentQuestion("7");

        for (Map<String, Object> incompleteResponse : List.<Map<String, Object>>of(
            Map.of(), Map.of("result", Map.of("chat", Map.of("id", 7))),
            Map.of("result", Map.of("message_id", 42)))) {

            response = incompleteResponse;

            perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

            assertThat(result).isEqualTo(incompleteResponse);
        }
    }

    private void assertNoTypedAnswer() {
        assertThat(text()).doesNotContain("type your answer");
        assertThat(result).isEqualTo(response);
    }

    private void givenAgentQuestion(String chatId) {
        this.answeredThroughTrigger = true;
        this.chatId = chatId;
        this.personId = "7";
        this.response = Map.of(
            "ok", true, "result", Map.of("message_id", 42, "chat", Map.of("id", Long.parseLong(chatId))));
    }

    private void perform(String shortResumeId) throws Exception {
        perform(shortResumeId, "Send the report");
    }

    private void perform(String shortResumeId, String formDescription) throws Exception {
        perform(shortResumeId, formDescription, null, List.of());
    }

    private void perform(
        String shortResumeId, String formDescription, String requestKind, List<Map<String, Object>> inputs)
        throws Exception {

        perform(shortResumeId, formDescription, requestKind, inputs, "secret");
    }

    private void perform(
        String shortResumeId, String formDescription, String requestKind, List<Map<String, Object>> inputs,
        String webhookSecretToken)
        throws Exception {

        ApprovalChannelFunction approvalChannelFunction = TelegramApprovalChannel.CLUSTER_ELEMENT_DEFINITION
            .getElement();

        Map<String, Object> inputParameters = new HashMap<>(
            Map.of(
                ApprovalChannelFunction.FORM_DESCRIPTION, formDescription, "chat_id", "7", "inputs", inputs,
                ApprovalChannelFunction.PUBLIC_URL, "https://example.com",
                ApprovalChannelFunction.RESUME_ID, "resume-token"));

        if (shortResumeId != null) {
            inputParameters.put(ApprovalChannelFunction.SHORT_RESUME_ID, shortResumeId);
        }

        if (requestKind != null) {
            inputParameters.put(ApprovalChannelFunction.REQUEST_KIND, requestKind);
        }

        if (respondentPlaces != null) {
            inputParameters.put(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true);
            inputParameters.put(ApprovalChannelFunction.RESPONDENT_PLACES, respondentPlaces);
        }

        inputParameters.put("chat_id", chatId);

        if (answeredThroughTrigger) {
            inputParameters.put(ApprovalChannelFunction.ANSWERED_THROUGH_TRIGGER, true);
        }

        if (personId != null) {
            inputParameters.put(ApprovalChannelFunction.QUESTION_PERSON_ID, personId);
        }

        result = approvalChannelFunction.apply(
            MockParametersFactory.create(inputParameters),
            MockParametersFactory.create(
                webhookSecretToken == null ? Map.of() : Map.of("webhookSecretToken", webhookSecretToken)),
            formUrl, context);
    }

    @SuppressWarnings("unchecked")
    private String text() {
        Body body = bodyArgumentCaptor.getValue();

        Map<String, ?> content = (Map<String, ?>) body.getContent();

        return (String) content.get("text");
    }

    private List<Map<String, String>> buttons() {
        return keyboardRows().getFirst();
    }

    private List<String> buttonTexts() {
        return keyboardRows().stream()
            .flatMap(List::stream)
            .map(button -> button.get("text"))
            .toList();
    }

    @SuppressWarnings("unchecked")
    private List<List<Map<String, String>>> keyboardRows() {
        Body body = bodyArgumentCaptor.getValue();

        Map<String, ?> content = (Map<String, ?>) body.getContent();
        Map<String, ?> replyMarkup = (Map<String, ?>) content.get("reply_markup");

        return (List<List<Map<String, String>>>) replyMarkup.get("inline_keyboard");
    }

    private record LinkOnlyRequest(
        String shortResumeId, String requestKind, List<Map<String, Object>> inputs, String label) {
    }
}
