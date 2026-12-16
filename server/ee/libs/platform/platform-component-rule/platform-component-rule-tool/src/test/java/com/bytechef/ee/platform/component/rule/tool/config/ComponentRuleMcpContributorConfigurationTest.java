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

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.WorkspaceScopedFlatToolCallbackFactory;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleToolCallbacksFactory;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ComponentRuleMcpContributorConfigurationTest {

    @Test
    void testManagementMcpGetsTheToolsForAdminsOnly() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = createContributor(createFactory());

        List<ToolCallback> toolCallbacks = mcpServerToolCallbackContributor.getToolCallbacks();

        assertThat(toolNames(toolCallbacks)).containsExactlyInAnyOrder(
            "createComponentRule", "describeComponentToolParameters", "listComponentRules",
            "proposeComponentRuleCondition", "searchComponentTools", "updateComponentRule");

        List<ToolCallback> workspaceToolCallbacks = toolCallbacks.stream()
            .filter(WorkspaceScopedFlatToolCallback.class::isInstance)
            .toList();

        assertThat(toolNames(workspaceToolCallbacks)).containsExactlyInAnyOrder(
            "createComponentRule", "listComponentRules", "updateComponentRule");
        assertThat(mcpServerToolCallbackContributor.getPlatformTypes("createComponentRule"))
            .containsExactly(PlatformType.AUTOMATION);
        assertThat(mcpServerToolCallbackContributor.isAdminRequired("createComponentRule")).isTrue();
        assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("createComponentRule"))).hasSize(1);
        assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("listProjects"))).isEmpty();
    }

    @Test
    void testAbsentFactoryContributesNothing() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = createContributor(null);

        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static McpServerToolCallbackContributor createContributor(
        @Nullable ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory) {

        ObjectProvider<ComponentRuleToolCallbacksFactory> factoryProvider = mock(ObjectProvider.class);
        ObjectProvider<WorkspaceScopedFlatToolCallbackFactory> workspaceScopedFlatToolCallbackFactoryProvider =
            mock(ObjectProvider.class);
        WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

        when(factoryProvider.getIfAvailable()).thenReturn(componentRuleToolCallbacksFactory);
        when(workspaceScopedFlatToolCallbackFactoryProvider.getIfAvailable()).thenReturn(
            toolCallback -> new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade));

        ComponentRuleMcpContributorConfiguration configuration = new ComponentRuleMcpContributorConfiguration();

        return configuration.componentRuleMcpContributor(
            factoryProvider, workspaceScopedFlatToolCallbackFactoryProvider);
    }

    private static ComponentRuleToolCallbacksFactory createFactory() {
        return new ComponentRuleToolCallbacksFactory(
            mock(ComponentRuleFacade.class), mock(ComponentDefinitionService.class),
            mock(ClusterElementDefinitionService.class), mock(Evaluator.class));
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }
}
