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
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotCardUpdater {

    static final String CARD_CONTENT_TYPE = "application/vnd.microsoft.card.adaptive";

    private static final int MAX_CONCURRENT_UPDATES = 10;
    private static final int MAX_RESOLVED_CARDS = 1000;
    private static final int MAX_UPDATE_WAIT_SECONDS = 60;
    private static final Duration RESOLVED_CARD_LIFETIME = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(MicrosoftTeamsBotCardUpdater.class);

    private final BotFrameworkTokens botFrameworkTokens;
    private final Clock clock;
    private final SequencedMap<URI, Instant> resolvedCards = new LinkedHashMap<>();
    private final RestClient restClient;
    private final Executor updateExecutor;
    private final Semaphore updateSemaphore = new Semaphore(MAX_CONCURRENT_UPDATES);

    MicrosoftTeamsBotCardUpdater(
        BotFrameworkTokens botFrameworkTokens, Clock clock, RestClient restClient, Executor updateExecutor) {

        this.botFrameworkTokens = botFrameworkTokens;
        this.clock = clock;
        this.restClient = restClient;
        this.updateExecutor = updateExecutor;
    }

    void scheduleUpdate(
        String serviceUrl, @Nullable String conversationId, @Nullable String activityId, List<Connection> connections,
        Map<String, Object> card, boolean resolved) {

        URI uri = toActivityUri(serviceUrl, conversationId, activityId);

        if (uri == null) {
            log.warn("Could not update a Microsoft Teams card: the request has no usable address of the message");

            return;
        }

        Set<Credentials> credentials = toCredentials(connections);

        if (resolved) {
            rememberResolvedCard(uri);
        }

        try {
            updateExecutor.execute(() -> {
                if (!update(uri, credentials, card, resolved) && resolved) {
                    forgetResolvedCard(uri);
                }
            });
        } catch (RejectedExecutionException rejectedExecutionException) {
            if (resolved) {
                forgetResolvedCard(uri);
            }

            log.warn("Could not update a Microsoft Teams card: {}", getFailureName(rejectedExecutionException));
        }
    }

    private void rememberResolvedCard(URI uri) {
        Instant now = clock.instant();

        synchronized (resolvedCards) {
            Collection<Instant> expirations = resolvedCards.values();

            expirations.removeIf(expiration -> !expiration.isAfter(now));

            resolvedCards.remove(uri);

            if (resolvedCards.size() >= MAX_RESOLVED_CARDS) {
                resolvedCards.pollFirstEntry();
            }

            resolvedCards.put(uri, now.plus(RESOLVED_CARD_LIFETIME));
        }
    }

    private void forgetResolvedCard(URI uri) {
        synchronized (resolvedCards) {
            resolvedCards.remove(uri);
        }
    }

    private boolean isResolvedCard(URI uri) {
        Instant now = clock.instant();

        synchronized (resolvedCards) {
            Instant expiration = resolvedCards.get(uri);

            return expiration != null && expiration.isAfter(now);
        }
    }

    private boolean update(URI uri, Set<Credentials> credentials, Map<String, Object> card, boolean resolved) {
        boolean acquired = false;

        try {
            acquired = updateSemaphore.tryAcquire(MAX_UPDATE_WAIT_SECONDS, TimeUnit.SECONDS);

            if (acquired) {
                return !resolved && isResolvedCard(uri) || sendUpdate(uri, credentials, card);
            }

            log.warn("Could not update a Microsoft Teams card: too many updates are in progress");
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();
        } catch (RuntimeException runtimeException) {
            log.warn("Could not update a Microsoft Teams card: {}", getFailureName(runtimeException));
        } finally {
            if (acquired) {
                updateSemaphore.release();
            }
        }

        return false;
    }

    private boolean sendUpdate(URI uri, Set<Credentials> credentials, Map<String, Object> card) {
        BotToken botToken = fetchBotToken(credentials);

        if (botToken == null) {
            log.warn("Could not update a Microsoft Teams card: no connection gets a token of the bot");

            return false;
        }

        Credentials usedCredentials = botToken.credentials();
        String token = botToken.token();

        int status = putCard(uri, token, card);

        if (status == HttpStatus.UNAUTHORIZED.value() &&
            botFrameworkTokens.invalidateToken(
                usedCredentials.tenantId(), usedCredentials.clientId(), usedCredentials.clientSecret(), token)) {

            status = putCard(uri, getToken(usedCredentials), card);
        }

        if (status < 200 || status > 299) {
            log.warn("Could not update a Microsoft Teams card: status {}", status);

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
                    "Could not get the token of a Microsoft Teams bot: {}", getFailureName(runtimeException));
            }
        }

        return null;
    }

    private String getToken(Credentials credentials) {
        return botFrameworkTokens.getToken(
            credentials.tenantId(), credentials.clientId(), credentials.clientSecret());
    }

    private int putCard(URI uri, String token, Map<String, Object> card) {
        Map<String, Object> message = Map.of(
            "type", "message", "attachments", List.of(Map.of("contentType", CARD_CONTENT_TYPE, "content", card)));

        return restClient.put()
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

    private static @Nullable URI toActivityUri(
        String serviceUrl, @Nullable String conversationId, @Nullable String activityId) {

        String conversationSegment = toPathSegment(conversationId);
        String activitySegment = toPathSegment(activityId);

        if (conversationSegment == null || activitySegment == null ||
            !BotFrameworkServiceUrls.isAllowedForProactiveSend(serviceUrl)) {

            return null;
        }

        return URI.create(
            serviceUrl + (serviceUrl.endsWith("/") ? "" : "/") + "v3/conversations/" + conversationSegment +
                "/activities/" + activitySegment);
    }

    private static @Nullable String toPathSegment(@Nullable String id) {
        if (id == null || id.equals(".") || id.equals("..")) {
            return null;
        }

        String encodedId = URLEncoder.encode(id, StandardCharsets.UTF_8);

        return encodedId.replace("+", "%20");
    }

    static String getFailureName(RuntimeException runtimeException) {
        Throwable cause = runtimeException.getCause();

        Class<? extends Throwable> failureClass = cause == null ? runtimeException.getClass() : cause.getClass();

        return failureClass.getName();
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
