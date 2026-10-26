/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OpenAiAgentTabToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(OpenAiAgentTabToolCallback.class);

    private static final String DESCRIPTION = """
        Open an AI Agent in the AI Hub resource panel so the user can see and edit its configuration.
        Call this after creating an agent or when referring to an existing one. Use the id returned from
        createAiAgent, listAiAgents or getAiAgent - never invent agent IDs.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "aiAgentId": {"type": "string", "description": "AI Agent id"},
                "name": {"type": "string", "description": "Display name for the tab"}
            },
            "required": ["aiAgentId", "name"]
        }""";

    private final AiAgentFacade aiAgentFacade;
    private final @Nullable ToolArtifactRecorder artifactRecorder;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OpenAiAgentTabToolCallback(AiAgentFacade aiAgentFacade, @Nullable ToolArtifactRecorder artifactRecorder) {
        this.aiAgentFacade = aiAgentFacade;
        this.artifactRecorder = artifactRecorder;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name("openAiAgentTab")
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
            OpenAiAgentTabInput input = jsonMapper.readValue(toolInput, OpenAiAgentTabInput.class);

            if (StringUtils.isBlank(input.aiAgentId())) {
                return toolError("aiAgentId is required");
            }

            if (StringUtils.isBlank(input.name())) {
                return toolError("name is required");
            }

            if (!isVisible(input.aiAgentId())) {
                return toolError("AI Agent " + input.aiAgentId() + " was not found. Check the agent id.");
            }

            recordArtifact(toolContext, input);

            return writeResult(new OpenAiAgentTabOutput(true, input.aiAgentId(), input.name()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                jsonMapper, OpenAiAgentTabToolCallback.class, "openAiAgentTab", exception);
        }
    }

    private boolean isVisible(String aiAgentId) {
        try {
            aiAgentFacade.getAgent(Long.parseLong(aiAgentId));

            return true;
        } catch (AccessDeniedException | IllegalArgumentException exception) {
            return false;
        }
    }

    private void recordArtifact(@Nullable ToolContext toolContext, OpenAiAgentTabInput input) {
        if (artifactRecorder == null) {
            return;
        }

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null) {
            return;
        }

        String threadId = invocationContext.conversationId();

        if (threadId == null) {
            return;
        }

        AiHubChatArtifactType aiHubChatArtifactType = AiHubChatArtifactType.AI_AGENT;

        try {
            artifactRecorder.recordReference(
                threadId, invocationContext.userId(), aiHubChatArtifactType.name(), input.aiAgentId(), input.name());
        } catch (RuntimeException exception) {
            log.warn(
                "Failed to record AI Agent artifact for openAiAgentTab (aiAgentId={})", input.aiAgentId(), exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record OpenAiAgentTabInput(String aiAgentId, String name) {
    }

    public record OpenAiAgentTabOutput(boolean opened, String aiAgentId, String name) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, OpenAiAgentTabToolCallback.class, "openAiAgentTab", exception);
        }
    }
}
