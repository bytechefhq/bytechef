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

package com.bytechef.automation.getting.started.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.getting.started.constant.AutomationGettingStartedConstants;
import com.bytechef.automation.getting.started.dto.AutomationGettingStartedDTO;
import com.bytechef.automation.getting.started.dto.AutomationGettingStartedRunDTO;
import com.bytechef.automation.getting.started.signal.AutomationGettingStartedSignalRecorder;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
public class AutomationGettingStartedFacadeImpl implements AutomationGettingStartedFacade {

    private static final String HTTP_CLIENT = "httpClient";
    private static final String HTTP_CLIENT_GET = "get";
    private static final String LOGGER = "logger";

    private static final List<String> SIGNAL_PROPERTY_KEYS = List.of(
        AutomationGettingStartedConstants.AI_HUB_USED_PROPERTY_KEY,
        AutomationGettingStartedConstants.COMPLETED_PROPERTY_KEY,
        AutomationGettingStartedConstants.MCP_USED_PROPERTY_KEY,
        AutomationGettingStartedConstants.WORKFLOW_COMPLETED_PROPERTY_KEY);

    private final boolean aiHubAvailable;
    private final AutomationGettingStartedSignalRecorder completedSignalRecorder;
    private final JobService jobService;
    private final boolean mcpAvailable;
    private final PrincipalJobService principalJobService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final PropertyService propertyService;
    private final TaskExecutionService taskExecutionService;
    private final AutomationGettingStartedSignalRecorder workflowCompletedSignalRecorder;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    @SuppressWarnings("PMD.ExcessiveParameterList")
    public AutomationGettingStartedFacadeImpl(
        ApplicationProperties applicationProperties, JobService jobService, PrincipalJobService principalJobService,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService, PropertyService propertyService,
        TaskExecutionService taskExecutionService, WorkflowService workflowService) {

        this.aiHubAvailable = isAiHubAvailable(applicationProperties);
        this.completedSignalRecorder = new AutomationGettingStartedSignalRecorder(
            AutomationGettingStartedConstants.COMPLETED_PROPERTY_KEY, propertyService);
        this.jobService = jobService;
        this.mcpAvailable = isMcpAvailable(applicationProperties);
        this.principalJobService = principalJobService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.propertyService = propertyService;
        this.taskExecutionService = taskExecutionService;
        this.workflowCompletedSignalRecorder = new AutomationGettingStartedSignalRecorder(
            AutomationGettingStartedConstants.WORKFLOW_COMPLETED_PROPERTY_KEY, propertyService);
        this.workflowService = workflowService;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE')")
    @Transactional
    public AutomationGettingStartedDTO getAutomationGettingStarted(long workspaceId) {
        List<ProjectDeployment> projectDeployments = getProjectDeployments();

        List<Long> projectDeploymentIds = getProjectDeploymentIds(projectDeployments);

        AutomationGettingStartedRunDTO firstRun = fetchLatestRun(Job.Status.COMPLETED, projectDeploymentIds);
        AutomationGettingStartedRunDTO lastFailedRun = null;

        if (firstRun == null) {
            lastFailedRun = fetchLatestRun(Job.Status.FAILED, projectDeploymentIds);
        }

        List<Project> projects = projectService.getProjects(null, null, null, null, null, null);

        List<Long> projectIds = projects.stream()
            .map(Project::getId)
            .toList();

        List<ProjectWorkflow> projectWorkflows =
            projectIds.isEmpty() ? List.of() : projectWorkflowService.getProjectWorkflows(projectIds);

        List<Workflow> workflows = getWorkflows(projectWorkflows);

        boolean published = projects.stream()
            .anyMatch(Project::isPublished);

        Set<Long> workspaceProjectDeploymentIds =
            getWorkspaceProjectDeploymentIds(workspaceId, projects, projectDeployments);

        firstRun = hideRunDetailsOutsideWorkspace(firstRun, workspaceProjectDeploymentIds);
        lastFailedRun = hideRunDetailsOutsideWorkspace(lastFailedRun, workspaceProjectDeploymentIds);

        Set<String> signalPropertyKeys = getSignalPropertyKeys();

        boolean aiHubUsed = signalPropertyKeys.contains(AutomationGettingStartedConstants.AI_HUB_USED_PROPERTY_KEY);
        boolean mcpUsed = signalPropertyKeys.contains(AutomationGettingStartedConstants.MCP_USED_PROPERTY_KEY);
        boolean workflowCompleted = evaluateWorkflowCompleted(firstRun != null, signalPropertyKeys);

        boolean completed = evaluateCompleted(workflowCompleted, signalPropertyKeys);

        return new AutomationGettingStartedDTO(
            aiHubAvailable, aiHubUsed, completed, !projectDeployments.isEmpty(), firstRun,
            hasTaskType(workflows, HTTP_CLIENT, HTTP_CLIENT_GET), lastFailedRun, isLive(projectDeployments),
            hasTaskType(workflows, LOGGER, null), mcpAvailable, mcpUsed, !projects.isEmpty(), published,
            workflowCompleted, !projectWorkflows.isEmpty());
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE')")
    @Transactional
    public boolean isAutomationGettingStartedCompleted(long workspaceId) {
        Set<String> signalPropertyKeys = getSignalPropertyKeys();

        boolean workflowCompletedSaved =
            signalPropertyKeys.contains(AutomationGettingStartedConstants.WORKFLOW_COMPLETED_PROPERTY_KEY);

        if (evaluateCompleted(workflowCompletedSaved, signalPropertyKeys)) {
            return true;
        }

        List<Long> projectDeploymentIds = getProjectDeploymentIds(getProjectDeployments());

        boolean workflowCompleted = evaluateWorkflowCompleted(
            fetchLatestRun(Job.Status.COMPLETED, projectDeploymentIds) != null, signalPropertyKeys);

        return evaluateCompleted(workflowCompleted, signalPropertyKeys);
    }

    private static boolean isAiHubAvailable(ApplicationProperties applicationProperties) {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Copilot copilot = ai.getCopilot();
        ApplicationProperties.Ai.Hub hub = ai.getHub();

        return applicationProperties.getEdition() == ApplicationProperties.Edition.EE && copilot.isEnabled() &&
            hub.isEnabled();
    }

    private static boolean isMcpAvailable(ApplicationProperties applicationProperties) {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Mcp mcp = ai.getMcp();

        ApplicationProperties.Ai.Mcp.Server server = mcp.getServer();

        return server.isEnabled();
    }

    private boolean isAiTrackCompleted(Set<String> signalPropertyKeys) {
        if (!mcpAvailable && !aiHubAvailable) {
            return false;
        }

        if (mcpAvailable && !signalPropertyKeys.contains(AutomationGettingStartedConstants.MCP_USED_PROPERTY_KEY)) {
            return false;
        }

        return !aiHubAvailable ||
            signalPropertyKeys.contains(AutomationGettingStartedConstants.AI_HUB_USED_PROPERTY_KEY);
    }

    private boolean evaluateCompleted(boolean workflowCompleted, Set<String> signalPropertyKeys) {
        if (signalPropertyKeys.contains(AutomationGettingStartedConstants.COMPLETED_PROPERTY_KEY)) {
            return true;
        }

        if (workflowCompleted || isAiTrackCompleted(signalPropertyKeys)) {
            completedSignalRecorder.record();

            return true;
        }

        return false;
    }

    private boolean evaluateWorkflowCompleted(boolean firstRunExists, Set<String> signalPropertyKeys) {
        if (firstRunExists) {
            workflowCompletedSignalRecorder.record();

            return true;
        }

        return signalPropertyKeys.contains(AutomationGettingStartedConstants.WORKFLOW_COMPLETED_PROPERTY_KEY);
    }

    private Set<String> getSignalPropertyKeys() {
        List<Property> properties =
            propertyService.getProperties(SIGNAL_PROPERTY_KEYS, Property.Scope.AUTOMATION, null);

        return properties.stream()
            .map(Property::getKey)
            .collect(Collectors.toSet());
    }

    private @Nullable AutomationGettingStartedRunDTO fetchLatestRun(
        Job.Status status, List<Long> projectDeploymentIds) {

        if (projectDeploymentIds.isEmpty()) {
            return null;
        }

        Page<Long> jobIdPage = principalJobService.getJobIds(
            status, null, null, projectDeploymentIds, PlatformType.AUTOMATION, List.of(), true, 0);

        List<Long> jobIds = jobIdPage.getContent();

        if (jobIds.isEmpty()) {
            return null;
        }

        long jobId = jobIds.getFirst();

        Job job = jobService.getJob(jobId);

        long projectDeploymentId = principalJobService.getJobPrincipalId(jobId, PlatformType.AUTOMATION);

        Optional<ProjectDeployment> projectDeploymentOptional =
            projectDeploymentService.fetchProjectDeployment(projectDeploymentId);

        Boolean projectDeploymentEnabled = null;

        if (projectDeploymentOptional.isPresent()) {
            ProjectDeployment projectDeployment = projectDeploymentOptional.get();

            projectDeploymentEnabled = projectDeployment.isEnabled();
        }

        Instant date = job.getEndDate() == null ? job.getStartDate() : job.getEndDate();

        return new AutomationGettingStartedRunDTO(
            jobId, job.getStatus(), date, getErrorMessage(job, jobId), projectDeploymentId, projectDeploymentEnabled);
    }

    private @Nullable String getErrorMessage(Job job, long jobId) {
        ExecutionError executionError = job.getError();

        if (executionError != null) {
            return executionError.getMessage();
        }

        if (job.getStatus() != Job.Status.FAILED) {
            return null;
        }

        List<TaskExecution> failedTaskExecutions = taskExecutionService.getLatestAttemptFailedLeafJobTaskExecutions(
            jobId, List.of(), 0, 1);

        return failedTaskExecutions.stream()
            .map(TaskExecution::getError)
            .filter(Objects::nonNull)
            .map(ExecutionError::getMessage)
            .findFirst()
            .orElse(null);
    }

    private static Set<Long> getWorkspaceProjectDeploymentIds(
        long workspaceId, List<Project> projects, List<ProjectDeployment> projectDeployments) {

        Set<Long> workspaceProjectIds = projects.stream()
            .filter(project -> Objects.equals(project.getWorkspaceId(), workspaceId))
            .map(Project::getId)
            .collect(Collectors.toSet());

        return projectDeployments.stream()
            .filter(projectDeployment -> workspaceProjectIds.contains(projectDeployment.getProjectId()))
            .map(ProjectDeployment::getId)
            .collect(Collectors.toSet());
    }

    private static @Nullable AutomationGettingStartedRunDTO hideRunDetailsOutsideWorkspace(
        @Nullable AutomationGettingStartedRunDTO run, Set<Long> workspaceProjectDeploymentIds) {

        if (run == null || workspaceProjectDeploymentIds.contains(run.projectDeploymentId())) {
            return run;
        }

        return new AutomationGettingStartedRunDTO(
            run.jobId(), run.status(), run.date(), null, run.projectDeploymentId(), null);
    }

    private static List<Long> getProjectDeploymentIds(List<ProjectDeployment> projectDeployments) {
        return projectDeployments.stream()
            .map(ProjectDeployment::getId)
            .toList();
    }

    private List<ProjectDeployment> getProjectDeployments() {
        return projectDeploymentService.getProjectDeployments(false, Environment.DEVELOPMENT, null, null, null);
    }

    private List<Workflow> getWorkflows(List<ProjectWorkflow> projectWorkflows) {
        List<String> workflowIds = projectWorkflows.stream()
            .map(ProjectWorkflow::getWorkflowId)
            .distinct()
            .toList();

        if (workflowIds.isEmpty()) {
            return List.of();
        }

        return workflowService.getWorkflows(workflowIds);
    }

    private boolean isLive(List<ProjectDeployment> projectDeployments) {
        List<Long> enabledProjectDeploymentIds = projectDeployments.stream()
            .filter(ProjectDeployment::isEnabled)
            .map(ProjectDeployment::getId)
            .toList();

        if (enabledProjectDeploymentIds.isEmpty()) {
            return false;
        }

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(enabledProjectDeploymentIds);

        return projectDeploymentWorkflows.stream()
            .anyMatch(ProjectDeploymentWorkflow::isEnabled);
    }

    private static boolean hasTaskType(
        List<Workflow> workflows, String componentName, @Nullable String operationName) {

        for (Workflow workflow : workflows) {
            for (WorkflowTask workflowTask : workflow.getTasks(true)) {
                if (matchesType(workflowTask.getType(), componentName, operationName)) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean matchesType(@Nullable String type, String componentName, @Nullable String operationName) {
        if (type == null) {
            return false;
        }

        String[] typeParts = type.split("/");

        if (typeParts.length != 3 || !componentName.equals(typeParts[0])) {
            return false;
        }

        return operationName == null || operationName.equals(typeParts[2]);
    }
}
