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

package com.bytechef.component.infobip.cluster;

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
class InfobipSmsApprovalChannelTest {

    private static final String FORM_URL = "https://example.com/approval/form-path-segment";

    private final ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);
    private final ClusterElementContext context = mock(ClusterElementContext.class);

    @Test
    void testLongDescriptionIsShortenedToFitAMessage() throws Exception {
        Http.Executor executor = mock(Http.Executor.class);
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenReturn(executor);
        when(executor.body(bodyArgumentCaptor.capture())).thenReturn(executor);
        when(executor.configuration(any())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of());

        ApprovalChannelFunction approvalChannelFunction =
            InfobipSmsApprovalChannel.CLUSTER_ELEMENT_DEFINITION.getElement();

        approvalChannelFunction.apply(
            MockParametersFactory.create(
                Map.of(
                    "sender", "ByteChef", "to", "15550002", "inputs", List.of(),
                    ApprovalChannelFunction.FORM_TITLE, "title ".repeat(100),
                    ApprovalChannelFunction.FORM_DESCRIPTION, "word ".repeat(4_000))),
            MockParametersFactory.create(Map.of()), FORM_URL, context);

        assertThat(getText()).hasSizeLessThanOrEqualTo(1_000)
            .contains("This request is shortened. Read all of it before you decide: " + FORM_URL)
            .endsWith("Discard: " + FORM_URL + "?approved=false");
    }

    @SuppressWarnings("unchecked")
    private String getText() {
        Body body = bodyArgumentCaptor.getValue();

        Map<String, ?> content = (Map<String, ?>) body.getContent();

        List<Map<String, ?>> messages = (List<Map<String, ?>>) content.get("messages");

        Map<String, ?> message = messages.getFirst();

        Map<String, String> messageContent = (Map<String, String>) message.get("content");

        return messageContent.get("text");
    }
}
