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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.BodyContentType;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Monika Kušter
 * @author Nikolina Spehar
 */
@ExtendWith(MockContextSetupExtension.class)
class TelegramNewMessageTriggerTest {

    private static final String BOT_TOKEN = "1234567890:token";

    private final ArgumentCaptor<Body> bodyArgumentCaptor = forClass(Body.class);
    private final Parameters connectionParameters = MockParametersFactory.create(Map.of("botToken", BOT_TOKEN));
    private final Object mockedObject = mock(Object.class);
    private final WebhookBody mockedWebhookBody = mock(WebhookBody.class);
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);

    @Test
    void testWebhookEnable(
        TriggerContext mockedContext, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        String webhookUrl = "testWebhookUrl";

        when(mockedHttp.post(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);

        WebhookEnableOutput webhookEnableOutput = TelegramNewMessageTrigger.webhookEnable(
            null, connectionParameters, webhookUrl, "", mockedContext);

        assertEquals(new WebhookEnableOutput(null, null), webhookEnableOutput);
        assertNotNull(httpFunctionArgumentCaptor.getValue());
        assertEquals("/setWebhook", stringArgumentCaptor.getValue());

        ConfigurationBuilder configurationBuilder = configurationBuilderArgumentCaptor.getValue();
        Configuration configuration = configurationBuilder.build();

        assertEquals(ResponseType.JSON, configuration.getResponseType());
        assertEquals(
            Body.of(
                Map.of(
                    "url", webhookUrl, "allowed_updates", List.of("message", "callback_query"), "secret_token",
                    TelegramNewMessageTrigger.getSecretToken(BOT_TOKEN)),
                BodyContentType.JSON),
            bodyArgumentCaptor.getValue());
    }

    @Test
    void testWebhookDisable(
        TriggerContext mockedContext, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor) {

        when(mockedHttp.delete(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);

        TelegramNewMessageTrigger.webhookDisable(
            null, null, null, "", mockedContext);

        assertEquals("/deleteWebhook", stringArgumentCaptor.getValue());
        assertNotNull(httpFunctionArgumentCaptor.getValue());
    }

    @Test
    void testWebhookRequest() {
        when(mockedWebhookBody.getContent())
            .thenReturn(mockedObject);

        Object result = TelegramNewMessageTrigger.webhookRequest(
            MockParametersFactory.create(Map.of()), null, null, null, mockedWebhookBody, null, null, null);

        assertEquals(mockedObject, result);
    }

    @Test
    void testAButtonPressStartsNoRun() {
        when(mockedWebhookBody.getContent()).thenReturn(Map.of("update_id", 1, "callback_query", Map.of("id", "1")));

        for (Map<String, Object> inputParameters : List.<Map<String, Object>>of(
            Map.of(), Map.of("textMessagesOnly", true), Map.of("downloadAttachments", true))) {

            Object result = TelegramNewMessageTrigger.webhookRequest(
                MockParametersFactory.create(inputParameters), null, null, null, mockedWebhookBody, null, null, null);

            assertEquals(List.of(), result);
        }
    }

    @Test
    void testTheSecretTokenIsTheOneThePlatformExpects() {
        assertEquals(
            "0673018e40d9f6a2b0f10d9a50c6b863ed087cfd67136959d7a9cc2c457651dc",
            TelegramNewMessageTrigger.getSecretToken(BOT_TOKEN));
    }

    @Test
    void testWebhookRequestTextMessagesOnlyPassesTextMessage() {
        Map<String, Object> content = Map.of(
            "update_id", 1, "message", Map.of("chat", Map.of("id", 42), "text", "Hello"));

        assertEquals(List.of(content), textMessagesOnlyWebhookRequest(content));
    }

    @Test
    void testWebhookRequestTextMessagesOnlyUsesCaptionAsText() {
        Object result = textMessagesOnlyWebhookRequest(
            Map.of(
                "update_id", 1,
                "message", Map.of("chat", Map.of("id", 42), "caption", "Look at this", "photo", List.of())));

        assertEquals(
            List.of(
                Map.of(
                    "update_id", 1,
                    "message", Map.of(
                        "chat", Map.of("id", 42), "caption", "Look at this", "photo", List.of(), "text",
                        "Look at this"))),
            result);
    }

    @Test
    void testWebhookRequestTextMessagesOnlySkipsMessageWithoutText() {
        Object result = textMessagesOnlyWebhookRequest(
            Map.of("update_id", 1, "message", Map.of("chat", Map.of("id", 42), "sticker", Map.of("emoji", "x"))));

        assertEquals(List.of(), result);
    }

    @Test
    void testWebhookValidateAcceptsTheSecretTokenOfTheBot() {
        assertEquals(200, validate(TelegramNewMessageTrigger.getSecretToken(BOT_TOKEN)).status());
    }

    @Test
    void testWebhookValidateRejectsAMissingOrWrongSecretToken() {
        assertEquals(401, validate(null).status());
        assertEquals(401, validate(TelegramNewMessageTrigger.getSecretToken("other:token")).status());
    }

    @Test
    void testSecretTokenUsesOnlyCharactersTelegramAllows() {
        String secretToken = TelegramNewMessageTrigger.getSecretToken(BOT_TOKEN);

        assertTrue(secretToken.matches("[A-Za-z0-9_-]{1,256}"));
    }

    private WebhookValidateResponse validate(String secretToken) {
        HttpHeaders httpHeaders = mock(HttpHeaders.class);

        when(httpHeaders.firstValue("X-Telegram-Bot-Api-Secret-Token"))
            .thenReturn(Optional.ofNullable(secretToken));

        return TelegramNewMessageTrigger.webhookValidate(
            null, connectionParameters, httpHeaders, mock(HttpParameters.class), mockedWebhookBody,
            WebhookMethod.POST, null);
    }

    @SuppressWarnings("unchecked")
    private Object textMessagesOnlyWebhookRequest(Map<String, Object> content) {
        when(mockedWebhookBody.getContent(any(TypeReference.class)))
            .thenReturn(content);

        return TelegramNewMessageTrigger.webhookRequest(
            MockParametersFactory.create(Map.of("textMessagesOnly", true)), null, null, null, mockedWebhookBody, null,
            null, null);
    }
}
