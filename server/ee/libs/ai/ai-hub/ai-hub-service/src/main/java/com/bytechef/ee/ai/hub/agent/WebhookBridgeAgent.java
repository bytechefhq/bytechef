/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.AgentSubscriberParams;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.RunStartedEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.AssistantMessage;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.Role;
import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody.ContentType;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.metric.WorkflowChatMetrics;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongConsumer;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import reactor.core.Disposable;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class WebhookBridgeAgent extends LocalAgent {

    private static final Logger log = LoggerFactory.getLogger(WebhookBridgeAgent.class);

    private static final Duration RESUME_REQUEST_TIMEOUT = Duration.ofSeconds(60);

    private static final String CONVERSATION_ID_PREFIX = "workflow-chat:";

    private static final String RESUME_ERROR_EVENT = "error";

    private static final String RESUME_START_EVENT = "start";
    private static final String RESUME_RESULT_EVENT = "result";

    private static final String RESUME_SUSPENDED_EVENT = "suspended";

    private static final String WORKFLOW_QUESTION_TOOL_CALL_ID_PREFIX = "workflow-question-";

    private static final String WORKFLOW_QUESTION_TOOL_NAME = "askWorkflowQuestion";

    private final WebhookWorkflowExecutor webhookWorkflowExecutor;
    private final AiHubChatService aiHubChatService;
    private final WebhookResumeRegistry webhookResumeRegistry;
    private final HttpClient resumeHttpClient;
    private final JsonMapper jsonMapper;
    private final WorkflowChatMetrics workflowChatMetrics;
    private final AiHubSessionMemory aiHubSessionMemory;
    private final WorkflowChatGuard workflowChatGuard;
    @Nullable
    private final JobFacade jobFacade;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public WebhookBridgeAgent(
        WebhookWorkflowExecutor webhookWorkflowExecutor, AiHubChatService aiHubChatService,
        WebhookResumeRegistry webhookResumeRegistry, JsonMapper jsonMapper, WorkflowChatMetrics workflowChatMetrics,
        AiHubSessionMemory aiHubSessionMemory, WorkflowChatGuard workflowChatGuard,
        @Nullable JobFacade jobFacade, InFlightAiHubRunRegistry inFlightAiHubRunRegistry) throws AGUIException {

        super("webhook-bridge-agent", null, null, "(unused, the webhook bridge bypasses the LLM)", List.of());

        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
        this.aiHubChatService = aiHubChatService;
        this.webhookResumeRegistry = webhookResumeRegistry;
        this.jsonMapper = jsonMapper;
        this.workflowChatMetrics = workflowChatMetrics;
        this.aiHubSessionMemory = aiHubSessionMemory;
        this.workflowChatGuard = workflowChatGuard;
        this.jobFacade = jobFacade;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
        this.resumeHttpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    }

    @Override
    protected void run(RunAgentInput input, AgentSubscriber subscriber) {
        State inputState = input.state();

        String tenantId =
            inputState == null ? null : StringUtils.asString(inputState.get(AiHubStateKeys.VERIFIED_TENANT_ID));

        if (tenantId == null || tenantId.isBlank()) {
            log.error(
                "{}: run state carries no '{}'; refusing to run the workflow chat on the ambient tenant", getAgentId(),
                AiHubStateKeys.VERIFIED_TENANT_ID);

            emitError(input, subscriber, "The AI Hub run carries no tenant, so it cannot run.");

            return;
        }

        String previousTenantId = TenantContext.getCurrentTenantId();

        TenantContext.setCurrentTenantId(tenantId);

        try {
            runBridge(input, subscriber);
        } finally {
            TenantContext.setCurrentTenantId(previousTenantId);
        }
    }

    @SuppressWarnings("checkstyle:methodlength")
    private void runBridge(RunAgentInput input, AgentSubscriber subscriber) {
        emitRunStarted(input, subscriber);

        Optional<AiHubChat> chatOptional = aiHubChatService.findByThreadId(input.threadId());

        if (chatOptional.isEmpty()) {
            emitError(input, subscriber, "AiHubChat not found for thread " + input.threadId());

            return;
        }

        AiHubChat aiHubChat = chatOptional.get();

        if (!aiHubChat.getKind()
            .isWebhookBridged()) {

            log.warn(
                "WebhookBridgeAgent invoked for a chat that is not webhook-bridged: {} (kind={}). Misroute.",
                aiHubChat.getId(), aiHubChat.getKind());

            emitError(input, subscriber, "AiHubChat kind mismatch: bridge agent invoked for a non-workflow chat");

            return;
        }

        String workflowExecutionIdString = aiHubChat.getWorkflowExecutionId();

        if (workflowExecutionIdString == null || workflowExecutionIdString.isBlank()) {
            emitError(input, subscriber, "Workflow chat is missing workflowExecutionId");

            return;
        }

        WorkflowExecutionId workflowExecutionId;

        try {
            workflowExecutionId = WorkflowExecutionId.parse(workflowExecutionIdString);
        } catch (RuntimeException exception) {
            emitError(
                input, subscriber,
                "Failed to parse workflow execution id: " + workflowExecutionIdString + ": " + exception.getMessage());

            return;
        }

        String userMessage = lastUserMessage(input.messages());
        String userMessageId = lastUserMessageId(input.messages());

        if (userMessage == null) {
            emitError(input, subscriber, "No user message found in agent input");

            return;
        }

        if (!tryAdmitOrEmitError(input, aiHubChat, subscriber)) {
            return;
        }

        String messageId = UUID.randomUUID()
            .toString();

        String tenantId = TenantContext.getCurrentTenantId();

        WorkflowChatTurnStopper streamedJobStopper = new WorkflowChatTurnStopper(
            aiHubChat.getId(), tenantId, streamedJobStopAction());

        WebhookResumeRegistry.PendingResume pendingResume =
            webhookResumeRegistry.consumePending(aiHubChat.getThreadId());

        if (pendingResume != null) {
            recordTurn("resume", aiHubChat);

            handleResume(
                input, pendingResume, userMessage, userMessageId, aiHubChat, subscriber, messageId, streamedJobStopper);

            return;
        }

        WebhookTriggerFlags webhookTriggerFlags = lookupTriggerFlagsOrEmitError(
            input, workflowExecutionId, workflowExecutionIdString, aiHubChat, subscriber);

        if (webhookTriggerFlags == null) {
            return;
        }

        WebhookRequest webhookRequest = buildWebhookRequest(userMessage, aiHubChat);

        boolean streamingPath = hasStreamingTask(workflowExecutionId) || !webhookTriggerFlags.workflowSyncExecution();

        recordTurn(streamingPath ? "streaming" : "sync", aiHubChat);

        WorkflowChatTurnStopper workflowChatTurnStopper = streamingPath
            ? streamedJobStopper
            : new WorkflowChatTurnStopper(aiHubChat.getId(), tenantId, webhookWorkflowExecutor::stopSyncJob);

        String threadId = aiHubChat.getThreadId();
        AgUiStreamBridge[] bridgeReference = new AgUiStreamBridge[1];

        Disposable stopSubscription = subscribeToStop(input.threadId(), workflowChatTurnStopper);

        Runnable onFinalize = () -> {
            try {
                stopSubscription.dispose();

                AgUiStreamBridge currentBridge = bridgeReference[0];

                if (currentBridge != null && streamingPath) {
                    persistTurnToChatMemory(
                        threadId, userMessage, userMessageId, currentBridge.getAccumulatedAssistantText(),
                        currentBridge.getAskedQuestion());
                }
            } finally {
                finalizeRun(input, subscriber);
            }
        };

        AgUiStreamBridge agUiStreamBridge = new AgUiStreamBridge(
            subscriber, messageId, input.threadId(), input.runId(), webhookResumeRegistry,
            workflowChatTurnStopper::onJobId,
            workflowChatTurnStopper::onStopRequested, onFinalize);

        bridgeReference[0] = agUiStreamBridge;

        if (!streamingPath) {
            executeSync(
                workflowExecutionId, webhookRequest, agUiStreamBridge, subscriber, messageId, aiHubChat, userMessage,
                userMessageId,
                workflowChatTurnStopper);

            return;
        }

        try {
            webhookWorkflowExecutor.stream(workflowExecutionId, webhookRequest, agUiStreamBridge);
        } catch (RuntimeException exception) {
            agUiStreamBridge.onError(exception);
        }
    }

    private @Nullable LongConsumer streamedJobStopAction() {
        JobFacade currentJobFacade = jobFacade;

        if (currentJobFacade == null) {
            return null;
        }

        return currentJobFacade::stopJob;
    }

    private boolean hasStreamingTask(WorkflowExecutionId workflowExecutionId) {
        try {
            return webhookWorkflowExecutor.hasStreamingTask(workflowExecutionId);
        } catch (RuntimeException exception) {
            if (log.isDebugEnabled()) {
                log.debug(
                    "hasStreamingTask lookup failed for {}; falling back to trigger flag", workflowExecutionId,
                    exception);
            }

            return false;
        }
    }

    private void recordTurn(String outcome, AiHubChat aiHubChat) {
        workflowChatMetrics.recordTurn(outcome);

        Long workspaceId = aiHubChat.getWorkspaceId();

        if (workspaceId != null) {
            workflowChatMetrics.recordTurnByWorkspace(outcome, workspaceId);
        }
    }

    private Disposable subscribeToStop(String threadId, WorkflowChatTurnStopper workflowChatTurnStopper) {
        Mono<Void> stopRequested = inFlightAiHubRunRegistry.stopRequested(threadId);

        return stopRequested.subscribe(
            null, throwable -> log.warn("Stop signal of workflow chat thread {} failed", threadId, throwable),
            workflowChatTurnStopper::onStopRequested);
    }

    private void executeSync(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, AgUiStreamBridge agUiStreamBridge,
        AgentSubscriber subscriber, String messageId, AiHubChat aiHubChat, String userMessageText,
        @Nullable String userMessageId, WorkflowChatTurnStopper workflowChatTurnStopper) {

        try {
            if (webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)) {
                if (log.isDebugEnabled()) {
                    log.debug("Workflow chat disabled mid-turn for chat {}", aiHubChat.getId());
                }

                agUiStreamBridge.onError(new IllegalStateException(disabledChatErrorMessage(aiHubChat)));

                return;
            }

            Object outputs = webhookWorkflowExecutor.executeSync(
                workflowExecutionId, webhookRequest, workflowChatTurnStopper::onJobId);

            handleSyncOutputs(outputs, agUiStreamBridge, subscriber, messageId, aiHubChat, userMessageText,
                userMessageId);
        } catch (RuntimeException exception) {
            agUiStreamBridge.onError(exception);
        }
    }

    private static String disabledChatErrorMessage(AiHubChat aiHubChat) {
        String title = aiHubChat.getTitle();

        if (title != null && !title.isBlank()) {
            return "This workflow chat (\"" + title + "\") is currently disabled. Re-enable the workflow's "
                + "deployment to resume the chat.";
        }

        return "This workflow chat is currently disabled. Re-enable the workflow's deployment to resume the chat.";
    }

    private static String deletedWorkflowErrorMessage(AiHubChat aiHubChat) {
        String title = aiHubChat.getTitle();

        if (title != null && !title.isBlank()) {
            return "This workflow chat (\"" + title + "\") can no longer be reached: the underlying workflow "
                + "has been deleted or its deployment removed. Archive this chat, or restore the workflow to resume.";
        }

        return "This workflow chat can no longer be reached: the underlying workflow has been deleted or its "
            + "deployment removed. Archive this chat, or restore the workflow to resume.";
    }

    private void handleResume(
        RunAgentInput input, WebhookResumeRegistry.PendingResume pendingResume, String userMessage,
        @Nullable String userMessageId, AiHubChat aiHubChat, AgentSubscriber subscriber, String messageId,
        WorkflowChatTurnStopper workflowChatTurnStopper) {

        String resumeUrl = pendingResume.resumeUrl();
        Long resumedJobId = pendingResume.jobId();

        Disposable stopSubscription = subscribeToStop(input.threadId(), workflowChatTurnStopper);

        AgUiStreamBridge agUiStreamBridge = new AgUiStreamBridge(
            subscriber, messageId, input.threadId(), input.runId(), webhookResumeRegistry,
            workflowChatTurnStopper::onJobId,
            workflowChatTurnStopper::onStopRequested, () -> {
                try {
                    stopSubscription.dispose();
                } finally {
                    finalizeRun(input, subscriber);
                }
            });

        if (resumedJobId != null) {
            agUiStreamBridge.resumeJob(resumedJobId);

            workflowChatTurnStopper.onJobId(resumedJobId);
        }

        try {
            String requestBody = jsonMapper.writeValueAsString(
                Map.of(
                    "message", userMessage,
                    "chatId", aiHubChat.getThreadId(),
                    "conversationId", conversationId(aiHubChat),
                    "attachments", List.of()));

            HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(resumeUrl))
                .timeout(RESUME_REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream, application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                .build();

            HttpResponse<Stream<String>> response = resumeHttpClient.send(
                httpRequest, HttpResponse.BodyHandlers.ofLines());

            int statusCode = response.statusCode();

            if (statusCode < 200 || statusCode >= 300) {
                workflowChatMetrics.recordResume("http_error");

                String errorBody = collectBodyLines(response.body());

                agUiStreamBridge.onError(
                    new IllegalStateException("Workflow resume failed with HTTP " + statusCode + ": " + errorBody));

                return;
            }

            workflowChatMetrics.recordResume("success");

            Optional<String> contentTypeOptional = response.headers()
                .firstValue("Content-Type");

            String contentType = contentTypeOptional.orElse("");

            if (contentType.startsWith("text/event-stream")) {
                if (!streamResumeBody(response.body(), agUiStreamBridge)) {
                    return;
                }

                persistTurnToChatMemory(
                    aiHubChat.getThreadId(), userMessage, userMessageId, agUiStreamBridge.getAccumulatedAssistantText(),
                    agUiStreamBridge.getAskedQuestion());

                agUiStreamBridge.onComplete();

                return;
            }

            String body = collectBodyLines(response.body());

            handleSyncOutputs(
                parseResponseBody(body), agUiStreamBridge, subscriber, messageId, aiHubChat, userMessage,
                userMessageId);
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            workflowChatMetrics.recordResume("transport_error");

            agUiStreamBridge.onError(interruptedException);
        } catch (RuntimeException | IOException exception) {
            log.warn("Workflow resume to {} failed for chat {}", resumeUrl, aiHubChat.getId(), exception);

            workflowChatMetrics.recordResume("transport_error");

            agUiStreamBridge.onError(exception);
        }
    }

    private static String collectBodyLines(Stream<String> lines) {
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

    private boolean streamResumeBody(Stream<String> lines, AgUiStreamBridge agUiStreamBridge) {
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

    private @Nullable Object parseResponseBody(@Nullable String body) {
        if (body == null || body.isBlank()) {
            return null;
        }

        try {
            return jsonMapper.readValue(body, Map.class);
        } catch (RuntimeException exception) {
            if (log.isDebugEnabled()) {
                log.debug("Workflow resume response was not parseable JSON; surfacing raw body", exception);
            }

            return body;
        }
    }

    private void handleSyncOutputs(
        @Nullable Object outputs, AgUiStreamBridge agUiStreamBridge, AgentSubscriber subscriber, String messageId,
        AiHubChat aiHubChat, String userMessageText, @Nullable String userMessageId) {

        if (outputs instanceof Map<?, ?> outputMap
            && (outputMap.containsKey("ask_user_question") || outputMap.containsKey("questions"))) {

            agUiStreamBridge.onEvent(outputMap);

            persistTurnToChatMemory(
                aiHubChat.getThreadId(), userMessageText, userMessageId, null, agUiStreamBridge.getAskedQuestion());

            agUiStreamBridge.onComplete();

            return;
        }

        String message = extractMessage(outputs);

        if (agUiStreamBridge.hasStarted()) {
            persistTurnToChatMemory(
                aiHubChat.getThreadId(), userMessageText, userMessageId, message, agUiStreamBridge.getAskedQuestion());

            agUiStreamBridge.onComplete();

            return;
        }

        if (message == null || message.isBlank()) {
            logMissingReply(outputs, aiHubChat);

            message = "This workflow finished but produced no chat reply. If you wired "
                + "`Chat → Response to Chat Request` with `message: ${<aiTask>}`, change it to "
                + "`${<aiTask>.text}` (or the matching scalar field on the AI task's output) so the chat "
                + "trigger receives a string instead of the full task object.";
        }

        agUiStreamBridge.onEvent(message);

        AssistantMessage assistantMessage = new AssistantMessage();

        assistantMessage.setId(messageId);
        assistantMessage.setContent(message);

        subscriber.onNewMessage(assistantMessage);

        persistTurnToChatMemory(
            aiHubChat.getThreadId(), userMessageText, userMessageId, message, agUiStreamBridge.getAskedQuestion());

        agUiStreamBridge.onComplete();
    }

    private void logMissingReply(@Nullable Object outputs, AiHubChat aiHubChat) {
        if (outputs == null) {
            log.warn(
                "Workflow chat {} produced null outputs and no streamed text. Workflow likely has no terminal task; "
                    + "add a streaming AI agent task or a `chat/responseToRequest` step.",
                aiHubChat.getId());

            return;
        }

        Object rawEnvelope = null;

        if (outputs instanceof Map<?, ?> outputMap) {
            rawEnvelope = outputMap.get(MetadataConstants.WEBHOOK_RESPONSE);
        }

        String envelopePreview;

        try {
            envelopePreview = rawEnvelope == null ? "(null)" : jsonMapper.writeValueAsString(rawEnvelope);
        } catch (RuntimeException jsonException) {
            envelopePreview = String.valueOf(rawEnvelope);
        }

        if (envelopePreview.length() > 2000) {
            envelopePreview = envelopePreview.substring(0, 2000) + "...(truncated)";
        }

        Class<?> outputsClass = outputs.getClass();

        log.warn(
            "Workflow chat {} produced no extractable chat reply and no streamed text. outputsType={} "
                + "topLevelKeys={} envelopeType={} envelopePreview={}. If the workflow uses chat/responseToRequest "
                + "with `message: ${{<aiTask>}}`, change it to `${{<aiTask>.text}}` or the matching scalar field on "
                + "the AI task's output schema.",
            aiHubChat.getId(), outputsClass.getSimpleName(),
            outputs instanceof Map<?, ?> outputMap ? outputMap.keySet() : "(not a Map)",
            rawEnvelope == null ? "(null)" : rawEnvelope.getClass()
                .getName(),
            envelopePreview);
    }

    private void persistTurnToChatMemory(
        String threadId, String userMessageText, @Nullable String userMessageId,
        @Nullable String assistantMessageText, @Nullable Map<?, ?> askedQuestion) {

        try {
            SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

            if (Optional.ofNullable(sessionRepository.findById(threadId))
                .isEmpty()) {

                sessionRepository.save(
                    Session.builder()
                        .id(threadId)
                        .userId(AiHubSessionMemory.SESSION_USER_ID)
                        .createdAt(Instant.now())
                        .build());
            }

            SessionEvent.Builder userEventBuilder = SessionEvent.builder()
                .sessionId(threadId)
                .message(new UserMessage(userMessageText));

            if (isUnusedClientMessageId(sessionRepository, threadId, userMessageId)) {
                userEventBuilder.id(userMessageId);
            }

            sessionRepository.appendEvent(userEventBuilder.build());

            if (assistantMessageText != null && !assistantMessageText.isBlank()) {
                sessionRepository.appendEvent(
                    SessionEvent.builder()
                        .sessionId(threadId)
                        .message(new org.springframework.ai.chat.messages.AssistantMessage(assistantMessageText))
                        .build());
            }

            Map<String, Object> questionResult = toQuestionResult(askedQuestion);

            if (questionResult != null) {
                appendQuestionEvents(sessionRepository, threadId, questionResult);
            }
        } catch (RuntimeException exception) {
            log.warn("Failed to persist workflow-chat turn to session memory for threadId {}", threadId, exception);
        }
    }

    private void appendQuestionEvents(
        SessionRepository sessionRepository, String threadId, Map<String, Object> questionResult) {

        String toolCallId = WORKFLOW_QUESTION_TOOL_CALL_ID_PREFIX + UUID.randomUUID();

        sessionRepository.appendEvent(
            SessionEvent.builder()
                .sessionId(threadId)
                .message(org.springframework.ai.chat.messages.AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(
                        new org.springframework.ai.chat.messages.AssistantMessage.ToolCall(
                            toolCallId, "function", WORKFLOW_QUESTION_TOOL_NAME, "{}")))
                    .build())
                .build());

        sessionRepository.appendEvent(
            SessionEvent.builder()
                .sessionId(threadId)
                .message(ToolResponseMessage.builder()
                    .responses(List.of(
                        new ToolResponseMessage.ToolResponse(
                            toolCallId, WORKFLOW_QUESTION_TOOL_NAME, jsonMapper.writeValueAsString(questionResult))))
                    .build())
                .build());
    }

    private static @Nullable Map<String, Object> toQuestionResult(@Nullable Map<?, ?> askedQuestion) {
        if (askedQuestion == null || !(askedQuestion.get("questions") instanceof List<?> questions)) {
            return null;
        }

        Map<String, Object> questionResult = new HashMap<>();

        questionResult.put("answerFormat", "plain");
        questionResult.put(
            "awaitingAnswer", askedQuestion.get("resumeUrl") instanceof String resumeUrl && !resumeUrl.isBlank());
        questionResult.put("kind", "ask-user-question");
        questionResult.put("questions", questions);

        return questionResult;
    }

    private @Nullable String extractMessage(@Nullable Object outputs) {
        if (outputs instanceof Map<?, ?> outputMap) {
            String fromEnvelope = extractFromEnvelope(outputMap.get(MetadataConstants.WEBHOOK_RESPONSE));

            if (fromEnvelope != null) {
                return fromEnvelope;
            }

            String coerced = coerceToText(outputMap.get("message"));

            if (coerced != null) {
                return coerced;
            }
        }

        if (outputs instanceof String stringOutput) {
            return stringOutput;
        }

        return null;
    }

    private @Nullable String extractFromEnvelope(@Nullable Object webhookResponseValue) {
        if (webhookResponseValue instanceof String envelopeString) {
            return envelopeString.isBlank() ? null : envelopeString;
        }

        if (webhookResponseValue instanceof Map<?, ?> webhookResponseMap) {
            Object body = webhookResponseMap.get("body");

            if (body instanceof Map<?, ?> bodyMap) {
                String coerced = coerceToText(bodyMap.get("message"));

                if (coerced != null) {
                    return coerced;
                }
            }

            if (body instanceof String bodyString) {
                return bodyString;
            }

            String envelopeCoerced = coerceToText(webhookResponseMap.get("message"));

            if (envelopeCoerced != null) {
                return envelopeCoerced;
            }

            if (webhookResponseMap.size() == 1) {
                Object onlyValue = webhookResponseMap.values()
                    .iterator()
                    .next();

                if (onlyValue instanceof String onlyString && !onlyString.isBlank()) {
                    return onlyString;
                }
            }

            return null;
        }

        if (webhookResponseValue != null) {
            return extractFromTypedWebhookResponse(webhookResponseValue);
        }

        return null;
    }

    private @Nullable String extractFromTypedWebhookResponse(Object webhookResponseValue) {
        try {
            String json = jsonMapper.writeValueAsString(webhookResponseValue);
            Object reparsed = jsonMapper.readValue(json, Object.class);

            if (reparsed instanceof Map<?, ?> reparsedMap) {
                return extractFromEnvelope(reparsedMap);
            }

            if (reparsed instanceof String reparsedString && !reparsedString.isBlank()) {
                return reparsedString;
            }
        } catch (RuntimeException jsonException) {
            if (log.isDebugEnabled()) {
                Class<?> valueClass = webhookResponseValue.getClass();

                log.debug(
                    "Could not re-parse __webhookResponse value of type {} for chat reply extraction",
                    valueClass.getName(), jsonException);
            }
        }

        return null;
    }

    private static @Nullable String coerceToText(@Nullable Object value) {
        if (value instanceof String stringValue) {
            return stringValue;
        }

        if (value instanceof Map<?, ?> mapValue) {
            for (String key : List.of("content", "text", "message", "response", "answer")) {
                if (mapValue.get(key) instanceof String candidateString && !candidateString.isBlank()) {
                    return candidateString;
                }
            }
        }

        return null;
    }

    private static WebhookRequest buildWebhookRequest(String userMessage, AiHubChat aiHubChat) {
        String threadId = aiHubChat.getThreadId();
        String conversationId = conversationId(aiHubChat);

        Map<String, Object> bodyContent = new HashMap<>();

        bodyContent.put("message", userMessage);
        bodyContent.put("chatId", threadId);
        bodyContent.put("conversationId", conversationId);
        bodyContent.put("attachments", List.of());

        Map<String, List<String>> parameters = new HashMap<>();

        parameters.put("message", List.of(userMessage));
        parameters.put("chatId", List.of(threadId));
        parameters.put("conversationId", List.of(conversationId));

        return new WebhookRequest(
            Map.of(), parameters,
            new WebhookRequest.WebhookBodyImpl(bodyContent, ContentType.JSON, "application/json", null),
            WebhookMethod.POST);
    }

    private static String conversationId(AiHubChat aiHubChat) {
        return CONVERSATION_ID_PREFIX + aiHubChat.getThreadId();
    }

    private static boolean isUnusedClientMessageId(
        SessionRepository sessionRepository, String threadId, @Nullable String userMessageId) {

        if (userMessageId == null || !isUuid(userMessageId)) {
            return false;
        }

        return sessionRepository.findEvents(threadId, EventFilter.all())
            .stream()
            .noneMatch(sessionEvent -> userMessageId.equals(sessionEvent.getId()));
    }

    private static boolean isUuid(String value) {
        try {
            return UUID.fromString(value)
                .toString()
                .equals(value);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static @Nullable String lastUserMessageId(@Nullable List<BaseMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return null;
        }

        for (int index = messages.size() - 1; index >= 0; index--) {
            BaseMessage message = messages.get(index);

            if (message != null && Role.user.equals(message.getRole())) {
                return message.getId();
            }
        }

        return null;
    }

    private static @Nullable String lastUserMessage(@Nullable List<BaseMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return null;
        }

        for (int index = messages.size() - 1; index >= 0; index--) {
            BaseMessage message = messages.get(index);

            if (message != null && Role.user.equals(message.getRole())) {
                return message.getContent();
            }
        }

        return null;
    }

    private @Nullable WebhookTriggerFlags lookupTriggerFlagsOrEmitError(
        RunAgentInput input, WorkflowExecutionId workflowExecutionId, String workflowExecutionIdString,
        AiHubChat aiHubChat, AgentSubscriber subscriber) {

        try {
            if (webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)) {
                workflowChatMetrics.recordUnreachable("disabled");

                emitError(input, subscriber, disabledChatErrorMessage(aiHubChat));

                return null;
            }

            return webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId);
        } catch (RuntimeException exception) {
            log.warn(
                "Workflow chat trigger lookup failed for chat {} (workflowExecutionId={})", aiHubChat.getId(),
                workflowExecutionIdString, exception);

            workflowChatMetrics.recordUnreachable("deleted");

            emitError(input, subscriber, deletedWorkflowErrorMessage(aiHubChat));

            return null;
        }
    }

    private boolean tryAdmitOrEmitError(RunAgentInput input, AiHubChat aiHubChat, AgentSubscriber subscriber) {
        WorkflowChatGuard.AdmissionResult admission = workflowChatGuard.tryAdmit(aiHubChat.getThreadId());

        if (admission instanceof WorkflowChatGuard.AdmissionResult.Admit) {
            return true;
        }

        recordTurn("rate_limited", aiHubChat);

        String message = admission.userFacingMessage();

        emitError(input, subscriber, message != null ? message : "Workflow chat turn rejected");

        return false;
    }

    private static void emitRunStarted(RunAgentInput input, AgentSubscriber subscriber) {
        RunStartedEvent event = new RunStartedEvent();

        event.setThreadId(input.threadId());
        event.setRunId(input.runId());

        subscriber.onEvent(event);
        subscriber.onRunStartedEvent(event);
    }

    private void emitError(RunAgentInput input, AgentSubscriber subscriber, String message) {
        RunErrorEvent event = new RunErrorEvent();

        event.setError(message);

        subscriber.onEvent(event);
        subscriber.onRunErrorEvent(event);

        finalizeRun(input, subscriber);
    }

    private void finalizeRun(RunAgentInput input, AgentSubscriber subscriber) {
        try {
            subscriber.onRunFinalized(new AgentSubscriberParams(input.messages(), state, this, input));
        } catch (RuntimeException exception) {
            log.warn(
                "subscriber.onRunFinalized threw for thread {} (run {}); the stream may stay open", input.threadId(),
                input.runId(), exception);
        }
    }
}
