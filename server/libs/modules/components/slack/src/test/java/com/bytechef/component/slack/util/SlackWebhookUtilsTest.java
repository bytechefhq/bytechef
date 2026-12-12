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

package com.bytechef.component.slack.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SlackWebhookUtilsTest {

    private static final String BODY = "{\"type\":\"event_callback\",\"event\":{\"type\":\"message\"}}";
    private static final String SIGNING_SECRET = "signing-secret";

    private final Parameters signedConnectionParameters = MockParametersFactory.create(
        Map.of("signingSecret", SIGNING_SECRET));
    private final Parameters unsignedConnectionParameters = MockParametersFactory.create(Map.of());

    @Test
    void testRequestWithAValidSignatureIsAccepted() {
        String timestamp = getCurrentTimestamp();

        WebhookValidateResponse response = validate(
            signedConnectionParameters, sign(timestamp, BODY), timestamp, BODY, Map.of());

        assertEquals(200, response.status());
        assertFalse(response.ignored());
    }

    @Test
    void testRequestWithAWrongOrMissingSignatureIsRejected() {
        String timestamp = getCurrentTimestamp();

        assertEquals(
            401, validate(signedConnectionParameters, sign(timestamp, BODY + " "), timestamp, BODY, Map.of()).status());
        assertEquals(401, validate(signedConnectionParameters, null, timestamp, BODY, Map.of()).status());
        assertEquals(401, validate(signedConnectionParameters, sign(timestamp, BODY), null, BODY, Map.of()).status());
    }

    @Test
    void testRequestWithAStaleTimestampIsRejected() {
        Instant now = Instant.now();

        String timestamp = String.valueOf(now.getEpochSecond() - 600);

        assertEquals(
            401, validate(signedConnectionParameters, sign(timestamp, BODY), timestamp, BODY, Map.of()).status());
    }

    @Test
    void testRequestIsRejectedWhenTheConnectionHasNoSigningSecret() {
        assertEquals(401, validate(unsignedConnectionParameters, null, null, BODY, Map.of()).status());
    }

    @Test
    void testUrlVerificationIsAnsweredWithoutRunningTheWorkflow() {
        String body = "{\"type\":\"url_verification\",\"challenge\":\"abc\"}";
        String timestamp = getCurrentTimestamp();

        WebhookValidateResponse response = validate(
            signedConnectionParameters, sign(timestamp, body), timestamp, body,
            Map.of("type", "url_verification", "challenge", "abc"));

        assertEquals(200, response.status());
        assertEquals("abc", response.body());
        assertTrue(response.ignored());
    }

    private static String getCurrentTimestamp() {
        Instant now = Instant.now();

        return String.valueOf(now.getEpochSecond());
    }

    private static String sign(String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(SIGNING_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

            HexFormat hexFormat = HexFormat.of();

            return "v0=" + hexFormat.formatHex(
                mac.doFinal(("v0:" + timestamp + ":" + body).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static WebhookValidateResponse validate(
        Parameters connectionParameters, String signature, String timestamp, String rawBody, Object content) {

        HttpHeaders httpHeaders = mock(HttpHeaders.class);
        WebhookBody webhookBody = mock(WebhookBody.class);

        when(httpHeaders.firstValue("X-Slack-Signature")).thenReturn(Optional.ofNullable(signature));
        when(httpHeaders.firstValue("X-Slack-Request-Timestamp")).thenReturn(Optional.ofNullable(timestamp));
        when(webhookBody.getRawContent()).thenReturn(rawBody);
        when(webhookBody.getContent()).thenReturn(content);

        return SlackWebhookUtils.validate(
            null, connectionParameters, httpHeaders, mock(HttpParameters.class), webhookBody, WebhookMethod.POST,
            null);
    }
}
