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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.botframework.BotFrameworkKeys.HttpDocumentFetcher;
import com.bytechef.platform.botframework.BotFrameworkKeys.SigningKey;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Timeout(30)
class BotFrameworkKeysTest {

    private static final KeyPair KEY_PAIR = StubDocumentFetcher.generateKeyPair(2048);

    private final MutableClock clock = new MutableClock();
    private final StubDocumentFetcher documentFetcher = new StubDocumentFetcher();
    private final BotFrameworkKeys botFrameworkKeys = new BotFrameworkKeys(clock, documentFetcher);

    private ExecutorService executorService;
    private HttpServer httpServer;

    @BeforeEach
    void beforeEach() throws IOException {
        executorService = Executors.newCachedThreadPool();
        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.setExecutor(executorService);
        httpServer.start();

        documentFetcher.setKeys(StubDocumentFetcher.jsonWebKey("key-1", KEY_PAIR, "msteams", "skype"));
    }

    @AfterEach
    void afterEach() {
        httpServer.stop(0);
        executorService.shutdownNow();
    }

    @Test
    void testKeyIsReadFromTheDocuments() {
        SigningKey signingKey = botFrameworkKeys.getSigningKey("key-1");

        assertThat(signingKey).isEqualTo(
            new SigningKey((RSAPublicKey) KEY_PAIR.getPublic(), List.of("msteams", "skype")));
        assertThat(documentFetcher.getFetchedUris()).containsExactly(
            URI.create(StubDocumentFetcher.METADATA_URL), URI.create(StubDocumentFetcher.KEYS_URL));
    }

    @Test
    void testRotatedKeyIsFoundAndRemovedKeyIsNotTrusted() {
        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();

        documentFetcher.setKeys(StubDocumentFetcher.jsonWebKey("key-2", KEY_PAIR, "msteams"));
        clock.advance(Duration.ofMinutes(6));

        assertThat(botFrameworkKeys.getSigningKey("key-2")).isNotNull();
        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(2);
    }

    @Test
    void testFailedFetchCountsForTheLimit() {
        documentFetcher.setFailing(true);

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();

        documentFetcher.setFailing(false);
        clock.advance(Duration.ofSeconds(9));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(1));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(2);
    }

    @Test
    void testFailedRefreshOfUsableKeysIsRetriedAfterFiveMinutes() {
        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();

        documentFetcher.setFailing(true);
        clock.advance(Duration.ofHours(25));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();

        clock.advance(Duration.ofSeconds(299));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();
        assertThat(botFrameworkKeys.getSigningKey("unknown")).isNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(2);

        clock.advance(Duration.ofSeconds(1));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(3);
    }

    @Test
    void testFailedRefreshOfExpiredKeysRecoversAfterTenSeconds() {
        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();

        documentFetcher.setFailing(true);
        clock.advance(Duration.ofHours(48));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();

        documentFetcher.setFailing(false);
        clock.advance(Duration.ofSeconds(9));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();

        clock.advance(Duration.ofSeconds(1));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(3);
    }

    @Test
    void testFloodWithoutKeysFetchesOnceInTenSeconds() throws Exception {
        documentFetcher.setFailing(true);

        for (int second = 0; second < 60; second++) {
            List<SigningKey> signingKeys = getSigningKeysInParallel(botFrameworkKeys, new ArrayList<>(), 8);

            assertThat(signingKeys).hasSize(8)
                .containsOnlyNulls();
            assertThat(documentFetcher.getFetchCount()).isEqualTo(second / 10 + 1);

            clock.advance(Duration.ofSeconds(1));
        }
    }

    @Test
    void testParallelRequestsWithoutKeysWaitForTheFetch() throws Exception {
        List<Thread> threads = new ArrayList<>();

        BotFrameworkKeys slowKeys = new BotFrameworkKeys(clock, uri -> {
            for (Thread thread : threads) {
                if (thread != Thread.currentThread()) {
                    awaitWaitingThread(thread);
                }
            }

            return documentFetcher.fetch(uri);
        }, Duration.ofSeconds(20));

        List<SigningKey> signingKeys = getSigningKeysInParallel(slowKeys, threads, 16);

        assertThat(signingKeys).hasSize(16)
            .doesNotContainNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(1);
    }

    @Test
    void testWaitForARunningFetchCanBeInterrupted() throws Exception {
        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        BotFrameworkKeys slowKeys = new BotFrameworkKeys(clock, uri -> {
            startedLatch.countDown();

            awaitLatch(releaseLatch);

            return documentFetcher.fetch(uri);
        }, Duration.ofSeconds(20));

        CompletableFuture<SigningKey> slowFuture = CompletableFuture.supplyAsync(
            () -> slowKeys.getSigningKey("key-1"), executorService);

        awaitLatch(startedLatch);

        AtomicBoolean interrupted = new AtomicBoolean();
        AtomicReference<SigningKey> signingKeyReference = new AtomicReference<>();

        Thread interruptedThread = new Thread(() -> {
            signingKeyReference.set(slowKeys.getSigningKey("key-1"));
            interrupted.set(Thread.interrupted());
        });

        interruptedThread.start();

        awaitWaitingThread(interruptedThread);

        interruptedThread.interrupt();
        interruptedThread.join();

        assertThat(interrupted).isTrue();
        assertThat(signingKeyReference).hasNullValue();
        assertThat(slowFuture).isNotDone();

        releaseLatch.countDown();

        assertThat(slowFuture.get(20, TimeUnit.SECONDS)).isNotNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(1);
    }

    @Test
    void testWaitForARunningFetchIsBounded() throws Exception {
        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        BotFrameworkKeys slowKeys = new BotFrameworkKeys(clock, uri -> {
            startedLatch.countDown();

            awaitLatch(releaseLatch);

            return documentFetcher.fetch(uri);
        }, Duration.ofMillis(100));

        CompletableFuture<SigningKey> slowFuture = CompletableFuture.supplyAsync(
            () -> slowKeys.getSigningKey("key-1"), executorService);

        awaitLatch(startedLatch);

        assertThat(slowKeys.getSigningKey("key-1")).isNull();
        assertThat(slowFuture).isNotDone();

        releaseLatch.countDown();

        assertThat(slowFuture.get(20, TimeUnit.SECONDS)).isNotNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(1);
    }

    @Test
    void testOldKeysAreTrustedForTwoDaysWhenTheRefreshFails() {
        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();

        documentFetcher.setFailing(true);
        clock.advance(Duration.ofHours(25));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();
        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();
        assertThat(documentFetcher.getFetchCount()).isEqualTo(2);

        clock.advance(Duration.ofHours(23));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();
    }

    @Test
    void testEmptyKeysDocumentDoesNotReplaceTheKeys() {
        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();

        documentFetcher.setKeys();
        clock.advance(Duration.ofHours(25));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "not json", "[]", "null", "{}", "{\"jwks_uri\": 1}", "{\"jwks_uri\": null}"
    })
    void testMalformedMetadataIsRefused(String metadataDocument) {
        documentFetcher.setMetadataDocument(metadataDocument);

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();
        assertThat(documentFetcher.getFetchedUris()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "http://login.botframework.com/v1/.well-known/keys", "https://evil.com/v1/.well-known/keys",
        "https://login.botframework.com.evil.com/keys", "https://login.botframework.com@evil.com/keys",
        "https://user@login.botframework.com/keys", "https://login.botframework.com:8443/keys",
        "https://login.microsoftonline.com/common/discovery/v2.0/keys", "file:///etc/passwd", "/v1/.well-known/keys",
        "https:login.botframework.com/keys", "not a uri", ""
    })
    void testKeysAddressOnAnotherHostIsRefused(String keysUrl) {
        documentFetcher.setMetadataDocument(StubDocumentFetcher.metadataDocument(keysUrl));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();
        assertThat(documentFetcher.getFetchedUris()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "not json", "[]", "null", "{}", "{\"keys\": {}}", "{\"keys\": [null, 1, \"key-1\", {}]}"
    })
    void testMalformedKeysDocumentIsRefused(String keysDocument) {
        documentFetcher.setKeysDocument(keysDocument);

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNull();
    }

    @Test
    void testUnusableKeysAreSkipped() {
        KeyPair weakKeyPair = StubDocumentFetcher.generateKeyPair(1024);

        documentFetcher.setKeys(
            change(StubDocumentFetcher.jsonWebKey("elliptic", KEY_PAIR, "msteams"), "kty", "EC"),
            change(StubDocumentFetcher.jsonWebKey("encryption", KEY_PAIR, "msteams"), "use", "enc"),
            change(StubDocumentFetcher.jsonWebKey("algorithm", KEY_PAIR, "msteams"), "alg", "RS512"),
            change(StubDocumentFetcher.jsonWebKey("modulus", KEY_PAIR, "msteams"), "n", "***"),
            change(StubDocumentFetcher.jsonWebKey("exponent", KEY_PAIR, "msteams"), "e", 3),
            change(StubDocumentFetcher.jsonWebKey("endorsements", KEY_PAIR), "endorsements", "msteams"),
            StubDocumentFetcher.jsonWebKey("weak", weakKeyPair, "msteams"),
            StubDocumentFetcher.jsonWebKey("key-1", KEY_PAIR, "msteams"));

        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();

        for (String keyId : List.of("elliptic", "encryption", "algorithm", "modulus", "exponent", "weak")) {
            assertThat(botFrameworkKeys.getSigningKey(keyId)).isNull();
        }

        SigningKey signingKey = botFrameworkKeys.getSigningKey("endorsements");

        assertThat(signingKey).isNotNull();
        assertThat(signingKey.endorsements()).isEmpty();
    }

    @Test
    void testRequestsDoNotWaitForARunningFetch() throws Exception {
        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);
        AtomicInteger fetchCount = new AtomicInteger();

        BotFrameworkKeys slowKeys = new BotFrameworkKeys(clock, uri -> {
            if (fetchCount.incrementAndGet() == 3) {
                startedLatch.countDown();

                assertThat(releaseLatch.await(20, TimeUnit.SECONDS))
                    .isTrue();
            }

            return documentFetcher.fetch(uri);
        });

        assertThat(slowKeys.getSigningKey("key-1")).isNotNull();

        documentFetcher.setKeys(
            StubDocumentFetcher.jsonWebKey("key-1", KEY_PAIR, "msteams"),
            StubDocumentFetcher.jsonWebKey("key-2", KEY_PAIR, "msteams"));
        clock.advance(Duration.ofHours(25));

        CompletableFuture<SigningKey> slowFuture = CompletableFuture.supplyAsync(
            () -> slowKeys.getSigningKey("key-2"), executorService);

        assertThat(startedLatch.await(20, TimeUnit.SECONDS)).isTrue();

        assertThat(slowKeys.getSigningKey("key-1")).isNotNull();
        assertThat(slowKeys.getSigningKey("key-2")).isNull();
        assertThat(slowFuture).isNotDone();

        releaseLatch.countDown();

        assertThat(slowFuture.get(20, TimeUnit.SECONDS)).isNotNull();
        assertThat(fetchCount.get()).isEqualTo(4);
    }

    @Test
    void testConcurrentRequestsFetchOnce() throws Exception {
        CountDownLatch startLatch = new CountDownLatch(1);
        List<CompletableFuture<SigningKey>> futures = new ArrayList<>();

        for (int index = 0; index < 32; index++) {
            String keyId = "unknown-" + index;

            futures.add(
                CompletableFuture.supplyAsync(
                    () -> {
                        awaitLatch(startLatch);

                        return botFrameworkKeys.getSigningKey(keyId);
                    },
                    executorService));
        }

        startLatch.countDown();

        for (CompletableFuture<SigningKey> future : futures) {
            assertThat(future.get(20, TimeUnit.SECONDS)).isNull();
        }

        assertThat(documentFetcher.getFetchCount()).isEqualTo(1);
        assertThat(botFrameworkKeys.getSigningKey("key-1")).isNotNull();
    }

    @Test
    void testInterruptedFetchKeepsTheInterruptFlag() {
        BotFrameworkKeys interruptedKeys = new BotFrameworkKeys(clock, uri -> {
            throw new InterruptedException();
        });

        SigningKey signingKey = interruptedKeys.getSigningKey("key-1");

        assertThat(Thread.interrupted()).isTrue();
        assertThat(signingKey).isNull();
    }

    @Test
    void testHttpFetchReadsTheDocument() throws Exception {
        HttpDocumentFetcher httpDocumentFetcher = createHttpDocumentFetcher(1000);

        respond("/document", 200, "{\"name\": \"č\"}");

        assertThat(httpDocumentFetcher.fetch(getUri("/document"))).isEqualTo("{\"name\": \"č\"}");
    }

    @Test
    void testHttpFetchDoesNotFollowARedirect() {
        HttpDocumentFetcher httpDocumentFetcher = createHttpDocumentFetcher(1000);
        AtomicInteger targetCount = new AtomicInteger();

        httpServer.createContext("/redirect", httpExchange -> {
            Headers headers = httpExchange.getResponseHeaders();

            headers.add("Location", String.valueOf(getUri("/target")));

            httpExchange.sendResponseHeaders(302, -1);
            httpExchange.close();
        });
        httpServer.createContext("/target", httpExchange -> {
            targetCount.incrementAndGet();
            httpExchange.sendResponseHeaders(200, -1);
            httpExchange.close();
        });

        assertThatThrownBy(() -> httpDocumentFetcher.fetch(getUri("/redirect")))
            .isInstanceOf(IOException.class)
            .hasMessageContaining("302");
        assertThat(targetCount.get()).isZero();
    }

    @Test
    void testHttpFetchRefusesAnErrorAndATooLongDocument() {
        HttpDocumentFetcher httpDocumentFetcher = createHttpDocumentFetcher(1000);

        respond("/error", 500, "{}");
        respond("/long", 200, "a".repeat(1001));

        assertThatThrownBy(() -> httpDocumentFetcher.fetch(getUri("/error")))
            .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> httpDocumentFetcher.fetch(getUri("/long")))
            .isInstanceOf(IOException.class);
    }

    @Test
    void testHttpFetchStopsWhenTheBodyStalls() {
        HttpDocumentFetcher httpDocumentFetcher = new HttpDocumentFetcher(
            Duration.ofSeconds(20), Duration.ofSeconds(1), 1000);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        httpServer.createContext("/slow", httpExchange -> {
            httpExchange.sendResponseHeaders(200, 100);

            OutputStream outputStream = httpExchange.getResponseBody();

            outputStream.write('{');
            outputStream.flush();

            awaitLatch(releaseLatch);

            httpExchange.close();
        });

        try {
            assertThatThrownBy(() -> httpDocumentFetcher.fetch(getUri("/slow")))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("in time");
        } finally {
            releaseLatch.countDown();
        }
    }

    private static void awaitWaitingThread(Thread thread) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);

        while (thread.getState() != Thread.State.TIMED_WAITING) {
            assertThat(System.nanoTime()).isLessThan(deadline);

            Thread.onSpinWait();
        }
    }

    private static void awaitLatch(CountDownLatch countDownLatch) {
        try {
            assertThat(countDownLatch.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException exception) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();
        }
    }

    private static Map<String, Object> change(Map<String, Object> jsonWebKey, String name, Object value) {
        Map<String, Object> changedJsonWebKey = new HashMap<>(jsonWebKey);

        changedJsonWebKey.put(name, value);

        return changedJsonWebKey;
    }

    private static HttpDocumentFetcher createHttpDocumentFetcher(long maxDocumentLength) {
        return new HttpDocumentFetcher(Duration.ofSeconds(20), Duration.ofSeconds(20), maxDocumentLength);
    }

    private static List<SigningKey> getSigningKeysInParallel(
        BotFrameworkKeys botFrameworkKeys, List<Thread> threads, int count) throws InterruptedException {

        List<SigningKey> signingKeys = Collections.synchronizedList(new ArrayList<>());

        for (int index = 0; index < count; index++) {
            threads.add(new Thread(() -> signingKeys.add(botFrameworkKeys.getSigningKey("key-1"))));
        }

        for (Thread thread : threads) {
            thread.start();
        }

        for (Thread thread : threads) {
            thread.join();
        }

        return signingKeys;
    }

    private URI getUri(String path) {
        InetSocketAddress address = httpServer.getAddress();

        return URI.create("http://127.0.0.1:" + address.getPort() + path);
    }

    private void respond(String path, int status, String body) {
        httpServer.createContext(path, httpExchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

            httpExchange.sendResponseHeaders(status, bytes.length);

            try (OutputStream outputStream = httpExchange.getResponseBody()) {
                outputStream.write(bytes);
            }
        });
    }
}
