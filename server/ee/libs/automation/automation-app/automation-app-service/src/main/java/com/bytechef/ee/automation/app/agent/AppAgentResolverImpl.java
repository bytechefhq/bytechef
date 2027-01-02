/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.agent;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppAgentResolverImpl implements AppAgentResolver {

    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public AppAgentResolverImpl(
        AppCallableWorkflowResolver appCallableWorkflowResolver, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService) {

        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public ResolvedAgent getAgent(long workspaceId, Environment environment, AgentReach agentReach) {
        Long projectDeploymentId = agentReach.projectDeploymentId();

        if (projectDeploymentId == null) {
            throw newUnavailableException(agentReach, "no Development deployment of the project is chosen");
        }

        return resolve(workspaceId, environment, projectDeploymentId, agentReach.need())
            .orElseThrow(() -> newUnavailableException(
                agentReach, "its deployment is gone, is switched off or no longer runs this agent"));
    }

    @Override
    public Optional<ResolvedAgent> resolve(
        long workspaceId, Environment environment, long projectDeploymentId, AgentNeed need) {

        return appCallableWorkflowResolver
            .resolve(workspaceId, environment, projectDeploymentId, need.workflowUuid())
            .filter(callableWorkflow -> isAgentOfProject(callableWorkflow.workflowId(), need))
            .map(callableWorkflow -> toResolvedAgent(projectDeploymentId, callableWorkflow));
    }

    private boolean isAgentOfProject(String workflowId, AgentNeed need) {
        return projectWorkflowService.fetchWorkflowProjectWorkflow(workflowId)
            .filter(projectWorkflow -> projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT)
            .map(ProjectWorkflow::getProjectId)
            .flatMap(projectService::fetchProject)
            .map(Project::getUuid)
            .filter(projectUuid -> Objects.equals(projectUuid, String.valueOf(need.projectUuid())))
            .isPresent();
    }

    private static ConfigurationException newUnavailableException(AgentReach agentReach, String reason) {
        return new ConfigurationException(
            "Agent '%s' is unavailable: %s".formatted(agentReach.key(), reason), AppErrorType.APP_AGENT_UNAVAILABLE);
    }

    private static ResolvedAgent toResolvedAgent(long projectDeploymentId, CallableWorkflow callableWorkflow) {
        return new ResolvedAgent(
            projectDeploymentId, callableWorkflow.workflowId(), callableWorkflow.triggerName(),
            callableWorkflow.label(), new HashMap<>(callableWorkflow.deploymentInputs()));
    }
}
