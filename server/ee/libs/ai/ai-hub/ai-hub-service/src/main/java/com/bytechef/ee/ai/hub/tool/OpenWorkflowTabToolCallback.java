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
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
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
public class OpenWorkflowTabToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(OpenWorkflowTabToolCallback.class);

    private static final String DESCRIPTION = """
        Open a workflow in the AI Hub resource panel so the user can see it.
        Works only in the Development environment.
        Call this after creating a workflow or when referring to an existing workflow.
        Use the workflowId, projectId, and projectWorkflowId returned from createWorkflow or
        listWorkflows - never invent workflow IDs, project IDs, or projectWorkflowIds.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "workflowId": {"type": "string", "description": "Workflow id"},
                "projectId": {"type": "string", "description": "Project id that owns the workflow"},
                "projectWorkflowId": {"type": "number", "description": "Project workflow id (from listWorkflows)"},
                "name": {"type": "string", "description": "Display name for the tab"}
            },
            "required": ["workflowId", "projectId", "projectWorkflowId", "name"]
        }""";

    private final JsonMapper jsonMapper = new JsonMapper();
    private final ProjectWorkflowFacade projectWorkflowFacade;
    private final @Nullable ToolArtifactRecorder artifactRecorder;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OpenWorkflowTabToolCallback(
        ProjectWorkflowFacade projectWorkflowFacade, @Nullable ToolArtifactRecorder artifactRecorder) {

        this.projectWorkflowFacade = projectWorkflowFacade;
        this.artifactRecorder = artifactRecorder;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name("openWorkflowTab")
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
        if (!DevelopmentTabUtils.isDevelopment(AgentToolInvocationContext.fromToolContext(toolContext))) {
            return toolError(DevelopmentTabUtils.getDevelopmentOnlyMessage("Workflows"));
        }

        try {
            OpenWorkflowTabInput input = jsonMapper.readValue(toolInput, OpenWorkflowTabInput.class);

            if (StringUtils.isBlank(input.workflowId())) {
                return toolError("workflowId is required");
            }

            if (StringUtils.isBlank(input.projectId())) {
                return toolError("projectId is required");
            }

            if (input.projectWorkflowId() == null) {
                return toolError("projectWorkflowId is required");
            }

            if (StringUtils.isBlank(input.name())) {
                return toolError("name is required");
            }

            if (!isWorkflowInProject(input.workflowId(), input.projectId())) {
                return toolError("Workflow " + input.workflowId() + " was not found. Check the workflow id.");
            }

            recordArtifact(toolContext, input);

            return writeResult(
                new OpenWorkflowTabOutput(
                    true, input.workflowId(), input.projectId(), input.projectWorkflowId(), input.name()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                jsonMapper, OpenWorkflowTabToolCallback.class, "openWorkflowTab", exception);
        }
    }

    private void recordArtifact(@Nullable ToolContext toolContext, OpenWorkflowTabInput input) {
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

        long projectId;

        try {
            projectId = Long.parseLong(input.projectId());
        } catch (NumberFormatException exception) {
            log.warn(
                "openWorkflowTab projectId '{}' is not numeric; skipping artifact record (workflowId={})",
                input.projectId(), input.workflowId());

            return;
        }

        artifactRecorder.recordWorkflowReference(
            threadId, invocationContext.userId(), input.workflowId(), projectId,
            input.projectWorkflowId(), input.name());
    }

    private boolean isWorkflowInProject(String workflowId, String projectId) {
        try {
            long workflowProjectId = projectWorkflowFacade.getWorkflowProjectId(workflowId);

            return projectId.equals(String.valueOf(workflowProjectId));
        } catch (AccessDeniedException | IllegalArgumentException exception) {
            return false;
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record OpenWorkflowTabInput(String workflowId, String projectId, Long projectWorkflowId, String name) {
    }

    public record OpenWorkflowTabOutput(
        boolean opened, String workflowId, String projectId, Long projectWorkflowId, String name) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, OpenWorkflowTabToolCallback.class, "openWorkflowTab",
                exception);
        }
    }
}
