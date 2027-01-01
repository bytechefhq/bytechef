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
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * @author Ivica Cardic
 */
final class WhatsAppGraphClient {

    private static final String GRAPH_API_URL = "https://graph.facebook.com/v25.0/";

    private static final Logger log = LoggerFactory.getLogger(WhatsAppGraphClient.class);

    private static final Pattern USER_ID_PATTERN = Pattern.compile("[A-Z]{2}\\.[A-Za-z0-9.]+");

    private final RestClient restClient;

    WhatsAppGraphClient(RestClient restClient) {
        this.restClient = restClient;
    }

    void sendText(Connection connection, @Nullable String recipient, String text) {
        Map<String, ?> parameters = connection.getParameters();

        Object accessToken = parameters.get("systemUserAccessToken");
        Object phoneNumberId = parameters.get("phoneNumberId");

        if (!(accessToken instanceof String accessTokenString) || accessTokenString.isBlank() ||
            !(phoneNumberId instanceof String phoneNumberIdString) || phoneNumberIdString.isBlank() ||
            recipient == null) {

            log.warn(
                "Could not reply in WhatsApp: the connection {} or the callback lacks reply details",
                connection.getId());

            return;
        }

        try {
            restClient.post()
                .uri(GRAPH_API_URL + phoneNumberIdString + "/messages")
                .header("Authorization", "Bearer " + accessTokenString)
                .body(
                    Map.of(
                        "messaging_product", "whatsapp", "recipient_type", "individual",
                        isUserId(recipient) ? "recipient" : "to", recipient,
                        "type", "text", "text", Map.of("body", text)))
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientResponseException restClientResponseException) {
            log.warn(
                "Could not reply in WhatsApp with the connection {}; Graph answered {}", connection.getId(),
                restClientResponseException.getStatusCode());
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn(
                "Could not reply in WhatsApp with the connection {}: {}", connection.getId(),
                exceptionClass.getName());
        }
    }

    private static boolean isUserId(String recipient) {
        Matcher matcher = USER_ID_PATTERN.matcher(recipient);

        return matcher.matches();
    }
}
