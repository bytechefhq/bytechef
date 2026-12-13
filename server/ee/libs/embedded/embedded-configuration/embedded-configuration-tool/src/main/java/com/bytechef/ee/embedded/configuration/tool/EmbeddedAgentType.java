/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum EmbeddedAgentType implements AgentType {

    WORKFLOW_EDITOR_EMBEDDED_ASK(EmbeddedCopilotSource.WORKFLOW_EDITOR_EMBEDDED, Mode.ASK),
    WORKFLOW_EDITOR_EMBEDDED_BUILD(EmbeddedCopilotSource.WORKFLOW_EDITOR_EMBEDDED, Mode.BUILD),
    CODE_WORKFLOW_EMBEDDED_ASK(EmbeddedCopilotSource.CODE_WORKFLOW_EMBEDDED, Mode.ASK),
    CODE_WORKFLOW_EMBEDDED_BUILD(EmbeddedCopilotSource.CODE_WORKFLOW_EMBEDDED, Mode.BUILD),
    CODE_WORKFLOW_EMBEDDED_AUTOMATION_ASK(EmbeddedCopilotSource.CODE_WORKFLOW_EMBEDDED_AUTOMATION, Mode.ASK),
    CODE_WORKFLOW_EMBEDDED_AUTOMATION_BUILD(EmbeddedCopilotSource.CODE_WORKFLOW_EMBEDDED_AUTOMATION, Mode.BUILD),
    BUILD_EMBEDDED_AUTOMATION_WORKFLOW("buildEmbeddedAutomationWorkflow"),
    BUILD_EMBEDDED_INTEGRATION_WORKFLOW("buildEmbeddedIntegrationWorkflow");

    private final String key;

    EmbeddedAgentType(EmbeddedCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    EmbeddedAgentType(String key) {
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
