/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.resolver;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserCopyModeWorkflowResolver {

    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public ConnectedUserCopyModeWorkflowResolver(
        ProjectDeploymentService projectDeploymentService, ProjectWorkflowService projectWorkflowService) {

        this.projectDeploymentService = projectDeploymentService;
        this.projectWorkflowService = projectWorkflowService;
    }

    /**
     * Returns an empty result for a workflow that is not deployed in the environment, for example because it was never
     * published.
     */
    public Optional<Resolved> resolve(ConnectedUserProjectWorkflow copyModeWorkflow, Environment environment) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getProjectWorkflow(
            copyModeWorkflow.getProjectWorkflowId());

        return projectDeploymentService.fetchProjectDeployment(projectWorkflow.getProjectId(), environment)
            .flatMap(projectDeployment -> resolve(projectDeployment.getId(), projectWorkflow.getUuidAsString()));
    }

    private Optional<Resolved> resolve(long projectDeploymentId, String workflowUuid) {
        return projectWorkflowService.fetchProjectWorkflowWorkflowId(projectDeploymentId, workflowUuid)
            .map(workflowId -> new Resolved(projectDeploymentId, workflowUuid, workflowId));
    }

    public record Resolved(long projectDeploymentId, String workflowUuid, String workflowId) {
    }
}
