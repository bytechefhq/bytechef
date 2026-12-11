/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.config;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.embedded.workflow.execution.tool.IntegrationWorkflowExecutionTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import org.springframework.ai.support.ToolCallbacks;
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
public class EmbeddedWorkflowExecutionAgentToolCallbackContributorConfiguration {

    @Bean
    public AgentToolCallbackContributor embeddedWorkflowExecutionAgentToolCallbackContributor(
        ObjectProvider<IntegrationWorkflowExecutionTools> integrationWorkflowExecutionToolsProvider) {

        return scope -> {
            if (scope != AgentToolScope.AI_HUB && scope != AgentToolScope.AI_HUB_ASK) {
                return List.of();
            }

            IntegrationWorkflowExecutionTools integrationWorkflowExecutionTools =
                integrationWorkflowExecutionToolsProvider.getIfAvailable();

            if (integrationWorkflowExecutionTools == null) {
                return List.of();
            }

            return ContributedToolCallback.of(List.of(ToolCallbacks.from(integrationWorkflowExecutionTools)));
        };
    }
}
