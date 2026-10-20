/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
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
public class OpenWorkflowChatTabToolCallback implements ToolCallback {

    private static final String DESCRIPTION = """
        Navigate the user to a workflow chat. Call this AFTER createWorkflowChat to surface
        the new chat in the AI Hub sidebar, passing the threadId returned from createWorkflowChat.
        Never invent a threadId.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "threadId": {
                    "type": "string",
                    "description": "threadId from createWorkflowChat (a UUID)"
                },
                "title": {
                    "type": "string",
                    "description": "Optional display name for the tab/sidebar entry (defaults to existing title)"
                }
            },
            "required": ["threadId"]
        }""";

    private static final String CHAT_NOT_FOUND = "No workflow chat with threadId %s. Pass the threadId returned " +
        "from createWorkflowChat.";

    private static final String WORKSPACE_CONTEXT_UNAVAILABLE =
        "Workspace context unavailable. Open this chat from the AI Hub of a workspace.";

    private final AiHubChatService aiHubChatService;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OpenWorkflowChatTabToolCallback(AiHubChatService aiHubChatService) {
        this.aiHubChatService = aiHubChatService;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name("openWorkflowChatTab")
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
            OpenWorkflowChatTabInput input = jsonMapper.readValue(toolInput, OpenWorkflowChatTabInput.class);

            String threadId = input.threadId();

            if (threadId == null || threadId.isBlank()) {
                return toolError("threadId is required");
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

            Optional<AiHubChat> chatOptional = aiHubChatService.findNotDeletedByThreadId(threadId)
                .filter(aiHubChat -> isOpenable(aiHubChat, workspaceId, userId));

            if (chatOptional.isEmpty()) {
                return toolError(String.format(CHAT_NOT_FOUND, threadId));
            }

            AiHubChat aiHubChat = chatOptional.get();

            String title = input.title();

            if (title == null || title.isBlank()) {
                title = aiHubChat.getTitle();
            }

            return writeResult(
                new OpenWorkflowChatTabOutput(true, aiHubChat.getId(), aiHubChat.getThreadId(), title));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                jsonMapper, OpenWorkflowChatTabToolCallback.class, "openWorkflowChatTab", exception);
        }
    }

    private boolean isOpenable(AiHubChat aiHubChat, long workspaceId, long userId) {
        AiHubChatKind aiHubChatKind = aiHubChat.getKind();

        return aiHubChatKind.isWebhookBridged() && Objects.equals(aiHubChat.getWorkspaceId(), workspaceId)
            && aiHubChat.getUserId() == userId;
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record OpenWorkflowChatTabInput(String threadId, @Nullable String title) {
    }

    public record OpenWorkflowChatTabOutput(
        boolean opened, long chatId, String threadId, @Nullable String title) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, OpenWorkflowChatTabToolCallback.class, "openWorkflowChatTab",
                exception);
        }
    }
}
