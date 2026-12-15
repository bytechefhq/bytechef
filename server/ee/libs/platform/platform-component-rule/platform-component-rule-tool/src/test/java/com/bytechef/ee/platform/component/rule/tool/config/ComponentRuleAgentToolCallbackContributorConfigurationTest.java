/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleToolCallbacksFactory;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ComponentRuleAgentToolCallbackContributorConfigurationTest {

    @Test
    void testAbsentFactoryReturnsEmptyListForBothModes() {
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB_ASK)).isEmpty();
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB)).isEmpty();
    }

    @Test
    void testOnlyTheWritingToolsRequireAnApproval() {
        ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory = new ComponentRuleToolCallbacksFactory(
            mock(ComponentRuleFacade.class), mock(ComponentDefinitionService.class),
            mock(ClusterElementDefinitionService.class), mock(Evaluator.class));

        ObjectProvider<ComponentRuleToolCallbacksFactory> provider = absent();

        when(provider.getIfAvailable()).thenReturn(componentRuleToolCallbacksFactory);

        assertThat(approvalRequiredToolNames(provider, AgentToolScope.AI_HUB)).containsExactlyInAnyOrder(
            "createComponentRule", "updateComponentRule");
        assertThat(approvalRequiredToolNames(provider, AgentToolScope.AI_HUB_ASK)).isEmpty();
    }

    private static List<String> approvalRequiredToolNames(
        ObjectProvider<ComponentRuleToolCallbacksFactory> provider, AgentToolScope scope) {

        AgentToolCallbackContributor agentToolCallbackContributor =
            new ComponentRuleAgentToolCallbackContributorConfiguration()
                .componentRuleAgentToolCallbackContributor(provider);

        return agentToolCallbackContributor.getToolCallbacks(scope)
            .stream()
            .filter(ContributedToolCallback::approvalRequired)
            .map(ContributedToolCallback::name)
            .toList();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<ComponentRuleToolCallbacksFactory> absent() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static List<ToolCallback>
        toolCallbacks(ObjectProvider<ComponentRuleToolCallbacksFactory> provider, AgentToolScope scope) {
        AgentToolCallbackContributor agentToolCallbackContributor =
            new ComponentRuleAgentToolCallbackContributorConfiguration()
                .componentRuleAgentToolCallbackContributor(provider);

        return agentToolCallbackContributor.getToolCallbacks(scope)
            .stream()
            .map(ContributedToolCallback::toolCallback)
            .toList();
    }
}
