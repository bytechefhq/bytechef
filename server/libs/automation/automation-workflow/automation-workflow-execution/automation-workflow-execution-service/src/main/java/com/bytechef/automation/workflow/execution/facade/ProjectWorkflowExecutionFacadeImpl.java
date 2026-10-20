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

package com.bytechef.automation.workflow.execution.facade;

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
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerReference;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.security.EmbeddedResourceResolver;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ConnectedUserWorkflowCopyResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionSource;
import com.bytechef.automation.workflow.execution.exception.ProjectWorkflowExecutionErrorType;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.NotFoundException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.PrincipalJob;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.dto.FocusPathElementDTO;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionChildrenPageDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionRowDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionScopeDTO;
import com.bytechef.platform.workflow.execution.facade.LazyTaskExecutionTreeBuilder;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.execution.service.WorkflowExecutionRowService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.Serializable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
public class ProjectWorkflowExecutionFacadeImpl implements ProjectWorkflowExecutionFacade {

    private static final Logger log = LoggerFactory.getLogger(ProjectWorkflowExecutionFacadeImpl.class);

    private static final String CONNECTED_USER_VIEW = "CONNECTED_USER_VIEW";
    private static final String EXECUTION_DETAILS_VIEW = "EXECUTION_DETAILS_VIEW";

    private final ComponentDefinitionService componentDefinitionService;
    private final ObjectProvider<ConnectedUserProjectDeploymentResolver> connectedUserProjectDeploymentResolverProvider;
    private final ObjectProvider<ConnectedUserWorkflowCopyResolver> connectedUserWorkflowCopyResolverProvider;
    private final ContextService contextService;
    private final ObjectProvider<EmbeddedResourceResolver> embeddedResourceResolverProvider;
    private final Evaluator evaluator;
    private final EnvironmentService environmentService;
    private final WorkflowExecutionRowService workflowExecutionRowService;
    private final JobService jobService;
    private final LazyTaskExecutionTreeBuilder lazyTaskExecutionTreeBuilder;
    private final PermissionService permissionService;
    private final PrincipalJobService principalJobService;
    private final ProjectFacade projectFacade;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final TriggerExecutionService triggerExecutionService;
    private final TriggerFileStorage triggerFileStorage;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowExecutionFacadeImpl(
        ComponentDefinitionService componentDefinitionService,
        ObjectProvider<ConnectedUserProjectDeploymentResolver> connectedUserProjectDeploymentResolverProvider,
        ObjectProvider<ConnectedUserWorkflowCopyResolver> connectedUserWorkflowCopyResolverProvider,
        ContextService contextService, ObjectProvider<EmbeddedResourceResolver> embeddedResourceResolverProvider,
        Evaluator evaluator, EnvironmentService environmentService,
        WorkflowExecutionRowService workflowExecutionRowService,
        JobService jobService, PermissionService permissionService,
        PrincipalJobService principalJobService,
        ProjectFacade projectFacade, ProjectDeploymentService projectDeploymentService,
        ProjectOwnershipService projectOwnershipService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage, TriggerExecutionService triggerExecutionService,
        TriggerFileStorage triggerFileStorage, WorkflowService workflowService) {

        this.componentDefinitionService = componentDefinitionService;
        this.connectedUserProjectDeploymentResolverProvider = connectedUserProjectDeploymentResolverProvider;
        this.connectedUserWorkflowCopyResolverProvider = connectedUserWorkflowCopyResolverProvider;
        this.contextService = contextService;
        this.embeddedResourceResolverProvider = embeddedResourceResolverProvider;
        this.evaluator = evaluator;
        this.environmentService = environmentService;
        this.workflowExecutionRowService = workflowExecutionRowService;
        this.jobService = jobService;
        this.permissionService = permissionService;
        this.principalJobService = principalJobService;
        this.projectFacade = projectFacade;
        this.projectDeploymentService = projectDeploymentService;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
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
    @PreAuthorize("hasPermission(#id, 'Job', 'EXECUTION_VIEW')")
    public WorkflowExecutionDTO getWorkflowExecution(long id, boolean lazy) {
        Job job = jobService.getJob(id);

        requireConnectedUserViewForConnectedUserProject(id, "Job", job::getWorkflowId);

        Map<String, ?> outputs = job.getOutputs() == null
            ? null
            : taskFileStorage.readJobOutputs(job.getOutputs());

        JobDTO jobDTO;
        List<FocusPathElementDTO> focusPath = null;
        Long taskExecutionCount = null;

        if (lazy) {
            List<TaskExecution> topLevelTaskExecutions = lazyTaskExecutionTreeBuilder.getTopLevelTaskExecutionRows(id);

            jobDTO = new JobDTO(job, outputs, lazyTaskExecutionTreeBuilder.decorate(topLevelTaskExecutions));
            focusPath = lazyTaskExecutionTreeBuilder.getFocusPath(id, topLevelTaskExecutions);
            taskExecutionCount = lazyTaskExecutionTreeBuilder.countTaskExecutions(id, topLevelTaskExecutions);
        } else {
            jobDTO = new JobDTO(job, outputs, getJobTaskExecutions(id, false));
        }

        long rootJobId = getRootJobId(job);
        Project project = projectService.getWorkflowProject(jobDTO.workflowId());

        Optional<Long> projectDeploymentIdOptional = principalJobService.fetchJobPrincipalId(
            rootJobId, PlatformType.AUTOMATION);

        ProjectDeployment projectDeployment = projectDeploymentIdOptional
            .map(projectDeploymentService::getProjectDeployment)
            .filter(rootProjectDeployment -> rootJobId == id ||
                Objects.equals(rootProjectDeployment.getProjectId(), project.getId()))
            .orElse(null);

        WorkflowExecutionDTO workflowExecutionDTO = new WorkflowExecutionDTO(
            jobDTO.id(), project, projectDeployment, getProjectVersion(jobDTO.workflowId()), jobDTO,
            workflowService.getWorkflow(jobDTO.workflowId()),
            getTriggerExecutionDTO(
                projectDeployment == null ? null : projectDeploymentIdOptional.orElse(null),
                triggerExecutionService.fetchJobTriggerExecution(Validate.notNull(job.getId(), "id"))
                    .orElse(null),
                job),
            focusPath, taskExecutionCount);

        return permissionService.hasResourceScope(id, "Job", EXECUTION_DETAILS_VIEW)
            ? workflowExecutionDTO : workflowExecutionDTO.withoutDetails();
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#triggerExecutionId, 'TriggerExecution', 'EXECUTION_VIEW')")
    public WorkflowExecutionDTO getTriggerExecutionWorkflowExecution(long triggerExecutionId) {
        TriggerExecution triggerExecution = triggerExecutionService.getTriggerExecution(triggerExecutionId);

        WorkflowExecutionDTO workflowExecutionDTO = buildTriggerWorkflowExecutionDTOs(List.of(triggerExecution))
            .get(triggerExecutionId);

        if (workflowExecutionDTO == null) {
            throw new NoSuchElementException(
                "Trigger execution " + triggerExecutionId + " does not belong to a deployed workflow");
        }

        Workflow workflow = workflowExecutionDTO.workflow();

        requireConnectedUserViewForConnectedUserProject(triggerExecutionId, "TriggerExecution", workflow::getId);

        return permissionService.hasResourceScope(triggerExecutionId, "TriggerExecution", EXECUTION_DETAILS_VIEW)
            ? workflowExecutionDTO : workflowExecutionDTO.withoutDetails();
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#id, 'Job', 'EXECUTION_VIEW')")
    public TaskExecutionDTO getWorkflowExecutionTaskExecution(long id, long taskExecutionId) {
        TaskExecution taskExecution = getRequestedTaskExecution(taskExecutionId);

        validateTaskExecutionBelongsToJob(id, taskExecution, taskExecutionId);

        requireConnectedUserViewForConnectedUserProject(id, "Job", () -> jobService.getJob(id)
            .getWorkflowId());

        JobDTO childJob = lazyTaskExecutionTreeBuilder.getChildJob(taskExecutionId);

        if (!permissionService.hasResourceScope(id, "Job", EXECUTION_DETAILS_VIEW)) {
            return toTaskExecutionDTO(taskExecution, childJob, false).withoutDetails();
        }

        return toTaskExecutionDTO(taskExecution, childJob, true);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#id, 'Job', 'EXECUTION_VIEW')")
    public TaskExecutionChildrenPageDTO getWorkflowExecutionTaskExecutionChildren(
        long id, long taskExecutionId, int pageNumber, int pageSize) {

        TaskExecution taskExecution = getRequestedTaskExecution(taskExecutionId);

        validateTaskExecutionBelongsToJob(id, taskExecution, taskExecutionId);

        requireConnectedUserViewForConnectedUserProject(id, "Job", () -> jobService.getJob(id)
            .getWorkflowId());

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

    @Nullable
    private List<ProjectDeployment> getEmbeddedProjectDeployments(
        Boolean embedded, Long environmentId, long workspaceId) {

        if (!Boolean.TRUE.equals(embedded)) {
            return null;
        }

        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        return projectDeploymentService.getProjectDeployments(true, environment, null, null, workspaceId);
    }

    private List<String> getNarrowedWorkflowIds(
        Boolean embedded, Long projectId, String workflowId, Integer projectVersion, long workspaceId,
        @Nullable List<ProjectDeployment> embeddedProjectDeployments) {

        List<String> workflowIds = new ArrayList<>();

        // The getWorkflowExecutions gate answers "may this caller list executions in this workspace and environment",
        // which is the whole question only for the unnarrowed listing. Each narrowing argument names a resource that
        // the caller might not reach, and the gate cannot see it, so each is checked here against the same scope.
        // Without this a member holding EXECUTION_VIEW anywhere in the workspace could name any project, deployment or
        // workflow in it and read back that one's runs.
        if (workflowId != null) {
            // hasWorkflowScope rather than a 'Workflow' resource check: no ownership resolver registers that token on
            // this branch, and hasResourceScope denies outright for an unregistered type -- which would turn every
            // by-workflow listing into a 403 rather than a narrowing. This method resolves workflow -> project ->
            // workspace itself and asks the same question.
            if (!permissionService.hasWorkflowScope(workflowId, "EXECUTION_VIEW")) {
                throw new AccessDeniedException("Workflow id=%s".formatted(workflowId));
            }

            workflowIds.addAll(getWorkflowVersionWorkflowIds(workflowId, projectVersion));

            if (Boolean.TRUE.equals(embedded)) {
                workflowIds.addAll(getWorkflowCopyWorkflowIds(workflowId));
            }
        } else if (projectId != null) {
            requireResourceScope(projectId, "Project", "EXECUTION_VIEW");

            workflowIds.addAll(projectWorkflowService.getProjectWorkflowIds(projectId));
        } else if (embeddedProjectDeployments != null) {
            workflowIds.addAll(new LinkedHashSet<>(getProjectDeploymentWorkflowIds(embeddedProjectDeployments)));
        } else {
            workflowIds.addAll(
                new LinkedHashSet<>(
                    CollectionUtils.map(
                        projectFacade.getWorkspaceProjectWorkflows(workspaceId), ProjectWorkflowDTO::getId)));
        }

        return workflowIds;
    }

    private void requireConnectedUserViewForConnectedUserProject(
        Serializable id, String resourceType, Supplier<String> workflowIdSupplier) {

        EmbeddedResourceResolver embeddedResourceResolver = embeddedResourceResolverProvider.getIfAvailable();

        if (embeddedResourceResolver != null
            && embeddedResourceResolver.isConnectedUserProjectWorkflow(workflowIdSupplier.get())) {

            requireResourceScope(id, resourceType, CONNECTED_USER_VIEW);
        }
    }

    /**
     * Denies unless the caller holds {@code scope} for the resource. Throwing rather than returning a narrowed result
     * on purpose: the caller named this resource, so an empty page would read as "no runs" and hide the refusal.
     */
    private void requireResourceScope(Serializable id, String resourceType, String scope) {
        if (!permissionService.hasResourceScope(id, resourceType, scope)) {
            throw new AccessDeniedException("%s id=%s".formatted(resourceType, id));
        }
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
    @Transactional(readOnly = true)
    @PreAuthorize("#embedded == true ? (hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and "
        + "hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId)) : "
        + "hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId)")
    public Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long projectId, Long projectDeploymentId, String workflowId, Integer projectVersion, long workspaceId,
        int pageNumber) {

        return getWorkflowExecutions(
            embedded, environmentId, jobStatus, jobStartDate, jobEndDate, projectId, projectDeploymentId, null,
            workflowId, projectVersion, workspaceId, pageNumber);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("#connectedUserId != null ? "
        + "(hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and "
        + "hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW')) : "
        + "(#embedded == true ? (hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and "
        + "hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId)) : "
        + "hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId))")
    public Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long projectId, Long projectDeploymentId, Long connectedUserId, String workflowId, Integer projectVersion,
        long workspaceId, int pageNumber) {

        return getWorkflowExecutions(
            embedded, environmentId, WorkflowExecutionSource.PROJECT_DEPLOYMENT, jobStatus, jobStartDate, jobEndDate,
            projectId, projectDeploymentId, connectedUserId, workflowId, projectVersion, workspaceId, pageNumber);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("#embedded == true ? hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) : "
        + "hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId)")
    public Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long projectId, Long projectDeploymentId, String workflowId, Integer projectVersion, long workspaceId,
        int pageNumber) {

        return getWorkflowExecutions(
            embedded, environmentId, jobStatus, jobStartDate, jobEndDate, projectId, projectDeploymentId, null,
            workflowId, projectVersion, workspaceId, pageNumber);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("#connectedUserId != null ? "
        + "(hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and "
        + "hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW')) : "
        + "(#embedded == true ? hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) : "
        + "hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId))")
    public Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long projectId, Long projectDeploymentId, Long connectedUserId, String workflowId, Integer projectVersion,
        long workspaceId, int pageNumber) {

        return getWorkflowExecutions(
            embedded, environmentId, WorkflowExecutionSource.PROJECT_DEPLOYMENT, jobStatus, jobStartDate, jobEndDate,
            projectId, projectDeploymentId, connectedUserId, workflowId, projectVersion, workspaceId, pageNumber);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("#embedded == true ? hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) : "
        + "hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId)")
    public Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, WorkflowExecutionSource workflowExecutionSource, Status jobStatus,
        Instant jobStartDate, Instant jobEndDate, Long projectId, Long projectDeploymentId, Long connectedUserId,
        String workflowId, Integer projectVersion, long workspaceId, int pageNumber) {

        WorkflowExecutionScopeDTO workflowExecutionScopeDTO = getWorkflowExecutionScope(
            embedded, environmentId, workflowExecutionSource, jobStatus, projectId, projectDeploymentId,
            connectedUserId, workflowId, projectVersion, workspaceId);

        if (workflowExecutionScopeDTO == null) {
            return Page.empty();
        }

        Page<WorkflowExecutionRowDTO> rowsPage = workflowExecutionRowService.getWorkflowExecutionRows(
            jobStatus, jobStartDate, jobEndDate, workflowExecutionScopeDTO.principalIds(), PlatformType.AUTOMATION,
            workflowExecutionScopeDTO.workflowIds(), true,
            workflowExecutionScopeDTO.failedTriggerWorkflowExecutionIds(), pageNumber);

        List<WorkflowExecutionDTO> workflowExecutionDTOs = toWorkflowExecutionDTOs(rowsPage.getContent(), projectId);

        if (Boolean.TRUE.equals(embedded)) {
            workflowExecutionDTOs = withConnectedUserIds(workflowExecutionDTOs);
        }

        return new PageImpl<>(workflowExecutionDTOs, rowsPage.getPageable(), rowsPage.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkflowExecutionDTO> getWorkflowExecutions(List<WorkflowExecutionRowDTO> workflowExecutionRowDTOs) {
        return withConnectedUserIds(toWorkflowExecutionDTOs(workflowExecutionRowDTOs, null));
    }

    @Override
    @Transactional(readOnly = true)
    public @Nullable WorkflowExecutionScopeDTO getEmbeddedWorkflowExecutionScope(
        @Nullable Long environmentId, @Nullable Status jobStatus, @Nullable Long connectedUserId, long workspaceId) {

        return getWorkflowExecutionScope(
            true, environmentId, WorkflowExecutionSource.PROJECT_DEPLOYMENT, jobStatus, null, null, connectedUserId,
            null, null,
            workspaceId);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId)")
    @Transactional(readOnly = true)
    public WorkflowExecutionDTO getWorkspaceWorkflowExecution(long workspaceId, long environmentId, long id) {
        Job job = jobService.fetchJob(id)
            .orElseThrow(() -> workflowExecutionNotFound(id));

        ProjectDeployment projectDeployment = principalJobService
            .fetchJobPrincipalId(getRootJobId(job), PlatformType.AUTOMATION)
            .flatMap(projectDeploymentService::fetchProjectDeployment)
            .orElseThrow(() -> workflowExecutionNotFound(id));

        if (!isWorkspaceProjectDeployment(projectDeployment, workspaceId, environmentId)) {
            throw workflowExecutionNotFound(id);
        }

        WorkflowExecutionDTO workflowExecutionDTO = getWorkflowExecution(id, false);

        Project project = workflowExecutionDTO.project();

        if (project == null || !Objects.equals(project.getWorkspaceId(), workspaceId)) {
            throw workflowExecutionNotFound(id);
        }

        return workflowExecutionDTO;
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId)")
    @Transactional(readOnly = true)
    public Page<WorkflowExecutionDTO> getWorkspaceWorkflowExecutions(
        long workspaceId, long environmentId, @Nullable Status jobStatus, @Nullable Instant jobStartDate,
        @Nullable Instant jobEndDate, @Nullable Long projectId, @Nullable Long projectDeploymentId,
        @Nullable String workflowId, int pageNumber) {

        if (projectId != null && !isWorkspaceProject(projectId, workspaceId)) {
            throw new NotFoundException(
                "Project id=%s is not in this workspace".formatted(projectId),
                ProjectWorkflowExecutionErrorType.LIST_WORKFLOW_EXECUTIONS);
        }

        if (projectDeploymentId != null) {
            Optional<ProjectDeployment> projectDeploymentOptional = projectDeploymentService.fetchProjectDeployment(
                projectDeploymentId);

            boolean workspaceProjectDeployment = projectDeploymentOptional
                .map(projectDeployment -> isWorkspaceProjectDeployment(projectDeployment, workspaceId, environmentId))
                .orElse(false);

            if (!workspaceProjectDeployment) {
                throw new NotFoundException(
                    "Project deployment id=%s is not in this workspace and environment".formatted(projectDeploymentId),
                    ProjectWorkflowExecutionErrorType.LIST_WORKFLOW_EXECUTIONS);
            }
        }

        if (workflowId != null) {
            Optional<ProjectWorkflow> projectWorkflowOptional = CollectionUtils.findFirst(
                projectWorkflowService.getWorkflowProjectWorkflows(List.of(workflowId)),
                curProjectWorkflow -> Objects.equals(curProjectWorkflow.getWorkflowId(), workflowId));

            boolean workspaceWorkflow = projectWorkflowOptional
                .map(projectWorkflow -> isWorkspaceProject(projectWorkflow.getProjectId(), workspaceId))
                .orElse(false);

            if (!workspaceWorkflow) {
                throw new NotFoundException(
                    "Workflow id=%s is not in this workspace".formatted(workflowId),
                    ProjectWorkflowExecutionErrorType.LIST_WORKFLOW_EXECUTIONS);
            }
        }

        WorkflowExecutionScopeDTO workflowExecutionScopeDTO = getWorkflowExecutionScope(
            false, environmentId, WorkflowExecutionSource.PROJECT_DEPLOYMENT, jobStatus, projectId,
            projectDeploymentId, null, workflowId, null, workspaceId);

        if (workflowExecutionScopeDTO == null) {
            return Page.empty();
        }

        Page<WorkflowExecutionRowDTO> rowsPage = workflowExecutionRowService.getWorkflowExecutionRows(
            jobStatus, jobStartDate, jobEndDate, workflowExecutionScopeDTO.principalIds(), PlatformType.AUTOMATION,
            workflowExecutionScopeDTO.workflowIds(), true, List.of(), pageNumber);

        List<WorkflowExecutionDTO> workflowExecutionDTOs = toWorkflowExecutionDTOs(rowsPage.getContent(), projectId);

        return new PageImpl<>(workflowExecutionDTOs, rowsPage.getPageable(), rowsPage.getTotalElements());
    }

    private boolean isWorkspaceProjectDeployment(
        ProjectDeployment projectDeployment, long workspaceId, long environmentId) {

        Environment environment = projectDeployment.getEnvironment();

        if (environment == null || environment.ordinal() != environmentId) {
            return false;
        }

        if (!isWorkspaceProject(Validate.notNull(projectDeployment.getProjectId(), "projectId"), workspaceId)) {
            return false;
        }

        Map<Long, ProjectDeploymentOwnerReference> projectDeploymentOwnerReferences =
            projectOwnershipService.getProjectDeploymentOwnerReferences(
                List.of(Validate.notNull(projectDeployment.getId(), "id")));

        return projectDeploymentOwnerReferences.isEmpty();
    }

    private boolean isWorkspaceProject(long projectId, long workspaceId) {
        Optional<Project> projectOptional = projectService.fetchProject(projectId);

        boolean workspaceProject = projectOptional
            .map(project -> Objects.equals(project.getWorkspaceId(), workspaceId))
            .orElse(false);

        if (!workspaceProject) {
            return false;
        }

        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        return !ownedProjectIds.contains(projectId);
    }

    private static NotFoundException workflowExecutionNotFound(long id) {
        return new NotFoundException(
            "Workflow execution id=%s is not in this workspace and environment".formatted(id),
            ProjectWorkflowExecutionErrorType.GET_WORKFLOW_EXECUTION);
    }

    private @Nullable WorkflowExecutionScopeDTO getWorkflowExecutionScope(
        Boolean embedded, @Nullable Long environmentId, WorkflowExecutionSource workflowExecutionSource,
        @Nullable Status jobStatus, @Nullable Long projectId, @Nullable Long projectDeploymentId,
        @Nullable Long connectedUserId, @Nullable String workflowId, @Nullable Integer projectVersion,
        long workspaceId) {

        if (connectedUserId != null) {
            return getConnectedUserWorkflowExecutionScope(
                connectedUserId, environmentId, jobStatus, workflowId, projectVersion);
        }

        List<ProjectDeployment> embeddedProjectDeployments = workflowId == null && projectId == null
            ? getEmbeddedProjectDeployments(embedded, environmentId, workspaceId) : null;
        List<String> workflowIds = getNarrowedWorkflowIds(
            embedded, projectId, workflowId, projectVersion, workspaceId, embeddedProjectDeployments);

        if (workflowIds.isEmpty()) {
            return null;
        }

        List<Long> projectDeploymentIds = getSourceProjectDeploymentIds(
            workflowExecutionSource, embedded, environmentId, projectDeploymentId, embeddedProjectDeployments,
            workspaceId);

        if (projectDeploymentIds.isEmpty()) {
            return null;
        }

        return toWorkflowExecutionScope(jobStatus, projectDeploymentIds, workflowIds);
    }

    private @Nullable WorkflowExecutionScopeDTO getConnectedUserWorkflowExecutionScope(
        long connectedUserId, @Nullable Long environmentId, @Nullable Status jobStatus, @Nullable String workflowId,
        @Nullable Integer projectVersion) {

        ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver =
            connectedUserProjectDeploymentResolverProvider.getIfAvailable();

        if (connectedUserProjectDeploymentResolver == null) {
            return null;
        }

        List<Long> connectedUserProjectDeploymentIds = connectedUserProjectDeploymentResolver.getProjectDeploymentIds(
            connectedUserId);

        if (connectedUserProjectDeploymentIds.isEmpty()) {
            return null;
        }

        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        List<ProjectDeployment> projectDeployments = projectDeploymentService
            .getProjectDeployments(connectedUserProjectDeploymentIds)
            .stream()
            .filter(projectDeployment -> environment == null || projectDeployment.getEnvironment() == environment)
            .toList();

        if (projectDeployments.isEmpty()) {
            return null;
        }

        List<String> workflowIds = workflowId == null
            ? getProjectDeploymentWorkflowIds(projectDeployments)
            : getWorkflowVersionWorkflowIds(workflowId, projectVersion);

        if (workflowIds.isEmpty()) {
            return null;
        }

        return toWorkflowExecutionScope(
            jobStatus, CollectionUtils.map(projectDeployments, ProjectDeployment::getId), workflowIds);
    }

    private WorkflowExecutionScopeDTO toWorkflowExecutionScope(
        @Nullable Status jobStatus, List<Long> projectDeploymentIds, List<String> workflowIds) {

        return new WorkflowExecutionScopeDTO(
            PlatformType.AUTOMATION, projectDeploymentIds, workflowIds,
            getFailedTriggerWorkflowExecutionIds(jobStatus, projectDeploymentIds, workflowIds));
    }

    private List<Long> getSourceProjectDeploymentIds(
        WorkflowExecutionSource workflowExecutionSource, Boolean embedded, @Nullable Long environmentId,
        @Nullable Long projectDeploymentId, @Nullable List<ProjectDeployment> embeddedProjectDeployments,
        long workspaceId) {

        ProjectDeploymentOwner projectDeploymentOwner = workflowExecutionSource.getProjectDeploymentOwner();

        if (projectDeploymentOwner != null) {
            return getOwnedProjectDeploymentIds(projectDeploymentOwner, environmentId, projectDeploymentId,
                workspaceId);
        }

        if (workflowExecutionSource == WorkflowExecutionSource.PROJECT_DEPLOYMENT) {
            return getProjectDeploymentIds(embedded, environmentId, projectDeploymentId, embeddedProjectDeployments);
        }

        Set<Long> anySourceProjectDeploymentIds = new LinkedHashSet<>(
            getProjectDeploymentIds(embedded, environmentId, null, embeddedProjectDeployments));

        for (ProjectDeploymentOwner sourceProjectDeploymentOwner : WorkflowExecutionSource
            .getProjectDeploymentOwners()) {
            anySourceProjectDeploymentIds.addAll(
                getOwnedProjectDeploymentIds(sourceProjectDeploymentOwner, environmentId, null, workspaceId));
        }

        if (projectDeploymentId != null) {
            return anySourceProjectDeploymentIds.contains(projectDeploymentId) ? List.of(projectDeploymentId)
                : List.of();
        }

        return new ArrayList<>(anySourceProjectDeploymentIds);
    }

    private List<Long> getOwnedProjectDeploymentIds(
        ProjectDeploymentOwner projectDeploymentOwner, @Nullable Long environmentId,
        @Nullable Long projectDeploymentId, long workspaceId) {

        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        List<Long> ownedProjectDeploymentIds = projectDeploymentService.getOwnedProjectDeploymentIds(
            projectDeploymentOwner, environment, workspaceId);

        if (projectDeploymentId == null) {
            return ownedProjectDeploymentIds;
        }

        return ownedProjectDeploymentIds.contains(projectDeploymentId) ? List.of(projectDeploymentId) : List.of();
    }

    private List<Long> getProjectDeploymentIds(
        Boolean embedded, Long environmentId, Long projectDeploymentId,
        @Nullable List<ProjectDeployment> embeddedProjectDeployments) {

        if (projectDeploymentId != null) {
            requireResourceScope(projectDeploymentId, "ProjectDeployment", "EXECUTION_VIEW");

            return List.of(projectDeploymentId);
        }

        if (embeddedProjectDeployments != null) {
            return CollectionUtils.map(embeddedProjectDeployments, ProjectDeployment::getId);
        }

        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        return projectDeploymentService.getProjectDeployments(embedded, environment, null, null, null)
            .stream()
            .map(ProjectDeployment::getId)
            .toList();
    }

    private List<WorkflowExecutionDTO> withConnectedUserIds(List<WorkflowExecutionDTO> workflowExecutionDTOs) {
        ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver =
            connectedUserProjectDeploymentResolverProvider.getIfAvailable();

        if (connectedUserProjectDeploymentResolver == null || workflowExecutionDTOs.isEmpty()) {
            return workflowExecutionDTOs;
        }

        Set<Long> projectDeploymentIds = workflowExecutionDTOs.stream()
            .map(WorkflowExecutionDTO::projectDeployment)
            .filter(Objects::nonNull)
            .map(ProjectDeployment::getId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        if (projectDeploymentIds.isEmpty()) {
            return workflowExecutionDTOs;
        }

        Map<Long, Long> connectedUserIds = connectedUserProjectDeploymentResolver.getConnectedUserIds(
            projectDeploymentIds);

        return workflowExecutionDTOs.stream()
            .map(workflowExecutionDTO -> {
                ProjectDeployment projectDeployment = workflowExecutionDTO.projectDeployment();

                if (projectDeployment == null) {
                    return workflowExecutionDTO;
                }

                return workflowExecutionDTO.withConnectedUserId(connectedUserIds.get(projectDeployment.getId()));
            })
            .toList();
    }

    private List<WorkflowExecutionDTO> toWorkflowExecutionDTOs(
        List<WorkflowExecutionRowDTO> workflowExecutionRowDTOs, @Nullable Long projectId) {

        List<Long> jobIds = workflowExecutionRowDTOs
            .stream()
            .filter(row -> row.kind() == WorkflowExecutionRowDTO.Kind.JOB)
            .map(WorkflowExecutionRowDTO::id)
            .toList();

        List<Job> jobs = jobService.getJobs(jobIds);

        Map<Long, Job> jobMap = jobs.stream()
            .collect(Collectors.toMap(
                job -> Validate.notNull(job.getId(), "id"), Function.identity()));

        List<Project> projects = new ArrayList<>();

        if (projectId == null) {
            projects.addAll(projectService.getProjects());
        } else {
            projects.add(projectService.getProject(projectId));
        }

        List<Workflow> workflows = workflowService.getWorkflows(
            CollectionUtils.map(jobs, Job::getWorkflowId));

        List<Long> projectIds = projects.stream()
            .map(project -> Validate.notNull(project.getId(), "id"))
            .toList();

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(projectIds);

        Map<Long, List<String>> projectWorkflowIdsMap = projectWorkflows.stream()
            .collect(Collectors.groupingBy(
                ProjectWorkflow::getProjectId,
                Collectors.mapping(ProjectWorkflow::getWorkflowId, Collectors.toList())));

        Map<String, Integer> workflowProjectVersionMap = projectWorkflows.stream()
            .collect(Collectors.toMap(
                ProjectWorkflow::getWorkflowId, ProjectWorkflow::getProjectVersion,
                (firstProjectVersion, otherProjectVersion) -> firstProjectVersion));

        List<PrincipalJob> principalJobs =
            principalJobService.getPrincipalJobs(jobIds, PlatformType.AUTOMATION);

        Map<Long, Long> jobToPrincipalMap = principalJobs.stream()
            .collect(Collectors.toMap(PrincipalJob::getJobId, PrincipalJob::getPrincipalId));

        List<Long> principalIds = principalJobs.stream()
            .map(PrincipalJob::getPrincipalId)
            .distinct()
            .toList();

        Map<Long, ProjectDeployment> projectDeploymentMap =
            projectDeploymentService.getProjectDeployments(principalIds)
                .stream()
                .collect(Collectors.toMap(
                    deployment -> Validate.notNull(deployment.getId(), "id"), Function.identity()));

        Map<Long, ProjectDeploymentOwnerReference> projectDeploymentOwnerReferenceMap =
            projectOwnershipService.getProjectDeploymentOwnerReferences(principalIds);

        List<TriggerExecution> triggerExecutions =
            triggerExecutionService.getJobTriggerExecutions(jobIds);

        Map<Long, TriggerExecution> triggerExecutionByJobIdMap = new HashMap<>();

        for (TriggerExecution triggerExecution : triggerExecutions) {
            for (Long triggerJobId : triggerExecution.getJobIds()) {
                triggerExecutionByJobIdMap.putIfAbsent(triggerJobId, triggerExecution);
            }
        }

        Map<Long, WorkflowExecutionDTO> jobWorkflowExecutionDTOMap = buildWorkflowExecutionDTOs(
            jobIds, jobMap, workflows, projects, projectWorkflowIdsMap, workflowProjectVersionMap,
            jobToPrincipalMap, projectDeploymentMap, projectDeploymentOwnerReferenceMap, triggerExecutionByJobIdMap)
                .stream()
                .collect(Collectors.toMap(WorkflowExecutionDTO::id, Function.identity()));

        Map<Long, WorkflowExecutionDTO> triggerWorkflowExecutionDTOMap = buildTriggerWorkflowExecutionDTOs(
            triggerExecutionService.getTriggerExecutions(
                workflowExecutionRowDTOs
                    .stream()
                    .filter(row -> row.kind() == WorkflowExecutionRowDTO.Kind.TRIGGER_EXECUTION)
                    .map(WorkflowExecutionRowDTO::id)
                    .toList()));

        Map<Long, Boolean> projectDeploymentDetailsVisibleMap = new HashMap<>();

        return workflowExecutionRowDTOs
            .stream()
            .map(row -> row.kind() == WorkflowExecutionRowDTO.Kind.JOB
                ? jobWorkflowExecutionDTOMap.get(row.id())
                : triggerWorkflowExecutionDTOMap.get(row.id()))
            .filter(Objects::nonNull)
            .map(workflowExecutionDTO -> isDetailsVisible(workflowExecutionDTO, projectDeploymentDetailsVisibleMap)
                ? workflowExecutionDTO : workflowExecutionDTO.withoutDetails())
            .toList();
    }

    private boolean isDetailsVisible(
        WorkflowExecutionDTO workflowExecutionDTO, Map<Long, Boolean> projectDeploymentDetailsVisibleMap) {

        ProjectDeployment projectDeployment = workflowExecutionDTO.projectDeployment();

        if (projectDeployment == null || projectDeployment.getId() == null) {
            return !workflowExecutionDTO.isTriggerOnly() &&
                permissionService.hasResourceScope(workflowExecutionDTO.id(), "Job", EXECUTION_DETAILS_VIEW);
        }

        return projectDeploymentDetailsVisibleMap.computeIfAbsent(
            projectDeployment.getId(),
            projectDeploymentId -> permissionService.hasResourceScope(
                projectDeploymentId, "ProjectDeployment", EXECUTION_DETAILS_VIEW));
    }

    private List<String> getProjectDeploymentWorkflowIds(List<ProjectDeployment> projectDeployments) {
        List<Long> projectIds = projectDeployments.stream()
            .map(ProjectDeployment::getProjectId)
            .distinct()
            .toList();

        if (projectIds.isEmpty()) {
            return List.of();
        }

        return CollectionUtils.map(
            projectWorkflowService.getProjectWorkflows(projectIds), ProjectWorkflow::getWorkflowId);
    }

    private List<WorkflowExecutionDTO> buildWorkflowExecutionDTOs(
        List<Long> jobIds, Map<Long, Job> jobMap, List<Workflow> workflows, List<Project> projects,
        Map<Long, List<String>> projectWorkflowIdsMap, Map<String, Integer> workflowProjectVersionMap,
        Map<Long, Long> jobToPrincipalMap, Map<Long, ProjectDeployment> deploymentMap,
        Map<Long, ProjectDeploymentOwnerReference> projectDeploymentOwnerReferenceMap,
        Map<Long, TriggerExecution> triggerExecutionByJobIdMap) {

        List<WorkflowExecutionDTO> workflowExecutionDTOs = new ArrayList<>();

        for (Long jobId : jobIds) {
            Job job = jobMap.get(jobId);

            if (job == null) {
                if (log.isWarnEnabled()) {
                    log.warn("Skipping job id={}: job not found", jobId);
                }

                continue;
            }

            Optional<Workflow> workflowOptional = CollectionUtils.findFirst(
                workflows, workflow -> Objects.equals(workflow.getId(), job.getWorkflowId()));

            if (workflowOptional.isEmpty()) {
                if (log.isWarnEnabled()) {
                    log.warn(
                        "Skipping job id={}: workflow '{}' not found", job.getId(), job.getWorkflowId());
                }

                continue;
            }

            Optional<Project> projectOptional = CollectionUtils.findFirst(
                projects,
                project -> CollectionUtils.contains(
                    projectWorkflowIdsMap.getOrDefault(project.getId(), List.of()), job.getWorkflowId()));

            if (projectOptional.isEmpty()) {
                if (log.isWarnEnabled()) {
                    log.warn(
                        "Skipping job id={}: no project found for workflow '{}'", job.getId(), job.getWorkflowId());
                }

                continue;
            }

            Long deploymentId = jobToPrincipalMap.get(jobId);

            ProjectDeployment jobProjectDeployment =
                deploymentId == null ? null : deploymentMap.get(deploymentId);

            TriggerExecution triggerExecution =
                deploymentId == null ? null : triggerExecutionByJobIdMap.get(jobId);

            FileEntry jobOutputs = job.getOutputs();

            Map<String, ?> outputs = jobOutputs == null
                ? null
                : taskFileStorage.readJobOutputs(jobOutputs);

            workflowExecutionDTOs.add(
                new WorkflowExecutionDTO(
                    Validate.notNull(job.getId(), "id"), projectOptional.get(), jobProjectDeployment,
                    workflowProjectVersionMap.get(job.getWorkflowId()),
                    new JobDTO(job, outputs, getSubflowJobTaskExecutions(jobId)), workflowOptional.get(),
                    getTriggerExecutionDTO(deploymentId, triggerExecution, job),
                    getSource(deploymentId == null ? null : projectDeploymentOwnerReferenceMap.get(deploymentId)),
                    getSourceName(
                        deploymentId == null ? null : projectDeploymentOwnerReferenceMap.get(deploymentId))));
        }

        return workflowExecutionDTOs;
    }

    /**
     * The encoded workflow execution ids under which a trigger of any workflow in scope, deployed by any deployment in
     * scope, records its executions. Only the project version a deployment points at counts, and every id appears once,
     * since the ids are bound one JDBC parameter each. Empty when the status filter rules failed triggers out, which
     * keeps them off the page.
     */
    private List<String> getFailedTriggerWorkflowExecutionIds(
        Status jobStatus, List<Long> projectDeploymentIds, List<String> workflowIds) {

        if (jobStatus != null && jobStatus != Status.FAILED) {
            return List.of();
        }

        Map<Long, ProjectDeployment> deploymentMap = projectDeploymentService.getProjectDeployments(
            projectDeploymentIds)
            .stream()
            .collect(Collectors.toMap(deployment -> Validate.notNull(deployment.getId(), "id"), Function.identity()));

        Map<String, Workflow> workflowMap = workflowService.getWorkflows(workflowIds)
            .stream()
            .collect(Collectors.toMap(Workflow::getId, Function.identity()));

        Set<String> workflowExecutionIds = new LinkedHashSet<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(
            deploymentMap.values()
                .stream()
                .map(ProjectDeployment::getProjectId)
                .distinct()
                .toList())) {

            Workflow workflow = workflowMap.get(projectWorkflow.getWorkflowId());

            if (workflow == null) {
                continue;
            }

            for (ProjectDeployment deployment : deploymentMap.values()) {
                if (!Objects.equals(deployment.getProjectId(), projectWorkflow.getProjectId()) ||
                    deployment.getProjectVersion() != projectWorkflow.getProjectVersion()) {

                    continue;
                }

                for (WorkflowTrigger workflowTrigger : WorkflowTrigger.of(workflow)) {
                    workflowExecutionIds.add(
                        WorkflowExecutionId.of(
                            PlatformType.AUTOMATION, Validate.notNull(deployment.getId(), "id"),
                            projectWorkflow.getUuidAsString(), workflowTrigger.getName())
                            .toString());
                }
            }
        }

        return new ArrayList<>(workflowExecutionIds);
    }

    /**
     * Execution rows for trigger executions that produced no job, keyed by trigger execution id. The deployment,
     * project and workflow come from the trigger execution's workflow execution id.
     */
    private Map<Long, WorkflowExecutionDTO>
        buildTriggerWorkflowExecutionDTOs(List<TriggerExecution> triggerExecutions) {
        Map<Long, WorkflowExecutionDTO> workflowExecutionDTOMap = new HashMap<>();

        Map<Long, ProjectDeploymentOwnerReference> projectDeploymentOwnerReferenceMap =
            projectOwnershipService.getProjectDeploymentOwnerReferences(
                triggerExecutions.stream()
                    .map(triggerExecution -> triggerExecution.getWorkflowExecutionId()
                        .getJobPrincipalId())
                    .toList());

        for (TriggerExecution triggerExecution : triggerExecutions) {
            WorkflowExecutionId workflowExecutionId = triggerExecution.getWorkflowExecutionId();

            long projectDeploymentId = workflowExecutionId.getJobPrincipalId();

            ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

            Optional<String> workflowIdOptional = projectWorkflowService.fetchProjectWorkflowWorkflowId(
                projectDeploymentId, workflowExecutionId.getWorkflowUuid());

            if (workflowIdOptional.isEmpty()) {
                if (log.isWarnEnabled()) {
                    log.warn(
                        "Skipping trigger execution id={}: workflow '{}' not found for deployment {}",
                        triggerExecution.getId(), workflowExecutionId.getWorkflowUuid(), projectDeploymentId);
                }

                continue;
            }

            workflowExecutionDTOMap.put(
                Validate.notNull(triggerExecution.getId(), "id"),
                new WorkflowExecutionDTO(
                    triggerExecution.getId(), projectService.getProject(projectDeployment.getProjectId()),
                    projectDeployment, projectDeployment.getProjectVersion(), null,
                    workflowService.getWorkflow(workflowIdOptional.get()),
                    getTriggerExecutionDTO(projectDeploymentId, triggerExecution, null),
                    getSource(projectDeploymentOwnerReferenceMap.get(projectDeploymentId)),
                    getSourceName(projectDeploymentOwnerReferenceMap.get(projectDeploymentId))));
        }

        return workflowExecutionDTOMap;
    }

    private static @Nullable WorkflowExecutionSource getSource(
        @Nullable ProjectDeploymentOwnerReference projectDeploymentOwnerReference) {

        return WorkflowExecutionSource.of(
            projectDeploymentOwnerReference == null ? null : projectDeploymentOwnerReference.projectDeploymentOwner());
    }

    private static @Nullable String getSourceName(
        @Nullable ProjectDeploymentOwnerReference projectDeploymentOwnerReference) {

        return projectDeploymentOwnerReference == null ? null : projectDeploymentOwnerReference.name();
    }

    private @Nullable Integer getProjectVersion(String workflowId) {
        return projectWorkflowService.getWorkflowProjectWorkflows(List.of(workflowId))
            .stream()
            .findFirst()
            .map(ProjectWorkflow::getProjectVersion)
            .orElse(null);
    }

    /**
     * Publishing a project version gives each workflow a new id, and a job records the id of the version it ran, so a
     * deployment upgraded in place has runs under several ids. They all share the project workflow's uuid.
     */
    private List<String> getWorkflowVersionWorkflowIds(String workflowId, Integer projectVersion) {
        return projectWorkflowService.getWorkflowProjectWorkflows(List.of(workflowId))
            .stream()
            .findFirst()
            .map(projectWorkflow -> filterProjectVersionWorkflowIds(
                projectWorkflowService.getProjectWorkflows(
                    projectWorkflow.getProjectId(), projectWorkflow.getUuidAsString()),
                projectVersion))
            .orElseGet(() -> getWorkflowUuidWorkflowIds(workflowId, projectVersion));
    }

    /**
     * Connected users' copies of an automation workflow template get their own uuids, so their runs are found through
     * the uuid the template's workflow is copied from.
     */
    private List<String> getWorkflowCopyWorkflowIds(String workflowUuid) {
        ConnectedUserWorkflowCopyResolver connectedUserWorkflowCopyResolver =
            connectedUserWorkflowCopyResolverProvider.getIfAvailable();

        if (connectedUserWorkflowCopyResolver == null) {
            return List.of();
        }

        List<String> workflowIds = new ArrayList<>();

        for (String workflowCopyUuid : connectedUserWorkflowCopyResolver.getWorkflowCopyUuids(workflowUuid)) {
            workflowIds.addAll(getWorkflowUuidWorkflowIds(workflowCopyUuid, null));
        }

        return workflowIds;
    }

    private List<String> getWorkflowUuidWorkflowIds(String workflowUuid, Integer projectVersion) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getWorkflowUuidProjectWorkflows(workflowUuid);

        if (projectWorkflows.isEmpty()) {
            return List.of(workflowUuid);
        }

        return filterProjectVersionWorkflowIds(projectWorkflows, projectVersion);
    }

    private static List<String> filterProjectVersionWorkflowIds(
        List<ProjectWorkflow> projectWorkflows, Integer projectVersion) {

        return projectWorkflows.stream()
            .filter(projectWorkflow -> projectVersion == null ||
                projectVersion.equals(projectWorkflow.getProjectVersion()))
            .map(ProjectWorkflow::getWorkflowId)
            .toList();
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

    List<TaskExecutionDTO> getSubflowJobTaskExecutions(long jobId) {
        List<Long> childJobIds = jobService.getChildJobIds(jobId);

        if (childJobIds.isEmpty()) {
            return List.of();
        }

        List<Job> childJobs = jobService.getJobs(childJobIds)
            .stream()
            .filter(childJob -> childJob.getParentTaskExecutionId() != null)
            .toList();

        Map<Long, TaskExecution> parentTaskExecutionMap = taskExecutionService
            .getTaskExecutions(
                CollectionUtils.map(childJobs, childJob -> Objects.requireNonNull(childJob.getParentTaskExecutionId())))
            .stream()
            .collect(Collectors.toMap(TaskExecution::getId, Function.identity(), (first, second) -> first));

        return childJobs.stream()
            .map(childJob -> toTaskExecutionDTO(
                getParentTaskExecution(childJob, parentTaskExecutionMap), toSubflowJobDTO(childJob), false))
            .toList();
    }

    private static TaskExecution getParentTaskExecution(
        Job childJob, Map<Long, TaskExecution> parentTaskExecutionMap) {

        TaskExecution parentTaskExecution = parentTaskExecutionMap.get(childJob.getParentTaskExecutionId());

        if (parentTaskExecution == null) {
            throw new IllegalStateException(
                String.format("TaskExecution with id '%s' not found", childJob.getParentTaskExecutionId()));
        }

        return parentTaskExecution;
    }

    private TriggerExecutionDTO getTriggerExecutionDTO(
        Number projectDeploymentId, TriggerExecution triggerExecution, @Nullable Job job) {

        TriggerExecutionDTO triggerExecutionDTO = null;

        if (projectDeploymentId != null && triggerExecution != null) {
            DefinitionResult definitionResult = resolveDefinition(triggerExecution.getType());

            WorkflowTrigger workflowTrigger = triggerExecution.getWorkflowTrigger();

            Map<String, ?> workflowTriggerParameters = workflowTrigger.getParameters();

            Map<String, ?> input;

            if (job == null) {
                input = workflowTriggerParameters;
            } else {
                Map<String, Object> inputs = job.getInputs()
                    .entrySet()
                    .stream()
                    .filter(entry -> !workflowTriggerParameters.containsKey(entry.getKey()))
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

                input = workflowTrigger.evaluateParameters(inputs, evaluator);
            }

            triggerExecutionDTO = new TriggerExecutionDTO(
                triggerExecution, definitionResult.title(), definitionResult.icon(), input,
                triggerExecution.getOutput() == null ? null
                    : triggerFileStorage.readTriggerExecutionOutput(triggerExecution.getOutput()));
        }

        return triggerExecutionDTO;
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

    private JobDTO toSubflowJobDTO(Job job) {
        return new JobDTO(job, null, getSubflowJobTaskExecutions(Objects.requireNonNull(job.getId())));
    }

    private BiFunction<TaskExecution, JobDTO, TaskExecutionDTO> createListTaskExecutionDTOConverter() {
        Map<String, DefinitionResult> definitionResultCache = new HashMap<>();

        return (taskExecution, childJob) -> toTaskExecutionDTO(taskExecution, childJob, false, definitionResultCache);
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

    record DefinitionResult(String title, @Nullable String icon) {
    }
}
