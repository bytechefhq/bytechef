/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.config;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentAgentToolCallback;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentAgentType;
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
public class CustomComponentAgentToolContributorConfiguration {

    @Bean
    public AgentToolContributor customComponentAgentToolContributor(
        @Qualifier("customComponentAskSubAgentChatClientFactory") ObjectProvider<AgentToolChatClientFactory> customComponentAskFactoryProvider,
        @Qualifier("customComponentBuildSubAgentChatClientFactory") ObjectProvider<AgentToolChatClientFactory> customComponentBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                "buildCustomComponent", CustomComponentAgentType.BUILD_CUSTOM_COMPONENT,
                Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP),
                variant -> factoryForVariant(
                    variant, customComponentAskFactoryProvider, customComponentBuildFactoryProvider),
                chatClientFactory -> new CustomComponentAgentToolCallback(chatClientFactory, chatModelResolver))
                    .withoutWorkspaceScope(),
            new SimpleAgentToolDefinition(
                "explainCustomComponent", CustomComponentAgentType.EXPLAIN_CUSTOM_COMPONENT,
                Set.of(AgentToolScope.AI_HUB_ASK),
                variant -> askFactory(variant, customComponentAskFactoryProvider),
                chatClientFactory -> CustomComponentAgentToolCallback.readOnly(chatClientFactory, chatModelResolver)));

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
