/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenWorkflowChatTabToolCallbackTest {

    private static final long CHAT_ID = 101L;
    private static final String THREAD_ID = "00000000-0000-0000-0000-00000000abc3";
    private static final long USER_ID = 7L;
    private static final long WORKSPACE_ID = 3L;

    private final JsonMapper jsonMapper = new JsonMapper();

    private OpenWorkflowChatTabToolCallback openWorkflowChatTabToolCallback;
    private AiHubChatService aiHubChatService;
    private ToolContext context;

    @BeforeEach
    void beforeEach() {
        aiHubChatService = mock(AiHubChatService.class);

        openWorkflowChatTabToolCallback = new OpenWorkflowChatTabToolCallback(aiHubChatService);
        context = contextFor(WORKSPACE_ID, USER_ID);
    }

    @Test
    void testToolDefinitionExposesName() {
        ToolDefinition definition = openWorkflowChatTabToolCallback.getToolDefinition();

        assertThat(definition.name()).isEqualTo("openWorkflowChatTab");
        assertThat(definition.inputSchema()).contains("threadId");
    }

    @Test
    void testRejectsMissingThreadId() throws Exception {
        JsonNode node = jsonMapper.readTree(openWorkflowChatTabToolCallback.call("{}", context));

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("threadId");

        verifyNoInteractions(aiHubChatService);
    }

    @Test
    void testRejectsBlankThreadId() throws Exception {
        JsonNode node = jsonMapper.readTree(openWorkflowChatTabToolCallback.call("{\"threadId\":\"   \"}", context));

        assertThat(node.has("error")).isTrue();

        verifyNoInteractions(aiHubChatService);
    }

    @Test
    void testRejectsMissingWorkspaceContext() throws Exception {
        JsonNode node =
            jsonMapper.readTree(openWorkflowChatTabToolCallback.call("{\"threadId\":\"" + THREAD_ID + "\"}", null));

        assertThat(node.get("error")
            .asText()).contains("Workspace context unavailable");

        verifyNoInteractions(aiHubChatService);
    }

    @Test
    void testReturnsChatIdThreadIdAndTitle() throws Exception {
        stubChat(createChat(USER_ID, WORKSPACE_ID, AiHubChatKind.WORKFLOW_CHAT, "Stored title"));

        String result = openWorkflowChatTabToolCallback
            .call("{\"threadId\":\"" + THREAD_ID + "\",\"title\":\"Support bot\"}", context);

        assertThat(result).isEqualTo(
            "{\"opened\":true,\"chatId\":101,\"threadId\":\"00000000-0000-0000-0000-00000000abc3\"," +
                "\"title\":\"Support bot\"}");
    }

    @Test
    void testFallsBackToTheStoredTitle() throws Exception {
        stubChat(createChat(USER_ID, WORKSPACE_ID, AiHubChatKind.WORKFLOW_CHAT, "Stored title"));

        JsonNode node =
            jsonMapper.readTree(openWorkflowChatTabToolCallback.call("{\"threadId\":\"" + THREAD_ID + "\"}", context));

        assertThat(node.get("opened")
            .asBoolean()).isTrue();
        assertThat(node.get("chatId")
            .asLong()).isEqualTo(CHAT_ID);
        assertThat(node.get("title")
            .asText()).isEqualTo("Stored title");
    }

    @Test
    void testRefusesAnUnknownThreadId() throws Exception {
        when(aiHubChatService.findNotDeletedByThreadId(THREAD_ID)).thenReturn(Optional.empty());

        assertRefused(openWorkflowChatTabToolCallback.call("{\"threadId\":\"" + THREAD_ID + "\"}", context));
    }

    @Test
    void testRefusesAChatOfAnotherWorkspace() throws Exception {
        stubChat(createChat(USER_ID, WORKSPACE_ID + 1, AiHubChatKind.WORKFLOW_CHAT, "Other workspace"));

        assertRefused(openWorkflowChatTabToolCallback.call("{\"threadId\":\"" + THREAD_ID + "\"}", context));
    }

    @Test
    void testRefusesAChatOfAnotherUser() throws Exception {
        stubChat(createChat(USER_ID + 1, WORKSPACE_ID, AiHubChatKind.WORKFLOW_CHAT, "Other user"));

        assertRefused(openWorkflowChatTabToolCallback.call("{\"threadId\":\"" + THREAD_ID + "\"}", context));
    }

    @Test
    void testRefusesAStandardChat() throws Exception {
        stubChat(createChat(USER_ID, WORKSPACE_ID, AiHubChatKind.STANDARD, "Standard chat"));

        assertRefused(openWorkflowChatTabToolCallback.call("{\"threadId\":\"" + THREAD_ID + "\"}", context));
    }

    private void assertRefused(String result) throws Exception {
        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("opened")).isFalse();
        assertThat(node.has("chatId")).isFalse();
        assertThat(node.get("error")
            .asText()).contains("No workflow chat with threadId " + THREAD_ID);
    }

    private void stubChat(AiHubChat aiHubChat) {
        when(aiHubChatService.findNotDeletedByThreadId(THREAD_ID)).thenReturn(Optional.of(aiHubChat));
    }

    private static AiHubChat createChat(long userId, long workspaceId, AiHubChatKind aiHubChatKind, String title) {
        AiHubChat aiHubChat = new AiHubChat(userId);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setKind(aiHubChatKind);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setTitle(title);
        aiHubChat.setWorkspaceId(workspaceId);

        return aiHubChat;
    }

    private static ToolContext contextFor(long workspaceId, long userId) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .userId(userId)
            .conversationId("hub-thread")
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }
}
