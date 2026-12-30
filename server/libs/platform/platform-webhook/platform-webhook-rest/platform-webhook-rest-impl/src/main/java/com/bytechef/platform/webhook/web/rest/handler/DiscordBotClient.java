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
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * @author Ivica Cardic
 */
final class DiscordBotClient {

    private static final Logger log = LoggerFactory.getLogger(DiscordBotClient.class);

    private final RestClient restClient;

    DiscordBotClient(RestClient restClient) {
        this.restClient = restClient;
    }

    void editMessage(Connection connection, String channelId, String messageId, Map<String, Object> body) {
        call(connection, HttpMethod.PATCH, "/channels/" + channelId + "/messages/" + messageId, body);
    }

    void sendMessage(Connection connection, String channelId, Map<String, Object> body) {
        call(connection, HttpMethod.POST, "/channels/" + channelId + "/messages", body);
    }

    private void call(Connection connection, HttpMethod httpMethod, String path, Map<String, Object> body) {
        Map<String, ?> parameters = connection.getParameters();

        if (!(parameters.get(DiscordBot.TOKEN) instanceof String token) || token.isBlank()) {
            log.warn("Discord {} call skipped: connection {} has no bot token", httpMethod, connection.getId());

            return;
        }

        try {
            restClient.method(httpMethod)
                .uri(path)
                .header(HttpHeaders.AUTHORIZATION, "Bot " + token.strip())
                .body(body)
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientResponseException restClientResponseException) {
            log.warn(
                "Discord {} call with connection {} failed with status {}", httpMethod, connection.getId(),
                restClientResponseException.getStatusCode());
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn(
                "Discord {} call with connection {} failed: {}", httpMethod, connection.getId(),
                exceptionClass.getName());
        }
    }
}
