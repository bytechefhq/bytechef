/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum CodeWorkflowAgentType implements AgentType {

    CODE_WORKFLOW_ASK(CodeWorkflowCopilotSource.CODE_WORKFLOW, Mode.ASK),
    CODE_WORKFLOW_BUILD(CodeWorkflowCopilotSource.CODE_WORKFLOW, Mode.BUILD),
    BUILD_CODE_WORKFLOW("buildCodeWorkflow"),
    EXPLAIN_CODE_WORKFLOW("explainCodeWorkflow");

    private final String key;

    CodeWorkflowAgentType(CodeWorkflowCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    CodeWorkflowAgentType(String key) {
        this.key = key;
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
