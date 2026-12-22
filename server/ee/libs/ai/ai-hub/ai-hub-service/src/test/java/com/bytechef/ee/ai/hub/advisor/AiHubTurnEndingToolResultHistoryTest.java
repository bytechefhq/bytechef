/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.advisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.spring.ai.TurnEndingToolCallingManager;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.exception.ConflictException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionBoundary;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import reactor.core.publisher.Flux;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiHubTurnEndingToolResultHistoryTest {

    private static final long CHAT_ID = 1L;
    private static final String THREAD_ID = "thread-turn-ending";
    private static final long USER_ID = 10L;
    private static final long WORKSPACE_ID = 1L;

    private static final String FIRST_USER_MESSAGE_ID = "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed";
    private static final String SECOND_USER_MESSAGE_ID = "6ec0bd7f-11c0-43da-975e-2a8ad9ebae0b";
    private static final String EDITED_USER_MESSAGE_ID = "9f8b2c4e-5d6a-4b3c-8e1f-0a2b3c4d5e6f";

    private static final String SELECT_CONNECTION_RESULT =
        "{\"kind\":\"select-connection\",\"componentName\":\"slack\",\"awaitingAnswer\":true}";

    private static final String APPROVAL_REQUEST_RESULT =
        "{\"kind\":\"tool-approval-request\",\"approvalId\":3,\"toolName\":\"deleteWorkflow\","
            + "\"arguments\":{\"workflowId\":\"wf-1\"},\"awaitingApproval\":true}";

    private final AiHubToolApprovalService aiHubToolApprovalService = mock(AiHubToolApprovalService.class);
    private final ScriptedChatModel chatModel = new ScriptedChatModel();

    private AiHubChatServiceImpl aiHubChatService;
    private AiHubSessionMemory aiHubSessionMemory;

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();

        aiHubSessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
            .build(), null);

        AiHubChatRepository aiHubChatRepository = mock(AiHubChatRepository.class);

        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setUserId(USER_ID);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setCreatedAt(LocalDateTime.now());
        aiHubChat.setUpdatedAt(LocalDateTime.now());
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        when(aiHubChatRepository.findById(CHAT_ID)).thenReturn(Optional.of(aiHubChat));

        aiHubChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, aiHubToolApprovalService, aiHubSessionMemory, mock(InFlightAiHubRunRegistry.class),
            mock(PlatformTransactionManager.class), mock(WebhookResumeRegistry.class),
            mock(ApplicationEventPublisher.class));
    }

    @Test
    void testTurnEndingOnSelectConnectionKeepsItsResultInTheChatHistory() {
        chatModel.reply(toolCallResponse("Pick a Slack connection:", "call-select", "selectConnection"));

        runTurn("Bind a Slack connection", tool("selectConnection", SELECT_CONNECTION_RESULT));

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages).hasSize(2);
        assertThat(messages.get(1)
            .toolEventsJson()).contains("\"kind\":\"result\"")
                .contains("call-select")
                .contains("select-connection");
    }

    @Test
    void testTurnEndingOnAnApprovalRequestKeepsItsResultInTheChatHistory() {
        chatModel.reply(toolCallResponse("", "call-delete", "deleteWorkflow"));

        runTurn("Delete the workflow", tool("deleteWorkflow", APPROVAL_REQUEST_RESULT));

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages).hasSize(1);
        assertThat(messages.getFirst()
            .toolEventsJson()).contains("\"kind\":\"result\"")
                .contains("call-delete")
                .contains("tool-approval-request");
    }

    @Test
    void testNextTurnsPromptHoldsTheCardAndTheToolThatRanBesideIt() {
        chatModel.reply(
            toolCallResponse(
                "I create the agent and need a connection:",
                new ToolCall("call-agent", "function", "createAiAgent", "{\"name\":\"Scout\"}"),
                new ToolCall("call-select", "function", "selectConnection", "{}")));

        runTurn(
            "Build a Slack agent", FIRST_USER_MESSAGE_ID, tool("createAiAgent", "{\"id\":7}"),
            tool("selectConnection", SELECT_CONNECTION_RESULT));

        chatModel.reply(textResponse("Bound."));

        runTurn("User picked: Slack Engineering (ID: 1051)", SECOND_USER_MESSAGE_ID);

        List<Message> secondPrompt = chatModel.prompts.getLast()
            .getInstructions();

        assertThat(secondPrompt).extracting(Message::getMessageType)
            .containsExactly(MessageType.USER, MessageType.ASSISTANT, MessageType.TOOL, MessageType.USER);
        assertThat(((AssistantMessage) secondPrompt.get(1)).getToolCalls()).extracting(ToolCall::id)
            .containsExactly("call-agent", "call-select");
        assertThat(((ToolResponseMessage) secondPrompt.get(2)).getResponses()).containsExactlyInAnyOrder(
            new ToolResponseMessage.ToolResponse("call-agent", "createAiAgent", "{\"id\":7}"),
            new ToolResponseMessage.ToolResponse("call-select", "selectConnection", SELECT_CONNECTION_RESULT));
    }

    @Test
    void testNextTurnsPromptHoldsTheApprovalRequestBeforeItsOutcome() {
        chatModel.reply(toolCallResponse("", "call-delete", "deleteWorkflow"));

        runTurn("Delete the workflow", FIRST_USER_MESSAGE_ID, tool("deleteWorkflow", APPROVAL_REQUEST_RESULT));

        chatModel.reply(textResponse("It is deleted."));

        runTurn("[tool-approval #3 approved]", SECOND_USER_MESSAGE_ID);

        List<Message> secondPrompt = chatModel.prompts.getLast()
            .getInstructions();

        assertThat(secondPrompt).extracting(Message::getMessageType)
            .containsExactly(MessageType.USER, MessageType.ASSISTANT, MessageType.TOOL, MessageType.USER);
        assertThat(((ToolResponseMessage) secondPrompt.get(2)).getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse("call-delete", "deleteWorkflow", APPROVAL_REQUEST_RESULT));
        assertThat(secondPrompt.getLast()
            .getText()).isEqualTo("[tool-approval #3 approved]");
    }

    @Test
    void testKeptResultIsDroppedWithTheTruncatedTurn() {
        chatModel.reply(toolCallResponse("Pick a Slack connection:", "call-select", "selectConnection"));

        runTurn("Bind a Slack connection", tool("selectConnection", SELECT_CONNECTION_RESULT));

        String pickerRowId = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID)
            .get(1)
            .id();

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, pickerRowId, false);

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages).hasSize(1);
        assertThat(messages.getFirst()
            .toolEventsJson()).isNull();
    }

    @Test
    void testTruncatingAwayAnApprovalRequestSupersedesItsPendingApproval() {
        chatModel.reply(toolCallResponse("", "call-delete", "deleteWorkflow"));

        runTurn("Delete the workflow", FIRST_USER_MESSAGE_ID, tool("deleteWorkflow", APPROVAL_REQUEST_RESULT));

        AiHubToolApproval aiHubToolApproval = pendingApproval("deleteWorkflow", "{}");

        assertThat(aiHubChatService.containsActiveToolCall(THREAD_ID, null, "deleteWorkflow", "{}")).isTrue();

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, FIRST_USER_MESSAGE_ID, true);

        assertThat(aiHubChatService.containsActiveToolCall(THREAD_ID, null, "deleteWorkflow", "{}")).isFalse();
        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);

        verify(aiHubToolApprovalService).save(aiHubToolApproval);
    }

    @Test
    void testAnIdenticalCallKeptInAnEarlierTurnDoesNotKeepADroppedApprovalAlive() {
        chatModel.reply(toolCallResponse("", "call-first", "deleteWorkflow"), textResponse("Deleted."));

        runTurn("Delete the workflow", FIRST_USER_MESSAGE_ID, tool("deleteWorkflow", "{\"deleted\":true}"));

        AiHubToolApproval aiHubToolApproval = pendingApproval("deleteWorkflow", "{}");

        chatModel.reply(toolCallResponse("", "call-second", "deleteWorkflow"));

        runTurn("Delete it again", SECOND_USER_MESSAGE_ID, tool("deleteWorkflow", APPROVAL_REQUEST_RESULT));

        assertThat(aiHubToolApproval.getToolCallId()).isEqualTo("call-second");

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, SECOND_USER_MESSAGE_ID, true);

        assertThat(aiHubChatService.containsActiveToolCall(THREAD_ID, "call-first", "deleteWorkflow", "{}")).isTrue();
        assertThat(aiHubChatService.containsActiveToolCall(THREAD_ID, "call-second", "deleteWorkflow", "{}")).isFalse();
        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
    }

    @Test
    void testAnIdlessApprovalCreatedInATruncatedTurnIsSupersededDespiteAnIdenticalEarlierCall() {
        chatModel.reply(toolCallResponse("", "call-first", "deleteWorkflow"), textResponse("Deleted."));

        runTurn("Delete the workflow", FIRST_USER_MESSAGE_ID, tool("deleteWorkflow", "{\"deleted\":true}"));

        chatModel.reply(textResponse("Stopped before the approval result was stored."));

        runTurn("Delete it again", SECOND_USER_MESSAGE_ID);

        AiHubToolApproval aiHubToolApproval = pendingApproval("deleteWorkflow", "{}");

        ReflectionTestUtils.setField(aiHubToolApproval, "createdDate", Instant.now());

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, SECOND_USER_MESSAGE_ID, true);

        assertThat(aiHubToolApproval.getToolCallId()).isNull();
        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
    }

    @Test
    void testAnIdlessApprovalOlderThanTheTruncatedTurnKeepsTheNameAndArgumentsMatch() {
        chatModel.reply(toolCallResponse("", "call-first", "deleteWorkflow", "{}"));

        runTurn("Delete the workflow", FIRST_USER_MESSAGE_ID, tool("deleteWorkflow", APPROVAL_REQUEST_RESULT));

        AiHubToolApproval aiHubToolApproval = pendingApproval("deleteWorkflow", "{}");

        aiHubToolApproval.setToolCallId(null);

        ReflectionTestUtils.setField(aiHubToolApproval, "createdDate", Instant.EPOCH);

        chatModel.reply(textResponse("Waiting for your approval."));

        runTurn("Is it done?", SECOND_USER_MESSAGE_ID);

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, SECOND_USER_MESSAGE_ID, true);

        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
    }

    @Test
    void testAGatedToolCalledWithBlankArgumentsMatchesItsApprovalsEmptyObject() {
        chatModel.reply(toolCallResponse("", "call-delete", "deleteWorkflow", ""));

        runTurn("Delete the workflow", FIRST_USER_MESSAGE_ID, tool("deleteWorkflow", APPROVAL_REQUEST_RESULT));

        assertThat(aiHubChatService.containsActiveToolCall(THREAD_ID, null, "deleteWorkflow", "{}")).isTrue();
        assertThat(aiHubChatService.containsActiveToolCall(THREAD_ID, null, "deleteWorkflow", "")).isTrue();
    }

    @Test
    void testTruncatingAfterAnApprovalRequestKeepsItsPendingApproval() {
        chatModel.reply(toolCallResponse("", "call-delete", "deleteWorkflow"));

        runTurn("Delete the workflow", FIRST_USER_MESSAGE_ID, tool("deleteWorkflow", APPROVAL_REQUEST_RESULT));

        chatModel.reply(textResponse("Waiting for your approval."));

        runTurn("Is it done?", SECOND_USER_MESSAGE_ID);

        AiHubToolApproval aiHubToolApproval = pendingApproval("deleteWorkflow", "{}");

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, SECOND_USER_MESSAGE_ID, false);

        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);

        verify(aiHubToolApprovalService, never()).save(any());
    }

    @Test
    void testUserRowIsStoredUnderItsAgUiMessageId() {
        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", FIRST_USER_MESSAGE_ID);

        assertThat(aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID)).extracting(AiHubChatMessage::id)
            .first()
            .isEqualTo(FIRST_USER_MESSAGE_ID);
    }

    @Test
    void testReloadKeepsTheUserRowAndDoesNotStoreItAgain() {
        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", FIRST_USER_MESSAGE_ID);

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, FIRST_USER_MESSAGE_ID, true);

        chatModel.reply(textResponse("Renamed to Leads."));

        runTurn("Now rename it", FIRST_USER_MESSAGE_ID);

        assertThat(aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID)).extracting(AiHubChatMessage::content)
            .containsExactly("Now rename it", "Renamed to Leads.");
        assertThat(chatModel.prompts.getLast()
            .getInstructions()).extracting(Message::getText)
                .containsExactly("Now rename it");
    }

    @Test
    void testReloadAfterAFailedReRunKeepsTheUserRow() {
        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", FIRST_USER_MESSAGE_ID);

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, FIRST_USER_MESSAGE_ID, true);

        chatModel.fail(new IllegalStateException("The selected model is unavailable"));

        assertThatThrownBy(() -> runTurn("Now rename it", FIRST_USER_MESSAGE_ID))
            .hasStackTraceContaining("The selected model is unavailable");

        assertThat(aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID)).extracting(AiHubChatMessage::content)
            .containsExactly("Now rename it");

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, FIRST_USER_MESSAGE_ID, true);

        chatModel.reply(textResponse("Renamed to Leads."));

        runTurn("Now rename it", FIRST_USER_MESSAGE_ID);

        assertThat(aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID)).extracting(AiHubChatMessage::content)
            .containsExactly("Now rename it", "Renamed to Leads.");
    }

    @Test
    void testEditDropsTheEditedRowAndStoresTheNewTextUnderItsNewId() {
        chatModel.reply(textResponse("Bound."));

        runTurn("Bind a Slack connection", FIRST_USER_MESSAGE_ID);

        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", SECOND_USER_MESSAGE_ID);

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, SECOND_USER_MESSAGE_ID, false);

        chatModel.reply(textResponse("Renamed to Leads."));

        runTurn("Now rename it to Leads", EDITED_USER_MESSAGE_ID);

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages).extracting(AiHubChatMessage::content)
            .containsExactly("Bind a Slack connection", "Bound.", "Now rename it to Leads", "Renamed to Leads.");
        assertThat(messages.get(2)
            .id()).isEqualTo(EDITED_USER_MESSAGE_ID);
    }

    @Test
    void testReloadOfALaterMessageShowsTheModelEachMessageOnce() {
        chatModel.reply(textResponse("Bound."));

        runTurn("Bind a Slack connection", FIRST_USER_MESSAGE_ID);

        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", SECOND_USER_MESSAGE_ID);

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, SECOND_USER_MESSAGE_ID, true);

        chatModel.reply(textResponse("Renamed to Leads."));

        runTurn("Now rename it", SECOND_USER_MESSAGE_ID);

        assertThat(chatModel.prompts.getLast()
            .getInstructions()).extracting(Message::getText)
                .containsExactly("Bind a Slack connection", "Bound.", "Now rename it");
        assertThat(aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID)).extracting(AiHubChatMessage::content)
            .containsExactly("Bind a Slack connection", "Bound.", "Now rename it", "Renamed to Leads.");
    }

    @Test
    void testARepeatUnderANewIdIsStoredAndShownToTheModel() {
        chatModel.reply(textResponse("Bound."));

        runTurn("Bind a Slack connection", FIRST_USER_MESSAGE_ID);

        appendEvent(SECOND_USER_MESSAGE_ID, new UserMessage("Now rename it"));

        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", EDITED_USER_MESSAGE_ID);

        assertThat(chatModel.prompts.getLast()
            .getInstructions()).extracting(Message::getText)
                .containsExactly("Bind a Slack connection", "Bound.", "Now rename it", "Now rename it");

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages).extracting(AiHubChatMessage::content)
            .containsExactly("Bind a Slack connection", "Bound.", "Now rename it", "Now rename it", "Renamed.");
        assertThat(messages.get(3)
            .id()).isEqualTo(EDITED_USER_MESSAGE_ID);
    }

    @Test
    void testAStaleTabReSendingATruncatedMessageStoresItAgainAheadOfItsReply() {
        chatModel.reply(textResponse("Bound."));

        runTurn("Bind a Slack connection", FIRST_USER_MESSAGE_ID);

        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", SECOND_USER_MESSAGE_ID);

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, SECOND_USER_MESSAGE_ID, false);

        chatModel.reply(textResponse("Renamed again."));

        runTurn("Now rename it", SECOND_USER_MESSAGE_ID);

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages).extracting(AiHubChatMessage::content)
            .containsExactly("Bind a Slack connection", "Bound.", "Now rename it", "Renamed again.");
        assertThat(messages.get(2)
            .id()).isNotEqualTo(SECOND_USER_MESSAGE_ID);
    }

    @Test
    void testTruncatingAtATruncatedMessageIsAConflict() {
        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", FIRST_USER_MESSAGE_ID);

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, FIRST_USER_MESSAGE_ID, false);

        assertThatThrownBy(
            () -> aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, FIRST_USER_MESSAGE_ID, true))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void testAKeptResultBehindTheCutNeverResurfacesWhenTheReRunReusesItsToolCallId() {
        chatModel.reply(toolCallResponse("Pick a Slack connection:", "call-select", "selectConnection"));

        runTurn("Bind a connection", FIRST_USER_MESSAGE_ID, tool("selectConnection", SELECT_CONNECTION_RESULT));

        aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, FIRST_USER_MESSAGE_ID, true);

        chatModel.reply(toolCallResponse("Pick a Gmail connection:", "call-select", "selectConnection"));

        runTurn(
            "Bind a connection", FIRST_USER_MESSAGE_ID,
            tool("selectConnection", SELECT_CONNECTION_RESULT.replace("slack", "gmail")));

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages).extracting(AiHubChatMessage::content)
            .containsExactly("Bind a connection", "Pick a Gmail connection:");
        assertThat(messages.get(1)
            .toolEventsJson()).contains("gmail")
                .doesNotContain("slack");
    }

    @Test
    void testTruncatingAtAMessageTheChatDoesNotHoldDropsNothing() {
        chatModel.reply(textResponse("Renamed."));

        runTurn("Now rename it", FIRST_USER_MESSAGE_ID);

        assertThat(aiHubChatService.truncateMessages(CHAT_ID, WORKSPACE_ID, SECOND_USER_MESSAGE_ID, true))
            .isEmpty();
        assertThat(aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID)).hasSize(2);
    }

    @Test
    void testKeptResultsPairWithTheirOwnCallsWhenToolCallIdsRepeat() {
        appendEvent(new UserMessage("First pick"));
        appendEvent(toolCallMessage("Pick one:", "repeated-id"));
        appendDisplayOnlyResult("repeated-id", "{\"kind\":\"first-result\"}");
        appendEvent(new UserMessage("Second pick"));
        appendEvent(toolCallMessage("Pick another:", "repeated-id"));
        appendDisplayOnlyResult("repeated-id", "{\"kind\":\"second-result\"}");

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages).hasSize(4);
        assertThat(messages.get(1)
            .toolEventsJson()).contains("first-result")
                .doesNotContain("second-result");
        assertThat(messages.get(3)
            .toolEventsJson()).contains("second-result")
                .doesNotContain("first-result");
    }

    @Test
    void testKeptResultWithABlankToolCallIdIsNotShown() {
        appendEvent(new UserMessage("Pick"));
        appendEvent(toolCallMessage("Pick one:", ""));
        appendDisplayOnlyResult("", "{\"kind\":\"blank-result\"}");

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(CHAT_ID, WORKSPACE_ID);

        assertThat(messages.get(1)
            .toolEventsJson()).doesNotContain("blank-result");
    }

    private void recordApprovalToolCall(String threadId, long approvalId, String toolCallId) {
        for (AiHubToolApproval aiHubToolApproval : aiHubToolApprovalService.list(CHAT_ID)) {
            if (aiHubToolApproval.getId() == approvalId && THREAD_ID.equals(threadId)) {
                aiHubToolApproval.setToolCallId(toolCallId);
            }
        }
    }

    private AiHubToolApproval pendingApproval(String toolName, String arguments) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setId(3L);
        aiHubToolApproval.setChatId(CHAT_ID);
        aiHubToolApproval.setToolName(toolName);
        aiHubToolApproval.setArguments(arguments);
        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);

        when(aiHubToolApprovalService.list(CHAT_ID)).thenReturn(List.of(aiHubToolApproval));

        return aiHubToolApproval;
    }

    private void appendEvent(Message message) {
        appendEvent(UUID.randomUUID()
            .toString(), message);
    }

    private void appendEvent(String eventId, Message message) {
        if (aiHubSessionMemory.sessionService()
            .findById(THREAD_ID) == null) {

            aiHubSessionMemory.sessionService()
                .create(CreateSessionRequest.builder()
                    .id(THREAD_ID)
                    .metadata(SessionAttributes.PRINCIPAL_NAME, AiHubSessionMemory.SESSION_USER_ID)
                    .build());
        }

        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id(eventId)
                .sessionId(THREAD_ID)
                .message(message)
                .build());
    }

    private void appendDisplayOnlyResult(String toolCallId, String responseData) {
        List<String> activeEventIds = aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.active())
            .stream()
            .map(SessionEvent::getId)
            .toList();

        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .sessionId(THREAD_ID)
                .message(ToolResponseMessage.builder()
                    .responses(List.of(new ToolResponseMessage.ToolResponse(
                        toolCallId, "selectConnection", responseData)))
                    .build())
                .metadata(AiHubTurnEndingToolResultAdvisor.DISPLAY_ONLY_METADATA_KEY, true)
                .build());
        aiHubSessionMemory.sessionService()
            .appendEvent(compactionEvent(THREAD_ID, activeEventIds));
    }

    private static SessionEvent compactionEvent(String sessionId, List<String> preservedEventIds) {
        CompactionBoundary compactionBoundary = new CompactionBoundary(
            String.valueOf(UUID.randomUUID()), List.of(), List.of(), preservedEventIds, 1, 0, "test");

        return SessionEvent.builder()
            .id(compactionBoundary.id())
            .sessionId(sessionId)
            .type(EventType.COMPACTION)
            .payload(compactionBoundary.toPayload())
            .build();
    }

    private static AssistantMessage toolCallMessage(String text, String toolCallId) {
        return AssistantMessage.builder()
            .content(text)
            .toolCalls(List.of(new ToolCall(toolCallId, "function", "selectConnection", "{}")))
            .build();
    }

    private void runTurn(String userText, String userMessageId) {
        runTurn(userText, userMessageId, tool("listConnections", "[]"));
    }

    private void runTurn(String userText, ToolCallback toolCallback) {
        runTurn(userText, UUID.randomUUID()
            .toString(), toolCallback);
    }

    private void runTurn(String userText, String userMessageId, ToolCallback... toolCallbacks) {
        ToolCallingAdvisor toolCallingAdvisor = ToolCallingAdvisor.builder()
            .toolCallingManager(new TurnEndingToolCallingManager(
                ToolCallingManager.builder()
                    .build(),
                toolResponse -> toolResponse.responseData()
                    .contains("\"awaitingAnswer\":true")
                    || toolResponse.responseData()
                        .contains("\"awaitingApproval\":true")))
            .conversationHistoryEnabled(false)
            .build();

        ChatClient.builder(chatModel)
            .build()
            .prompt()
            .user(userText)
            .tools((Object[]) toolCallbacks)
            .advisors(
                aiHubSessionMemory.createSessionMemoryAdvisor(),
                aiHubSessionMemory.createTurnEndingToolResultAdvisor(this::recordApprovalToolCall),
                toolCallingAdvisor, aiHubSessionMemory.createResentUserMessageAdvisor())
            .advisors(advisorSpec -> advisorSpec.param(ChatMemory.CONVERSATION_ID, THREAD_ID)
                .param(AiHubSessionMemory.USER_MESSAGE_ID_PARAM, userMessageId))
            .stream()
            .chatResponse()
            .blockLast();
    }

    private static ChatResponse textResponse(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static ChatResponse toolCallResponse(String text, String toolCallId, String toolName) {
        return toolCallResponse(text, toolCallId, toolName, "{}");
    }

    private static ChatResponse toolCallResponse(String text, String toolCallId, String toolName, String arguments) {
        return toolCallResponse(text, new ToolCall(toolCallId, "function", toolName, arguments));
    }

    private static ChatResponse toolCallResponse(String text, ToolCall... toolCalls) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content(text)
            .toolCalls(List.of(toolCalls))
            .build();

        return new ChatResponse(List.of(new Generation(assistantMessage)));
    }

    private static ToolCallback tool(String name, String result) {
        return new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder()
                    .name(name)
                    .description(name)
                    .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                    .build();
            }

            @Override
            public String call(String toolInput) {
                return result;
            }
        };
    }

    private static final class ScriptedChatModel implements ChatModel {

        private final List<Prompt> prompts = new ArrayList<>();
        private final Deque<ChatResponse> nextResponses = new ArrayDeque<>();
        private @Nullable RuntimeException nextFailure;

        void fail(RuntimeException failure) {
            nextFailure = failure;
        }

        void reply(ChatResponse... chatResponses) {
            nextFailure = null;
            nextResponses.clear();
            nextResponses.addAll(List.of(chatResponses));
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);

            if (nextFailure != null) {
                throw nextFailure;
            }

            return Objects.requireNonNull(nextResponses.size() > 1 ? nextResponses.poll() : nextResponses.peek());
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.just(call(prompt));
        }
    }
}
