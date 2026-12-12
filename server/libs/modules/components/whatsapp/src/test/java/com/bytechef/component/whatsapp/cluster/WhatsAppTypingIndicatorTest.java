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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class WhatsAppTypingIndicatorTest {

    @Test
    void testApply() throws Exception {
        ClusterElementContext context = mock(ClusterElementContext.class);
        Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
        Http http = mock(Http.class);

        when(context.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(http.post(anyString())).thenReturn(executor);

        TypingIndicatorFunction typingIndicatorFunction = WhatsAppTypingIndicator.CLUSTER_ELEMENT_DEFINITION
            .getElement();

        Duration refreshInterval = typingIndicatorFunction.apply(
            MockParametersFactory.create(Map.of("messageId", "wamid.1")),
            MockParametersFactory.create(Map.of("phoneNumberId", "1234")), context);

        assertEquals(Duration.ofSeconds(20), refreshInterval);

        ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);

        verify(executor).body(bodyArgumentCaptor.capture());
        verify(http).post("/1234/messages");

        Http.Body body = bodyArgumentCaptor.getValue();

        assertEquals(
            Map.of(
                "messaging_product", "whatsapp", "status", "read", "message_id", "wamid.1", "typing_indicator",
                Map.of("type", "text")),
            body.getContent());
    }
}
