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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class RocketchatApprovalChannelTest {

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
}
