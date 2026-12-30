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

package com.bytechef.platform.discord.gateway.client;

import com.bytechef.platform.discord.gateway.exception.DiscordRestException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public final class DiscordRestClient {

    public static final URI BASE_URI = URI.create("https://discord.com/api/v10");

    private static final int MESSAGE_CONTENT_FLAGS = (1 << 18) | (1 << 19);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final int THREAD_ALREADY_CREATED = 160004;
    private static final String USER_AGENT = "DiscordBot (https://www.bytechef.io, 1.0)";

    private final URI baseUri;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Duration requestTimeout;

    public DiscordRestClient(URI baseUri, HttpClient httpClient, ObjectMapper objectMapper) {
        this(baseUri, httpClient, objectMapper, REQUEST_TIMEOUT);
    }

    @SuppressFBWarnings("EI")
    DiscordRestClient(URI baseUri, HttpClient httpClient, ObjectMapper objectMapper, Duration requestTimeout) {
        this.baseUri = baseUri;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.requestTimeout = requestTimeout;
    }

    public void answerInteraction(String interactionId, String interactionToken, Map<String, Object> answer) {
        HttpRequest.Builder builder = createRequest(
            "/interactions/%s/%s/callback".formatted(interactionId, interactionToken));

        builder.header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(objectMapper.writeValueAsString(answer)));

        send(builder.build());
    }

    public String createThread(String token, String channelId, String messageId, String name) {
        HttpRequest.Builder builder = createRequest(
            token, "/channels/%s/messages/%s/threads".formatted(channelId, messageId));

        builder.header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(objectMapper.writeValueAsString(Map.of("name", name))));

        try {
            return getText(send(builder.build()), "id");
        } catch (DiscordRestException exception) {
            if (exception.getCode() == THREAD_ALREADY_CREATED) {
                return messageId;
            }

            throw exception;
        }
    }

    public DiscordApplication getApplication(String token) {
        JsonNode jsonNode = get(token, "/applications/@me");

        int flags = jsonNode.path("flags")
            .asInt(0);

        return new DiscordApplication(getText(jsonNode, "id"), (flags & MESSAGE_CONTENT_FLAGS) != 0);
    }

    public int getChannelType(String token, String channelId) {
        JsonNode jsonNode = get(token, "/channels/" + channelId);

        return jsonNode.path("type")
            .asInt(-1);
    }

    public DiscordGatewayInfo getGateway(String token) {
        JsonNode jsonNode = get(token, "/gateway/bot");
        JsonNode limitJsonNode = jsonNode.path("session_start_limit");

        int remaining = limitJsonNode.path("remaining")
            .asInt(0);
        long resetAfter = limitJsonNode.path("reset_after")
            .asLong(0);

        return new DiscordGatewayInfo(getText(jsonNode, "url"), remaining, Duration.ofMillis(resetAfter));
    }

    public @Nullable String getOwnerId(String token, String channelId) {
        JsonNode jsonNode = get(token, "/channels/" + channelId);

        return jsonNode.path("owner_id")
            .asString(null);
    }

    private HttpRequest.Builder createRequest(String token, String path) {
        return createRequest(path).header("Authorization", "Bot " + token);
    }

    private HttpRequest.Builder createRequest(String path) {
        return HttpRequest.newBuilder(URI.create(baseUri + path))
            .header("User-Agent", USER_AGENT)
            .timeout(requestTimeout);
    }

    private JsonNode get(String token, String path) {
        HttpRequest.Builder builder = createRequest(token, path);

        return send(builder.build());
    }

    private static String getText(JsonNode jsonNode, String name) {
        return jsonNode.required(name)
            .asString();
    }

    private JsonNode readBody(int status, String body) {
        try {
            return objectMapper.readTree(body);
        } catch (JacksonException exception) {
            if (status >= 400) {
                return objectMapper.createObjectNode();
            }

            throw new DiscordRestException(exception);
        }
    }

    private JsonNode send(HttpRequest httpRequest) {
        CompletableFuture<HttpResponse<String>> future = httpClient.sendAsync(httpRequest, BodyHandlers.ofString());

        try {
            HttpResponse<String> httpResponse = future.get(requestTimeout.toMillis(), TimeUnit.MILLISECONDS);

            int status = httpResponse.statusCode();

            JsonNode jsonNode = readBody(status, httpResponse.body());

            if (status >= 400) {
                throw toException(status, jsonNode);
            }

            return jsonNode;
        } catch (ExecutionException | TimeoutException exception) {
            future.cancel(true);

            throw new DiscordRestException(exception);
        } catch (InterruptedException exception) {
            future.cancel(true);

            Thread thread = Thread.currentThread();

            thread.interrupt();

            throw new DiscordRestException(exception);
        }
    }

    private static DiscordRestException toException(int status, JsonNode jsonNode) {
        int code = jsonNode.path("code")
            .asInt(0);
        double retryAfter = jsonNode.path("retry_after")
            .asDouble(0);

        return new DiscordRestException(
            status, code, retryAfter > 0 ? Duration.ofMillis(Math.round(retryAfter * 1000)) : null);
    }
}
