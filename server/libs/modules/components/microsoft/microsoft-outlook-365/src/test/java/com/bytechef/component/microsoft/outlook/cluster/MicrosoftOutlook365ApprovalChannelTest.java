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

package com.bytechef.component.microsoft.outlook.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Escaper;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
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
class MicrosoftOutlook365ApprovalChannelTest {

    private static final String FORM_URL = "https://example.com/approval/abc";
    private static final List<Map<String, Object>> ONE_INPUT = List.of(
        Map.of("fieldName", "question_0", "fieldLabel", "Which one?", "fieldType", 6, "required", false));

    private boolean restricted;

    @Test
    void testFormLinkSaysAnswer() {
        assertThat(send("FORM", ONE_INPUT)).contains(">Answer</a>")
            .doesNotContain("Open Approval Form");
    }

    @Test
    void testQuestionAsksToAnswer() {
        assertThat(send("QUESTION", ONE_INPUT)).contains("<p>Answer using the link below:</p>")
            .doesNotContain("Please review and respond");
    }

    @Test
    void testFormAsksToAnswer() {
        assertThat(send("FORM", ONE_INPUT)).contains("<p>Answer using the link below:</p>")
            .doesNotContain("Please review and respond");
    }

    @Test
    void testQuestionLinkSaysAnswer() {
        assertThat(send("QUESTION", ONE_INPUT)).contains(">Answer</a>")
            .doesNotContain("Open Approval Form");
    }

    @Test
    void testApprovalWithInputsStillSaysOpenApprovalForm() {
        assertThat(send(null, ONE_INPUT)).contains(">Open Approval Form</a>")
            .doesNotContain(">Answer</a>");
    }

    @Test
    void testFormWithoutInputsHasTheAnswerLinkAndNoApprovalLinks() {
        assertThat(send("FORM", List.of())).contains(">Answer</a>")
            .doesNotContain("Approve")
            .doesNotContain("Discard");
    }

    @Test
    void testApprovalWithoutInputsStillHasBothLinks() {
        assertThat(send(null, List.of())).contains(">Approve</a>")
            .contains(">Discard</a>");
    }

    @Test
    void testApprovalWithoutAListKeepsItsMessage() {
        assertThat(send(null, List.of())).isEqualTo(
            "<p>Send the report</p><p><a href=\"" + FORM_URL + "?approved=true\">Approve</a> | <a href=\"" +
                FORM_URL + "?approved=false\">Discard</a></p>");
    }

    @Test
    void testRestrictedApprovalHasOnlyTheFormLink() {
        restricted = true;

        assertThat(send(null, List.of())).isEqualTo(
            "<p>Send the report</p><p>Please review and respond using the link below:</p><p><a href=\"" + FORM_URL
                + "\">Open Approval Form</a></p>");
    }

    @SuppressWarnings("unchecked")
    private String send(String requestKind, List<Map<String, Object>> inputs) {
        ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
        ClusterElementContext context = mock(ClusterElementContext.class);
        Http.Executor executor = mock(Http.Executor.class);
        Escaper escaper = mock(Escaper.class);

        when(escaper.escapeHtml(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(context.escaper(any())).thenAnswer(
            invocation -> {
                try {
                    return ((ContextFunction<Escaper, Object>) invocation.getArgument(0)).apply(escaper);
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            });
        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);

        Map<String, Object> inputParameters = new HashMap<>(
            Map.of(
                "from", "me@example.com", "toRecipients", List.of("someone@example.com"), "subject", "Question",
                "inputs", inputs, ApprovalChannelFunction.FORM_DESCRIPTION, "Send the report"));

        if (requestKind != null) {
            inputParameters.put(ApprovalChannelFunction.REQUEST_KIND, requestKind);
        }

        if (restricted) {
            inputParameters.put(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true);
            inputParameters.put(ApprovalChannelFunction.RESPONDENT_PLACES, List.of("SLACK"));
        }

        MicrosoftOutlook365ApprovalChannel.perform(
            MockParametersFactory.create(inputParameters), MockParametersFactory.create(Map.of()), FORM_URL, context);

        Map<String, ?> content = (Map<String, ?>) bodyArgumentCaptor.getValue()
            .getContent();
        Map<String, Object> message = (Map<String, Object>) content.get("message");
        Map<String, Object> body = (Map<String, Object>) message.get("body");

        return (String) body.get("content");
    }
}
