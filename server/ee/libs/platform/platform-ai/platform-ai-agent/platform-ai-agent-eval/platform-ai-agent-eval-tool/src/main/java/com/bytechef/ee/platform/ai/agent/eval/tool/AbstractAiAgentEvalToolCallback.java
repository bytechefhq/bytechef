/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.commons.util.JsonUtils;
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
public abstract class AbstractAiAgentEvalToolCallback<I> implements ToolCallback {

    private final String description;
    private final String inputSchema;
    private final Class<I> inputType;
    private final String name;

    protected AbstractAiAgentEvalToolCallback(
        String name, String description, String inputSchema, Class<I> inputType) {

        this.name = name;
        this.description = description;
        this.inputSchema = inputSchema;
        this.inputType = inputType;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(name)
            .description(description)
            .inputSchema(inputSchema)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            I input = JsonUtils.read(StringUtils.isBlank(toolInput) ? "{}" : toolInput, inputType);

            return JsonUtils.write(execute(input, toolContext));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (AccessDeniedException exception) {
            return ToolErrors.toolError(
                "Access denied: the current user cannot " + (isWrite() ? "edit" : "view")
                    + " the evaluations of this workflow");
        } catch (IllegalArgumentException | UnknownEnvironmentException exception) {
            return ToolErrors.toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(getClass(), name, exception);
        }
    }

    protected abstract Object execute(I input, @Nullable ToolContext toolContext);

    protected boolean isWrite() {
        return true;
    }

    protected static String requireText(@Nullable String value, String fieldName) {
        if (StringUtils.isBlank(value)) {
            throw new IllegalArgumentException(fieldName + " is required");
        }

        return value;
    }

    protected static long requireId(@Nullable Long value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException(fieldName + " is required");
        }

        return value;
    }
}
