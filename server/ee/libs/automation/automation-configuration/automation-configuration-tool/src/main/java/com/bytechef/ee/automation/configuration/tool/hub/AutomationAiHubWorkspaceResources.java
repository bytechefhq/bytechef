/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.hub;

import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.ai.hub.tool.AiHubWorkspaceResources;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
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

    private final ObjectProvider<AiAgentFacade> aiAgentFacadeProvider;
    private final ObjectProvider<ProjectCodeWorkflowFacade> projectCodeWorkflowFacadeProvider;
    private final ObjectProvider<ProjectDeploymentFacade> projectDeploymentFacadeProvider;
    private final ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider;
    private final ObjectProvider<ProjectWorkflowService> projectWorkflowServiceProvider;

    @SuppressFBWarnings("EI")
    public AutomationAiHubWorkspaceResources(
        ObjectProvider<AiAgentFacade> aiAgentFacadeProvider,
        ObjectProvider<ProjectCodeWorkflowFacade> projectCodeWorkflowFacadeProvider,
        ObjectProvider<ProjectDeploymentFacade> projectDeploymentFacadeProvider,
        ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider,
        ObjectProvider<ProjectWorkflowService> projectWorkflowServiceProvider) {

        this.aiAgentFacadeProvider = aiAgentFacadeProvider;
        this.projectCodeWorkflowFacadeProvider = projectCodeWorkflowFacadeProvider;
        this.projectDeploymentFacadeProvider = projectDeploymentFacadeProvider;
        this.projectWorkflowFacadeProvider = projectWorkflowFacadeProvider;
        this.projectWorkflowServiceProvider = projectWorkflowServiceProvider;
    }

    @Override
    public Optional<ChatWorkflow> fetchChatWorkflow(long workspaceId, String workflowExecutionId) {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacadeProvider.getIfAvailable();

        if (projectDeploymentFacade == null) {
            return Optional.empty();
        }

        return projectDeploymentFacade.findWorkspaceChatWorkflow(workspaceId, workflowExecutionId)
            .map(AutomationAiHubWorkspaceResources::toChatWorkflow);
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
    public List<ChatWorkflow> getChatWorkflows(long workspaceId, @Nullable Long environmentId) {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacadeProvider.getIfAvailable();

        if (projectDeploymentFacade == null) {
            return List.of();
        }

        return projectDeploymentFacade.getWorkspaceChatWorkflows(workspaceId, environmentId)
            .stream()
            .map(AutomationAiHubWorkspaceResources::toChatWorkflow)
            .toList();
    }

    @Override
    public boolean hasAiAgents() {
        return aiAgentFacadeProvider.getIfAvailable() != null;
    }

    @Override
    public boolean hasCodeWorkflows() {
        return projectCodeWorkflowFacadeProvider.getIfAvailable() != null;
    }

    @Override
    public boolean isAiAgentVisible(long aiAgentId) {
        AiAgentFacade aiAgentFacade = aiAgentFacadeProvider.getIfAvailable();

        if (aiAgentFacade == null) {
            return false;
        }

        try {
            aiAgentFacade.getAgent(aiAgentId);

            return true;
        } catch (AccessDeniedException | IllegalArgumentException exception) {
            return false;
        }
    }

    @Override
    public boolean isCodeWorkflowProjectVisible(long projectId) {
        ProjectCodeWorkflowFacade projectCodeWorkflowFacade = projectCodeWorkflowFacadeProvider.getIfAvailable();

        if (projectCodeWorkflowFacade == null) {
            return false;
        }

        try {
            List<Project> codeWorkflowProjects = projectCodeWorkflowFacade.getCodeWorkflowProjects();

            return codeWorkflowProjects.stream()
                .anyMatch(project -> Objects.equals(project.getId(), projectId));
        } catch (AccessDeniedException | IllegalArgumentException exception) {
            return false;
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

    private static ChatWorkflow toChatWorkflow(ProjectDeploymentFacade.ChatWorkflow chatWorkflow) {
        return new ChatWorkflow(
            chatWorkflow.projectDeploymentId(), chatWorkflow.projectId(), chatWorkflow.workflowExecutionId(),
            chatWorkflow.workflowLabel());
    }
}
