/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import static com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO.buildHierarchy;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.execution.domain.PrincipalJob;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.dto.FocusPathElementDTO;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionChildrenPageDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionScopeDTO;
import com.bytechef.platform.workflow.execution.facade.LazyTaskExecutionTreeBuilder;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class IntegrationWorkflowExecutionFacadeImpl implements IntegrationWorkflowExecutionFacade {

    private static final String EXECUTION_DETAILS_VIEW = "EXECUTION_DETAILS_VIEW";

    private static final Logger log = LoggerFactory.getLogger(IntegrationWorkflowExecutionFacadeImpl.class);

    private final ComponentDefinitionService componentDefinitionService;
    private final ConnectedUserService connectedUserService;
    private final ContextService contextService;
    private final EnvironmentService environmentService;
    private final Evaluator evaluator;
    private final PermissionService permissionService;
    private final PrincipalJobService principalJobService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceService integrationInstanceService;
    private final IntegrationService integrationService;
    private final IntegrationWorkflowService integrationWorkflowService;
    private final JobService jobService;
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final TriggerExecutionService triggerExecutionService;
    private final TriggerFileStorage triggerFileStorage;
    private final WorkflowService workflowService;
    private final LazyTaskExecutionTreeBuilder lazyTaskExecutionTreeBuilder;

    @SuppressFBWarnings("EI")
    public IntegrationWorkflowExecutionFacadeImpl(
        ComponentDefinitionService componentDefinitionService, ConnectedUserService connectedUserService,
        ContextService contextService, EnvironmentService environmentService, Evaluator evaluator,
        @Lazy PermissionService permissionService, PrincipalJobService principalJobService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceService integrationInstanceService,
        IntegrationService integrationService, IntegrationWorkflowService integrationWorkflowService,
        JobService jobService,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage, TriggerExecutionService triggerExecutionService,
        TriggerFileStorage triggerFileStorage, WorkflowService workflowService) {

        this.componentDefinitionService = componentDefinitionService;
        this.connectedUserService = connectedUserService;
        this.contextService = contextService;
        this.environmentService = environmentService;
        this.evaluator = evaluator;
        this.permissionService = permissionService;
        this.principalJobService = principalJobService;
        this.integrationInstanceService = integrationInstanceService;
        this.integrationWorkflowService = integrationWorkflowService;
        this.jobService = jobService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationService = integrationService;
        this.taskDispatcherDefinitionService = taskDispatcherDefinitionService;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
        this.triggerExecutionService = triggerExecutionService;
        this.triggerFileStorage = triggerFileStorage;
        this.workflowService = workflowService;

        this.lazyTaskExecutionTreeBuilder = new LazyTaskExecutionTreeBuilder(
            taskExecutionService, jobService, this::createListTaskExecutionDTOConverter);
    }

    @Override
    @Transactional(readOnly = true)
    public WorkflowExecutionDTO getConnectedUserWorkflowExecution(String externalUserId, long environmentId, long id) {
        ConnectedUser connectedUser = connectedUserService.fetchConnectedUser(externalUserId, environmentId)
            .orElseThrow(() -> new AccessDeniedException("Access is denied"));

        Job job = jobService.fetchJob(id)
            .orElseThrow(() -> new AccessDeniedException("Access is denied"));

        Long integrationInstanceId = OptionalUtils.orElse(
            principalJobService.fetchJobPrincipalId(getRootJobId(job), PlatformType.EMBEDDED), null);

        if (integrationInstanceId == null) {
            throw new AccessDeniedException("Access is denied");
        }

        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(
            integrationInstanceId);

        if (!Objects.equals(integrationInstance.getConnectedUserId(), connectedUser.getId())) {
            throw new AccessDeniedException("Access is denied");
        }

        return toWorkflowExecutionDTO(id, false);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<WorkflowExecutionDTO> getConnectedUserWorkflowExecutions(
        String externalUserId, long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long integrationInstanceConfigurationId, int pageNumber) {

        ConnectedUser connectedUser = OptionalUtils.orElse(
            connectedUserService.fetchConnectedUser(externalUserId, environmentId), null);

        if (connectedUser == null) {
            return Page.empty();
        }

        Environment environment = environmentService.getEnvironment(environmentId);

        List<Long> integrationInstanceIds = integrationInstanceService
            .getConnectedUserIntegrationInstances(Validate.notNull(connectedUser.getId(), "id"), environment)
            .stream()
            .filter(integrationInstance -> integrationInstanceConfigurationId == null ||
                Objects.equals(
                    integrationInstance.getIntegrationInstanceConfigurationId(), integrationInstanceConfigurationId))
            .map(IntegrationInstance::getId)
            .toList();

        if (integrationInstanceIds.isEmpty()) {
            return Page.empty();
        }

        List<String> workflowIds = CollectionUtils.map(
            integrationWorkflowService.getIntegrationWorkflows(), IntegrationWorkflow::getWorkflowId);

        if (workflowIds.isEmpty()) {
            return Page.empty();
        }

        Page<Long> jobIdsPage = principalJobService.getJobIds(
            jobStatus, jobStartDate, jobEndDate, integrationInstanceIds, PlatformType.EMBEDDED, workflowIds, true,
            pageNumber);

        List<Long> jobIds = jobIdsPage.getContent();

        if (jobIds.isEmpty()) {
            return new PageImpl<>(List.of(), jobIdsPage.getPageable(), jobIdsPage.getTotalElements());
        }

        return new PageImpl<>(
            toWorkflowExecutionDTOs(jobIds, null), jobIdsPage.getPageable(), jobIdsPage.getTotalElements());
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Job', 'EXECUTION_VIEW')")
    @Transactional(readOnly = true)
    public WorkflowExecutionDTO getWorkflowExecution(long id) {
        return getWorkflowExecution(id, false);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Job', 'EXECUTION_VIEW')")
    @Transactional(readOnly = true)
    public WorkflowExecutionDTO getWorkflowExecution(long id, boolean lazy) {
        WorkflowExecutionDTO workflowExecutionDTO = toWorkflowExecutionDTO(id, lazy);

        return permissionService.hasResourceScope(id, "Job", EXECUTION_DETAILS_VIEW)
            ? workflowExecutionDTO : workflowExecutionDTO.withoutDetails();
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Job', 'EXECUTION_VIEW')")
    @Transactional(readOnly = true)
    public @Nullable Environment getWorkflowExecutionEnvironment(long id) {
        Job job = jobService.getJob(id);
        Long parentTaskExecutionId = job.getParentTaskExecutionId();
        Set<Long> visitedJobIds = new HashSet<>();

        while (parentTaskExecutionId != null) {
            if (!visitedJobIds.add(Validate.notNull(job.getId(), "id"))) {
                throw new IllegalStateException("Cyclic subflow job chain at job id=" + job.getId());
            }

            Optional<Job> parentJobOptional = taskExecutionService.fetchTaskExecution(parentTaskExecutionId)
                .map(TaskExecution::getJobId)
                .flatMap(jobService::fetchJob);

            if (parentJobOptional.isEmpty()) {
                return null;
            }

            job = parentJobOptional.get();
            parentTaskExecutionId = job.getParentTaskExecutionId();
        }

        long integrationInstanceId = principalJobService.getJobPrincipalId(
            Validate.notNull(job.getId(), "id"), PlatformType.EMBEDDED);

        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(
            integrationInstanceId);

        IntegrationInstanceConfiguration integrationInstanceConfiguration =
            integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(
                integrationInstance.getIntegrationInstanceConfigurationId());

        return integrationInstanceConfiguration.getEnvironment();
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Job', 'EXECUTION_VIEW')")
    @Transactional(readOnly = true)
    public TaskExecutionDTO getWorkflowExecutionTaskExecution(long id, long taskExecutionId) {
        TaskExecution taskExecution = getRequestedTaskExecution(taskExecutionId);

        validateTaskExecutionBelongsToJob(id, taskExecution, taskExecutionId);

        JobDTO childJob = lazyTaskExecutionTreeBuilder.getChildJob(taskExecutionId);

        if (!permissionService.hasResourceScope(id, "Job", EXECUTION_DETAILS_VIEW)) {
            return toTaskExecutionDTO(taskExecution, childJob, false).withoutDetails();
        }

        return toTaskExecutionDTO(taskExecution, childJob, true);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Job', 'EXECUTION_VIEW')")
    @Transactional(readOnly = true)
    public TaskExecutionChildrenPageDTO getWorkflowExecutionTaskExecutionChildren(
        long id, long taskExecutionId, int pageNumber, int pageSize) {

        TaskExecution taskExecution = getRequestedTaskExecution(taskExecutionId);

        validateTaskExecutionBelongsToJob(id, taskExecution, taskExecutionId);

        TaskExecutionChildrenPageDTO taskExecutionChildrenPageDTO = lazyTaskExecutionTreeBuilder.getChildrenPage(
            taskExecution, pageNumber, pageSize);

        return permissionService.hasResourceScope(id, "Job", EXECUTION_DETAILS_VIEW)
            ? taskExecutionChildrenPageDTO : taskExecutionChildrenPageDTO.withoutDetails();
    }

    private long getRootJobId(Job job) {
        Job currentJob = job;
        Long parentTaskExecutionId = currentJob.getParentTaskExecutionId();
        Set<Long> visitedJobIds = new HashSet<>();

        while (parentTaskExecutionId != null) {
            if (!visitedJobIds.add(Validate.notNull(currentJob.getId(), "id"))) {
                throw new IllegalStateException("Cyclic subflow job chain at job id=" + currentJob.getId());
            }

            Optional<Job> parentJobOptional = taskExecutionService.fetchTaskExecution(parentTaskExecutionId)
                .map(TaskExecution::getJobId)
                .flatMap(jobService::fetchJob);

            if (parentJobOptional.isEmpty()) {
                log.warn(
                    "Parent job of job id={} not found through parent task execution id={}", currentJob.getId(),
                    parentTaskExecutionId);

                break;
            }

            currentJob = parentJobOptional.get();
            parentTaskExecutionId = currentJob.getParentTaskExecutionId();
        }

        return Validate.notNull(currentJob.getId(), "id");
    }

    private TaskExecution getRequestedTaskExecution(long taskExecutionId) {
        return taskExecutionService.fetchTaskExecution(taskExecutionId)
            .orElseThrow(() -> new NoSuchElementException("Task execution " + taskExecutionId + " not found"));
    }

    private void validateTaskExecutionBelongsToJob(long id, TaskExecution taskExecution, long taskExecutionId) {
        long currentJobId = Objects.requireNonNull(taskExecution.getJobId());
        Set<Long> visitedJobIds = new HashSet<>();

        while (currentJobId != id) {
            if (!visitedJobIds.add(currentJobId)) {
                throw new IllegalStateException("Cyclic subflow job chain at job id=" + currentJobId);
            }

            Job job = jobService.getJob(currentJobId);

            Long parentTaskExecutionId = job.getParentTaskExecutionId();

            if (parentTaskExecutionId == null) {
                throw new IllegalArgumentException(
                    "Task execution " + taskExecutionId + " does not belong to workflow execution " + id);
            }

            TaskExecution parentTaskExecution = taskExecutionService.getTaskExecution(parentTaskExecutionId);

            currentJobId = Objects.requireNonNull(parentTaskExecution.getJobId());
        }
    }

    @Override
    @PreAuthorize("hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId)")
    @Transactional(readOnly = true)
    public Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long integrationId, Long integrationInstanceConfigurationId, Long connectedUserId, String workflowId,
        int pageNumber) {

        WorkflowExecutionScopeDTO workflowExecutionScopeDTO = getWorkflowExecutionScope(
            environmentId, integrationId, integrationInstanceConfigurationId, connectedUserId, workflowId);

        if (workflowExecutionScopeDTO == null) {
            return Page.empty();
        }

        Page<Long> jobIdsPage = principalJobService.getJobIds(
            jobStatus, jobStartDate, jobEndDate, workflowExecutionScopeDTO.principalIds(), PlatformType.EMBEDDED,
            workflowExecutionScopeDTO.workflowIds(), true, pageNumber);

        List<Long> jobIds = jobIdsPage.getContent();

        if (jobIds.isEmpty()) {
            return Page.empty();
        }

        return new PageImpl<>(
            redactWorkflowExecutionDTOs(toWorkflowExecutionDTOs(jobIds, integrationId)), jobIdsPage.getPageable(),
            jobIdsPage.getTotalElements());
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('EXECUTION_VIEW')")
    @Transactional(readOnly = true)
    public List<WorkflowExecutionDTO> getWorkflowExecutions(List<Long> jobIds) {
        if (jobIds.isEmpty()) {
            return List.of();
        }

        return redactWorkflowExecutionDTOs(toWorkflowExecutionDTOs(jobIds, null));
    }

    @Override
    @PreAuthorize("#connectedUserId != null ? "
        + "(hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and "
        + "hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW')) : "
        + "(hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and "
        + "hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId))")
    @Transactional(readOnly = true)
    public @Nullable WorkflowExecutionScopeDTO getWorkflowExecutionScope(
        @Nullable Long environmentId, @Nullable Long connectedUserId) {

        return getWorkflowExecutionScope(environmentId, null, null, connectedUserId, null);
    }

    private @Nullable WorkflowExecutionScopeDTO getWorkflowExecutionScope(
        @Nullable Long environmentId, @Nullable Long integrationId, @Nullable Long integrationInstanceConfigurationId,
        @Nullable Long connectedUserId, @Nullable String workflowId) {

        List<String> workflowIds = resolveWorkflowIds(workflowId, integrationId);

        if (workflowIds.isEmpty()) {
            return null;
        }

        List<Long> integrationInstanceIds = resolveIntegrationInstanceIds(
            environmentId, integrationInstanceConfigurationId, connectedUserId);

        if (integrationInstanceIds.isEmpty()) {
            return null;
        }

        return new WorkflowExecutionScopeDTO(PlatformType.EMBEDDED, integrationInstanceIds, workflowIds, List.of());
    }

    private WorkflowExecutionDTO toWorkflowExecutionDTO(long id, boolean lazy) {
        Job job = jobService.getJob(id);

        JobDTO jobDTO;
        List<FocusPathElementDTO> focusPath = null;
        Long taskExecutionCount = null;

        if (lazy) {
            List<TaskExecution> topLevelTaskExecutions = lazyTaskExecutionTreeBuilder.getTopLevelTaskExecutionRows(id);

            jobDTO = new JobDTO(job, null, lazyTaskExecutionTreeBuilder.decorate(topLevelTaskExecutions));
            focusPath = lazyTaskExecutionTreeBuilder.getFocusPath(id, topLevelTaskExecutions);
            taskExecutionCount = lazyTaskExecutionTreeBuilder.countTaskExecutions(id, topLevelTaskExecutions);
        } else {
            jobDTO = toJobDTO(job, false);
        }

        long rootJobId = getRootJobId(job);
        Integration integration = integrationService.getWorkflowIntegration(jobDTO.workflowId());

        long integrationInstanceId = principalJobService.getJobPrincipalId(rootJobId, PlatformType.EMBEDDED);

        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(
            integrationInstanceId);

        IntegrationInstanceConfiguration integrationInstanceConfiguration =
            integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(
                integrationInstance.getIntegrationInstanceConfigurationId())
                .withoutConnectionParameters();

        if (rootJobId != id &&
            !Objects.equals(integrationInstanceConfiguration.getIntegrationId(), integration.getId())) {

            integrationInstance = null;
            integrationInstanceConfiguration = null;
        }

        return new WorkflowExecutionDTO(
            Validate.notNull(jobDTO.id(), "id"), integration, integrationInstanceConfiguration, integrationInstance,
            jobDTO, workflowService.getWorkflow(jobDTO.workflowId()),
            getTriggerExecutionDTO(
                integrationInstance == null ? null : integrationInstanceId,
                OptionalUtils.orElse(
                    triggerExecutionService.fetchJobTriggerExecution(Validate.notNull(job.getId(), "id")), null),
                job),
            focusPath, taskExecutionCount);
    }

    private List<WorkflowExecutionDTO> toWorkflowExecutionDTOs(List<Long> jobIds, @Nullable Long integrationId) {
        List<Job> jobs = jobService.getJobs(jobIds);

        Map<Long, Job> jobMap = jobs.stream()
            .collect(Collectors.toMap(job -> Validate.notNull(job.getId(), "id"), Function.identity()));

        List<Integration> integrations = new ArrayList<>();

        if (integrationId == null) {
            integrations.addAll(integrationService.getIntegrations());
        } else {
            integrations.add(integrationService.getIntegration(integrationId));
        }

        List<Workflow> workflows = workflowService.getWorkflows(CollectionUtils.map(jobs, Job::getWorkflowId));

        Map<Long, Integration> integrationMap = integrations.stream()
            .collect(Collectors.toMap(
                integration -> Validate.notNull(integration.getId(), "id"), Function.identity()));

        Map<String, Integration> workflowIntegrationMap = integrationWorkflowService
            .getIntegrationWorkflows(List.copyOf(integrationMap.keySet()))
            .stream()
            .collect(Collectors.toMap(
                IntegrationWorkflow::getWorkflowId,
                integrationWorkflow -> integrationMap.get(integrationWorkflow.getIntegrationId()),
                (integration, otherIntegration) -> integration));

        List<PrincipalJob> principalJobs = principalJobService.getPrincipalJobs(jobIds, PlatformType.EMBEDDED);

        Map<Long, Long> jobToPrincipalMap = principalJobs.stream()
            .collect(Collectors.toMap(PrincipalJob::getJobId, PrincipalJob::getPrincipalId));

        List<Long> integrationInstancesIds = principalJobs.stream()
            .map(PrincipalJob::getPrincipalId)
            .distinct()
            .toList();

        Map<Long, IntegrationInstance> integrationInstanceMap =
            integrationInstanceService.getIntegrationInstances(integrationInstancesIds)
                .stream()
                .collect(Collectors.toMap(
                    instance -> Validate.notNull(instance.getId(), "id"), Function.identity()));

        List<Long> integrationInstanceIntegrationInstanceConfigurationIds = integrationInstanceMap.values()
            .stream()
            .map(IntegrationInstance::getIntegrationInstanceConfigurationId)
            .distinct()
            .toList();

        Map<Long, IntegrationInstanceConfiguration> integrationInstanceConfigurationMap =
            integrationInstanceConfigurationService
                .getIntegrationInstanceConfigurations(integrationInstanceIntegrationInstanceConfigurationIds)
                .stream()
                .collect(Collectors.toMap(
                    integrationInstanceConfiguration -> Validate.notNull(
                        integrationInstanceConfiguration.getId(), "id"),
                    IntegrationInstanceConfiguration::withoutConnectionParameters));

        List<TriggerExecution> triggerExecutions = triggerExecutionService.getJobTriggerExecutions(jobIds);

        Map<Long, TriggerExecution> triggerExecutionByJobIdMap = new HashMap<>();

        for (TriggerExecution triggerExecution : triggerExecutions) {
            for (Long triggerJobId : triggerExecution.getJobIds()) {
                triggerExecutionByJobIdMap.putIfAbsent(triggerJobId, triggerExecution);
            }
        }

        return buildWorkflowExecutionDTOs(
            jobIds, jobMap, workflows, workflowIntegrationMap, jobToPrincipalMap, integrationInstanceMap,
            integrationInstanceConfigurationMap, triggerExecutionByJobIdMap);
    }

    private List<WorkflowExecutionDTO> redactWorkflowExecutionDTOs(List<WorkflowExecutionDTO> workflowExecutionDTOs) {
        Map<Long, Boolean> detailsVisibleByConfigurationId = new HashMap<>();
        Boolean[] tenantAdmin = new Boolean[1];
        List<WorkflowExecutionDTO> redactedDTOs = new ArrayList<>();

        for (WorkflowExecutionDTO workflowExecutionDTO : workflowExecutionDTOs) {
            boolean detailsVisible;
            IntegrationInstanceConfiguration configuration = workflowExecutionDTO.integrationInstanceConfiguration();

            if (workflowExecutionDTO.isTriggerOnly() || configuration == null) {
                if (tenantAdmin[0] == null) {
                    tenantAdmin[0] = permissionService.isTenantAdmin();
                }

                detailsVisible = tenantAdmin[0];
            } else {
                detailsVisible = detailsVisibleByConfigurationId.computeIfAbsent(
                    Validate.notNull(configuration.getId(), "id"),
                    configurationId -> permissionService.hasEmbeddedScope(
                        EXECUTION_DETAILS_VIEW, configuration.getEnvironment()));
            }

            redactedDTOs.add(detailsVisible ? workflowExecutionDTO : workflowExecutionDTO.withoutDetails());
        }

        return redactedDTOs;
    }

    /**
     * Publishing an integration version gives each workflow a new id, and a job records the id of the version it ran,
     * so a filter by integration or workflow must cover the workflow ids of every version, not only the draft's.
     */
    private List<String> resolveWorkflowIds(@Nullable String workflowId, @Nullable Long integrationId) {
        if (workflowId != null) {
            List<IntegrationWorkflow> integrationWorkflows = integrationWorkflowService.getIntegrationWorkflows();

            return CollectionUtils.findFirst(
                integrationWorkflows,
                integrationWorkflow -> Objects.equals(integrationWorkflow.getWorkflowId(), workflowId))
                .map(integrationWorkflow -> integrationWorkflows.stream()
                    .filter(curIntegrationWorkflow -> Objects.equals(
                        curIntegrationWorkflow.getUuidAsString(), integrationWorkflow.getUuidAsString()))
                    .map(IntegrationWorkflow::getWorkflowId)
                    .toList())
                .orElseGet(() -> List.of(workflowId));
        }

        if (integrationId != null) {
            return CollectionUtils.map(
                integrationWorkflowService.getIntegrationWorkflows(integrationId), IntegrationWorkflow::getWorkflowId);
        }

        return CollectionUtils.map(integrationWorkflowService.getIntegrationWorkflows(),
            IntegrationWorkflow::getWorkflowId);
    }

    /**
     * An embedded job's principal is the integration instance that ran it, one per connected user, so a filter by
     * instance configuration is resolved to that configuration's instances.
     */
    private List<Long> resolveIntegrationInstanceIds(
        @Nullable Long environmentId, @Nullable Long integrationInstanceConfigurationId,
        @Nullable Long connectedUserId) {

        List<Long> integrationInstanceConfigurationIds;

        if (integrationInstanceConfigurationId != null) {
            if (environmentId != null) {
                List<IntegrationInstanceConfiguration> integrationInstanceConfigurations =
                    integrationInstanceConfigurationService.getIntegrationInstanceConfigurations(
                        List.of(integrationInstanceConfigurationId));
                Environment environment = environmentService.getEnvironment(environmentId);

                if (integrationInstanceConfigurations.isEmpty()
                    || integrationInstanceConfigurations.getFirst()
                        .getEnvironment() != environment) {

                    return List.of();
                }
            }

            integrationInstanceConfigurationIds = List.of(integrationInstanceConfigurationId);
        } else {
            Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

            integrationInstanceConfigurationIds = integrationInstanceConfigurationService
                .getIntegrationInstanceConfigurations(environment, null, null)
                .stream()
                .map(IntegrationInstanceConfiguration::getId)
                .toList();
        }

        return integrationInstanceService
            .getIntegrationInstanceConfigurationIntegrationInstances(integrationInstanceConfigurationIds)
            .stream()
            .filter(integrationInstance -> connectedUserId == null ||
                Objects.equals(integrationInstance.getConnectedUserId(), connectedUserId))
            .map(IntegrationInstance::getId)
            .toList();
    }

    private List<WorkflowExecutionDTO> buildWorkflowExecutionDTOs(
        List<Long> jobIds, Map<Long, Job> jobMap, List<Workflow> workflows,
        Map<String, Integration> workflowIntegrationMap, Map<Long, Long> jobToPrincipalMap,
        Map<Long, IntegrationInstance> instanceMap, Map<Long, IntegrationInstanceConfiguration> configMap,
        Map<Long, TriggerExecution> triggerExecutionByJobIdMap) {

        List<WorkflowExecutionDTO> workflowExecutionDTOs = new ArrayList<>();

        for (Long jobIdEntry : jobIds) {
            Job job = jobMap.get(jobIdEntry);

            if (job == null) {
                if (log.isWarnEnabled()) {
                    log.warn("Skipping job id={}: job not found", jobIdEntry);
                }

                continue;
            }

            Long principalId = jobToPrincipalMap.get(jobIdEntry);

            IntegrationInstance integrationInstance =
                principalId == null ? null : instanceMap.get(principalId);

            if (principalId != null && integrationInstance == null && log.isWarnEnabled()) {
                log.warn("Job id={}: integration instance not found for principalId={}", jobIdEntry, principalId);
            }

            IntegrationInstanceConfiguration integrationInstanceConfiguration = null;

            if (integrationInstance != null) {
                integrationInstanceConfiguration = configMap.get(
                    integrationInstance.getIntegrationInstanceConfigurationId());

                if (integrationInstanceConfiguration == null && log.isWarnEnabled()) {
                    log.warn(
                        "Job id={}: integration instance configuration not found for configId={}",
                        jobIdEntry, integrationInstance.getIntegrationInstanceConfigurationId());
                }
            }

            TriggerExecution triggerExecution = triggerExecutionByJobIdMap.get(jobIdEntry);

            Optional<Workflow> workflowOptional = CollectionUtils.findFirst(
                workflows, workflow -> Objects.equals(workflow.getId(), job.getWorkflowId()));

            if (workflowOptional.isEmpty()) {
                if (log.isWarnEnabled()) {
                    log.warn("Skipping job id={}: workflow '{}' not found", job.getId(), job.getWorkflowId());
                }

                continue;
            }

            Integration integration = workflowIntegrationMap.get(job.getWorkflowId());

            if (integration == null) {
                if (log.isWarnEnabled()) {
                    log.warn(
                        "Skipping job id={}: no integration found for workflow '{}'", job.getId(), job.getWorkflowId());
                }

                continue;
            }

            workflowExecutionDTOs.add(
                new WorkflowExecutionDTO(
                    Validate.notNull(job.getId(), "id"), integration, integrationInstanceConfiguration,
                    integrationInstance, new JobDTO(job), workflowOptional.get(),
                    getTriggerExecutionDTO(principalId, triggerExecution, job)));
        }

        return workflowExecutionDTOs;
    }

    private DefinitionResult getDefinition(String type, Map<String, DefinitionResult> definitionResultCache) {
        return definitionResultCache.computeIfAbsent(type, this::resolveDefinition);
    }

    private DefinitionResult resolveDefinition(String type) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

        if (componentDefinitionService.hasComponentDefinition(
            workflowNodeType.name(), workflowNodeType.version())) {

            ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
                workflowNodeType.name(), workflowNodeType.version());

            return new DefinitionResult(componentDefinition.getTitle(), componentDefinition.getIcon());
        }

        return taskDispatcherDefinitionService.fetchTaskDispatcherDefinition(
            workflowNodeType.name(), workflowNodeType.version())
            .map(taskDispatcherDefinition -> new DefinitionResult(
                taskDispatcherDefinition.getTitle(), taskDispatcherDefinition.getIcon()))
            .orElseGet(() -> new DefinitionResult(workflowNodeType.name(), null));
    }

    private List<TaskExecutionDTO> getJobTaskExecutions(long jobId, boolean includeTaskData) {
        List<Long> childJobIds = jobService.getChildJobIds(jobId);
        Map<Long, Job> childJobMap = jobService.getJobs(childJobIds)
            .stream()
            .collect(Collectors.toMap(Job::getParentTaskExecutionId, Function.identity()));

        Map<String, DefinitionResult> definitionResultCache = new HashMap<>();

        List<TaskExecutionDTO> taskExecutionDTOs = CollectionUtils.map(
            taskExecutionService.getJobTaskExecutions(jobId),
            taskExecution -> toTaskExecutionDTO(
                taskExecution, toJobDTO(childJobMap.get(taskExecution.getId()), includeTaskData), includeTaskData,
                definitionResultCache));

        return buildHierarchy(taskExecutionDTOs);
    }

    TaskExecutionDTO toTaskExecutionDTO(TaskExecution taskExecution, JobDTO childJob, boolean includeTaskData) {
        return toTaskExecutionDTO(taskExecution, childJob, includeTaskData, new HashMap<>());
    }

    private TaskExecutionDTO toTaskExecutionDTO(
        TaskExecution taskExecution, JobDTO childJob, boolean includeTaskData,
        Map<String, DefinitionResult> definitionResultCache) {

        DefinitionResult definitionResult = getDefinition(taskExecution.getType(), definitionResultCache);

        Map<String, ?> input = null;
        Object output = null;

        if (includeTaskData) {
            Map<String, ?> context = taskFileStorage.readContextValue(
                contextService.peek(Objects.requireNonNull(taskExecution.getId()), Context.Classname.TASK_EXECUTION));
            WorkflowTask workflowTask = taskExecution.getWorkflowTask();

            input = workflowTask.evaluateParameters(context, evaluator, true);
            output = taskExecution.getOutput() == null
                ? null
                : taskFileStorage.readTaskExecutionOutput(taskExecution.getOutput());
        }

        return new TaskExecutionDTO(
            taskExecution, definitionResult.title(), definitionResult.icon(), input, output, childJob);
    }

    private @Nullable TriggerExecutionDTO getTriggerExecutionDTO(
        @Nullable Long integrationInstanceId, @Nullable TriggerExecution triggerExecution, Job job) {

        TriggerExecutionDTO triggerExecutionDTO = null;

        if (integrationInstanceId != null && triggerExecution != null) {
            DefinitionResult definitionResult = resolveDefinition(triggerExecution.getType());

            WorkflowTrigger workflowTrigger = triggerExecution.getWorkflowTrigger();

            Map<String, ?> workflowTriggerParameters = workflowTrigger.getParameters();

            Map<String, Object> inputs = job.getInputs()
                .entrySet()
                .stream()
                .filter(entry -> !workflowTriggerParameters.containsKey(entry.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

            triggerExecutionDTO = new TriggerExecutionDTO(
                triggerExecution, definitionResult.title(), definitionResult.icon(),
                workflowTrigger.evaluateParameters(inputs, evaluator),
                triggerExecution.getOutput() == null
                    ? null : triggerFileStorage.readTriggerExecutionOutput(triggerExecution.getOutput()));
        }

        return triggerExecutionDTO;
    }

    private BiFunction<TaskExecution, JobDTO, TaskExecutionDTO> createListTaskExecutionDTOConverter() {
        Map<String, DefinitionResult> definitionResultCache = new HashMap<>();

        return (taskExecution, childJob) -> toTaskExecutionDTO(taskExecution, childJob, false, definitionResultCache);
    }

    private JobDTO toJobDTO(Job job, boolean includeTaskData) {
        if (job == null) {
            return null;
        }

        Map<String, ?> outputs = includeTaskData
            ? CollectionUtils.asMap(job.getOutputs(), taskFileStorage::readJobOutputs)
            : null;

        return new JobDTO(job, outputs, getJobTaskExecutions(Objects.requireNonNull(job.getId()), includeTaskData));
    }

    record DefinitionResult(String title, @Nullable String icon) {
    }
}
