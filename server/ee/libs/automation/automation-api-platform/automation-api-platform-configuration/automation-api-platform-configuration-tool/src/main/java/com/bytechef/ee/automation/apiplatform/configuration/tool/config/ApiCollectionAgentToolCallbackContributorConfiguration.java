/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ApiCollectionToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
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
public class ApiCollectionAgentToolCallbackContributorConfiguration {

    @Bean
    public AgentToolCallbackContributor apiCollectionAgentToolCallbackContributor(
        ObjectProvider<ApiCollectionToolCallbacksFactory> apiCollectionToolCallbacksFactoryProvider) {
        return scope -> {
            ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory =
                apiCollectionToolCallbacksFactoryProvider.getIfAvailable();

            if (apiCollectionToolCallbacksFactory == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB -> ContributedToolCallback.of(apiCollectionToolCallbacksFactory.writeToolCallbacks());
                case AI_HUB_ASK -> ContributedToolCallback.of(apiCollectionToolCallbacksFactory.readToolCallbacks());
                default -> List.of();
            };
        };
    }
}
