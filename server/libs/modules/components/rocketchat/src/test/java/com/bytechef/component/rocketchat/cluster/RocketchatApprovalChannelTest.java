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

package com.bytechef.component.rocketchat.cluster;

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
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class RocketchatApprovalChannelTest {

    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final List<Map<String, Object>> ONE_INPUT = List.of(
        Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false));

    private String formUrl = FORM_URL;

    @Test
    void testEscapeMarkdownNeutralizesLinkSyntax() {
        assertThat(RocketchatApprovalChannel.escapeMarkdown("[Approve here](https://evil.example)"))
            .isEqualTo("\\[Approve here\\]\\(https://evil.example\\)");
    }

    @Test
    void testEscapeMarkdownEscapesBackslashBeforeBrackets() {
        assertThat(RocketchatApprovalChannel.escapeMarkdown("a\\b")).isEqualTo("a\\\\b");
    }

    @Test
    void testEscapeMarkdownLeavesBenignTextUnchanged() {
        assertThat(RocketchatApprovalChannel.escapeMarkdown("Approve the expense report"))
            .isEqualTo("Approve the expense report");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testLongDescriptionIsShortenedToFitOneMessage() throws Exception {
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

        ApprovalChannelFunction approvalChannelFunction = RocketchatApprovalChannel.CLUSTER_ELEMENT_DEFINITION
            .getElement();

        approvalChannelFunction.apply(
            MockParametersFactory.create(
                Map.of(
                    "roomId", "room-1", "inputs", List.of(),
                    ApprovalChannelFunction.FORM_TITLE, "title ".repeat(100),
                    ApprovalChannelFunction.FORM_DESCRIPTION, "(word) ".repeat(4_000))),
            MockParametersFactory.create(Map.of()), formUrl, context);

        assertThat(bodyArgumentCaptor.getAllValues()).hasSize(1);

        Body body = bodyArgumentCaptor.getValue();

        Map<String, ?> content = (Map<String, ?>) body.getContent();

        assertThat((String) content.get("text")).hasSizeLessThanOrEqualTo(5_000)
            .contains("This request is shortened. Read all of it before you decide: " + formUrl)
            .endsWith("[Discard](" + formUrl + "?approved=false)");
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
    void testApprovalWithoutInputsStillHasBothLinks() throws Exception {
        assertThat(send(null, List.of())).contains("Approve")
            .contains("Discard");
    }

    @Test
    void testRestrictedApprovalHasOnlyTheFormLink() throws Exception {
        assertThat(send(null, List.of(), Map.of(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true)))
            .endsWith("[Open Approval Form](" + FORM_URL + ")")
            .doesNotContain("approved=");
    }

    private String send(String requestKind, List<Map<String, Object>> inputs) throws Exception {
        return send(requestKind, inputs, Map.of());
    }

    @SuppressWarnings("unchecked")
    private String send(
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
            Map.of("roomId", "room-1", "inputs", inputs, ApprovalChannelFunction.FORM_DESCRIPTION, "Send the report"));

        inputParameters.putAll(extraParameters);

        if (requestKind != null) {
            inputParameters.put(ApprovalChannelFunction.REQUEST_KIND, requestKind);
        }

        ApprovalChannelFunction approvalChannelFunction =
            RocketchatApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getElement();

        approvalChannelFunction.apply(
            MockParametersFactory.create(inputParameters), MockParametersFactory.create(Map.of()), formUrl, context);

        Body body = bodyArgumentCaptor.getValue();

        Map<String, ?> content = (Map<String, ?>) body.getContent();

        return (String) content.get("text");
    }
}
