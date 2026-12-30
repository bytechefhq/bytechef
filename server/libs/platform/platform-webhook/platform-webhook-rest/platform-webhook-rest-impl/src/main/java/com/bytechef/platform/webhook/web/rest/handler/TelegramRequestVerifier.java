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

package com.bytechef.platform.webhook.web.rest.handler;

import com.bytechef.platform.connection.domain.Connection;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class TelegramRequestVerifier {

    private static final String BOT_TOKEN = "botToken";
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String TRIGGER_SECRET_TOKEN_LABEL = "bytechef-telegram-webhook";
    private static final String WEBHOOK_SECRET_TOKEN = "webhookSecretToken";

    private TelegramRequestVerifier() {
    }

    static String getTriggerSecretToken(String botToken) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);

            mac.init(new SecretKeySpec(botToken.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(TRIGGER_SECRET_TOKEN_LABEL.getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Failed to derive the Telegram webhook secret token", exception);
        }
    }

    static boolean isSentToInteractivityUrl(Connection connection, @Nullable String secretTokenHeader) {
        String webhookSecretToken = fetchParameter(connection, WEBHOOK_SECRET_TOKEN);

        return webhookSecretToken != null && isEqual(webhookSecretToken, secretTokenHeader);
    }

    static boolean isSentToTrigger(Connection connection, @Nullable String secretTokenHeader) {
        String botToken = fetchParameter(connection, BOT_TOKEN);

        return botToken != null && isEqual(getTriggerSecretToken(botToken), secretTokenHeader);
    }

    private static @Nullable String fetchParameter(Connection connection, String name) {
        Map<String, ?> parameters = connection.getParameters();

        return parameters.get(name) instanceof String value && !value.isBlank() ? value : null;
    }

    private static boolean isEqual(String secretToken, @Nullable String secretTokenHeader) {
        return secretTokenHeader != null && MessageDigest.isEqual(
            secretToken.getBytes(StandardCharsets.UTF_8), secretTokenHeader.getBytes(StandardCharsets.UTF_8));
    }
}
