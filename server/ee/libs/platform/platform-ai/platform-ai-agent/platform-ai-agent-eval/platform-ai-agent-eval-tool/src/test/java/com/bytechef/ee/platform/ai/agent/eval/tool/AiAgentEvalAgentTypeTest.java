/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.copilot.util.Mode;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalAgentTypeTest {

    @Test
    void testKeysMatchTheSourceAgentIds() {
        assertThat(AiAgentEvalAgentType.AI_AGENT_EVAL_ASK.key())
            .isEqualTo(AiAgentEvalCopilotSource.AI_AGENT_EVAL.agentId(Mode.ASK))
            .isEqualTo("ai_agent_eval_ask");
        assertThat(AiAgentEvalAgentType.AI_AGENT_EVAL_BUILD.key())
            .isEqualTo(AiAgentEvalCopilotSource.AI_AGENT_EVAL.agentId(Mode.BUILD))
            .isEqualTo("ai_agent_eval_build");
    }

    @Test
    void testNoAgentTypeIsAFallback() {
        assertThat(AiAgentEvalAgentType.values()).noneMatch(AiAgentEvalAgentType::isFallback);
    }
}
