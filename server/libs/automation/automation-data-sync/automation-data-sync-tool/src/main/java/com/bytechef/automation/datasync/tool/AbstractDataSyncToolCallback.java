/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.datasync.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.commons.util.ThrowableUtils;
import java.util.NoSuchElementException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
abstract class AbstractDataSyncToolCallback<I> implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(AbstractDataSyncToolCallback.class);

    private final Class<I> inputClass;
    private final JsonMapper jsonMapper = JsonMapper.builder()
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build();
    private final ToolDefinition toolDefinition;

    protected AbstractDataSyncToolCallback(
        String toolName, String description, String inputSchema, Class<I> inputClass) {

        this.inputClass = inputClass;
        this.toolDefinition = ToolDefinition.builder()
            .name(toolName)
            .description(description)
            .inputSchema(inputSchema)
            .build();
    }

    protected abstract Object execute(I input, @Nullable ToolContext toolContext);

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
        I input;

        try {
            input = jsonMapper.readValue(toolInput, inputClass);
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        }

        if (input == null) {
            return ToolErrors.toolError(jsonMapper, "Invalid input: expected a JSON object");
        }

        Object result;

        try {
            result = execute(input, toolContext);
        } catch (RuntimeException exception) {
            return toErrorResult(exception);
        }

        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            log.error(
                "{} finished, but its result could not be written", toolDefinition.name(),
                ThrowableUtils.withoutMessages(exception));

            return ToolErrors.toolError(
                jsonMapper,
                toolDefinition.name() + " finished, but its result could not be returned. Check the current state " +
                    "with listDataSyncs or getDataSync before calling it again.");
        }
    }

    private String toErrorResult(RuntimeException exception) {
        String message = exception.getMessage();

        if (exception instanceof AuthorizationDeniedException) {
            return ToolErrors.toolError(
                jsonMapper, toolDefinition.name() + " was refused: the current user has no permission for it");
        }

        if (exception instanceof AccessDeniedException && message != null) {
            return ToolErrors.toolError(jsonMapper, message);
        }

        if (exception instanceof NoSuchElementException && message != null) {
            log.warn("{} failed", toolDefinition.name(), ThrowableUtils.withoutMessages(exception));

            return ToolErrors.toolError(jsonMapper, message);
        }

        String detail = ToolErrors.toUserFacingDetail(exception);

        if (detail.equals(message)) {
            return ToolErrors.toolError(jsonMapper, message);
        }

        return ToolErrors.runtimeFailure(jsonMapper, getClass(), toolDefinition.name(), exception);
    }
}
