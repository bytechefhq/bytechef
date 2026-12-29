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

package com.bytechef.platform.ai.guardrails;

import com.bytechef.commons.util.JsonUtils;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
final class ToolInputCheckingToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final List<WorkspaceGuardrails> workspaceGuardrails;

    ToolInputCheckingToolCallback(ToolCallback delegate, List<WorkspaceGuardrails> workspaceGuardrails) {
        this.delegate = delegate;
        this.workspaceGuardrails = workspaceGuardrails;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, () -> delegate.call(toolInput));
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        return call(toolInput, () -> delegate.call(toolInput, toolContext));
    }

    private String call(String toolInput, Supplier<String> toolCall) {
        for (WorkspaceGuardrails curWorkspaceGuardrails : workspaceGuardrails) {
            Optional<String> refusal = curWorkspaceGuardrails.checkToolInput(toolInput);

            if (refusal.isPresent()) {
                return JsonUtils.write(Map.of("error", refusal.get()));
            }
        }

        return toolCall.get();
    }
}
