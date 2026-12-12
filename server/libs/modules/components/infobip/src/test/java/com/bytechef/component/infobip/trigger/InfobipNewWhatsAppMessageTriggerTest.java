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

package com.bytechef.component.infobip.trigger;

import static com.bytechef.component.infobip.constant.InfobipConstants.NUMBER;
import static com.bytechef.component.infobip.constant.InfobipConstants.SIMPLIFIED_OUTPUT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.infobip.util.InfobipUtils;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;

/**
 * @author Monika Kušter
 */
class InfobipNewWhatsAppMessageTriggerTest extends AbstractInfobipTriggerTest {

    @Test
    void testWebhookEnable() {
        infobipUtilsMockedStatic
            .when(() -> InfobipUtils.getWebhookEnableOutput(
                stringArgumentCaptor.capture(), stringArgumentCaptor.capture(), any(),
                stringArgumentCaptor.capture(), triggerContextArgumentCaptor.capture()))
            .thenReturn(mockedWebhookEnableOutput);

        WebhookEnableOutput webhookEnableOutput = InfobipNewWhatsAppMessageTrigger.webhookEnable(
            mockedParameters, mockedParameters, "testWebhookUrl", "workflowExecutionId", mockedTriggerContext);

        assertEquals(mockedWebhookEnableOutput, webhookEnableOutput);
        assertEquals(List.of("123", "WHATSAPP", "testWebhookUrl"), stringArgumentCaptor.getAllValues());
        assertEquals(mockedTriggerContext, triggerContextArgumentCaptor.getValue());
    }

    @Test
    void testWebhookDisable() {
        infobipUtilsMockedStatic
            .when(() -> InfobipUtils.unsubscribeWebhook(stringArgumentCaptor.capture(),
                triggerContextArgumentCaptor.capture()))
            .thenAnswer((Answer<Void>) invocation -> null);

        InfobipNewWhatsAppMessageTrigger.webhookDisable(
            mockedParameters, mockedParameters, mockedParameters, "workflowExecutionId", mockedTriggerContext);

        assertEquals(List.of("abc"), stringArgumentCaptor.getAllValues());
        assertEquals(mockedTriggerContext, triggerContextArgumentCaptor.getValue());
    }

    @Test
    void testDynamicWebhookRequestReturnsTheRawPayloadByDefault() {
        Map<String, Object> payload = getPayload(getTextResult("385915555555", "Hello"));

        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent()).thenReturn(payload);

        assertEquals(
            payload,
            InfobipNewWhatsAppMessageTrigger.dynamicWebhookRequest(
                mockedParameters, null, null, null, webhookBody, null, null, null));
    }

    @Test
    void testDynamicWebhookRequestRecordsTheTimeOfTheSendersMessage() {
        TriggerContext.Data mockedData = mock(TriggerContext.Data.class);
        WebhookBody webhookBody = mock(WebhookBody.class);

        when(mockedTriggerContext.data(any())).thenAnswer(
            invocation -> {
                ContextFunction<TriggerContext.Data, ?> dataFunction = invocation.getArgument(0);

                return dataFunction.apply(mockedData);
            });
        when(webhookBody.getContent())
            .thenReturn(getPayload(Map.of("from", "385915555555", "to", "441134960000", "messageId", "1")));

        InfobipNewWhatsAppMessageTrigger.dynamicWebhookRequest(
            mockedParameters, null, null, null, webhookBody, null, null, mockedTriggerContext);

        verify(mockedData).put(
            eq(TriggerContext.Data.Scope.ACCOUNT), eq("conversation:441134960000:385915555555"), anyMap());
    }

    @Test
    void testDynamicWebhookRequestSimplifiedOutputEmitsOneRequestPerMessage() {
        Object result = simplifiedWebhookRequest(
            getPayload(
                getTextResult("385915555555", "Hello"),
                Map.of(
                    "from", "385916666666", "messageId", "msg-385916666666", "message",
                    Map.of("type", "IMAGE", "url", "https://example.com/a")),
                getTextResult("385917777777", "Second")));

        assertEquals(
            List.of(
                Map.of(
                    "conversationId", "385915555555", "message", "Hello", "attachments", List.of(), "messageId",
                    "msg-385915555555"),
                Map.of(
                    "conversationId", "385916666666", "message", "[image]", "attachments", List.of(), "messageId",
                    "msg-385916666666"),
                Map.of(
                    "conversationId", "385917777777", "message", "Second", "attachments", List.of(), "messageId",
                    "msg-385917777777")),
            result);
    }

    @Test
    void testDynamicWebhookRequestSimplifiedOutputSkipsPayloadWithoutResults() {
        assertEquals(List.of(), simplifiedWebhookRequest(Map.of("messageCount", 0)));
    }

    @SuppressWarnings("unchecked")
    private static Object simplifiedWebhookRequest(Map<String, Object> payload) {
        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent(any(TypeReference.class))).thenReturn(payload);

        return InfobipNewWhatsAppMessageTrigger.dynamicWebhookRequest(
            MockParametersFactory.create(Map.of(NUMBER, "123", SIMPLIFIED_OUTPUT, true)),
            MockParametersFactory.create(Map.of("baseUrl", "abc.api.infobip.com")), null, null, webhookBody, null, null,
            null);
    }

    @SafeVarargs
    private static Map<String, Object> getPayload(Map<String, Object>... results) {
        return Map.of("results", List.of(results), "messageCount", results.length, "pendingMessageCount", 0);
    }

    private static Map<String, Object> getTextResult(String from, String text) {
        return Map.of(
            "from", from, "to", "447860099299", "integrationType", "WHATSAPP", "messageId", "msg-" + from,
            "message", Map.of("text", text, "type", "TEXT"));
    }
}
