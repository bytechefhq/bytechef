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

package com.bytechef.component.discord.cluster;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class DiscordApprovalChannelTest {

    @Test
    void testEscapeMarkdownNeutralizesLinkSyntax() {
        assertThat(DiscordApprovalChannel.escapeMarkdown("[Approve here](https://evil.example)"))
            .isEqualTo("\\[Approve here\\]\\(https://evil.example\\)");
    }

    @Test
    void testEscapeMarkdownEscapesBackslashBeforeBrackets() {
        assertThat(DiscordApprovalChannel.escapeMarkdown("a\\b")).isEqualTo("a\\\\b");
    }

    @Test
    void testEscapeMarkdownLeavesBenignTextUnchanged() {
        assertThat(DiscordApprovalChannel.escapeMarkdown("Approve the expense report"))
            .isEqualTo("Approve the expense report");
    }

    @Nested
    class Perform {

        private static final String FORM_URL = "https://example.com/approval/abc";
        private static final List<Map<String, Object>> ONE_INPUT = List.of(
            Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false));

        private static final List<Map<String, Object>> CHOICE_INPUT = List.of(
            Map.of(
                "fieldName", "question_0", "fieldLabel", "Which customer?", "fieldType", 11, "fieldOptions",
                List.of(Map.of("label", "Acme", "value", "Acme"), Map.of("label", "Beta", "value", "Beta"))));

        private final ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
        private final ClusterElementContext context = mock(ClusterElementContext.class);

        private boolean answeredThroughTrigger;
        private String formUrl = FORM_URL;
        private String personId;
        private List<String> respondentPlaces;
        private Object result;
        private Map<String, Object> response = Map.of();

        @BeforeEach
        void setUp() {
            Http.Executor executor = mock(Http.Executor.class);
            Http.Response httpResponse = mock(Http.Response.class);

            when(context.http(any())).thenReturn(executor);
            when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
            when(executor.configuration(any())).thenReturn(executor);
            when(executor.execute()).thenReturn(httpResponse);
            when(httpResponse.getBody(any(TypeReference.class))).thenAnswer(invocation -> response);
        }

        @Test
        void testShortResumeIdIsEncodedIntoInteractionButtons() throws Exception {
            perform("short-1");

            assertThat(buttons()).extracting(button -> button.get("custom_id"))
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
            perform("short-1", "word (one) ".repeat(500));

            assertThat(content()).hasSizeLessThanOrEqualTo(2000)
                .contains("This request is shortened. Read all of it before you decide: " + FORM_URL);
        }

        @Test
        void testFormLinkSaysAnswer() throws Exception {
            perform("short-1", "Send the report", "FORM", ONE_INPUT);

            assertThat(buttons()).extracting(button -> button.get("label"))
                .containsExactly("Answer");
        }

        @Test
        void testQuestionLinkSaysAnswer() throws Exception {
            perform("short-1", "Send the report", "QUESTION", ONE_INPUT);

            assertThat(buttons()).extracting(button -> button.get("label"))
                .containsExactly("Answer");
        }

        @Test
        void testQuestionWithoutAPublicUrlSaysTheLinkToAnswerIsUnavailable() throws Exception {
            formUrl = null;

            perform("short-1", "Send the report", "QUESTION", ONE_INPUT);

            assertThat((String) body().get("content"))
                .endsWith("\nThe link to answer is unavailable because no public URL is configured.")
                .doesNotContain("approval form link");
        }

        @Test
        void testApprovalWithoutAPublicUrlKeepsItsText() throws Exception {
            formUrl = null;

            perform("short-1", "Send the report", null, ONE_INPUT);

            assertThat((String) body().get("content"))
                .endsWith("\nThe approval form link is unavailable because no public URL is configured.");
        }

        @Test
        void testApprovalWithInputsStillSaysOpenApprovalForm() throws Exception {
            perform("short-1", "Send the report", null, ONE_INPUT);

            assertThat(buttons()).extracting(button -> button.get("label"))
                .containsExactly("Open Approval Form");
        }

        @Test
        void testFormWithoutInputsHasTheAnswerLinkAndNoApprovalButtons() throws Exception {
            perform("short-1", "Send the report", "FORM", List.of());

            assertThat(buttons()).extracting(button -> button.get("label"))
                .containsExactly("Answer");
            assertThat(buttons()).extracting(button -> button.get("custom_id"))
                .containsOnlyNulls();
            assertThat(content()).doesNotContain("Approve")
                .doesNotContain("Discard");
        }

        @Test
        void testApprovalWithoutInputsStillHasBothButtons() throws Exception {
            perform("short-1", "Send the report", null, List.of());

            assertThat(buttons()).extracting(button -> button.get("label"))
                .containsExactly("Approve", "Discard");
        }

        @Test
        void testQuestionIsShownInsideTheMessage() throws Exception {
            perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, "abcdef");

            assertThat(content()).contains("Which customer?")
                .contains("  1) Acme");
            assertThat(buttons()).extracting(button -> button.get("custom_id"))
                .containsExactly("p0.0:short-1", "p0.1:short-1");
            assertThat(buttons()).extracting(button -> button.get("custom_id"))
                .doesNotContain("short-1:a", "short-1:d");
        }

        @Test
        void testMentionsAreNotParsed() throws Exception {
            perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, "abcdef");

            assertThat(body()).containsEntry("allowed_mentions", Map.of("parse", List.of()));

            perform("short-1", "Pick one", "FORM", ONE_INPUT, "abcdef");

            assertThat(body()).containsEntry("allowed_mentions", Map.of("parse", List.of()));
        }

        @Test
        void testApprovalDoesNotSendAllowedMentions() throws Exception {
            perform("short-1", "Send the report", null, List.of(), "abcdef");

            assertThat(body()).doesNotContainKey("allowed_mentions");
        }

        @Test
        void testWithoutAPublicKeySaysAnswer() throws Exception {
            perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

            assertThat(buttons()).extracting(button -> button.get("label"))
                .containsExactly("Answer");
            assertThat(buttons()).extracting(button -> button.get("url"))
                .containsExactly(FORM_URL);
        }

        @Test
        void testQuestionWithADefaultValueIsALink() throws Exception {
            List<Map<String, Object>> inputs = List.of(
                Map.of(
                    "fieldName", "question_0", "fieldLabel", "Which customer?", "fieldType", 11, "defaultValue", "Acme",
                    "fieldOptions", List.of(Map.of("label", "Acme", "value", "Acme"))));

            perform("short-1", "Pick one", "QUESTION", inputs, "abcdef");

            assertThat(buttons()).extracting(button -> button.get("label"))
                .containsExactly("Answer");
        }

        @Test
        void testRestrictedWithoutTheSecretRefusesToDeliver() {
            respondentPlaces = List.of("DISCORD");

            for (String publicKey : List.of("", " ")) {
                for (String requestKind : List.of("APPROVAL", "QUESTION")) {
                    assertThatThrownBy(() -> perform("short-1", "Pick one", requestKind, CHOICE_INPUT, publicKey))
                        .hasMessage(
                            "Who Can Answer needs the Application Public Key on this connection, so the people on " +
                                "the list can be recognized.");
                }
            }

            assertThatThrownBy(() -> perform("short-1", "Send the report", null, List.of(), null))
                .hasMessageStartingWith("Who Can Answer needs the Application Public Key");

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
                respondentPlaces = List.of("SLACK", "DISCORD");

                assertThatThrownBy(
                    () -> perform(request.shortResumeId, "Send the report", request.requestKind, request.inputs))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage(
                            "The people on the Who Can Answer list cannot answer this request in a Discord message. " +
                                "Add a ByteChef account, which can answer on the page.");
            }

            verifyNoInteractions(context);

            for (LinkOnlyRequest request : linkOnlyRequests) {
                respondentPlaces = List.of("DISCORD", "BYTECHEF");

                perform(request.shortResumeId, "Send the report", request.requestKind, request.inputs);

                assertOnlyTheFormLink(request.label);
            }
        }

        @Test
        void testRestrictedMessageForOtherPlacesHasOnlyThePageLinkAndNeedsNoSecret() throws Exception {
            for (List<String> places : List.of(List.of("SLACK"), List.of("BYTECHEF"),
                List.of("WHATSAPP", "BYTECHEF"))) {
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
            assertThat(buttons()).containsExactly(Map.of("type", 2, "style", 5, "label", label, "url", FORM_URL));
            assertThat(String.valueOf(body())).doesNotContain("approved=")
                .doesNotContain("custom_id")
                .doesNotContain("below");
        }

        @Test
        void testRestrictedMessageCarriesThePageLink() throws Exception {
            respondentPlaces = List.of("DISCORD");

            perform("short-1", "Send the report", null, List.of());

            assertThat(buttons()).extracting(button -> button.get("custom_id"))
                .containsExactly("short-1:a", "short-1:d");
            assertThat(content()).endsWith("or open the form: " + FORM_URL);

            perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT);

            assertThat(String.valueOf(body().get("components"))).contains("url=" + FORM_URL);
        }

        @Test
        void testAnApprovalOfAnAgentBotHasItsButtonsWithoutAPublicKey() throws Exception {
            answeredThroughTrigger = true;

            perform("short-1", "Send the report", null, List.of(), null);

            assertThat(buttons()).extracting(button -> button.get("custom_id"))
                .containsExactly("short-1:a", "short-1:d");
            assertThat(content()).doesNotContain("type your answer");
        }

        @Test
        void testAQuestionOfAnAgentBotHasButtonsAndAReceipt() throws Exception {
            givenAgentQuestion();

            perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

            assertThat(buttons()).extracting(button -> button.get("custom_id"))
                .containsExactly("p0.0:short-1", "p0.1:short-1");
            assertTypedAnswer();
        }

        @Test
        void testAQuestionWithOnlyAPageLinkCanBeAnsweredByTyping() throws Exception {
            givenAgentQuestion();

            perform("short-1", "Pick one", "QUESTION", ONE_INPUT, null);

            assertOnlyTheFormLink("Answer");
            assertTypedAnswer();

            formUrl = null;

            perform("short-1", "Pick one", "QUESTION", ONE_INPUT, null);

            assertTypedAnswer();
        }

        @Test
        void testARestrictedQuestionOfAnAgentBotNeedsNoPublicKey() throws Exception {
            givenAgentQuestion();

            respondentPlaces = List.of("DISCORD");

            for (List<Map<String, Object>> inputs : List.of(CHOICE_INPUT, ONE_INPUT)) {
                perform("short-1", "Pick one", "QUESTION", inputs, null);

                assertTypedAnswer();
            }

            formUrl = null;

            perform("short-1", "Pick one", "QUESTION", ONE_INPUT, null);

            assertTypedAnswer();
        }

        @Test
        void testNoHintAndNoReceiptWhenATypedAnswerIsNotExpected() throws Exception {
            givenAgentQuestion();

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
        void testTheHintFitsIntoALongQuestion() throws Exception {
            givenAgentQuestion();

            for (int length = 900; length <= 1_900; length += 10) {
                List<Map<String, Object>> inputs = List.of(
                    Map.of(
                        "fieldName", "question_0", "fieldLabel", "w".repeat(length), "fieldType", 11, "fieldOptions",
                        List.of(Map.of("label", "Acme", "value", "Acme"))));

                perform("short-1", "Pick one", "QUESTION", inputs, null);

                assertThat(content()).hasSizeLessThanOrEqualTo(2_000);
                assertTypedAnswer();
            }

            perform("short-1", "word (one) ".repeat(500), "QUESTION", ONE_INPUT, null);

            assertThat(content()).hasSizeLessThanOrEqualTo(2_000);
            assertTypedAnswer();
        }

        @Test
        void testNoReceiptWhenDiscordDoesNotNameTheMessage() throws Exception {
            givenAgentQuestion();

            for (Map<String, Object> incompleteResponse : List.<Map<String, Object>>of(
                Map.of(), Map.of("channel_id", "900"), Map.of("id", "42"))) {

                response = incompleteResponse;

                perform("short-1", "Pick one", "QUESTION", CHOICE_INPUT, null);

                assertThat(result).isEqualTo(incompleteResponse);
            }
        }

        private void assertNoTypedAnswer() {
            assertThat(content()).doesNotContain("type your answer");
            assertThat(result).isEqualTo(response);
        }

        private void assertTypedAnswer() {
            assertThat(content()).endsWith("\n\nYou can also type your answer: reply to this message.");
            assertThat(result).isEqualTo(new DeliveryReceipt("900", null, "42"));
        }

        private void givenAgentQuestion() {
            answeredThroughTrigger = true;
            personId = "7";
            response = Map.of("id", "42", "channel_id", "900");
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

            perform(shortResumeId, formDescription, requestKind, inputs, "abcdef");
        }

        private void perform(
            String shortResumeId, String formDescription, String requestKind, List<Map<String, Object>> inputs,
            String publicKey)
            throws Exception {

            ApprovalChannelFunction approvalChannelFunction = DiscordApprovalChannel.CLUSTER_ELEMENT_DEFINITION
                .getElement();

            Map<String, Object> inputParameters = new HashMap<>(
                Map.of(
                    ApprovalChannelFunction.FORM_DESCRIPTION, formDescription, "channelId", "c-1", "inputs", inputs,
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

            if (answeredThroughTrigger) {
                inputParameters.put(ApprovalChannelFunction.ANSWERED_THROUGH_TRIGGER, true);
            }

            if (personId != null) {
                inputParameters.put(ApprovalChannelFunction.QUESTION_PERSON_ID, personId);
            }

            result = approvalChannelFunction.apply(
                MockParametersFactory.create(inputParameters),
                MockParametersFactory.create(publicKey == null ? Map.of() : Map.of("publicKey", publicKey)), formUrl,
                context);
        }

        @SuppressWarnings("unchecked")
        private Map<String, Object> body() {
            Body body = bodyArgumentCaptor.getValue();

            return (Map<String, Object>) body.getContent();
        }

        @SuppressWarnings("unchecked")
        private String content() {
            Body body = bodyArgumentCaptor.getValue();

            Map<String, ?> content = (Map<String, ?>) body.getContent();

            return (String) content.get("content");
        }

        @SuppressWarnings("unchecked")
        private List<Map<String, Object>> buttons() {
            Body body = bodyArgumentCaptor.getValue();

            Map<String, ?> content = (Map<String, ?>) body.getContent();
            List<Map<String, ?>> rows = (List<Map<String, ?>>) content.get("components");

            return (List<Map<String, Object>>) rows.getFirst()
                .get("components");
        }

        private record LinkOnlyRequest(
            String shortResumeId, String requestKind, List<Map<String, Object>> inputs, String label) {
        }
    }
}
