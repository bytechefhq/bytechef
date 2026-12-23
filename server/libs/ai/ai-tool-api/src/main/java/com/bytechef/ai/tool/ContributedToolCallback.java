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

package com.bytechef.ai.tool;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
public record ContributedToolCallback(
    ToolCallback toolCallback, boolean pinned, boolean approvalRequired, boolean approvalExemptible,
    @Nullable ToolArgumentCheck argumentCheck) {

    public ContributedToolCallback {
        Objects.requireNonNull(toolCallback, "toolCallback");
    }

    public ContributedToolCallback(ToolCallback toolCallback, boolean pinned, boolean approvalRequired) {
        this(toolCallback, pinned, approvalRequired, true, null);
    }

    public static ContributedToolCallback of(ToolCallback toolCallback) {
        return new ContributedToolCallback(toolCallback, false, false);
    }

    public static List<ContributedToolCallback> of(Collection<ToolCallback> toolCallbacks) {
        return of(toolCallbacks, Set.of(), Set.of());
    }

    public static List<ContributedToolCallback> of(
        Collection<ToolCallback> toolCallbacks, Set<String> pinnedToolNames, Set<String> approvalRequiredToolNames) {

        return toolCallbacks.stream()
            .map(toolCallback -> {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                String name = toolDefinition.name();

                return new ContributedToolCallback(
                    toolCallback, pinnedToolNames.contains(name), approvalRequiredToolNames.contains(name));
            })
            .toList();
    }

    public String name() {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return toolDefinition.name();
    }

    public ContributedToolCallback withApprovalNotExemptible(Set<String> toolNames) {
        if (!toolNames.contains(name())) {
            return this;
        }

        return new ContributedToolCallback(toolCallback, pinned, approvalRequired, false, argumentCheck);
    }

    public ContributedToolCallback withArgumentCheck(Map<String, ToolArgumentCheck> argumentChecks) {
        return new ContributedToolCallback(
            toolCallback, pinned, approvalRequired, approvalExemptible, argumentChecks.get(name()));
    }
}
