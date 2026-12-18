/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.component.ai.llm.tool.DelegatingToolCallback;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubDisabledToolCallback implements DelegatingToolCallback {

    private final ToolCallback delegate;
    private final ClusterElementToolCallback clusterElementToolCallback;
    private final AiHubDisabledToolPolicy aiHubDisabledToolPolicy;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    AiHubDisabledToolCallback(
        ToolCallback delegate, ClusterElementToolCallback clusterElementToolCallback,
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy) {

        this.delegate = delegate;
        this.clusterElementToolCallback = clusterElementToolCallback;
        this.aiHubDisabledToolPolicy = aiHubDisabledToolPolicy;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolCallback getDelegate() {
        return delegate;
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (aiHubDisabledToolPolicy.isDisabled(invocationContext, clusterElementToolCallback)) {
            return ToolErrors.toolError(
                "The user turned " + clusterElementToolCallback.getToolName()
                    + " off. Do not call it again. Tell the user " +
                    "they can turn it on for this chat under Tools in the composer's + menu, or for all their chats " +
                    "under Tools in the Hub settings.");
        }

        return delegate.call(toolInput, toolContext);
    }
}
