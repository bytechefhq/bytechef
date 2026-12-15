/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import java.time.Instant;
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

    private static final String WORKFLOW_QUESTION_TOOL_CALL_ID_PREFIX = "workflow-question-";

    private static final String WORKFLOW_QUESTION_TOOL_NAME = "askWorkflowQuestion";

    private final AiHubSessionMemory aiHubSessionMemory;
    private final JsonMapper jsonMapper;

    WorkflowChatHistory(AiHubSessionMemory aiHubSessionMemory, JsonMapper jsonMapper) {
        this.aiHubSessionMemory = aiHubSessionMemory;
        this.jsonMapper = jsonMapper;
    }

    void persistTurn(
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
                        .message(new AssistantMessage(assistantMessageText))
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
                .message(AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(
                        new AssistantMessage.ToolCall(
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
}
