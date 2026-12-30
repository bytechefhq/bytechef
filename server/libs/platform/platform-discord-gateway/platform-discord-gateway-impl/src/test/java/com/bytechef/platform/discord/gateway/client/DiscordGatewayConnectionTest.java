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

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@Timeout(60)
class DiscordGatewayConnectionTest {

    private static final long LONG_INTERVAL = 60_000;
    private static final int MESSAGE_CONTENT = 1 << 15;
    private static final int MESSAGES = (1 << 9) | (1 << 12);

    private DiscordGatewayConnection connection;
    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();
    private FakeDiscord fakeDiscord;
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();
    private final ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
    private final BlockingQueue<Map<String, ?>> interactions = new LinkedBlockingQueue<>();
    private final BlockingQueue<Map<String, ?>> messages = new LinkedBlockingQueue<>();
    private final ScheduledExecutorService scheduledExecutorService = Executors.newScheduledThreadPool(2);
    private final AtomicReference<String> token = new AtomicReference<>("token-1");

    @AfterEach
    void afterEach() throws IOException {
        connection.close();

        fakeDiscord.close();

        getClientLogger().detachAppender(listAppender);

        scheduledExecutorService.shutdownNow();
        executorService.shutdownNow();
        httpClient.shutdownNow();
    }

    @BeforeEach
    void beforeEach() throws IOException {
        fakeDiscord = new FakeDiscord(jsonMapper);

        connection = createConnection(Duration.ofHours(1), Duration.ofHours(1));

        listAppender.start();

        Logger clientLogger = getClientLogger();

        clientLogger.setLevel(Level.DEBUG);
        clientLogger.addAppender(listAppender);
    }

    @Test
    void testIdentifiesAndPassesAMessageOn() throws InterruptedException {
        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        assertThat(connection.getStatus()).isEqualTo(DiscordGatewayStatus.CONNECTING);
        assertThat(client.getPath()).isEqualTo("/?v=10&encoding=json");

        client.sendHello(LONG_INTERVAL);

        assertThat(client.takePayload(2)
            .get("d"))
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsEntry("token", "token-1")
                .containsEntry("intents", MESSAGES | MESSAGE_CONTENT);

        client.sendReady(1, "session-1");
        client.sendMessage(2, "m1", "Hello");

        assertThat(takeMessage()).containsEntry("id", "m1")
            .containsEntry("content", "Hello");
        assertThat(connection.getStatus()).isEqualTo(DiscordGatewayStatus.CONNECTED);
        assertThat(connection.getBotUserId()).isEqualTo("42");
        assertThat(connection.isMessageContent()).isTrue();
    }

    @Test
    void testWithoutMessageContentTheIntentIsLeftOut() throws InterruptedException {
        fakeDiscord.respond("GET /api/applications/@me", 200, "{\"id\": \"app\", \"flags\": 0}");

        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(LONG_INTERVAL);

        assertThat(getIntents(client)).isEqualTo(MESSAGES);
        assertThat(connection.isMessageContent()).isFalse();
    }

    @Test
    void testHeartbeatSendsTheLastReceivedSequence() throws InterruptedException {
        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(LONG_INTERVAL);
        client.send("{\"op\": 1}");

        assertThat(client.takePayload(1)).containsEntry("d", null);

        client.sendReady(1, "session-1");
        client.sendMessage(7, "m1", "Hello");
        client.send("{\"op\": 1}");

        assertThat(client.takePayload(1)).containsEntry("d", 7);
    }

    @Test
    void testAnsweredHeartbeatsKeepTheConnection() throws InterruptedException {
        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(1000);
        client.sendReady(1, "session-1");

        for (int count = 0; count < 4; count++) {
            client.takePayload(1);
            client.send("{\"op\": 11}");
        }

        assertThat(connection.getStatus()).isEqualTo(DiscordGatewayStatus.CONNECTED);
        assertThat(fakeDiscord.hasNoMoreClients(50)).isTrue();
    }

    @Test
    void testMissingHeartbeatAnswerResumes() throws InterruptedException {
        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(500);
        client.sendReady(1, "session-1");

        assertThat(client.takeCloseCode()).isEqualTo(4000);

        assertResumes(fakeDiscord.takeClient(), "session-1", 1);
    }

    @Test
    void testDroppedSocketResumesWithTheSession() throws InterruptedException {
        FakeDiscord.Client client = connectWithHeartbeats();

        client.sendMessage(5, "m1", "Hello");

        takeMessage();

        client.drop();

        FakeDiscord.Client nextClient = fakeDiscord.takeClient();

        assertThat(nextClient.getPath()).isEqualTo("/resume?v=10&encoding=json");
        assertResumes(nextClient, "session-1", 5);

        nextClient.sendMessage(6, "m2", "Missed");
        nextClient.send("{\"op\": 0, \"s\": 7, \"t\": \"RESUMED\", \"d\": {}}");

        assertThat(takeMessage()).containsEntry("id", "m2");
        awaitStatus(DiscordGatewayStatus.CONNECTED);
    }

    @Test
    void testReconnectUsesCode4000() throws InterruptedException {
        FakeDiscord.Client client = connect();

        client.send("{\"op\": 7, \"d\": null}");

        assertThat(client.takeCloseCode()).isEqualTo(4000);
        assertResumes(fakeDiscord.takeClient(), "session-1", 1);
    }

    @Test
    void testInvalidSessionIdentifiesAgain() throws InterruptedException {
        FakeDiscord.Client client = connect();

        client.send("{\"op\": 9, \"d\": false}");

        assertIdentifies(fakeDiscord.takeClient());
    }

    @Test
    void testInvalidSessionThatCanResumeResumes() throws InterruptedException {
        FakeDiscord.Client client = connect();

        client.send("{\"op\": 9, \"d\": true}");

        assertResumes(fakeDiscord.takeClient(), "session-1", 1);
    }

    @Test
    void testLostSessionLogsAWarning() throws InterruptedException {
        FakeDiscord.Client client = connect();

        client.close(4009);

        assertIdentifies(fakeDiscord.takeClient());
        assertThat(listAppender.list).anySatisfy(loggingEvent -> {
            assertThat(loggingEvent.getLevel()).isEqualTo(Level.WARN);
            assertThat(loggingEvent.getFormattedMessage()).contains("bot-1", "may be missing");
        });
    }

    @Test
    void testBadTokenStops() throws InterruptedException {
        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(LONG_INTERVAL);
        client.close(4004);

        awaitStatus(DiscordGatewayStatus.FAILED);

        assertThat(fakeDiscord.hasNoMoreClients(200)).isTrue();
    }

    @Test
    void testTokenRefusedByTheRestApiStops() {
        fakeDiscord.respond("GET /api/applications/@me", 401, "{}");

        connection.start();

        awaitStatus(DiscordGatewayStatus.FAILED);
    }

    @Test
    void testChangedTokenConnectsAgain() throws InterruptedException {
        connection = createConnection(Duration.ofHours(1), Duration.ofMillis(20));

        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(LONG_INTERVAL);
        client.close(4004);

        awaitStatus(DiscordGatewayStatus.FAILED);

        assertThat(fakeDiscord.hasNoMoreClients(200)).isTrue();

        token.set("token-2");

        FakeDiscord.Client nextClient = fakeDiscord.takeClient();

        nextClient.sendHello(LONG_INTERVAL);

        assertThat(nextClient.takePayload(2)
            .get("d"))
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsEntry("token", "token-2");
    }

    @Test
    void testFailedConnectionIsTriedAgainLater() throws InterruptedException {
        connection = createConnection(Duration.ofMillis(300), Duration.ofHours(1));

        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(LONG_INTERVAL);
        client.close(4013);

        assertIdentifies(fakeDiscord.takeClient());
    }

    @Test
    void testUnansweredCloseIsAborted() throws InterruptedException {
        FakeDiscord.Client client = connect();

        client.ignoreClose();

        connection.close();

        assertThat(client.takeCloseCode()).isEqualTo(1000);

        await().atMost(Duration.ofSeconds(10))
            .until(() -> {
                client.send("{\"op\": 11}");

                return client.hasFailed();
            });
    }

    @Test
    void testWithdrawnMessageContentConnectsWithoutIt() throws InterruptedException {
        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(LONG_INTERVAL);
        client.close(4014);

        FakeDiscord.Client nextClient = fakeDiscord.takeClient();

        nextClient.sendHello(LONG_INTERVAL);

        assertThat(getIntents(nextClient)).isEqualTo(MESSAGES);
        assertThat(connection.isMessageContent()).isFalse();
    }

    @Test
    void testWaitsWhenFewIdentifiesAreLeft() throws InterruptedException {
        fakeDiscord.respondWithRemaining(99, 400);

        connection.start();

        awaitStatus(DiscordGatewayStatus.WAITING);

        assertThat(fakeDiscord.hasNoMoreClients(100)).isTrue();

        fakeDiscord.respondWithRemaining(1000, 0);

        assertIdentifies(fakeDiscord.takeClient());
    }

    @Test
    void testMessageInTwoPartsIsRead() throws InterruptedException {
        FakeDiscord.Client client = connect();

        String content = "x".repeat(500_000);

        client.sendMessage(2, "m1", content);
        client.sendMessage(3, "m2", "Next");

        assertThat(takeMessage()).containsEntry("content", content);
        assertThat(takeMessage()).containsEntry("content", "Next");
    }

    @Test
    void testCloseEndsTheSession() throws InterruptedException {
        FakeDiscord.Client client = connect();

        connection.close();

        assertThat(client.takeCloseCode()).isEqualTo(1000);
        assertThat(fakeDiscord.hasNoMoreClients(200)).isTrue();
    }

    @Test
    void testAClosedConnectionIsNotOpenedAgain() throws InterruptedException {
        connection.start();
        connection.close();
        connection.start();

        assertThat(fakeDiscord.hasNoMoreClients(300)).isTrue();
    }

    @Test
    void testReconnectReadsTheTokenAgain() throws InterruptedException {
        FakeDiscord.Client client = connectWithHeartbeats();

        token.set("token-2");

        client.drop();

        FakeDiscord.Client nextClient = fakeDiscord.takeClient();

        nextClient.sendHello(LONG_INTERVAL);

        assertThat(nextClient.takePayload(6)
            .get("d"))
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsEntry("token", "token-2");
    }

    @Test
    void testAnUnreachableResumeAddressEndsInANewSession() throws InterruptedException {
        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHelloAndAnswerHeartbeats();
        client.takePayload(2);
        client.send(
            """
                {"op": 0, "s": 1, "t": "READY", "d": {"session_id": "s", "resume_gateway_url": "ws://localhost:1",
                    "user": {"id": "42"}}}""");

        awaitStatus(DiscordGatewayStatus.CONNECTED);

        client.drop();

        assertIdentifies(fakeDiscord.takeClient());
    }

    @Test
    void testASilentServerIsLeft() throws InterruptedException {
        connection = createConnection(Duration.ofHours(1), Duration.ofHours(1), Duration.ofSeconds(1));

        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        assertThat(client.takeCloseCode()).isEqualTo(4000);
        assertIdentifies(fakeDiscord.takeClient());
    }

    @Test
    void testAConnectionThatIsNeverConfirmedIsLeft() throws InterruptedException {
        connection = createConnection(Duration.ofHours(1), Duration.ofHours(1), Duration.ofSeconds(1));

        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHello(LONG_INTERVAL);
        client.takePayload(2);

        assertThat(client.takeCloseCode()).isEqualTo(4000);
        assertIdentifies(fakeDiscord.takeClient());
        assertThat(listAppender.list).extracting(ILoggingEvent::getFormattedMessage)
            .anySatisfy(message -> assertThat(message).contains("did not confirm", "bot-1"));
    }

    @Test
    void testAResumeThatIsNeverConfirmedEndsInANewSession() throws InterruptedException {
        FakeDiscord.Client client = connectWithHeartbeats();

        client.drop();

        FakeDiscord.Client nextClient = fakeDiscord.takeClient();

        for (int count = 0; count < 20 && nextClient.getPath()
            .startsWith("/resume"); count++) {

            nextClient.close(4000);

            nextClient = fakeDiscord.takeClient();
        }

        assertIdentifies(nextClient);
    }

    @Test
    void testManyFailedTriesLogAWarning() throws InterruptedException {
        connection.start();

        for (int count = 0; count < 6; count++) {
            FakeDiscord.Client client = fakeDiscord.takeClient();

            client.close(4000);
        }

        fakeDiscord.takeClient();

        assertThat(listAppender.list).anySatisfy(loggingEvent -> {
            assertThat(loggingEvent.getLevel()).isEqualTo(Level.WARN);
            assertThat(loggingEvent.getFormattedMessage()).contains("bot-1", "is not connected after");
        });
    }

    @Test
    void testAnOrdinaryCloseCodeResumes() throws InterruptedException {
        FakeDiscord.Client client = connect();

        client.close(4000);

        assertResumes(fakeDiscord.takeClient(), "session-1", 1);
    }

    @Test
    void testMessageContentRefusedTwiceStops() throws InterruptedException {
        connection.start();

        for (int count = 0; count < 2; count++) {
            FakeDiscord.Client client = fakeDiscord.takeClient();

            client.sendHello(LONG_INTERVAL);
            client.close(4014);
        }

        awaitStatus(DiscordGatewayStatus.FAILED);

        assertThat(fakeDiscord.hasNoMoreClients(200)).isTrue();
    }

    @Test
    void testASuccessfulResumeStartsTheDelaysAnew() throws InterruptedException {
        List<Long> delays = new CopyOnWriteArrayList<>();

        ScheduledExecutorService recordingScheduledExecutorService = new ScheduledThreadPoolExecutor(1) {

            @Override
            public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
                delays.add(unit.toMillis(delay));

                return super.schedule(command, delay, unit);
            }
        };

        try {
            connection = createConnection(
                new DiscordGatewayTimings(
                    Duration.ofMillis(40), Duration.ofSeconds(1), () -> Duration.ofMillis(5), Duration.ofMillis(200),
                    Duration.ofSeconds(10), Duration.ofHours(1), Duration.ofHours(1), () -> 0),
                recordingScheduledExecutorService);

            FakeDiscord.Client client = connectWithHeartbeats();

            for (int count = 0; count < 3; count++) {
                client.drop();

                client = fakeDiscord.takeClient();

                client.sendHelloAndAnswerHeartbeats();
                client.takePayload(6);
                client.send("{\"op\": 0, \"s\": 7, \"t\": \"RESUMED\", \"d\": {}}");

                awaitStatus(DiscordGatewayStatus.CONNECTED);
            }

            assertThat(delays).filteredOn(delay -> delay == 40)
                .hasSize(3);
            assertThat(delays).doesNotContain(80L);
        } finally {
            connection.close();

            recordingScheduledExecutorService.shutdownNow();
        }
    }

    @Test
    void testAButtonPressReachesTheListener() throws InterruptedException {
        FakeDiscord.Client client = connect();

        client.send("{\"op\": 0, \"s\": 2, \"t\": \"INTERACTION_CREATE\", \"d\": {\"id\": \"i1\", \"type\": 3}}");

        assertThat(interactions.poll(10, TimeUnit.SECONDS)).isEqualTo(Map.of("id", "i1", "type", 3));
        assertThat(messages).isEmpty();
    }

    @Test
    void testAFailingListenerDoesNotCloseTheConnection() throws InterruptedException {
        FakeDiscord.Client client = connect();

        client.sendMessage(2, "fail", "Hello");
        client.sendMessage(3, "m2", "Hello");

        assertThat(takeMessage()).containsEntry("id", "m2");
        assertThat(connection.getStatus()).isEqualTo(DiscordGatewayStatus.CONNECTED);
    }

    @Test
    void testLogsHoldNoSecrets() throws InterruptedException {
        FakeDiscord.Client client = connectWithHeartbeats();

        client.sendMessage(2, "fail", "message-text");
        client.sendMessage(3, "m2", "message-text");

        takeMessage();

        client.drop();

        assertResumes(fakeDiscord.takeClient(), "session-1", 3);

        assertThat(listAppender.list).isNotEmpty()
            .allSatisfy(loggingEvent -> {
                String text = loggingEvent.getFormattedMessage() + loggingEvent.getThrowableProxy();

                assertThat(text).doesNotContain("token-1", "session-1", "/resume", "message-text");
            });
    }

    private void assertIdentifies(FakeDiscord.Client client) throws InterruptedException {
        assertThat(client.getPath()).isEqualTo("/?v=10&encoding=json");

        client.sendHello(LONG_INTERVAL);

        assertThat(client.takePayload(2)).isNotNull();
    }

    private void assertResumes(FakeDiscord.Client client, String sessionId, int sequence) throws InterruptedException {
        client.sendHello(LONG_INTERVAL);

        assertThat(client.takePayload(6)
            .get("d"))
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsEntry("session_id", sessionId)
                .containsEntry("seq", sequence);
    }

    private void awaitStatus(DiscordGatewayStatus status) {
        await().atMost(Duration.ofSeconds(10))
            .pollInterval(Duration.ofMillis(5))
            .until(() -> connection.getStatus() == status);
    }

    private FakeDiscord.Client connect() throws InterruptedException {
        return connect(client -> client.sendHello(LONG_INTERVAL));
    }

    private FakeDiscord.Client connect(Consumer<FakeDiscord.Client> helloConsumer) throws InterruptedException {
        connection.start();

        FakeDiscord.Client client = fakeDiscord.takeClient();

        helloConsumer.accept(client);

        client.takePayload(2);
        client.sendReady(1, "session-1");

        awaitStatus(DiscordGatewayStatus.CONNECTED);

        return client;
    }

    private FakeDiscord.Client connectWithHeartbeats() throws InterruptedException {
        return connect(FakeDiscord.Client::sendHelloAndAnswerHeartbeats);
    }

    private DiscordGatewayConnection createConnection(Duration failedRetryDelay, Duration tokenCheckInterval) {
        return createConnection(failedRetryDelay, tokenCheckInterval, Duration.ofSeconds(10));
    }

    private DiscordGatewayConnection createConnection(
        Duration failedRetryDelay, Duration tokenCheckInterval, Duration readyTimeout) {

        DiscordGatewayTimings discordGatewayTimings = new DiscordGatewayTimings(
            Duration.ofMillis(1), Duration.ofMillis(20), () -> Duration.ofMillis(5), Duration.ofMillis(200),
            readyTimeout, failedRetryDelay, tokenCheckInterval, () -> 0.5);

        return createConnection(discordGatewayTimings, scheduledExecutorService);
    }

    private DiscordGatewayConnection createConnection(
        DiscordGatewayTimings discordGatewayTimings, ScheduledExecutorService connectionScheduledExecutorService) {

        return new DiscordGatewayConnection(
            "bot-1", token::get, new DiscordRestClient(fakeDiscord.getBaseUri(), httpClient, jsonMapper), httpClient,
            jsonMapper, executorService, connectionScheduledExecutorService, discordGatewayTimings,
            new QueueingGatewayListener());
    }

    private static Logger getClientLogger() {
        return (Logger) LoggerFactory.getLogger("com.bytechef.platform.discord.gateway.client");
    }

    private static int getIntents(FakeDiscord.Client client) throws InterruptedException {
        Map<?, ?> data = (Map<?, ?>) client.takePayload(2)
            .get("d");

        return (int) data.get("intents");
    }

    private Map<String, Object> takeMessage() throws InterruptedException {
        Map<String, ?> message = messages.poll(10, TimeUnit.SECONDS);

        assertThat(message).isNotNull();

        return Map.copyOf(message);
    }

    private final class QueueingGatewayListener implements DiscordGatewayListener {

        @Override
        public void onInteraction(Map<String, ?> interaction) {
            interactions.add(interaction);
        }

        @Override
        public void onMessage(Map<String, ?> message) {
            if ("fail".equals(message.get("id"))) {
                throw new IllegalStateException("message-text");
            }

            messages.add(message);
        }
    }
}
