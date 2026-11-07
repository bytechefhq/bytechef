/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.bytechef.ai.tool.ContributedToolCallback;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
record AiHubModeToolCallbacks(List<ContributedToolCallback> toolCallbacks) {

    AiHubModeToolCallbacks {
        toolCallbacks = List.copyOf(toolCallbacks);
    }

    List<ToolCallback> pinned() {
        return toolCallbacks.stream()
            .filter(ContributedToolCallback::pinned)
            .map(ContributedToolCallback::toolCallback)
            .toList();
    }

    Set<String> pinnedToolNames() {
        return toolCallbacks.stream()
            .filter(ContributedToolCallback::pinned)
            .map(ContributedToolCallback::name)
            .collect(Collectors.toUnmodifiableSet());
    }

    List<ToolCallback> unpinned() {
        return toolCallbacks.stream()
            .filter(contributedToolCallback -> !contributedToolCallback.pinned())
            .map(ContributedToolCallback::toolCallback)
            .toList();
    }
}
