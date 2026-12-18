/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.memory;

import com.bytechef.component.ai.agent.utils.cluster.AutoMemoryResourceResolver;
import com.bytechef.component.ai.agent.utils.cluster.ServiceBackedAutoMemoryDirectoryOps;
import com.bytechef.platform.ai.agent.memory.AutoMemoryTools;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryOwner;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiHubMemoryToolCallbackProvider {

    private final @Nullable AiAutoMemoryService aiAutoMemoryService;
    private final String systemPrompt;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubMemoryToolCallbackProvider(@Nullable AiAutoMemoryService aiAutoMemoryService, String systemPrompt) {
        this.aiAutoMemoryService = aiAutoMemoryService;
        this.systemPrompt = systemPrompt;
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public List<ToolCallback> getToolCallbacks(AiAutoMemoryOwner owner) {
        if (aiAutoMemoryService == null || !aiAutoMemoryService.isAvailable()) {
            return List.of();
        }

        AutoMemoryTools autoMemoryTools = new AutoMemoryTools(
            new AutoMemoryResourceResolver(aiAutoMemoryService, owner),
            new ServiceBackedAutoMemoryDirectoryOps(aiAutoMemoryService, owner));

        return List.of(
            MethodToolCallbackProvider.builder()
                .toolObjects(autoMemoryTools)
                .build()
                .getToolCallbacks());
    }

    public boolean isAvailable() {
        return aiAutoMemoryService != null && aiAutoMemoryService.isAvailable();
    }
}
