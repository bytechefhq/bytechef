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

package com.bytechef.platform.botframework;

import com.bytechef.commons.util.JsonUtils;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class BotFrameworkTokens {

    static final int MAX_TOKENS = 1000;

    private static final Pattern ACCESS_TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9._~+/=-]+");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Pattern ERROR_CODE_PATTERN = Pattern.compile("[a-z_]{1,64}");
    private static final Duration FIRST_RETRY_DELAY = Duration.ofSeconds(1);
    private static final int MAX_ATTEMPTS = 3;
    private static final Duration MAX_LIFE = Duration.ofHours(24);
    private static final Duration MAX_REFUSAL_DURATION = Duration.ofMinutes(10);
    private static final long MAX_RESPONSE_LENGTH = 1024L * 1024;
    private static final Duration MAX_RETRY_AFTER = Duration.ofSeconds(5);
    private static final Duration MIN_AGE_TO_INVALIDATE = Duration.ofMinutes(1);
    private static final Duration RENEWAL_INTERVAL_AFTER_FAILURE = Duration.ofSeconds(30);
    private static final Duration RENEWAL_MARGIN = Duration.ofMinutes(5);
    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(10);
    private static final String SCOPE = "https://api.botframework.com/.default";
    private static final Pattern SECONDS_PATTERN = Pattern.compile("\\d{1,9}");
    private static final Pattern TENANT_ID_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9.-]*");

    private static final Logger log = LoggerFactory.getLogger(BotFrameworkTokens.class);

    private final Clock clock;
    private final ConcurrentMap<TokenKey, Refusal> refusals = new ConcurrentHashMap<>();
    private final ConcurrentMap<TokenKey, CompletableFuture<String>> requests = new ConcurrentHashMap<>();
    private final Sleeper sleeper;
    private final TokenFetcher tokenFetcher;
    private final ConcurrentMap<TokenKey, CachedToken> tokens = new ConcurrentHashMap<>();

    public BotFrameworkTokens(Clock clock) {
        this(clock, new HttpTokenFetcher(CONNECT_TIMEOUT, RESPONSE_TIMEOUT), Thread::sleep);
    }

    BotFrameworkTokens(Clock clock, TokenFetcher tokenFetcher, Sleeper sleeper) {
        this.clock = clock;
        this.tokenFetcher = tokenFetcher;
        this.sleeper = sleeper;
    }

    public static BotFrameworkTokens getInstance() {
        return InstanceHolder.INSTANCE;
    }

    public static String getTokenUrl(String tenantId) {
        Matcher matcher = TENANT_ID_PATTERN.matcher(tenantId);

        if (!matcher.matches()) {
            throw new IllegalArgumentException("The tenant ID must be an ID or a domain name.");
        }

        return "https://login.microsoftonline.com/" + tenantId + "/oauth2/v2.0/token";
    }

    public String getToken(String tenantId, String clientId, String clientSecret) {
        URI uri = URI.create(getTokenUrl(tenantId));
        TokenKey tokenKey = TokenKey.of(tenantId, clientId, clientSecret);

        while (true) {
            CachedToken cachedToken = findToken(tokenKey);

            if (cachedToken != null && cachedToken.isFresh(clock.instant())) {
                return cachedToken.accessToken();
            }

            CompletableFuture<String> request = new CompletableFuture<>();

            CompletableFuture<String> currentRequest = requests.putIfAbsent(tokenKey, request);

            if (currentRequest == null) {
                return requestToken(uri, tokenKey, toForm(clientId, clientSecret), request);
            }

            if (cachedToken != null) {
                return cachedToken.accessToken();
            }

            try {
                return currentRequest.get();
            } catch (CancellationException exception) {
                log.debug("The caller that requested the token of the bot was stopped");
            } catch (ExecutionException exception) {
                Throwable cause = exception.getCause();

                throw new IllegalStateException(cause.getMessage(), cause);
            } catch (InterruptedException exception) {
                throw toInterruptedException(exception);
            }
        }
    }

    public boolean invalidateToken(
        String tenantId, String clientId, String clientSecret, String refusedToken) {

        TokenKey tokenKey = TokenKey.of(tenantId, clientId, clientSecret);

        Instant now = clock.instant();

        CachedToken cachedToken = tokens.computeIfPresent(
            tokenKey,
            (key, currentToken) -> currentToken.isRefused(refusedToken) && currentToken.isOldEnoughToInvalidate(now)
                ? null : currentToken);

        return cachedToken == null || !cachedToken.isRefused(refusedToken);
    }

    int getRefusalCount() {
        return refusals.size();
    }

    int getTokenCount() {
        return tokens.size();
    }

    private String fetchToken(URI uri, TokenKey tokenKey, String form, int maxAttempts)
        throws IOException, InterruptedException {

        Refusal refusal = refusals.get(tokenKey);

        if (refusal != null && refusal.isActive(clock.instant())) {
            throw new IllegalStateException(refusal.message());
        }

        Duration delay = FIRST_RETRY_DELAY;
        boolean networkErrorRetried = false;

        for (int attempt = 1;; attempt++) {
            Duration retryDelay;

            try {
                TokenResponse tokenResponse = tokenFetcher.fetch(uri, form);

                if (tokenResponse.statusCode() == 200) {
                    return storeToken(tokenKey, tokenResponse);
                }

                retryDelay = getRetryDelay(tokenResponse, delay);

                if (retryDelay == null || retryDelay.compareTo(MAX_RETRY_AFTER) > 0 || attempt >= maxAttempts) {
                    String message = getErrorMessage(tokenResponse);

                    if (retryDelay != null && retryDelay.compareTo(MAX_RETRY_AFTER) > 0) {
                        storeRefusal(tokenKey, message, retryDelay);
                    }

                    throw new IllegalStateException(message);
                }
            } catch (IOException exception) {
                if (networkErrorRetried || attempt >= maxAttempts) {
                    throw exception;
                }

                networkErrorRetried = true;
                retryDelay = delay;
            }

            sleeper.sleep(retryDelay);

            delay = delay.multipliedBy(2);
        }
    }

    private @Nullable CachedToken findToken(TokenKey tokenKey) {
        CachedToken cachedToken = tokens.get(tokenKey);

        return cachedToken != null && cachedToken.isValid(clock.instant()) ? cachedToken : null;
    }

    private static String getErrorMessage(TokenResponse tokenResponse) {
        String message = "Microsoft gave no token for the bot: status " + tokenResponse.statusCode();

        Map<String, ?> content = readContent(tokenResponse);

        if (content.get("error") instanceof String errorCode) {
            Matcher matcher = ERROR_CODE_PATTERN.matcher(errorCode);

            if (matcher.matches()) {
                return message + ", error " + errorCode;
            }
        }

        return message;
    }

    private static Duration getLife(@Nullable Object expiresIn) {
        Matcher matcher = SECONDS_PATTERN.matcher(String.valueOf(expiresIn));

        if (!matcher.matches()) {
            return Duration.ZERO;
        }

        Duration life = Duration.ofSeconds(Long.parseLong(matcher.group()));

        return life.compareTo(MAX_LIFE) > 0 ? MAX_LIFE : life;
    }

    private static @Nullable Duration getRetryDelay(TokenResponse tokenResponse, Duration defaultDelay) {
        if (tokenResponse.statusCode() != 429 && tokenResponse.statusCode() < 500) {
            return null;
        }

        if (tokenResponse.retryAfter() == null) {
            return defaultDelay;
        }

        Matcher matcher = SECONDS_PATTERN.matcher(tokenResponse.retryAfter());

        if (!matcher.matches()) {
            return defaultDelay;
        }

        return Duration.ofSeconds(Long.parseLong(matcher.group()));
    }

    private static boolean isAccessToken(String accessToken) {
        Matcher matcher = ACCESS_TOKEN_PATTERN.matcher(accessToken);

        return matcher.matches();
    }

    private static Map<String, ?> readContent(TokenResponse tokenResponse) {
        try {
            return JsonUtils.readMap(tokenResponse.body());
        } catch (RuntimeException exception) {
            log.debug("The answer of the Microsoft token address is not a JSON object");

            return Map.of();
        }
    }

    private String requestToken(
        URI uri, TokenKey tokenKey, String form, CompletableFuture<String> request) {

        try {
            CachedToken cachedToken = findToken(tokenKey);

            if (cachedToken != null && cachedToken.isFresh(clock.instant())) {
                request.complete(cachedToken.accessToken());

                return cachedToken.accessToken();
            }

            try {
                String accessToken = fetchToken(uri, tokenKey, form, cachedToken == null ? MAX_ATTEMPTS : 1);

                request.complete(accessToken);

                return accessToken;
            } catch (IOException | IllegalStateException exception) {
                IllegalStateException tokenException = exception instanceof IllegalStateException illegalStateException
                    ? illegalStateException
                    : new IllegalStateException("Microsoft could not be reached for the token of the bot", exception);

                if (cachedToken == null) {
                    request.completeExceptionally(tokenException);

                    throw tokenException;
                }

                log.warn("The token of the bot was not renewed, the older one is used: {}", exception.getMessage());

                Instant now = clock.instant();

                tokens.replace(
                    tokenKey, cachedToken, cachedToken.withRenewalInstant(now.plus(RENEWAL_INTERVAL_AFTER_FAILURE)));
                request.complete(cachedToken.accessToken());

                return cachedToken.accessToken();
            }
        } catch (InterruptedException exception) {
            throw toInterruptedException(exception);
        } finally {
            requests.remove(tokenKey, request);
            request.cancel(false);
        }
    }

    private void storeRefusal(TokenKey tokenKey, String message, Duration retryDelay) {
        Duration refusalDuration = retryDelay.compareTo(MAX_REFUSAL_DURATION) > 0 ? MAX_REFUSAL_DURATION : retryDelay;

        Instant now = clock.instant();

        Collection<Refusal> currentRefusals = refusals.values();

        currentRefusals.removeIf(refusal -> !refusal.isActive(now));

        refusals.put(tokenKey, new Refusal(message, now.plus(refusalDuration)));

        while (refusals.size() > MAX_TOKENS) {
            currentRefusals.stream()
                .min(Comparator.comparing(Refusal::endInstant))
                .ifPresent(currentRefusals::remove);
        }
    }

    private String storeToken(TokenKey tokenKey, TokenResponse tokenResponse) {
        Map<String, ?> content = readContent(tokenResponse);

        if (!(content.get("access_token") instanceof String accessToken) || !isAccessToken(accessToken)) {
            throw new IllegalStateException(getErrorMessage(tokenResponse));
        }

        Duration life = getLife(content.get("expires_in"));

        Duration halfLife = life.dividedBy(2);
        Duration lifeWithoutMargin = life.minus(RENEWAL_MARGIN);

        Duration useDuration = halfLife.compareTo(lifeWithoutMargin) > 0 ? halfLife : lifeWithoutMargin;

        Instant now = clock.instant();

        Collection<CachedToken> cachedTokens = tokens.values();

        cachedTokens.removeIf(cachedToken -> !cachedToken.isValid(now));

        if (!life.isZero()) {
            tokens.put(tokenKey, new CachedToken(accessToken, now, now.plus(useDuration), now.plus(life)));

            while (tokens.size() > MAX_TOKENS) {
                cachedTokens.stream()
                    .min(Comparator.comparing(CachedToken::fetchInstant))
                    .ifPresent(cachedTokens::remove);
            }
        }

        return accessToken;
    }

    private static String toForm(String clientId, String clientSecret) {
        return "grant_type=client_credentials&client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8) +
            "&client_secret=" + URLEncoder.encode(clientSecret, StandardCharsets.UTF_8) +
            "&scope=" + URLEncoder.encode(SCOPE, StandardCharsets.UTF_8);
    }

    private static IllegalStateException toInterruptedException(InterruptedException exception) {
        Thread currentThread = Thread.currentThread();

        currentThread.interrupt();

        return new IllegalStateException("The request for the token of the bot was interrupted", exception);
    }

    @FunctionalInterface
    interface Sleeper {

        void sleep(Duration duration) throws InterruptedException;
    }

    @FunctionalInterface
    interface TokenFetcher {

        TokenResponse fetch(URI uri, String form) throws IOException, InterruptedException;
    }

    static class HttpTokenFetcher implements TokenFetcher {

        private final HttpClient httpClient;
        private final Duration responseTimeout;

        HttpTokenFetcher(Duration connectTimeout, Duration responseTimeout) {
            this.httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
            this.responseTimeout = responseTimeout;
        }

        @Override
        public TokenResponse fetch(URI uri, String form) throws IOException, InterruptedException {
            HttpRequest httpRequest = HttpRequest.newBuilder(uri)
                .timeout(responseTimeout)
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(BodyPublishers.ofString(form))
                .build();

            CompletableFuture<HttpResponse<byte[]>> responseFuture = httpClient.sendAsync(
                httpRequest, BodyHandlers.limiting(BodyHandlers.ofByteArray(), MAX_RESPONSE_LENGTH));

            HttpResponse<byte[]> httpResponse;

            try {
                httpResponse = responseFuture.get(responseTimeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException exception) {
                throw new IOException("The token was not received in time", exception);
            } catch (ExecutionException exception) {
                throw new IOException("The token could not be read", exception);
            } finally {
                responseFuture.cancel(true);
            }

            HttpHeaders httpHeaders = httpResponse.headers();

            return new TokenResponse(
                httpResponse.statusCode(), new String(httpResponse.body(), StandardCharsets.UTF_8),
                httpHeaders.firstValue("Retry-After")
                    .orElse(null));
        }
    }

    record TokenResponse(int statusCode, String body, @Nullable String retryAfter) {

        @Override
        public String toString() {
            return "TokenResponse{statusCode=" + statusCode + "}";
        }
    }

    private record CachedToken(
        String accessToken, Instant fetchInstant, Instant renewalInstant, Instant expirationInstant) {

        private boolean isFresh(Instant now) {
            return now.isBefore(renewalInstant);
        }

        private boolean isOldEnoughToInvalidate(Instant now) {
            Instant invalidationInstant = fetchInstant.plus(MIN_AGE_TO_INVALIDATE);

            return !invalidationInstant.isAfter(now);
        }

        private boolean isRefused(String refusedToken) {
            return accessToken.equals(refusedToken);
        }

        private boolean isValid(Instant now) {
            return now.isBefore(expirationInstant);
        }

        private CachedToken withRenewalInstant(Instant renewalInstant) {
            return new CachedToken(accessToken, fetchInstant, renewalInstant, expirationInstant);
        }

        @Override
        public String toString() {
            return "CachedToken{expirationInstant=" + expirationInstant + "}";
        }
    }

    private static final class InstanceHolder {

        private static final BotFrameworkTokens INSTANCE = new BotFrameworkTokens(Clock.systemUTC());
    }

    private record Refusal(String message, Instant endInstant) {

        private boolean isActive(Instant now) {
            return now.isBefore(endInstant);
        }
    }

    private record TokenKey(String tenantId, String clientId, String clientSecretHash) {

        private static TokenKey of(String tenantId, String clientId, String clientSecret) {
            try {
                MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
                HexFormat hexFormat = HexFormat.of();

                return new TokenKey(
                    tenantId, clientId,
                    hexFormat.formatHex(messageDigest.digest(clientSecret.getBytes(StandardCharsets.UTF_8))));
            } catch (NoSuchAlgorithmException exception) {
                throw new IllegalStateException("SHA-256 is not available", exception);
            }
        }

        @Override
        public String toString() {
            return "TokenKey{tenantId=" + tenantId + ", clientId=" + clientId + "}";
        }
    }
}
