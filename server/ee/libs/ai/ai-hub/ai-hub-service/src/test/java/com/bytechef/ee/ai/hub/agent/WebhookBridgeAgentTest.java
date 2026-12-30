/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.longThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.RunFinishedEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.AssistantMessage;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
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
class WebhookBridgeAgentTest {

    private static final String THREAD_ID = "00000000-0000-0000-0000-00000000004e";
    private static final String RUN_ID = "run-1";
    private static final long CHAT_ID = 11L;
    private static final String FALLBACK_REPLY_FRAGMENT = "This workflow finished but produced no chat reply.";

    private WebhookWorkflowExecutor executor;
    private AiHubChatService aiHubChatService;
    private WebhookResumeRegistry webhookResumeRegistry;
    private WorkflowChatGuard workflowChatGuard;
    private JobFacade jobFacade;
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private SessionRepository sessionRepository;
    private AgentSubscriber subscriber;

    private final WorkflowChatRequestFollower workflowChatRequestFollower = mock(WorkflowChatRequestFollower.class);

    @BeforeEach
    void setUp() {
        executor = mock(WebhookWorkflowExecutor.class);
        aiHubChatService = mock(AiHubChatService.class);
        webhookResumeRegistry =
            new WebhookResumeRegistry(new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME));
        workflowChatGuard = mock(WorkflowChatGuard.class);
        jobFacade = mock(JobFacade.class);
        inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        sessionRepository = InMemorySessionRepository.builder()
            .build();
        subscriber = mock(AgentSubscriber.class);

        when(workflowChatGuard.tryAdmit(anyString())).thenReturn(WorkflowChatGuard.AdmissionResult.admit());
    }

    @Test
    void testRefusesARunWithoutAVerifiedTenant() throws AGUIException {
        createAgent().runAgent(parametersOf(buildInput("hello"), new State()), subscriber);

        assertThat(captureRunError()).contains("carries no tenant");
        verifyNoInteractions(executor);
    }

    @Test
    void testEmitsErrorWhenChatNotFound() throws AGUIException {
        when(aiHubChatService.findByThreadId(THREAD_ID)).thenReturn(Optional.empty());

        createAgent().runAgent(parametersOf(buildInput("hello")), subscriber);

        assertThat(captureRunError()).contains("AiHubChat not found");
        verify(subscriber, timeout(2000)).onRunFinalized(any());
    }

    @Test
    void testEmitsRoutingMisrouteErrorForStandardChat() throws AGUIException {
        givenChat(createChat(AiHubChatKind.STANDARD, "title"));

        createAgent().runAgent(parametersOf(buildInput("hello")), subscriber);

        assertThat(captureRunError()).contains("kind mismatch");
        verify(executor, never()).executeSync(any(), any(), any());
    }

    @Test
    void testDisabledWorkflowEndsWithARunErrorAndFreesTheChat() throws AGUIException {
        givenChat(createChat(AiHubChatKind.WORKFLOW_CHAT, "My Helpful Bot"));

        when(executor.isWorkflowDisabled(any())).thenReturn(true);

        createAgent().runAgent(parametersOf(buildInput("hello")), subscriber);

        assertThat(captureRunError())
            .contains("disabled")
            .contains("My Helpful Bot")
            .contains("Re-enable");
        verify(subscriber, timeout(2000)).onRunFinalized(any());
        verifyNoInteractions(jobFacade);
        verify(executor, never()).executeSync(any(), any(), any());
        verify(executor, never()).stream(any(), any(), any(), any());
    }

    @Test
    void testEmitsFriendlyDeletedWorkflowMessageWhenLookupThrows() throws AGUIException {
        givenChat(createChat(AiHubChatKind.WORKFLOW_CHAT, "Stale Chat"));

        when(executor.isWorkflowDisabled(any(WorkflowExecutionId.class)))
            .thenThrow(new RuntimeException("workflow not found"));

        createAgent().runAgent(parametersOf(buildInput("hello")), subscriber);

        assertThat(captureRunError())
            .contains("can no longer be reached")
            .contains("Stale Chat")
            .contains("Archive this chat");
    }

    @Test
    void testUnresolvableWorkflowExecutionIdEndsWithARunError() throws AGUIException {
        AiHubChat aiHubChat = createChat(AiHubChatKind.WORKFLOW_CHAT, "Chat");

        aiHubChat.setWorkflowExecutionId("garbage");

        givenChat(aiHubChat);

        createAgent().runAgent(parametersOf(buildInput("hello")), subscriber);

        assertThat(captureRunError()).contains("Failed to parse workflow execution id");
        verify(subscriber, timeout(2000)).onRunFinalized(any());
        verifyNoInteractions(executor, jobFacade, workflowChatGuard);
        verify(subscriber, never()).onNewMessage(any());
        verify(subscriber, never()).onRunFinishedEvent(any());
    }

    @Test
    void testRateLimitedTurnEndsWithTheGuardsMessage() throws AGUIException {
        givenChat(createChat(AiHubChatKind.WORKFLOW_CHAT, "Chat"));

        when(workflowChatGuard.tryAdmit(THREAD_ID))
            .thenReturn(WorkflowChatGuard.AdmissionResult.rateLimited(Duration.ofMillis(500)));

        createAgent().runAgent(parametersOf(buildInput("hello")), subscriber);

        assertThat(captureRunError()).contains("too quickly");
        verifyNoInteractions(executor);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRequestBodyCarriesConversationIdAndChatId() throws AGUIException {
        givenSyncChat();

        when(executor.executeSync(any(WorkflowExecutionId.class), any(WebhookRequest.class), any(LongConsumer.class)))
            .thenReturn(Map.of("message", "ok"));

        createAgent().runAgent(parametersOf(buildInput("Hello")), subscriber);

        ArgumentCaptor<WebhookRequest> requestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(executor, timeout(2000)).executeSync(any(WorkflowExecutionId.class), requestCaptor.capture(),
            any(LongConsumer.class));

        WebhookRequest captured = requestCaptor.getValue();

        WebhookRequest.WebhookBodyImpl body = captured.body();

        Map<String, Object> content = (Map<String, Object>) body.getContent();

        assertThat(content)
            .containsEntry("message", "Hello")
            .containsEntry("chatId", THREAD_ID)
            .containsEntry("conversationId", "workflow-chat:" + THREAD_ID)
            .containsEntry("attachments", List.of());
        assertThat(captured.parameters())
            .containsEntry("message", List.of("Hello"))
            .containsEntry("chatId", List.of(THREAD_ID))
            .containsEntry("conversationId", List.of("workflow-chat:" + THREAD_ID));
    }

    @Test
    void testTriggerInstanceNameDoesNotLogANonChatTriggerMessage() throws AGUIException {
        AiHubChat aiHubChat = createChat(AiHubChatKind.WORKFLOW_CHAT, "Chat");
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "uuid-123", "trigger_1");

        aiHubChat.setWorkflowExecutionId(workflowExecutionId.toString());

        givenChat(aiHubChat);

        when(executor.getWebhookTriggerFlags(any(WorkflowExecutionId.class)))
            .thenReturn(new WebhookTriggerFlags(false, true, false, false, false));
        when(executor.executeSync(any(), any(), any())).thenReturn(Map.of("message", "done"));

        Logger bridgeLogger = (Logger) LoggerFactory.getLogger(WebhookBridgeAgent.class);
        Level originalLevel = bridgeLogger.getLevel();
        ListAppender<ILoggingEvent> logAppender = new ListAppender<>();

        logAppender.start();
        bridgeLogger.addAppender(logAppender);
        bridgeLogger.setLevel(Level.DEBUG);

        try {
            createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

            assertThat(captureAssistantReply()).isEqualTo("done");
            verify(subscriber, timeout(2000)).onRunFinalized(any());
        } finally {
            bridgeLogger.setLevel(originalLevel);
            bridgeLogger.detachAppender(logAppender);
        }

        assertThat(logAppender.list)
            .extracting(ILoggingEvent::getFormattedMessage)
            .noneMatch(message -> message.contains("non-chat trigger"));
    }

    @Test
    void testSyncPathCallsExecuteSyncDirectly() throws AGUIException {
        givenSyncChat();

        when(executor.executeSync(any(), any(), any())).thenReturn(Map.of("message", "done"));

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        assertThat(captureAssistantReply()).isEqualTo("done");
        verify(subscriber, timeout(2000)).onRunFinishedEvent(any(RunFinishedEvent.class));
        verify(subscriber, timeout(2000)).onRunFinalized(any());
        verify(subscriber, never()).onRunErrorEvent(any());
    }

    @Test
    void testPersistsTheUserMessageUnderItsClientMessageId() throws AGUIException {
        givenSyncChat();

        when(executor.executeSync(any(), any(), any())).thenReturn(Map.of("message", "done"));

        String userMessageId = "6f1d2c3b-4a5e-4f60-8a7b-9c0d1e2f3a4b";

        createAgent().runAgent(parametersOf(buildInput("hi", userMessageId)), subscriber);

        verify(subscriber, timeout(2000)).onRunFinalized(any());

        List<SessionEvent> userEvents = sessionRepository.findEvents(THREAD_ID, EventFilter.all())
            .stream()
            .filter(sessionEvent -> sessionEvent.getMessageType() == MessageType.USER)
            .toList();

        assertThat(userEvents).extracting(SessionEvent::getId)
            .containsExactly(userMessageId);
    }

    @Test
    void testSyncExecutionFailureEndsWithARunError() throws AGUIException {
        givenSyncChat();

        when(executor.executeSync(any(), any(), any())).thenThrow(new IllegalStateException("Workflow blew up"));

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        assertThat(captureRunError()).isEqualTo("Workflow blew up");
        verify(subscriber, timeout(2000)).onRunFinalized(any());
    }

    @Test
    void testWebhookResponseEnvelopeUnwrapsBodyMessage() throws AGUIException {
        givenSyncChat();

        Map<String, Object> webhookResponseEnvelope = Map.of(
            "type", "JSON",
            "body", Map.of("message", "Hello!", "attachments", List.of()),
            "headers", Map.of(),
            "statusCode", 200);

        when(executor.executeSync(any(WorkflowExecutionId.class), any(WebhookRequest.class), any(LongConsumer.class)))
            .thenReturn(Map.of(MetadataConstants.WEBHOOK_RESPONSE, webhookResponseEnvelope));

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        assertThat(captureAssistantReply()).isEqualTo("Hello!");
    }

    @Test
    void testWebhookResponseEnvelopeWithStringBody() throws AGUIException {
        givenSyncChat();

        Map<String, Object> webhookResponseEnvelope = Map.of(
            "type", "RAW",
            "body", "Plain text reply",
            "headers", Map.of(),
            "statusCode", 200);

        when(executor.executeSync(any(WorkflowExecutionId.class), any(WebhookRequest.class), any(LongConsumer.class)))
            .thenReturn(Map.of(MetadataConstants.WEBHOOK_RESPONSE, webhookResponseEnvelope));

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        assertThat(captureAssistantReply()).isEqualTo("Plain text reply");
    }

    @Test
    void testTopLevelMessageMapStillEmitsAssistantText() throws AGUIException {
        givenSyncChat();

        when(executor.executeSync(any(WorkflowExecutionId.class), any(WebhookRequest.class), any(LongConsumer.class)))
            .thenReturn(Map.of("message", "Top-level reply"));

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        assertThat(captureAssistantReply()).isEqualTo("Top-level reply");
    }

    @Test
    void testEmptyOutputCompletesWithTheFallbackReply() throws AGUIException {
        givenSyncChat();

        when(executor.executeSync(any(), any(), any())).thenReturn(Map.of());

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        String reply = captureAssistantReply();

        assertThat(reply)
            .startsWith(FALLBACK_REPLY_FRAGMENT)
            .contains("Response to Chat Request");
        verify(subscriber, timeout(2000)).onRunFinalized(any());
        verify(subscriber, never()).onRunErrorEvent(any());
        verify(subscriber, never()).onRunFailed(any(), any());
        assertThat(sessionMessages())
            .extracting(Message::getMessageType, Message::getText)
            .containsExactly(tuple(MessageType.USER, "hi"), tuple(MessageType.ASSISTANT, reply));
    }

    @Test
    void testWorkflowThatCanPauseTakesTheStreamingPathWithoutAStreamingTask() throws AGUIException {
        givenSyncChat();

        when(executor.hasSuspendingTask(any(WorkflowExecutionId.class))).thenReturn(true);
        when(executor.stream(any(), any(), any(), any())).thenReturn(new CompletableFuture<>());

        createAgent().runAgent(parametersOf(buildInput("send the email")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), any());
        verify(executor, never()).executeSync(any(), any(), any());
    }

    @Test
    void testAWorkflowChatNamesThePersonWhoStartedTheRun() throws AGUIException {
        State state = new State();

        state.set(AiHubStateKeys.AUTHENTICATED_LOGIN, "ana");
        state.set(AiHubStateKeys.VERIFIED_TENANT_ID, "acme");

        givenStreamingChat();

        createAgent().runAgent(parametersOf(buildInput("send the email"), state), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), eq(Map.of(MetadataConstants.STARTED_BY, "ana")), any());
    }

    @Test
    void testARunStateWithoutALoginNamesNobody() throws AGUIException {
        givenStreamingChat();

        createAgent().runAgent(parametersOf(buildInput("send the email")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), eq(Map.of()), any());
    }

    @Test
    void testStreamingPathPersistsTheAccumulatedReplyOnFinalize() throws AGUIException {
        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("stream please")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onEvent("Hello ");
        bridge.onEvent("world");
        bridge.onComplete();

        verify(subscriber, timeout(2000)).onRunFinalized(any());
        assertThat(sessionMessages())
            .extracting(Message::getText)
            .containsExactly("stream please", "Hello world");
    }

    @Test
    void testSyncPathPersistsTheWorkflowQuestionWithTheTurn() throws AGUIException {
        givenSyncChat();

        when(executor.executeSync(any(), any(), any())).thenReturn(workflowQuestionOutputs());

        createAgent().runAgent(parametersOf(buildInput("book a room")), subscriber);

        verify(subscriber, timeout(2000)).onRunFinalized(any());

        assertPersistedWorkflowQuestion("book a room");
    }

    @Test
    void testStreamingPathPersistsTheWorkflowQuestionWithTheTurn() throws AGUIException {
        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("book a room")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onEvent(workflowQuestionOutputs());
        bridge.onComplete();

        verify(subscriber, timeout(2000)).onRunFinalized(any());

        assertPersistedWorkflowQuestion("book a room");
    }

    @Test
    void testStreamingPathPersistsTheApprovalRequestWithTheTurn() throws AGUIException {
        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("send the report")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 77)));
        bridge.onEvent(
            Map.of(
                "__eventType", "approval_request", "expiresAt", "2026-12-20T10:00:00Z", "formDescription",
                "To the whole team", "formTitle", "Send the report?", "formUrl", "http://localhost/resume/token",
                "inputs", List.of(Map.of("name", "reason")), "resumeId", "token", "resumeUrl",
                "http://localhost/job/resume/token"));
        bridge.onSuspend();

        verify(subscriber, timeout(2000)).onRunFinalized(any());

        List<Message> messages = sessionMessages();

        assertThat(messages).hasSize(3);

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) messages.get(2);

        ToolResponseMessage.ToolResponse toolResponse = toolResponseMessage.getResponses()
            .getFirst();

        assertThat(toolResponse.name()).isEqualTo("requestWorkflowApproval");
        assertThat(JsonMapper.builder()
            .build()
            .readValue(toolResponse.responseData(), Map.class)).isEqualTo(
                Map.of(
                    "expiresAt", "2026-12-20T10:00:00Z", "formDescription", "To the whole team", "formTitle",
                    "Send the report?", "formUrl", "http://localhost/resume/token", "hasInputs", true, "jobId", 77,
                    "kind", "approval-request", "resumeId", "token", "resumeUrl",
                    "http://localhost/job/resume/token"));
    }

    @Test
    void testStreamingPathPersistsWhereARequestThatDidNotComeToTheChatWasAsked() throws AGUIException {
        givenStreamingChat();

        when(workflowChatRequestFollower.fetchWaitingRequest(anyString(), eq(77L))).thenReturn(
            Optional.of(Map.of("askedIn", "APPROVAL_TASKS", "askedJobId", 78, "resumeId", "notice-1")));

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("send the report")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 77)));
        bridge.onSuspend();

        verify(subscriber, timeout(2000)).onRunFinalized(any());

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) sessionMessages().getLast();

        ToolResponseMessage.ToolResponse toolResponse = toolResponseMessage.getResponses()
            .getFirst();

        assertThat(JsonMapper.builder()
            .build()
            .readValue(toolResponse.responseData(), Map.class)).isEqualTo(
                Map.of(
                    "askedIn", "APPROVAL_TASKS", "askedJobId", 78, "hasInputs", false, "jobId", 77, "kind",
                    "approval-request", "resumeId", "notice-1"));
    }

    @Test
    void testStreamingPathKeepsTheRequestKindOfTheApprovalRequest() throws AGUIException {
        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("send the form")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 78)));
        bridge.onEvent(
            Map.of(
                "__eventType", "approval_request", "formUrl", "http://localhost/resume/token", "requestKind", "FORM",
                "resumeId", "token"));
        bridge.onSuspend();

        verify(subscriber, timeout(2000)).onRunFinalized(any());

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) sessionMessages().get(2);

        ToolResponseMessage.ToolResponse toolResponse = toolResponseMessage.getResponses()
            .getFirst();

        assertThat(JsonMapper.builder()
            .build()
            .readValue(toolResponse.responseData(), Map.class)).containsEntry("requestKind", "FORM");
    }

    @Test
    void testStreamStartFailureEndsWithARunError() throws AGUIException {
        givenStreamingChat();

        when(executor.stream(any(), any(), any(), any())).thenThrow(new IllegalStateException("broker down"));

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        assertThat(captureRunError()).isEqualTo("broker down");
        verify(subscriber, timeout(2000)).onRunFinalized(any());
    }

    @Test
    void testStopSignalReachesTheStopper() throws AGUIException {
        inFlightAiHubRunRegistry = mock(InFlightAiHubRunRegistry.class);

        Sinks.Empty<Void> stopSink = Sinks.empty();

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 77L)));

        verify(jobFacade, never()).stopJob(anyLong());

        stopSink.tryEmitEmpty();

        verify(jobFacade).stopJob(77L);
    }

    @Test
    void testStopSignalStopsTheSyncJobOfASynchronousTurn() throws AGUIException {
        inFlightAiHubRunRegistry = mock(InFlightAiHubRunRegistry.class);

        Sinks.Empty<Void> stopSink = Sinks.empty();

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        givenSyncChat();

        when(executor.executeSync(any(), any(), any())).thenAnswer(invocation -> {
            LongConsumer jobIdListener = invocation.getArgument(2);

            jobIdListener.accept(77L);

            stopSink.tryEmitEmpty();

            return Map.of("message", "stopped");
        });

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        verify(executor, timeout(2000)).stopSyncJob(77L);
        verify(jobFacade, never()).stopJob(anyLong());
    }

    @Test
    void testStopSignalStopsTheJobUnderTheTurnsTenant() throws AGUIException {
        inFlightAiHubRunRegistry = mock(InFlightAiHubRunRegistry.class);

        Sinks.Empty<Void> stopSink = Sinks.empty();

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        AtomicReference<String> stopJobTenantId = new AtomicReference<>();

        doAnswer(invocation -> {
            stopJobTenantId.set(TenantContext.getCurrentTenantId());

            return null;
        }).when(jobFacade)
            .stopJob(77L);

        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_TENANT_ID, "acme");

        createAgent().runAgent(parametersOf(buildInput("hi"), state), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        TenantContext.resetCurrentTenantId();

        bridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 77L)));
        stopSink.tryEmitEmpty();

        verify(jobFacade).stopJob(77L);
        assertThat(stopJobTenantId.get()).isEqualTo("acme");
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    void testStreamErrorStopsOnlyTheTurnsOwnJob() throws AGUIException {
        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 77L)));
        bridge.onError(new IllegalStateException("workflow failed"));

        verify(jobFacade).stopJob(77L);
        verify(jobFacade, never()).stopJob(longThat(jobId -> jobId != 77L));
        assertThat(captureRunError()).isEqualTo("workflow failed");
    }

    @Test
    void testStreamErrorBeforeAnyJobIdStopsNothing() throws AGUIException {
        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onError(new IllegalStateException("workflow failed"));

        verifyNoInteractions(jobFacade);
    }

    @Test
    void testResumeLinkOfAnotherTenantsChatWithTheSameIdIsNotConsumed() throws AGUIException {
        givenSyncChat();

        when(executor.executeSync(any(), any(), any())).thenReturn(Map.of("message", "fresh run"));

        String otherTenantThreadId = "a1b2c3d4-0000-4000-8000-0000000000ff";

        webhookResumeRegistry.register(otherTenantThreadId, "https://tenant-a.example.com/resume");

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        assertThat(captureAssistantReply()).isEqualTo("fresh run");
        verify(executor).executeSync(any(), any(), any());
        assertThat(webhookResumeRegistry.consume(otherTenantThreadId)).isEqualTo("https://tenant-a.example.com/resume");
    }

    @Test
    void testStopSubscriptionIsDisposedWhenTheTurnFinalizes() throws AGUIException {
        inFlightAiHubRunRegistry = mock(InFlightAiHubRunRegistry.class);

        Sinks.Empty<Void> stopSink = Sinks.empty();

        when(inFlightAiHubRunRegistry.stopRequested(THREAD_ID)).thenReturn(stopSink.asMono());

        givenStreamingChat();

        ArgumentCaptor<SseStreamBridge> bridgeCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        createAgent().runAgent(parametersOf(buildInput("hi")), subscriber);

        verify(executor, timeout(2000)).stream(any(), any(), any(), bridgeCaptor.capture());

        SseStreamBridge bridge = bridgeCaptor.getValue();

        bridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", 77L)));
        bridge.onComplete();

        assertThat(stopSink.currentSubscriberCount()).isZero();

        stopSink.tryEmitEmpty();

        verify(jobFacade, never()).stopJob(anyLong());
    }

    @Test
    void testFinishedTurnReleasesTheThreadInTheRunRegistry() throws AGUIException, InterruptedException {
        givenSyncChat();

        when(executor.executeSync(any(), any(), any())).thenReturn(Map.of("message", "done"));

        InFlightAiHubRunRegistry.InFlightRun run = inFlightAiHubRunRegistry.tryStart(THREAD_ID, RUN_ID)
            .orElseThrow();

        CountDownLatch releasedLatch = new CountDownLatch(1);

        inFlightAiHubRunRegistry.runWhenReleased(THREAD_ID, releasedLatch::countDown);

        AiHubChatStreamer aiHubChatStreamer = new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper());

        aiHubChatStreamer.start(createAgent(), buildAgUiParameters("hi"), run);

        assertThat(releasedLatch.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    private WebhookBridgeAgent createAgent() throws AGUIException {
        return new WebhookBridgeAgent(
            executor, aiHubChatService, webhookResumeRegistry, JsonMapper.builder()
                .build(),
            new AiHubSessionMemory(sessionRepository, null), workflowChatGuard, jobFacade,
            inFlightAiHubRunRegistry, workflowChatRequestFollower);
    }

    private void givenChat(AiHubChat aiHubChat) {
        when(aiHubChatService.findByThreadId(THREAD_ID)).thenReturn(Optional.of(aiHubChat));
    }

    private void givenSyncChat() {
        givenChat(createChat(AiHubChatKind.WORKFLOW_CHAT, "Chat"));

        when(executor.getWebhookTriggerFlags(any(WorkflowExecutionId.class)))
            .thenReturn(new WebhookTriggerFlags(false, true, false, false, false));
    }

    private void givenStreamingChat() {
        givenChat(createChat(AiHubChatKind.WORKFLOW_CHAT, "Chat"));

        when(executor.getWebhookTriggerFlags(any(WorkflowExecutionId.class)))
            .thenReturn(new WebhookTriggerFlags(false, true, false, false, false));
        when(executor.hasStreamingTask(any(WorkflowExecutionId.class))).thenReturn(true);
        when(executor.stream(any(), any(), any(), any())).thenReturn(new CompletableFuture<>());
    }

    private String captureRunError() {
        ArgumentCaptor<RunErrorEvent> errorCaptor = ArgumentCaptor.forClass(RunErrorEvent.class);

        verify(subscriber, timeout(2000)).onRunErrorEvent(errorCaptor.capture());

        RunErrorEvent runErrorEvent = errorCaptor.getValue();

        return runErrorEvent.getError();
    }

    private String captureAssistantReply() {
        ArgumentCaptor<AssistantMessage> assistantCaptor = ArgumentCaptor.forClass(AssistantMessage.class);

        verify(subscriber, timeout(2000)).onNewMessage(assistantCaptor.capture());

        AssistantMessage assistantMessage = assistantCaptor.getValue();

        return assistantMessage.getContent();
    }

    @SuppressWarnings("unchecked")
    private void assertPersistedWorkflowQuestion(String userMessageText) {
        List<Message> messages = sessionMessages();

        assertThat(messages).hasSize(3);
        assertThat(messages.getFirst()
            .getText()).isEqualTo(userMessageText);
        assertThat(messages.get(1)).isInstanceOf(org.springframework.ai.chat.messages.AssistantMessage.class);
        assertThat(messages.get(2)).isInstanceOf(ToolResponseMessage.class);

        org.springframework.ai.chat.messages.AssistantMessage toolCallMessage =
            (org.springframework.ai.chat.messages.AssistantMessage) messages.get(1);
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) messages.get(2);

        assertThat(toolCallMessage.getToolCalls()).hasSize(1);
        assertThat(toolResponseMessage.getResponses()).hasSize(1);

        org.springframework.ai.chat.messages.AssistantMessage.ToolCall toolCall = toolCallMessage.getToolCalls()
            .getFirst();
        ToolResponseMessage.ToolResponse toolResponse = toolResponseMessage.getResponses()
            .getFirst();

        assertThat(toolResponse.id()).isEqualTo(toolCall.id());
        assertThat(toolResponse.name()).isEqualTo(toolCall.name());
        assertThat(toolResponse.responseData()).doesNotContain("resume-token");

        Map<String, Object> response = JsonMapper.builder()
            .build()
            .readValue(toolResponse.responseData(), Map.class);

        assertThat(response).containsEntry("kind", "ask-user-question")
            .containsEntry("answerFormat", "plain")
            .containsEntry("awaitingAnswer", true)
            .containsEntry("questions", workflowQuestionOutputs().get("questions"));
    }

    private static Map<String, Object> workflowQuestionOutputs() {
        return Map.of(
            "questions", List.of(
                Map.of(
                    "multiSelect", false, "options", List.of(Map.of("label", "Blue"), Map.of("label", "Red")),
                    "question", "Which room?")),
            "resumeUrl", "http://localhost/webhooks/resume/resume-token");
    }

    private List<Message> sessionMessages() {
        return sessionRepository.findEvents(THREAD_ID, EventFilter.all())
            .stream()
            .map(SessionEvent::getMessage)
            .toList();
    }

    private static AiHubChat createChat(AiHubChatKind aiHubChatKind, String title) {
        AiHubChat aiHubChat = new AiHubChat(3L);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setKind(aiHubChatKind);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setTitle(title);
        aiHubChat.setWorkspaceId(5L);

        if (aiHubChatKind == AiHubChatKind.WORKFLOW_CHAT) {
            WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
                PlatformType.AUTOMATION, 1L, "uuid-123", "newChatRequest");

            aiHubChat.setWorkflowExecutionId(workflowExecutionId.toString());
        }

        return aiHubChat;
    }

    private static RunAgentInput buildInput(String userMessageText) {
        return buildInput(userMessageText, null);
    }

    private static RunAgentInput buildInput(String userMessageText, String userMessageId) {
        UserMessage userMessage = new UserMessage();

        userMessage.setContent(userMessageText);

        if (userMessageId != null) {
            userMessage.setId(userMessageId);
        }

        return new RunAgentInput(
            THREAD_ID, RUN_ID, new State(), List.of((BaseMessage) userMessage), List.of(), List.of(), null);
    }

    private static AgUiParameters buildAgUiParameters(String userMessageText) {
        AgUiParameters agUiParameters = new AgUiParameters();
        RunAgentInput input = buildInput(userMessageText);

        agUiParameters.setThreadId(THREAD_ID);
        agUiParameters.setRunId(RUN_ID);
        agUiParameters.setState(new State());
        agUiParameters.setMessages(input.messages());

        return agUiParameters;
    }

    private static RunAgentParameters parametersOf(RunAgentInput input) {
        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_TENANT_ID, "acme");

        return parametersOf(input, state);
    }

    private static RunAgentParameters parametersOf(RunAgentInput input, State state) {
        return RunAgentParameters.builder()
            .threadId(input.threadId())
            .state(state)
            .runId(input.runId())
            .messages(input.messages())
            .forwardedProps(input.forwardedProps())
            .build();
    }
}
