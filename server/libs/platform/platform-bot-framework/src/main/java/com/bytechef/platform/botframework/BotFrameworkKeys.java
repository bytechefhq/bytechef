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

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class BotFrameworkKeys {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration FETCH_INTERVAL = Duration.ofMinutes(5);
    private static final Duration FETCH_INTERVAL_WITHOUT_KEYS = Duration.ofSeconds(10);
    private static final String KEYS_HOST = "login.botframework.com";
    private static final Duration MAX_AGE = Duration.ofHours(24);
    private static final Duration MAX_AGE_WHEN_REFRESH_FAILS = Duration.ofHours(48);
    private static final long MAX_DOCUMENT_LENGTH = 8L * 1024 * 1024;
    private static final Duration MAX_WAIT_WITHOUT_KEYS = Duration.ofSeconds(5);
    private static final URI METADATA_URI = URI.create(
        "https://login.botframework.com/v1/.well-known/openidconfiguration");
    private static final int MIN_KEY_LENGTH = 2048;
    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(10);

    private static final Logger log = LoggerFactory.getLogger(BotFrameworkKeys.class);

    private final Clock clock;
    private final DocumentFetcher documentFetcher;
    private final ReentrantLock fetchLock = new ReentrantLock();
    private final Duration maxWaitWithoutKeys;
    private volatile CachedKeys cachedKeys = new CachedKeys(Map.of(), Instant.EPOCH);
    private volatile Instant lastFetchInstant = Instant.EPOCH;

    public BotFrameworkKeys(Clock clock) {
        this(clock, new HttpDocumentFetcher(CONNECT_TIMEOUT, RESPONSE_TIMEOUT, MAX_DOCUMENT_LENGTH));
    }

    BotFrameworkKeys(Clock clock, DocumentFetcher documentFetcher) {
        this(clock, documentFetcher, MAX_WAIT_WITHOUT_KEYS);
    }

    BotFrameworkKeys(Clock clock, DocumentFetcher documentFetcher, Duration maxWaitWithoutKeys) {
        this.clock = clock;
        this.documentFetcher = documentFetcher;
        this.maxWaitWithoutKeys = maxWaitWithoutKeys;
    }

    public @Nullable SigningKey getSigningKey(String keyId) {
        SigningKey signingKey = findSigningKey(keyId, MAX_AGE);

        if (signingKey != null) {
            return signingKey;
        }

        refresh();

        return findSigningKey(keyId, MAX_AGE_WHEN_REFRESH_FAILS);
    }

    private Map<String, SigningKey> fetchSigningKeys() throws IOException, InterruptedException {
        Map<String, ?> metadata = JsonUtils.readMap(documentFetcher.fetch(METADATA_URI));

        URI keysUri = toKeysUri(metadata.get("jwks_uri"));

        Map<String, ?> keysDocument = JsonUtils.readMap(documentFetcher.fetch(keysUri));

        Map<String, SigningKey> signingKeys = new HashMap<>();

        if (keysDocument.get("keys") instanceof List<?> jsonWebKeys) {
            for (Object jsonWebKey : jsonWebKeys) {
                if (jsonWebKey instanceof Map<?, ?> jsonWebKeyMap && jsonWebKeyMap.get("kid") instanceof String keyId) {
                    SigningKey signingKey = toSigningKey(jsonWebKeyMap);

                    if (signingKey != null) {
                        signingKeys.putIfAbsent(keyId, signingKey);
                    }
                }
            }
        }

        if (signingKeys.isEmpty()) {
            throw new IOException("The Bot Framework keys document has no usable key");
        }

        return signingKeys;
    }

    private @Nullable SigningKey findSigningKey(String keyId, Duration maxAge) {
        CachedKeys currentKeys = cachedKeys;

        if (!currentKeys.isYoungerThan(maxAge, clock.instant())) {
            return null;
        }

        Map<String, SigningKey> signingKeys = currentKeys.signingKeys();

        return signingKeys.get(keyId);
    }

    private boolean hasUsableKeys() {
        return cachedKeys.isYoungerThan(MAX_AGE_WHEN_REFRESH_FAILS, clock.instant());
    }

    private void refresh() {
        try {
            if (!tryFetchLock()) {
                return;
            }
        } catch (InterruptedException exception) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            return;
        }

        try {
            Instant now = clock.instant();
            Duration fetchInterval = hasUsableKeys() ? FETCH_INTERVAL : FETCH_INTERVAL_WITHOUT_KEYS;

            if (now.isBefore(lastFetchInstant.plus(fetchInterval))) {
                return;
            }

            lastFetchInstant = now;

            cachedKeys = new CachedKeys(fetchSigningKeys(), now);
        } catch (InterruptedException exception) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();
        } catch (IOException | RuntimeException exception) {
            log.warn("The Bot Framework signing keys could not be refreshed", exception);
        } finally {
            fetchLock.unlock();
        }
    }

    private static URI toKeysUri(@Nullable Object value) throws IOException {
        if (!(value instanceof String string)) {
            throw new IOException("The Bot Framework metadata document has no jwks_uri");
        }

        URI uri = URI.create(string);

        if (!"https".equals(uri.getScheme()) || !KEYS_HOST.equals(uri.getRawAuthority())) {
            throw new IOException("The jwks_uri of the Bot Framework metadata document is not on " + KEYS_HOST);
        }

        return uri;
    }

    private static @Nullable SigningKey toSigningKey(Map<?, ?> jsonWebKey) {
        Object algorithm = jsonWebKey.get("alg");
        Object use = jsonWebKey.get("use");

        if (!"RSA".equals(jsonWebKey.get("kty")) || (use != null && !"sig".equals(use)) ||
            (algorithm != null && !"RS256".equals(algorithm)) || !(jsonWebKey.get("n") instanceof String modulus) ||
            !(jsonWebKey.get("e") instanceof String exponent)) {

            return null;
        }

        List<String> endorsements = List.of();

        if (jsonWebKey.get("endorsements") instanceof List<?> values) {
            endorsements = values.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
        }

        try {
            BigInteger modulusNumber = toNumber(modulus);

            if (modulusNumber.bitLength() < MIN_KEY_LENGTH) {
                return null;
            }

            KeyFactory keyFactory = KeyFactory.getInstance("RSA");

            return new SigningKey(
                (RSAPublicKey) keyFactory.generatePublic(new RSAPublicKeySpec(modulusNumber, toNumber(exponent))),
                endorsements);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            log.debug("A Bot Framework signing key was skipped", exception);

            return null;
        }
    }

    private static BigInteger toNumber(String value) {
        return new BigInteger(1, EncodingUtils.urlDecodeBase64FromString(value));
    }

    private boolean tryFetchLock() throws InterruptedException {
        if (hasUsableKeys()) {
            return fetchLock.tryLock();
        }

        return fetchLock.tryLock(maxWaitWithoutKeys.toMillis(), TimeUnit.MILLISECONDS);
    }

    public record SigningKey(RSAPublicKey publicKey, List<String> endorsements) {

        public SigningKey {
            endorsements = List.copyOf(endorsements);
        }
    }

    @FunctionalInterface
    interface DocumentFetcher {

        String fetch(URI uri) throws IOException, InterruptedException;
    }

    static class HttpDocumentFetcher implements DocumentFetcher {

        private final HttpClient httpClient;
        private final long maxDocumentLength;
        private final Duration responseTimeout;

        HttpDocumentFetcher(Duration connectTimeout, Duration responseTimeout, long maxDocumentLength) {
            this.httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
            this.maxDocumentLength = maxDocumentLength;
            this.responseTimeout = responseTimeout;
        }

        @Override
        public String fetch(URI uri) throws IOException, InterruptedException {
            HttpRequest httpRequest = HttpRequest.newBuilder(uri)
                .timeout(responseTimeout)
                .GET()
                .build();

            CompletableFuture<HttpResponse<byte[]>> responseFuture = httpClient.sendAsync(
                httpRequest, BodyHandlers.limiting(BodyHandlers.ofByteArray(), maxDocumentLength));

            HttpResponse<byte[]> httpResponse;

            try {
                httpResponse = responseFuture.get(responseTimeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException exception) {
                throw new IOException("The Bot Framework document was not received in time", exception);
            } catch (ExecutionException exception) {
                throw new IOException("The Bot Framework document could not be read", exception);
            } finally {
                responseFuture.cancel(true);
            }

            if (httpResponse.statusCode() != 200) {
                throw new IOException("The Bot Framework document answered " + httpResponse.statusCode());
            }

            return new String(httpResponse.body(), StandardCharsets.UTF_8);
        }
    }

    private record CachedKeys(Map<String, SigningKey> signingKeys, Instant fetchInstant) {

        private boolean isYoungerThan(Duration age, Instant now) {
            Instant ageInstant = fetchInstant.plus(age);

            return ageInstant.isAfter(now);
        }
    }
}
