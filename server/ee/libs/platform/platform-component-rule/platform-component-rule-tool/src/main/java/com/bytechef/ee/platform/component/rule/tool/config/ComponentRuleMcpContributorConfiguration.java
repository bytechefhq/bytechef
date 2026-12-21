/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.WorkspaceScopedFlatToolCallbackFactory;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class ComponentRuleMcpContributorConfiguration {

    private static final String INSTRUCTIONS = ToolInstructionsUtils.read("instructions_component_rule_mcp.txt");

    private static final Set<String> WORKSPACE_TOOL_NAMES = Set.of(
        "createComponentRule", "listComponentRules", "updateComponentRule");

    @Bean
    public McpServerToolCallbackContributor componentRuleMcpContributor(
        ObjectProvider<ComponentRuleToolCallbacksFactory> componentRuleToolCallbacksFactoryProvider,
        ObjectProvider<WorkspaceScopedFlatToolCallbackFactory> workspaceScopedFlatToolCallbackFactoryProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.AI_AGENTS;
            }

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.contains("createComponentRule")) {
                    return List.of();
                }

                return List.of(INSTRUCTIONS);
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory =
                    componentRuleToolCallbacksFactoryProvider.getIfAvailable();
                WorkspaceScopedFlatToolCallbackFactory workspaceScopedFlatToolCallbackFactory =
                    workspaceScopedFlatToolCallbackFactoryProvider.getIfAvailable();

                if (componentRuleToolCallbacksFactory == null || workspaceScopedFlatToolCallbackFactory == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : componentRuleToolCallbacksFactory.writeToolCallbacks()) {
                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    if (WORKSPACE_TOOL_NAMES.contains(toolDefinition.name())) {
                        toolCallbacks.add(workspaceScopedFlatToolCallbackFactory.create(toolCallback));
                    } else {
                        toolCallbacks.add(toolCallback);
                    }
                }

                return toolCallbacks;
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return true;
            }
        };
    }
}
