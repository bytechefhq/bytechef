/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.ai.hub.agent.WorkflowChatHistory.ApprovalRequest;
import com.bytechef.ee.ai.hub.agent.WorkflowChatHistory.ClosedRun;
import com.bytechef.ee.ai.hub.agent.WorkflowChatHistory.OpenRequest;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkflowChatHistoryTest {

    private static final long JOB_ID = 77L;
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .build();
    private static final String RESUME_ID = "request-1";
    private static final String THREAD_ID = "00000000-0000-0000-0000-00000000004e";

    private SessionRepository sessionRepository;
    private WorkflowChatHistory workflowChatHistory;

    @BeforeEach
    void setUp() {
        sessionRepository = InMemorySessionRepository.builder()
            .build();

        sessionRepository.save(
            Session.builder()
                .id(THREAD_ID)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());

        workflowChatHistory = new WorkflowChatHistory(new AiHubSessionMemory(sessionRepository, null), JSON_MAPPER);
    }

    @Test
    void testOnlyRequestsWithoutADecisionAreOpen() {
        for (String resumeId : List.of("approved", "answered", "closed", "open")) {
            workflowChatHistory.appendRequest(THREAD_ID, resumeId, approvalRequest(resumeId), JOB_ID);
        }

        workflowChatHistory.persistApprovalDecision(THREAD_ID, "approved", true);
        workflowChatHistory.persistApprovalDecision(THREAD_ID, "answered", null);
        workflowChatHistory.closeRequest(THREAD_ID, "closed", null);

        List<OpenRequest> openRequests = workflowChatHistory.getOpenRequests(THREAD_ID);

        assertThat(openRequests).hasSize(1);

        OpenRequest openRequest = openRequests.getFirst();

        assertThat(openRequest.resumeId()).isEqualTo("open");
        assertThat(openRequest.token()).isEqualTo("token-open");
        assertThat(openRequest.jobId()).isEqualTo(JOB_ID);
        assertThat(workflowChatHistory.getClosedResumeIds(THREAD_ID))
            .containsExactly("approved", "answered", "closed");
    }

    @Test
    void testARequestWithoutARunIdHasNoJob() {
        appendToolResult(
            "requestWorkflowApproval", Map.of("kind", "approval-request", "resumeId", RESUME_ID));

        List<OpenRequest> openRequests = workflowChatHistory.getOpenRequests(THREAD_ID);

        assertThat(openRequests).hasSize(1);

        OpenRequest openRequest = openRequests.getFirst();

        assertThat(openRequest.jobId()).isNull();
        assertThat(openRequest.token()).isEqualTo(RESUME_ID);
        assertThat(openRequest.requestedAt()).isEqualTo(lastEvent().getTimestamp());
    }

    @Test
    void testAStoredRequestKeepsWhetherTheOthersWereAsked() {
        for (boolean respondentsAsked : List.of(true, false)) {
            Map<String, Object> approvalRequest = new HashMap<>(approvalRequest(RESUME_ID));

            approvalRequest.put("respondentsAsked", respondentsAsked);

            workflowChatHistory.appendRequest(THREAD_ID, "request-" + respondentsAsked, approvalRequest, JOB_ID);

            assertThat(lastToolResult()).containsEntry("respondentsAsked", respondentsAsked);
        }

        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);

        assertThat(lastToolResult()).doesNotContainKey("respondentsAsked");
    }

    @Test
    void testAnExpiredRequestIsStillOpen() {
        Map<String, Object> approvalRequest = new HashMap<>(approvalRequest(RESUME_ID));

        approvalRequest.put("expiresAt", "2020-01-01T00:00:00Z");

        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest, JOB_ID);

        assertThat(workflowChatHistory.getOpenRequests(THREAD_ID)).hasSize(1);
    }

    @Test
    void testClosingStoresNeitherYesNorNo() {
        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);
        workflowChatHistory.closeRequest(THREAD_ID, RESUME_ID, null);

        assertThat(lastToolResult())
            .isEqualTo(Map.of("closed", true, "kind", "approval-decision", "resumeId", RESUME_ID));
        assertThat(workflowChatHistory.fetchApprovalRequest(THREAD_ID, RESUME_ID))
            .get()
            .extracting(ApprovalRequest::decided)
            .isEqualTo(true);
        assertThat(workflowChatHistory.getClosedResumeIds(THREAD_ID)).containsExactly(RESUME_ID);
    }

    @Test
    void testClosingKeepsHowTheRunEnded() {
        for (ClosedRun closedRun : ClosedRun.values()) {
            workflowChatHistory.appendRequest(THREAD_ID, closedRun.name(), approvalRequest(closedRun.name()), JOB_ID);
            workflowChatHistory.closeRequest(THREAD_ID, closedRun.name(), closedRun);

            assertThat(lastToolResult()).containsEntry("closedRun", closedRun.name());
        }

        assertThat(getTexts()).isEmpty();
    }

    @Test
    void testTheAnswerComesAtTheEnd() {
        append(new UserMessage("Send the report"));

        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);
        workflowChatHistory.closeRequest(THREAD_ID, RESUME_ID, null);
        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "The report is sent.");

        assertThat(getTexts()).containsExactly("Send the report", "The report is sent.");
        assertThat(lastEvent().getMessage()).isInstanceOf(AssistantMessage.class);
    }

    @Test
    void testALateAnswerNamesTheEarlierRequest() {
        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);

        append(new UserMessage("Something else"));

        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "The report is sent.");

        assertThat(getTexts())
            .containsExactly("Something else", "Answer to the earlier request: The report is sent.");
    }

    @Test
    void testTheSameAnswerIsStoredOnce() {
        append(new AssistantMessage("Done."));

        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);
        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "Done.");

        append(new UserMessage("Something else"));

        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "Done.");

        assertThat(getTexts()).containsExactly("Done.", "Done.", "Something else");
    }

    @Test
    void testAnAnswerThatTheChatAlreadyShowedIsNotStoredAgain() {
        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);
        workflowChatHistory.appendRequest(THREAD_ID, "request-2", approvalRequest("request-2"), JOB_ID);
        workflowChatHistory.persistApprovalDecision(THREAD_ID, "request-2", true);

        append(new AssistantMessage("Let me check.\n\nThe report is sent.\n"));

        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "The report is sent.");

        assertThat(getTexts()).hasSize(1);
    }

    @Test
    void testAShortAnswerIsNotTakenForTheEndOfALaterMessage() {
        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);

        append(new UserMessage("Something else"));
        append(new AssistantMessage("The other task is also Done."));

        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "Done.");

        assertThat(getTexts()).last()
            .isEqualTo("Answer to the earlier request: Done.");
    }

    @Test
    void testTheReplyOfAnotherRunIsNotTakenForTheAnswer() {
        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);
        workflowChatHistory.appendRequest(THREAD_ID, "other", approvalRequest("other"), JOB_ID + 1);
        workflowChatHistory.persistApprovalDecision(THREAD_ID, "other", true);

        append(new AssistantMessage("The other task is also Done."));

        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "Done.");

        assertThat(getTexts()).containsExactly("The other task is also Done.", "Done.");
    }

    @Test
    void testAReplyToAMessageOfThePersonIsNotTheAnswer() {
        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);
        workflowChatHistory.appendRequest(THREAD_ID, "request-2", approvalRequest("request-2"), JOB_ID);
        workflowChatHistory.persistApprovalDecision(THREAD_ID, "request-2", true);

        append(new UserMessage("Something else"));
        append(new AssistantMessage("The other task is also Done."));

        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "Done.");

        assertThat(getTexts()).last()
            .isEqualTo("Answer to the earlier request: Done.");
    }

    @Test
    void testAReplyBeforeTheRunAskedAgainIsNotTheAnswer() {
        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest(RESUME_ID), JOB_ID);
        workflowChatHistory.appendRequest(THREAD_ID, "request-2", approvalRequest("request-2"), JOB_ID);
        workflowChatHistory.persistApprovalDecision(THREAD_ID, "request-2", true);

        append(new AssistantMessage("The first part is Done."));

        workflowChatHistory.appendRequest(THREAD_ID, "request-3", approvalRequest("request-3"), JOB_ID);
        workflowChatHistory.appendAnswer(THREAD_ID, RESUME_ID, JOB_ID, "Done.");

        assertThat(getTexts()).containsExactly("The first part is Done.", "Done.");
    }

    @Test
    void testANewRequestIsStoredWithItsRun() {
        Map<String, Object> approvalRequest = new HashMap<>(approvalRequest(RESUME_ID));

        approvalRequest.put("hasInputs", true);

        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest, JOB_ID);

        assertThat(lastToolResult())
            .isEqualTo(
                Map.of(
                    "hasInputs", true, "jobId", (int) JOB_ID, "kind", "approval-request", "resumeId", RESUME_ID,
                    "resumeUrl", "https://bytechef.example.com/job/resume/token-" + RESUME_ID));
    }

    @Test
    void testARequestKeepsTheTimeItWasRaised() {
        Map<String, Object> approvalRequest = new HashMap<>(approvalRequest(RESUME_ID));

        approvalRequest.put("requestedAt", "2026-01-01T00:00:00Z");

        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest, JOB_ID);

        assertThat(getRequestedAt()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void testARequestWithAnUnreadableTimeIsAsOldAsItsCard() {
        Map<String, Object> approvalRequest = new HashMap<>(approvalRequest(RESUME_ID));

        approvalRequest.put("requestedAt", "yesterday");

        workflowChatHistory.appendRequest(THREAD_ID, RESUME_ID, approvalRequest, JOB_ID);

        assertThat(getRequestedAt()).isEqualTo(lastEvent().getTimestamp());
    }

    private void append(Message message) {
        sessionRepository.appendEvent(
            SessionEvent.builder()
                .sessionId(THREAD_ID)
                .message(message)
                .build());
    }

    private void appendToolResult(String toolName, Map<String, Object> result) {
        append(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse(
                            "call-1", toolName, JSON_MAPPER.writeValueAsString(result))))
                .build());
    }

    private static Map<String, Object> approvalRequest(String resumeId) {
        return Map.of(
            "resumeId", resumeId, "resumeUrl", "https://bytechef.example.com/job/resume/token-" + resumeId);
    }

    private Instant getRequestedAt() {
        OpenRequest openRequest = workflowChatHistory.getOpenRequests(THREAD_ID)
            .getFirst();

        return openRequest.requestedAt();
    }

    private List<String> getTexts() {
        List<String> texts = new ArrayList<>();

        for (SessionEvent sessionEvent : sessionRepository.findEvents(THREAD_ID, EventFilter.all())) {
            Message message = sessionEvent.getMessage();
            String text = message.getText();

            if (!(message instanceof ToolResponseMessage) && text != null && !text.isBlank()) {
                texts.add(text);
            }
        }

        return texts;
    }

    private SessionEvent lastEvent() {
        return sessionRepository.findEvents(THREAD_ID, EventFilter.all())
            .getLast();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> lastToolResult() {
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) lastEvent().getMessage();

        ToolResponseMessage.ToolResponse toolResponse = toolResponseMessage.getResponses()
            .getFirst();

        return JSON_MAPPER.readValue(toolResponse.responseData(), Map.class);
    }
}
