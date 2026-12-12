/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalToolCallbacksFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalAgentToolCallbackContributorConfigurationTest {

    @Test
    @SuppressWarnings("unchecked")
    void testAbsentFactoryContributesNothing() {
        ObjectProvider<AiAgentEvalToolCallbacksFactory> provider = mock(ObjectProvider.class);

        AgentToolCallbackContributor agentToolCallbackContributor =
            new AiAgentEvalAgentToolCallbackContributorConfiguration().aiAgentEvalAgentToolCallbackContributor(
                provider);
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new AiAgentEvalMcpContributorConfiguration().aiAgentEvalMcpContributor(provider);

        assertThat(agentToolCallbackContributor.getToolCallbacks(AgentToolScope.AI_HUB)).isEmpty();
        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
    }
}
