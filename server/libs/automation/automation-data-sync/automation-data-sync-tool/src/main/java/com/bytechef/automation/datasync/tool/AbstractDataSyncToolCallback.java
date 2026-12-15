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
import com.bytechef.exception.AbstractException;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
abstract class AbstractDataSyncToolCallback<I> implements ToolCallback {

    private final Class<I> inputClass;
    private final JsonMapper jsonMapper = new JsonMapper();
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
        try {
            I input = jsonMapper.readValue(toolInput, inputClass);

            if (input == null) {
                return ToolErrors.toolError(jsonMapper, "Invalid input: expected a JSON object");
            }

            return jsonMapper.writeValueAsString(execute(input, toolContext));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | AbstractException exception) {
            return ToolErrors.toolError(jsonMapper, ToolErrors.toUserFacingDetail(exception));
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, getClass(), toolDefinition.name(), exception);
        }
    }
}
