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
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.exception.NotFoundException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OpenResourceTabToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(OpenResourceTabToolCallback.class);

    private static final String INPUT_SCHEMA = """
        {\
            "type": "object",\
            "properties": {\
                "%s": {"type": "string", "description": "%s id"},\
                "name": {"type": "string", "description": "Display name for the tab"}\
            },\
            "required": ["%s", "name"]\
        }""";

    private final @Nullable ToolArtifactRecorder artifactRecorder;
    private final JsonMapper jsonMapper = new JsonMapper();
    private final ResourceTab resourceTab;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OpenResourceTabToolCallback(ResourceTab resourceTab, @Nullable ToolArtifactRecorder artifactRecorder) {
        this.artifactRecorder = artifactRecorder;
        this.resourceTab = resourceTab;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        String idName = resourceTab.idName();

        return ToolDefinition.builder()
            .name(resourceTab.toolName())
            .description(resourceTab.description())
            .inputSchema(INPUT_SCHEMA.formatted(idName, resourceTab.label(), idName))
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            Map<String, String> input = jsonMapper.readValue(toolInput, new TypeReference<>() {});

            String idName = resourceTab.idName();

            String id = input.get(idName);
            String name = input.get("name");

            if (StringUtils.isBlank(id)) {
                return toolError(idName + " is required");
            }

            if (StringUtils.isBlank(name)) {
                return toolError("name is required");
            }

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return toolError("Workspace context unavailable - open this chat from a workspace.");
            }

            if (!NumberUtils.isDigits(id)) {
                return toolError(idName + " must be a number, not '" + id + "'");
            }

            if (resourceTab.developmentOnly() && !DevelopmentTabUtils.isDevelopment(invocationContext)) {
                return toolError(DevelopmentTabUtils.getDevelopmentOnlyMessage(resourceTab.label() + "s"));
            }

            if (!isVisible(id, workspaceId, invocationContext.resolveEnvironmentOrDefault())) {
                return toolError(resourceTab.label() + " " + id + " was not found. Check the id.");
            }

            recordArtifact(invocationContext, id, name);

            return writeResult(idName, id, name);
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                jsonMapper, OpenResourceTabToolCallback.class, resourceTab.toolName(), exception);
        }
    }

    private boolean isVisible(String id, long workspaceId, long environmentId) {
        ResourceLookup resourceLookup = resourceTab.resourceLookup();

        try {
            return resourceLookup.exists(Long.parseLong(id), workspaceId, environmentId);
        } catch (AccessDeniedException | AssetFileNotFoundException | NoSuchElementException
            | NotFoundException exception) {

            log.warn("{}: {} {} is not available", resourceTab.toolName(), resourceTab.label(), id, exception);

            return false;
        }
    }

    private void recordArtifact(AgentToolInvocationContext invocationContext, String id, String name) {
        String threadId = invocationContext.conversationId();

        if (artifactRecorder == null || threadId == null) {
            return;
        }

        AiHubChatArtifactType artifactType = resourceTab.artifactType();

        artifactRecorder.recordReference(threadId, invocationContext.userId(), artifactType.name(), id, name);
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    private String writeResult(String idName, String id, String name) {
        Map<String, Object> result = new LinkedHashMap<>();

        result.put("opened", true);
        result.put(idName, id);
        result.put("name", name);

        return jsonMapper.writeValueAsString(result);
    }

    @FunctionalInterface
    public interface ResourceLookup {

        boolean exists(long id, long workspaceId, long environmentId);
    }

    public record ResourceTab(
        String toolName, String idName, String label, String description, AiHubChatArtifactType artifactType,
        ResourceLookup resourceLookup, boolean developmentOnly) {

        public ResourceTab(
            String toolName, String idName, String label, String description, AiHubChatArtifactType artifactType,
            ResourceLookup resourceLookup) {

            this(toolName, idName, label, description, artifactType, resourceLookup, false);
        }
    }
}
