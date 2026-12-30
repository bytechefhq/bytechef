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
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class WhatsAppRequestVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private WhatsAppRequestVerifier() {
    }

    static boolean isSentTo(Connection connection, @Nullable String phoneNumberId) {
        Map<String, ?> parameters = connection.getParameters();

        return Objects.equals(parameters.get("phoneNumberId"), phoneNumberId);
    }

    static boolean isSigned(Connection connection, String rawBody, @Nullable String signature) {
        Map<String, ?> parameters = connection.getParameters();

        if (signature == null || !(parameters.get("appSecret") instanceof String appSecret) || appSecret.isBlank()) {
            return false;
        }

        String expectedSignature = "sha256=" + calculateSignature(appSecret, rawBody);

        return MessageDigest.isEqual(
            expectedSignature.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
    }

    private static String calculateSignature(String appSecret, String rawBody) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);

            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Unable to compute the WhatsApp request signature", exception);
        }
    }
}
