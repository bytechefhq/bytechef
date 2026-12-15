/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.event.CustomEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import reactor.core.publisher.Sinks;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WebhookBridgeAgentApprovalTest {

    private static final Duration APPROVAL_CONFIRMATION_WAIT = Duration.ofMillis(200);
    private static final long CHAT_ID = 11L;
    private static final long JOB_ID = 77L;
    private static final String RESUME_ID = "signed-token";
    private static final String THREAD_ID = "00000000-0000-0000-0000-00000000004e";

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .build();

    private final List<String> requestBodies = new CopyOnWriteArrayList<>();

    private String baseUrl;
    private HttpServer httpServer;
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private JobFacade jobFacade;
    private SessionRepository sessionRepository;
    private AgentSubscriber subscriber;
    private WebhookBridgeAgent webhookBridgeAgent;

    @BeforeEach
    void setUp() throws AGUIException, IOException {
        InetAddress loopback = InetAddress.getLoopbackAddress();

        httpServer = HttpServer.create(new InetSocketAddress(loopback, 0), 0);

        httpServer.start();

        InetSocketAddress address = httpServer.getAddress();

        baseUrl = "http://" + loopback.getHostAddress() + ":" + address.getPort();
        inFlightAiHubRunRegistry = mock(InFlightAiHubRunRegistry.class);
        jobFacade = mock(JobFacade.class);
        sessionRepository = InMemorySessionRepository.builder()
            .build();
        subscriber = mock(AgentSubscriber.class);

        Sinks.Empty<Void> stopSink = Sinks.empty();

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        webhookBridgeAgent = new WebhookBridgeAgent(
            mock(WebhookWorkflowExecutor.class), mock(AiHubChatService.class),
            new WebhookResumeRegistry(new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME)), JSON_MAPPER,
            new AiHubSessionMemory(sessionRepository, null), mock(WorkflowChatGuard.class), jobFacade,
            inFlightAiHubRunRegistry, APPROVAL_CONFIRMATION_WAIT);

        givenApprovalRequest();
    }

    @AfterEach
    void tearDown() {
        httpServer.stop(0);
    }

    @Test
    void testApprovingStreamsTheAnswerAndKeepsTheDecisionBeforeIt() {
        givenResumeResponse(200, "text/event-stream", "data: The report\n\ndata:\" is sent.\"\n\n");

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of("comment", "Go ahead")));

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(subscriber).onRunStartedEvent(any());
        verify(subscriber).onRunFinishedEvent(any());

        assertThat(requestBodies).hasSize(1);
        assertThat(JSON_MAPPER.readValue(requestBodies.getFirst(), Map.class))
            .isEqualTo(Map.of("approved", true, "comment", "Go ahead"));

        List<Message> messages = sessionMessages();

        assertThat(messages).hasSize(6);
        assertThat(decisionOf(messages.get(4)))
            .isEqualTo(Map.of("approved", true, "kind", "approval-decision", "resumeId", RESUME_ID));
        assertThat(messages.get(5)
            .getText()).isEqualTo("The report is sent.");
    }

    @Test
    void testTheDecisionFieldWinsOverAFormFieldOfTheSameName() {
        givenResumeResponse(200, "text/event-stream", "data: Ok\n\n");

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, false, Map.of("approved", true)));

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        assertThat(JSON_MAPPER.readValue(requestBodies.getFirst(), Map.class)).isEqualTo(Map.of("approved", false));
    }

    @Test
    void testAnotherApprovalRequestAfterTheDecisionIsKept() {
        givenResumeResponse(
            200, "text/event-stream",
            "event: approval_request\ndata: {\"resumeId\":\"second-token\",\"resumeUrl\":\"" + baseUrl
                + "/second\",\"formTitle\":\"Second step?\"}\n\nevent: suspended\ndata: \"\"\n\n");

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of()));

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(subscriber).onCustomEvent(any());
        verify(subscriber, never()).onTextMessageContentEvent(any());

        List<Message> messages = sessionMessages();

        assertThat(messages).hasSize(7);
        assertThat(decisionOf(messages.get(6))).containsEntry("kind", "approval-request")
            .containsEntry("jobId", (int) JOB_ID)
            .containsEntry("resumeId", "second-token");
    }

    @Test
    void testAClosedApprovalIsRefusedAndNothingIsKept() {
        givenResumeResponse(410, "text/plain", "");

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of()))
            .isInstanceOf(ConflictException.class)
            .hasMessage("This approval has expired or was already resolved, and can no longer be submitted.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testAnApprovalThatNeedsAReviewerIsRefusedWithTheServersReason() {
        givenResumeResponse(
            403, "application/problem+json", "{\"detail\":\"This request needs an identified approver.\"}");

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of()))
            .isInstanceOf(ConflictException.class)
            .hasMessage("This request needs an identified approver.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testADecisionThatCannotBeSentSaysSoAndIsNotKept() {
        httpServer.stop(0);

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Failed to submit your decision. Please try again.");

        assertThat(sessionMessages()).hasSize(3);
    }

    @Test
    void testADecisionConfirmedLateIsKeptOnlyOnceItIsConfirmed() {
        CountDownLatch releaseLatch = new CountDownLatch(1);

        givenLateResumeResponse(releaseLatch, 200, "text/event-stream", "data: The report is sent.\n\n");

        LocalAgent agent = webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of());

        assertThat(sessionMessages()).hasSize(3);

        releaseLatch.countDown();

        run(agent);

        verify(subscriber, timeout(5000)).onRunFinalized(any());
        verify(subscriber).onRunFinishedEvent(any());
        verify(subscriber, never()).onCustomEvent(any());

        List<Message> messages = sessionMessages();

        assertThat(messages).hasSize(6);
        assertThat(decisionOf(messages.get(4)))
            .isEqualTo(Map.of("approved", true, "kind", "approval-decision", "resumeId", RESUME_ID));
        assertThat(messages.get(5)
            .getText()).isEqualTo("The report is sent.");
    }

    @Test
    void testADecisionRefusedLateIsNotKeptAndOpensTheApprovalAgain() {
        CountDownLatch releaseLatch = new CountDownLatch(1);

        givenLateResumeResponse(releaseLatch, 503, "text/plain", "");

        LocalAgent agent = webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of());

        releaseLatch.countDown();

        run(agent);

        assertThatTheApprovalIsOpenAgain();
    }

    @Test
    void testADecisionWhoseConnectionBreaksIsNotKeptAndOpensTheApprovalAgain() {
        CountDownLatch releaseLatch = new CountDownLatch(1);

        httpServer.createContext("/resume", exchange -> {
            awaitRelease(releaseLatch);

            exchange.close();
        });

        LocalAgent agent = webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of());

        releaseLatch.countDown();

        run(agent);

        assertThatTheApprovalIsOpenAgain();
    }

    @Test
    void testADecidedApprovalCannotBeDecidedAgain() {
        givenResumeResponse(200, "text/event-stream", "data: Sent.\n\n");

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of()));

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, RESUME_ID, true, Map.of()))
            .isInstanceOf(ConflictException.class);

        assertThat(requestBodies).hasSize(1);
    }

    @Test
    void testAnApprovalThisChatDoesNotHoldIsNotFound() {
        AiHubChat aiHubChat = createChat();

        assertThatThrownBy(() -> webhookBridgeAgent.decideApproval(aiHubChat, "other-token", true, Map.of()))
            .isInstanceOf(NotFoundException.class);

        assertThat(requestBodies).isEmpty();
    }

    @Test
    void testAFailedRunAfterTheDecisionEndsWithARunError() {
        givenResumeResponse(200, "text/event-stream", "event: error\ndata: \"Job failed: boom\"\n\n");

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of()));

        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunErrorEvent(errorCaptor.capture());
        verify(subscriber, timeout(5000)).onRunFinalized(any());

        RunErrorEvent runErrorEvent = errorCaptor.getValue();

        assertThat(runErrorEvent.getError()).contains("Job failed: boom");
        assertThat(sessionMessages()).hasSize(5);
    }

    @Test
    void testStopAfterTheDecisionStopsTheJobThatAsked() {
        Sinks.Empty<Void> stopSink = Sinks.empty();

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        CountDownLatch releaseLatch = new CountDownLatch(1);

        httpServer.createContext("/resume", exchange -> {
            exchange.getResponseHeaders()
                .set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);

            exchange.getResponseBody()
                .write("data: Sending\n\n".getBytes(StandardCharsets.UTF_8));
            exchange.getResponseBody()
                .flush();

            awaitRelease(releaseLatch);

            exchange.close();
        });

        run(webhookBridgeAgent.decideApproval(createChat(), RESUME_ID, true, Map.of()));

        verify(subscriber, timeout(5000)).onTextMessageContentEvent(any());

        stopSink.tryEmitEmpty();

        verify(jobFacade, timeout(5000)).stopJob(JOB_ID);

        releaseLatch.countDown();

        verify(subscriber, timeout(5000)).onRunFinalized(any());
    }

    private void assertThatTheApprovalIsOpenAgain() {
        ArgumentCaptor<CustomEvent> customEventCaptor = ArgumentCaptor.forClass(CustomEvent.class);
        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(5000)).onRunFinalized(any());

        InOrder inOrder = inOrder(subscriber);

        inOrder.verify(subscriber)
            .onCustomEvent(customEventCaptor.capture());
        inOrder.verify(subscriber)
            .onRunErrorEvent(errorCaptor.capture());

        CustomEvent customEvent = customEventCaptor.getValue();
        RunErrorEvent runErrorEvent = errorCaptor.getValue();

        assertThat(customEvent.getName()).isEqualTo("approval-decision-not-submitted");
        assertThat(customEvent.getValue()).isEqualTo(Map.of("resumeId", RESUME_ID));
        assertThat(runErrorEvent.getError()).isEqualTo("Failed to submit your decision. Please try again.");
        assertThat(sessionMessages()).hasSize(3);

        verify(jobFacade, never()).stopJob(JOB_ID);
    }

    private static void awaitRelease(CountDownLatch releaseLatch) {
        try {
            assertThat(releaseLatch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();
        }
    }

    private void run(LocalAgent agent) {
        agent.runAgent(
            RunAgentParameters.builder()
                .threadId(THREAD_ID)
                .runId("run-2")
                .state(new State())
                .messages(List.of())
                .build(),
            subscriber);
    }

    private void givenApprovalRequest() {
        sessionRepository.save(
            Session.builder()
                .id(THREAD_ID)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());

        appendMessage(new UserMessage("Send the report"));
        appendMessage(
            AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new ToolCall("workflow-approval-1", "function", "requestWorkflowApproval", "{}")))
                .build());
        appendMessage(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponse(
                            "workflow-approval-1", "requestWorkflowApproval",
                            JSON_MAPPER.writeValueAsString(
                                Map.of(
                                    "jobId", JOB_ID, "kind", "approval-request", "resumeId", RESUME_ID, "resumeUrl",
                                    baseUrl + "/resume")))))
                .build());
    }

    private void appendMessage(Message message) {
        sessionRepository.appendEvent(
            SessionEvent.builder()
                .sessionId(THREAD_ID)
                .message(message)
                .build());
    }

    private void givenResumeResponse(int status, String contentType, String body) {
        givenLateResumeResponse(new CountDownLatch(0), status, contentType, body);
    }

    private void givenLateResumeResponse(
        CountDownLatch releaseLatch, int status, String contentType, String body) {

        httpServer.createContext("/resume", exchange -> {
            try (InputStream inputStream = exchange.getRequestBody()) {
                requestBodies.add(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
            }

            awaitRelease(releaseLatch);

            byte[] response = body.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders()
                .set("Content-Type", contentType);
            exchange.sendResponseHeaders(status, response.length == 0 ? -1 : response.length);

            if (response.length > 0) {
                exchange.getResponseBody()
                    .write(response);
            }

            exchange.close();
        });
    }

    private List<Message> sessionMessages() {
        List<Message> messages = new ArrayList<>();

        for (SessionEvent sessionEvent : sessionRepository.findEvents(THREAD_ID, EventFilter.all())) {
            messages.add(sessionEvent.getMessage());
        }

        return messages;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> decisionOf(Message message) {
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) message;

        ToolResponse toolResponse = toolResponseMessage.getResponses()
            .getFirst();

        return JSON_MAPPER.readValue(toolResponse.responseData(), Map.class);
    }

    private static AiHubChat createChat() {
        AiHubChat aiHubChat = new AiHubChat(3L);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setTitle("Approval Test");

        return aiHubChat;
    }
}
