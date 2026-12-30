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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.bytechef.platform.discord.gateway.exception.DiscordRestException;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class DiscordRestClientTest {

    private static final String THREAD_REQUEST = "POST /api/channels/c1/messages/m1/threads";

    private DiscordRestClient discordRestClient;
    private FakeDiscord fakeDiscord;
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();

    @AfterEach
    void afterEach() throws IOException {
        fakeDiscord.close();
        httpClient.shutdownNow();
    }

    @BeforeEach
    void beforeEach() throws IOException {
        fakeDiscord = new FakeDiscord(jsonMapper);
        discordRestClient = new DiscordRestClient(fakeDiscord.getBaseUri(), httpClient, jsonMapper);
    }

    @Test
    void testAnswerInteraction() throws Exception {
        fakeDiscord.respond("POST /api/interactions/i1/interaction-token/callback", 204, "");

        discordRestClient.answerInteraction("i1", "interaction-token", Map.of("type", 6));

        MockWebServer mockWebServer = fakeDiscord.getMockWebServer();

        RecordedRequest recordedRequest = mockWebServer.takeRequest();

        assertThat(recordedRequest.getHeader("Authorization")).isNull();
        assertThat(recordedRequest.getHeader("Content-Type")).isEqualTo("application/json");
        assertThat(jsonMapper.readValue(recordedRequest.getBody()
            .readUtf8(), Map.class)).isEqualTo(Map.of("type", 6));
    }

    @Test
    void testAFailedInteractionAnswerDoesNotNameTheToken() {
        fakeDiscord.respond("POST /api/interactions/i1/interaction-token/callback", 404, "{\"code\": 10062}");

        assertThatThrownBy(() -> discordRestClient.answerInteraction("i1", "interaction-token", Map.of("type", 6)))
            .isInstanceOfSatisfying(DiscordRestException.class, exception -> {
                assertThat(exception.getCode()).isEqualTo(10062);
                assertThat(DiscordRestException.describe(exception)).doesNotContain("interaction-token");
            });
    }

    @ParameterizedTest
    @CsvSource({
        "0, false", "262144, true", "524288, true", "786432, true", "131072, false"
    })
    void testGetApplicationReadsTheMessageContentFlags(int flags, boolean messageContent) throws Exception {
        fakeDiscord.respond("GET /api/applications/@me", 200, "{\"id\": \"app\", \"flags\": " + flags + "}");

        DiscordApplication discordApplication = discordRestClient.getApplication("token-1");

        assertThat(discordApplication).isEqualTo(new DiscordApplication("app", messageContent));

        MockWebServer mockWebServer = fakeDiscord.getMockWebServer();

        RecordedRequest recordedRequest = mockWebServer.takeRequest();

        assertThat(recordedRequest.getHeader("Authorization")).isEqualTo("Bot token-1");
        assertThat(recordedRequest.getHeader("User-Agent")).startsWith("DiscordBot (");
    }

    @Test
    void testGetGateway() {
        fakeDiscord.respondWithRemaining(77, 14400000);

        assertThat(discordRestClient.getGateway("token-1"))
            .isEqualTo(new DiscordGatewayInfo(fakeDiscord.getGatewayUrl(), 77, Duration.ofHours(4)));
    }

    @Test
    void testCreateThread() throws Exception {
        fakeDiscord.respond(THREAD_REQUEST, 201, "{\"id\": \"t1\"}");

        assertThat(discordRestClient.createThread("token-1", "c1", "m1", "Name \"quoted\"")).isEqualTo("t1");

        MockWebServer mockWebServer = fakeDiscord.getMockWebServer();

        RecordedRequest recordedRequest = mockWebServer.takeRequest();

        assertThat(
            jsonMapper.readTree(recordedRequest.getBody()
                .readUtf8())
                .get("name")
                .asString())
                    .isEqualTo("Name \"quoted\"");
    }

    @Test
    void testCreateThreadUsesTheExistingThread() {
        fakeDiscord.respond(THREAD_REQUEST, 400, "{\"code\": 160004, \"message\": \"Already created\"}");

        assertThat(discordRestClient.createThread("token-1", "c1", "m1", "Name")).isEqualTo("m1");
    }

    @Test
    void testRefusalsCarryTheStatusAndTheWait() {
        fakeDiscord.respond(THREAD_REQUEST, 429, "{\"retry_after\": 1.5}");

        assertThatThrownBy(() -> discordRestClient.createThread("token-1", "c1", "m1", "Name"))
            .isInstanceOfSatisfying(DiscordRestException.class, exception -> {
                assertThat(exception.getStatus()).isEqualTo(429);
                assertThat(exception.getRetryAfter()).isEqualTo(Duration.ofMillis(1500));
            });

        fakeDiscord.respond(THREAD_REQUEST, 502, "<html>Bad gateway</html>");

        assertThatThrownBy(() -> discordRestClient.createThread("token-1", "c1", "m1", "Name"))
            .isInstanceOfSatisfying(
                DiscordRestException.class, exception -> assertThat(exception.getStatus()).isEqualTo(502));
    }

    @Test
    void testAnUnreachableDiscordIsReportedWithoutAStatus() throws IOException {
        MockWebServer mockWebServer = fakeDiscord.getMockWebServer();

        mockWebServer.shutdown();

        assertThatThrownBy(() -> discordRestClient.getApplication("token-1"))
            .isInstanceOfSatisfying(
                DiscordRestException.class, exception -> assertThat(exception.getStatus()).isZero());
    }

    @Test
    void testAnAnswerThatStopsHalfwayIsGivenUp() throws Exception {
        try (MockWebServer mockWebServer = new MockWebServer()) {
            MockResponse mockResponse = new MockResponse();

            mockResponse.setBody("{\"id\": \"app\"}");
            mockResponse.setBodyDelay(3, TimeUnit.SECONDS);

            mockWebServer.enqueue(mockResponse);

            HttpUrl httpUrl = mockWebServer.url("/api");

            DiscordRestClient stalledDiscordRestClient = new DiscordRestClient(
                httpUrl.uri(), httpClient, jsonMapper, Duration.ofMillis(500));

            assertTimeoutPreemptively(
                Duration.ofSeconds(10),
                () -> assertThatThrownBy(() -> stalledDiscordRestClient.getApplication("token-1"))
                    .isInstanceOfSatisfying(
                        DiscordRestException.class, exception -> assertThat(exception.getStatus()).isZero()));
        }
    }

    @Test
    void testAnUnreadableAnswerIsAFailure() {
        fakeDiscord.respond("GET /api/channels/t1", 200, "<html>Maintenance</html>");

        assertThatThrownBy(() -> discordRestClient.getOwnerId("token-1", "t1"))
            .isInstanceOf(DiscordRestException.class);
    }

    @Test
    void testGetOwnerId() {
        fakeDiscord.respond("GET /api/channels/t1", 200, "{\"id\": \"t1\", \"owner_id\": \"42\"}");
        fakeDiscord.respond("GET /api/channels/t2", 200, "{\"id\": \"t2\"}");

        assertThat(discordRestClient.getOwnerId("token-1", "t1")).isEqualTo("42");
        assertThat(discordRestClient.getOwnerId("token-1", "t2")).isNull();
    }

    @Test
    void testGetsTheTypeOfAChannel() {
        fakeDiscord.respond("GET /api/channels/t1", 200, "{\"id\":\"t1\",\"type\":11}");
        fakeDiscord.respond("GET /api/channels/t2", 200, "{\"id\":\"t2\"}");

        assertThat(discordRestClient.getChannelType("token-1", "t1")).isEqualTo(11);
        assertThat(discordRestClient.getChannelType("token-1", "t2")).isEqualTo(-1);
    }
}
