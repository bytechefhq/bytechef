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

package com.bytechef.component.email.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Escaper;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Transport;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
class EmailApprovalChannelTest {

    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final List<Map<String, Object>> ONE_INPUT = List.of(
        Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false));

    private String formUrl = FORM_URL;
    private boolean restricted;

    @Test
    void testFormLinkSaysAnswer() throws Exception {
        assertThat(send("FORM", ONE_INPUT)).contains(">Answer</a>")
            .doesNotContain("Open Approval Form");
    }

    @Test
    void testQuestionWithoutAPublicUrlSaysTheLinkToAnswerIsUnavailable() throws Exception {
        formUrl = null;

        assertThat(send("QUESTION", ONE_INPUT))
            .contains("<p>The link to answer is unavailable because no public URL is configured.</p>")
            .doesNotContain("approval form link");
    }

    @Test
    void testApprovalWithoutAPublicUrlKeepsItsText() throws Exception {
        formUrl = null;

        assertThat(send(null, ONE_INPUT))
            .contains("<p>The approval form link is unavailable because no public URL is configured.</p>");
    }

    @Test
    void testQuestionLinkSaysAnswer() throws Exception {
        assertThat(send("QUESTION", ONE_INPUT)).contains(">Answer</a>")
            .doesNotContain("Open Approval Form");
    }

    @Test
    void testApprovalWithInputsStillSaysOpenApprovalForm() throws Exception {
        assertThat(send(null, ONE_INPUT)).contains(">Open Approval Form</a>")
            .doesNotContain(">Answer</a>");
    }

    @Test
    void testFormWithoutInputsHasTheAnswerLinkAndNoApprovalLinks() throws Exception {
        assertThat(send("FORM", List.of())).contains(">Answer</a>")
            .doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testApprovalWithoutInputsStillHasBothLinks() throws Exception {
        assertThat(send(null, List.of())).contains(">Approve</a>")
            .contains(">Discard</a>");
    }

    @Test
    void testApprovalWithoutAListKeepsItsMessage() throws Exception {
        assertThat(send(null, List.of())).isEqualTo(
            "<p>Send the report</p><p><a href=\"" + FORM_URL + "?approved=true\">Approve</a> | <a href=\"" +
                FORM_URL + "?approved=false\">Discard</a></p>");
    }

    @Test
    void testRestrictedApprovalHasOnlyTheFormLink() throws Exception {
        restricted = true;

        assertThat(send(null, List.of())).isEqualTo(
            "<p>Send the report</p><p><a href=\"" + FORM_URL + "\">Open Approval Form</a></p>");
    }

    @SuppressWarnings("unchecked")
    private String send(String requestKind, List<Map<String, Object>> inputs) throws Exception {
        ClusterElementContext context = mock(ClusterElementContext.class);
        Escaper escaper = mock(Escaper.class);

        when(escaper.escapeHtml(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(context.escaper(any())).thenAnswer(
            invocation -> ((ContextFunction<Escaper, Object>) invocation.getArgument(0)).apply(escaper));

        Map<String, Object> inputParameters = new HashMap<>(
            Map.of(
                "port", 25, "from", "me@example.com", "to", List.of("someone@example.com"), "subject", "Question",
                "inputs", inputs, ApprovalChannelFunction.FORM_DESCRIPTION, "Send the report"));

        if (requestKind != null) {
            inputParameters.put(ApprovalChannelFunction.REQUEST_KIND, requestKind);
        }

        if (restricted) {
            inputParameters.put(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true);
            inputParameters.put(ApprovalChannelFunction.RESPONDENT_PLACES, List.of("SLACK"));
        }

        ApprovalChannelFunction approvalChannelFunction = EmailApprovalChannel.CLUSTER_ELEMENT_DEFINITION
            .getElement();

        ArgumentCaptor<Message> messageArgumentCaptor = ArgumentCaptor.forClass(Message.class);

        try (MockedStatic<Transport> transportMockedStatic = mockStatic(Transport.class)) {
            approvalChannelFunction.apply(
                MockParametersFactory.create(inputParameters),
                MockParametersFactory.create(Map.of("host", "localhost")), formUrl, context);

            transportMockedStatic.verify(() -> Transport.send(messageArgumentCaptor.capture()));
        }

        Multipart multipart = (Multipart) messageArgumentCaptor.getValue()
            .getContent();

        return (String) multipart.getBodyPart(0)
            .getContent();
    }
}
