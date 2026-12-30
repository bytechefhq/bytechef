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
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * @author Ivica Cardic
 */
final class TelegramBotClient {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotClient.class);

    private final RestClient restClient;

    TelegramBotClient(RestClient restClient) {
        this.restClient = restClient;
    }

    void call(Connection connection, String method, Map<String, Object> body) {
        Map<String, ?> parameters = connection.getParameters();

        Object botToken = parameters.get("botToken");

        if (!(botToken instanceof String botTokenString) || botTokenString.isBlank()) {
            log.warn("Telegram {} call skipped: connection {} has no bot token", method, connection.getId());

            return;
        }

        try {
            restClient.post()
                .uri("https://api.telegram.org/bot" + botTokenString + "/" + method)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientResponseException restClientResponseException) {
            log.warn(
                "Telegram {} call with connection {} failed with status {}", method, connection.getId(),
                restClientResponseException.getStatusCode());
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn(
                "Telegram {} call with connection {} failed: {}", method, connection.getId(), exceptionClass.getName());
        }
    }

    static @Nullable String getResponderName(@Nullable Map<String, ?> from) {
        if (from == null) {
            return null;
        }

        if (from.get("username") instanceof String userName && !userName.isBlank()) {
            return "@" + userName;
        }

        if (!(from.get("first_name") instanceof String firstName)) {
            return null;
        }

        String name = firstName.replaceAll("[\\p{Cntrl}\\s]+", " ")
            .replaceAll("^[@ ]+", "")
            .strip();

        return name.isEmpty() ? null : name;
    }
}
