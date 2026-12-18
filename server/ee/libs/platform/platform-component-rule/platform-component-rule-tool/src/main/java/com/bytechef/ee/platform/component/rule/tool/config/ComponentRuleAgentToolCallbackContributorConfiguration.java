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
public class ComponentRuleAgentToolCallbackContributorConfiguration {

    private static final Set<String> APPROVAL_REQUIRED_TOOL_NAMES = Set.of(
        "createComponentRule", "updateComponentRule");

    private static final Set<String> PINNED_TOOL_NAMES = Set.of(
        "createComponentRule", "describeComponentToolParameters", "listComponentRules",
        "proposeComponentRuleCondition", "searchComponentTools", "updateComponentRule");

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
                case AI_HUB -> ContributedToolCallback.of(componentRuleToolCallbacksFactory.writeToolCallbacks(),
                    PINNED_TOOL_NAMES, APPROVAL_REQUIRED_TOOL_NAMES);
                case AI_HUB_ASK -> ContributedToolCallback.of(componentRuleToolCallbacksFactory.readToolCallbacks(),
                    PINNED_TOOL_NAMES, Set.of());
                default -> List.of();
            };
        };
    }
}
