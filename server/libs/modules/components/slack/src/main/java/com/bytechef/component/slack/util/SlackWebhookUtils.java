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

import static com.bytechef.component.slack.constant.SlackConstants.CHALLENGE;
import static com.bytechef.component.slack.constant.SlackConstants.SIGNING_SECRET;
import static com.bytechef.component.slack.constant.SlackConstants.TYPE;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class SlackWebhookUtils {

    private static final Logger log = LoggerFactory.getLogger(SlackWebhookUtils.class);

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final long MAX_REQUEST_AGE_SECONDS = 300;
    private static final String SIGNATURE_HEADER = "X-Slack-Signature";
    private static final String SIGNATURE_VERSION = "v0";
    private static final String TIMESTAMP_HEADER = "X-Slack-Request-Timestamp";
    private static final String URL_VERIFICATION = "url_verification";

    private SlackWebhookUtils() {
    }

    public static WebhookValidateResponse validate(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        @Nullable WebhookBody body, WebhookMethod method, TriggerContext context) {

        String signingSecret = connectionParameters.getString(SIGNING_SECRET);
        String rawContent = body == null ? "" : Objects.requireNonNullElse(body.getRawContent(), "");

        if (StringUtils.isBlank(signingSecret)) {
            log.warn(
                "Rejected a Slack webhook call because the connection has no Signing Secret. Copy it from the Slack " +
                    "app's Basic Information page into the connection");

            return WebhookValidateResponse.unauthorized();
        }

        if (!isSignatureValid(headers, rawContent, signingSecret)) {
            log.warn(
                "Rejected a Slack webhook call because its signature does not match. Check that the connection's " +
                    "Signing Secret belongs to the Slack app that sends the events");

            return WebhookValidateResponse.unauthorized();
        }

        Object content = body == null ? null : body.getContent();

        if (content instanceof Map<?, ?> contentMap && URL_VERIFICATION.equals(contentMap.get(TYPE))) {
            return new WebhookValidateResponse(
                contentMap.get(CHALLENGE), Map.of("Content-Type", List.of("text/plain")), 200, true);
        }

        return WebhookValidateResponse.ok();
    }

    private static String calculateSignature(String content, String signingSecret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);

            mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Failed to calculate the Slack request signature", exception);
        }
    }

    private static boolean isSignatureValid(HttpHeaders headers, String rawContent, String signingSecret) {
        Optional<String> signature = headers.firstValue(SIGNATURE_HEADER);
        Optional<String> timestamp = headers.firstValue(TIMESTAMP_HEADER);

        if (signature.isEmpty() || timestamp.isEmpty() || !isTimestampRecent(timestamp.get())) {
            return false;
        }

        String expectedSignature = SIGNATURE_VERSION + "=" + calculateSignature(
            SIGNATURE_VERSION + ":" + timestamp.get() + ":" + rawContent, signingSecret);
        String actualSignature = signature.get();

        return MessageDigest.isEqual(
            expectedSignature.getBytes(StandardCharsets.UTF_8), actualSignature.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isTimestampRecent(String timestamp) {
        if (!NumberUtils.isDigits(timestamp)) {
            return false;
        }

        long requestTime = NumberUtils.toLong(timestamp);
        Instant now = Instant.now();

        return Math.abs(now.getEpochSecond() - requestTime) <= MAX_REQUEST_AGE_SECONDS;
    }
}
