/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.security.SkipAutomationAuthorization;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowDetails;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowDetailsResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowPostProcessor;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowReference;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.WorkflowNextRunCalculator;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.util.InternalOnlyInputUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
@ConditionalOnEEVersion
@SkipAutomationAuthorization
public class ConnectedUserWorkflowDetailsResolverImpl implements ConnectedUserWorkflowDetailsResolver {

    private static final String DEFAULT_NAME = "Untitled workflow";

    private final ConnectedUserProjectService connectedUserProjectService;
    private final JobService jobService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowConnectionSlot workflowConnectionSlot;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ConnectedUserWorkflowDetailsResolverImpl(
        ConnectedUserProjectService connectedUserProjectService, JobService jobService,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectWorkflowService projectWorkflowService, WorkflowConnectionSlot workflowConnectionSlot,
        WorkflowService workflowService) {

        this.connectedUserProjectService = connectedUserProjectService;
        this.jobService = jobService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowConnectionSlot = workflowConnectionSlot;
        this.workflowService = workflowService;
    }

    @Override
    public Optional<ConnectedUserWorkflowReference>
        fetchConnectedUserWorkflow(ConnectedUserRun connectedUserRun, String workflowUuid) {
        return getConnectedUserWorkflows(connectedUserRun).stream()
            .filter(connectedUserWorkflowReference -> Objects.equals(connectedUserWorkflowReference.workflowUuid(),
                workflowUuid))
            .findFirst();
    }

    @Override
    public Optional<ConnectedUserWorkflowRunTarget>
        fetchRunTarget(ConnectedUserWorkflowReference connectedUserWorkflowReference) {
        Optional<ProjectDeploymentWorkflow> projectDeploymentWorkflowOptional = projectDeploymentWorkflowService
            .fetchProjectDeploymentWorkflow(
                connectedUserWorkflowReference.projectDeploymentId(), connectedUserWorkflowReference.workflowId());

        if (projectDeploymentWorkflowOptional.isEmpty()) {
            return Optional.empty();
        }

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowOptional.get();

        String missingConnectionComponentName = workflowConnectionSlot.findMissingRequiredComponentName(
            connectedUserWorkflowReference.workflowId(), projectDeploymentWorkflow.getConnections());

        return Optional.of(
            new ConnectedUserWorkflowRunTarget(
                connectedUserWorkflowReference.workflowId(), connectedUserWorkflowReference.projectDeploymentId(),
                missingConnectionComponentName, projectDeploymentWorkflow.getInputs()));
    }

    @Override
    public List<ConnectedUserWorkflowReference> getConnectedUserWorkflows(ConnectedUserRun connectedUserRun) {
        Optional<ConnectedUserProject> connectedUserProjectOptional =
            connectedUserProjectService.fetchConnectUserProject(
                connectedUserRun.externalUserId(), connectedUserRun.environment());

        if (connectedUserProjectOptional.isEmpty()) {
            return List.of();
        }

        ConnectedUserProject connectedUserProject = connectedUserProjectOptional.get();

        long projectId = connectedUserProject.getProjectId();

        Optional<ProjectDeployment> projectDeploymentOptional = projectDeploymentService.fetchProjectDeployment(
            projectId, connectedUserRun.environment());

        if (projectDeploymentOptional.isEmpty()) {
            return List.of();
        }

        ProjectDeployment projectDeployment = projectDeploymentOptional.get();

        long projectDeploymentId = projectDeployment.getId();

        List<ConnectedUserWorkflowReference> connectedUserWorkflowReferences = new ArrayList<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            Map<String, ?> inputs = projectDeploymentWorkflow.getInputs();

            if (!(inputs.get(ConnectedUserWorkflowPostProcessor.GROUP_INPUT) instanceof String group) ||
                StringUtils.isBlank(group)) {

                continue;
            }

            String workflowId = projectDeploymentWorkflow.getWorkflowId();

            String workflowUuid = projectWorkflowService.getProjectWorkflowUuid(projectDeploymentId, workflowId);

            if (Objects.equals(workflowUuid, connectedUserRun.agentWorkflowUuid())) {
                continue;
            }

            if (!isGroupInputInternalOnly(workflowId)) {
                continue;
            }

            connectedUserWorkflowReferences.add(
                new ConnectedUserWorkflowReference(
                    workflowUuid, workflowId, projectId, projectDeploymentId, group,
                    projectDeployment.isEnabled() && projectDeploymentWorkflow.isEnabled(),
                    getCreatedDate(projectId, workflowUuid)));
        }

        return connectedUserWorkflowReferences;
    }

    private boolean isGroupInputInternalOnly(String workflowId) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        Set<String> internalOnlyInputNames = InternalOnlyInputUtils.getInternalOnlyInputNames(workflow);

        return internalOnlyInputNames.contains(ConnectedUserWorkflowPostProcessor.GROUP_INPUT);
    }

    @Override
    public ConnectedUserWorkflowDetails getDetails(ConnectedUserWorkflowReference connectedUserWorkflowReference) {
        Workflow workflow = workflowService.getWorkflow(connectedUserWorkflowReference.workflowId());

        String label = workflow.getLabel();

        String name = StringUtils.isBlank(label) ? DEFAULT_NAME : label;

        Instant nextRun = null;

        if (connectedUserWorkflowReference.enabled()) {
            nextRun = WorkflowNextRunCalculator.calculate(workflow, Instant.now());
        }

        Optional<Job> lastJobOptional = fetchLastJob(
            connectedUserWorkflowReference.projectId(), connectedUserWorkflowReference.workflowUuid());

        @Nullable
        String lastRunStatus = null;
        @Nullable
        Instant lastRunDate = null;

        if (lastJobOptional.isPresent()) {
            Job lastJob = lastJobOptional.get();

            Job.Status lastJobStatus = lastJob.getStatus();

            lastRunStatus = lastJobStatus.name();
            lastRunDate = lastJob.getStartDate();
        }

        return new ConnectedUserWorkflowDetails(name, nextRun, lastRunStatus, lastRunDate);
    }

    private @Nullable Instant getCreatedDate(long projectId, String workflowUuid) {
        return projectWorkflowService.getProjectWorkflows(projectId, workflowUuid)
            .stream()
            .map(ProjectWorkflow::getCreatedDate)
            .filter(Objects::nonNull)
            .min(Comparator.naturalOrder())
            .orElse(null);
    }

    private Optional<Job> fetchLastJob(long projectId, String workflowUuid) {
        List<String> workflowIds = projectWorkflowService.getProjectWorkflows(projectId, workflowUuid)
            .stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        return jobService.fetchLastWorkflowJob(workflowIds);
    }
}
