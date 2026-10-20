/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CreateWorkflowChatToolCallback implements ToolCallback {

    private static final String DESCRIPTION = """
        Create a workflow chat for a workflow returned by listChatWorkflows. Use this when the
        user asks to start chatting with a workflow by name (e.g. "open a chat with my customer support
        workflow"). Each call creates a fresh chat; past chats with the same workflow remain
        in the chats list. Returns {threadId, chatId, title} so you can pass threadId to
        openWorkflowChatTab to surface the new chat in the AI Hub. Always call
        listChatWorkflows first to obtain a real workflowExecutionTriggerId; never invent one.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "workflowExecutionTriggerId": {
                        "type": "string",
                        "description": "The workflowExecutionTriggerId from listChatWorkflows. NOT the workflow id."
                    },
                    "title": {
                        "type": "string",
                        "description": "Optional initial title for the chat row in the sidebar. Use a short human-readable label like the workflow name."
                    }
                },
                "required": ["workflowExecutionTriggerId"]
            }""";

    private static final String WORKSPACE_CONTEXT_UNAVAILABLE =
        "Workspace context unavailable. Open this chat from the AI Hub of a workspace.";

    private final AiHubChatService aiHubChatService;
    private final JsonMapper jsonMapper = new JsonMapper();
    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateWorkflowChatToolCallback(
        AiHubChatService aiHubChatService, ProjectDeploymentFacade projectDeploymentFacade) {

        this.aiHubChatService = aiHubChatService;
        this.projectDeploymentFacade = projectDeploymentFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name("createWorkflowChat")
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            CreateWorkflowChatInput input = jsonMapper.readValue(toolInput, CreateWorkflowChatInput.class);

            String workflowExecutionTriggerId = input.workflowExecutionTriggerId();

            if (workflowExecutionTriggerId == null || workflowExecutionTriggerId.isBlank()) {
                return toolError("workflowExecutionTriggerId is required");
            }

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            if (invocationContext == null) {
                return toolError(WORKSPACE_CONTEXT_UNAVAILABLE);
            }

            Long workspaceId = invocationContext.workspaceId();
            Long userId = invocationContext.userId();

            if (workspaceId == null || userId == null) {
                return toolError(WORKSPACE_CONTEXT_UNAVAILABLE);
            }

            Optional<ProjectDeploymentFacade.ChatWorkflow> chatWorkflow =
                projectDeploymentFacade.findWorkspaceChatWorkflow(workspaceId, workflowExecutionTriggerId);

            if (chatWorkflow.isEmpty()) {
                return toolError(
                    workflowExecutionTriggerId + " is not a chat workflow of this workspace. Call " +
                        "listChatWorkflows and use a workflowExecutionTriggerId it returned.");
            }

            int environment = invocationContext.resolveEnvironmentOrDefault();

            AiHubChat aiHubChat = aiHubChatService.createWorkflowChat(
                workspaceId, userId, environment, workflowExecutionTriggerId, input.title());

            return writeResult(
                new CreateWorkflowChatOutput(aiHubChat.getThreadId(), aiHubChat.getId(), aiHubChat.getTitle()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                jsonMapper, CreateWorkflowChatToolCallback.class, "createWorkflowChat", exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record CreateWorkflowChatInput(String workflowExecutionTriggerId, @Nullable String title) {
    }

    public record CreateWorkflowChatOutput(String threadId, long chatId, @Nullable String title) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, CreateWorkflowChatToolCallback.class, "createWorkflowChat",
                exception);
        }
    }
}
