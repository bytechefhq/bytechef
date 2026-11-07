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

package com.bytechef.automation.configuration.tool.config;

import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
final class CopilotToolCallbacks {

    static final Set<String> IRREVERSIBLE_TOOL_NAMES = Set.of(
        "deleteProject", "deleteProjectDeployment", "deleteWorkflow", "promoteWorkflow", "publishProject",
        "rollbackProjectDeployment");

    private CopilotToolCallbacks() {
    }

    static List<ToolCallback> withoutIrreversibleTools(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .filter(toolCallback -> !isIrreversible(toolCallback))
            .toList();
    }

    private static boolean isIrreversible(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return IRREVERSIBLE_TOOL_NAMES.contains(toolDefinition.name());
    }
}
