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

package com.bytechef.platform.discord.gateway.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.discord.gateway.bot.DiscordBotConnection;
import com.bytechef.platform.discord.gateway.bot.DiscordBotConnectionFactory;
import com.bytechef.platform.discord.gateway.bot.DiscordBotMessageListener;
import com.bytechef.platform.discord.gateway.claim.DiscordBotClaims;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayConnection;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayStatus;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayTimings;
import com.bytechef.platform.discord.gateway.client.DiscordRestClient;
import com.bytechef.platform.discord.gateway.client.FakeDiscord;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.discord.gateway.event.DiscordBotsChangedEvent;
import com.bytechef.tenant.TenantContext;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongPredicate;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class DiscordBotManagerTest {

    private static final DiscordBot BOT = createDiscordBot("bot-1", "workflow-1", 1);
    private static final Duration LONG = Duration.ofHours(1);
    private static final DiscordBotManagerTimings TIMINGS = new DiscordBotManagerTimings(
        LONG, Duration.ofMillis(50), Duration.ofMillis(20), LONG, Duration.ofSeconds(10));
    private static final DiscordBotManagerTimings SHORT_DEADLINE_TIMINGS = new DiscordBotManagerTimings(
        LONG, Duration.ofMillis(50), Duration.ofMillis(20), Duration.ofMillis(600), Duration.ofSeconds(10));

    private final DiscordBotClaims discordBotClaims = mock(DiscordBotClaims.class);
    private final DiscordBotConnectionFactory discordBotConnectionFactory = mock(DiscordBotConnectionFactory.class);
    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();
    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();
    private final CountDownLatch hangingLatch = new CountDownLatch(1);
    private final ScheduledExecutorService passScheduledExecutorService = createScheduledExecutorService();
    private final List<TestBot> testBots = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService timerScheduledExecutorService = createScheduledExecutorService();

    private volatile Claimer claimer = botId -> true;
    private DiscordBotManager discordBotManager;
    private volatile Runnable releaseListener = () -> {};
    private volatile BotReader botReader = () -> new DiscordBots(List.of(), Set.of());

    @BeforeEach
    void beforeEach() {
        when(discordBotClaims.claimOrRenew(anyString())).thenAnswer(
            invocation -> claimer.claimOrRenew(invocation.getArgument(0)));
        doAnswer(invocation -> {
            releaseListener.run();

            return null;
        }).when(discordBotClaims)
            .release(anyString());
        when(discordBotConnectionFactory.create(any())).thenAnswer(invocation -> {
            TestBot testBot = new TestBot(invocation.getArgument(0));

            testBots.add(testBot);

            return testBot.discordBotConnection;
        });

        discordBotManager = createDiscordBotManager(discordBotConnectionFactory, TIMINGS);
    }

    @AfterEach
    void afterEach() {
        hangingLatch.countDown();

        discordBotManager.destroy();

        executorService.shutdownNow();
    }

    @Test
    void testClaimedBotIsConnected() {
        start(BOT);

        awaitStartedBots(1);

        verify(testBots.getFirst().discordGatewayConnection, timeout(5000)).start();
    }

    @Test
    void testBotOfAnotherServerIsNotConnected() {
        claimer = botId -> !"bot-1".equals(botId);

        start(BOT, createDiscordBot("bot-2", "workflow-2", 2));

        awaitStartedBots(1);
        waitForPasses();

        assertThat(getStartedBotIds()).containsExactly("bot-2");
    }

    @Test
    void testBotTakenByAnotherServerIsClosed() {
        start(BOT);
        awaitStartedBots(1);

        claimer = botId -> !"bot-1".equals(botId);

        awaitClosed(testBots.getFirst());
    }

    @Test
    void testRemovedBotIsClosedAndReleased() {
        start(BOT);
        awaitStartedBots(1);

        setBots();

        awaitClosed(testBots.getFirst());

        verify(discordBotClaims, timeout(5000)).release("bot-1");
    }

    @Test
    void testPublishingAgainKeepsTheConnection() {
        start(BOT);
        awaitStartedBots(1);

        setBots(createDiscordBot("bot-1", "workflow-1", 1));
        waitForPasses();

        assertThat(testBots).hasSize(1);
        assertThat(testBots.getFirst().closed).hasValue(0);
    }

    @Test
    void testChangedSettingsApplyWithoutANewConnection() {
        start(BOT);
        awaitStartedBots(1);

        DiscordBot changedBot = new DiscordBot("public", "bot-1", "workflow-1", 1, "700", false);

        setBots(changedBot);

        TestBot testBot = testBots.getFirst();

        await().until(() -> changedBot.equals(testBot.discordBotConnection.getDiscordBot()));

        assertThat(testBots).hasSize(1);
        assertThat(testBot.closed).hasValue(0);
    }

    @Test
    void testBotOfAnotherWorkflowIsConnectedAnew() {
        start(BOT);
        awaitStartedBots(1);

        setBots(createDiscordBot("bot-1", "workflow-2", 1));

        awaitClosed(testBots.getFirst());
        awaitStartedBots(2);
    }

    @Test
    void testAnotherBotOfTheSameWorkflowClosesTheOldOne() {
        start(BOT);
        awaitStartedBots(1);

        setBots(createDiscordBot("bot-2", "workflow-1", 2));

        awaitClosed(testBots.getFirst());
        awaitStartedBots(2);

        assertThat(getStartedBotIds()).containsExactly("bot-1", "bot-2");
    }

    @Test
    void testTheSameBotTwiceConnectsOnce() {
        start(
            new DiscordBot("tenant2", "bot-1", "workflow-1", 1, null, true),
            new DiscordBot("tenant1", "bot-1", "workflow-3", 1, null, true),
            new DiscordBot("tenant1", "bot-1", "workflow-2", 1, null, true));

        awaitStartedBots(1);
        waitForPasses();

        assertThat(testBots).hasSize(1);
        assertThat(testBots.getFirst().discordBotConnection.getDiscordBot()).isEqualTo(
            new DiscordBot("tenant1", "bot-1", "workflow-2", 1, null, true));
    }

    @Test
    void testALaterWorkflowDoesNotDisplaceAConnectedBot() {
        DiscordBot connectedBot = new DiscordBot("tenant2", "bot-1", "workflow-2", 2, null, true);

        start(connectedBot);
        awaitStartedBots(1);

        setBots(new DiscordBot("tenant1", "bot-1", "workflow-1", 1, null, true), connectedBot);
        waitForPasses();

        assertThat(testBots).hasSize(1);
        assertThat(testBots.getFirst().closed).hasValue(0);
    }

    @Test
    void testABotWithARefusedTokenGivesWayToTheNextWorkflow() {
        DiscordBot refusedBot = new DiscordBot("tenant1", "bot-1", "workflow-1", 1, null, true);
        DiscordBot nextBot = new DiscordBot("tenant2", "bot-1", "workflow-2", 2, null, true);

        start(refusedBot, nextBot);
        awaitStartedBots(1);

        testBots.getFirst().status = DiscordGatewayStatus.FAILED;

        setBots(refusedBot, nextBot);

        awaitClosed(testBots.getFirst());
        awaitStartedBots(2);

        assertThat(testBots.getLast().discordBotConnection.getDiscordBot()).isEqualTo(nextBot);

        setBots(refusedBot, nextBot);
        waitForPasses();

        assertThat(testBots).hasSize(2);
        assertThat(testBots.getLast().closed).hasValue(0);
    }

    @Test
    void testABotWhoseTokensAreAllRefusedStaysWhereItIs() {
        DiscordBot firstBot = new DiscordBot("tenant1", "bot-1", "workflow-1", 1, null, true);
        DiscordBot secondBot = new DiscordBot("tenant2", "bot-1", "workflow-2", 2, null, true);

        start(firstBot, secondBot);
        awaitStartedBots(1);

        testBots.getFirst().status = DiscordGatewayStatus.FAILED;

        setBots(firstBot, secondBot);
        awaitStartedBots(2);

        testBots.getLast().status = DiscordGatewayStatus.FAILED;

        setBots(firstBot, secondBot);
        waitForPasses();

        assertThat(testBots).hasSize(2);
        assertThat(testBots.getLast().closed).hasValue(0);
    }

    @Test
    void testAnUnreadableTenantTakesItsReadableChanges() {
        start(new DiscordBot("tenant2", "bot-1", "workflow-1", 1, null, true));
        awaitStartedBots(1);

        setBots(
            new DiscordBots(
                List.of(new DiscordBot("tenant2", "bot-2", "workflow-1", 2, null, true)), Set.of("tenant2")));

        awaitClosed(testBots.getFirst());
        awaitStartedBots(2);
    }

    @Test
    void testAnErrorWhileReadingDoesNotStopLaterReads() {
        AtomicInteger reads = new AtomicInteger();

        botReader = () -> {
            reads.incrementAndGet();

            throw new NoClassDefFoundError();
        };

        discordBotManager.start();

        await().until(() -> reads.get() == 1);

        waitForPasses();
        setBots(BOT);

        awaitStartedBots(1);
    }

    @Test
    void testAnErrorWhileClaimingDoesNotStopLaterPasses() {
        AtomicInteger claims = new AtomicInteger();

        claimer = botId -> {
            if (claims.incrementAndGet() <= 2) {
                throw new NoClassDefFoundError();
            }

            return true;
        };

        start(BOT);

        awaitStartedBots(1);
    }

    @Test
    void testTheTokenIsReadInTheTenantOfTheBot() throws Exception {
        try (FakeDiscord fakeDiscord = new FakeDiscord(jsonMapper)) {
            startWithFakeDiscord(
                fakeDiscord, connectionId -> false, new DiscordBot("tenant2", "bot-1", "workflow-1", 1, null, true));

            FakeDiscord.Client client = fakeDiscord.takeClient();

            client.sendHello(60_000);

            assertThat(getToken(client.takePayload(2))).isEqualTo("tenant2-token-1");
        }
    }

    @Test
    void testAFailingListKeepsTheBots() {
        start(BOT);
        awaitStartedBots(1);

        AtomicInteger reads = new AtomicInteger();

        botReader = () -> {
            reads.incrementAndGet();

            throw new IllegalStateException("unavailable");
        };

        discordBotManager.onDiscordBotsChangedEvent(new DiscordBotsChangedEvent());

        await().until(() -> reads.get() == 1);

        waitForPasses();

        assertThat(testBots.getFirst().closed).hasValue(0);

        setBots();

        awaitClosed(testBots.getFirst());
    }

    @Test
    void testAnUnreadableTenantKeepsItsBots() {
        DiscordBot tenantBot = new DiscordBot("tenant2", "bot-2", "workflow-2", 2, null, true);

        start(BOT, tenantBot);
        awaitStartedBots(2);

        setBots(new DiscordBots(List.of(), Set.of("tenant2")));

        awaitClosed(getTestBot("bot-1"));
        waitForPasses();

        assertThat(getTestBot("bot-2").closed).hasValue(0);

        setBots(new DiscordBots(List.of(), Set.of("tenant2")));
        waitForPasses();

        assertThat(getTestBot("bot-2").closed).hasValue(0);

        setBots();

        awaitClosed(getTestBot("bot-2"));
    }

    @Test
    void testAFailingCacheClosesAtTheDeadline() {
        discordBotManager = createDiscordBotManager(discordBotConnectionFactory, SHORT_DEADLINE_TIMINGS);

        start(BOT);
        awaitStartedBots(1);

        long startNanoTime = System.nanoTime();

        claimer = botId -> {
            throw new IllegalStateException("redis");
        };

        awaitClosed(testBots.getFirst());

        assertThat(Duration.ofNanos(System.nanoTime() - startNanoTime)).isGreaterThan(Duration.ofMillis(300));
    }

    @Test
    void testBotsAreClosedAtTheDeadlineWhileAPassHangs() {
        discordBotManager = createDiscordBotManager(discordBotConnectionFactory, SHORT_DEADLINE_TIMINGS);

        start(BOT);
        awaitStartedBots(1);

        claimer = botId -> hangingLatch.await(30, TimeUnit.SECONDS);

        awaitClosed(testBots.getFirst());
    }

    @Test
    void testALateAnswerDoesNotStartABot() {
        discordBotManager = createDiscordBotManager(discordBotConnectionFactory, SHORT_DEADLINE_TIMINGS);

        AtomicInteger claims = new AtomicInteger();

        claimer = botId -> {
            claims.incrementAndGet();

            Thread.sleep(700);

            return true;
        };

        start(BOT);

        await().atMost(Duration.ofSeconds(20))
            .until(() -> claims.get() >= 2);

        assertThat(testBots).isEmpty();
    }

    @Test
    void testABotIsConnectedAgainAfterAnOutage() {
        discordBotManager = createDiscordBotManager(discordBotConnectionFactory, SHORT_DEADLINE_TIMINGS);

        start(BOT);
        awaitStartedBots(1);

        claimer = botId -> {
            throw new IllegalStateException("redis");
        };

        awaitClosed(testBots.getFirst());

        claimer = botId -> true;

        awaitStartedBots(2);
    }

    @Test
    void testAnEventReadsTheListAtOnce() {
        start();

        setBots(BOT);

        awaitStartedBots(1);
    }

    @Test
    void testAnEventDuringAReadCausesOneMore() {
        AtomicInteger reads = new AtomicInteger();

        botReader = () -> {
            if (reads.incrementAndGet() == 1) {
                assertThat(hangingLatch.await(30, TimeUnit.SECONDS)).isTrue();
            }

            return new DiscordBots(List.of(), Set.of());
        };

        discordBotManager.start();

        await().until(() -> reads.get() == 1);

        discordBotManager.onDiscordBotsChangedEvent(new DiscordBotsChangedEvent());
        discordBotManager.onDiscordBotsChangedEvent(new DiscordBotsChangedEvent());

        waitForPasses();

        assertThat(reads).hasValue(1);

        hangingLatch.countDown();

        await().until(() -> reads.get() == 2);

        waitForPasses();

        assertThat(reads).hasValue(2);
    }

    @Test
    void testShutdownFinishesMessagesAndReleases() {
        start(BOT);
        awaitStartedBots(1);

        TestBot testBot = testBots.getFirst();

        testBot.discordBotConnection.startMessage();

        AtomicInteger messagesInWorkAtRelease = new AtomicInteger(-1);

        releaseListener = () -> messagesInWorkAtRelease.set(testBot.discordBotConnection.getMessagesInWork());

        executorService.execute(() -> {
            await().until(() -> testBot.closed.get() == 1);

            testBot.discordBotConnection.finishMessage();
        });

        discordBotManager.stop();

        assertThat(testBot.closed).hasValue(1);
        assertThat(messagesInWorkAtRelease).hasValue(0);
        assertThat(discordBotManager.isRunning()).isFalse();
    }

    @Test
    void testShutdownDoesNotWaitForeverForAMessage() {
        discordBotManager = createDiscordBotManager(
            discordBotConnectionFactory,
            new DiscordBotManagerTimings(
                LONG, Duration.ofMillis(50), Duration.ofMillis(20), LONG, Duration.ofMillis(500)));

        start(BOT);
        awaitStartedBots(1);

        testBots.getFirst().discordBotConnection.startMessage();

        long startNanoTime = System.nanoTime();

        discordBotManager.stop();

        assertThat(Duration.ofNanos(System.nanoTime() - startNanoTime)).isLessThan(Duration.ofSeconds(5));

        verify(discordBotClaims).release("bot-1");
    }

    @Test
    void testStoppedManagerCanStartAgain() {
        start(BOT);
        awaitStartedBots(1);

        discordBotManager.stop();
        discordBotManager.start();

        awaitStartedBots(2);
    }

    @Test
    void testAConnectThatHangsDoesNotDelayThePass() throws Exception {
        try (FakeDiscord fakeDiscord = new FakeDiscord(jsonMapper)) {
            startWithFakeDiscord(fakeDiscord, connectionId -> connectionId == 1,
                createDiscordBot("bot-1", "workflow-1", 1),
                createDiscordBot("bot-2", "workflow-2", 2));

            FakeDiscord.Client client = fakeDiscord.takeClient();

            client.sendHello(60_000);

            assertThat(getToken(client.takePayload(2))).isEqualTo("public-token-2");
        }
    }

    @Test
    void testAHangingPassDoesNotStopHeartbeats() throws Exception {
        try (FakeDiscord fakeDiscord = new FakeDiscord(jsonMapper)) {
            startWithFakeDiscord(fakeDiscord, connectionId -> connectionId == 1,
                createDiscordBot("bot-1", "workflow-1", 1),
                createDiscordBot("bot-2", "workflow-2", 2));

            FakeDiscord.Client client = fakeDiscord.takeClient();

            claimer = botId -> hangingLatch.await(30, TimeUnit.SECONDS);

            waitForPasses();

            client.sendHello(1000);

            assertThat(client.takePayload(1)).containsKey("d");

            client.send("{\"op\": 11}");

            assertThat(client.takePayload(1)).containsKey("d");
        }
    }

    private void awaitClosed(TestBot testBot) {
        await().atMost(Duration.ofSeconds(10))
            .until(() -> testBot.closed.get() == 1);
    }

    private void awaitStartedBots(int count) {
        await().atMost(Duration.ofSeconds(10))
            .until(() -> testBots.size() == count);
    }

    private static DiscordBot createDiscordBot(String botId, String workflowExecutionId, long connectionId) {
        return new DiscordBot("public", botId, workflowExecutionId, connectionId, null, true);
    }

    private DiscordBotManager createDiscordBotManager(
        DiscordBotConnectionFactory connectionFactory, DiscordBotManagerTimings timings) {

        return new DiscordBotManager(
            discordBotClaims, connectionFactory, this::readBots, timings, executorService,
            passScheduledExecutorService, timerScheduledExecutorService);
    }

    private static ScheduledExecutorService createScheduledExecutorService() {
        return Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform()
                .daemon()
                .factory());
    }

    private List<String> getStartedBotIds() {
        return testBots.stream()
            .map(testBot -> testBot.discordBotConnection.getDiscordBot())
            .map(DiscordBot::botId)
            .toList();
    }

    private TestBot getTestBot(String botId) {
        return testBots.stream()
            .filter(testBot -> botId.equals(testBot.discordBotConnection.getDiscordBot()
                .botId()))
            .findFirst()
            .orElseThrow();
    }

    private static @Nullable Object getToken(Map<String, Object> payload) {
        return payload.get("d") instanceof Map<?, ?> data ? data.get("token") : null;
    }

    private DiscordBots readBots() {
        try {
            return botReader.getDiscordBots();
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void setBots(DiscordBot... discordBots) {
        setBots(new DiscordBots(List.of(discordBots), Set.of()));
    }

    private void setBots(DiscordBots discordBots) {
        CountDownLatch readLatch = new CountDownLatch(1);

        botReader = () -> {
            readLatch.countDown();

            return discordBots;
        };

        discordBotManager.onDiscordBotsChangedEvent(new DiscordBotsChangedEvent());

        await().until(() -> readLatch.getCount() == 0);
    }

    private void start(DiscordBot... discordBots) {
        botReader = () -> new DiscordBots(List.of(discordBots), Set.of());

        discordBotManager.start();
    }

    private void startWithFakeDiscord(
        FakeDiscord fakeDiscord, LongPredicate hangingPredicate, DiscordBot... discordBots) {

        ConnectionService connectionService = mock(ConnectionService.class);

        when(connectionService.getConnection(anyLong())).thenAnswer(invocation -> {
            long connectionId = invocation.getArgument(0);
            String tenantId = TenantContext.getCurrentTenantId();

            if (hangingPredicate.test(connectionId)) {
                assertThat(hangingLatch.await(30, TimeUnit.SECONDS)).isTrue();
            }

            Connection connection = mock(Connection.class);

            doAnswer(getParametersInvocation -> Map.of("token", " " + tenantId + "-token-" + connectionId + " "))
                .when(connection)
                .getParameters();

            return connection;
        });

        HttpClient httpClient = HttpClient.newHttpClient();

        DiscordBotConnectionFactory connectionFactory = new DiscordBotConnectionFactory(
            connectionService, mock(DiscordBotMessageListener.class), DiscordGatewayTimings.createDefault(),
            new DiscordRestClient(fakeDiscord.getBaseUri(), httpClient, jsonMapper), executorService, httpClient,
            jsonMapper, timerScheduledExecutorService);

        discordBotManager = createDiscordBotManager(
            connectionFactory,
            new DiscordBotManagerTimings(
                LONG, Duration.ofMillis(50), Duration.ofMillis(20), LONG, Duration.ofMillis(500)));

        start(discordBots);
    }

    private void waitForPasses() {
        await().pollDelay(Duration.ofMillis(200))
            .until(() -> true);
    }

    @FunctionalInterface
    private interface BotReader {

        DiscordBots getDiscordBots() throws InterruptedException;
    }

    @FunctionalInterface
    private interface Claimer {

        boolean claimOrRenew(String botId) throws InterruptedException;
    }

    private static final class TestBot {

        private final AtomicInteger closed = new AtomicInteger();
        private final DiscordBotConnection discordBotConnection;
        private final DiscordGatewayConnection discordGatewayConnection = mock(DiscordGatewayConnection.class);
        private volatile DiscordGatewayStatus status = DiscordGatewayStatus.CONNECTED;

        private TestBot(DiscordBot discordBot) {
            when(discordGatewayConnection.getStatus()).thenAnswer(invocation -> status);
            doAnswer(invocation -> closed.incrementAndGet()).when(discordGatewayConnection)
                .close();

            this.discordBotConnection = new DiscordBotConnection(
                discordBot, mock(DiscordBotMessageListener.class), () -> "token", listener -> discordGatewayConnection);
        }
    }
}
