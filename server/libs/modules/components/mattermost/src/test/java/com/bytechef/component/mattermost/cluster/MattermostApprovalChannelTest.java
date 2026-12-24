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

package com.bytechef.component.mattermost.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class MattermostApprovalChannelTest {

    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final List<Map<String, Object>> ONE_INPUT = List.of(
        Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false));

    private String formUrl = FORM_URL;

    @Test
    void testEscapeMarkdownNeutralizesLinkSyntax() {
        assertThat(MattermostApprovalChannel.escapeMarkdown("[Approve here](https://evil.example)"))
            .isEqualTo("\\[Approve here\\]\\(https://evil.example\\)");
    }

    @Test
    void testEscapeMarkdownEscapesBackslashBeforeBrackets() {
        assertThat(MattermostApprovalChannel.escapeMarkdown("a\\b")).isEqualTo("a\\\\b");
    }

    @Test
    void testEscapeMarkdownLeavesBenignTextUnchanged() {
        assertThat(MattermostApprovalChannel.escapeMarkdown("Approve the expense report"))
            .isEqualTo("Approve the expense report");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "signed.resume-token"
    })
    @SuppressWarnings("unchecked")
    void testLongDescriptionIsShortenedToFitAMessage(String resumeId) throws Exception {
        String formUrl = "https://example.com/approval/form-path-segment";
        ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
        ClusterElementContext context = mock(ClusterElementContext.class);
        Http.Executor executor = mock(Http.Executor.class);
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of());

        ApprovalChannelFunction approvalChannelFunction = MattermostApprovalChannel.CLUSTER_ELEMENT_DEFINITION
            .getElement();

        approvalChannelFunction.apply(
            MockParametersFactory.create(
                Map.of(
                    "channel_id", "channel-1", "inputs", List.of(),
                    ApprovalChannelFunction.FORM_TITLE, "title ".repeat(100),
                    ApprovalChannelFunction.FORM_DESCRIPTION, "(word) ".repeat(4_000),
                    ApprovalChannelFunction.PUBLIC_URL, "https://example.com",
                    ApprovalChannelFunction.RESUME_ID, resumeId)),
            MockParametersFactory.create(Map.of()), formUrl, context);

        Body body = bodyArgumentCaptor.getValue();

        Map<String, ?> content = (Map<String, ?>) body.getContent();

        assertThat((String) content.get("message")).hasSizeLessThanOrEqualTo(16_383)
            .contains("This request is shortened. Read all of it before you decide: " + formUrl);
    }

    @Test
    void testFormLinkSaysAnswer() throws Exception {
        assertThat(send("FORM", ONE_INPUT)).endsWith("[Answer](" + FORM_URL + ")")
            .doesNotContain("Open Approval Form");
    }

    @Test
    void testQuestionWithoutAPublicUrlSaysTheLinkToAnswerIsUnavailable() throws Exception {
        formUrl = null;

        assertThat(send("QUESTION", ONE_INPUT))
            .endsWith("\nThe link to answer is unavailable because no public URL is configured.")
            .doesNotContain("approval form link");
    }

    @Test
    void testApprovalWithoutAPublicUrlKeepsItsText() throws Exception {
        formUrl = null;

        assertThat(send(null, ONE_INPUT))
            .endsWith("\nThe approval form link is unavailable because no public URL is configured.");
    }

    @Test
    void testQuestionLinkSaysAnswer() throws Exception {
        assertThat(send("QUESTION", ONE_INPUT)).endsWith("[Answer](" + FORM_URL + ")");
    }

    @Test
    void testApprovalWithInputsStillSaysOpenApprovalForm() throws Exception {
        assertThat(send(null, ONE_INPUT)).endsWith("[Open Approval Form](" + FORM_URL + ")");
    }

    @Test
    void testFormWithoutInputsHasTheAnswerLinkAndNoApprovalLinks() throws Exception {
        assertThat(send("FORM", List.of())).endsWith("[Answer](" + FORM_URL + ")")
            .doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testRestrictedMattermostSendsOnlyTheLink() throws Exception {
        Map<String, ?> restrictedContent = sendContent(
            null, List.of(), Map.of(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true));

        assertThat(restrictedContent.containsKey("props")).isFalse();
        assertThat((String) restrictedContent.get("message")).endsWith("[Open Approval Form](" + FORM_URL + ")")
            .doesNotContain("approved=");

        assertThat(sendContent(null, List.of(), Map.of()).containsKey("props")).isTrue();
    }

    private String send(String requestKind, List<Map<String, Object>> inputs) throws Exception {
        return (String) sendContent(requestKind, inputs, Map.of()).get("message");
    }

    @SuppressWarnings("unchecked")
    private Map<String, ?> sendContent(
        String requestKind, List<Map<String, Object>> inputs, Map<String, Object> extraParameters) throws Exception {

        ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
        ClusterElementContext context = mock(ClusterElementContext.class);
        Http.Executor executor = mock(Http.Executor.class);
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of());

        Map<String, Object> inputParameters = new HashMap<>(
            Map.of("channel_id", "channel-1", "inputs", inputs, ApprovalChannelFunction.FORM_DESCRIPTION,
                "Send the report", ApprovalChannelFunction.PUBLIC_URL, "https://example.com",
                ApprovalChannelFunction.RESUME_ID, "resume-token"));

        inputParameters.putAll(extraParameters);

        if (requestKind != null) {
            inputParameters.put(ApprovalChannelFunction.REQUEST_KIND, requestKind);
        }

        ApprovalChannelFunction approvalChannelFunction =
            MattermostApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getElement();

        approvalChannelFunction.apply(
            MockParametersFactory.create(inputParameters), MockParametersFactory.create(Map.of()), formUrl, context);

        Body body = bodyArgumentCaptor.getValue();

        return (Map<String, ?>) body.getContent();
    }
}
