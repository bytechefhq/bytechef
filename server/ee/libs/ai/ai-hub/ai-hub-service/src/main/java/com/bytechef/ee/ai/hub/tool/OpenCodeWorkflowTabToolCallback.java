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
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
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
public class OpenCodeWorkflowTabToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(OpenCodeWorkflowTabToolCallback.class);

    private static final String DESCRIPTION = """
        Open a code workflow in the AI Hub resource panel so the user can see it.
        Call this after the buildCodeWorkflow reports a built or changed code workflow, or when referring to
        an existing code workflow.
        Use the projectId, language, and name reported by buildCodeWorkflow - never invent code workflow
        project IDs.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "projectId": {"type": "string", "description": "Code workflow project id"},
                "language": {"type": "string", "description": "Code workflow language: JAVASCRIPT or PYTHON"},
                "name": {"type": "string", "description": "Display name for the tab"}
            },
            "required": ["projectId", "language", "name"]
        }""";

    private final @Nullable ToolArtifactRecorder artifactRecorder;
    private final JsonMapper jsonMapper = new JsonMapper();
    private final ProjectCodeWorkflowFacade projectCodeWorkflowFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OpenCodeWorkflowTabToolCallback(
        ProjectCodeWorkflowFacade projectCodeWorkflowFacade, @Nullable ToolArtifactRecorder artifactRecorder) {

        this.artifactRecorder = artifactRecorder;
        this.projectCodeWorkflowFacade = projectCodeWorkflowFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name("openCodeWorkflowTab")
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
            OpenCodeWorkflowTabInput input = jsonMapper.readValue(toolInput, OpenCodeWorkflowTabInput.class);

            if (StringUtils.isBlank(input.projectId())) {
                return toolError("projectId is required");
            }

            if (StringUtils.isBlank(input.language())) {
                return toolError("language is required");
            }

            if (StringUtils.isBlank(input.name())) {
                return toolError("name is required");
            }

            if (!isVisible(input.projectId(), toolContext)) {
                return toolError(
                    "Code workflow project " + input.projectId() + " was not found. Check the project id.");
            }

            recordArtifact(toolContext, input);

            return jsonMapper.writeValueAsString(
                new OpenCodeWorkflowTabOutput(true, input.projectId(), input.language(), input.name()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                jsonMapper, OpenCodeWorkflowTabToolCallback.class, "openCodeWorkflowTab", exception);
        }
    }

    private boolean isVisible(String projectId, @Nullable ToolContext toolContext) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

        if (workspaceId == null) {
            return false;
        }

        try {
            long id = Long.parseLong(projectId);

            List<Project> codeWorkflowProjects = projectCodeWorkflowFacade.getCodeWorkflowProjects();

            return codeWorkflowProjects.stream()
                .anyMatch(project -> Objects.equals(project.getId(), id) &&
                    Objects.equals(project.getWorkspaceId(), workspaceId));
        } catch (AccessDeniedException | IllegalArgumentException exception) {
            return false;
        }
    }

    private void recordArtifact(@Nullable ToolContext toolContext, OpenCodeWorkflowTabInput input) {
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

        AiHubChatArtifactType aiHubChatArtifactType = AiHubChatArtifactType.CODE_WORKFLOW;

        try {
            artifactRecorder.recordReference(
                threadId, invocationContext.userId(), aiHubChatArtifactType.name(),
                input.projectId(), input.name());
        } catch (RuntimeException exception) {
            log.warn(
                "Failed to record code workflow artifact for openCodeWorkflowTab (projectId={})",
                input.projectId(), exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record OpenCodeWorkflowTabInput(String projectId, String language, String name) {
    }

    public record OpenCodeWorkflowTabOutput(boolean opened, String projectId, String language, String name) {
    }
}
