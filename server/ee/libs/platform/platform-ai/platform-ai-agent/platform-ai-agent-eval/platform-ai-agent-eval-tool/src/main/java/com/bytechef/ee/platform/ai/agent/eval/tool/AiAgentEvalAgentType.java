/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AiAgentEvalAgentType implements AgentType {

    AI_AGENT_EVAL_ASK(AiAgentEvalCopilotSource.AI_AGENT_EVAL, Mode.ASK),
    AI_AGENT_EVAL_BUILD(AiAgentEvalCopilotSource.AI_AGENT_EVAL, Mode.BUILD);

    private final String key;

    AiAgentEvalAgentType(AiAgentEvalCopilotSource source, Mode mode) {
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
