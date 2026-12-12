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

package com.bytechef.component.rocketchat.trigger;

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
class RocketchatNewMessageTriggerAttachmentsTest {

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
    void testAFileWithoutTextFires() {
        when(response.getBody(any(TypeReference.class))).thenReturn(
            Map.of(
                "message", Map.of(
                    "files", List.of(
                        Map.of("_id", "f1", "name", "my file.pdf", "type", "application/pdf"),
                        Map.of("_id", "f2", "name", "thumb-my file.pdf")))));

        List<?> requests = webhookRequest(Map.of("channel_id", "r1", "message_id", "m1", "text", ""));

        assertEquals(
            List.of(
                Map.of(
                    "channel_id", "r1", "message_id", "m1", "text", "[file: my file.pdf]", "tmid", "", "attachments",
                    List.of(fileEntry))),
            requests);
        verify(http).get("https://acme.rocket.chat/file-upload/f1/my%20file.pdf");
    }

    @Test
    void testAMessageWithoutTextAndFilesDoesNotFire() {
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of("message", Map.of()));

        assertEquals(List.of(), webhookRequest(Map.of("channel_id", "r1", "message_id", "m1", "text", "")));
    }

    private List<?> webhookRequest(Map<String, Object> content) {
        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent(any(TypeReference.class))).thenReturn(content);

        Object result = RocketchatNewMessageTrigger.webhookRequest(
            MockParametersFactory.create(Map.of("downloadAttachments", true, "textMessagesOnly", true)),
            MockParametersFactory.create(Map.of("domain", "acme")), null, null, webhookBody, null, null,
            triggerContext);

        return assertInstanceOf(List.class, result);
    }
}
