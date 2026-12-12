/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.apiconnector.tool.ApiConnectorToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Set;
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
public class ApiConnectorAgentToolCallbackContributorConfiguration {

    private static final Set<String> APPROVAL_REQUIRED_TOOL_NAMES = Set.of(
        "updateApiConnector", "updateApiConnectorEndpoints");

    private static final Set<String> PINNED_TOOL_NAMES = Set.of("createApiConnector", "listApiConnectors");

    @Bean
    public AgentToolCallbackContributor apiConnectorAgentToolCallbackContributor(
        ObjectProvider<ApiConnectorToolCallbacksFactory> apiConnectorToolCallbacksFactoryProvider) {
        return scope -> {
            ApiConnectorToolCallbacksFactory apiConnectorToolCallbacksFactory =
                apiConnectorToolCallbacksFactoryProvider.getIfAvailable();

            if (apiConnectorToolCallbacksFactory == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB -> ContributedToolCallback.of(apiConnectorToolCallbacksFactory.writeToolCallbacks(),
                    PINNED_TOOL_NAMES, APPROVAL_REQUIRED_TOOL_NAMES);
                case AI_HUB_ASK -> ContributedToolCallback.of(apiConnectorToolCallbacksFactory.readToolCallbacks(),
                    PINNED_TOOL_NAMES, Set.of());
                default -> List.of();
            };
        };
    }
}
