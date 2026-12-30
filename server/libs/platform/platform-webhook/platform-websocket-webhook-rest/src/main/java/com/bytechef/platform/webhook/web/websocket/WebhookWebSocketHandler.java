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

package com.bytechef.platform.webhook.web.websocket;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.exception.TooManyRequestsException;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RequestLimitType;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.webhook.annotation.ConditionalOnWebhook;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.SessionLimitExceededException;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * WebSocket handler for webhook connections with workflow execution streaming support. Establishes connections at
 * /webhooks/{id}/wss and streams workflow execution events in real-time using the JobSyncExecutor bridge pattern
 * similar to SSE streaming.
 *
 * <p>
 * A session is sent to from the handler thread and from the threads that deliver workflow stream events, while a plain
 * WebSocket session allows only one send at a time. Every session is therefore wrapped once, when the handler first
 * sees it, in a {@link ConcurrentWebSocketSessionDecorator}, and only that decorator is used to send and to close.
 * </p>
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnWebhook
public class WebhookWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(WebhookWebSocketHandler.class);
    private static final int SEND_BUFFER_SIZE_LIMIT = 512 * 1024;
    private static final int SEND_TIME_LIMIT = 10 * 1000;

    private final ObjectMapper objectMapper;
    private final RequestLimiter requestLimiter;
    private final WebhookWorkflowExecutor webhookWorkflowExecutor;

    private final Map<String, WebSocketSession> concurrentSessions = new ConcurrentHashMap<>();

    @SuppressFBWarnings("EI")
    public WebhookWebSocketHandler(
        ObjectMapper objectMapper, RequestLimiter requestLimiter, WebhookWorkflowExecutor webhookWorkflowExecutor) {

        this.objectMapper = objectMapper;
        this.requestLimiter = requestLimiter;
        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession webSocketSession) throws Exception {
        WebSocketSession session = getConcurrentSession(webSocketSession);

        URI uri = session.getUri();
        String webhookId = extractId(uri);

        log.info("WebSocket connection established for webhook: {}, sessionId: {}", webhookId, session.getId());

        Map<String, Object> connected = new LinkedHashMap<>();
        connected.put("event", "connected");
        connected.put("id", webhookId);

        sendMessage(session, connected);
    }

    @Override
    protected void handleTextMessage(WebSocketSession webSocketSession, TextMessage message) throws Exception {
        WebSocketSession session = getConcurrentSession(webSocketSession);

        String sessionKey = session.getId();
        String payload = message.getPayload();

        if (log.isDebugEnabled()) {
            log.debug("Webhook WS inbound: sessionId={}, payload={}", sessionKey, payload);
        }

        try {
            Map<String, Object> request = objectMapper.readValue(payload, new TypeReference<>() {});

            String action = (String) request.get("action");

            if ("execute".equals(action)) {
                executeWorkflow(session, request);
            } else {
                Map<String, Object> ack = new LinkedHashMap<>();
                ack.put("event", "ack");
                ack.put("data", payload);

                sendMessage(session, ack);
            }
        } catch (Exception exception) {
            log.error("Error processing WebSocket message", exception);

            Map<String, Object> error = new LinkedHashMap<>();
            error.put("event", "error");
            error.put("message", "Error processing message: " + exception.getMessage());

            sendMessage(session, error);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String sessionKey = session.getId();

        log.info("WebSocket connection closed: sessionId={}, status={}", sessionKey, status);

        concurrentSessions.remove(sessionKey);
    }

    private void executeWorkflow(WebSocketSession session, Map<String, Object> request) throws Exception {
        URI uri = session.getUri();
        String webhookId = extractId(uri);

        Map<String, Object> start = new LinkedHashMap<>();
        start.put("event", "start");
        start.put("message", "Workflow execution started");
        start.put("webhookId", webhookId);

        sendMessage(session, start);

        try {
            WebhookRequest webhookRequest = buildWebhookRequest(request);

            WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId(request);

            WebSocketStreamBridge streamBridge = new WebSocketStreamBridge(session);

            String currentTenantId = TenantContext.getCurrentTenantId();

            TenantContext.setCurrentTenantId(workflowExecutionId.getTenantId());

            try {
                RateLimitDecision rateLimitDecision = tryConsumeRequest(workflowExecutionId);

                if (!rateLimitDecision.allowed()) {
                    Map<String, Object> error = new LinkedHashMap<>();
                    error.put("event", "error");
                    error.put("message", rateLimitDecision.getRefusalMessage());

                    sendMessage(session, error);

                    return;
                }

                webhookWorkflowExecutor.stream(workflowExecutionId, webhookRequest, streamBridge);
            } finally {
                TenantContext.setCurrentTenantId(currentTenantId);
            }
        } catch (TooManyRequestsException tooManyRequestsException) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("event", "error");
            error.put("message", tooManyRequestsException.getMessage());

            sendMessage(session, error);
        } catch (Exception exception) {
            log.error("Error executing workflow", exception);

            Map<String, Object> error = new LinkedHashMap<>();
            error.put("event", "error");
            error.put("message", exception.getMessage());

            sendMessage(session, error);
        }
    }

    private WebSocketSession getConcurrentSession(WebSocketSession session) {
        return concurrentSessions.computeIfAbsent(
            session.getId(),
            sessionId -> new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT, SEND_BUFFER_SIZE_LIMIT));
    }

    private static WorkflowExecutionId getWorkflowExecutionId(Map<String, Object> request) {
        Object workflowExecutionId = request.get("workflowExecutionId");

        if (workflowExecutionId == null) {
            throw new IllegalArgumentException("workflowExecutionId is required");
        }

        if (!(workflowExecutionId instanceof String workflowExecutionIdString)) {
            throw new IllegalArgumentException("workflowExecutionId is invalid");
        }

        if (workflowExecutionIdString.isBlank()) {
            throw new IllegalArgumentException("workflowExecutionId is required");
        }

        try {
            return WorkflowExecutionId.parse(workflowExecutionIdString);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("workflowExecutionId is invalid", exception);
        }
    }

    private RateLimitDecision tryConsumeRequest(WorkflowExecutionId workflowExecutionId) {
        if (!requestLimiter.isLimited(RequestLimitType.SYNC)) {
            return RateLimitDecision.ALLOWED;
        }

        webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId);

        if (webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)) {
            return RateLimitDecision.ALLOWED;
        }

        return requestLimiter.tryConsume(RequestLimitType.SYNC);
    }

    private WebhookRequest buildWebhookRequest(Map<String, Object> request) {
        @SuppressWarnings("unchecked")
        Map<String, List<String>> headers = (Map<String, List<String>>) request.getOrDefault(
            "headers", new LinkedHashMap<>());

        @SuppressWarnings("unchecked")
        Map<String, List<String>> parameters = (Map<String, List<String>>) request.getOrDefault(
            "parameters", new LinkedHashMap<>());

        Object bodyContent = request.getOrDefault("body", new LinkedHashMap<>());

        WebhookRequest.WebhookBodyImpl body = new WebhookRequest.WebhookBodyImpl(
            bodyContent,
            WebhookRequest.WebhookBodyImpl.ContentType.JSON,
            "application/json",
            bodyContent.toString());

        String methodName = (String) request.getOrDefault("method", "POST");

        WebhookMethod method;

        try {
            method = WebhookMethod.valueOf(methodName.toUpperCase());
        } catch (IllegalArgumentException illegalArgumentException) {
            method = WebhookMethod.POST;
        }

        return new WebhookRequest(headers, parameters, body, method);
    }

    private void sendMessage(WebSocketSession session, Map<String, Object> data) {
        if (session == null || !session.isOpen()) {
            return;
        }

        try {
            String json = JsonUtils.write(data);

            session.sendMessage(new TextMessage(json));

            if (log.isDebugEnabled()) {
                log.debug("Sent WebSocket message: sessionId={}, event={}", session.getId(), data.get("event"));
            }
        } catch (IOException | SessionLimitExceededException exception) {
            log.error("Failed to send WebSocket message to session: {}", session.getId(), exception);
        }
    }

    /**
     * Returns the path segment that follows {@code webhooks}, which is the id in {@code /webhooks/{id}/wss}.
     */
    private static String extractId(URI uri) {
        if (uri == null) {
            return null;
        }

        String path = uri.getPath();

        if (path == null) {
            return null;
        }

        String[] segments = path.split("/");

        for (int i = 0; i < segments.length - 1; i++) {
            if ("webhooks".equals(segments[i])) {
                return segments[i + 1];
            }
        }

        return null;
    }

    private class WebSocketStreamBridge implements SseStreamBridge {

        private final WebSocketSession session;

        WebSocketStreamBridge(WebSocketSession session) {
            this.session = session;
        }

        @Override
        public void onEvent(Object payload) {
            Map<String, Object> event = new LinkedHashMap<>();

            event.put("event", "stream");
            event.put("data", payload);

            sendMessage(session, event);
        }

        @Override
        public void onComplete() {
            if (session.isOpen()) {
                Map<String, Object> complete = new LinkedHashMap<>();

                complete.put("event", "complete");
                complete.put("message", "Workflow execution completed");

                sendMessage(session, complete);

                closeSession(CloseStatus.NORMAL);
            }
        }

        @Override
        public void onError(Throwable throwable) {
            if (session.isOpen()) {
                Map<String, Object> error = new LinkedHashMap<>();

                error.put("event", "error");

                if (throwable instanceof CancellationException) {
                    error.put("message", "Workflow execution aborted");
                } else {
                    error.put("message", throwable.getMessage());
                }

                sendMessage(session, error);

                closeSession(CloseStatus.SERVER_ERROR);
            }
        }

        private void closeSession(CloseStatus closeStatus) {
            try {
                session.close(closeStatus);
            } catch (IOException ioException) {
                log.error("Error closing WebSocket session: {}", session.getId(), ioException);
            }
        }
    }
}
