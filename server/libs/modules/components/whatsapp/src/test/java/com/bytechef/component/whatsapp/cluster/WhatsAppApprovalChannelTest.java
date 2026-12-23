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

package com.bytechef.component.whatsapp.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class WhatsAppApprovalChannelTest {

    private static final String FORM_URL = "https://example.com/approval/form-path-segment";
    private static final List<Map<String, Object>> ONE_INPUT = List.of(
        Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false));
    private static final String RESUME_ID = "signed.resume-token";
    private static final List<String> WHATSAPP_PLACES = List.of("WHATSAPP");

    private final ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
    private final ClusterElementContext context = mock(ClusterElementContext.class);

    private String formUrl = FORM_URL;
    private final Http.Executor executor = mock(Http.Executor.class);

    @BeforeEach
    void setUp() {
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of());
    }

    @Test
    void testInPlaceButtonsCarryTheResumeIdParameterRatherThanTheFormUrlTail() throws Exception {
        perform(inputParameters(Map.of(ApprovalChannelFunction.RESUME_ID, RESUME_ID)), "app-secret");

        assertThat(buttonIds()).containsExactly("a:" + RESUME_ID, "d:" + RESUME_ID);
    }

    @Test
    void testMissingResumeIdFallsBackToFormLinks() throws Exception {
        perform(inputParameters(Map.of()), "app-secret");

        Map<String, Object> content = bodyContent();

        assertThat(content).containsEntry("type", "text");
        assertThat(String.valueOf(content.get("text"))).contains(FORM_URL + "?approved=true");
    }

    @Test
    void testMissingAppSecretFallsBackToFormLinks() throws Exception {
        perform(inputParameters(Map.of(ApprovalChannelFunction.RESUME_ID, RESUME_ID)), null);

        assertThat(bodyContent()).containsEntry("type", "text");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testLongDescriptionIsShortenedToFitAMessageWithButtons() throws Exception {
        perform(
            inputParameters(
                Map.of(
                    ApprovalChannelFunction.RESUME_ID, RESUME_ID, ApprovalChannelFunction.FORM_TITLE,
                    "title ".repeat(100), ApprovalChannelFunction.FORM_DESCRIPTION, "word ".repeat(1000),
                    ApprovalChannelFunction.EXPIRES_AT, "2026-12-31T23:59:59.123456789Z")),
            "app-secret");

        Map<String, ?> interactive = (Map<String, ?>) bodyContent().get("interactive");
        Map<String, String> body = (Map<String, String>) interactive.get("body");

        assertThat(body.get("text")).hasSizeLessThanOrEqualTo(1024)
            .contains("This request is shortened. Read all of it before you decide: " + FORM_URL);
    }

    private void perform(Parameters inputParameters, String appSecret) throws Exception {
        Map<String, Object> connectionParameters = new HashMap<>();

        connectionParameters.put("phoneNumberId", "1234");

        if (appSecret != null) {
            connectionParameters.put("appSecret", appSecret);
        }

        ApprovalChannelFunction approvalChannelFunction = WhatsAppApprovalChannel.CLUSTER_ELEMENT_DEFINITION
            .getElement();

        approvalChannelFunction.apply(
            inputParameters, MockParametersFactory.create(connectionParameters), formUrl, context);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> bodyContent() {
        Body body = bodyArgumentCaptor.getValue();

        return (Map<String, Object>) body.getContent();
    }

    @SuppressWarnings("unchecked")
    private List<String> buttonIds() {
        Map<String, ?> interactive = (Map<String, ?>) bodyContent().get("interactive");
        Map<String, ?> action = (Map<String, ?>) interactive.get("action");
        List<Map<String, Map<String, String>>> buttons = (List<Map<String, Map<String, String>>>) action.get(
            "buttons");

        return buttons.stream()
            .map(button -> button.get("reply")
                .get("id"))
            .toList();
    }

    private static Parameters inputParameters(Map<String, Object> extraParameters) {
        Map<String, Object> parameters = new HashMap<>(extraParameters);

        parameters.put("to", "+15550001");
        parameters.put("inputs", List.of());

        return MockParametersFactory.create(parameters);
    }

    @Test
    void testQuestionWithoutAPublicUrlSaysTheLinkToAnswerIsUnavailable() throws Exception {
        formUrl = null;

        perform(withInput("QUESTION"), "app-secret");

        assertThat(String.valueOf(bodyContent().get("text")))
            .contains("\nThe link to answer is unavailable because no public URL is configured.")
            .doesNotContain("approval form link");
    }

    @Test
    void testApprovalWithoutAPublicUrlKeepsItsText() throws Exception {
        formUrl = null;

        perform(withInput(null), "app-secret");

        assertThat(String.valueOf(bodyContent().get("text")))
            .contains("\nThe approval form link is unavailable because no public URL is configured.");
    }

    @Test
    void testTextChannelsSayAnswerForAQuestion() throws Exception {
        perform(withInput("QUESTION"), "app-secret");

        assertThat(String.valueOf(bodyContent().get("text"))).contains("\nAnswer: " + FORM_URL)
            .doesNotContain("Review and respond");
    }

    @Test
    void testTextChannelsSayAnswerForAForm() throws Exception {
        perform(withInput("FORM"), "app-secret");

        assertThat(String.valueOf(bodyContent().get("text"))).contains("\nAnswer: " + FORM_URL)
            .doesNotContain("Review and respond");
    }

    @Test
    void testTextChannelsKeepReviewAndRespondForAnApproval() throws Exception {
        perform(withInput(null), "app-secret");

        assertThat(String.valueOf(bodyContent().get("text"))).contains("\nReview and respond: " + FORM_URL)
            .doesNotContain("Answer");
    }

    @Test
    void testFormWithoutInputsHasTheAnswerLinkAndNoApprovalButtons() throws Exception {
        perform(
            inputParameters(
                Map.of(ApprovalChannelFunction.RESUME_ID, RESUME_ID, ApprovalChannelFunction.REQUEST_KIND, "FORM")),
            "app-secret");

        assertThat(bodyContent()).containsEntry("type", "text");
        assertThat(String.valueOf(bodyContent().get("text"))).contains("\nAnswer: " + FORM_URL)
            .doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testApprovalWithoutInputsStillHasBothButtons() throws Exception {
        perform(inputParameters(Map.of(ApprovalChannelFunction.RESUME_ID, RESUME_ID)), "app-secret");

        assertThat(buttonIds()).containsExactly("a:" + RESUME_ID, "d:" + RESUME_ID);
    }

    @Test
    void testRestrictedWithoutTheSecretRefusesToDeliver() {
        Parameters approvalParameters = inputParameters(
            Map.of(ApprovalChannelFunction.RESUME_ID, RESUME_ID, ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true,
                ApprovalChannelFunction.RESPONDENT_PLACES, WHATSAPP_PLACES));
        Parameters questionParameters = inputParameters(
            Map.of(
                ApprovalChannelFunction.REQUEST_KIND, "QUESTION", ApprovalChannelFunction.RESPONDENTS_RESTRICTED,
                true, ApprovalChannelFunction.RESPONDENT_PLACES, WHATSAPP_PLACES));

        for (Parameters parameters : List.of(approvalParameters, questionParameters)) {
            for (String appSecret : Arrays.asList(null, " ")) {
                assertThatThrownBy(() -> perform(parameters, appSecret))
                    .hasMessage(
                        "Who Can Answer needs the App secret on this connection, so the people on the list can be " +
                            "recognized.");
            }
        }

        verifyNoInteractions(context);
    }

    @Test
    void testRestrictedMessageCarriesThePageLink() throws Exception {
        perform(
            inputParameters(
                Map.of(
                    ApprovalChannelFunction.RESUME_ID, RESUME_ID, ApprovalChannelFunction.RESPONDENTS_RESTRICTED,
                    true, ApprovalChannelFunction.RESPONDENT_PLACES, WHATSAPP_PLACES)),
            "app-secret");

        assertThat(buttonIds()).containsExactly("a:" + RESUME_ID, "d:" + RESUME_ID);
        assertThat(interactiveText()).endsWith("Answer on a page instead: " + FORM_URL);

        perform(inputParameters(Map.of(ApprovalChannelFunction.RESUME_ID, RESUME_ID)), "app-secret");

        assertThat(interactiveText()).doesNotContain(FORM_URL);
    }

    @Test
    void testRestrictedMessageThatCanOnlyCarryALinkNeedsAByteChefAccount() throws Exception {
        Map<String, Object> approvalWithoutResumeId = Map.of("inputs", List.of());
        Map<String, Object> approvalWithInputs = Map.of(
            "inputs", ONE_INPUT, ApprovalChannelFunction.RESUME_ID, RESUME_ID);
        Map<String, Object> question = Map.of(
            "inputs", ONE_INPUT, ApprovalChannelFunction.RESUME_ID, RESUME_ID, ApprovalChannelFunction.REQUEST_KIND,
            "QUESTION");
        Map<String, Object> form = Map.of(
            "inputs", ONE_INPUT, ApprovalChannelFunction.RESUME_ID, RESUME_ID, ApprovalChannelFunction.REQUEST_KIND,
            "FORM");

        for (Map<String, Object> parameters : List.of(approvalWithoutResumeId, approvalWithInputs, question, form)) {
            assertThatThrownBy(() -> perform(restricted(parameters, "WHATSAPP", "SLACK"), "app-secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(
                    "The people on the Who Can Answer list cannot answer this request in a WhatsApp message. Add a " +
                        "ByteChef account, which can answer on the page.");
        }

        verifyNoInteractions(context);

        for (Map<String, Object> parameters : List.of(approvalWithoutResumeId, approvalWithInputs)) {
            perform(restricted(parameters, "WHATSAPP", "BYTECHEF"), "app-secret");

            assertThat(textBody()).isEqualTo("You have a new approval request.\n\nReview and respond: " + FORM_URL);
        }

        for (Map<String, Object> parameters : List.of(question, form)) {
            perform(restricted(parameters, "WHATSAPP", "BYTECHEF"), "app-secret");

            assertThat(textBody()).isEqualTo("You have a new approval request.\n\nAnswer: " + FORM_URL);
        }
    }

    @Test
    void testRestrictedMessageForOtherPlacesHasOnlyThePageLinkAndNeedsNoSecret() throws Exception {
        Map<String, Object> approval = Map.of(
            "inputs", List.of(), ApprovalChannelFunction.RESUME_ID, RESUME_ID);

        for (String place : List.of("TELEGRAM", "BYTECHEF")) {
            for (String appSecret : Arrays.asList(null, "app-secret")) {
                perform(restricted(approval, place), appSecret);

                assertThat(textBody())
                    .isEqualTo("You have a new approval request.\n\nReview and respond: " + FORM_URL);
            }
        }
    }

    private static Parameters restricted(Map<String, Object> inputParameters, String... places) {
        Map<String, Object> parameters = new HashMap<>(inputParameters);

        parameters.put("to", "+15550001");
        parameters.put(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true);
        parameters.put(ApprovalChannelFunction.RESPONDENT_PLACES, List.of(places));

        return MockParametersFactory.create(parameters);
    }

    @SuppressWarnings("unchecked")
    private String textBody() {
        Map<String, String> text = (Map<String, String>) bodyContent().get("text");

        return text.get("body");
    }

    @Test
    void testLongRestrictedMessageFitsAMessageWithButtons() throws Exception {
        perform(
            inputParameters(
                Map.of(
                    ApprovalChannelFunction.RESUME_ID, RESUME_ID, ApprovalChannelFunction.RESPONDENTS_RESTRICTED,
                    true, ApprovalChannelFunction.RESPONDENT_PLACES, WHATSAPP_PLACES,
                    ApprovalChannelFunction.FORM_TITLE, "title ".repeat(100),
                    ApprovalChannelFunction.FORM_DESCRIPTION, "word ".repeat(1000),
                    ApprovalChannelFunction.EXPIRES_AT, "2026-12-31T23:59:59.123456789Z")),
            "app-secret");

        assertThat(interactiveText()).hasSizeLessThanOrEqualTo(1024)
            .contains("This request is shortened.")
            .endsWith("Answer on a page instead: " + FORM_URL);
    }

    @SuppressWarnings("unchecked")
    private String interactiveText() {
        Map<String, ?> interactive = (Map<String, ?>) bodyContent().get("interactive");
        Map<String, String> body = (Map<String, String>) interactive.get("body");

        return body.get("text");
    }

    private static Parameters withInput(String requestKind) {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("to", "+15550001");
        parameters.put(
            "inputs",
            List.of(Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false)));

        if (requestKind != null) {
            parameters.put(ApprovalChannelFunction.REQUEST_KIND, requestKind);
        }

        return MockParametersFactory.create(parameters);
    }
}
