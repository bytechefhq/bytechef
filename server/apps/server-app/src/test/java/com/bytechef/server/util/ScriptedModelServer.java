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

package com.bytechef.server.util;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public final class ScriptedModelServer implements AutoCloseable {

    public static final String MODEL_NAME = "scripted";

    private static final String CHAT_PATH = "/api/chat";
    private static final long HOLD_TIMEOUT_SECONDS = 60;
    private static final String NO_ANSWER = "No answer is scripted";
    private static final String TOOL_PATH = "/tool";

    private final Queue<Answer> answers = new ConcurrentLinkedQueue<>();
    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();
    private final HttpServer httpServer;
    private final ObjectMapper objectMapper;
    private final List<ChatRequest> requests = new CopyOnWriteArrayList<>();
    private final List<String> toolQueries = new CopyOnWriteArrayList<>();

    private volatile @Nullable Hold toolHold;

    @SuppressFBWarnings("EI2")
    public ScriptedModelServer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;

        try {
            httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        httpServer.createContext(CHAT_PATH, this::handleChat);
        httpServer.createContext(TOOL_PATH, this::handleTool);
        httpServer.setExecutor(executorService);
        httpServer.start();
    }

    public void answerText(String... pieces) {
        answers.add(new Answer(List.of(pieces), List.of(), null));
    }

    public Hold answerTextWithHoldAfterTheFirstPiece(String... pieces) {
        Hold hold = new Hold();

        answers.add(new Answer(List.of(pieces), List.of(), hold));

        return hold;
    }

    public void answerToolCalls(ToolCall... toolCalls) {
        answers.add(new Answer(List.of(), List.of(toolCalls), null));
    }

    public void answerTextAndToolCalls(String text, ToolCall... toolCalls) {
        answers.add(new Answer(List.of(text), List.of(toolCalls), null));
    }

    public Hold holdTool() {
        Hold hold = new Hold();

        toolHold = hold;

        return hold;
    }

    public List<ChatRequest> getRequests() {
        return List.copyOf(requests);
    }

    public List<String> getToolQueries() {
        return List.copyOf(toolQueries);
    }

    public String getToolUrl() {
        return getUrl() + TOOL_PATH;
    }

    public String getUrl() {
        InetSocketAddress socketAddress = httpServer.getAddress();
        InetAddress address = socketAddress.getAddress();

        return "http://" + address.getHostAddress() + ":" + socketAddress.getPort();
    }

    public void reset() {
        Hold hold = toolHold;

        if (hold != null) {
            hold.release();
        }

        toolHold = null;

        answers.clear();
        requests.clear();
        toolQueries.clear();
    }

    @Override
    public void close() {
        reset();

        httpServer.stop(0);

        executorService.shutdownNow();
    }

    private void handleChat(HttpExchange httpExchange) throws IOException {
        try (httpExchange) {
            ChatRequest chatRequest = readChatRequest(httpExchange);

            requests.add(chatRequest);

            Answer answer = answers.poll();

            if (answer == null) {
                answer = new Answer(List.of(NO_ANSWER), List.of(), null);
            }

            if (chatRequest.stream()) {
                writeStream(httpExchange, answer);
            } else {
                writeWhole(httpExchange, answer);
            }
        }
    }

    private void handleTool(HttpExchange httpExchange) throws IOException {
        try (httpExchange) {
            URI uri = httpExchange.getRequestURI();

            toolQueries.add(String.valueOf(uri.getQuery()));

            Hold hold = toolHold;

            if (hold != null) {
                hold.reach();
            }

            startResponse(httpExchange, "application/json");

            OutputStream outputStream = httpExchange.getResponseBody();

            outputStream.write("{\"status\":\"done\"}".getBytes(StandardCharsets.UTF_8));
        }
    }

    private ChatRequest readChatRequest(HttpExchange httpExchange) throws IOException {
        Map<?, ?> body;

        try (InputStream inputStream = httpExchange.getRequestBody()) {
            body = objectMapper.readValue(inputStream, Map.class);
        }

        List<Message> messages = new ArrayList<>();

        if (body.get("messages") instanceof List<?> messageMaps) {
            for (Object messageMap : messageMaps) {
                messages.add(toMessage((Map<?, ?>) messageMap));
            }
        }

        List<String> toolNames = new ArrayList<>();

        if (body.get("tools") instanceof List<?> toolMaps) {
            for (Object toolMap : toolMaps) {
                toolNames.add(readFunctionName((Map<?, ?>) toolMap));
            }
        }

        return new ChatRequest(Boolean.TRUE.equals(body.get("stream")), messages, toolNames);
    }

    private static Message toMessage(Map<?, ?> messageMap) {
        List<String> toolCallNames = new ArrayList<>();

        if (messageMap.get("tool_calls") instanceof List<?> toolCallMaps) {
            for (Object toolCallMap : toolCallMaps) {
                toolCallNames.add(readFunctionName((Map<?, ?>) toolCallMap));
            }
        }

        Object content = messageMap.get("content");

        int imageCount = messageMap.get("images") instanceof List<?> images ? images.size() : 0;

        return new Message(
            String.valueOf(messageMap.get("role")), content == null ? "" : content.toString(), toolCallNames,
            imageCount);
    }

    private static String readFunctionName(Map<?, ?> map) {
        Map<?, ?> function = (Map<?, ?>) map.get("function");

        return String.valueOf(function.get("name"));
    }

    private void writeStream(HttpExchange httpExchange, Answer answer) throws IOException {
        startResponse(httpExchange, "application/x-ndjson");

        OutputStream outputStream = httpExchange.getResponseBody();
        Hold hold = answer.hold();

        for (String piece : answer.pieces()) {
            writeLine(outputStream, toLine(piece, List.of(), false));

            if (hold != null) {
                hold.reach();

                hold = null;
            }
        }

        writeLine(outputStream, toLine("", answer.toolCalls(), true));
    }

    private void writeWhole(HttpExchange httpExchange, Answer answer) throws IOException {
        startResponse(httpExchange, "application/json");

        writeLine(
            httpExchange.getResponseBody(), toLine(String.join("", answer.pieces()), answer.toolCalls(), true));
    }

    private void writeLine(OutputStream outputStream, Map<String, Object> line) throws IOException {
        String json = objectMapper.writeValueAsString(line) + "\n";

        outputStream.write(json.getBytes(StandardCharsets.UTF_8));
        outputStream.flush();
    }

    private static void startResponse(HttpExchange httpExchange, String contentType) throws IOException {
        httpExchange.getResponseHeaders()
            .set("Content-Type", contentType);
        httpExchange.sendResponseHeaders(200, 0);
    }

    private static Map<String, Object> toLine(String text, List<ToolCall> toolCalls, boolean done) {
        Map<String, Object> message = new LinkedHashMap<>();

        message.put("role", "assistant");
        message.put("content", text);

        if (!toolCalls.isEmpty()) {
            message.put(
                "tool_calls", toolCalls.stream()
                    .map(ScriptedModelServer::toToolCallMap)
                    .toList());
        }

        Map<String, Object> line = new LinkedHashMap<>();

        line.put("model", MODEL_NAME);
        line.put("created_at", String.valueOf(Instant.now()));
        line.put("message", message);
        line.put("done", done);

        if (done) {
            line.put("done_reason", "stop");
            line.put("eval_count", 1);
            line.put("prompt_eval_count", 1);
        }

        return line;
    }

    private static Map<String, Object> toToolCallMap(ToolCall toolCall) {
        return Map.of(
            "id", "call_" + UUID.randomUUID(),
            "function", Map.of("name", toolCall.name(), "arguments", toolCall.arguments()));
    }

    public record ChatRequest(boolean stream, List<Message> messages, List<String> toolNames) {

        public ChatRequest {
            messages = List.copyOf(messages);
            toolNames = List.copyOf(toolNames);
        }
    }

    public static final class Hold {

        private final CountDownLatch reachedLatch = new CountDownLatch(1);
        private final CountDownLatch releasedLatch = new CountDownLatch(1);

        public boolean awaitReached() throws InterruptedException {
            return reachedLatch.await(HOLD_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }

        public void release() {
            releasedLatch.countDown();
        }

        private void reach() {
            reachedLatch.countDown();

            try {
                if (!releasedLatch.await(HOLD_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("The hold was not released");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread()
                    .interrupt();
            }
        }
    }

    public record Message(String role, String content, List<String> toolCallNames, int imageCount) {

        public Message {
            toolCallNames = List.copyOf(toolCallNames);
        }
    }

    public record ToolCall(String name, Map<String, ?> arguments) {

        public ToolCall {
            arguments = Map.copyOf(arguments);
        }
    }

    private record Answer(List<String> pieces, List<ToolCall> toolCalls, @Nullable Hold hold) {
    }
}
