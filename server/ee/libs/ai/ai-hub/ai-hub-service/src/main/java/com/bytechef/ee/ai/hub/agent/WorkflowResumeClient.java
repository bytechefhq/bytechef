/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkflowResumeClient {

    private static final Logger log = LoggerFactory.getLogger(WorkflowResumeClient.class);

    private static final String RESUME_ERROR_EVENT = "error";
    private static final String RESUME_RESULT_EVENT = "result";
    private static final String RESUME_START_EVENT = "start";
    private static final String RESUME_SUSPENDED_EVENT = "suspended";

    private final HttpClient httpClient;
    private final JsonMapper jsonMapper;

    WorkflowResumeClient(JsonMapper jsonMapper) {
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
        this.jsonMapper = jsonMapper;
    }

    CompletableFuture<HttpResponse<Stream<String>>> resume(
        String resumeUrl, Map<String, ?> data, Duration responseTimeout) {

        HttpRequest httpRequest = HttpRequest.newBuilder()
            .uri(URI.create(resumeUrl))
            .timeout(responseTimeout)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream, application/json")
            .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(data), StandardCharsets.UTF_8))
            .build();

        return httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofLines());
    }

    static String collectBodyLines(Stream<String> lines) {
        StringBuilder builder = new StringBuilder();

        try (Stream<String> stream = lines) {
            stream.forEach(line -> {
                if (!builder.isEmpty()) {
                    builder.append('\n');
                }

                builder.append(line);
            });
        }

        return builder.toString();
    }

    boolean stream(Stream<String> lines, AgUiStreamBridge agUiStreamBridge) {
        String eventName = null;

        try (Stream<String> stream = lines) {
            Iterator<String> iterator = stream.iterator();

            while (iterator.hasNext()) {
                String line = iterator.next();

                if (line.isEmpty()) {
                    eventName = null;
                } else if (line.startsWith("event:")) {
                    String name = line.substring("event:".length());

                    eventName = name.strip();
                } else if (line.startsWith("data:")) {
                    String data = line.substring("data:".length());

                    String payload = data.stripLeading();

                    if (!payload.isEmpty() && !dispatchResumeFrame(eventName, payload, agUiStreamBridge)) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    private boolean dispatchResumeFrame(@Nullable String eventName, String payload, AgUiStreamBridge agUiStreamBridge) {
        if (RESUME_ERROR_EVENT.equals(eventName)) {
            agUiStreamBridge.onError(new IllegalStateException(String.valueOf(parseResumeData(payload))));

            return false;
        }

        if (RESUME_SUSPENDED_EVENT.equals(eventName)) {
            agUiStreamBridge.sendWaitingMessage();

            return true;
        }

        Object data = parseResumeData(payload);

        if (RESUME_START_EVENT.equals(eventName) && data instanceof Map<?, ?>) {
            agUiStreamBridge.onEvent(Map.of("event", RESUME_START_EVENT, "payload", data));

            return true;
        }

        if (RESUME_RESULT_EVENT.equals(eventName) && data instanceof Map<?, ?>) {
            agUiStreamBridge.onEvent(Map.of("event", RESUME_RESULT_EVENT, "result", data));

            return true;
        }

        if (AiAgentSseEventType.APPROVAL_REQUEST.equals(eventName) && data instanceof Map<?, ?> approvalRequest) {
            Map<Object, Object> event = new HashMap<>(approvalRequest);

            event.put(AiAgentSseEventType.EVENT_TYPE, AiAgentSseEventType.APPROVAL_REQUEST);

            agUiStreamBridge.onEvent(event);

            return true;
        }

        agUiStreamBridge.onEvent(data);

        return true;
    }

    private Object parseResumeData(String payload) {
        try {
            Object value = jsonMapper.readValue(payload, Object.class);

            if (value instanceof Map<?, ?> || value instanceof String) {
                return value;
            }
        } catch (RuntimeException exception) {
            if (log.isTraceEnabled()) {
                log.trace("Workflow resume chunk is not JSON; streaming it as text", exception);
            }
        }

        return payload;
    }
}
