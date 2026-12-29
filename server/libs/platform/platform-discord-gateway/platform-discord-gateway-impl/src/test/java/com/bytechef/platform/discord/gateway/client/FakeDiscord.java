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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings({
    "CT", "EI", "VA_FORMAT_STRING_USES_NEWLINE"
})
public final class FakeDiscord implements AutoCloseable {

    private static final long ANSWERED_HEARTBEAT_INTERVAL = 1000;

    private final BlockingQueue<Client> clients = new LinkedBlockingQueue<>();
    private final JsonMapper jsonMapper;
    private final MockWebServer mockWebServer = new MockWebServer();
    private final Map<String, MockResponse> responses = new ConcurrentHashMap<>();

    public FakeDiscord(JsonMapper jsonMapper) throws IOException {
        this.jsonMapper = jsonMapper;

        mockWebServer.setDispatcher(new FakeDiscordDispatcher());
        mockWebServer.start();

        respond("GET /api/applications/@me", 200, "{\"id\": \"app\", \"flags\": 262144}");
        respondWithRemaining(1000, 0);
    }

    public URI getBaseUri() {
        return URI.create("http://localhost:" + mockWebServer.getPort() + "/api");
    }

    public String getGatewayUrl() {
        return "ws://localhost:" + mockWebServer.getPort();
    }

    public MockWebServer getMockWebServer() {
        return mockWebServer;
    }

    public void respond(String request, int status, String body) {
        responses.put(
            request, new MockResponse().setResponseCode(status)
                .setBody(body));
    }

    public void respondWithRemaining(int remaining, long resetAfter) {
        respond(
            "GET /api/gateway/bot", 200, """
                {"url": "%s", "shards": 1, "session_start_limit":
                    {"total": 1000, "remaining": %d, "reset_after": %d, "max_concurrency": 1}}"""
                .formatted(getGatewayUrl(), remaining, resetAfter));
    }

    public Client takeClient() throws InterruptedException {
        return Objects.requireNonNull(clients.poll(10, TimeUnit.SECONDS), "No connection was opened");
    }

    public boolean hasNoMoreClients(long millis) throws InterruptedException {
        return clients.poll(millis, TimeUnit.MILLISECONDS) == null;
    }

    @Override
    public void close() throws IOException {
        mockWebServer.shutdown();
    }

    private final class FakeDiscordDispatcher extends Dispatcher {

        @Override
        public MockResponse dispatch(RecordedRequest recordedRequest) {
            String path = Objects.requireNonNull(recordedRequest.getPath());

            if ("websocket".equalsIgnoreCase(recordedRequest.getHeader("Upgrade"))) {
                Client client = new Client(path);

                return new MockResponse().withWebSocketUpgrade(client);
            }

            MockResponse mockResponse = responses.get(recordedRequest.getMethod() + " " + path);

            return mockResponse == null ? new MockResponse().setResponseCode(404) : mockResponse;
        }
    }

    public final class Client extends WebSocketListener {

        private volatile boolean answersClose = true;
        private volatile boolean answersHeartbeats;
        private final BlockingQueue<Integer> closeCodes = new LinkedBlockingQueue<>();
        private volatile boolean dropped;
        private volatile boolean failed;
        private final String path;
        private final BlockingQueue<Map<String, Object>> payloads = new LinkedBlockingQueue<>();
        private volatile WebSocket webSocket;

        private Client(String path) {
            this.path = path;
        }

        public void close(int code) {
            webSocket.close(code, null);
        }

        public void drop() {
            if (!answersHeartbeats) {
                throw new IllegalStateException("Only a connection with answered heartbeats can be dropped");
            }

            dropped = true;
        }

        public boolean hasFailed() {
            return failed;
        }

        public void ignoreClose() {
            answersClose = false;
        }

        public String getPath() {
            return path;
        }

        public void send(String payload) {
            webSocket.send(payload);
        }

        public void sendHello(long heartbeatInterval) {
            send("{\"op\": 10, \"d\": {\"heartbeat_interval\": " + heartbeatInterval + "}}");
        }

        public void sendHelloAndAnswerHeartbeats() {
            answersHeartbeats = true;

            sendHello(ANSWERED_HEARTBEAT_INTERVAL);
        }

        public void sendMessage(int sequence, String id, String content) {
            send(
                """
                    {"op": 0, "s": %d, "t": "MESSAGE_CREATE", "d": {"id": "%s", "content": "%s"}}"""
                    .formatted(sequence, id, content));
        }

        public void sendReady(int sequence, String sessionId) {
            send(
                """
                    {"op": 0, "s": %d, "t": "READY", "d": {"session_id": "%s", "resume_gateway_url": "%s/resume",
                        "user": {"id": "42"}}}""".formatted(sequence, sessionId, getGatewayUrl()));
        }

        public Integer takeCloseCode() throws InterruptedException {
            return closeCodes.poll(10, TimeUnit.SECONDS);
        }

        public Map<String, Object> takePayload(int operation) throws InterruptedException {
            while (true) {
                Map<String, Object> payload = Objects.requireNonNull(
                    payloads.poll(10, TimeUnit.SECONDS), "No payload with operation " + operation);

                if (Objects.equals(payload.get("op"), operation)) {
                    return payload;
                }
            }
        }

        @Override
        public void onClosing(WebSocket webSocket, int code, String reason) {
            closeCodes.add(code);

            if (answersClose) {
                webSocket.close(code, null);
            }
        }

        @Override
        public void onFailure(WebSocket webSocket, Throwable throwable, Response response) {
            failed = true;
        }

        @Override
        public void onMessage(WebSocket webSocket, String text) {
            if (dropped) {
                throw new IllegalStateException("The connection is dropped");
            }

            Map<String, Object> payload = jsonMapper.readValue(text, new TypeReference<Map<String, Object>>() {});

            payloads.add(payload);

            if (answersHeartbeats && Objects.equals(payload.get("op"), 1)) {
                send("{\"op\": 11}");
            }
        }

        @Override
        public void onOpen(WebSocket webSocket, Response response) {
            this.webSocket = webSocket;

            clients.add(this);
        }
    }
}
