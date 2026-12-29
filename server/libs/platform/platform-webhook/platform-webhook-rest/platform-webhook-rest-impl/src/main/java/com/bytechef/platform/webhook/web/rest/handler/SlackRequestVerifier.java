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
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
class SlackRequestVerifier {

    private static final long TIMESTAMP_TOLERANCE_SECONDS = 300;

    private static final Logger log = LoggerFactory.getLogger(SlackRequestVerifier.class);

    private final ConnectionService connectionService;

    @SuppressFBWarnings("EI")
    SlackRequestVerifier(ConnectionService connectionService) {
        this.connectionService = connectionService;
    }

    static @Nullable String fetchBotToken(Connection connection) {
        Object botToken = connection.getParameters()
            .get("access_token");

        return botToken instanceof String botTokenString && !botTokenString.isBlank() ? botTokenString : null;
    }

    static boolean isTimestampFresh(@Nullable String timestamp) {
        if (timestamp == null) {
            return false;
        }

        long timestampSeconds;

        try {
            timestampSeconds = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException numberFormatException) {
            return false;
        }

        Instant now = Instant.now();

        return Math.abs(now.getEpochSecond() - timestampSeconds) <= TIMESTAMP_TOLERANCE_SECONDS;
    }

    Verification verify(String rawBody, String timestamp, String signature) {
        String baseString = "v0:" + timestamp + ":" + rawBody;

        byte[] signatureBytes = signature.getBytes(StandardCharsets.UTF_8);
        boolean enumerationFailed = false;
        List<Connection> verifiedConnections = new ArrayList<>();

        for (PlatformType platformType : PlatformType.values()) {
            try {
                for (Connection connection : connectionService.getConnections("slack", 1, platformType)) {
                    Object signingSecret = connection.getParameters()
                        .get("signingSecret");

                    if (signingSecret instanceof String signingSecretString && !signingSecretString.isBlank()) {
                        String expected = "v0=" + hmacSha256Hex(signingSecretString, baseString);

                        if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signatureBytes)) {
                            verifiedConnections.add(connection);
                        }
                    }
                }
            } catch (Exception exception) {
                log.warn("Could not enumerate {} Slack connections", platformType, exception);

                enumerationFailed = true;
            }
        }

        return new Verification(verifiedConnections, enumerationFailed);
    }

    private static String hmacSha256Hex(String secret, String baseString) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(baseString.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to compute the Slack request signature", exception);
        }
    }

    record Verification(List<Connection> connections, boolean enumerationFailed) {

        Verification {
            connections = List.copyOf(connections);
        }
    }
}
