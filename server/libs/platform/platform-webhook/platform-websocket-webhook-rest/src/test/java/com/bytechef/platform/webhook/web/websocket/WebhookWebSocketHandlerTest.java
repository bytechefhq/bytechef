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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RequestLimitType;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.webhook.exception.WebhookErrorType;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WebhookWebSocketHandlerTest {

    private static final String TRIGGER_NAME = "trigger_1";
    private static final String WORKFLOW_UUID = "workflow-uuid";

    private final RequestLimiter requestLimiter = mock(RequestLimiter.class);
    private final WebhookWorkflowExecutor webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);

    private WebhookWebSocketHandler webhookWebSocketHandler;

    @BeforeEach
    void beforeEach() {
        webhookWebSocketHandler = new WebhookWebSocketHandler(
            JsonMapper.builder()
                .build(),
            requestLimiter, webhookWorkflowExecutor);
    }

    @Test
    void testConnectionSendsTheConnectedEventWithTheWebhookId() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        webhookWebSocketHandler.afterConnectionEstablished(webSocketSession);

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "connected", "id", "webhook-1"));

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testTextMessageWithoutTheExecuteActionIsAcknowledged() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");
        String payload = "{\"action\":\"ping\"}";

        webhookWebSocketHandler.handleTextMessage(webSocketSession, new TextMessage(payload));

        assertThat(getSentMessages(webSocketSession)).containsExactly(Map.of("data", payload, "event", "ack"));

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testTextMessageThatIsNotJsonIsAnsweredWithAnError() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        webhookWebSocketHandler.handleTextMessage(webSocketSession, new TextMessage("not json"));

        List<Map<String, Object>> sentMessages = getSentMessages(webSocketSession);

        assertThat(sentMessages).hasSize(1);

        Map<String, Object> errorMessage = sentMessages.getFirst();

        assertThat(errorMessage).containsEntry("event", "error");
        assertThat((String) errorMessage.get("message")).startsWith("Error processing message: ");
    }

    @Test
    void testExecuteWithoutAWorkflowExecutionIdIsAnsweredWithAnError() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        webhookWebSocketHandler.handleTextMessage(webSocketSession, new TextMessage("{\"action\":\"execute\"}"));

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"),
            Map.of("event", "error", "message", "workflowExecutionId is required"));

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testExecuteWithAWorkflowExecutionIdStartsTheWorkflowWithTheParsedId() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession,
            new TextMessage("{\"action\":\"execute\",\"workflowExecutionId\":\"" + createWebhookId() + "\"}"));

        ArgumentCaptor<WorkflowExecutionId> workflowExecutionIdArgumentCaptor =
            ArgumentCaptor.forClass(WorkflowExecutionId.class);

        verify(webhookWorkflowExecutor).stream(
            workflowExecutionIdArgumentCaptor.capture(), any(WebhookRequest.class), any(SseStreamBridge.class));

        WorkflowExecutionId workflowExecutionId = workflowExecutionIdArgumentCaptor.getValue();

        assertThat(workflowExecutionId.getTenantId()).isEqualTo("public");
        assertThat(workflowExecutionId.getType()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(workflowExecutionId.getJobPrincipalId()).isEqualTo(1L);
        assertThat(workflowExecutionId.getWorkflowUuid()).isEqualTo(WORKFLOW_UUID);
        assertThat(workflowExecutionId.getTriggerName()).isEqualTo(TRIGGER_NAME);

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"));
    }

    @Test
    void testExecuteStreamsTheWorkflowInTheTenantOfTheWorkflowExecutionId() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");
        AtomicReference<String> streamTenantIdReference = new AtomicReference<>();

        when(webhookWorkflowExecutor.stream(any(WorkflowExecutionId.class), any(WebhookRequest.class), any()))
            .thenAnswer(invocation -> {
                streamTenantIdReference.set(TenantContext.getCurrentTenantId());

                return CompletableFuture.completedFuture(null);
            });

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession,
            new TextMessage(
                "{\"action\":\"execute\",\"workflowExecutionId\":\"" + createWebhookId("tenant1") + "\"}"));

        assertThat(streamTenantIdReference.get()).isEqualTo("tenant1");
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo("public");
    }

    @Test
    void testExecuteAboveTheLimitIsAnsweredWithAnErrorWithoutRun() throws Exception {
        AtomicReference<String> chargedTenantIdReference = new AtomicReference<>();
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        when(requestLimiter.isLimited(RequestLimitType.SYNC)).thenReturn(true);
        when(requestLimiter.tryConsume(RequestLimitType.SYNC)).thenAnswer(invocation -> {
            chargedTenantIdReference.set(TenantContext.getCurrentTenantId());

            return RateLimitDecision.refused(Duration.ofSeconds(7));
        });

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession,
            new TextMessage(
                "{\"action\":\"execute\",\"workflowExecutionId\":\"" + createWebhookId("tenant1") + "\"}"));

        assertThat(chargedTenantIdReference.get()).isEqualTo("tenant1");
        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"),
            Map.of("event", "error", "message", "Request limit reached. Try again in 7 seconds."));

        verify(webhookWorkflowExecutor, never()).stream(any(), any(), any());
    }

    @Test
    void testARefusedRunIsAnsweredWithAnError() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        when(webhookWorkflowExecutor.stream(any(), any(), any()))
            .thenThrow(RunLimitExceededException.ofConcurrentRuns());

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession,
            new TextMessage(
                "{\"action\":\"execute\",\"workflowExecutionId\":\"" + createWebhookId("tenant1") + "\"}"));

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"),
            Map.of(
                "event", "error", "message",
                "Concurrent workflow run limit reached. Try again when a running workflow finishes."));
    }

    @Test
    void testExecuteOfADisabledWorkflowDoesNotUseTheLimitOfTheTenant() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        when(requestLimiter.isLimited(RequestLimitType.SYNC)).thenReturn(true);
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession,
            new TextMessage(
                "{\"action\":\"execute\",\"workflowExecutionId\":\"" + createWebhookId("tenant1") + "\"}"));

        verify(requestLimiter, never()).tryConsume(any());
        verify(webhookWorkflowExecutor).stream(any(), any(), any());
    }

    @Test
    void testExecuteWithAForgedIdDoesNotUseTheLimitOfTheTenant() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        when(requestLimiter.isLimited(RequestLimitType.SYNC)).thenReturn(true);
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenThrow(new IllegalArgumentException("Workflow does not exist"));

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession,
            new TextMessage(
                "{\"action\":\"execute\",\"workflowExecutionId\":\"" + createWebhookId("tenant1") + "\"}"));

        verify(requestLimiter, never()).tryConsume(any());
        verify(webhookWorkflowExecutor, never()).stream(any(), any(), any());
    }

    @Test
    void testExecuteWithAnInvalidWorkflowExecutionIdIsAnsweredWithAnError() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession, new TextMessage("{\"action\":\"execute\",\"workflowExecutionId\":\"invalid\"}"));

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"),
            Map.of("event", "error", "message", "workflowExecutionId is invalid"));

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testExecuteWithANonStringWorkflowExecutionIdIsAnsweredWithAnError() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession, new TextMessage("{\"action\":\"execute\",\"workflowExecutionId\":42}"));

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"),
            Map.of("event", "error", "message", "workflowExecutionId is invalid"));

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testExecuteStreamsTheEventsAndTheCompletionToTheSession() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        webhookWebSocketHandler.afterConnectionEstablished(webSocketSession);

        SseStreamBridge sseStreamBridge = execute(webSocketSession);

        sseStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", "5")));
        sseStreamBridge.onEvent("chunk");
        sseStreamBridge.onComplete();

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "connected", "id", "webhook-1"),
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"),
            Map.of("data", Map.of("event", "start", "payload", Map.of("jobId", "5")), "event", "stream"),
            Map.of("data", "chunk", "event", "stream"),
            Map.of("event", "complete", "message", "Workflow execution completed"));

        verify(webSocketSession).close(CloseStatus.NORMAL);
    }

    @Test
    void testExecuteStreamsAnErrorToTheSession() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        SseStreamBridge sseStreamBridge = execute(webSocketSession);

        sseStreamBridge.onEvent("chunk");
        sseStreamBridge.onError(new IllegalStateException("job failed"));

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"),
            Map.of("data", "chunk", "event", "stream"),
            Map.of("event", "error", "message", "job failed"));

        verify(webSocketSession).close(CloseStatus.SERVER_ERROR);
    }

    @Test
    void testExecuteOfARefusedTriggerIsAnsweredWithAnError() throws Exception {
        String webhookId = createWebhookId();
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/" + webhookId + "/wss");

        when(webhookWorkflowExecutor.stream(any(WorkflowExecutionId.class), any(WebhookRequest.class), any()))
            .thenAnswer(invocation -> {
                SseStreamBridge sseStreamBridge = invocation.getArgument(2);

                sseStreamBridge.onError(
                    new ConfigurationException("Trigger can't be called", WebhookErrorType.TRIGGER_NOT_CALLABLE));

                return CompletableFuture.completedFuture(null);
            });

        webhookWebSocketHandler.handleTextMessage(
            webSocketSession,
            new TextMessage("{\"action\":\"execute\",\"workflowExecutionId\":\"" + webhookId + "\"}"));

        List<Map<String, Object>> sentMessages = getSentMessages(webSocketSession);

        assertThat(sentMessages).extracting(sentMessage -> sentMessage.get("event"))
            .containsExactly("start", "error");
        assertThat(sentMessages.getLast()).containsEntry("message", "Trigger can't be called");

        verify(webSocketSession).close(CloseStatus.SERVER_ERROR);
    }

    @Test
    void testExecuteDoesNotStreamToASessionThatHasClosed() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        SseStreamBridge sseStreamBridge = execute(webSocketSession);

        when(webSocketSession.isOpen()).thenReturn(false);

        sseStreamBridge.onEvent("chunk");
        sseStreamBridge.onComplete();

        assertThat(getSentMessages(webSocketSession)).containsExactly(
            Map.of("event", "start", "message", "Workflow execution started", "webhookId", "webhook-1"));

        verify(webSocketSession, never()).close(any(CloseStatus.class));
    }

    @Test
    void testConcurrentSendsFromTheHandlerAndTheStreamBridgeAreAllDeliveredOneAtATime() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");
        AtomicBoolean sendInProgress = new AtomicBoolean();
        List<String> deliveredPayloads = new CopyOnWriteArrayList<>();

        doAnswer(invocation -> {
            if (!sendInProgress.compareAndSet(false, true)) {
                throw new IllegalStateException("The remote endpoint was in state [TEXT_PARTIAL_WRITING]");
            }

            try {
                Thread.sleep(1);

                TextMessage textMessage = invocation.getArgument(0);

                deliveredPayloads.add(textMessage.getPayload());
            } finally {
                sendInProgress.set(false);
            }

            return null;
        }).when(webSocketSession)
            .sendMessage(any());

        SseStreamBridge sseStreamBridge = execute(webSocketSession);

        int threadCount = 8;
        int messagesPerThread = 25;
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Throwable> sendFailures = new CopyOnWriteArrayList<>();
        List<Thread> threads = new ArrayList<>();

        for (int threadIndex = 0; threadIndex < threadCount; threadIndex++) {
            boolean streamThread = threadIndex % 2 == 0;

            threads.add(Thread.startVirtualThread(() -> {
                try {
                    startLatch.await();

                    for (int messageIndex = 0; messageIndex < messagesPerThread; messageIndex++) {
                        if (streamThread) {
                            sseStreamBridge.onEvent("chunk");
                        } else {
                            webhookWebSocketHandler.handleTextMessage(
                                webSocketSession, new TextMessage("{\"action\":\"ping\"}"));
                        }
                    }
                } catch (Throwable throwable) {
                    sendFailures.add(throwable);
                }
            }));
        }

        assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
            startLatch.countDown();

            for (Thread thread : threads) {
                thread.join();
            }
        });

        assertThat(sendFailures).isEmpty();
        assertThat(deliveredPayloads).hasSize(1 + threadCount * messagesPerThread);
    }

    @Test
    void testMessagesAreNotSentToAClosedSession() throws Exception {
        WebSocketSession webSocketSession = mockWebSocketSession("session-1", "/webhooks/webhook-1/wss");

        when(webSocketSession.isOpen()).thenReturn(false);

        webhookWebSocketHandler.handleTextMessage(webSocketSession, new TextMessage("{\"action\":\"ping\"}"));

        verify(webSocketSession, never()).sendMessage(any());
    }

    private SseStreamBridge execute(WebSocketSession webSocketSession) throws Exception {
        webhookWebSocketHandler.handleTextMessage(
            webSocketSession,
            new TextMessage("{\"action\":\"execute\",\"workflowExecutionId\":\"" + createWebhookId() + "\"}"));

        ArgumentCaptor<SseStreamBridge> sseStreamBridgeArgumentCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        verify(webhookWorkflowExecutor).stream(
            any(WorkflowExecutionId.class), any(WebhookRequest.class), sseStreamBridgeArgumentCaptor.capture());

        return sseStreamBridgeArgumentCaptor.getValue();
    }

    private static String createWebhookId() {
        return createWebhookId("public");
    }

    private static String createWebhookId(String tenantId) {
        TenantContext.setCurrentTenantId(tenantId);

        try {
            WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
                PlatformType.AUTOMATION, 1L, WORKFLOW_UUID, TRIGGER_NAME);

            return workflowExecutionId.toString();
        } finally {
            TenantContext.resetCurrentTenantId();
        }
    }

    private static List<Map<String, Object>> getSentMessages(WebSocketSession webSocketSession) throws Exception {
        ArgumentCaptor<TextMessage> textMessageArgumentCaptor = ArgumentCaptor.forClass(TextMessage.class);

        verify(webSocketSession, timeout(5000).atLeastOnce()).sendMessage(textMessageArgumentCaptor.capture());

        return textMessageArgumentCaptor.getAllValues()
            .stream()
            .map(textMessage -> JsonUtils.readMap(textMessage.getPayload(), Object.class))
            .toList();
    }

    private static WebSocketSession mockWebSocketSession(String id, String uri) {
        WebSocketSession webSocketSession = mock(WebSocketSession.class);

        when(webSocketSession.getId()).thenReturn(id);
        when(webSocketSession.getUri()).thenReturn(URI.create(uri));
        when(webSocketSession.isOpen()).thenReturn(true);

        return webSocketSession;
    }
}
