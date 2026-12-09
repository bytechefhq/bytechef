/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.config;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowAgentToolCallback;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowAgentType;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class CodeWorkflowAgentToolContributorConfiguration {

    static final String BUILD_CODE_WORKFLOW_INSTRUCTIONS =
        ToolInstructionsUtils.read("instructions_build_code_workflow.txt");

    @Bean
    public AgentToolContributor codeWorkflowAgentToolContributor(
        @Qualifier("codeWorkflowAskSubAgentChatClientFactory") ObjectProvider<AgentToolChatClientFactory> codeWorkflowAskFactoryProvider,
        @Qualifier("codeWorkflowBuildSubAgentChatClientFactory") ObjectProvider<AgentToolChatClientFactory> codeWorkflowBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                "buildCodeWorkflow", CodeWorkflowAgentType.BUILD_CODE_WORKFLOW,
                Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP),
                variant -> factoryForVariant(variant, codeWorkflowAskFactoryProvider, codeWorkflowBuildFactoryProvider),
                chatClientFactory -> new CodeWorkflowAgentToolCallback(chatClientFactory, chatModelResolver))
                    .withInstructions(toolNames -> toolNames.contains("updateCodeWorkflowSource")
                        ? BUILD_CODE_WORKFLOW_INSTRUCTIONS : null),
            new SimpleAgentToolDefinition(
                "explainCodeWorkflow", CodeWorkflowAgentType.EXPLAIN_CODE_WORKFLOW,
                Set.of(AgentToolScope.AI_HUB_ASK),
                variant -> askFactory(variant, codeWorkflowAskFactoryProvider),
                chatClientFactory -> CodeWorkflowAgentToolCallback.readOnly(chatClientFactory, chatModelResolver)));

        return () -> definitions;
    }

    @Nullable
    private static AgentToolChatClientFactory askFactory(
        AgentToolVariant variant, ObjectProvider<AgentToolChatClientFactory> askProvider) {

        return variant == AgentToolVariant.ASK ? askProvider.getIfAvailable() : null;
    }

    @Nullable
    private static AgentToolChatClientFactory factoryForVariant(
        AgentToolVariant variant, ObjectProvider<AgentToolChatClientFactory> askProvider,
        ObjectProvider<AgentToolChatClientFactory> buildProvider) {

        return switch (variant) {
            case ASK -> askProvider.getIfAvailable();
            case BUILD -> buildProvider.getIfAvailable();
        };
    }
}
