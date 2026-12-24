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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.bytechef.platform.botframework.BotFrameworkTokens.HttpTokenFetcher;
import com.bytechef.platform.botframework.BotFrameworkTokens.TokenResponse;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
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
class BotFrameworkTokensTest {

    private static final String SECRET = "s3cret&value";
    private static final String TENANT_ID = "00001111-aaaa-2222-bbbb-3333cccc4444";

    private final MutableClock clock = new MutableClock();
    private final ExecutorService executorService = Executors.newCachedThreadPool();
    private final List<Duration> sleeps = new ArrayList<>();
    private final StubTokenFetcher tokenFetcher = new StubTokenFetcher();
    private final BotFrameworkTokens botFrameworkTokens =
        new BotFrameworkTokens(clock, tokenFetcher, duration -> sleeps.add(duration));

    @AfterEach
    void afterEach() {
        executorService.shutdownNow();
    }

    @Test
    void testGetInstanceIsShared() {
        assertThat(BotFrameworkTokens.getInstance()).isSameAs(BotFrameworkTokens.getInstance());
    }

    @Test
    void testTwoCallsMakeOneRequest() {
        assertThat(getToken()).isEqualTo("token-1");
        assertThat(getToken()).isEqualTo("token-1");
        assertThat(tokenFetcher.getUris()).containsExactly(
            URI.create("https://login.microsoftonline.com/" + TENANT_ID + "/oauth2/v2.0/token"));
        assertThat(tokenFetcher.getForms()).containsExactly(
            "grant_type=client_credentials&client_id=app-1&client_secret=s3cret%26value" +
                "&scope=https%3A%2F%2Fapi.botframework.com%2F.default");
    }

    @Test
    void testAnotherSecretAppOrTenantGetsItsOwnToken() {
        assertThat(getToken()).isEqualTo("token-1");
        assertThat(botFrameworkTokens.getToken(TENANT_ID, "app-1", "other")).isEqualTo("token-2");
        assertThat(botFrameworkTokens.getToken(TENANT_ID, "app-2", SECRET)).isEqualTo("token-3");
        assertThat(botFrameworkTokens.getToken("contoso.com", "app-1", SECRET)).isEqualTo("token-4");
        assertThat(getToken()).isEqualTo("token-1");
    }

    @Test
    void testTokenIsRenewedFiveMinutesBeforeItExpires() {
        getToken();

        clock.advance(Duration.ofSeconds(3600 - 301));

        assertThat(getToken()).isEqualTo("token-1");

        clock.advance(Duration.ofSeconds(2));

        assertThat(getToken()).isEqualTo("token-2");
    }

    @Test
    void testShortTokenIsUsedForHalfOfItsLife() {
        tokenFetcher.setExpiresIn(120);

        getToken();

        clock.advance(Duration.ofSeconds(59));

        assertThat(getToken()).isEqualTo("token-1");

        clock.advance(Duration.ofSeconds(2));

        assertThat(getToken()).isEqualTo("token-2");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"access_token\": \"a\"}", "{\"access_token\": \"a\", \"expires_in\": -1}",
        "{\"access_token\": \"a\", \"expires_in\": \"soon\"}"
    })
    void testTokenWithoutAKnownLifeIsNotKept(String body) {
        tokenFetcher.add(200, body, null);

        assertThat(getToken()).isEqualTo("a");
        assertThat(getToken()).isEqualTo("token-2");
    }

    @Test
    void testFailureIsNotKept() {
        tokenFetcher.add(401, "{\"error\": \"invalid_client\"}", null);

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken);
        assertThat(getToken()).isEqualTo("token-2");
    }

    @Test
    void testErrorNamesTheStatusAndTheCodeOnly() {
        tokenFetcher.add(
            401, "{\"error\": \"invalid_client\", \"error_description\": \"AADSTS7000215 trace-9 s3cret\"}", null);

        Throwable throwable = catchThrowable(this::getToken);

        assertThat(throwable).hasMessage("Microsoft gave no token for the bot: status 401, error invalid_client");
        assertThat(toMessages(throwable)).doesNotContain("s3cret", "trace-9", "AADSTS");
        assertThat(sleeps).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"error\": \"s3cret value\"}", "{\"error\": {\"code\": \"s3cret\"}}", "<html>s3cret</html>", ""
    })
    void testUnexpectedErrorBodyIsNotShown(String body) {
        tokenFetcher.add(400, body, null);

        Throwable throwable = catchThrowable(this::getToken);

        assertThat(throwable).hasMessage("Microsoft gave no token for the bot: status 400");
        assertThat(toMessages(throwable)).doesNotContain("s3cret");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"access_token\": \"\"}", "{\"access_token\": \"s3cret value\"}", "{\"token\": \"s3cret\"}",
        "{\"access_token\": \"s3cret\"", "[]"
    })
    void testAnswerWithoutATokenIsNotShown(String body) {
        tokenFetcher.add(200, body, null);

        Throwable throwable = catchThrowable(this::getToken);

        assertThat(throwable).isInstanceOf(IllegalStateException.class)
            .hasMessage("Microsoft gave no token for the bot: status 200");
        assertThat(toMessages(throwable)).doesNotContain("s3cret");
    }

    @Test
    void testToStringShowsNoSecret() {
        getToken();

        TokenResponse tokenResponse = StubTokenFetcher.token("s3cret", 1);

        assertThat(tokenResponse.toString()).doesNotContain("s3cret");
        assertThat(botFrameworkTokens.toString()).doesNotContain("s3cret", "token-1");
    }

    @Test
    void testTooManyRequestsIsRetried() {
        tokenFetcher.add(429, "{}", "3");
        tokenFetcher.add(503, "", null);

        assertThat(getToken()).isEqualTo("token-3");
        assertThat(sleeps).containsExactly(Duration.ofSeconds(3), Duration.ofSeconds(2));
    }

    @Test
    void testRetriesAreBounded() {
        for (int i = 0; i < 3; i++) {
            tokenFetcher.add(429, "{\"error\": \"temporarily_unavailable\"}", null);
        }

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken)
            .withMessage("Microsoft gave no token for the bot: status 429, error temporarily_unavailable");
        assertThat(tokenFetcher.getFetchCount()).isEqualTo(3);
        assertThat(sleeps).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    void testLongRetryAfterFailsAtOnce() {
        tokenFetcher.add(429, "{}", "6");

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken);
        assertThat(tokenFetcher.getFetchCount()).isEqualTo(1);
        assertThat(sleeps).isEmpty();
    }

    @Test
    void testOlderTokenIsUsedWhileItIsValid() {
        getToken();

        clock.advance(Duration.ofMinutes(56));
        tokenFetcher.add(429, "{}", "1");

        assertThat(getToken()).isEqualTo("token-1");
        assertThat(getToken()).isEqualTo("token-1");
        assertThat(tokenFetcher.getFetchCount()).isEqualTo(2);
        assertThat(sleeps).isEmpty();

        clock.advance(Duration.ofSeconds(31));
        tokenFetcher.setException(new IOException("Microsoft cannot be reached"));

        assertThat(getToken()).isEqualTo("token-1");

        clock.advance(Duration.ofMinutes(4));

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken)
            .withMessage("Microsoft could not be reached for the token of the bot");
    }

    @Test
    void testRefusedTokenIsRequestedAgain() {
        getToken();

        clock.advance(Duration.ofSeconds(61));

        assertThat(invalidateToken("token-1")).isTrue();
        assertThat(getToken()).isEqualTo("token-2");
    }

    @Test
    void testYoungRefusedTokenIsKept() {
        getToken();

        clock.advance(Duration.ofSeconds(59));

        assertThat(invalidateToken("token-1")).isFalse();
        assertThat(getToken()).isEqualTo("token-1");
    }

    @Test
    void testAnotherTokenThanTheRefusedOneIsKept() {
        assertThat(invalidateToken("token-0")).isTrue();

        getToken();

        assertThat(invalidateToken("token-0")).isTrue();

        clock.advance(Duration.ofSeconds(61));

        assertThat(invalidateToken("token-0")).isTrue();
        assertThat(getToken()).isEqualTo("token-1");
    }

    @Test
    void testParallelRefusalsOfOneTokenMakeOneRequest() throws Exception {
        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);

        getToken();

        clock.advance(Duration.ofSeconds(61));

        List<Future<String>> futures = new ArrayList<>();

        for (int i = 0; i < 2; i++) {
            futures.add(executorService.submit(() -> {
                String refusedToken = getToken();

                cyclicBarrier.await(20, TimeUnit.SECONDS);

                assertThat(invalidateToken(refusedToken)).isTrue();

                return getToken();
            }));
        }

        for (Future<String> future : futures) {
            assertThat(future.get(20, TimeUnit.SECONDS)).isEqualTo("token-2");
        }

        assertThat(tokenFetcher.getFetchCount()).isEqualTo(2);
    }

    @Test
    void testPermanentRefusalDoesNotFloodMicrosoft() {
        getToken();

        for (int i = 0; i < 30; i++) {
            clock.advance(Duration.ofSeconds(4));

            if (invalidateToken(getToken())) {
                getToken();
            }
        }

        assertThat(tokenFetcher.getFetchCount()).isEqualTo(3);
    }

    @Test
    void testNetworkErrorIsRetriedOnce() {
        tokenFetcher.setException(new IOException("Connection reset"), 1);

        assertThat(getToken()).isEqualTo("token-2");
        assertThat(sleeps).containsExactly(Duration.ofSeconds(1));
    }

    @Test
    void testLastingNetworkErrorFails() {
        tokenFetcher.setException(new IOException("Connection reset"));

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken)
            .withMessage("Microsoft could not be reached for the token of the bot");
        assertThat(tokenFetcher.getFetchCount()).isEqualTo(2);
    }

    @Test
    void testNetworkErrorCountsAsAnAttempt() {
        tokenFetcher.setException(new IOException("Connection reset"), 1);

        for (int i = 0; i < 2; i++) {
            tokenFetcher.add(503, "", null);
        }

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken)
            .withMessage("Microsoft gave no token for the bot: status 503");
        assertThat(tokenFetcher.getFetchCount()).isEqualTo(3);
    }

    @Test
    void testLongRetryAfterIsRemembered() {
        tokenFetcher.add(429, "{\"error\": \"temporarily_unavailable\"}", "60");

        for (int i = 0; i < 3; i++) {
            assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken)
                .withMessage("Microsoft gave no token for the bot: status 429, error temporarily_unavailable");
        }

        assertThat(tokenFetcher.getFetchCount()).isEqualTo(1);
        assertThat(botFrameworkTokens.getToken(TENANT_ID, "app-2", SECRET)).isEqualTo("token-2");

        clock.advance(Duration.ofSeconds(59));

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken);

        clock.advance(Duration.ofSeconds(1));

        assertThat(getToken()).isEqualTo("token-3");
        assertThat(sleeps).isEmpty();
    }

    @Test
    void testOlderTokenIsUsedUntilMicrosoftMayBeAskedAgain() {
        getToken();

        clock.advance(Duration.ofMinutes(56));
        tokenFetcher.add(429, "{}", "120");

        assertThat(getToken()).isEqualTo("token-1");

        clock.advance(Duration.ofSeconds(119));

        assertThat(getToken()).isEqualTo("token-1");
        assertThat(tokenFetcher.getFetchCount()).isEqualTo(2);

        clock.advance(Duration.ofSeconds(31));

        assertThat(getToken()).isEqualTo("token-3");
    }

    @Test
    void testVeryLongRetryAfterIsCapped() {
        tokenFetcher.add(429, "{}", "999999999");

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken);

        clock.advance(Duration.ofMinutes(10));

        assertThat(getToken()).isEqualTo("token-2");
    }

    @Test
    void testNumberOfRememberedRefusalsIsBounded() {
        for (int i = 0; i < BotFrameworkTokens.MAX_TOKENS + 5; i++) {
            String clientId = "app-" + i;

            tokenFetcher.add(429, "{}", "60");

            assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> botFrameworkTokens.getToken(TENANT_ID, clientId, SECRET));
        }

        assertThat(botFrameworkTokens.getRefusalCount()).isEqualTo(BotFrameworkTokens.MAX_TOKENS);

        clock.advance(Duration.ofMinutes(2));
        tokenFetcher.add(429, "{}", "60");

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(this::getToken);
        assertThat(botFrameworkTokens.getRefusalCount()).isEqualTo(1);
    }

    @Test
    void testParallelCallersShareOneRequest() throws Exception {
        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);
        AtomicInteger fetchCount = new AtomicInteger();

        BotFrameworkTokens tokens = new BotFrameworkTokens(clock, (uri, form) -> {
            if (form.contains("client_id=app-2")) {
                return StubTokenFetcher.token("other", 3600);
            }

            fetchCount.incrementAndGet();
            startedLatch.countDown();

            assertThat(releaseLatch.await(20, TimeUnit.SECONDS)).isTrue();

            return StubTokenFetcher.token("shared", 3600);
        }, sleeps::add);

        List<Future<String>> futures = new ArrayList<>();

        for (int i = 0; i < 8; i++) {
            futures.add(executorService.submit(() -> tokens.getToken(TENANT_ID, "app-1", SECRET)));
        }

        assertThat(startedLatch.await(20, TimeUnit.SECONDS)).isTrue();
        assertThat(tokens.getToken(TENANT_ID, "app-2", SECRET)).isEqualTo("other");

        releaseLatch.countDown();

        for (Future<String> future : futures) {
            assertThat(future.get(20, TimeUnit.SECONDS)).isEqualTo("shared");
        }

        assertThat(fetchCount).hasValue(1);
    }

    @Test
    void testInterruptedCallerDoesNotFailTheOthers() throws Exception {
        CountDownLatch startedLatch = new CountDownLatch(1);
        AtomicInteger fetchCount = new AtomicInteger();

        BotFrameworkTokens tokens = new BotFrameworkTokens(clock, (uri, form) -> {
            if (fetchCount.incrementAndGet() == 1) {
                startedLatch.countDown();

                new CountDownLatch(1).await();
            }

            return StubTokenFetcher.token("second", 3600);
        }, sleeps::add);

        Future<String> interruptedFuture = executorService.submit(
            () -> tokens.getToken(TENANT_ID, "app-1", SECRET));

        assertThat(startedLatch.await(20, TimeUnit.SECONDS)).isTrue();

        Future<String> waitingFuture = executorService.submit(() -> tokens.getToken(TENANT_ID, "app-1", SECRET));

        interruptedFuture.cancel(true);

        assertThat(waitingFuture.get(20, TimeUnit.SECONDS)).isEqualTo("second");
    }

    @Test
    void testNumberOfTokensIsBounded() {
        for (int i = 0; i < BotFrameworkTokens.MAX_TOKENS + 5; i++) {
            botFrameworkTokens.getToken(TENANT_ID, "app-" + i, SECRET);
        }

        assertThat(botFrameworkTokens.getTokenCount()).isEqualTo(BotFrameworkTokens.MAX_TOKENS);

        clock.advance(Duration.ofHours(2));

        getToken();

        assertThat(botFrameworkTokens.getTokenCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a/b", "../x", "..", ".", "a?b", "a#b", "a@evil.example", "a b", "a%2Fb", "a\\b", ""
    })
    void testTenantIdCannotChangeTheAddress(String tenantId) {
        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> botFrameworkTokens.getToken(tenantId, "app-1", SECRET))
            .withMessage("The tenant ID must be an ID or a domain name.");
        assertThat(tokenFetcher.getFetchCount()).isZero();
    }

    @Test
    void testHttpTokenFetcherPostsTheFormAndFollowsNoRedirect() throws Exception {
        HttpServer httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        AtomicReference<String> request = new AtomicReference<>();
        AtomicInteger redirectedCount = new AtomicInteger();

        httpServer.createContext("/token", httpExchange -> {
            Headers requestHeaders = httpExchange.getRequestHeaders();
            Headers responseHeaders = httpExchange.getResponseHeaders();

            try (InputStream inputStream = httpExchange.getRequestBody()) {
                request.set(
                    httpExchange.getRequestMethod() + " " + requestHeaders.getFirst("Content-Type") + " " +
                        new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
            }

            responseHeaders.add("Location", "/redirected");
            responseHeaders.add("Retry-After", "4");
            httpExchange.sendResponseHeaders(307, -1);
            httpExchange.close();
        });
        httpServer.createContext("/redirected", httpExchange -> {
            redirectedCount.incrementAndGet();
            httpExchange.sendResponseHeaders(200, -1);
            httpExchange.close();
        });
        httpServer.createContext("/slow", httpExchange -> {
            httpExchange.sendResponseHeaders(200, 10);
        });

        httpServer.setExecutor(executorService);
        httpServer.start();

        try {
            InetSocketAddress address = httpServer.getAddress();

            URI uri = URI.create("http://127.0.0.1:" + address.getPort() + "/token");

            HttpTokenFetcher httpTokenFetcher = new HttpTokenFetcher(Duration.ofSeconds(5), Duration.ofSeconds(5));

            assertThat(httpTokenFetcher.fetch(uri, "a=b")).isEqualTo(new TokenResponse(307, "", "4"));
            assertThat(request).hasValue("POST application/x-www-form-urlencoded a=b");
            assertThat(redirectedCount).hasValue(0);

            HttpTokenFetcher impatientHttpTokenFetcher = new HttpTokenFetcher(
                Duration.ofSeconds(5), Duration.ofMillis(300));

            assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> impatientHttpTokenFetcher.fetch(uri.resolve("/slow"), "a=b"));
        } finally {
            httpServer.stop(0);
        }
    }

    private String getToken() {
        return botFrameworkTokens.getToken(TENANT_ID, "app-1", SECRET);
    }

    private boolean invalidateToken(String refusedToken) {
        return botFrameworkTokens.invalidateToken(TENANT_ID, "app-1", SECRET, refusedToken);
    }

    private static String toMessages(Throwable throwable) {
        StringBuilder sb = new StringBuilder();

        for (Throwable current = throwable; current != null; current = current.getCause()) {
            sb.append(current);
        }

        return sb.toString();
    }
}
