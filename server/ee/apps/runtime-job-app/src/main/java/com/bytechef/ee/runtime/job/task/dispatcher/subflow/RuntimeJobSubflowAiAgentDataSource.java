/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.runtime.job.task.dispatcher.subflow;

import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
class RuntimeJobSubflowAiAgentDataSource implements SubflowAiAgentDataSource {

    @Override
    public List<CallableAiAgentEntry> getCallableAgents(@Nullable String callerWorkflowId, @Nullable String search) {
        return List.of();
    }

    @Override
    public ResolvedAiAgent resolveAgent(
        String agentUuid, @Nullable String callerWorkflowId, boolean editorEnvironment) {

        throw new IllegalStateException("Call AI Agent is not available in this deployment");
    }
}
