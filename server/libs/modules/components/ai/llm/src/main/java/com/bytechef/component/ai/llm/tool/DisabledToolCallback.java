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

package com.bytechef.component.ai.llm.tool;

import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;

/**
 * @author Ivica Cardic
 */
class DisabledToolCallback implements ToolCallback {

    private static final String INPUT_SCHEMA = "{\"type\": \"object\", \"properties\": {}}";

    private final ComponentDisabledException componentDisabledException;
    private final ToolDefinition toolDefinition;

    DisabledToolCallback(String toolName, ComponentDisabledException componentDisabledException) {
        this.componentDisabledException = componentDisabledException;
        this.toolDefinition = ToolDefinition.builder()
            .name(toolName)
            .description(componentDisabledException.getMessage())
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public String call(String toolInput) {
        throw new ToolExecutionException(toolDefinition, componentDisabledException);
    }
}
