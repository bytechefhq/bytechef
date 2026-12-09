/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class EmbeddedAutomationScopedToolCallback implements ToolCallback {

    static final String PROJECT_ID_FIELD = "projectId";
    static final String WORKFLOW_ID_FIELD = "workflowId";

    private final AutomationProjectFacade automationProjectFacade;
    private final ToolCallback delegate;
    private final boolean projectIdParameterAdded;
    private final ToolDefinition toolDefinition;

    private EmbeddedAutomationScopedToolCallback(
        ToolCallback delegate, ToolDefinition toolDefinition, AutomationProjectFacade automationProjectFacade,
        boolean projectIdParameterAdded) {

        this.automationProjectFacade = automationProjectFacade;
        this.delegate = delegate;
        this.projectIdParameterAdded = projectIdParameterAdded;
        this.toolDefinition = toolDefinition;
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public static EmbeddedAutomationScopedToolCallback of(
        ToolCallback delegate, ToolDefinition toolDefinition, AutomationProjectFacade automationProjectFacade) {

        return new EmbeddedAutomationScopedToolCallback(delegate, toolDefinition, automationProjectFacade, false);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public static EmbeddedAutomationScopedToolCallback withProjectIdParameter(
        ToolCallback delegate, AutomationProjectFacade automationProjectFacade) {

        ToolDefinition delegateToolDefinition = delegate.getToolDefinition();

        ToolDefinition toolDefinition = ToolDefinition.builder()
            .name(delegateToolDefinition.name())
            .description(delegateToolDefinition.description())
            .inputSchema(addProjectIdParameter(delegateToolDefinition.inputSchema()))
            .build();

        return new EmbeddedAutomationScopedToolCallback(delegate, toolDefinition, automationProjectFacade, true);
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        ObjectNode inputNode;

        try {
            inputNode = readInputObject(toolInput);
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        }

        if (inputNode == null) {
            return ToolErrors.toolError("Invalid tool input: expected a JSON object");
        }

        long projectId;

        try {
            projectId = resolveProjectId(inputNode);
        } catch (IllegalArgumentException exception) {
            return ToolErrors.toolError(exception.getMessage());
        } catch (AccessDeniedException accessDeniedException) {
            return ToolErrors.toolError("Embedded automations can be changed only by a tenant admin.");
        }

        if (projectIdParameterAdded) {
            inputNode.remove(PROJECT_ID_FIELD);
        }

        Map<String, Object> context = new HashMap<>();

        if (toolContext != null) {
            context.putAll(toolContext.getContext());
        }

        context.put(ScopedToolContextKeys.TOOL_CONTEXT_PROJECT_OWNER_KEY,
            ProjectOwner.EMBEDDED_AUTOMATION_PROJECT.name());
        context.put(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, projectId);

        return delegate.call(JsonUtils.write(inputNode), new ToolContext(context));
    }

    private long resolveProjectId(ObjectNode inputNode) {
        JsonNode workflowIdNode = inputNode.get(WORKFLOW_ID_FIELD);

        if (workflowIdNode != null && !workflowIdNode.isNull() && !workflowIdNode.isString()) {
            throw new IllegalArgumentException("workflowId must be a string.");
        }

        String workflowId = workflowIdNode == null || workflowIdNode.isNull() ? null : workflowIdNode.asString();

        if (StringUtils.isNotBlank(workflowId)) {
            try {
                return automationProjectFacade.getProjectWorkflowProjectId(workflowId);
            } catch (IllegalArgumentException | NoSuchElementException exception) {
                throw new IllegalArgumentException(
                    "Embedded automation workflow " + workflowId + " was not found or you do not have access to it.",
                    exception);
            }
        }

        JsonNode projectIdNode = inputNode.get(PROJECT_ID_FIELD);

        if (projectIdNode == null || !projectIdNode.isIntegralNumber() || !projectIdNode.canConvertToLong()) {
            throw new IllegalArgumentException(
                "Supply the projectId of an Embedded automation (from listEmbeddedAutomations).");
        }

        long projectId = projectIdNode.asLong();

        try {
            automationProjectFacade.getProject(projectId);
        } catch (IllegalArgumentException | NoSuchElementException exception) {
            throw new IllegalArgumentException(
                "Embedded automation " + projectId + " was not found or you do not have access to it.", exception);
        }

        return projectId;
    }

    private static @Nullable ObjectNode readInputObject(@Nullable String toolInput) {
        if (toolInput == null || toolInput.isBlank()) {
            return JsonUtils.createObjectNode();
        }

        JsonNode node = JsonUtils.readTree(toolInput);

        return node.isObject() ? (ObjectNode) node : null;
    }

    private static String addProjectIdParameter(String inputSchema) {
        JsonNode schemaNode = JsonUtils.readTree(inputSchema);

        if (!schemaNode.isObject()) {
            return inputSchema;
        }

        ObjectNode schemaObjectNode = (ObjectNode) schemaNode;

        JsonNode propertiesNode = schemaObjectNode.get("properties");

        ObjectNode propertiesObjectNode = propertiesNode != null && propertiesNode.isObject()
            ? (ObjectNode) propertiesNode : schemaObjectNode.putObject("properties");

        propertiesObjectNode.putObject(PROJECT_ID_FIELD)
            .put("type", "integer")
            .put("description",
                "The ID of the Embedded automation (from listEmbeddedAutomations) whose workflows the agent may read "
                    + "and change.");

        JsonNode requiredNode = schemaObjectNode.get("required");

        ArrayNode requiredArrayNode = requiredNode != null && requiredNode.isArray()
            ? (ArrayNode) requiredNode : schemaObjectNode.putArray("required");

        requiredArrayNode.add(PROJECT_ID_FIELD);

        return JsonUtils.write(schemaObjectNode);
    }
}
