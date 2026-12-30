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
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final String APPROVAL_CLOSED_MESSAGE =
        "This approval has expired or was already resolved, and can no longer be submitted.";

    private static final String ANSWER_CLOSED_MESSAGE = "This question has expired or was already answered.";

    private static final String ANSWER_NOT_SENT_MESSAGE = "Could not send your answer to the workflow.";

    private static final String ANSWER_TOO_EARLY_MESSAGE =
        "The workflow is not ready for an answer yet. Please try again.";

    private static final String APPROVAL_NOT_SUBMITTED_MESSAGE =
        "Failed to submit your decision. Please try again.";

    private static final String CONVERSATION_ID_PREFIX = "workflow-chat:";

    private final WebhookWorkflowExecutor webhookWorkflowExecutor;
    private final AiHubChatService aiHubChatService;
    private final WebhookResumeRegistry webhookResumeRegistry;
    private final JsonMapper jsonMapper;
    private final WorkflowChatGuard workflowChatGuard;
    @Nullable
    private final JobFacade jobFacade;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private final WorkflowChatHistory workflowChatHistory;
    private final WorkflowChatRequestFollower workflowChatRequestFollower;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public WebhookBridgeAgent(
        WebhookWorkflowExecutor webhookWorkflowExecutor, AiHubChatService aiHubChatService,
        WebhookResumeRegistry webhookResumeRegistry, JsonMapper jsonMapper,
        AiHubSessionMemory aiHubSessionMemory, WorkflowChatGuard workflowChatGuard,
        @Nullable JobFacade jobFacade, InFlightAiHubRunRegistry inFlightAiHubRunRegistry,
        WorkflowChatRequestFollower workflowChatRequestFollower) throws AGUIException {

        super("webhook-bridge-agent", null, null, "(unused, the webhook bridge bypasses the LLM)", List.of());

        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
        this.aiHubChatService = aiHubChatService;
        this.webhookResumeRegistry = webhookResumeRegistry;
        this.jsonMapper = jsonMapper;
        this.workflowChatGuard = workflowChatGuard;
        this.jobFacade = jobFacade;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
        this.workflowChatHistory = new WorkflowChatHistory(aiHubSessionMemory, jsonMapper);
        this.workflowChatRequestFollower = workflowChatRequestFollower;
    }

    public LocalAgent decideApproval(
        AiHubChat aiHubChat, String resumeId, @Nullable Boolean approved, Map<String, ?> formData,
        @Nullable Responder responder) {

        String threadId = aiHubChat.getThreadId();

        WorkflowChatHistory.ApprovalRequest approvalRequest = workflowChatHistory.fetchApprovalRequest(
            threadId, resumeId)
            .orElseThrow(
                () -> new NotFoundException(
                    "This chat holds no such approval", AiHubChatErrorType.WORKFLOW_APPROVAL_NOT_FOUND));

        if (approvalRequest.decided()) {
            throw new ConflictException(
                approved == null ? ANSWER_CLOSED_MESSAGE : APPROVAL_CLOSED_MESSAGE,
                AiHubChatErrorType.WORKFLOW_APPROVAL_REFUSED);
        }

        Map<String, Object> data = new HashMap<>(formData);

        if (approved != null) {
            data.put("approved", approved);
        }

        DeferredStreamBridge deferredStreamBridge = new DeferredStreamBridge();

        JobResumeOutcome outcome;

        try {
            outcome = webhookWorkflowExecutor.resumeStreaming(
                resumeIdOf(approvalRequest.resumeUrl()), data, responder, deferredStreamBridge);
        } catch (ApprovalInputException approvalInputException) {
            if (log.isDebugEnabled()) {
                log.debug("The approval decision has invalid form inputs: {}", approvalInputException.getMessage());
            }

            throw new ConflictException(
                approvalInputException.getMessage(), AiHubChatErrorType.WORKFLOW_APPROVAL_REFUSED);
        } catch (RuntimeException exception) {
            throw decisionNotSubmitted(
                approved == null ? ANSWER_NOT_SENT_MESSAGE : APPROVAL_NOT_SUBMITTED_MESSAGE, exception);
        }

        if (outcome != JobResumeOutcome.OK) {
            throw new ConflictException(
                approved == null ? toAnswerRefusalMessage(outcome) : toRefusalMessage(outcome),
                AiHubChatErrorType.WORKFLOW_APPROVAL_REFUSED);
        }

        workflowChatHistory.persistApprovalDecision(threadId, resumeId, approved);

        try {
            return new ApprovalContinuationAgent(
                aiHubChat, approvalRequest.jobId(), deferredStreamBridge, TenantContext.getCurrentTenantId());
        } catch (AGUIException exception) {
            throw new IllegalStateException("Could not stream the rest of the workflow run", exception);
        }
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

        boolean streamingPath = hasStreamingOrSuspendingTask(workflowExecutionId) ||
            !webhookTriggerFlags.workflowSyncExecution();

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
                    workflowChatHistory.persistTurn(
                        threadId, userMessage, userMessageId, currentBridge.getAccumulatedAssistantText(),
                        currentBridge);
                }
            } finally {
                finalizeRun(input, subscriber);
            }
        };

        AgUiStreamBridge agUiStreamBridge = new AgUiStreamBridge(
            subscriber, messageId, input.threadId(), input.runId(), webhookResumeRegistry,
            workflowChatTurnStopper::onJobId,
            workflowChatTurnStopper::onStopRequested, onFinalize, createWaitingRequestLookup(threadId));

        bridgeReference[0] = agUiStreamBridge;

        if (!streamingPath) {
            executeSync(
                workflowExecutionId, webhookRequest, agUiStreamBridge, subscriber, messageId, aiHubChat, userMessage,
                userMessageId,
                workflowChatTurnStopper);

            return;
        }

        try {
            webhookWorkflowExecutor.stream(
                workflowExecutionId, webhookRequest, toRunMetadata(input.state()), agUiStreamBridge);
        } catch (RuntimeException exception) {
            agUiStreamBridge.onError(exception);
        }
    }

    private static Map<String, ?> toRunMetadata(State state) {
        String login = StringUtils.asString(state.get(AiHubStateKeys.AUTHENTICATED_LOGIN));

        return login == null ? Map.of() : Map.of(MetadataConstants.STARTED_BY, login);
    }

    /**
     * Returns the resume id of a {@code /job/resume/{id}} URL, the last segment of its path.
     */
    static String resumeIdOf(String resumeUrl) {
        String path = resumeUrl;

        int queryIndex = indexOfQueryOrFragment(path);

        if (queryIndex >= 0) {
            path = path.substring(0, queryIndex);
        }

        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }

        String resumeId = path.substring(path.lastIndexOf('/') + 1);

        if (resumeId.isBlank()) {
            throw new IllegalArgumentException("The resume URL carries no resume id");
        }

        return resumeId;
    }

    private static int indexOfQueryOrFragment(String url) {
        int queryIndex = url.indexOf('?');
        int fragmentIndex = url.indexOf('#');

        if (queryIndex < 0) {
            return fragmentIndex;
        }

        if (fragmentIndex < 0) {
            return queryIndex;
        }

        return Math.min(queryIndex, fragmentIndex);
    }

    private @Nullable LongConsumer streamedJobStopAction() {
        JobFacade currentJobFacade = jobFacade;

        if (currentJobFacade == null) {
            return null;
        }

        return currentJobFacade::stopJob;
    }

    private boolean hasStreamingOrSuspendingTask(WorkflowExecutionId workflowExecutionId) {
        try {
            return webhookWorkflowExecutor.hasStreamingTask(workflowExecutionId) ||
                webhookWorkflowExecutor.hasSuspendingTask(workflowExecutionId);
        } catch (RuntimeException exception) {
            if (log.isDebugEnabled()) {
                log.debug(
                    "Streaming or suspending task lookup failed for {}; falling back to trigger flag",
                    workflowExecutionId, exception);
            }

            return false;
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

    private LongFunction<Optional<Map<String, Object>>> createWaitingRequestLookup(String threadId) {
        String tenantId = TenantContext.getCurrentTenantId();

        return jobId -> TenantContext.callWithTenantId(
            tenantId, () -> workflowChatRequestFollower.fetchWaitingRequest(threadId, jobId));
    }

    private void handleResume(
        RunAgentInput input, WebhookResumeRegistry.PendingResume pendingResume, String userMessage,
        @Nullable String userMessageId, AiHubChat aiHubChat, AgentSubscriber subscriber, String messageId,
        WorkflowChatTurnStopper workflowChatTurnStopper) {

        Long resumedJobId = pendingResume.jobId();
        String threadId = aiHubChat.getThreadId();

        Disposable stopSubscription = subscribeToStop(input.threadId(), workflowChatTurnStopper);

        AtomicBoolean failed = new AtomicBoolean();
        AgUiStreamBridge[] bridgeReference = new AgUiStreamBridge[1];

        AgUiStreamBridge agUiStreamBridge = new AgUiStreamBridge(
            subscriber, messageId, input.threadId(), input.runId(), webhookResumeRegistry,
            workflowChatTurnStopper::onJobId,
            () -> {
                failed.set(true);

                workflowChatTurnStopper.onStopRequested();
            },
            () -> {
                try {
                    stopSubscription.dispose();

                    AgUiStreamBridge currentBridge = bridgeReference[0];

                    if (currentBridge != null && !failed.get()) {
                        workflowChatHistory.persistTurn(
                            threadId, userMessage, userMessageId, currentBridge.getAccumulatedAssistantText(),
                            currentBridge);
                    }
                } finally {
                    finalizeRun(input, subscriber);
                }
            },
            createWaitingRequestLookup(aiHubChat.getThreadId()));

        bridgeReference[0] = agUiStreamBridge;

        if (resumedJobId != null) {
            agUiStreamBridge.resumeJob(resumedJobId);

            workflowChatTurnStopper.onJobId(resumedJobId);
        }

        Map<String, Object> data = new HashMap<>();

        data.put("message", userMessage);
        data.put("chatId", threadId);
        data.put("conversationId", conversationId(aiHubChat));
        data.put("attachments", List.of());

        try {
            JobResumeOutcome outcome = webhookWorkflowExecutor.resumeStreaming(
                resumeIdOf(pendingResume.resumeUrl()), data, agUiStreamBridge);

            if (outcome != JobResumeOutcome.OK) {
                agUiStreamBridge.onError(new IllegalStateException(toAnswerRefusalMessage(outcome)));
            }
        } catch (RuntimeException exception) {
            log.warn("Workflow resume failed for chat {}", aiHubChat.getId(), exception);

            agUiStreamBridge.onError(exception);
        }
    }

    private static ConfigurationException decisionNotSubmitted(String message, Exception exception) {
        log.warn("Could not submit the approval decision of a workflow chat", exception);

        return new ConfigurationException(
            message, exception, AiHubChatErrorType.WORKFLOW_APPROVAL_NOT_SUBMITTED);
    }

    private static String toAnswerRefusalMessage(JobResumeOutcome outcome) {
        return switch (outcome) {
            case GONE, INVALID_ID -> ANSWER_CLOSED_MESSAGE;
            case NOT_ALLOWED -> JobResumeFacade.NOT_ALLOWED_TEXT;
            case NOT_YET_SUSPENDED -> ANSWER_TOO_EARLY_MESSAGE;
            default -> ANSWER_NOT_SENT_MESSAGE;
        };
    }

    private static String toRefusalMessage(JobResumeOutcome outcome) {
        return switch (outcome) {
            case GONE -> APPROVAL_CLOSED_MESSAGE;
            case NOT_ALLOWED -> JobResumeFacade.NOT_ALLOWED_TEXT;
            case REVIEWER_REQUIRED -> WebhookWorkflowExecutor.REVIEWER_REQUIRED_MESSAGE;
            default -> APPROVAL_NOT_SUBMITTED_MESSAGE;
        };
    }

    private void handleSyncOutputs(
        @Nullable Object outputs, AgUiStreamBridge agUiStreamBridge, AgentSubscriber subscriber, String messageId,
        AiHubChat aiHubChat, String userMessageText, @Nullable String userMessageId) {

        if (outputs instanceof Map<?, ?> outputMap
            && (outputMap.containsKey("ask_user_question") || outputMap.containsKey("questions"))) {

            agUiStreamBridge.onEvent(outputMap);

            workflowChatHistory.persistTurn(
                aiHubChat.getThreadId(), userMessageText, userMessageId, null, agUiStreamBridge);

            agUiStreamBridge.onComplete();

            return;
        }

        String message = extractMessage(outputs);

        if (agUiStreamBridge.hasStarted()) {
            workflowChatHistory.persistTurn(
                aiHubChat.getThreadId(), userMessageText, userMessageId, message, agUiStreamBridge);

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

        workflowChatHistory.persistTurn(
            aiHubChat.getThreadId(), userMessageText, userMessageId, message, agUiStreamBridge);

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
                emitError(input, subscriber, disabledChatErrorMessage(aiHubChat));

                return null;
            }

            return webhookWorkflowExecutor.getWebhookTriggerFlags(workflowExecutionId);
        } catch (RuntimeException exception) {
            log.warn(
                "Workflow chat trigger lookup failed for chat {} (workflowExecutionId={})", aiHubChat.getId(),
                workflowExecutionIdString, exception);

            emitError(input, subscriber, deletedWorkflowErrorMessage(aiHubChat));

            return null;
        }
    }

    private boolean tryAdmitOrEmitError(RunAgentInput input, AiHubChat aiHubChat, AgentSubscriber subscriber) {
        WorkflowChatGuard.AdmissionResult admission = workflowChatGuard.tryAdmit(aiHubChat.getThreadId());

        if (admission instanceof WorkflowChatGuard.AdmissionResult.Admit) {
            return true;
        }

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

    private final class ApprovalContinuationAgent extends LocalAgent {

        private final AiHubChat aiHubChat;
        private final DeferredStreamBridge deferredStreamBridge;
        private final @Nullable Long jobId;
        private final String tenantId;

        private ApprovalContinuationAgent(
            AiHubChat aiHubChat, @Nullable Long jobId, DeferredStreamBridge deferredStreamBridge, String tenantId)
            throws AGUIException {

            super("workflow-approval-continuation-agent", null, null, "(unused, no LLM)", List.of());

            this.aiHubChat = aiHubChat;
            this.deferredStreamBridge = deferredStreamBridge;
            this.jobId = jobId;
            this.tenantId = tenantId;
        }

        @Override
        protected void run(RunAgentInput input, AgentSubscriber subscriber) {
            TenantContext.runWithTenantId(tenantId, () -> streamRun(input, subscriber));
        }

        private void streamRun(RunAgentInput input, AgentSubscriber subscriber) {
            emitRunStarted(input, subscriber);

            WorkflowChatTurnStopper workflowChatTurnStopper = new WorkflowChatTurnStopper(
                aiHubChat.getId(), tenantId, streamedJobStopAction());

            Disposable stopSubscription = subscribeToStop(input.threadId(), workflowChatTurnStopper);

            AtomicBoolean failed = new AtomicBoolean();
            AgUiStreamBridge[] bridgeReference = new AgUiStreamBridge[1];

            AgUiStreamBridge agUiStreamBridge = new AgUiStreamBridge(
                subscriber, UUID.randomUUID()
                    .toString(),
                input.threadId(), input.runId(), webhookResumeRegistry, workflowChatTurnStopper::onJobId,
                () -> {
                    failed.set(true);

                    workflowChatTurnStopper.onStopRequested();
                },
                () -> {
                    try {
                        stopSubscription.dispose();

                        AgUiStreamBridge currentBridge = bridgeReference[0];

                        if (currentBridge != null && !failed.get()) {
                            workflowChatHistory.persistReply(input.threadId(), currentBridge);
                        }
                    } finally {
                        finalizeRun(input, subscriber);
                    }
                },
                createWaitingRequestLookup(aiHubChat.getThreadId()));

            bridgeReference[0] = agUiStreamBridge;

            if (jobId != null) {
                agUiStreamBridge.resumeJob(jobId);

                workflowChatTurnStopper.onJobId(jobId);
            }

            deferredStreamBridge.attach(agUiStreamBridge);
        }
    }
}
