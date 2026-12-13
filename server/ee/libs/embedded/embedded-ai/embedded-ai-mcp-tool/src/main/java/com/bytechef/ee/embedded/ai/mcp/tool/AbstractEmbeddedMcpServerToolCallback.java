/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.context.ToolEnvironmentContext;
import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
abstract class AbstractEmbeddedMcpServerToolCallback implements ToolCallback {

    static final String MCP_SERVER_ID = "mcpServerId";

    private final EmbeddedMcpServerFacade embeddedMcpServerFacade;
    private final ToolDefinition toolDefinition;

    AbstractEmbeddedMcpServerToolCallback(
        String name, String description, String inputSchema, EmbeddedMcpServerFacade embeddedMcpServerFacade) {

        this.embeddedMcpServerFacade = embeddedMcpServerFacade;
        this.toolDefinition = ToolDefinition.builder()
            .name(name)
            .description(description)
            .inputSchema(inputSchema)
            .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            ObjectNode inputNode = readInputObject(toolInput);

            if (inputNode == null) {
                return ToolErrors.toolError("Invalid tool input: expected a JSON object");
            }

            Long mcpServerId = readLong(inputNode, MCP_SERVER_ID);

            if (mcpServerId == null) {
                return ToolErrors.toolError(
                    "mcpServerId is required: the id of the Embedded MCP server this chat was opened for.");
            }

            long environmentId = ToolEnvironmentContext.resolveEnvironmentId(null, toolContext);

            McpServer mcpServer = fetchEmbeddedMcpServer(mcpServerId, environmentId);

            if (mcpServer == null) {
                Environment environment = Environment.values()[Math.toIntExact(environmentId)];

                return ToolErrors.toolError(
                    "Embedded MCP server " + mcpServerId + " was not found in the " + environment.name() +
                        " environment.");
            }

            return JsonUtils.write(execute(mcpServer, inputNode));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (UnknownEnvironmentException exception) {
            return ToolErrors.toolError(StringUtils.defaultString(exception.getMessage()));
        } catch (AccessDeniedException exception) {
            return ToolErrors.toolError("Embedded MCP servers can be read and changed only by a tenant admin.");
        } catch (IllegalArgumentException | NoSuchElementException exception) {
            String message = exception.getMessage();

            return ToolErrors.toolError(
                StringUtils.isBlank(message) ? toolDefinition.name() + " failed: invalid request" : message);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(getClass(), toolDefinition.name(), exception);
        }
    }

    protected abstract Object execute(McpServer mcpServer, ObjectNode inputNode);

    static @Nullable Long readLong(ObjectNode inputNode, String fieldName) {
        JsonNode fieldNode = inputNode.get(fieldName);

        if (fieldNode == null || fieldNode.isNull()) {
            return null;
        }

        if (fieldNode.isIntegralNumber() && fieldNode.canConvertToLong()) {
            return fieldNode.asLong();
        }

        if (fieldNode.isString()) {
            String value = StringUtils.trimToNull(fieldNode.asString());

            if (value == null) {
                return null;
            }

            try {
                return Long.parseLong(value);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(fieldName + " must be a numeric id.", exception);
            }
        }

        throw new IllegalArgumentException(fieldName + " must be a numeric id.");
    }

    static long requireLong(ObjectNode inputNode, String fieldName) {
        Long value = readLong(inputNode, fieldName);

        if (value == null) {
            throw new IllegalArgumentException(fieldName + " is required.");
        }

        return value;
    }

    static @Nullable Boolean readBoolean(ObjectNode inputNode, String fieldName) {
        JsonNode fieldNode = inputNode.get(fieldName);

        if (fieldNode == null || fieldNode.isNull()) {
            return null;
        }

        if (!fieldNode.isBoolean()) {
            throw new IllegalArgumentException(fieldName + " must be true or false.");
        }

        return fieldNode.asBoolean();
    }

    static @Nullable String readString(ObjectNode inputNode, String fieldName) {
        JsonNode fieldNode = inputNode.get(fieldName);

        if (fieldNode == null || fieldNode.isNull()) {
            return null;
        }

        if (!fieldNode.isString()) {
            throw new IllegalArgumentException(fieldName + " must be a string.");
        }

        return fieldNode.asString();
    }

    static List<String> requireStringList(ObjectNode inputNode, String fieldName) {
        JsonNode fieldNode = inputNode.get(fieldName);

        if (fieldNode == null || !fieldNode.isArray() || fieldNode.isEmpty()) {
            throw new IllegalArgumentException(fieldName + " must be a non-empty list of strings.");
        }

        List<String> values = new ArrayList<>();

        for (JsonNode elementNode : fieldNode) {
            String value = elementNode.isString() ? StringUtils.trimToNull(elementNode.asString()) : null;

            if (value == null) {
                throw new IllegalArgumentException(fieldName + " must be a non-empty list of strings.");
            }

            values.add(value);
        }

        return values;
    }

    private @Nullable McpServer fetchEmbeddedMcpServer(long mcpServerId, long environmentId) {
        List<McpServer> mcpServers = embeddedMcpServerFacade.getEmbeddedMcpServers();

        for (McpServer mcpServer : mcpServers) {
            if (Objects.equals(mcpServer.getId(), mcpServerId)) {
                return mcpServer.getEnvironmentId() == environmentId ? mcpServer : null;
            }
        }

        return null;
    }

    private static @Nullable ObjectNode readInputObject(@Nullable String toolInput) {
        if (StringUtils.isBlank(toolInput)) {
            return JsonUtils.createObjectNode();
        }

        JsonNode node = JsonUtils.readTree(toolInput);

        return node.isObject() ? (ObjectNode) node : null;
    }
}
