/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.Validate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Finds a job that belongs to a connected user. Every refusal is an {@link AccessDeniedException}, which is answered
 * with a constant body, so a caller cannot tell a job of another connected user or environment from one that does not
 * exist. Its message names the cause for the log only.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ConnectedUserJobResolver {

    private final ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver;
    private final ConnectedUserService connectedUserService;
    private final IntegrationInstanceService integrationInstanceService;
    private final JobService jobService;
    private final PrincipalJobService principalJobService;
    private final ProjectDeploymentService projectDeploymentService;
    private final TaskExecutionService taskExecutionService;

    @SuppressFBWarnings("EI")
    public ConnectedUserJobResolver(
        ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver,
        ConnectedUserService connectedUserService, IntegrationInstanceService integrationInstanceService,
        JobService jobService, PrincipalJobService principalJobService,
        ProjectDeploymentService projectDeploymentService, TaskExecutionService taskExecutionService) {

        this.connectedUserProjectDeploymentResolver = connectedUserProjectDeploymentResolver;
        this.connectedUserService = connectedUserService;
        this.integrationInstanceService = integrationInstanceService;
        this.jobService = jobService;
        this.principalJobService = principalJobService;
        this.projectDeploymentService = projectDeploymentService;
        this.taskExecutionService = taskExecutionService;
    }

    public ConnectedUserJob resolve(String externalUserId, long environmentId, long jobId) {
        ConnectedUser connectedUser = connectedUserService.fetchConnectedUser(externalUserId, environmentId)
            .orElseThrow(() -> accessDenied(jobId, "the connected user does not exist in the environment"));

        long connectedUserId = Validate.notNull(connectedUser.getId(), "id");

        Job job = jobService.fetchJob(jobId)
            .orElseThrow(() -> accessDenied(jobId, "it does not exist"));

        long rootJobId = getRootJobId(job);

        Optional<Long> integrationInstanceIdOptional = principalJobService.fetchJobPrincipalId(
            rootJobId, PlatformType.EMBEDDED);

        if (integrationInstanceIdOptional.isPresent()) {
            long integrationInstanceId = integrationInstanceIdOptional.get();

            checkIntegrationInstance(jobId, integrationInstanceId, connectedUserId);

            return new ConnectedUserJob(job, connectedUserId, integrationInstanceId, PlatformType.EMBEDDED);
        }

        long projectDeploymentId = principalJobService.fetchJobPrincipalId(rootJobId, PlatformType.AUTOMATION)
            .orElseThrow(() -> accessDenied(jobId, "it has no integration instance or project deployment"));

        checkProjectDeployment(jobId, projectDeploymentId, connectedUserId, environmentId);

        return new ConnectedUserJob(job, connectedUserId, projectDeploymentId, PlatformType.AUTOMATION);
    }

    private static AccessDeniedException accessDenied(long jobId, String cause) {
        return new AccessDeniedException("Workflow execution id=%s is refused: %s".formatted(jobId, cause));
    }

    private void checkIntegrationInstance(long jobId, long integrationInstanceId, long connectedUserId) {
        List<IntegrationInstance> integrationInstances = integrationInstanceService.getIntegrationInstances(
            List.of(integrationInstanceId));

        if (integrationInstances.isEmpty()) {
            throw accessDenied(jobId, "integration instance id=%s does not exist".formatted(integrationInstanceId));
        }

        IntegrationInstance integrationInstance = integrationInstances.getFirst();

        if (!Objects.equals(integrationInstance.getConnectedUserId(), connectedUserId)) {
            throw accessDenied(
                jobId, "integration instance id=%s belongs to another connected user".formatted(integrationInstanceId));
        }
    }

    private void checkProjectDeployment(
        long jobId, long projectDeploymentId, long connectedUserId, long environmentId) {

        ProjectDeployment projectDeployment = projectDeploymentService.fetchProjectDeployment(projectDeploymentId)
            .orElseThrow(
                () -> accessDenied(
                    jobId, "project deployment id=%s does not exist".formatted(projectDeploymentId)));

        if (projectDeployment.getEnvironmentId() != environmentId) {
            throw accessDenied(
                jobId, "project deployment id=%s belongs to another environment".formatted(projectDeploymentId));
        }

        Map<Long, Long> connectedUserIds = connectedUserProjectDeploymentResolver.getConnectedUserIds(
            List.of(projectDeploymentId));

        if (!Objects.equals(connectedUserIds.get(projectDeploymentId), connectedUserId)) {
            throw accessDenied(
                jobId,
                "project deployment id=%s does not belong to the connected user".formatted(projectDeploymentId));
        }
    }

    /**
     * Only the root job of a subflow chain has a principal. A chain that is broken or cyclic has no root that proves
     * ownership, so it is refused.
     */
    private long getRootJobId(Job job) {
        long jobId = Validate.notNull(job.getId(), "id");

        Job currentJob = job;
        Long parentTaskExecutionId = currentJob.getParentTaskExecutionId();
        Set<Long> visitedJobIds = new HashSet<>();

        while (parentTaskExecutionId != null) {
            if (!visitedJobIds.add(Validate.notNull(currentJob.getId(), "id"))) {
                throw accessDenied(jobId, "its chain of parent executions is cyclic");
            }

            currentJob = taskExecutionService.fetchTaskExecution(parentTaskExecutionId)
                .map(TaskExecution::getJobId)
                .flatMap(jobService::fetchJob)
                .orElseThrow(() -> accessDenied(jobId, "its chain of parent executions is broken"));

            parentTaskExecutionId = currentJob.getParentTaskExecutionId();
        }

        return Validate.notNull(currentJob.getId(), "id");
    }

    @SuppressFBWarnings("EI")
    public record ConnectedUserJob(Job job, long connectedUserId, long principalId, PlatformType type) {
    }
}
