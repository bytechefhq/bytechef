/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.tool.PersistedWorkflowChecker;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Set;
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
public class CheckWorkflowAgentToolCallbackContributorConfiguration {

    private static final Set<String> PINNED_TOOL_NAMES = Set.of("checkWorkflow");

    @Bean
    public AgentToolCallbackContributor checkWorkflowAgentToolCallbackContributor(
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider,
        ObjectProvider<ProjectService> projectServiceProvider) {

        return scope -> {
            if (scope != AgentToolScope.AI_HUB && scope != AgentToolScope.AI_HUB_ASK) {
                return List.of();
            }

            PersistedWorkflowChecker persistedWorkflowChecker = persistedWorkflowCheckerProvider.getIfAvailable();
            ProjectService projectService = projectServiceProvider.getIfAvailable();

            if (persistedWorkflowChecker == null || projectService == null) {
                return List.of();
            }

            return ContributedToolCallback.of(
                List.of(ToolCallbacks.from(new CheckWorkflowTools(persistedWorkflowChecker, projectService))),
                PINNED_TOOL_NAMES, Set.of());
        };
    }
}
