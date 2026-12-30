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

package com.bytechef.platform.discord.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.component.trigger.WebhookRequest.WebhookBodyImpl;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.discord.gateway.bot.DiscordBotConnectionFactory;
import com.bytechef.platform.discord.gateway.claim.DiscordBotClaims;
import com.bytechef.platform.discord.gateway.claim.SharedCacheContextRunners;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayTimings;
import com.bytechef.platform.discord.gateway.client.DiscordRestClient;
import com.bytechef.platform.discord.gateway.client.FakeDiscord;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.discord.gateway.domain.DiscordTypedMessage;
import com.bytechef.platform.discord.gateway.handler.DiscordEventHandler;
import com.bytechef.platform.discord.gateway.manager.DiscordBotManager;
import com.bytechef.platform.discord.gateway.manager.DiscordBotManagerTimings;
import com.bytechef.platform.discord.gateway.message.DiscordConversationQueue;
import com.bytechef.platform.discord.gateway.message.DiscordMessageHandler;
import com.bytechef.platform.discord.gateway.message.DiscordMessageRetry;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okio.Buffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.cache.CacheManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Testcontainers
class DiscordGatewayIntTest {

    private static final String CACHE_NAME = "claims";
    private static final int HEARTBEAT_INTERVAL = 60_000;
    private static final Duration TIME_TO_LIVE = Duration.ofSeconds(10);
    private static final DiscordBotManagerTimings TIMINGS = new DiscordBotManagerTimings(
        Duration.ofSeconds(1), Duration.ofMillis(200), Duration.ofMillis(50), Duration.ofSeconds(6),
        Duration.ofSeconds(2));

    @Container
    private static final GenericContainer<?> redis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    private final DiscordEventHandler discordEventHandler = mock(DiscordEventHandler.class);
    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();
    private final List<Object> startedMessages = new CopyOnWriteArrayList<>();
    private final WebhookWorkflowExecutor webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);

    private FakeDiscord fakeDiscord;

    @BeforeEach
    void beforeEach() throws Exception {
        fakeDiscord = new FakeDiscord(jsonMapper);

        doAnswer(invocation -> {
            WebhookRequest webhookRequest = invocation.getArgument(1);

            WebhookBodyImpl webhookBody = webhookRequest.body();

            return startedMessages.add(((Map<?, ?>) webhookBody.getContent()).get("message"));
        }).when(webhookWorkflowExecutor)
            .executeAsync(any(), any());
    }

    @AfterEach
    void afterEach() throws Exception {
        fakeDiscord.close();
    }

    @Test
    void testAnotherServerTakesOverWhenTheFirstStops() {
        runWithTwoServers("bot-stop", (firstServer, secondServer) -> {
            FakeDiscord.Client firstClient = connectFirst(firstServer, secondServer);

            sendMessage(firstClient, 2, "before");
            awaitStartedMessages("before");

            firstServer.discordBotManager.stop();

            FakeDiscord.Client secondClient = identify();

            sendMessage(secondClient, 2, "after");
            awaitStartedMessages("before", "after");

            assertThat(firstClient.takeCloseCode()).isEqualTo(1000);
        });
    }

    @Test
    void testAnotherServerTakesOverAfterACrash() {
        runWithTwoServers("bot-crash", (firstServer, secondServer) -> {
            FakeDiscord.Client firstClient = connectFirst(firstServer, secondServer);

            firstServer.passScheduledExecutorService.shutdownNow();

            assertThat(firstClient.takeCloseCode()).isNotNull();
            assertThat(fakeDiscord.hasNoMoreClients(200)).isTrue();

            FakeDiscord.Client secondClient = identify();

            sendMessage(secondClient, 2, "after");
            awaitStartedMessages("after");
        });
    }

    @Test
    void testAMessageSentWhileTheConnectionIsLostArrivesAfterTheResume() {
        runWithTwoServers("bot-resume", (firstServer, secondServer) -> {
            FakeDiscord.Client client = connectFirst(firstServer, secondServer);

            sendMessage(client, 2, "before");
            awaitStartedMessages("before");

            client.drop();

            FakeDiscord.Client resumedClient = fakeDiscord.takeClient();

            resumedClient.sendHello(HEARTBEAT_INTERVAL);

            assertThat(resumedClient.takePayload(6)).containsKey("d");

            sendMessage(resumedClient, 3, "missed");
            awaitStartedMessages("before", "missed");
        });
    }

    @Test
    void testAPressIsAnsweredOverTheConnection() {
        when(discordEventHandler.onInteraction(any(), any())).thenReturn(Map.of("type", 6));

        fakeDiscord.respond("POST /api/interactions/i1/interaction-token/callback", 204, "");

        runWithTwoServers("bot-press", (firstServer, secondServer) -> {
            FakeDiscord.Client client = connectFirst(firstServer, secondServer);

            sendPress(client, 2, "i1");

            assertThat(takeCallbackBody()).isEqualTo("{\"type\":6}");
            assertThat(startedMessages).isEmpty();
        });
    }

    @Test
    void testAFailedPressAnswerKeepsTheConnection() {
        when(discordEventHandler.onInteraction(any(), any())).thenReturn(Map.of("type", 6));

        runWithTwoServers("bot-late-press", (firstServer, secondServer) -> {
            FakeDiscord.Client client = connectFirst(firstServer, secondServer);

            sendPress(client, 2, "i1");

            assertThat(takeCallbackBody()).isEqualTo("{\"type\":6}");

            sendMessage(client, 3, "after");
            awaitStartedMessages("after");
        });
    }

    @Test
    void testATypedAnswerStartsNoRun() {
        when(discordEventHandler.onMessage(any(), any())).thenAnswer(invocation -> {
            DiscordTypedMessage discordTypedMessage = invocation.getArgument(1);

            return "Graz".equals(discordTypedMessage.text());
        });

        runWithTwoServers("bot-answer", (firstServer, secondServer) -> {
            FakeDiscord.Client client = connectFirst(firstServer, secondServer);

            sendMessage(client, 2, "Book a trip");
            awaitStartedMessages("Book a trip");

            sendMessage(client, 3, "Graz");
            sendMessage(client, 4, "Thanks");
            awaitStartedMessages("Book a trip", "Thanks");
        });
    }

    private void awaitStartedMessages(String... messages) {
        await().atMost(Duration.ofSeconds(10))
            .untilAsserted(() -> assertThat(startedMessages).contains(messages[messages.length - 1]));

        assertThat(startedMessages).containsExactly((Object[]) messages);
    }

    private FakeDiscord.Client connectFirst(Server firstServer, Server secondServer) throws InterruptedException {
        firstServer.discordBotManager.start();

        FakeDiscord.Client client = identify();

        secondServer.discordBotManager.start();

        assertThat(fakeDiscord.hasNoMoreClients(1000)).isTrue();

        return client;
    }

    private Server createServer(CacheManager cacheManager, String botId) {
        ConnectionService connectionService = mock(ConnectionService.class);
        ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();
        HttpClient httpClient = HttpClient.newHttpClient();
        ScheduledExecutorService passScheduledExecutorService = createScheduledExecutorService();
        ScheduledExecutorService timerScheduledExecutorService = createScheduledExecutorService();
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 5, "uuid", "trigger_1");

        when(connectionService.getConnection(anyLong())).thenAnswer(invocation -> {
            Connection connection = mock(Connection.class);

            doAnswer(getParametersInvocation -> Map.of("token", "token-1")).when(connection)
                .getParameters();

            return connection;
        });

        DiscordRestClient discordRestClient = new DiscordRestClient(fakeDiscord.getBaseUri(), httpClient, jsonMapper);
        DiscordGatewayTimings discordGatewayTimings = new DiscordGatewayTimings(
            Duration.ofMillis(20), Duration.ofMillis(100), () -> Duration.ofMillis(20), Duration.ofMillis(500),
            Duration.ofSeconds(10), Duration.ofHours(1), Duration.ofHours(1), () -> 1);

        DiscordMessageHandler discordMessageHandler = new DiscordMessageHandler(
            new DiscordConversationQueue(executorService), new DiscordMessageRetry(), discordRestClient,
            () -> discordEventHandler, executorService, jsonMapper, webhookWorkflowExecutor);

        DiscordBotManager discordBotManager = new DiscordBotManager(
            new DiscordBotClaims(cacheManager, CACHE_NAME, "server-" + System.nanoTime()),
            new DiscordBotConnectionFactory(
                connectionService, discordMessageHandler, discordGatewayTimings, discordRestClient, executorService,
                httpClient, jsonMapper, timerScheduledExecutorService),
            () -> new DiscordBots(
                List.of(new DiscordBot("public", botId, workflowExecutionId.toString(), 1, null, true)), Set.of()),
            TIMINGS, executorService, passScheduledExecutorService, timerScheduledExecutorService);

        return new Server(discordBotManager, executorService, passScheduledExecutorService);
    }

    private static ScheduledExecutorService createScheduledExecutorService() {
        return Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform()
                .daemon()
                .factory());
    }

    private FakeDiscord.Client identify() throws InterruptedException {
        FakeDiscord.Client client = fakeDiscord.takeClient();

        client.sendHelloAndAnswerHeartbeats();
        client.takePayload(2);
        client.sendReady(1, "session-1");

        return client;
    }

    private void runWithTwoServers(String botId, TwoServers twoServers) {
        SharedCacheContextRunners.create(redis, CACHE_NAME, TIME_TO_LIVE)
            .run(firstContext -> SharedCacheContextRunners.create(redis, CACHE_NAME, TIME_TO_LIVE)
                .run(secondContext -> {
                    Server firstServer = createServer(firstContext.getBean(CacheManager.class), botId);
                    Server secondServer = createServer(secondContext.getBean(CacheManager.class), botId);

                    try {
                        twoServers.accept(firstServer, secondServer);
                    } finally {
                        firstServer.close();
                        secondServer.close();
                    }
                }));
    }

    private String takeCallbackBody() throws InterruptedException {
        MockWebServer mockWebServer = fakeDiscord.getMockWebServer();

        while (true) {
            RecordedRequest recordedRequest = Objects.requireNonNull(
                mockWebServer.takeRequest(10, TimeUnit.SECONDS), "No callback request");

            if ("/api/interactions/i1/interaction-token/callback".equals(recordedRequest.getPath())) {
                Buffer body = recordedRequest.getBody();

                return body.readUtf8();
            }
        }
    }

    private void sendPress(FakeDiscord.Client client, int sequence, String interactionId) {
        Map<String, Object> interaction = Map.of("id", interactionId, "token", "interaction-token", "type", 3);

        client.send(
            jsonMapper.writeValueAsString(
                Map.of("op", 0, "s", sequence, "t", "INTERACTION_CREATE", "d", interaction)));
    }

    private void sendMessage(FakeDiscord.Client client, int sequence, String content) {
        Map<String, Object> message = Map.of(
            "id", "9" + sequence, "type", 0, "channel_id", "500", "channel_type", 1, "content", content, "author",
            Map.of("id", "7", "username", "ana"));

        client.send(
            jsonMapper.writeValueAsString(Map.of("op", 0, "s", sequence, "t", "MESSAGE_CREATE", "d", message)));
    }

    private record Server(
        DiscordBotManager discordBotManager, ExecutorService executorService,
        ScheduledExecutorService passScheduledExecutorService) {

        private void close() {
            discordBotManager.destroy();

            executorService.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface TwoServers {

        void accept(Server firstServer, Server secondServer) throws Exception;
    }
}
