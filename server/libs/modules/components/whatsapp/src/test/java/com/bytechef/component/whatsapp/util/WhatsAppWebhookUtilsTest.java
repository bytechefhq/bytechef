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

package com.bytechef.component.whatsapp.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockContextSetupExtension.class)
class WhatsAppWebhookUtilsTest {

    private static final String APP_SECRET = "app-secret";
    private static final String DEPLOYED_URL = "https://bytechef.example.com/webhooks/abc";
    private static final String MESSAGE_BODY = "{\"entry\":[{\"changes\":[{\"value\":{\"messages\":[]}}]}]}";
    private static final Map<String, Object> MESSAGE_CONTENT = Map.of(
        "entry",
        List.of(
            Map.of(
                "changes",
                List.of(
                    Map.of("value", Map.of("messages", List.of(Map.of("id", "wamid.1", "from", "385911234567"))))))));
    private static final String OTHER_DEPLOYED_URL = "https://bytechef.example.com/webhooks/other";
    private static final String STATUS_BODY = "{\"entry\":[{\"changes\":[{\"value\":{\"statuses\":[]}}]}]}";
    private static final String TEST_PATH = "/test/environments/1";
    private static final String TEST_URL = DEPLOYED_URL + TEST_PATH;
    private static final String VERIFY_TOKEN = sign("bytechef-webhook-verification:1234");

    private final ArgumentCaptor<Body> bodyArgumentCaptor = forClass(Body.class);
    private final Parameters unsignedConnectionParameters = MockParametersFactory.create(
        Map.of("phoneNumberId", "1234", "systemUserAccessToken", "token"));
    private final Parameters connectionParameters = MockParametersFactory.create(
        Map.of("phoneNumberId", "1234", "systemUserAccessToken", "token", "appSecret", APP_SECRET));
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);

    @Test
    void testEnableOverridesThePhoneNumberCallback(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        stubHttp(mockedResponse, mockedExecutor, mockedHttp, Map.of("id", "1234"));

        WebhookEnableOutput webhookEnableOutput = WhatsAppWebhookUtils.enableWebhook(
            connectionParameters, DEPLOYED_URL, mockedContext);

        assertEquals(Map.of("phoneNumberId", "1234", "webhookUrl", DEPLOYED_URL), webhookEnableOutput.parameters());

        Map<?, ?> webhookConfiguration = getSentWebhookConfiguration(mockedHttp);

        assertEquals(DEPLOYED_URL, webhookConfiguration.get("override_callback_uri"));

        String verifyToken = assertInstanceOf(String.class, webhookConfiguration.get("verify_token"));

        assertEquals(VERIFY_TOKEN, verifyToken);
    }

    @Test
    void testEnableKeepsItsOwnUrlAndReplacesALeftoverTestUrl(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        for (String currentUrl : new String[] {
            DEPLOYED_URL, TEST_URL
        }) {
            stubHttp(mockedResponse, mockedExecutor, mockedHttp, getPhoneNumber(currentUrl));

            WhatsAppWebhookUtils.enableWebhook(connectionParameters, DEPLOYED_URL, mockedContext);

            assertEquals(DEPLOYED_URL, getSentWebhookConfiguration().get("override_callback_uri"));
        }
    }

    @Test
    void testEnableRefusesToTakeTheNumberFromAnotherWorkflow(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        for (String webhookUrl : new String[] {
            DEPLOYED_URL, TEST_URL
        }) {
            stubHttp(mockedResponse, mockedExecutor, mockedHttp, getPhoneNumber(OTHER_DEPLOYED_URL));

            ProviderException providerException = assertThrows(
                ProviderException.class,
                () -> WhatsAppWebhookUtils.enableWebhook(connectionParameters, webhookUrl, mockedContext));

            String message = providerException.getMessage();

            assertTrue(message.contains(OTHER_DEPLOYED_URL));
        }

        verify(mockedHttp, never()).post(anyString());
    }

    @Test
    void testEnableRejectsAUrlThatIsTooLongForMeta(TriggerContext mockedContext, Http mockedHttp) {
        String webhookUrl = "https://bytechef.example.com/webhooks/" + "a".repeat(200);

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> WhatsAppWebhookUtils.enableWebhook(connectionParameters, webhookUrl, mockedContext));

        String message = providerException.getMessage();

        assertTrue(message.contains("200 characters"));
        verify(mockedHttp, never()).get(anyString());
    }

    @Test
    void testDisableClearsOnlyItsOwnUrl(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        stubHttp(mockedResponse, mockedExecutor, mockedHttp, getPhoneNumber(OTHER_DEPLOYED_URL));

        WhatsAppWebhookUtils.disableWebhook(connectionParameters, "1234", DEPLOYED_URL, mockedContext);
        WhatsAppWebhookUtils.disableWebhook(connectionParameters, "1234", null, mockedContext);

        verify(mockedHttp, never()).post(anyString());

        stubHttp(mockedResponse, mockedExecutor, mockedHttp, getPhoneNumber(DEPLOYED_URL));

        WhatsAppWebhookUtils.disableWebhook(connectionParameters, "1234", DEPLOYED_URL, mockedContext);

        assertEquals(Map.of("override_callback_uri", ""), getSentWebhookConfiguration(mockedHttp));
    }

    @Test
    void testEnableReplacesAnotherTestUrlWithATestUrl(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        stubHttp(mockedResponse, mockedExecutor, mockedHttp, getPhoneNumber(OTHER_DEPLOYED_URL + TEST_PATH));

        WhatsAppWebhookUtils.enableWebhook(connectionParameters, TEST_URL, mockedContext);

        assertEquals(TEST_URL, getSentWebhookConfiguration().get("override_callback_uri"));
    }

    @Test
    void testDisableUsesThePhoneNumberTheTriggerWasEnabledWith(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        stubHttp(mockedResponse, mockedExecutor, mockedHttp, getPhoneNumber(DEPLOYED_URL));

        WhatsAppWebhookUtils.disableWebhook(connectionParameters, "9999", DEPLOYED_URL, mockedContext);

        verify(mockedHttp).get("/9999");
        verify(mockedHttp).post("/9999");
    }

    @Test
    void testEnableNeedsTheAppSecret(TriggerContext mockedContext, Http mockedHttp) {
        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> WhatsAppWebhookUtils.enableWebhook(unsignedConnectionParameters, DEPLOYED_URL, mockedContext));

        String message = providerException.getMessage();

        assertTrue(message.contains("App secret"));
        verify(mockedHttp, never()).get(anyString());
    }

    @Test
    void testEnableSubscribesTheAppWhenItIsNotSubscribed(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        Parameters businessConnectionParameters = MockParametersFactory.create(
            Map.of("phoneNumberId", "1234", "appSecret", APP_SECRET, "businessAccountId", "777"));

        stubHttp(mockedResponse, mockedExecutor, mockedHttp, Map.of());

        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(
            Map.of("data", List.of()), Map.of("success", true), Map.of("id", "1234"), Map.of("success", true));

        WhatsAppWebhookUtils.enableWebhook(businessConnectionParameters, DEPLOYED_URL, mockedContext);

        verify(mockedHttp).get("/777/subscribed_apps");
        verify(mockedHttp).post("/777/subscribed_apps");
        verify(mockedHttp).post("/1234");
    }

    @Test
    void testVerificationRequestIsAnsweredWithTheChallenge(TriggerContext mockedContext) {
        WebhookValidateResponse response = validateVerification(
            mockHttpParameters("subscribe", "1158201444", VERIFY_TOKEN), mockedContext);

        assertEquals(200, response.status());
        assertEquals("1158201444", response.body());
        assertEquals("text/plain", response.headers()
            .get("Content-Type")
            .getFirst());
    }

    @Test
    void testVerificationRequestNeedsTheVerifyToken(TriggerContext mockedContext) {
        for (String verifyToken : new String[] {
            "guessed", null
        }) {
            WebhookValidateResponse response = validateVerification(
                mockHttpParameters("subscribe", "1158201444", verifyToken), mockedContext);

            assertEquals(401, response.status());
        }
    }

    @Test
    void testVerificationRequestWithMarkupOrWithoutSubscribeModeIsRejected(TriggerContext mockedContext) {
        for (HttpParameters httpParameters : new HttpParameters[] {
            mockHttpParameters("subscribe", "<script>", VERIFY_TOKEN),
            mockHttpParameters("unsubscribe", "1158201444", VERIFY_TOKEN), mockHttpParameters(null, null, null)
        }) {
            assertEquals(400, validateVerification(httpParameters, mockedContext).status());
        }
    }

    @Test
    void testMessagesNeedAValidSignature(TriggerContext mockedContext) {
        WebhookValidateResponse response = validateMessage(
            connectionParameters, "sha256=" + sign(MESSAGE_BODY), MESSAGE_BODY, MESSAGE_CONTENT, mockedContext);

        assertEquals(200, response.status());
        assertFalse(response.ignored());
        assertEquals(
            401,
            validateMessage(
                connectionParameters, "sha256=" + sign(MESSAGE_BODY + " "), MESSAGE_BODY, MESSAGE_CONTENT,
                mockedContext).status());
        assertEquals(
            401, validateMessage(connectionParameters, null, MESSAGE_BODY, MESSAGE_CONTENT, mockedContext).status());
        assertEquals(
            401,
            validateMessage(
                unsignedConnectionParameters, "sha256=" + sign(MESSAGE_BODY), MESSAGE_BODY, MESSAGE_CONTENT,
                mockedContext).status());
    }

    @Test
    void testDeliveryReceiptsAreAcceptedWithoutRunningTheWorkflow(TriggerContext mockedContext) {
        Map<String, Object> statusContent = getContent(
            "1234",
            Map.of("statuses", List.of(Map.of("id", "wamid.1", "status", "delivered"))));

        WebhookValidateResponse response = validateMessage(
            connectionParameters, "sha256=" + sign(STATUS_BODY), STATUS_BODY, statusContent, mockedContext);

        assertEquals(200, response.status());
        assertTrue(response.ignored());
    }

    @Test
    void testMessagesForAnotherPhoneNumberAreAcceptedWithoutRunningTheWorkflow(TriggerContext mockedContext) {
        WebhookValidateResponse response = validateMessage(
            connectionParameters, "sha256=" + sign(MESSAGE_BODY), MESSAGE_BODY,
            getContent("5678", Map.of("messages", List.of(Map.of("id", "wamid.2", "from", "385911234567")))),
            mockedContext);

        assertEquals(200, response.status());
        assertTrue(response.ignored());
    }

    private static Map<String, Object> getPhoneNumber(String webhookUrl) {
        return Map.of("id", "1234", "webhook_configuration", Map.of("phone_number", webhookUrl));
    }

    private Map<?, ?> getSentWebhookConfiguration() {
        Body body = bodyArgumentCaptor.getValue();

        Map<?, ?> content = assertInstanceOf(Map.class, body.getContent());

        return assertInstanceOf(Map.class, content.get("webhook_configuration"));
    }

    private Map<?, ?> getSentWebhookConfiguration(Http mockedHttp) {
        verify(mockedHttp).post("/1234");

        return getSentWebhookConfiguration();
    }

    private static HttpParameters mockHttpParameters(String mode, String challenge, String verifyToken) {
        HttpParameters httpParameters = mock(HttpParameters.class);

        when(httpParameters.firstValue("hub.mode")).thenReturn(Optional.ofNullable(mode));
        when(httpParameters.firstValue("hub.challenge")).thenReturn(Optional.ofNullable(challenge));
        when(httpParameters.firstValue("hub.verify_token")).thenReturn(Optional.ofNullable(verifyToken));

        return httpParameters;
    }

    private static String sign(String rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(APP_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void stubHttp(
        Response mockedResponse, Executor mockedExecutor, Http mockedHttp, Map<String, Object> phoneNumber) {

        when(mockedHttp.get(stringArgumentCaptor.capture())).thenReturn(mockedExecutor);
        when(mockedHttp.post(stringArgumentCaptor.capture())).thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameter("fields", "webhook_configuration")).thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture())).thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(phoneNumber, Map.of("success", true));
    }

    private WebhookValidateResponse validateVerification(
        HttpParameters httpParameters, TriggerContext triggerContext) {

        return WhatsAppWebhookUtils.validate(
            null, connectionParameters, mock(HttpHeaders.class), httpParameters, null, WebhookMethod.GET,
            triggerContext);
    }

    private static Map<String, Object> getContent(String phoneNumberId, Map<String, Object> value) {
        Map<String, Object> changeValue = new HashMap<>(value);

        changeValue.put("metadata", Map.of("phone_number_id", phoneNumberId));

        return Map.of("entry", List.of(Map.of("changes", List.of(Map.of("value", changeValue)))));
    }

    private static WebhookValidateResponse validateMessage(
        Parameters connectionParameters, String signature, String rawContent, Object content,
        TriggerContext triggerContext) {

        HttpHeaders httpHeaders = mock(HttpHeaders.class);
        WebhookBody webhookBody = mock(WebhookBody.class);

        when(httpHeaders.firstValue("X-Hub-Signature-256")).thenReturn(Optional.ofNullable(signature));
        when(webhookBody.getRawContent()).thenReturn(rawContent);
        when(webhookBody.getContent()).thenReturn(content);

        return WhatsAppWebhookUtils.validate(
            null, connectionParameters, httpHeaders, mock(HttpParameters.class), webhookBody, WebhookMethod.POST,
            triggerContext);
    }
}
