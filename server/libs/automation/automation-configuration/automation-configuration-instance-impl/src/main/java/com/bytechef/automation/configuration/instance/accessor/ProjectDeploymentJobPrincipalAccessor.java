/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.instance.accessor;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalSummary;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ProjectDeploymentJobPrincipalAccessor implements JobPrincipalAccessor {

    private static final Logger log = LoggerFactory.getLogger(ProjectDeploymentJobPrincipalAccessor.class);

    private final boolean automationEnabled;
    private final ObjectProvider<ConnectedUserProjectDeploymentResolver> connectedUserProjectDeploymentResolverProvider;
    private final ConnectionService connectionService;
    private final boolean embeddedEnabled;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public ProjectDeploymentJobPrincipalAccessor(
        ApplicationProperties applicationProperties,
        ObjectProvider<ConnectedUserProjectDeploymentResolver> connectedUserProjectDeploymentResolverProvider,
        ConnectionService connectionService,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService) {

        ApplicationProperties.Automation automation = applicationProperties.getAutomation();
        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        this.automationEnabled = automation.isEnabled();
        this.connectedUserProjectDeploymentResolverProvider = connectedUserProjectDeploymentResolverProvider;
        this.connectionService = connectionService;
        this.embeddedEnabled = embedded.isEnabled();
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public boolean isConnectionUsed(long connectionId) {
        return projectDeploymentWorkflowService.isConnectionUsed(connectionId);
    }

    @Override
    public boolean isJobPrincipalPresent(long jobPrincipalId) {
        Optional<ProjectDeployment> projectDeployment = projectDeploymentService.fetchProjectDeployment(jobPrincipalId);

        return projectDeployment.isPresent();
    }

    @Override
    public boolean isJobPrincipalWorkflowPresent(long jobPrincipalId, long jobPrincipalWorkflowId) {
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(jobPrincipalId);

        return projectDeploymentWorkflows.stream()
            .anyMatch(projectDeploymentWorkflow -> Objects.equals(
                projectDeploymentWorkflow.getId(), jobPrincipalWorkflowId));
    }

    @Override
    public boolean isWorkflowEnabled(long jobPrincipalId, String workflowUuid) {
        if (!isPlatformTypeEnabled(jobPrincipalId)) {
            return false;
        }

        boolean workflowEnabled = false;

        if (projectDeploymentService.isProjectDeploymentEnabled(jobPrincipalId) &&
            projectDeploymentWorkflowService.isProjectDeploymentWorkflowEnabled(
                jobPrincipalId, getWorkflowId(jobPrincipalId, workflowUuid))) {

            workflowEnabled = true;
        }

        return workflowEnabled;
    }

    @Override
    public long getEnvironmentId(long jobPrincipalId) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(jobPrincipalId);

        Environment environment = projectDeployment.getEnvironment();

        return environment.ordinal();
    }

    @Override
    public Map<String, ?> getInputMap(long jobPrincipalId, String workflowUuid) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                jobPrincipalId, getWorkflowId(jobPrincipalId, workflowUuid));

        return projectDeploymentWorkflow.getInputs();
    }

    @Override
    public Map<String, ?> getMetadataMap(long jobPrincipalId) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(jobPrincipalId);

        return Map.of("projectVersion", projectDeployment.getProjectVersion());
    }

    @Override
    public JobPrincipalSummary getJobPrincipalSummary(long jobPrincipalId, String workflowId) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(jobPrincipalId);

        Long projectId = projectDeployment.getProjectId();

        String projectName = null;

        if (projectId != null) {
            projectName = projectService.fetchProject(projectId)
                .map(Project::getName)
                .orElse(null);
        }

        int projectVersion = projectWorkflowService.getWorkflowProjectWorkflows(List.of(workflowId))
            .stream()
            .findFirst()
            .map(ProjectWorkflow::getProjectVersion)
            .orElse(projectDeployment.getProjectVersion());

        return new JobPrincipalSummary(projectDeployment.getEnvironmentId(), projectId, projectName, projectVersion);
    }

    @Override
    public PlatformType getType() {
        return PlatformType.AUTOMATION;
    }

    @Override
    public String getWorkflowId(long jobPrincipalId, String workflowUuid) {
        return projectWorkflowService.getProjectWorkflowWorkflowId(jobPrincipalId, workflowUuid);
    }

    @Override
    public String getLastWorkflowId(String workflowUuid) {
        return projectWorkflowService.getLastWorkflowId(workflowUuid);
    }

    @Override
    public String getWorkflowUuid(String workflowId) {
        ProjectWorkflow workflowProjectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        return workflowProjectWorkflow.getUuidAsString();
    }

    @Override
    public void validateConnectionsForJob(long jobPrincipalId, String workflowUuid) {
        String workflowId = getWorkflowId(jobPrincipalId, workflowUuid);

        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(jobPrincipalId, workflowId);

        List<Long> connectionIds = projectDeploymentWorkflow.getConnections()
            .stream()
            .map(ProjectDeploymentWorkflowConnection::getConnectionId)
            .toList();

        connectionService.validateConnectionsActive(jobPrincipalId, workflowId, connectionIds);
    }

    /**
     * A connected user's workflows and trigger subscriptions are deployed as automation projects but belong to
     * Embedded, so they follow the Embedded setting.
     */
    private boolean isPlatformTypeEnabled(long projectDeploymentId) {
        if (automationEnabled == embeddedEnabled) {
            return automationEnabled;
        }

        return isConnectedUserProjectDeployment(projectDeploymentId) ? embeddedEnabled : automationEnabled;
    }

    private boolean isConnectedUserProjectDeployment(long projectDeploymentId) {
        ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver =
            connectedUserProjectDeploymentResolverProvider.getIfAvailable();

        return connectedUserProjectDeploymentResolver != null &&
            connectedUserProjectDeploymentResolver.isConnectedUserProjectDeployment(projectDeploymentId);
    }
}
