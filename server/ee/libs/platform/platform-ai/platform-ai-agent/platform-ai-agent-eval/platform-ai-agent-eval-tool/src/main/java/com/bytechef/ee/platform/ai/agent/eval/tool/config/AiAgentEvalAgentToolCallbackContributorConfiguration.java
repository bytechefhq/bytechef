/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalToolCallbacksFactory;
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
public class AiAgentEvalAgentToolCallbackContributorConfiguration {

    private static final Set<String> APPROVAL_REQUIRED_TOOL_NAMES = Set.of(
        "deleteAiAgentEvalItem", "startAiAgentEvalRun");

    @Bean
    public AgentToolCallbackContributor aiAgentEvalAgentToolCallbackContributor(
        ObjectProvider<AiAgentEvalToolCallbacksFactory> aiAgentEvalToolCallbacksFactoryProvider) {

        return scope -> {
            AiAgentEvalToolCallbacksFactory aiAgentEvalToolCallbacksFactory =
                aiAgentEvalToolCallbacksFactoryProvider.getIfAvailable();

            if (aiAgentEvalToolCallbacksFactory == null) {
                return List.of();
            }

            return switch (scope) {
                case AI_HUB -> ContributedToolCallback.of(
                    aiAgentEvalToolCallbacksFactory.writeToolCallbacks(), Set.of(), APPROVAL_REQUIRED_TOOL_NAMES);
                case AI_HUB_ASK -> ContributedToolCallback.of(
                    aiAgentEvalToolCallbacksFactory.readToolCallbacks(), Set.of(), Set.of());
                default -> List.of();
            };
        };
    }
}
