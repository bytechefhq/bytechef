/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkflowChatHistory {

    private static final Logger log = LoggerFactory.getLogger(WorkflowChatHistory.class);

    private static final String APPROVAL_DECISION_KIND = "approval-decision";
    private static final String APPROVAL_DECISION_TOOL_NAME = "decideWorkflowApproval";
    private static final String APPROVAL_REQUEST_KIND = "approval-request";
    private static final String APPROVAL_REQUEST_TOOL_NAME = "requestWorkflowApproval";
    private static final String JOB_ID = "jobId";
    private static final String RESUME_ID = "resumeId";
    private static final String RESUME_URL = "resumeUrl";
    private static final String TOOL_CALL_ID_PREFIX = "workflow-chat-";
    private static final String WORKFLOW_QUESTION_TOOL_NAME = "askWorkflowQuestion";

    private static final List<String> APPROVAL_REQUEST_KEYS = List.of(
        "expiresAt", "formDescription", "formTitle", "formUrl", "requestKind", RESUME_ID, RESUME_URL);

    private final AiHubSessionMemory aiHubSessionMemory;
    private final JsonMapper jsonMapper;

    WorkflowChatHistory(AiHubSessionMemory aiHubSessionMemory, JsonMapper jsonMapper) {
        this.aiHubSessionMemory = aiHubSessionMemory;
        this.jsonMapper = jsonMapper;
    }

    void persistTurn(
        String threadId, String userMessageText, @Nullable String userMessageId,
        @Nullable String assistantMessageText, AgUiStreamBridge agUiStreamBridge) {

        try {
            SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

            aiHubSessionMemory.sessionService()
                .findOrCreate(
                    CreateSessionRequest.builder()
                        .id(threadId)
                        .metadata(SessionAttributes.PRINCIPAL_NAME, AiHubSessionMemory.SESSION_USER_ID)
                        .build());

            SessionEvent.Builder userEventBuilder = SessionEvent.builder()
                .sessionId(threadId)
                .message(new UserMessage(userMessageText));

            if (isUnusedClientMessageId(sessionRepository, threadId, userMessageId)) {
                userEventBuilder.id(userMessageId);
            }

            sessionRepository.appendEvent(userEventBuilder.build());

            appendReply(sessionRepository, threadId, assistantMessageText, agUiStreamBridge);
        } catch (RuntimeException exception) {
            log.warn("Failed to persist workflow-chat turn to session memory for threadId {}", threadId, exception);
        }
    }

    void persistReply(String threadId, AgUiStreamBridge agUiStreamBridge) {
        try {
            appendReply(
                aiHubSessionMemory.sessionRepository(), threadId, agUiStreamBridge.getAccumulatedAssistantText(),
                agUiStreamBridge);
        } catch (RuntimeException exception) {
            log.warn("Failed to persist the workflow-chat reply for threadId {}", threadId, exception);
        }
    }

    void persistApprovalDecision(String threadId, String resumeId, @Nullable Boolean approved) {
        String outcomeKey = approved == null ? "answered" : "approved";

        try {
            appendToolEvents(
                aiHubSessionMemory.sessionRepository(), threadId, APPROVAL_DECISION_TOOL_NAME,
                Map.of(outcomeKey, approved == null || approved, "kind", APPROVAL_DECISION_KIND, RESUME_ID, resumeId));
        } catch (RuntimeException exception) {
            log.warn("Failed to persist the approval decision for threadId {}", threadId, exception);
        }
    }

    Optional<ApprovalRequest> fetchApprovalRequest(String threadId, String resumeId) {
        SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

        ApprovalRequest approvalRequest = null;

        for (SessionEvent sessionEvent : sessionRepository.findEvents(threadId, EventFilter.active())) {
            if (!sessionEvent.hasMessage()
                || !(sessionEvent.getMessage() instanceof ToolResponseMessage toolResponseMessage)) {

                continue;
            }

            for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                String toolName = toolResponse.name();

                if (!APPROVAL_REQUEST_TOOL_NAME.equals(toolName) && !APPROVAL_DECISION_TOOL_NAME.equals(toolName)) {
                    continue;
                }

                Map<?, ?> result = jsonMapper.readValue(toolResponse.responseData(), Map.class);

                if (!resumeId.equals(result.get(RESUME_ID))) {
                    continue;
                }

                if (APPROVAL_REQUEST_TOOL_NAME.equals(toolName)) {
                    approvalRequest = toApprovalRequest(result);
                } else if (approvalRequest != null) {
                    approvalRequest = approvalRequest.toDecided();
                }
            }
        }

        return Optional.ofNullable(approvalRequest);
    }

    private static @Nullable ApprovalRequest toApprovalRequest(Map<?, ?> result) {
        if (!(result.get(RESUME_URL) instanceof String resumeUrl)) {
            return null;
        }

        Long jobId = result.get(JOB_ID) instanceof Number jobIdNumber ? jobIdNumber.longValue() : null;

        return new ApprovalRequest(resumeUrl, jobId, false);
    }

    private void appendReply(
        SessionRepository sessionRepository, String threadId, @Nullable String assistantMessageText,
        AgUiStreamBridge agUiStreamBridge) {

        if (assistantMessageText != null && !assistantMessageText.isBlank()) {
            sessionRepository.appendEvent(
                SessionEvent.builder()
                    .sessionId(threadId)
                    .message(new AssistantMessage(assistantMessageText))
                    .build());
        }

        Map<String, Object> questionResult = toQuestionResult(agUiStreamBridge.getAskedQuestion());

        if (questionResult != null) {
            appendToolEvents(sessionRepository, threadId, WORKFLOW_QUESTION_TOOL_NAME, questionResult);
        }

        for (Map<String, Object> approvalRequest : agUiStreamBridge.getApprovalRequests()) {
            appendToolEvents(
                sessionRepository, threadId, APPROVAL_REQUEST_TOOL_NAME,
                toApprovalRequestResult(approvalRequest, agUiStreamBridge.getJobId()));
        }
    }

    private void appendToolEvents(
        SessionRepository sessionRepository, String threadId, String toolName, Map<String, Object> result) {

        String toolCallId = TOOL_CALL_ID_PREFIX + UUID.randomUUID();

        sessionRepository.appendEvent(
            SessionEvent.builder()
                .sessionId(threadId)
                .message(AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(new AssistantMessage.ToolCall(toolCallId, "function", toolName, "{}")))
                    .build())
                .build());

        sessionRepository.appendEvent(
            SessionEvent.builder()
                .sessionId(threadId)
                .message(ToolResponseMessage.builder()
                    .responses(List.of(
                        new ToolResponseMessage.ToolResponse(
                            toolCallId, toolName, jsonMapper.writeValueAsString(result))))
                    .build())
                .build());
    }

    private static Map<String, Object> toApprovalRequestResult(
        Map<String, Object> approvalRequest, @Nullable Long jobId) {

        Map<String, Object> result = new HashMap<>();

        for (String key : APPROVAL_REQUEST_KEYS) {
            Object value = approvalRequest.get(key);

            if (value != null) {
                result.put(key, value);
            }
        }

        if (jobId != null) {
            result.put(JOB_ID, jobId);
        }

        result.put("hasInputs", approvalRequest.get("inputs") instanceof List<?> inputs && !inputs.isEmpty());
        result.put("kind", APPROVAL_REQUEST_KIND);

        return result;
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

    record ApprovalRequest(String resumeUrl, @Nullable Long jobId, boolean decided) {

        ApprovalRequest toDecided() {
            return new ApprovalRequest(resumeUrl, jobId, true);
        }
    }
}
