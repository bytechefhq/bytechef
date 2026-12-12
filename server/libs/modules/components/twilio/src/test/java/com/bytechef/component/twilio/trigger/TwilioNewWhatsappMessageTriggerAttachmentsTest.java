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

package com.bytechef.component.twilio.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class TwilioNewWhatsappMessageTriggerAttachmentsTest {

    private final FileEntry fileEntry = mock(FileEntry.class);
    private final Http http = mock(Http.class);
    private final Http.Response response = mock(Http.Response.class);
    private final TriggerContext triggerContext = mock(TriggerContext.class);

    @BeforeEach
    void beforeEach() {
        Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);

        when(triggerContext.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(http.get(anyString())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getStatusCode()).thenReturn(200);
        when(response.getBody(FileEntry.class)).thenReturn(fileEntry);
    }

    @Test
    void testAPhotoWithoutTextFires() {
        List<?> requests = webhookRequest(
            Map.of(
                "Body", "", "From", "whatsapp:+385915555555", "MediaContentType0", "image/jpeg", "MediaUrl0",
                "https://api.twilio.com/media/1", "NumMedia", "1"));

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());

        assertEquals("[image]", request.get("Body"));
        assertEquals(List.of(fileEntry), request.get("attachments"));
        verify(http).get("https://api.twilio.com/media/1");
    }

    @Test
    void testAFileOnAnotherHostIsSkipped() {
        List<?> requests = webhookRequest(
            Map.of(
                "Body", "Look", "From", "whatsapp:+385915555555", "MediaContentType0", "image/jpeg", "MediaUrl0",
                "https://example.com/media/1"));

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());

        assertEquals("Look", request.get("Body"));
        assertEquals(List.of(), request.get("attachments"));
        verify(http, never()).get(anyString());
    }

    @Test
    void testAMessageWithoutTextAndFilesDoesNotFire() {
        assertEquals(List.of(), webhookRequest(Map.of("Body", "", "From", "whatsapp:+385915555555")));
    }

    private List<?> webhookRequest(Map<String, Object> content) {
        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent(any(TypeReference.class))).thenReturn(content);

        Object result = TwilioNewWhatsappMessageTrigger.webhookRequest(
            MockParametersFactory.create(Map.of("downloadAttachments", true, "textMessagesOnly", true)),
            MockParametersFactory.create(Map.of()), null, null, webhookBody, null, null, triggerContext);

        return assertInstanceOf(List.class, result);
    }
}
