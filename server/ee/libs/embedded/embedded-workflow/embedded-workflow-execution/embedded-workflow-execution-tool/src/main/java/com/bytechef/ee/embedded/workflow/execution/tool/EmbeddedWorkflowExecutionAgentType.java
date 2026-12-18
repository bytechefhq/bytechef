/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedCopilotSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum EmbeddedWorkflowExecutionAgentType implements AgentType {

    WORKFLOW_EXECUTION_EMBEDDED_ASK(EmbeddedCopilotSource.WORKFLOW_EXECUTION_EMBEDDED, Mode.ASK),
    WORKFLOW_EXECUTION_EMBEDDED_BUILD(EmbeddedCopilotSource.WORKFLOW_EXECUTION_EMBEDDED, Mode.BUILD);

    private final String key;

    EmbeddedWorkflowExecutionAgentType(EmbeddedCopilotSource source, Mode mode) {
        this.key = source.agentId(mode);
    }

    @Override
    public String key() {
        return key;
    }

    @Override
    public boolean isFallback() {
        return false;
    }
}
