/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.ChatWorkflow;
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
class CreateWorkflowChatToolCallbackTest {

    private static final long WORKSPACE_ID = 1L;
    private static final long USER_ID = 3L;

    private final JsonMapper jsonMapper = new JsonMapper();

    private AiHubChatService aiHubChatService;
    private ProjectDeploymentFacade projectDeploymentFacade;
    private CreateWorkflowChatToolCallback createWorkflowChatToolCallback;
    private ToolContext context;

    @BeforeEach
    void beforeEach() {
        aiHubChatService = mock(AiHubChatService.class);
        projectDeploymentFacade = mock(ProjectDeploymentFacade.class);

        createWorkflowChatToolCallback = new CreateWorkflowChatToolCallback(aiHubChatService, projectDeploymentFacade);
        context = contextFor(WORKSPACE_ID, USER_ID, null);

        when(projectDeploymentFacade.findWorkspaceChatWorkflow(WORKSPACE_ID, "abc"))
            .thenReturn(Optional.of(listedChatWorkflow("abc")));
    }

    @Test
    void testToolDefinitionExposesNameAndSchema() {
        ToolDefinition definition = createWorkflowChatToolCallback.getToolDefinition();

        assertThat(definition.name()).isEqualTo("createWorkflowChat");
        assertThat(definition.description()).isNotBlank();
        assertThat(definition.inputSchema()).contains("workflowExecutionTriggerId");
        assertThat(definition.inputSchema()).doesNotContain("projectDeploymentId");
    }

    @Test
    void testRejectsMissingWorkflowExecutionTriggerId() throws Exception {
        JsonNode node = jsonMapper.readTree(createWorkflowChatToolCallback.call("{\"title\":\"Support\"}", context));

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("workflowExecutionTriggerId");
    }

    @Test
    void testRejectsMissingWorkspaceContext() throws Exception {
        JsonNode node = jsonMapper.readTree(
            createWorkflowChatToolCallback.call("{\"workflowExecutionTriggerId\":\"abc\"}", null));

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("Workspace context unavailable");

        verifyNoInteractions(aiHubChatService, projectDeploymentFacade);
    }

    @Test
    void testCreateWorkflowChatRefusesAnUnknownWorkflow() throws Exception {
        when(projectDeploymentFacade.findWorkspaceChatWorkflow(WORKSPACE_ID, "exec-x")).thenReturn(Optional.empty());

        String result = createWorkflowChatToolCallback.call("{\"workflowExecutionTriggerId\":\"exec-x\"}",
            context);

        assertThat(result).contains("not a chat workflow");
        assertThat(jsonMapper.readTree(result)
            .has("error")).isTrue();

        verifyNoInteractions(aiHubChatService);
    }

    @Test
    void testCreatesChatAndReturnsThreadId() throws Exception {
        when(aiHubChatService.createWorkflowChat(anyLong(), anyLong(), anyInt(), anyString(), isNull()))
            .thenReturn(createChat(101L, "00000000-0000-0000-0000-00000000abc3", "Support bot"));

        JsonNode node = jsonMapper.readTree(
            createWorkflowChatToolCallback.call("{\"workflowExecutionTriggerId\":\"abc\"}", context));

        assertThat(node.get("threadId")
            .asText()).isEqualTo("00000000-0000-0000-0000-00000000abc3");
        assertThat(node.get("chatId")
            .asLong()).isEqualTo(101L);
        assertThat(node.get("title")
            .asText()).isEqualTo("Support bot");

        verify(aiHubChatService).createWorkflowChat(eq(WORKSPACE_ID), eq(USER_ID), eq(0), eq("abc"), isNull());
    }

    @Test
    void testCreatesChatInTheTurnEnvironment() {
        when(aiHubChatService.createWorkflowChat(anyLong(), anyLong(), anyInt(), anyString(), isNull()))
            .thenReturn(createChat(101L, "thread", null));

        createWorkflowChatToolCallback.call(
            "{\"workflowExecutionTriggerId\":\"abc\"}",
            contextFor(WORKSPACE_ID, USER_ID, 2L));

        verify(aiHubChatService).createWorkflowChat(eq(WORKSPACE_ID), eq(USER_ID), eq(2), eq("abc"), isNull());
    }

    @Test
    void testPropagatesTitleArgument() {
        when(aiHubChatService.createWorkflowChat(anyLong(), anyLong(), anyInt(), anyString(), eq("My Title")))
            .thenReturn(createChat(1L, "thread", "My Title"));

        createWorkflowChatToolCallback.call(
            "{\"workflowExecutionTriggerId\":\"abc\",\"title\":\"My Title\"}", context);

        verify(aiHubChatService).createWorkflowChat(
            eq(WORKSPACE_ID), eq(USER_ID), anyInt(), eq("abc"), eq("My Title"));
    }

    private static ChatWorkflow listedChatWorkflow(String workflowExecutionId) {
        return new ChatWorkflow(1L, 100L, "Support", 5L, workflowExecutionId, "workflow-1", "Support bot");
    }

    private static AiHubChat createChat(long id, String threadId, String title) {
        AiHubChat aiHubChat = new AiHubChat(USER_ID);

        aiHubChat.setId(id);
        aiHubChat.setThreadId(threadId);
        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        aiHubChat.setTitle(title);

        return aiHubChat;
    }

    private static ToolContext contextFor(long workspaceId, long userId, Long environmentId) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .userId(userId)
            .environmentId(environmentId)
            .conversationId("thread-1")
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }
}
