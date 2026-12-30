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

import com.bytechef.platform.discord.gateway.exception.DiscordRestException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public final class DiscordGatewayConnection {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int INTENT_DIRECT_MESSAGES = 1 << 12;
    private static final int INTENT_GUILD_MESSAGES = 1 << 9;
    private static final int INTENT_MESSAGE_CONTENT = 1 << 15;
    private static final Logger log = LoggerFactory.getLogger(DiscordGatewayConnection.class);
    private static final int MAX_QUIET_CONNECTS = 4;
    private static final int MAX_TRIED_RESUMES = 8;
    private static final int MIN_REMAINING_IDENTIFIES = 100;
    private static final int OPERATION_DISPATCH = 0;
    private static final int OPERATION_HEARTBEAT = 1;
    private static final int OPERATION_HEARTBEAT_ANSWER = 11;
    private static final int OPERATION_HELLO = 10;
    private static final int OPERATION_IDENTIFY = 2;
    private static final int OPERATION_INVALID_SESSION = 9;
    private static final int OPERATION_RECONNECT = 7;
    private static final int OPERATION_RESUME = 6;
    private static final String QUERY = "?v=10&encoding=json";
    private static final int UNAUTHORIZED = 401;

    private final String botId;
    private volatile @Nullable String botUserId;
    private boolean closed;
    private final DiscordGatewayListener discordGatewayListener;
    private final DiscordGatewayTimings discordGatewayTimings;
    private final DiscordReconnectBackoff discordReconnectBackoff;
    private final DiscordRestClient discordRestClient;
    private final Executor executor;
    private int failedConnects;
    private final HttpClient httpClient;
    private final ReentrantLock lock = new ReentrantLock();
    private volatile boolean messageContent;
    private boolean messageContentWithdrawn;
    private @Nullable ScheduledFuture<?> nextStep;
    private final ObjectMapper objectMapper;
    private final ScheduledExecutorService scheduledExecutorService;
    private @Nullable Integer sequence;
    private @Nullable Session session;
    private @Nullable Socket socket;
    private boolean started;
    private volatile DiscordGatewayStatus status = DiscordGatewayStatus.CONNECTING;
    private final Supplier<String> tokenSupplier;
    private int triedResumes;

    @SuppressFBWarnings("EI")
    public DiscordGatewayConnection(
        String botId, Supplier<String> tokenSupplier, DiscordRestClient discordRestClient, HttpClient httpClient,
        ObjectMapper objectMapper, Executor executor, ScheduledExecutorService scheduledExecutorService,
        DiscordGatewayTimings discordGatewayTimings, DiscordGatewayListener discordGatewayListener) {

        this.botId = botId;
        this.discordGatewayListener = discordGatewayListener;
        this.discordGatewayTimings = discordGatewayTimings;
        this.discordReconnectBackoff = new DiscordReconnectBackoff(
            discordGatewayTimings.firstReconnectDelay(), discordGatewayTimings.maxReconnectDelay(),
            discordGatewayTimings.randomSupplier());
        this.discordRestClient = discordRestClient;
        this.executor = executor;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.scheduledExecutorService = scheduledExecutorService;
        this.tokenSupplier = tokenSupplier;
    }

    public void close() {
        lock.lock();

        try {
            closed = true;

            if (nextStep != null) {
                nextStep.cancel(false);
            }

            if (socket != null) {
                endSocket(socket, DiscordCloseCodes.NORMAL);
            }
        } finally {
            lock.unlock();
        }
    }

    public @Nullable String getBotUserId() {
        return botUserId;
    }

    public DiscordGatewayStatus getStatus() {
        return status;
    }

    public boolean isMessageContent() {
        return messageContent;
    }

    public void start() {
        lock.lock();

        try {
            if (closed || started) {
                return;
            }

            started = true;

            executor.execute(this::connect);
        } finally {
            lock.unlock();
        }
    }

    private void checkToken(String failedToken, long retryNanoTime) {
        String token = null;

        try {
            token = tokenSupplier.get();
        } catch (RuntimeException exception) {
            logFailure("read the token", exception);
        }

        if (System.nanoTime() - retryNanoTime >= 0 || (token != null && !Objects.equals(token, failedToken))) {
            connect();
        } else {
            scheduleTokenCheck(failedToken, retryNanoTime);
        }
    }

    private void connect() {
        String token;

        try {
            token = tokenSupplier.get();
        } catch (RuntimeException exception) {
            logFailure("read the token", exception);

            reconnect(Duration.ZERO);

            return;
        }

        String url;

        try {
            url = getUrl(token);
        } catch (DiscordRestException exception) {
            if (exception.getStatus() == UNAUTHORIZED) {
                fail(token, UNAUTHORIZED);
            } else {
                logFailure("connect", exception);

                Duration retryAfter = exception.getRetryAfter();

                reconnect(retryAfter == null ? Duration.ZERO : retryAfter);
            }

            return;
        } catch (RuntimeException exception) {
            logFailure("read Discord's answer", exception);

            reconnect(Duration.ZERO);

            return;
        }

        if (url != null) {
            openSocket(token, url);
        }
    }

    private void endSocket(Socket endedSocket, int closeCode) {
        endedSocket.ended = true;

        endedSocket.cancelTimers();

        if (socket == endedSocket) {
            socket = null;
        }

        WebSocket webSocket = endedSocket.webSocket;

        if (webSocket != null && closeCode > 0) {
            webSocket.sendClose(closeCode, "");

            scheduledExecutorService.schedule(
                webSocket::abort, toMillis(discordGatewayTimings.closeTimeout()), TimeUnit.MILLISECONDS);
        }
    }

    private void fail(String token, int code) {
        lock.lock();

        try {
            if (closed) {
                return;
            }

            Duration failedRetryDelay = discordGatewayTimings.failedRetryDelay();

            log.error(
                "Discord refused the connection of bot {} with code {}. The next try follows in {} minutes, or when " +
                    "the bot token changes",
                botId, code, failedRetryDelay.toMinutes());

            session = null;
            status = DiscordGatewayStatus.FAILED;

            scheduleTokenCheck(token, System.nanoTime() + failedRetryDelay.toNanos());
        } finally {
            lock.unlock();
        }
    }

    private @Nullable String getUrl(String token) {
        lock.lock();

        try {
            if (session != null && triedResumes >= MAX_TRIED_RESUMES) {
                loseSession();
            }

            if (session != null) {
                triedResumes++;

                return toSocketUrl(session.resumeUrl());
            }
        } finally {
            lock.unlock();
        }

        DiscordApplication discordApplication = discordRestClient.getApplication(token);
        DiscordGatewayInfo discordGatewayInfo = discordRestClient.getGateway(token);

        lock.lock();

        try {
            if (discordGatewayInfo.remaining() < MIN_REMAINING_IDENTIFIES) {
                Duration resetAfter = discordGatewayInfo.resetAfter();

                log.warn(
                    "Discord allows bot {} only {} more session starts. The next one follows in {} minutes", botId,
                    discordGatewayInfo.remaining(), resetAfter.toMinutes());

                status = DiscordGatewayStatus.WAITING;

                schedule(this::connect, resetAfter);

                return null;
            }

            messageContent = discordApplication.messageContent() && !messageContentWithdrawn;
        } finally {
            lock.unlock();
        }

        return toSocketUrl(discordGatewayInfo.url());
    }

    private void logFailure(String action, Throwable throwable) {
        log.warn("Unable to {} for Discord bot {}: {}", action, botId, DiscordRestException.describe(throwable));
    }

    private void logReconnect(Duration delay) {
        failedConnects++;

        if (failedConnects > MAX_QUIET_CONNECTS) {
            log.warn(
                "Discord bot {} is not connected after {} tries. The next try follows in {} seconds", botId,
                failedConnects - 1, delay.toSeconds());
        } else {
            log.info("Discord bot {} connects again in {} milliseconds", botId, delay.toMillis());
        }
    }

    private void loseSession() {
        if (session != null) {
            log.warn("The Discord session of bot {} was lost, so messages of the last minutes may be missing", botId);
        }

        session = null;
        sequence = null;
        triedResumes = 0;
    }

    private void openSocket(String token, String url) {
        Socket newSocket;

        lock.lock();

        try {
            if (closed) {
                return;
            }

            newSocket = new Socket(token);
            socket = newSocket;
            status = DiscordGatewayStatus.CONNECTING;
        } finally {
            lock.unlock();
        }

        try {
            httpClient.newWebSocketBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .buildAsync(URI.create(url), newSocket)
                .whenComplete((webSocket, throwable) -> {
                    if (throwable != null) {
                        onOpenFailed(newSocket, throwable);
                    }
                });
        } catch (IllegalArgumentException exception) {
            onOpenFailed(newSocket, exception);
        }
    }

    private void onOpenFailed(Socket failedSocket, Throwable throwable) {
        logFailure("open the connection", throwable);

        lock.lock();

        try {
            if (failedSocket.ended) {
                return;
            }

            endSocket(failedSocket, 0);

            reconnect(Duration.ZERO);
        } finally {
            lock.unlock();
        }
    }

    private void reconnect(Duration minDelay) {
        lock.lock();

        try {
            status = DiscordGatewayStatus.CONNECTING;

            Duration backoffDelay = discordReconnectBackoff.next();

            Duration delay = backoffDelay.compareTo(minDelay) < 0 ? minDelay : backoffDelay;

            if (!closed) {
                logReconnect(delay);
            }

            schedule(this::connect, delay);
        } finally {
            lock.unlock();
        }
    }

    private void schedule(Runnable runnable, Duration delay) {
        if (!closed) {
            nextStep = scheduledExecutorService.schedule(
                () -> executor.execute(runnable), toMillis(delay), TimeUnit.MILLISECONDS);
        }
    }

    private void scheduleTokenCheck(String failedToken, long retryNanoTime) {
        lock.lock();

        try {
            Duration tokenCheckInterval = discordGatewayTimings.tokenCheckInterval();
            Duration untilRetry = Duration.ofNanos(Math.max(0, retryNanoTime - System.nanoTime()));

            schedule(
                () -> checkToken(failedToken, retryNanoTime),
                tokenCheckInterval.compareTo(untilRetry) < 0 ? tokenCheckInterval : untilRetry);
        } finally {
            lock.unlock();
        }
    }

    private static long toMillis(Duration duration) {
        return Math.max(1, duration.toMillis());
    }

    private static String toSocketUrl(String url) {
        String baseUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;

        URI uri = URI.create(baseUrl);

        String path = uri.getPath();

        return baseUrl + (path == null || path.isEmpty() ? "/" : "") + QUERY;
    }

    private record Session(String id, String resumeUrl) {
    }

    private final class Socket implements WebSocket.Listener {

        private boolean ended;
        private boolean heartbeatAnswered = true;
        private @Nullable ScheduledFuture<?> heartbeatFuture;
        private CompletableFuture<?> lastSend = CompletableFuture.completedFuture(null);
        private @Nullable ScheduledFuture<?> readyFuture;
        private final StringBuilder text = new StringBuilder();
        private final String token;
        private @Nullable WebSocket webSocket;

        private Socket(String token) {
            this.token = token;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int closeCode, String reason) {
            lock.lock();

            try {
                if (ended) {
                    return null;
                }

                endSocket(this, 0);

                log.info("Discord closed the connection of bot {} with code {}", botId, closeCode);

                switch (DiscordCloseCodes.getAction(closeCode)) {
                    case STOP -> fail(token, closeCode);
                    case DROP_MESSAGE_CONTENT -> onMessageContentRefused(closeCode);
                    case IDENTIFY -> {
                        loseSession();
                        reconnect(Duration.ZERO);
                    }
                    default -> reconnect(Duration.ZERO);
                }
            } finally {
                lock.unlock();
            }

            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable throwable) {
            lock.lock();

            try {
                if (ended) {
                    return;
                }

                logFailure("keep the connection", throwable);

                endSocket(this, 0);
                reconnect(Duration.ZERO);
            } finally {
                lock.unlock();
            }
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            lock.lock();

            try {
                this.webSocket = webSocket;

                if (ended) {
                    webSocket.abort();

                    return;
                }

                readyFuture = scheduledExecutorService.schedule(
                    this::onReadyTimeout, toMillis(discordGatewayTimings.readyTimeout()), TimeUnit.MILLISECONDS);
            } finally {
                lock.unlock();
            }

            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            text.append(data);

            if (last) {
                String payload = text.toString();

                text.setLength(0);

                try {
                    onPayload(objectMapper.readValue(payload, new TypeReference<Map<String, ?>>() {}));
                } catch (RuntimeException exception) {
                    logFailure("handle an event", exception);
                }
            }

            webSocket.request(1);

            return null;
        }

        private void cancelTimers() {
            if (heartbeatFuture != null) {
                heartbeatFuture.cancel(false);
            }

            if (readyFuture != null) {
                readyFuture.cancel(false);
            }
        }

        private void heartbeat() {
            lock.lock();

            try {
                if (ended) {
                    return;
                }

                if (!heartbeatAnswered) {
                    log.info("Discord did not answer the heartbeat of bot {}", botId);

                    resumeOnNewSocket();

                    return;
                }

                heartbeatAnswered = false;

                sendHeartbeat();
            } finally {
                lock.unlock();
            }
        }

        private @Nullable Runnable onDispatch(Map<String, ?> payload) {
            if (payload.get("s") instanceof Integer newSequence) {
                sequence = newSequence;
            }

            Map<String, ?> data = toMap(payload.get("d"));

            return switch (String.valueOf(payload.get("t"))) {
                case "INTERACTION_CREATE" -> () -> discordGatewayListener.onInteraction(data);
                case "MESSAGE_CREATE" -> () -> discordGatewayListener.onMessage(data);
                case "READY" -> {
                    Map<String, ?> user = toMap(data.get("user"));

                    botUserId = (String) user.get("id");
                    messageContentWithdrawn = false;
                    session = new Session(
                        String.valueOf(data.get("session_id")), String.valueOf(data.get("resume_gateway_url")));

                    onConnected();

                    yield null;
                }
                case "RESUMED" -> {
                    onConnected();

                    yield null;
                }
                default -> null;
            };
        }

        private void onConnected() {
            discordReconnectBackoff.reset();

            if (readyFuture != null) {
                readyFuture.cancel(false);
            }

            failedConnects = 0;
            triedResumes = 0;
            status = DiscordGatewayStatus.CONNECTED;

            log.info("Discord bot {} is connected", botId);
        }

        private void onHello(Map<String, ?> data) {
            if (heartbeatFuture == null && data.get("heartbeat_interval") instanceof Number number) {
                long interval = Math.max(1, number.longValue());
                DoubleSupplier randomSupplier = discordGatewayTimings.randomSupplier();

                double random = randomSupplier.getAsDouble();

                heartbeatFuture = scheduledExecutorService.scheduleAtFixedRate(
                    this::heartbeat, Math.round(interval * random), interval, TimeUnit.MILLISECONDS);
            }

            if (session == null) {
                sendIdentify();
            } else {
                sendResume(session);
            }
        }

        private void onInvalidSession(boolean canResume) {
            if (!canResume) {
                loseSession();
            }

            endSocket(this, DiscordCloseCodes.RECONNECT);

            Supplier<Duration> invalidSessionDelaySupplier = discordGatewayTimings.invalidSessionDelaySupplier();

            reconnect(invalidSessionDelaySupplier.get());
        }

        private void onMessageContentRefused(int closeCode) {
            if (messageContentWithdrawn) {
                fail(token, closeCode);

                return;
            }

            log.warn("Discord bot {} may not read message contents, so it connects without them", botId);

            messageContentWithdrawn = true;

            loseSession();
            reconnect(Duration.ZERO);
        }

        private void onPayload(Map<String, ?> payload) {
            Runnable event = null;

            lock.lock();

            try {
                if (ended || !(payload.get("op") instanceof Integer operation)) {
                    return;
                }

                switch (operation) {
                    case OPERATION_DISPATCH -> event = onDispatch(payload);
                    case OPERATION_HEARTBEAT -> sendHeartbeat();
                    case OPERATION_HEARTBEAT_ANSWER -> heartbeatAnswered = true;
                    case OPERATION_HELLO -> onHello(toMap(payload.get("d")));
                    case OPERATION_INVALID_SESSION -> onInvalidSession(Boolean.TRUE.equals(payload.get("d")));
                    case OPERATION_RECONNECT -> resumeOnNewSocket();
                    default -> log.debug("Discord sent bot {} the unknown operation {}", botId, operation);
                }
            } finally {
                lock.unlock();
            }

            if (event != null) {
                event.run();
            }
        }

        private void onReadyTimeout() {
            lock.lock();

            try {
                if (!ended && status != DiscordGatewayStatus.CONNECTED) {
                    log.warn("Discord did not confirm the connection of bot {} in time", botId);

                    resumeOnNewSocket();
                }
            } finally {
                lock.unlock();
            }
        }

        private void resumeOnNewSocket() {
            lock.lock();

            try {
                if (!ended) {
                    endSocket(this, DiscordCloseCodes.RECONNECT);
                    reconnect(Duration.ZERO);
                }
            } finally {
                lock.unlock();
            }
        }

        private void send(int operation, @Nullable Object data) {
            Map<String, Object> payload = new HashMap<>();

            payload.put("op", operation);
            payload.put("d", data);

            String json = objectMapper.writeValueAsString(payload);
            WebSocket currentWebSocket = Objects.requireNonNull(webSocket);

            lastSend = lastSend.handle((result, throwable) -> null)
                .thenCompose(result -> currentWebSocket.sendText(json, true));
        }

        private void sendHeartbeat() {
            send(OPERATION_HEARTBEAT, sequence);
        }

        private void sendIdentify() {
            int intents = INTENT_DIRECT_MESSAGES | INTENT_GUILD_MESSAGES;

            if (messageContent) {
                intents |= INTENT_MESSAGE_CONTENT;
            }

            send(
                OPERATION_IDENTIFY,
                Map.of(
                    "token", token, "intents", intents, "properties",
                    Map.of("os", "linux", "browser", "bytechef", "device", "bytechef")));
        }

        private void sendResume(Session currentSession) {
            Map<String, Object> data = new HashMap<>();

            data.put("token", token);
            data.put("session_id", currentSession.id());
            data.put("seq", sequence);

            send(OPERATION_RESUME, data);
        }

        @SuppressWarnings("unchecked")
        private static Map<String, ?> toMap(@Nullable Object value) {
            return value instanceof Map<?, ?> map ? (Map<String, ?>) map : Map.of();
        }
    }
}
