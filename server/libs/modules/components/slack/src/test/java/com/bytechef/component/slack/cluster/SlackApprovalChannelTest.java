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

package com.bytechef.component.slack.cluster;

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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class SlackApprovalChannelTest {

    @Test
    void testEscapeMrkdwnNeutralizesLinkSyntax() {
        assertThat(SlackApprovalChannel.escapeMrkdwn("<https://evil.example|Approve here>"))
            .isEqualTo("&lt;https://evil.example|Approve here&gt;")
            .doesNotContain("<")
            .doesNotContain(">");
    }

    @Test
    void testEscapeMrkdwnEscapesAmpersandBeforeAngleBrackets() {
        assertThat(SlackApprovalChannel.escapeMrkdwn("a & b < c > d")).isEqualTo("a &amp; b &lt; c &gt; d");
    }

    @Test
    void testEscapeMrkdwnLeavesBenignTextUnchanged() {
        assertThat(SlackApprovalChannel.escapeMrkdwn("Approve the expense report"))
            .isEqualTo("Approve the expense report");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testLongDescriptionIsShortenedToFitASection() throws Exception {
        ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
        ClusterElementContext context = mock(ClusterElementContext.class);
        Http.Executor executor = mock(Http.Executor.class);
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of("ok", true));

        ApprovalChannelFunction approvalChannelFunction = SlackApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getElement();

        approvalChannelFunction.apply(
            MockParametersFactory.create(
                Map.of(
                    "channel", "C1", "inputs", List.of(), ApprovalChannelFunction.FORM_DESCRIPTION,
                    "word & ".repeat(1000))),
            MockParametersFactory.create(Map.of("signingSecret", "secret")), "https://example.com/approval/abc",
            context);

        Body body = bodyArgumentCaptor.getValue();

        Map<String, ?> content = (Map<String, ?>) body.getContent();
        List<Map<String, ?>> blocks = (List<Map<String, ?>>) content.get("blocks");
        Map<String, ?> section = blocks.getFirst();
        Map<String, String> text = (Map<String, String>) section.get("text");

        assertThat(text.get("text")).hasSizeLessThanOrEqualTo(3000)
            .contains(
                "This request is shortened. Read all of it before you decide: https://example.com/approval/abc");
    }
}
