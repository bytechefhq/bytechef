/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleToolCallbacksFactory;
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
public class ComponentRuleAgentToolCallbackContributorConfiguration {

    @Bean
    public AgentToolCallbackContributor componentRuleAgentToolCallbackContributor(
        ObjectProvider<ComponentRuleToolCallbacksFactory> componentRuleToolCallbacksFactoryProvider) {
        return scope -> {
            ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory =
                componentRuleToolCallbacksFactoryProvider.getIfAvailable();

            if (componentRuleToolCallbacksFactory == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB -> ContributedToolCallback.of(componentRuleToolCallbacksFactory.writeToolCallbacks());
                case AI_HUB_ASK -> ContributedToolCallback.of(componentRuleToolCallbacksFactory.readToolCallbacks());
                default -> List.of();
            };
        };
    }
}
