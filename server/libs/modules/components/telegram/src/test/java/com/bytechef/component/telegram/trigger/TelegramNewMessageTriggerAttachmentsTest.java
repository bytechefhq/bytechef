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

package com.bytechef.component.telegram.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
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
class TelegramNewMessageTriggerAttachmentsTest {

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
    void testADocumentWithoutACaptionFires() {
        when(response.getBody(any(TypeReference.class))).thenReturn(
            Map.of("result", Map.of("file_path", "documents/a.pdf")));

        List<?> requests = webhookRequest(
            Map.of(
                "message", Map.of(
                    "chat", Map.of("id", 42), "document",
                    Map.of("file_id", "f1", "file_name", "a.pdf", "mime_type", "application/pdf"))));

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());
        Map<?, ?> message = assertInstanceOf(Map.class, request.get("message"));

        assertEquals("[document: a.pdf]", message.get("text"));
        assertEquals(List.of(fileEntry), request.get("attachments"));
        verify(http).get("https://api.telegram.org/file/botbot-token/documents/a.pdf");
    }

    @Test
    void testAFileLargerThanTelegramAllowsIsSkipped() {
        List<?> requests = webhookRequest(
            Map.of(
                "message", Map.of(
                    "chat", Map.of("id", 42), "caption", "Look", "video",
                    Map.of("file_id", "f1", "file_size", 21 * 1024 * 1024))));

        Map<?, ?> request = assertInstanceOf(Map.class, requests.getFirst());

        assertEquals(List.of(), request.get("attachments"));
    }

    @Test
    void testAMessageWithoutTextAndFilesDoesNotFire() {
        assertEquals(
            List.of(),
            webhookRequest(Map.of("message", Map.of("chat", Map.of("id", 42), "sticker", Map.of("file_id", "f1")))));
    }

    private List<?> webhookRequest(Map<String, Object> content) {
        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent(any(TypeReference.class))).thenReturn(content);

        Object result = TelegramNewMessageTrigger.webhookRequest(
            MockParametersFactory.create(Map.of("downloadAttachments", true, "textMessagesOnly", true)),
            MockParametersFactory.create(Map.of("botToken", "bot-token")), null, null, webhookBody, null, null,
            triggerContext);

        return assertInstanceOf(List.class, result);
    }
}
