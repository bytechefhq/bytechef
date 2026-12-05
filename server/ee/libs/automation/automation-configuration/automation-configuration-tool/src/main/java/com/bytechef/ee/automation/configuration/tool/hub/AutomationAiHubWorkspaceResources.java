/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.hub;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.ai.hub.tool.AiHubWorkspaceResources;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AutomationAiHubWorkspaceResources implements AiHubWorkspaceResources {

    private final ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider;
    private final ObjectProvider<ProjectWorkflowService> projectWorkflowServiceProvider;

    @SuppressFBWarnings("EI")
    public AutomationAiHubWorkspaceResources(
        ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider,
        ObjectProvider<ProjectWorkflowService> projectWorkflowServiceProvider) {

        this.projectWorkflowFacadeProvider = projectWorkflowFacadeProvider;
        this.projectWorkflowServiceProvider = projectWorkflowServiceProvider;
    }

    @Override
    public Optional<Set<String>> fetchExistingWorkflowIds(Collection<String> workflowIds) {
        ProjectWorkflowService projectWorkflowService = projectWorkflowServiceProvider.getIfAvailable();

        if (projectWorkflowService == null) {
            return Optional.empty();
        }

        try {
            List<ProjectWorkflow> projectWorkflows =
                projectWorkflowService.getWorkflowProjectWorkflows(new ArrayList<>(workflowIds));

            return Optional.of(
                projectWorkflows.stream()
                    .map(ProjectWorkflow::getWorkflowId)
                    .collect(Collectors.toSet()));
        } catch (UnsupportedOperationException exception) {
            return Optional.empty();
        }
    }

    @Override
    public boolean isWorkflowInProject(String workflowId, String projectId) {
        ProjectWorkflowFacade projectWorkflowFacade = projectWorkflowFacadeProvider.getIfAvailable();

        if (projectWorkflowFacade == null) {
            return false;
        }

        try {
            long workflowProjectId = projectWorkflowFacade.getWorkflowProjectId(workflowId);

            return String.valueOf(workflowProjectId)
                .equals(projectId);
        } catch (AccessDeniedException | IllegalArgumentException exception) {
            return false;
        }
    }
}
