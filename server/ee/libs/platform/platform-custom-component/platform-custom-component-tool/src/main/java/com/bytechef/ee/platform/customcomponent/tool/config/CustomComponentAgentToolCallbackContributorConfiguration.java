/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentTools;
import com.bytechef.ee.platform.customcomponent.tool.ReadCustomComponentTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.ai.support.ToolCallbacks;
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
public class CustomComponentAgentToolCallbackContributorConfiguration {

    private static final String DELETE_TOOL_NAME = "deleteCustomComponent";
    private static final String LIST_TOOL_NAME = "listCustomComponents";

    private static final Set<String> TOOL_NAMES = Set.of(DELETE_TOOL_NAME, LIST_TOOL_NAME);

    @Bean
    public AgentToolCallbackContributor customComponentAgentToolCallbackContributor(
        ObjectProvider<CustomComponentTools> customComponentToolsProvider,
        ObjectProvider<ReadCustomComponentTools> readCustomComponentToolsProvider) {

        return scope -> {
            CustomComponentTools customComponentTools = customComponentToolsProvider.getIfAvailable();
            ReadCustomComponentTools readCustomComponentTools = readCustomComponentToolsProvider.getIfAvailable();

            if (scope != AgentToolScope.AI_HUB || customComponentTools == null || readCustomComponentTools == null) {
                return List.of();
            }

            List<ToolCallback> toolCallbacks = Stream
                .of(ToolCallbacks.from(readCustomComponentTools, customComponentTools))
                .filter(CustomComponentAgentToolCallbackContributorConfiguration::isContributed)
                .toList();

            return ContributedToolCallback.of(toolCallbacks, Set.of(), Set.of(DELETE_TOOL_NAME));
        };
    }

    private static boolean isContributed(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return TOOL_NAMES.contains(toolDefinition.name());
    }
}
