/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.apiconnector;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
abstract class AbstractApiConnectorToolCallback<I> implements ToolCallback {

    private final Class<I> inputClass;
    private final ToolDefinition toolDefinition;

    AbstractApiConnectorToolCallback(String name, String description, String inputSchema, Class<I> inputClass) {
        this.inputClass = inputClass;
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
            I input = JsonUtils.read(toolInput, inputClass);

            return JsonUtils.write(execute(input));
        } catch (JacksonException exception) {
            return ToolErrors.toolError("Invalid tool input: " + exception.getOriginalMessage());
        } catch (AccessDeniedException exception) {
            return ToolErrors.toolError(
                "Only an administrator can create or change API connectors. Ask an administrator to do it.");
        } catch (IllegalArgumentException | ConfigurationException exception) {
            return ToolErrors.toolError(String.valueOf(exception.getMessage()));
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(getClass(), toolDefinition.name(), exception);
        }
    }

    protected abstract Object execute(I input);

    protected static <T> T requireValue(@Nullable T value, String name) {
        if (value == null || (value instanceof String string && StringUtils.isBlank(string))) {
            throw new IllegalArgumentException(name + " is required");
        }

        return value;
    }
}
