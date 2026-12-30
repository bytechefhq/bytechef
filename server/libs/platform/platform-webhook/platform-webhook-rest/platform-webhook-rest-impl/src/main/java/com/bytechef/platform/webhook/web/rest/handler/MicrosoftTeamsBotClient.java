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

import com.bytechef.platform.botframework.BotFrameworkServiceUrls;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import com.bytechef.platform.connection.domain.Connection;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotClient {

    private static final Logger log = LoggerFactory.getLogger(MicrosoftTeamsBotClient.class);

    private final BotFrameworkTokens botFrameworkTokens;
    private final RestClient restClient;

    @SuppressFBWarnings("EI")
    public MicrosoftTeamsBotClient(BotFrameworkTokens botFrameworkTokens, RestClient restClient) {
        this.botFrameworkTokens = botFrameworkTokens;
        this.restClient = restClient;
    }

    void sendText(String serviceUrl, String conversationId, List<Connection> connections, String text) {
        String failure = toFailure("Could not send a Microsoft Teams message", connections);

        URI uri = toActivitiesUri(serviceUrl, conversationId);

        if (uri == null) {
            log.warn("{}: the request has no usable address of the conversation", failure);

            return;
        }

        try {
            send(HttpMethod.POST, uri, connections, Map.of("type", "message", "text", text), failure);
        } catch (RuntimeException runtimeException) {
            log.warn("{}: {}", failure, MicrosoftTeamsBotCardUpdater.getFailureName(runtimeException));
        }
    }

    boolean updateCard(URI uri, List<Connection> connections, Map<String, Object> card) {
        Map<String, Object> message = Map.of(
            "type", "message", "attachments",
            List.of(
                Map.of("contentType", MicrosoftTeamsBotCardUpdater.CARD_CONTENT_TYPE, "content", card)));

        return send(
            HttpMethod.PUT, uri, connections, message,
            toFailure("Could not update a Microsoft Teams card", connections));
    }

    private boolean send(
        HttpMethod httpMethod, URI uri, List<Connection> connections, Map<String, Object> message, String failure) {

        BotToken botToken = fetchBotToken(toCredentials(connections));

        if (botToken == null) {
            log.warn("{}: no connection gets a token of the bot", failure);

            return false;
        }

        Credentials usedCredentials = botToken.credentials();
        String token = botToken.token();

        int status = exchange(httpMethod, uri, token, message);

        if (status == HttpStatus.UNAUTHORIZED.value() &&
            botFrameworkTokens.invalidateToken(
                usedCredentials.tenantId(), usedCredentials.clientId(), usedCredentials.clientSecret(), token)) {

            status = exchange(httpMethod, uri, getToken(usedCredentials), message);
        }

        if (status < 200 || status > 299) {
            log.warn("{}: status {}", failure, status);

            return false;
        }

        return true;
    }

    private @Nullable BotToken fetchBotToken(Set<Credentials> credentials) {
        for (Credentials candidate : credentials) {
            try {
                return new BotToken(candidate, getToken(candidate));
            } catch (RuntimeException runtimeException) {
                log.warn(
                    "Could not get the token of a Microsoft Teams bot: {}",
                    MicrosoftTeamsBotCardUpdater.getFailureName(runtimeException));
            }
        }

        return null;
    }

    private String getToken(Credentials credentials) {
        return botFrameworkTokens.getToken(
            credentials.tenantId(), credentials.clientId(), credentials.clientSecret());
    }

    private int exchange(HttpMethod httpMethod, URI uri, String token, Map<String, Object> message) {
        return restClient.method(httpMethod)
            .uri(uri)
            .contentType(MediaType.APPLICATION_JSON)
            .headers(httpHeaders -> httpHeaders.setBearerAuth(token))
            .body(message)
            .exchangeForRequiredValue(
                (clientRequest, clientResponse) -> {
                    HttpStatusCode statusCode = clientResponse.getStatusCode();

                    return statusCode.value();
                });
    }

    static String toFailure(String failure, List<Connection> connections) {
        List<Long> connectionIds = connections.stream()
            .map(Connection::getId)
            .toList();

        return failure + " with the connections " + connectionIds;
    }

    private static Set<Credentials> toCredentials(List<Connection> connections) {
        Set<Credentials> credentials = new LinkedHashSet<>();

        for (Connection connection : connections) {
            Map<String, ?> parameters = connection.getParameters();

            String clientId = getString(parameters, "clientId");
            String clientSecret = getString(parameters, "clientSecret");
            String tenantId = getString(parameters, "tenantId");

            if (clientId != null && clientSecret != null && tenantId != null) {
                credentials.add(new Credentials(tenantId, clientId, clientSecret));
            }
        }

        return credentials;
    }

    static @Nullable URI toActivityUri(
        String serviceUrl, @Nullable String conversationId, @Nullable String activityId) {

        URI activitiesUri = toActivitiesUri(serviceUrl, conversationId);
        String activitySegment = toPathSegment(activityId);

        return activitiesUri == null || activitySegment == null
            ? null : URI.create(activitiesUri + "/" + activitySegment);
    }

    private static @Nullable URI toActivitiesUri(String serviceUrl, @Nullable String conversationId) {
        String conversationSegment = toPathSegment(conversationId);

        if (conversationSegment == null || !BotFrameworkServiceUrls.isAllowedForProactiveSend(serviceUrl)) {
            return null;
        }

        return URI.create(
            serviceUrl + (serviceUrl.endsWith("/") ? "" : "/") + "v3/conversations/" + conversationSegment +
                "/activities");
    }

    private static @Nullable String toPathSegment(@Nullable String id) {
        if (id == null || id.equals(".") || id.equals("..")) {
            return null;
        }

        String encodedId = URLEncoder.encode(id, StandardCharsets.UTF_8);

        return encodedId.replace("+", "%20");
    }

    private static @Nullable String getString(Map<String, ?> map, String key) {
        return map.get(key) instanceof String value && !value.isBlank() ? value : null;
    }

    private record BotToken(Credentials credentials, String token) {

        @Override
        public String toString() {
            return "BotToken";
        }
    }

    private record Credentials(String tenantId, String clientId, String clientSecret) {

        @Override
        public String toString() {
            return "Credentials";
        }
    }
}
