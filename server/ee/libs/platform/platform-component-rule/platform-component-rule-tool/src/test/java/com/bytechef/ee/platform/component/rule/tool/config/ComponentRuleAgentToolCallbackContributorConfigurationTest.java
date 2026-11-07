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
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ComponentRuleAgentToolCallbackContributorConfigurationTest {

    private static final Set<String> EXPECTED_READ_NAMES = Set.of(
        "listComponentRules", "describeComponentToolParameters", "proposeComponentRuleCondition");

    private static final Set<String> EXPECTED_WRITE_NAMES = Set.of(
        "listComponentRules", "describeComponentToolParameters", "proposeComponentRuleCondition",
        "createComponentRule");

    @Test
    void testReadModeReturnsExactlyTheThreeReadNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(present(), AgentToolScope.AI_HUB_ASK);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_READ_NAMES);
    }

    @Test
    void testWriteModeAddsTheCreateTool() {
        List<ToolCallback> toolCallbacks = toolCallbacks(present(), AgentToolScope.AI_HUB);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_WRITE_NAMES);
    }

    @Test
    void testAbsentFactoryReturnsEmptyListForBothModes() {
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB_ASK)).isEmpty();
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<ComponentRuleToolCallbacksFactory> present() {
        ComponentRuleToolCallbacksFactory factory = new ComponentRuleToolCallbacksFactory(
            mock(ComponentRuleFacade.class), mock(ComponentDefinitionService.class),
            mock(ClusterElementDefinitionService.class), mock(Evaluator.class));

        ObjectProvider<ComponentRuleToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(factory);

        return provider;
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
