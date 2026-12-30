/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.platform.ai.approval.ApprovalRequestEvents;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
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

    static final String ASKED_IN = "askedIn";
    static final String ASKED_IN_APPROVAL_TASKS = "APPROVAL_TASKS";
    static final String ASKED_IN_ELSEWHERE = "ELSEWHERE";
    static final String ASKED_JOB_ID = "askedJobId";

    private static final String ANSWER_TO_EARLIER_REQUEST_PREFIX = "Answer to the earlier request: ";
    private static final String APPROVAL_DECISION_KIND = "approval-decision";
    private static final String APPROVAL_DECISION_TOOL_NAME = "decideWorkflowApproval";
    private static final String APPROVAL_REQUEST_KIND = "approval-request";
    private static final String APPROVAL_REQUEST_TOOL_NAME = "requestWorkflowApproval";
    private static final String CLOSED = "closed";
    private static final String HAS_INPUTS = "hasInputs";
    private static final String JOB_ID = "jobId";
    private static final String KIND = "kind";
    private static final String RESUME_ID = "resumeId";
    private static final String RESUME_URL = "resumeUrl";
    private static final String TOOL_CALL_ID_PREFIX = "workflow-chat-";
    private static final String WORKFLOW_QUESTION_TOOL_NAME = "askWorkflowQuestion";

    private static final List<String> APPROVAL_REQUEST_KEYS = List.of(
        ASKED_IN, ASKED_JOB_ID, "expiresAt", "formDescription", "formTitle", "formUrl", "requestKind",
        ApprovalRequestEvents.REQUESTED_AT,
        ApprovalRequestEvents.RESPONDENTS_ASKED, RESUME_ID, RESUME_URL);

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
                Map.of(outcomeKey, approved == null || approved, KIND, APPROVAL_DECISION_KIND, RESUME_ID, resumeId));
        } catch (RuntimeException exception) {
            log.warn("Failed to persist the approval decision for threadId {}", threadId, exception);
        }
    }

    Optional<ApprovalRequest> fetchApprovalRequest(String threadId, String resumeId) {
        SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

        ApprovalRequest approvalRequest = null;

        for (SessionEvent sessionEvent : sessionRepository.findEvents(threadId, EventFilter.active())) {
            if (!(sessionEvent.getMessage() instanceof ToolResponseMessage toolResponseMessage)) {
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

    void appendAnswer(String threadId, String resumeId, long jobId, String text) {
        SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

        String strippedText = text.strip();
        boolean alreadyInChat = false;
        boolean followedByMessages = false;
        boolean repliedInChat = false;
        Set<String> resumeIds = new HashSet<>();

        for (SessionEvent sessionEvent : sessionRepository.findEvents(threadId, EventFilter.active())) {
            Message message = sessionEvent.getMessage();

            Set<String> requestedResumeIds = getRequestedResumeIds(message, jobId);

            if (!requestedResumeIds.isEmpty()) {
                resumeIds.addAll(requestedResumeIds);

                alreadyInChat = false;
                repliedInChat = false;
            }

            if (requestedResumeIds.contains(resumeId)) {
                followedByMessages = false;
            } else if (message instanceof UserMessage) {
                followedByMessages = true;
                repliedInChat = false;
            } else if (isDecidedInChat(message, resumeIds)) {
                repliedInChat = true;
            } else if (repliedInChat && endsWith(message, strippedText)) {
                alreadyInChat = true;
            }
        }

        if (alreadyInChat) {
            return;
        }

        appendText(
            sessionRepository, threadId, "answer:" + jobId,
            followedByMessages ? ANSWER_TO_EARLIER_REQUEST_PREFIX + strippedText : strippedText);
    }

    void appendRequest(String threadId, String requestId, Map<String, Object> approvalRequest, long jobId) {
        SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

        appendToolEvents(
            sessionRepository, threadId, toUnarchivedUuid(sessionRepository, threadId, "request:" + requestId),
            APPROVAL_REQUEST_TOOL_NAME, toApprovalRequestResult(approvalRequest, jobId));
    }

    void closeRequest(String threadId, String resumeId, @Nullable ClosedRun closedRun) {
        Map<String, Object> result = new HashMap<>();

        result.put(CLOSED, true);
        result.put(KIND, APPROVAL_DECISION_KIND);
        result.put(RESUME_ID, resumeId);

        if (closedRun != null) {
            result.put("closedRun", closedRun.name());
        }

        SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

        appendToolEvents(
            sessionRepository, threadId, toUnarchivedUuid(sessionRepository, threadId, "closed:" + resumeId),
            APPROVAL_DECISION_TOOL_NAME, result);
    }

    Set<String> getClosedResumeIds(String threadId) {
        SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

        Set<String> closedResumeIds = new LinkedHashSet<>();

        for (SessionEvent sessionEvent : sessionRepository.findEvents(threadId, EventFilter.active())) {
            for (Map<?, ?> result : getToolResults(sessionEvent.getMessage(), APPROVAL_DECISION_TOOL_NAME)) {
                if (result.get(RESUME_ID) instanceof String resumeId) {
                    closedResumeIds.add(resumeId);
                }
            }
        }

        return closedResumeIds;
    }

    List<OpenRequest> getOpenRequests(String threadId) {
        SessionRepository sessionRepository = aiHubSessionMemory.sessionRepository();

        Map<String, OpenRequest> openRequests = new LinkedHashMap<>();

        for (SessionEvent sessionEvent : sessionRepository.findEvents(threadId, EventFilter.active())) {
            Message message = sessionEvent.getMessage();

            for (Map<?, ?> result : getToolResults(message, APPROVAL_REQUEST_TOOL_NAME)) {
                if (result.get(RESUME_ID) instanceof String resumeId) {
                    openRequests.put(resumeId, toOpenRequest(resumeId, result, sessionEvent.getTimestamp()));
                }
            }

            for (Map<?, ?> result : getToolResults(message, APPROVAL_DECISION_TOOL_NAME)) {
                if (result.get(RESUME_ID) instanceof String resumeId) {
                    openRequests.remove(resumeId);
                }
            }
        }

        return List.copyOf(openRequests.values());
    }

    private static boolean endsWith(Message message, String text) {
        String messageText = message.getText();

        return messageText != null && messageText.stripTrailing()
            .endsWith(text);
    }

    private List<Map<?, ?>> getToolResults(Message message, String toolName) {
        if (!(message instanceof ToolResponseMessage toolResponseMessage)) {
            return List.of();
        }

        List<Map<?, ?>> results = new ArrayList<>();

        for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
            if (toolName.equals(toolResponse.name())) {
                results.add(jsonMapper.readValue(toolResponse.responseData(), Map.class));
            }
        }

        return results;
    }

    private Set<String> getRequestedResumeIds(Message message, long jobId) {
        Set<String> resumeIds = new HashSet<>();

        for (Map<?, ?> result : getToolResults(message, APPROVAL_REQUEST_TOOL_NAME)) {
            if (result.get(RESUME_ID) instanceof String resumeId && result.get(JOB_ID) instanceof Number jobIdNumber &&
                jobIdNumber.longValue() == jobId) {

                resumeIds.add(resumeId);
            }
        }

        return resumeIds;
    }

    private boolean isDecidedInChat(Message message, Set<String> resumeIds) {
        return getToolResults(message, APPROVAL_DECISION_TOOL_NAME)
            .stream()
            .anyMatch(result -> !result.containsKey(CLOSED) && resumeIds.contains(result.get(RESUME_ID)));
    }

    private static OpenRequest toOpenRequest(String resumeId, Map<?, ?> result, Instant storedAt) {
        String token = result.get(RESUME_URL) instanceof String resumeUrl && !resumeUrl.isBlank()
            ? WebhookBridgeAgent.resumeIdOf(resumeUrl) : resumeId;

        Long askedJobId = result.get(ASKED_JOB_ID) instanceof Number askedJobIdNumber
            ? askedJobIdNumber.longValue() : null;
        Long jobId = result.get(JOB_ID) instanceof Number jobIdNumber ? jobIdNumber.longValue() : null;

        return new OpenRequest(resumeId, token, askedJobId, jobId, toRequestedAt(result, storedAt));
    }

    private static Instant toRequestedAt(Map<?, ?> result, Instant storedAt) {
        if (!(result.get(ApprovalRequestEvents.REQUESTED_AT) instanceof String requestedAt)) {
            return storedAt;
        }

        try {
            return Instant.parse(requestedAt);
        } catch (DateTimeException exception) {
            return storedAt;
        }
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

    private static void appendText(
        SessionRepository sessionRepository, String threadId, String name, String text) {

        UUID eventId = toUnarchivedUuid(sessionRepository, threadId, name);

        sessionRepository.appendEvent(
            SessionEvent.builder()
                .id(eventId.toString())
                .sessionId(threadId)
                .message(new AssistantMessage(text))
                .build());
    }

    private void appendToolEvents(
        SessionRepository sessionRepository, String threadId, String toolName, Map<String, Object> result) {

        appendToolEvents(sessionRepository, threadId, UUID.randomUUID(), toolName, result);
    }

    private void appendToolEvents(
        SessionRepository sessionRepository, String threadId, UUID callId, String toolName,
        Map<String, Object> result) {

        String toolCallId = TOOL_CALL_ID_PREFIX + callId;
        UUID resultEventId = toUuid(callId.toString(), "result");

        sessionRepository.appendEvent(
            SessionEvent.builder()
                .id(callId.toString())
                .sessionId(threadId)
                .message(AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(new AssistantMessage.ToolCall(toolCallId, "function", toolName, "{}")))
                    .build())
                .build());

        sessionRepository.appendEvent(
            SessionEvent.builder()
                .id(resultEventId.toString())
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

        result.put(
            HAS_INPUTS,
            Boolean.TRUE.equals(approvalRequest.get(HAS_INPUTS)) ||
                (approvalRequest.get("inputs") instanceof List<?> inputs && !inputs.isEmpty()));
        result.put(KIND, APPROVAL_REQUEST_KIND);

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
        questionResult.put(KIND, "ask-user-question");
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

    private static UUID toUnarchivedUuid(SessionRepository sessionRepository, String threadId, String name) {
        Set<String> archivedEventIds = new HashSet<>();

        for (SessionEvent sessionEvent : sessionRepository.findEvents(threadId, EventFilter.all())) {
            if (sessionEvent.isArchived()) {
                archivedEventIds.add(sessionEvent.getId());
            }
        }

        UUID eventId = toUuid(threadId, name);

        while (archivedEventIds.contains(eventId.toString())) {
            eventId = toUuid(eventId.toString(), "again");
        }

        return eventId;
    }

    private static UUID toUuid(String threadId, String name) {
        String key = threadId + ":" + name;

        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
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

    enum ClosedRun {
        ENDED, FINISHED
    }

    record OpenRequest(
        String resumeId, String token, @Nullable Long askedJobId, @Nullable Long jobId, Instant requestedAt) {
    }
}
