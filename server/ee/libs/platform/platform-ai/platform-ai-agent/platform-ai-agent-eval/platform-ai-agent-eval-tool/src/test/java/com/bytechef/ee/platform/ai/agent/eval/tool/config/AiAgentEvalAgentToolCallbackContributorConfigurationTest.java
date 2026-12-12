/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalToolCallbacksFactory;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalAgentToolCallbackContributorConfigurationTest {

    @Test
    void testAskScopeHoldsOnlyTheReadTools() {
        assertThat(toolNames(contributedToolCallbacks(present(), AgentToolScope.AI_HUB_ASK), false))
            .containsExactlyInAnyOrder(
                "compareAiAgentEvalRuns", "getAiAgentEvalConfiguration", "getAiAgentEvalRun",
                "getAiAgentEvalTranscript", "listAiAgentEvalRuns");
    }

    @Test
    void testDeletingAndRunningNeedApproval() {
        assertThat(toolNames(contributedToolCallbacks(present(), AgentToolScope.AI_HUB), true))
            .containsExactlyInAnyOrder("deleteAiAgentEvalItem", "startAiAgentEvalRun");
    }

    @Test
    void testAbsentFactoryContributesNothing() {
        assertThat(contributedToolCallbacks(absent(), AgentToolScope.AI_HUB)).isEmpty();
        assertThat(mcpToolCallbacks(absent())).isEmpty();
    }

    @Test
    void testMcpServerGetsEveryTool() {
        assertThat(mcpToolCallbacks(present())).hasSize(14);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AiAgentEvalToolCallbacksFactory> absent() {
        return mock(ObjectProvider.class);
    }

    private static List<ContributedToolCallback> contributedToolCallbacks(
        ObjectProvider<AiAgentEvalToolCallbacksFactory> provider, AgentToolScope scope) {

        AiAgentEvalAgentToolCallbackContributorConfiguration configuration =
            new AiAgentEvalAgentToolCallbackContributorConfiguration();

        AgentToolCallbackContributor agentToolCallbackContributor =
            configuration.aiAgentEvalAgentToolCallbackContributor(provider);

        return agentToolCallbackContributor.getToolCallbacks(scope);
    }

    private static List<ToolCallback> mcpToolCallbacks(ObjectProvider<AiAgentEvalToolCallbacksFactory> provider) {
        AiAgentEvalMcpContributorConfiguration configuration = new AiAgentEvalMcpContributorConfiguration();

        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            configuration.aiAgentEvalMcpContributor(provider);

        return mcpServerToolCallbackContributor.getToolCallbacks();
    }

    private static ObjectProvider<AiAgentEvalToolCallbacksFactory> present() {
        ObjectProvider<AiAgentEvalToolCallbacksFactory> provider = absent();

        when(provider.getIfAvailable()).thenReturn(
            new AiAgentEvalToolCallbacksFactory(mock(AiAgentEvalFacade.class)));

        return provider;
    }

    private static List<String> toolNames(
        List<ContributedToolCallback> contributedToolCallbacks, boolean approvalRequired) {

        List<String> toolNames = new ArrayList<>();

        for (ContributedToolCallback contributedToolCallback : contributedToolCallbacks) {
            if (contributedToolCallback.approvalRequired() == approvalRequired) {
                ToolCallback toolCallback = contributedToolCallback.toolCallback();

                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                toolNames.add(toolDefinition.name());
            }
        }

        return toolNames;
    }
}
