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

package com.bytechef.automation.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.audit.ProjectDeploymentAuditEvents;
import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.Candidate;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.DeployedConnection;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.MissingInput;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.RemovedWorkflow;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.UnresolvedConnection;
import com.bytechef.automation.configuration.dto.DeploymentConnectionChoiceDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO.ConnectionSettings;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO.InputSettings;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.listener.ProjectDeploymentChange;
import com.bytechef.automation.configuration.listener.ProjectDeploymentChangeListener;
import com.bytechef.automation.configuration.listener.ProjectDeploymentDeleteEventListener;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.util.AgentApprovalUtils;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.definition.AppEventComponentDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.HostedChatTriggers;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver.ConnectionAccess;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.exception.ConnectionErrorType;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.event.DiscordBotsChangedEvent;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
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
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ProjectDeploymentFacadeImpl implements ProjectDeploymentFacade, ApplicationContextAware {

    private static final String AGENT_UUID = "agentUuid";
    private static final String CONNECTION_RESOURCE_TYPE = "Connection";
    private static final String CONNECTION_VIEW = "CONNECTION_VIEW";
    private static final Logger log = LoggerFactory.getLogger(ProjectDeploymentFacadeImpl.class);
    private static final String WORKFLOW_UUID = "workflowUuid";

    private final ApplicationEventPublisher applicationEventPublisher;
    private final BotGuard botGuard;
    private ApplicationContext applicationContext;
    private final ComponentDefinitionService componentDefinitionService;
    private final ConnectionDefinitionService connectionDefinitionService;
    private final ConnectionService connectionService;
    private final Evaluator evaluator;
    private final EnvironmentService environmentService;
    private final PrincipalJobFacade principalJobFacade;
    private final PrincipalJobService principalJobService;
    private final JobFacade jobFacade;
    private final JobService jobService;
    private final List<ProjectDeploymentDeleteEventListener> projectDeploymentDeleteEventListeners;
    private final PermissionService permissionService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectVisibilityFilter projectVisibilityFilter;
    private final ProjectWorkflowService projectWorkflowService;
    private final ObjectProvider<SubflowAiAgentDataSource> subflowAiAgentDataSources;
    private final TagService tagService;
    private final TriggerDefinitionService triggerDefinitionService;
    private final TriggerExecutionService triggerExecutionService;
    private final TriggerLifecycleFacade triggerLifecycleFacade;
    private final WorkspaceConnectionFacade workspaceConnectionFacade;
    private final String webhookUrl;
    private final ObjectProvider<WorkflowConnectionAccessResolver> workflowConnectionAccessResolvers;
    private final ComponentConnectionFacade componentConnectionFacade;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings("EI")
    public ProjectDeploymentFacadeImpl(
        ApplicationEventPublisher applicationEventPublisher, BotGuard botGuard,
        ComponentDefinitionService componentDefinitionService, ConnectionService connectionService,
        Evaluator evaluator, EnvironmentService environmentService,
        PrincipalJobFacade principalJobFacade, PrincipalJobService principalJobService, JobFacade jobFacade,
        JobService jobService,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectOwnershipService projectOwnershipService, ProjectService projectService,
        ProjectVisibilityFilter projectVisibilityFilter, ProjectWorkflowService projectWorkflowService,
        TagService tagService, TriggerDefinitionService triggerDefinitionService,
        TriggerExecutionService triggerExecutionService,
        TriggerLifecycleFacade triggerLifecycleFacade, ApplicationProperties applicationProperties,
        ComponentConnectionFacade componentConnectionFacade, PermissionService permissionService,
        WorkflowService workflowService, WorkflowTestConfigurationService workflowTestConfigurationService,
        List<ProjectDeploymentDeleteEventListener> projectDeploymentDeleteEventListeners,
        ObjectProvider<SubflowAiAgentDataSource> subflowAiAgentDataSources,
        ObjectProvider<WorkflowConnectionAccessResolver> workflowConnectionAccessResolvers,
        @Lazy ConnectionDefinitionService connectionDefinitionService,
        @Lazy WorkspaceConnectionFacade workspaceConnectionFacade) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.botGuard = botGuard;
        this.componentDefinitionService = componentDefinitionService;
        this.connectionDefinitionService = connectionDefinitionService;
        this.connectionService = connectionService;
        this.evaluator = evaluator;
        this.environmentService = environmentService;
        this.principalJobFacade = principalJobFacade;
        this.principalJobService = principalJobService;
        this.jobFacade = jobFacade;
        this.jobService = jobService;
        this.projectDeploymentDeleteEventListeners = projectDeploymentDeleteEventListeners;
        this.permissionService = permissionService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectVisibilityFilter = projectVisibilityFilter;
        this.projectWorkflowService = projectWorkflowService;
        this.subflowAiAgentDataSources = subflowAiAgentDataSources;
        this.tagService = tagService;
        this.triggerDefinitionService = triggerDefinitionService;
        this.triggerExecutionService = triggerExecutionService;
        this.triggerLifecycleFacade = triggerLifecycleFacade;
        this.workspaceConnectionFacade = workspaceConnectionFacade;
        this.webhookUrl = applicationProperties.getWebhookUrl();
        this.componentConnectionFacade = componentConnectionFacade;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.workflowConnectionAccessResolvers = workflowConnectionAccessResolvers;
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeploymentId"),
        @AuditData(key = "projectVersion", value = "#projectVersion")
    })
    @PreAuthorize("hasPermission(#projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_CREATE')")
    public List<AddedWorkflow> changeProjectDeploymentVersion(long projectDeploymentId, int projectVersion) {
        ProjectDeploymentDTO projectDeployment = getProjectDeployment(projectDeploymentId);

        Project project = projectService.getProject(projectDeployment.projectId());

        List<ProjectWorkflow> projectWorkflows = getVersionProjectWorkflows(project.getId(), projectVersion);

        Map<String, ProjectDeploymentWorkflowDTO> deployedWorkflows = projectDeployment.projectDeploymentWorkflows()
            .stream()
            .collect(Collectors.toMap(ProjectDeploymentWorkflowDTO::workflowUuid, Function.identity()));

        Set<String> previousWorkflowUuids = projectWorkflowService
            .getProjectWorkflows(project.getId(), projectDeployment.projectVersion())
            .stream()
            .map(ProjectWorkflow::getUuidAsString)
            .collect(Collectors.toSet());

        Map<String, String> draftWorkflowIds = getDraftWorkflowIds(project);

        List<ProjectDeploymentWorkflowDTO> keptWorkflows = new ArrayList<>();
        List<PreparedWorkflow> preparedWorkflows = new ArrayList<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflows) {
            String workflowUuid = projectWorkflow.getUuidAsString();

            ProjectDeploymentWorkflowDTO deployedWorkflow = deployedWorkflows.get(workflowUuid);

            if (deployedWorkflow != null) {
                keptWorkflows.add(withWorkflowId(deployedWorkflow, projectWorkflow.getWorkflowId()));
            } else if (!previousWorkflowUuids.contains(workflowUuid)) {
                preparedWorkflows.add(
                    prepareWorkflow(projectWorkflow, draftWorkflowIds, projectDeployment.environment()));
            }
        }

        List<AddedWorkflow> addedWorkflows = new ArrayList<>();
        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflows = new ArrayList<>();

        for (PreparedWorkflow preparedWorkflow : preparedWorkflows) {
            projectDeploymentWorkflows.add(preparedWorkflow.toProjectDeploymentWorkflowDTO(false));
            addedWorkflows.add(
                new AddedWorkflow(
                    preparedWorkflow.workflowId(), preparedWorkflow.label(),
                    getMissing(
                        preparedWorkflow, projectWorkflows, preparedWorkflows, keptWorkflows,
                        projectDeployment.environment())));
        }

        projectDeploymentWorkflows.addAll(keptWorkflows);

        updateProjectDeployment(
            ProjectDeploymentDTO.builder()
                .createdBy(projectDeployment.createdBy())
                .createdDate(projectDeployment.createdDate())
                .description(projectDeployment.description())
                .enabled(projectDeployment.enabled())
                .environment(projectDeployment.environment())
                .id(projectDeployment.id())
                .name(projectDeployment.name())
                .lastModifiedBy(projectDeployment.lastModifiedBy())
                .lastModifiedDate(projectDeployment.lastModifiedDate())
                .project(projectDeployment.project())
                .projectId(projectDeployment.projectId())
                .projectVersion(projectVersion)
                .projectDeploymentWorkflows(projectDeploymentWorkflows)
                .tags(projectDeployment.tags())
                .version(projectDeployment.version())
                .build());

        return addedWorkflows;
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_CREATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#result"),
        @AuditData(key = "projectId", value = "#projectDeploymentDTO.projectId"),
        @AuditData(key = "name", value = "#projectDeploymentDTO.name")
    })
    // The whole DTO, not its projectId: the evaluator reads the target environment off it so that the role
    // checked is the one held in the environment being deployed into.
    @PreAuthorize("hasPermission(#projectDeploymentDTO, 'DEPLOYMENT_CREATE')")
    public long createProjectDeployment(ProjectDeploymentDTO projectDeploymentDTO) {
        return createProjectDeploymentWithUuid(projectDeploymentDTO, null);
    }

    private long createProjectDeploymentWithUuid(ProjectDeploymentDTO projectDeploymentDTO, @Nullable UUID uuid) {
        ProjectDeployment projectDeployment = projectDeploymentDTO.toProjectDeployment();

        if (uuid != null) {
            projectDeployment.setUuid(uuid);
        }

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = CollectionUtils.map(
            projectDeploymentDTO.projectDeploymentWorkflows(),
            ProjectDeploymentWorkflowDTO::toProjectDeploymentWorkflow);

        long projectId = Validate.notNull(projectDeployment.getProjectId(), "projectId");

        validateWorkflowIds(
            projectDeploymentWorkflows,
            projectWorkflowService.getProjectWorkflowIds(projectId, projectDeployment.getProjectVersion()),
            projectId);

        checkConnectionAccess(projectId, projectDeploymentWorkflows, projectDeployment.getEnvironmentId(), List.of());
        validateConnectionsAccessible(projectDeploymentWorkflows, Set.of());

        return createProjectDeployment(projectDeployment, projectDeploymentWorkflows, projectDeploymentDTO.tags());
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_CREATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#result"),
        @AuditData(key = "projectId", value = "#projectDeployment.projectId"),
        @AuditData(key = "name", value = "#projectDeployment.name"),
        @AuditData(key = "workflowId", value = "#workflowId")
    })
    @PreAuthorize("hasPermission(#projectDeployment.projectId, 'Project', 'DEPLOYMENT_CREATE')")
    public long createProjectDeployment(
        ProjectDeployment projectDeployment, String workflowId, List<ProjectDeploymentWorkflowConnection> connections) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(connections);
        projectDeploymentWorkflow.setInputs(Map.of());
        projectDeploymentWorkflow.setProjectDeploymentId(projectDeployment.getId());
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return createProjectDeployment(projectDeployment, List.of(projectDeploymentWorkflow), List.of());
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_CREATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#result"),
        @AuditData(key = "projectId", value = "#projectDeployment.projectId"),
        @AuditData(key = "name", value = "#projectDeployment.name")
    })
    @PreAuthorize("hasPermission(#projectDeployment.projectId, 'Project', 'DEPLOYMENT_CREATE')")
    public long createProjectDeployment(
        ProjectDeployment projectDeployment, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows,
        List<Tag> tags) {

        long projectId = Validate.notNull(projectDeployment.getProjectId(), "projectId");

        Project project = projectService.getProject(projectId);

        if (!project.isPublished()) {
            throw new ConfigurationException(
                "Project id=%s is not published".formatted(projectId),
                ProjectDeploymentErrorType.PROJECT_NOT_PUBLISHED);
        }

        if (project.getLastProjectVersion() == projectDeployment.getProjectVersion()) {
            throw new ConfigurationException(
                "Project version v=%s cannot be in DRAFT".formatted(projectDeployment.getProjectVersion()),
                ProjectDeploymentErrorType.INVALID_PROJECT_VERSION);
        }

        if (StringUtils.isBlank(projectDeployment.getName())) {
            projectDeployment.setName(project.getName());
        }

        List<ProjectDeploymentChangeListener> projectDeploymentChangeListeners = getProjectDeploymentChangeListeners(
            null);

        notifyBeforeProjectDeploymentChange(
            projectDeploymentChangeListeners,
            new ProjectDeploymentChange(
                projectId, null, projectDeployment.getEnvironment(), null, projectDeployment.getProjectVersion()));

        if (!tags.isEmpty()) {
            projectDeployment.setTags(checkTags(tags));
        }

        projectDeployment = projectDeploymentService.create(projectDeployment);

        notifyProjectDeploymentChanged(
            projectDeploymentChangeListeners,
            new ProjectDeploymentChange(
                projectId, projectDeployment.getId(), projectDeployment.getEnvironment(), null,
                projectDeployment.getProjectVersion()));

        checkProjectDeploymentWorkflows(projectDeployment, -1, projectDeploymentWorkflows, List.of());

        return projectDeployment.getId();
    }

    // Starts a job in the deployment's environment, so a VIEWER must not reach it: an on-demand run of a Production
    // deployment is a write to the outside world. The deployment id is resolved server-side, which is what makes the
    // environment half of the check trustworthy — the caller does not get to say which environment they are judged in.
    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_WORKFLOW_RUN, data = {
        @AuditData(key = "projectDeploymentId", value = "#id"),
        @AuditData(key = "workflowId", value = "#workflowId"),
        @AuditData(key = "jobId", value = "#result")
    })
    @PreAuthorize("hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_EDIT')")
    @Transactional(propagation = Propagation.NEVER)
    public long createProjectDeploymentWorkflowJob(Long id, String workflowId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                id, workflowId);

        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(id);

        List<Long> connectionIds = projectDeploymentWorkflow.getConnections()
            .stream()
            .map(ProjectDeploymentWorkflowConnection::getConnectionId)
            .toList();

        connectionService.validateConnectionsActive(id, workflowId, connectionIds);

        return principalJobFacade.createJob(
            new JobParametersDTO(
                workflowId, projectDeploymentWorkflow.getInputs(),
                Map.of("projectVersion", projectDeployment.getProjectVersion())),
            id, PlatformType.AUTOMATION);
    }

    // Guarded here rather than beneath: ProjectDeploymentServiceImpl.delete carries no guard, and the triggers,
    // jobs and deployment workflows are torn down before it is reached.
    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_DELETED, data = {
        @AuditData(key = "projectDeploymentId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_DELETE')")
    public void deleteProjectDeployment(long id) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(id);

        for (ProjectDeploymentDeleteEventListener projectDeploymentDeleteEventListener : projectDeploymentDeleteEventListeners) {

            projectDeploymentDeleteEventListener.onBeforeDeleteProjectDeployment(id);
        }

        if (projectDeployment.isEnabled()) {
            enableProjectDeployment(projectDeployment.getId(), false);
        }

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(id);

        List<Long> jobIds = principalJobService.getJobIds(id, PlatformType.AUTOMATION);

        for (long jobId : jobIds) {
            triggerExecutionService.deleteJobTriggerExecution(jobId);

            principalJobService.deletePrincipalJobs(jobId, PlatformType.AUTOMATION);
        }

        List<Long> orderedJobIds = jobIds.stream()
            .distinct()
            .sorted(Comparator.reverseOrder())
            .toList();

        for (long jobId : orderedJobIds) {
            jobFacade.deleteJob(jobId);
        }

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
            projectDeploymentWorkflowService.delete(projectDeploymentWorkflow.getId());
        }

        projectDeploymentService.delete(id);

// TODO find a way to delete all tags not referenced anymore
//        project.getTagIds()
//            .forEach(tagService::delete);
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_CREATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#result?.projectDeploymentId"),
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "name", value = "#name")
    })
    @PreAuthorize("hasResourceScopeInEnvironment(#projectId, 'Project', 'DEPLOYMENT_CREATE', #environment)")
    public DeployedProject deployProject(
        long projectId, int projectVersion, Environment environment, @Nullable String name,
        @Nullable String description) {

        return deployProject(projectId, projectVersion, environment, name, description, null);
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_CREATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#result?.projectDeploymentId"),
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "name", value = "#name")
    })
    @PreAuthorize("hasResourceScopeInEnvironment(#projectId, 'Project', 'DEPLOYMENT_CREATE', #environment)")
    public DeployedProject deployProject(
        long projectId, int projectVersion, Environment environment, @Nullable String name,
        @Nullable String description, @Nullable UUID uuid) {

        Project project = projectService.getProject(projectId);

        List<ProjectWorkflow> projectWorkflows = getVersionProjectWorkflows(projectId, projectVersion);

        Map<String, String> draftWorkflowIds = getDraftWorkflowIds(project);

        List<PreparedWorkflow> preparedWorkflows = projectWorkflows.stream()
            .map(projectWorkflow -> prepareWorkflow(projectWorkflow, draftWorkflowIds, environment))
            .toList();

        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflows = new ArrayList<>();
        List<DeployedWorkflow> deployedWorkflows = new ArrayList<>();

        for (PreparedWorkflow preparedWorkflow : preparedWorkflows) {
            List<String> missing = getMissing(
                preparedWorkflow, projectWorkflows, preparedWorkflows, List.of(), environment);

            projectDeploymentWorkflows.add(preparedWorkflow.toProjectDeploymentWorkflowDTO(missing.isEmpty()));
            deployedWorkflows.add(DeployedWorkflow.of(preparedWorkflow.label(), missing));
        }

        long projectDeploymentId = createProjectDeploymentWithUuid(
            ProjectDeploymentDTO.builder()
                .projectId(projectId)
                .projectVersion(projectVersion)
                .environment(environment)
                .name(StringUtils.defaultIfBlank(name, project.getName()))
                .description(description)
                .enabled(false)
                .projectDeploymentWorkflows(projectDeploymentWorkflows)
                .build(),
            uuid);

        return new DeployedProject(projectDeploymentId, deployedWorkflows);
    }

    // Enabling installs the deployment's triggers with its own connections, so unattended repeating execution of a
    // Production workflow is obtainable here — strictly more than the single on-demand run the job guard denies.
    // Disabling is the first half of deleteProjectDeployment's tear-down and is reachable on its own, so without this a
    // member refused delete could still take a Production deployment's live triggers down. Nothing beneath closes
    // either: ProjectDeploymentServiceImpl.updateEnabled has no guard of its own. deleteProjectDeployment reaches this
    // by self-invocation, which does not cross the proxy, so deleting needs DEPLOYMENT_DELETE and not DEPLOYMENT_EDIT
    // as well.
    @Override
    @Audited(event = ProjectDeploymentAuditEvents.PROJECT_DEPLOYED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "projectDeploymentId", value = "#result?.projectDeploymentId"),
        @AuditData(key = "projectVersion", value = "#result?.projectVersion")
    })
    @PreAuthorize("hasResourceScopeInEnvironment(#projectId, 'Project', 'DEPLOYMENT_CREATE', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT) and " +
        "(#projectDeploymentId == null or hasPermission(#projectDeploymentId, 'ProjectDeployment', " +
        "'DEPLOYMENT_EDIT'))")
    public DeployProjectResultDTO deployProject(
        long projectId, @Nullable Long projectDeploymentId, List<String> enabledWorkflowUuids,
        List<DeploymentConnectionChoiceDTO> connections, Map<String, Map<String, ?>> inputs) {

        Project project = projectService.getProject(projectId);

        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        if (!ownedProjectIds.isEmpty()) {
            throw new NoSuchElementException();
        }

        ProjectDeployment projectDeployment = fetchDevelopmentProjectDeployment(projectId, projectDeploymentId);

        int projectVersion = getDeployableProjectVersion(project);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(projectId, projectVersion);

        checkWorkflowUuids(projectId, projectVersion, projectWorkflows, enabledWorkflowUuids, connections, inputs);

        long workspaceId = Objects.requireNonNull(project.getWorkspaceId(), "workspaceId");
        Map<String, ProjectDeploymentWorkflow> currentProjectDeploymentWorkflows = projectDeployment == null
            ? Map.of() : getProjectDeploymentWorkflowsByUuid(projectDeployment);
        Map<String, String> draftWorkflowIds = getWorkflowIdsByUuid(projectId, project.getLastProjectVersion());
        Map<String, List<ConnectionDTO>> candidateConnections = new HashMap<>();

        List<DeployProjectResultDTO.DeployedWorkflow> deployedWorkflows = new ArrayList<>();
        List<MissingInput> missingInputs = new ArrayList<>();
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = new ArrayList<>();
        List<UnresolvedConnection> unresolvedConnections = new ArrayList<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflows) {
            String workflowUuid = projectWorkflow.getUuidAsString();
            Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());
            ProjectDeploymentWorkflow currentProjectDeploymentWorkflow = currentProjectDeploymentWorkflows.get(
                workflowUuid);

            boolean enabled = enabledWorkflowUuids.contains(workflowUuid) ||
                (currentProjectDeploymentWorkflow != null && currentProjectDeploymentWorkflow.isEnabled());

            List<DeployedConnection> deployedConnections = new ArrayList<>();
            List<ProjectDeploymentWorkflowConnection> workflowConnections = new ArrayList<>();

            for (ComponentConnection componentConnection : componentConnectionFacade
                .getWorkflowComponentConnections(workflow.getId())) {

                List<ConnectionDTO> candidates = candidateConnections.computeIfAbsent(
                    componentConnection.componentName() + ":" + componentConnection.componentVersion(),
                    candidateKey -> getCandidateConnections(workspaceId, componentConnection));

                ConnectionDTO connection = chooseConnection(
                    workflowUuid, componentConnection, candidates, connections, currentProjectDeploymentWorkflow);

                if (connection == null) {
                    if (enabled && componentConnection.required()) {
                        unresolvedConnections.add(
                            toUnresolvedConnection(workflowUuid, workflow, componentConnection, candidates));
                    }

                    continue;
                }

                long connectionId = Objects.requireNonNull(connection.id(), "id");

                workflowConnections.add(
                    new ProjectDeploymentWorkflowConnection(
                        connectionId, componentConnection.key(), componentConnection.workflowNodeName()));
                deployedConnections.add(
                    new DeployedConnection(
                        componentConnection.workflowNodeName(), componentConnection.key(), connectionId,
                        connection.name()));
            }

            Map<String, ?> workflowInputs = resolveInputs(workflowUuid, inputs, currentProjectDeploymentWorkflow);

            if (enabled) {
                missingInputs.addAll(getMissingInputs(workflowUuid, workflow, workflowInputs));
            }

            projectDeploymentWorkflows.add(
                toProjectDeploymentWorkflow(workflow.getId(), enabled, workflowInputs, workflowConnections));
            deployedWorkflows.add(
                new DeployProjectResultDTO.DeployedWorkflow(
                    workflowUuid, workflow.getId(), getWorkflowName(workflow), enabled,
                    draftWorkflowIds.get(workflowUuid), deployedConnections));
        }

        checkConnectionChoicesMatchSlots(connections, deployedWorkflows);

        List<RemovedWorkflow> removedWorkflows = projectDeployment == null
            ? List.of() : getRemovedWorkflows(projectDeployment, projectWorkflows);

        if (!unresolvedConnections.isEmpty() || !missingInputs.isEmpty()) {
            return new DeployProjectResultDTO(
                projectDeployment == null ? null : projectDeployment.getId(), projectVersion, deployedWorkflows,
                removedWorkflows, unresolvedConnections, missingInputs);
        }

        long savedProjectDeploymentId = projectDeployment == null
            ? createDevelopmentProjectDeployment(project, projectVersion, projectDeploymentWorkflows)
            : redeployDevelopmentProjectDeployment(projectDeployment, projectVersion, projectDeploymentWorkflows);

        return new DeployProjectResultDTO(
            savedProjectDeploymentId, projectVersion, deployedWorkflows, removedWorkflows, List.of(), List.of());
    }

    // Enabling installs the deployment's triggers with its own connections, so unattended repeating execution of a
    // Production workflow is obtainable here — strictly more than the single on-demand run the job guard denies.
    // Disabling is the first half of deleteProjectDeployment's tear-down and is reachable on its own, so without this a
    // member refused delete could still take a Production deployment's live triggers down. Nothing beneath closes
    // either: ProjectDeploymentServiceImpl.updateEnabled has no guard of its own. deleteProjectDeployment reaches this
    // by self-invocation, which does not cross the proxy, so deleting needs DEPLOYMENT_DELETE and not DEPLOYMENT_EDIT
    // as well.
    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_ENABLED_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeploymentId"),
        @AuditData(key = "enabled", value = "#enable")
    })
    @PreAuthorize("hasPermission(#projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_EDIT')")
    public void enableProjectDeployment(long projectDeploymentId, boolean enable) {
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)
            .stream()
            .filter(ProjectDeploymentWorkflow::isEnabled)
            .toList();

        if (enable) {
            ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

            botGuard.checkBotsNotInUse(projectDeploymentId, projectDeploymentWorkflows);

            enableWorkflowTriggers(projectDeploymentWorkflows, !projectDeployment.isEnabled());
        } else {
            for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
                disableWorkflowTriggers(projectDeploymentWorkflow);
            }
        }

        projectDeploymentService.updateEnabled(projectDeploymentId, enable);
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_ENABLED_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeploymentId"),
        @AuditData(key = "enabled", value = "true")
    })
    @PreAuthorize("hasPermission(#projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_EDIT')")
    public void enableProjectDeployment(long projectDeploymentId, int projectVersion) {
        projectDeploymentService.confirmProjectVersion(projectDeploymentId, projectVersion);

        enableProjectDeployment(projectDeploymentId, true);
    }

    // Same reasoning as enableProjectDeployment, one level down: enabling reaches enableWorkflowTriggers and disabling
    // also calls stopRunningJobs, which kills the started jobs of this one workflow. The row acted on is looked up from
    // (projectDeploymentId, workflowId), so the id the guard keys on is the id the write is selected by.
    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_WORKFLOW_ENABLED_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeploymentId"),
        @AuditData(key = "workflowId", value = "#workflowId"),
        @AuditData(key = "enabled", value = "#enable")
    })
    @PreAuthorize("hasPermission(#projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_EDIT')")
    public void enableProjectDeploymentWorkflow(long projectDeploymentId, String workflowId, boolean enable) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentId, workflowId);

        boolean wasEnabled = projectDeploymentWorkflow.isEnabled();

        if (enable) {
            projectDeploymentWorkflow.setEnabled(true);

            botGuard.checkBotNotInUse(projectDeploymentWorkflow);
        }

        doEnableProjectDeploymentWorkflow(projectDeploymentId, workflowId, enable, !wasEnabled);

        projectDeploymentWorkflowService.updateEnabled(projectDeploymentWorkflow.getId(), enable);
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_WORKFLOW_ENABLED_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeploymentId"),
        @AuditData(key = "workflowId", value = "#workflowId"),
        @AuditData(key = "enabled", value = "true")
    })
    @PreAuthorize("hasPermission(#projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_EDIT')")
    public void enableProjectDeploymentWorkflow(long projectDeploymentId, String workflowId, int projectVersion) {
        projectDeploymentService.confirmProjectVersion(projectDeploymentId, projectVersion);

        enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, true);
    }

    // Needs its own annotation: it reaches the overload above by self-invocation, which does not cross the proxy, so
    // that guard never fires for this entry point. The check is environment-blind on purpose rather than by oversight —
    // no SpEL built-in reaches PermissionService.hasWorkspaceScopeForProject(long, String, Environment), which does
    // exist and is implemented; AutomationMethodSecurityExpressionRoot simply exposes no passthrough for it, so writing
    // an environment-aware expression here would mean adding one. Its only production caller is the embedded
    // connected-user facade, which resolves the project and the environment from the same request.
    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_WORKFLOW_ENABLED_UPDATED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "workflowId", value = "#workflowId"),
        @AuditData(key = "environment", value = "#environment"),
        @AuditData(key = "enabled", value = "#enable")
    })
    @PreAuthorize("hasPermission(#projectId, 'Project', 'DEPLOYMENT_EDIT')")
    public void enableProjectDeploymentWorkflow(
        long projectId, String workflowId, boolean enable, Environment environment) {

        long projectDeploymentId = projectDeploymentService.getProjectDeploymentId(projectId, environment);

        enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, enable);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_VIEW', #environment)")
    @Transactional(readOnly = true)
    public List<ProjectDeployment> getProjectDeployments(
        long workspaceId, Environment environment, @Nullable Long projectId, @Nullable Long tagId) {

        return filterVisibleProjectDeployments(
            projectDeploymentService.getProjectDeployments(false, environment, projectId, tagId, workspaceId));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getOwnedProjectDeploymentIds(
        Collection<Long> projectDeploymentIds, ProjectDeploymentOwner projectDeploymentOwner) {

        return projectOwnershipService.getOwnedProjectDeploymentIds(projectDeploymentIds, projectDeploymentOwner);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_VIEW')")
    @Transactional(readOnly = true)
    public ProjectDeploymentDTO getProjectDeployment(long id) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(id);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(
            projectDeployment.getProjectId(), projectDeployment.getProjectVersion());
        List<String> workflowIds = projectWorkflowService.getProjectWorkflowIds(
            projectDeployment.getProjectId(), projectDeployment.getProjectVersion());

        return new ProjectDeploymentDTO(
            projectDeployment,
            CollectionUtils.map(
                CollectionUtils.filter(
                    projectDeploymentWorkflowService.getProjectDeploymentWorkflows(id),
                    projectDeploymentWorkflow -> workflowIds.contains(projectDeploymentWorkflow.getWorkflowId())),
                projectDeploymentWorkflow -> toProjectDeploymentWorkflowDTO(
                    projectDeploymentWorkflow, projectDeployment, projectWorkflows)),
            projectService.getProject(projectDeployment.getProjectId()),
            getProjectDeploymentLastJob(Validate.notNull(projectDeployment.getId(), "id")),
            tagService.getTags(projectDeployment.getTagIds()));
    }

    @Override
    @PreAuthorize("hasPermission(#projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_VIEW')")
    @Transactional(readOnly = true)
    public ProjectDeploymentWorkflow getProjectDeploymentWorkflow(long projectDeploymentId, String workflowUuid) {
        String workflowId = projectWorkflowService.getProjectWorkflowWorkflowId(projectDeploymentId, workflowUuid);

        return projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentId, workflowId);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironmentId(#id, 'DEPLOYMENT_VIEW', #environmentId)")
    @Transactional(readOnly = true)
    public List<Tag> getProjectDeploymentTags(long id, Long environmentId) {
        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        List<ProjectDeployment> projectDeployments = projectDeploymentService.getProjectDeployments(
            false, environment, null, null, id);

        return tagService.getTags(
            projectDeployments.stream()
                .map(ProjectDeployment::getTagIds)
                .flatMap(Collection::stream)
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_VIEW')")
    public List<ProjectDeploymentWorkflowSettingsDTO> getProjectDeploymentWorkflowSettings(long id) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(id);

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(id);
        List<String> workflowIds = projectWorkflowService.getProjectWorkflowIds(
            projectDeployment.getProjectId(), projectDeployment.getProjectVersion());

        return workflowIds.stream()
            .map(workflowId -> getProjectDeploymentWorkflowSettings(workflowId, projectDeploymentWorkflows))
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasWorkspaceScopeInEnvironmentId(#workspaceId, 'DEPLOYMENT_VIEW', #environmentId)")
    public List<ChatWorkflow> getWorkspaceChatWorkflows(long workspaceId, @Nullable Long environmentId) {
        return listWorkspaceChatWorkflows(workspaceId, environmentId);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'DEPLOYMENT_VIEW')")
    public Optional<ChatWorkflow> findWorkspaceChatWorkflow(long workspaceId, String workflowExecutionId) {
        List<ChatWorkflow> chatWorkflows = listWorkspaceChatWorkflows(workspaceId, null);

        return chatWorkflows.stream()
            .filter(chatWorkflow -> Objects.equals(chatWorkflow.workflowExecutionId(), workflowExecutionId))
            .findFirst();
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironmentId(#id, 'DEPLOYMENT_VIEW', #environmentId)")
    public List<ProjectDeploymentDTO> getWorkspaceProjectDeployments(
        long id, Long environmentId, Long projectId, Long tagId, boolean includeAllFields) {

        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        List<ProjectDeployment> projectDeployments = filterVisibleProjectDeployments(
            projectDeploymentService.getProjectDeployments(false, environment, projectId, tagId, id));

        if (includeAllFields) {
            List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = projectDeploymentWorkflowService
                .getProjectDeploymentWorkflows(CollectionUtils.map(projectDeployments, ProjectDeployment::getId));
            List<Project> projects = getProjects(projectDeployments);
            List<Tag> tags = getTags(projectDeployments);

            List<Long> projectIds = projectDeployments.stream()
                .map(ProjectDeployment::getProjectId)
                .distinct()
                .toList();

            List<ProjectWorkflow> allProjectWorkflows = projectWorkflowService.getProjectWorkflows(projectIds);

            return CollectionUtils.map(
                projectDeployments,
                projectDeployment -> {
                    Project project = CollectionUtils.getFirst(
                        projects, curProject -> Objects.equals(curProject.getId(), projectDeployment.getProjectId()));

                    List<String> workflowIds = allProjectWorkflows.stream()
                        .filter(projectWorkflow -> Objects.equals(
                            projectWorkflow.getProjectId(), projectDeployment.getProjectId()) &&
                            projectWorkflow.getProjectVersion() == projectDeployment.getProjectVersion())
                        .map(ProjectWorkflow::getWorkflowId)
                        .toList();

                    List<ProjectWorkflow> deploymentProjectWorkflows = allProjectWorkflows.stream()
                        .filter(projectWorkflow -> Objects.equals(
                            projectWorkflow.getProjectId(), projectDeployment.getProjectId()))
                        .toList();

                    return new ProjectDeploymentDTO(
                        projectDeployment,
                        CollectionUtils.map(
                            CollectionUtils.filter(
                                projectDeploymentWorkflows,
                                projectDeploymentWorkflow -> Objects.equals(
                                    projectDeploymentWorkflow.getProjectDeploymentId(), projectDeployment.getId()) &&
                                    workflowIds.contains(projectDeploymentWorkflow.getWorkflowId())),
                            projectDeploymentWorkflow -> toProjectDeploymentWorkflowDTO(
                                projectDeploymentWorkflow, projectDeployment, deploymentProjectWorkflows)),
                        project,
                        getProjectDeploymentLastJob(Validate.notNull(projectDeployment.getId(), "id")),
                        filterTags(tags, projectDeployment));
                });
        } else {
            return CollectionUtils.map(projectDeployments, ProjectDeploymentDTO::new);
        }
    }

    // The deployment's id rather than the whole DTO, which is where this deliberately parts company with the sibling
    // createProjectDeployment. On create the DTO's environment IS the environment the row lands in, so reading it off
    // the DTO is sound. On update the environment is immutable — ProjectDeploymentServiceImpl.update copies onto the
    // persisted row and never touches it — so a DTO-supplied environment would let a caller name the environment they
    // are judged in and edit a Production deployment with a Development role. Keyed on the id, both the workspace and
    // the environment come from the stored row.
    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeploymentDTO.id"),
        @AuditData(key = "projectId", value = "#projectDeploymentDTO.projectId"),
        @AuditData(key = "name", value = "#projectDeploymentDTO.name")
    })
    @PreAuthorize("hasPermission(#projectDeploymentDTO.id, 'ProjectDeployment', 'DEPLOYMENT_CREATE')")
    public void updateProjectDeployment(ProjectDeploymentDTO projectDeploymentDTO) {
        ProjectDeployment projectDeployment = projectDeploymentDTO.toProjectDeployment();
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = CollectionUtils.map(
            projectDeploymentDTO.projectDeploymentWorkflows(),
            ProjectDeploymentWorkflowDTO::toProjectDeploymentWorkflow);

        ProjectDeployment storedProjectDeployment = projectDeploymentService.getProjectDeployment(
            Validate.notNull(projectDeployment.getId(), "id"));

        long projectId = Validate.notNull(storedProjectDeployment.getProjectId(), "projectId");

        if (!Objects.equals(projectDeployment.getProjectId(), projectId)) {
            throw new AccessDeniedException(
                "Project deployment %d does not belong to project %d".formatted(
                    storedProjectDeployment.getId(), projectDeployment.getProjectId()));
        }

        Project project = projectService.getProject(projectId);

        if (project.getLastProjectVersion() == projectDeployment.getProjectVersion()) {
            throw new ConfigurationException(
                "Project version v=%s cannot be in DRAFT".formatted(projectDeployment.getProjectVersion()),
                ProjectDeploymentErrorType.INVALID_PROJECT_VERSION);
        }

        validateWorkflowIds(
            projectDeploymentWorkflows,
            projectWorkflowService.getProjectWorkflowIds(projectId, projectDeployment.getProjectVersion()),
            projectId);

        List<ProjectDeploymentWorkflow> storedProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(storedProjectDeployment.getId());

        checkConnectionAccess(
            projectId, projectDeploymentWorkflows, storedProjectDeployment.getEnvironmentId(),
            storedProjectDeploymentWorkflows);
        validateConnectionsAccessible(projectDeploymentWorkflows, getConnectionIds(storedProjectDeploymentWorkflows));

        updateProjectDeployment(projectDeployment, projectDeploymentWorkflows, projectDeploymentDTO.tags());
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_UPDATED, data = {
        @AuditData(key = "projectId", value = "#projectId"),
        @AuditData(key = "projectVersion", value = "#projectVersion"),
        @AuditData(key = "workflowUuid", value = "#workflowUuid"),
        @AuditData(key = "environmentId", value = "#environmentId")
    })
    @PreAuthorize("hasPermission(#projectId, 'Project', 'DEPLOYMENT_CREATE')")
    public void updateProjectDeployment(
        long projectId, int projectVersion, String workflowUuid,
        List<ProjectDeploymentWorkflowConnection> connections, Long environmentId) {

        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(
            projectDeploymentService.getProjectDeploymentId(projectId, environment));

        projectDeployment.setProjectVersion(projectVersion);

        List<ProjectDeploymentWorkflow> oldProjectDeploymentWorkflows = projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeployment.getId());

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = projectWorkflowService
            .getProjectWorkflows(projectDeployment.getProjectId(), projectVersion)
            .stream()
            .map(curProjectWorkflow -> {
                ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

                projectDeploymentWorkflow.setProjectDeploymentId(projectId);
                projectDeploymentWorkflow.setWorkflowId(curProjectWorkflow.getWorkflowId());

                if (Objects.equals(curProjectWorkflow.getUuidAsString(), workflowUuid)) {
                    projectDeploymentWorkflow.setConnections(connections);
                    projectDeploymentWorkflow.setEnabled(
                        getFirst(curProjectWorkflow, oldProjectDeploymentWorkflows, projectDeployment)
                            .map(ProjectDeploymentWorkflow::isEnabled)
                            .orElse(false));
                    projectDeploymentWorkflow.setInputs(Map.of());
                } else {
                    return getFirst(curProjectWorkflow, oldProjectDeploymentWorkflows, projectDeployment)
                        .map(curProjectDeploymentWorkflow -> {
                            projectDeploymentWorkflow.setConnections(curProjectDeploymentWorkflow.getConnections());
                            projectDeploymentWorkflow.setEnabled(curProjectDeploymentWorkflow.isEnabled());
                            projectDeploymentWorkflow.setInputs(curProjectDeploymentWorkflow.getInputs());

                            return projectDeploymentWorkflow;
                        })
                        .orElse(projectDeploymentWorkflow);
                }

                return projectDeploymentWorkflow;
            })
            .toList();

        updateProjectDeployment(projectDeployment, projectDeploymentWorkflows, List.of());
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeployment.id"),
        @AuditData(key = "projectId", value = "#projectDeployment.projectId"),
        @AuditData(key = "name", value = "#projectDeployment.name")
    })
    @PreAuthorize("hasPermission(#projectDeployment.id, 'ProjectDeployment', 'DEPLOYMENT_CREATE')")
    public void updateProjectDeployment(
        ProjectDeployment projectDeployment, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows,
        List<Tag> tags) {

        if (!tags.isEmpty()) {
            projectDeployment.setTags(tags);
        }

        ProjectDeployment oldProjectDeployment = projectDeploymentService.getProjectDeployment(
            projectDeployment.getId());

        List<ProjectDeploymentChangeListener> projectDeploymentChangeListeners = getProjectDeploymentChangeListeners(
            oldProjectDeployment.getId());
        ProjectDeploymentChange projectDeploymentChange = new ProjectDeploymentChange(
            oldProjectDeployment.getProjectId(), oldProjectDeployment.getId(), oldProjectDeployment.getEnvironment(),
            oldProjectDeployment.getProjectVersion(), projectDeployment.getProjectVersion());

        notifyBeforeProjectDeploymentChange(projectDeploymentChangeListeners, projectDeploymentChange);

        projectDeploymentService.update(projectDeployment);

        notifyProjectDeploymentChanged(projectDeploymentChangeListeners, projectDeploymentChange);

        checkProjectDeploymentWorkflows(
            projectDeployment, oldProjectDeployment.getProjectVersion(), projectDeploymentWorkflows,
            projectWorkflowService.getProjectWorkflows(projectDeployment.getProjectId()));
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#id"),
        @AuditData(key = "name", value = "#name")
    })
    @PreAuthorize("hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_EDIT')")
    public void updateProjectDeploymentDetails(long id, String name, @Nullable String description) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(id);

        projectDeployment.setDescription(description);
        projectDeployment.setName(name);

        projectDeploymentService.update(projectDeployment);
    }

    // The tag-only ProjectDeploymentServiceImpl.update(long, List) overload carries no guard — only
    // update(ProjectDeployment) does — so this was reachable by any authenticated caller.
    @Override
    @PreAuthorize("hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_EDIT')")
    public void updateProjectDeploymentTags(long id, List<Tag> tags) {
        projectDeploymentService.update(id, CollectionUtils.map(checkTags(tags), Tag::getId));
    }

    @Override
    @PreAuthorize("hasPermission(#projectDeploymentId, 'ProjectDeployment', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public Optional<String> fetchAgentApprovalLockReason(long projectDeploymentId, Environment environment) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

        return getEnvironmentApprovalLockReason(
            projectDeployment.getProjectId(), environment, projectDeployment.getProjectVersion());
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public Optional<String> fetchAgentApprovalLockReason(
        long projectId, Environment environment, int projectVersion) {

        return getEnvironmentApprovalLockReason(projectId, environment, projectVersion);
    }

    @Override
    @PreAuthorize("hasPermission(#projectDeploymentId, 'ProjectDeployment', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public Optional<String> fetchAgentApprovalLockReason(
        long projectId, long projectDeploymentId, int projectVersion) {

        ProjectDeployment projectDeployment = getProjectDeployment(projectId, projectDeploymentId);

        int deployedVersion = projectDeployment.getProjectVersion();

        if (deployedVersion == projectVersion) {
            return Optional.empty();
        }

        if (projectDeployment.isEnabled()) {
            return getEnvironmentApprovalLockReason(projectId, projectDeployment.getEnvironment(), projectVersion);
        }

        return getApprovalLockReason(projectId, Set.of(deployedVersion), projectVersion);
    }

    private Optional<String> getEnvironmentApprovalLockReason(
        long projectId, Environment environment, int projectVersion) {

        Set<Integer> comparedVersions = new HashSet<>();

        Integer lastPublishedVersion = getLastPublishedVersion(projectId);

        if (lastPublishedVersion != null) {
            comparedVersions.add(lastPublishedVersion);
        }

        for (ProjectDeployment projectDeployment : projectDeploymentService.getAllProjectDeployments(projectId)) {
            if (projectDeployment.getEnvironment() == environment) {
                comparedVersions.add(projectDeployment.getProjectVersion());
            }
        }

        return getApprovalLockReason(projectId, comparedVersions, projectVersion);
    }

    private Optional<String> getApprovalLockReason(long projectId, Set<Integer> comparedVersions, int projectVersion) {
        Map<String, String> definitions = getAgentDefinitions(projectId, projectVersion);

        for (int comparedVersion : comparedVersions) {
            if (comparedVersion != projectVersion &&
                isLoosened(getAgentDefinitions(projectId, comparedVersion), definitions)) {

                return Optional.of(
                    "An agent in this project limits who can answer its approvals, and version " + projectVersion +
                        " limits less, so a person has to make this change in ByteChef.");
            }
        }

        return Optional.empty();
    }

    private static boolean isLoosened(Map<String, String> definitions, Map<String, String> newDefinitions) {
        for (Map.Entry<String, String> entry : definitions.entrySet()) {
            String newDefinition = newDefinitions.get(entry.getKey());

            if (newDefinition != null && AgentApprovalUtils.isLoosened(entry.getValue(), newDefinition)) {
                return true;
            }
        }

        return false;
    }

    private @Nullable Integer getLastPublishedVersion(long projectId) {
        Project project = projectService.getProject(projectId);

        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        return lastPublishedProjectVersion == null ? null : lastPublishedProjectVersion.getVersion();
    }

    private ProjectDeployment getProjectDeployment(long projectId, long projectDeploymentId) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

        if (!Objects.equals(projectDeployment.getProjectId(), projectId)) {
            throw new IllegalArgumentException(
                "Project deployment id=%s does not belong to project id=%s".formatted(projectDeploymentId, projectId));
        }

        return projectDeployment;
    }

    private Map<String, String> getAgentDefinitions(long projectId, int projectVersion) {
        Map<String, String> definitions = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            if (projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT) {
                Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

                definitions.put(projectWorkflow.getUuidAsString(), workflow.getDefinition());
            }
        }

        return definitions;
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'DEPLOYMENT_PUSH')")
    @Transactional(readOnly = true)
    public ProjectDeploymentLineage resolveProjectDeploymentLineage(
        long projectId, @Nullable Long projectDeploymentId, Environment targetEnvironment) {

        UUID uuid;

        if (projectDeploymentId == null) {
            uuid = findProjectLineageUuid(projectId);
        } else {
            ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

            if (!Objects.equals(projectDeployment.getProjectId(), projectId)) {
                throw new ConfigurationException(
                    "Project deployment id=%s does not belong to project id=%s".formatted(
                        projectDeploymentId, projectId),
                    ProjectDeploymentErrorType.DEPLOYMENT_OF_ANOTHER_PROJECT);
            }

            uuid = projectDeployment.getUuid();
        }

        if (uuid == null) {
            return new ProjectDeploymentLineage(null, null);
        }

        Optional<ProjectDeployment> targetProjectDeployment = projectDeploymentService.fetchProjectDeployment(
            uuid, targetEnvironment);

        return new ProjectDeploymentLineage(uuid, targetProjectDeployment.map(ProjectDeployment::getId)
            .orElse(null));
    }

    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeploymentWorkflow.projectDeploymentId"),
        @AuditData(key = "workflowId", value = "#projectDeploymentWorkflow.workflowId"),
        @AuditData(key = "enabled", value = "#projectDeploymentWorkflow.enabled")
    })
    @PreAuthorize("hasPermission(#projectDeploymentWorkflow.projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_EDIT') and "
        +
        "(#projectDeploymentWorkflow.id == null or " +
        "hasPermission(#projectDeploymentWorkflow.id, 'ProjectDeploymentWorkflow', 'DEPLOYMENT_EDIT'))")
    public void saveProjectDeploymentWorkflow(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        long projectDeploymentId = projectDeploymentWorkflow.getProjectDeploymentId();
        String workflowId = projectDeploymentWorkflow.getWorkflowId();

        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(
            projectDeployment.getProjectId(), projectDeployment.getProjectVersion());

        boolean deployed = projectWorkflows.stream()
            .anyMatch(projectWorkflow -> Objects.equals(projectWorkflow.getWorkflowId(), workflowId));

        if (!deployed) {
            throw new IllegalArgumentException(
                "Workflow %s does not belong to project deployment %d".formatted(workflowId, projectDeploymentId));
        }

        Workflow workflow = workflowService.getWorkflow(workflowId);

        projectDeploymentWorkflow.setConnections(
            filterWorkflowConnections(workflowId, projectDeploymentWorkflow.getConnections()));

        validateProjectDeploymentWorkflowConnections(
            projectDeploymentWorkflow.getConnections(), workflow, projectDeployment.getEnvironmentId());

        if (projectDeploymentWorkflow.isEnabled()) {
            checkRequiredConnections(workflow, projectDeploymentWorkflow);
            checkCalledWorkflows(projectDeployment, workflow, projectWorkflows);
        }

        Optional<ProjectDeploymentWorkflow> storedProjectDeploymentWorkflowOptional =
            projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(projectDeploymentId, workflowId);

        boolean wasEnabled = storedProjectDeploymentWorkflowOptional
            .map(ProjectDeploymentWorkflow::isEnabled)
            .orElse(false);

        if (storedProjectDeploymentWorkflowOptional.isEmpty()) {
            ProjectDeploymentWorkflow createdProjectDeploymentWorkflow = createEmptyProjectDeploymentWorkflow(
                projectDeploymentId, workflowId);

            projectDeploymentWorkflow.setId(createdProjectDeploymentWorkflow.getId());
            projectDeploymentWorkflow.setVersion(createdProjectDeploymentWorkflow.getVersion());
        }

        updateProjectDeploymentWorkflow(projectDeploymentWorkflow);

        if (projectDeployment.isEnabled() && wasEnabled && !projectDeploymentWorkflow.isEnabled()) {
            stopRunningJobs(projectDeploymentWorkflow);
        }
    }

    // Repoints a deployed workflow's connections and inputs, and ProjectDeploymentWorkflowServiceImpl.update carries no
    // guard. Keyed on the row's own id, because that is what the write selects by — update() looks the row up by
    // getId() and neither reads nor copies the argument's projectDeploymentId. Keying on projectDeploymentId instead
    // would check a deployment the write never touches: the REST path
    // /project-deployments/{id}/project-deployment-workflows/{projectDeploymentWorkflowId} supplies the two
    // independently, so a member who is editor in Development and viewer in Production could satisfy a
    // projectDeploymentId-keyed check against Development while repointing a Production row.
    @Override
    @Audited(event = ProjectDeploymentAuditEvents.DEPLOYMENT_UPDATED, data = {
        @AuditData(key = "projectDeploymentId", value = "#projectDeploymentWorkflow.projectDeploymentId"),
        @AuditData(key = "workflowId", value = "#projectDeploymentWorkflow.workflowId"),
        @AuditData(key = "enabled", value = "#projectDeploymentWorkflow.enabled")
    })
    @PreAuthorize("hasPermission(#projectDeploymentWorkflow.id, 'ProjectDeploymentWorkflow', 'DEPLOYMENT_EDIT')")
    public void updateProjectDeploymentWorkflow(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        ProjectDeploymentWorkflow oldProjectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                Validate.notNull(projectDeploymentWorkflow.getId(), "id"));

        if (!Objects.equals(
            projectDeploymentWorkflow.getProjectDeploymentId(),
            oldProjectDeploymentWorkflow.getProjectDeploymentId())) {

            throw new AccessDeniedException(
                "Project deployment workflow %d does not belong to project deployment %d".formatted(
                    oldProjectDeploymentWorkflow.getId(), projectDeploymentWorkflow.getProjectDeploymentId()));
        }

        if (!Objects.equals(projectDeploymentWorkflow.getWorkflowId(), oldProjectDeploymentWorkflow.getWorkflowId())) {
            throw new IllegalArgumentException(
                "Project deployment workflow %d cannot be moved to workflow %s".formatted(
                    oldProjectDeploymentWorkflow.getId(), projectDeploymentWorkflow.getWorkflowId()));
        }

        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(
            oldProjectDeploymentWorkflow.getProjectDeploymentId());

        checkProjectDeploymentWorkflowConnectionUsage(
            projectDeploymentWorkflow.getConnections(), oldProjectDeploymentWorkflow.getConnections(),
            oldProjectDeploymentWorkflow.getWorkflowId(), projectDeployment.getEnvironment());
        checkConnectionAccess(
            Validate.notNull(projectDeployment.getProjectId(), "projectId"), List.of(projectDeploymentWorkflow),
            projectDeployment.getEnvironmentId(), List.of(oldProjectDeploymentWorkflow));
        validateConnectionsAccessible(
            List.of(projectDeploymentWorkflow), getConnectionIds(List.of(oldProjectDeploymentWorkflow)));

        validateProjectDeploymentWorkflow(projectDeployment, projectDeploymentWorkflow);

        botGuard.checkBotNotInUse(projectDeploymentWorkflow);

        ProjectDeploymentWorkflow updatedProjectDeploymentWorkflow = projectDeploymentWorkflowService.update(
            projectDeploymentWorkflow);

        boolean oldTriggersEnabled = projectDeployment.isEnabled() && oldProjectDeploymentWorkflow.isEnabled();

        if (oldTriggersEnabled) {
            disableWorkflowTriggers(oldProjectDeploymentWorkflow);
        }

        if (projectDeployment.isEnabled() && updatedProjectDeploymentWorkflow.isEnabled()) {
            try {
                enableWorkflowTriggers(updatedProjectDeploymentWorkflow, true);
            } catch (RuntimeException exception) {
                if (oldTriggersEnabled) {
                    restoreWorkflowTriggers(oldProjectDeploymentWorkflow, exception);
                }

                throw exception;
            }
        }
    }

    @Override
    @SuppressFBWarnings("EI")
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    private @Nullable UUID findProjectLineageUuid(long projectId) {
        List<ProjectDeployment> projectDeployments = getUnownedProjectDeployments(projectId);
        Set<UUID> uuids = new LinkedHashSet<>();

        for (ProjectDeployment projectDeployment : projectDeployments) {
            uuids.add(projectDeployment.getUuid());
        }

        if (uuids.isEmpty()) {
            return null;
        }

        if (uuids.size() > 1) {
            String deployments = projectDeployments.stream()
                .map(projectDeployment -> "id=%s (%s, \"%s\")".formatted(
                    projectDeployment.getId(), projectDeployment.getEnvironment(), projectDeployment.getName()))
                .collect(Collectors.joining(", "));

            throw new ConfigurationException(
                ("Project id=%s has deployments that are not linked to each other: %s. Pass projectDeploymentId to " +
                    "choose the deployment to promote.").formatted(projectId, deployments),
                ProjectDeploymentErrorType.AMBIGUOUS_DEPLOYMENT_LINEAGE);
        }

        return uuids.iterator()
            .next();
    }

    private List<ProjectDeployment> getUnownedProjectDeployments(long projectId) {
        List<ProjectDeployment> projectDeployments = projectDeploymentService.getProjectDeployments(projectId);

        List<Long> projectDeploymentIds = projectDeployments.stream()
            .map(ProjectDeployment::getId)
            .toList();
        Set<Long> ownedProjectDeploymentIds = new HashSet<>();

        for (ProjectDeploymentOwner projectDeploymentOwner : ProjectDeploymentOwner.values()) {
            ownedProjectDeploymentIds.addAll(
                projectOwnershipService.getOwnedProjectDeploymentIds(projectDeploymentIds, projectDeploymentOwner));
        }

        return projectDeployments.stream()
            .filter(projectDeployment -> !ownedProjectDeploymentIds.contains(projectDeployment.getId()))
            .toList();
    }

    private List<ChatWorkflow> listWorkspaceChatWorkflows(long workspaceId, @Nullable Long environmentId) {
        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        List<ProjectDeployment> projectDeployments = projectDeploymentService.getProjectDeployments(
            false, environment, null, null, workspaceId);

        if (projectDeployments.isEmpty()) {
            return List.of();
        }

        List<ProjectDeployment> enabledProjectDeployments = projectDeployments.stream()
            .filter(ProjectDeployment::isEnabled)
            .toList();

        if (enabledProjectDeployments.isEmpty()) {
            return List.of();
        }

        List<Long> projectDeploymentIds = enabledProjectDeployments.stream()
            .map(ProjectDeployment::getId)
            .toList();

        List<ProjectDeploymentWorkflow> enabledProjectDeploymentWorkflows = projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentIds)
            .stream()
            .filter(ProjectDeploymentWorkflow::isEnabled)
            .toList();

        if (enabledProjectDeploymentWorkflows.isEmpty()) {
            return List.of();
        }

        List<String> workflowIds = enabledProjectDeploymentWorkflows.stream()
            .map(ProjectDeploymentWorkflow::getWorkflowId)
            .distinct()
            .toList();

        Map<String, Workflow> workflowMap = workflowService.getWorkflows(workflowIds)
            .stream()
            .collect(Collectors.toMap(Workflow::getId, Function.identity()));

        Map<String, ProjectWorkflow> projectWorkflowMap = projectWorkflowService
            .getWorkflowProjectWorkflows(workflowIds)
            .stream()
            .collect(Collectors.toMap(ProjectWorkflow::getWorkflowId, Function.identity()));

        List<Project> projects = projectService.getProjects(
            enabledProjectDeployments.stream()
                .map(ProjectDeployment::getProjectId)
                .distinct()
                .toList());

        Map<Long, Project> projectMap = projects.stream()
            .collect(Collectors.toMap(project -> Objects.requireNonNull(project.getId(), "id"), Function.identity()));

        Map<Long, ProjectDeployment> projectDeploymentMap = enabledProjectDeployments.stream()
            .collect(Collectors.toMap(ProjectDeployment::getId, Function.identity()));

        Map<TriggerDefinitionKey, TriggerDefinition> triggerDefinitionMap = new HashMap<>();

        List<ChatWorkflow> chatWorkflows = new ArrayList<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : enabledProjectDeploymentWorkflows) {
            Workflow workflow = workflowMap.get(projectDeploymentWorkflow.getWorkflowId());

            if (workflow == null) {
                continue;
            }

            List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.ofEnabled(workflow);

            if (!HostedChatTriggers.hasHostedChatTrigger(workflowTriggers)) {
                continue;
            }

            ProjectWorkflow projectWorkflow = projectWorkflowMap.get(workflow.getId());

            String webhookExecutionId = resolveStaticWebhookExecutionId(
                workflowTriggers, projectDeploymentWorkflow, projectWorkflow, triggerDefinitionMap);

            if (webhookExecutionId == null) {
                continue;
            }

            ProjectDeployment projectDeployment =
                projectDeploymentMap.get(projectDeploymentWorkflow.getProjectDeploymentId());

            if (projectDeployment == null) {
                continue;
            }

            Project project = projectMap.get(projectDeployment.getProjectId());

            if (project == null) {
                continue;
            }

            chatWorkflows.add(
                new ChatWorkflow(
                    projectDeploymentWorkflow.getProjectDeploymentId(), projectDeployment.getProjectId(),
                    project.getName(), projectWorkflow.getId(), webhookExecutionId, workflow.getId(),
                    workflow.getLabel() == null ? "Untitled Workflow" : workflow.getLabel()));
        }

        return chatWorkflows;
    }

    @Nullable
    private String resolveStaticWebhookExecutionId(
        List<WorkflowTrigger> workflowTriggers, ProjectDeploymentWorkflow projectDeploymentWorkflow,
        @Nullable ProjectWorkflow projectWorkflow,
        Map<TriggerDefinitionKey, TriggerDefinition> triggerDefinitionCache) {

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            if (!HostedChatTriggers.isHostedChatTrigger(workflowTrigger)) {
                continue;
            }

            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

            TriggerDefinitionKey triggerDefinitionKey = new TriggerDefinitionKey(
                workflowNodeType.name(), workflowNodeType.version(),
                Objects.requireNonNull(workflowNodeType.operation()));

            TriggerDefinition triggerDefinition = triggerDefinitionCache.computeIfAbsent(
                triggerDefinitionKey,
                lookupKey -> triggerDefinitionService.getTriggerDefinition(
                    lookupKey.name(), lookupKey.version(), lookupKey.operation()));

            if (triggerDefinition.getType() == TriggerType.STATIC_WEBHOOK) {
                if (projectWorkflow == null) {
                    return null;
                }

                WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
                    PlatformType.AUTOMATION, projectDeploymentWorkflow.getProjectDeploymentId(),
                    projectWorkflow.getUuidAsString(), workflowTrigger.getName());

                return workflowExecutionId.toString();
            }
        }

        return null;
    }

    private void checkProjectDeploymentWorkflows(
        ProjectDeployment projectDeployment, int oldProjectVersion,
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows, List<ProjectWorkflow> allProjectWorkflows) {

        if (projectDeployment.isEnabled()) {
            botGuard.checkBotsNotInUse(projectDeployment.getId(), projectDeploymentWorkflows);
        }

        List<ProjectDeploymentWorkflow> oldProjectDeploymentWorkflows = List.of();

        if (oldProjectVersion != -1) {
            oldProjectDeploymentWorkflows = projectDeploymentWorkflowService.getProjectDeploymentWorkflows(
                projectDeployment.getId());
        }

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
            ProjectDeploymentWorkflow oldProjectDeploymentWorkflow = null;

            if (oldProjectVersion != -1) {
                String workflowUuid = allProjectWorkflows.stream()
                    .filter(curProjectWorkflow -> Objects.equals(
                        curProjectWorkflow.getWorkflowId(), projectDeploymentWorkflow.getWorkflowId()))
                    .findFirst()
                    .map(ProjectWorkflow::getUuidAsString)
                    .orElseThrow(() -> new IllegalArgumentException(
                        "Project workflow with workflowId=%s not found".formatted(
                            projectDeploymentWorkflow.getWorkflowId())));

                String oldWorkflowId = allProjectWorkflows.stream()
                    .filter(curProjectWorkflow -> Objects.equals(
                        curProjectWorkflow.getUuidAsString(), workflowUuid) &&
                        curProjectWorkflow.getProjectVersion() == oldProjectVersion)
                    .map(ProjectWorkflow::getWorkflowId)
                    .findFirst()
                    .orElse(null);

                if (oldWorkflowId != null) {
                    oldProjectDeploymentWorkflow = oldProjectDeploymentWorkflows.stream()
                        .filter(
                            curProjectDeploymentWorkflow -> Objects.equals(curProjectDeploymentWorkflow.getWorkflowId(),
                                oldWorkflowId))
                        .findFirst()
                        .orElse(null);
                }
            }

            checkProjectDeploymentWorkflowConnectionUsage(
                projectDeploymentWorkflow.getConnections(),
                oldProjectDeploymentWorkflow == null ? List.of() : oldProjectDeploymentWorkflow.getConnections(),
                projectDeploymentWorkflow.getWorkflowId(), projectDeployment.getEnvironment());
            validateProjectDeploymentWorkflow(projectDeployment, projectDeploymentWorkflow);

            if (oldProjectDeploymentWorkflow == null) {
                projectDeploymentWorkflow.setProjectDeploymentId(projectDeployment.getId());

                projectDeploymentWorkflowService.create(projectDeploymentWorkflow);

                if (projectDeployment.isEnabled() && projectDeploymentWorkflow.isEnabled()) {
                    doEnableProjectDeploymentWorkflow(
                        projectDeployment.getId(), projectDeploymentWorkflow.getWorkflowId(), true, true);
                }
            } else {
                String oldWorkflowId = oldProjectDeploymentWorkflow.getWorkflowId();
                boolean wasEnabled = oldProjectDeploymentWorkflow.isEnabled();

                oldProjectDeploymentWorkflow.setConnections(projectDeploymentWorkflow.getConnections());
                oldProjectDeploymentWorkflow.setEnabled(projectDeploymentWorkflow.isEnabled());
                oldProjectDeploymentWorkflow.setInputs(projectDeploymentWorkflow.getInputs());
                oldProjectDeploymentWorkflow.setWorkflowId(projectDeploymentWorkflow.getWorkflowId());

                if (projectDeploymentWorkflow.isEnabled()) {
                    ProjectDeploymentWorkflow disabledProjectDeploymentWorkflow = null;

                    if (projectDeployment.isEnabled() && wasEnabled) {
                        disabledProjectDeploymentWorkflow =
                            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                                projectDeployment.getId(), oldWorkflowId);

                        disableWorkflowTriggers(disabledProjectDeploymentWorkflow);

                        if (!canKeepRunningJobs(oldWorkflowId, projectDeploymentWorkflow.getWorkflowId())) {
                            stopRunningJobs(disabledProjectDeploymentWorkflow);
                        }
                    }

                    projectDeploymentWorkflowService.update(oldProjectDeploymentWorkflow);

                    if (projectDeployment.isEnabled()) {
                        try {
                            doEnableProjectDeploymentWorkflow(
                                projectDeployment.getId(), projectDeploymentWorkflow.getWorkflowId(), true, true);
                        } catch (RuntimeException runtimeException) {
                            if (disabledProjectDeploymentWorkflow != null) {
                                restoreWorkflowTriggers(disabledProjectDeploymentWorkflow, runtimeException);
                            }

                            throw runtimeException;
                        }
                    }
                } else {
                    if (wasEnabled) {
                        doEnableProjectDeploymentWorkflow(projectDeployment.getId(), oldWorkflowId, false, false);
                    }

                    projectDeploymentWorkflowService.update(oldProjectDeploymentWorkflow);
                }
            }
        }

        for (ProjectDeploymentWorkflow oldProjectDeploymentWorkflow : oldProjectDeploymentWorkflows) {
            String workflowUuid = allProjectWorkflows.stream()
                .filter(curProjectWorkflow -> Objects.equals(
                    curProjectWorkflow.getWorkflowId(), oldProjectDeploymentWorkflow.getWorkflowId()))
                .findFirst()
                .map(ProjectWorkflow::getUuidAsString)
                .orElseThrow(() -> new IllegalArgumentException(
                    "Project workflow with workflowId=%s not found".formatted(
                        oldProjectDeploymentWorkflow.getWorkflowId())));

            String workflowId = allProjectWorkflows.stream()
                .filter(curProjectWorkflow -> Objects.equals(
                    curProjectWorkflow.getUuidAsString(), workflowUuid) &&
                    curProjectWorkflow.getProjectVersion() == projectDeployment.getProjectVersion())
                .findFirst()
                .map(ProjectWorkflow::getWorkflowId)
                .orElse(null);

            if (workflowId == null || CollectionUtils.noneMatch(
                projectDeploymentWorkflows,
                projectDeploymentWorkflow -> Objects.equals(projectDeploymentWorkflow.getWorkflowId(), workflowId))) {

                if (oldProjectDeploymentWorkflow.isEnabled()) {
                    doEnableProjectDeploymentWorkflow(
                        projectDeployment.getId(), oldProjectDeploymentWorkflow.getWorkflowId(), false, false);
                }

                projectDeploymentWorkflowService.delete(oldProjectDeploymentWorkflow.getId());
            }
        }
    }

    private void checkCalledWorkflows(
        ProjectDeployment projectDeployment, Workflow workflow, List<ProjectWorkflow> projectWorkflows) {

        Map<String, String> workflowUuidIds = projectWorkflows.stream()
            .collect(Collectors.toMap(ProjectWorkflow::getUuidAsString, ProjectWorkflow::getWorkflowId));

        CalledWorkflows calledWorkflows = getCalledWorkflows(workflow, workflowUuidIds);

        List<String> missing = getMissingInOtherProjects(
            calledWorkflows.otherWorkflowUuids(), projectDeployment.getProjectId(),
            projectDeployment.getEnvironment());

        if (!missing.isEmpty()) {
            throw new ConfigurationException(
                "Workflow id=%s cannot be enabled, missing: %s".formatted(
                    workflow.getId(), String.join(", ", missing)),
                ProjectDeploymentErrorType.CALLED_WORKFLOW_NOT_AVAILABLE);
        }

        for (String calledWorkflowId : calledWorkflows.workflowIds()) {
            Optional<ProjectDeploymentWorkflow> calledProjectDeploymentWorkflowOptional =
                projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(
                    projectDeployment.getId(), calledWorkflowId);

            ProjectDeploymentWorkflow calledProjectDeploymentWorkflow = calledProjectDeploymentWorkflowOptional
                .orElseGet(ProjectDeploymentWorkflow::new);

            checkCalledWorkflow(workflow, calledWorkflowId, calledProjectDeploymentWorkflow);

            if (calledProjectDeploymentWorkflowOptional.isEmpty()) {
                createEmptyProjectDeploymentWorkflow(projectDeployment.getId(), calledWorkflowId);
            }
        }
    }

    private void checkCalledWorkflow(
        Workflow workflow, String calledWorkflowId, ProjectDeploymentWorkflow calledProjectDeploymentWorkflow) {

        Workflow calledWorkflow = workflowService.getWorkflow(calledWorkflowId);

        List<String> missingConnections = getMissingConnections(calledWorkflow, calledProjectDeploymentWorkflow);

        if (!missingConnections.isEmpty()) {
            throw new ConfigurationException(
                "Workflow id=%s calls workflow id=%s, which misses these connections in the deployment: %s".formatted(
                    workflow.getId(), calledWorkflowId, String.join(", ", missingConnections)),
                ProjectDeploymentErrorType.WORKFLOW_CONNECTIONS_NOT_FOUND);
        }
    }

    private void checkRequiredConnections(
        Workflow workflow, ProjectDeploymentWorkflow projectDeploymentWorkflow) {

        List<String> missingConnections = getMissingConnections(workflow, projectDeploymentWorkflow);

        if (!missingConnections.isEmpty()) {
            throw new ConfigurationException(
                "Not all required connections are set for a workflow with id=%s, missing: %s".formatted(
                    workflow.getId(), String.join(", ", missingConnections)),
                ProjectDeploymentErrorType.WORKFLOW_CONNECTIONS_NOT_FOUND);
        }
    }

    private static void collectValues(@Nullable Object value, String key, Set<String> values) {
        if (value instanceof Map<?, ?> map) {
            if (map.get(key) instanceof String string) {
                values.add(string);
            }

            for (Object item : map.values()) {
                collectValues(item, key, values);
            }
        } else if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                collectValues(item, key, values);
            }
        }
    }

    private void checkConnectionAccess(
        long projectId, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows, long environmentId,
        List<ProjectDeploymentWorkflow> storedProjectDeploymentWorkflows) {

        if (SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)) {
            return;
        }

        Map<String, String> workflowUuids = projectWorkflowService.getProjectWorkflows(projectId)
            .stream()
            .collect(Collectors.toMap(ProjectWorkflow::getWorkflowId, ProjectWorkflow::getUuidAsString, (a, b) -> a));

        Set<ConnectionSlot> storedConnectionSlots = new HashSet<>();

        for (ProjectDeploymentWorkflow storedProjectDeploymentWorkflow : storedProjectDeploymentWorkflows) {
            String workflowUuid = workflowUuids.get(storedProjectDeploymentWorkflow.getWorkflowId());

            List<ProjectDeploymentWorkflowConnection> storedConnections =
                storedProjectDeploymentWorkflow.getConnections();

            for (ProjectDeploymentWorkflowConnection storedConnection : storedConnections) {
                storedConnectionSlots.add(ConnectionSlot.of(workflowUuid, storedConnection));
            }
        }

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
            String workflowUuid = workflowUuids.get(projectDeploymentWorkflow.getWorkflowId());

            List<ProjectDeploymentWorkflowConnection> projectDeploymentWorkflowConnections =
                projectDeploymentWorkflow.getConnections();

            for (ProjectDeploymentWorkflowConnection projectDeploymentWorkflowConnection : projectDeploymentWorkflowConnections) {

                Long connectionId = projectDeploymentWorkflowConnection.getConnectionId();

                boolean storedConnectionSlot = workflowUuid != null && storedConnectionSlots.contains(
                    ConnectionSlot.of(workflowUuid, projectDeploymentWorkflowConnection));

                if (connectionId == null || storedConnectionSlot) {
                    continue;
                }

                checkConnectionAccess(projectDeploymentWorkflow.getWorkflowId(), connectionId, environmentId);
            }
        }
    }

    private void checkConnectionAccess(String workflowId, long connectionId, long environmentId) {
        if (!hasConnectionAccess(workflowId, connectionId, environmentId)) {
            throw new AccessDeniedException(
                "Connection %d cannot be used by workflow %s in environment %d".formatted(
                    connectionId, workflowId, environmentId));
        }
    }

    private boolean hasConnectionAccess(String workflowId, long connectionId, long environmentId) {
        ConnectionAccess connectionAccess = workflowConnectionAccessResolvers.orderedStream()
            .map(resolver -> resolver.resolveConnectionAccess(workflowId, connectionId, environmentId))
            .filter(curConnectionAccess -> curConnectionAccess != ConnectionAccess.ABSTAIN)
            .findFirst()
            .orElse(ConnectionAccess.DENIED);

        return connectionAccess == ConnectionAccess.GRANTED;
    }

    private static void validateWorkflowIds(
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows, List<String> projectWorkflowIds, long projectId) {

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
            String workflowId = projectDeploymentWorkflow.getWorkflowId();

            if (!projectWorkflowIds.contains(workflowId)) {
                throw new IllegalArgumentException(
                    "Workflow %s does not belong to project %d".formatted(workflowId, projectId));
            }
        }
    }

    private void checkConnectionChoicesMatchSlots(
        List<DeploymentConnectionChoiceDTO> connectionChoices,
        List<DeployProjectResultDTO.DeployedWorkflow> deployedWorkflows) {

        Set<List<String>> chosenSlots = new HashSet<>();

        for (DeploymentConnectionChoiceDTO connectionChoice : connectionChoices) {
            boolean firstChoiceForSlot = chosenSlots.add(
                Arrays.asList(
                    connectionChoice.workflowUuid(), connectionChoice.workflowNodeName(), connectionChoice.key()));

            if (!firstChoiceForSlot) {
                throw new ConfigurationException(
                    "Workflow %s has several connection choices for slot %s/%s; pass one".formatted(
                        connectionChoice.workflowUuid(), connectionChoice.workflowNodeName(), connectionChoice.key()),
                    ProjectDeploymentErrorType.INVALID_CONNECTION_CHOICE);
            }

            boolean matched = deployedWorkflows.stream()
                .filter(deployedWorkflow -> Objects.equals(
                    deployedWorkflow.workflowUuid(), connectionChoice.workflowUuid()))
                .flatMap(deployedWorkflow -> deployedWorkflow.connections()
                    .stream())
                .anyMatch(deployedConnection -> Objects.equals(
                    deployedConnection.workflowNodeName(), connectionChoice.workflowNodeName()) &&
                    Objects.equals(deployedConnection.key(), connectionChoice.key()));

            if (!matched) {
                throw new ConfigurationException(
                    "Workflow %s has no connection slot %s/%s".formatted(
                        connectionChoice.workflowUuid(), connectionChoice.workflowNodeName(), connectionChoice.key()),
                    ProjectDeploymentErrorType.INVALID_CONNECTION_CHOICE);
            }
        }
    }

    private static void checkWorkflowUuids(
        long projectId, int projectVersion, List<ProjectWorkflow> projectWorkflows, List<String> enabledWorkflowUuids,
        List<DeploymentConnectionChoiceDTO> connectionChoices, Map<String, Map<String, ?>> inputs) {

        Set<String> workflowUuids = projectWorkflows.stream()
            .map(ProjectWorkflow::getUuidAsString)
            .collect(Collectors.toCollection(TreeSet::new));

        List<String> unknownWorkflowUuids = Stream.of(
            enabledWorkflowUuids.stream(),
            connectionChoices.stream()
                .map(DeploymentConnectionChoiceDTO::workflowUuid),
            inputs.keySet()
                .stream())
            .flatMap(Function.identity())
            .filter(workflowUuid -> workflowUuid == null || !workflowUuids.contains(workflowUuid))
            .distinct()
            .toList();

        if (!unknownWorkflowUuids.isEmpty()) {
            throw new ConfigurationException(
                "Workflows %s are not in version %d of project %d; its workflow uuids are %s".formatted(
                    unknownWorkflowUuids, projectVersion, projectId, workflowUuids),
                ProjectDeploymentErrorType.INVALID_DEPLOYMENT);
        }
    }

    private static @Nullable ConnectionDTO chooseConnection(
        String workflowUuid, ComponentConnection componentConnection, List<ConnectionDTO> candidates,
        List<DeploymentConnectionChoiceDTO> connectionChoices,
        @Nullable ProjectDeploymentWorkflow currentProjectDeploymentWorkflow) {

        Optional<DeploymentConnectionChoiceDTO> connectionChoice = connectionChoices.stream()
            .filter(choice -> Objects.equals(choice.workflowUuid(), workflowUuid) &&
                Objects.equals(choice.workflowNodeName(), componentConnection.workflowNodeName()) &&
                Objects.equals(choice.key(), componentConnection.key()))
            .findFirst();

        if (connectionChoice.isPresent()) {
            DeploymentConnectionChoiceDTO deploymentConnectionChoiceDTO = connectionChoice.get();

            long connectionId = deploymentConnectionChoiceDTO.connectionId();

            return findCandidate(candidates, connectionId)
                .orElseThrow(() -> new ConfigurationException(
                    "Connection %d cannot be used for slot %s/%s of workflow %s; usable candidates: %s".formatted(
                        connectionId, componentConnection.workflowNodeName(), componentConnection.key(), workflowUuid,
                        describeCandidates(candidates)),
                    ProjectDeploymentErrorType.INVALID_CONNECTION_CHOICE));
        }

        if (currentProjectDeploymentWorkflow != null) {
            Optional<ConnectionDTO> currentConnection = currentProjectDeploymentWorkflow.getConnections()
                .stream()
                .filter(workflowConnection -> Objects.equals(
                    workflowConnection.getWorkflowNodeName(), componentConnection.workflowNodeName()) &&
                    Objects.equals(workflowConnection.getWorkflowConnectionKey(), componentConnection.key()))
                .map(ProjectDeploymentWorkflowConnection::getConnectionId)
                .filter(Objects::nonNull)
                .flatMap(connectionId -> findCandidate(candidates, connectionId).stream())
                .findFirst();

            if (currentConnection.isPresent()) {
                return currentConnection.get();
            }
        }

        return candidates.size() == 1 ? candidates.getFirst() : null;
    }

    private long createDevelopmentProjectDeployment(
        Project project, int projectVersion, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows) {

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setName(project.getName());
        projectDeployment.setProjectId(project.getId());
        projectDeployment.setProjectVersion(projectVersion);

        long projectId = Objects.requireNonNull(project.getId(), "id");
        List<ProjectDeploymentChangeListener> projectDeploymentChangeListeners = getProjectDeploymentChangeListeners(
            null);

        notifyBeforeProjectDeploymentChange(
            projectDeploymentChangeListeners,
            new ProjectDeploymentChange(projectId, null, Environment.DEVELOPMENT, null, projectVersion));

        projectDeployment = projectDeploymentService.create(projectDeployment);

        long projectDeploymentId = Objects.requireNonNull(projectDeployment.getId(), "id");

        notifyProjectDeploymentChanged(
            projectDeploymentChangeListeners,
            new ProjectDeploymentChange(
                projectId, projectDeploymentId, Environment.DEVELOPMENT, null, projectVersion));

        checkProjectDeploymentWorkflows(projectDeployment, -1, projectDeploymentWorkflows, List.of());

        return projectDeploymentId;
    }

    private static String describeCandidates(List<ConnectionDTO> candidates) {
        if (candidates.isEmpty()) {
            return "none";
        }

        return candidates.stream()
            .map(candidate -> "%d (%s)".formatted(candidate.id(), candidate.name()))
            .collect(Collectors.joining(", "));
    }

    private @Nullable ProjectDeployment fetchDevelopmentProjectDeployment(
        long projectId, @Nullable Long projectDeploymentId) {

        if (projectDeploymentId == null) {
            List<Long> projectDeploymentIds = projectDeploymentService
                .getProjectDeployments(false, Environment.DEVELOPMENT, projectId, null, null)
                .stream()
                .map(ProjectDeployment::getId)
                .toList();

            Set<Long> ownedProjectDeploymentIds = getFeatureOwnedProjectDeploymentIds(projectDeploymentIds);

            List<Long> developmentProjectDeploymentIds = projectDeploymentIds.stream()
                .filter(
                    candidateProjectDeploymentId -> !ownedProjectDeploymentIds.contains(candidateProjectDeploymentId))
                .toList();

            if (!developmentProjectDeploymentIds.isEmpty()) {
                throw new ConfigurationException(
                    "Project %d already has a DEVELOPMENT deployment %s; pass its projectDeploymentId".formatted(
                        projectId, developmentProjectDeploymentIds),
                    ProjectDeploymentErrorType.INVALID_DEPLOYMENT);
            }

            return null;
        }

        return projectDeploymentService.fetchProjectDeployment(projectDeploymentId)
            .filter(projectDeployment -> Objects.equals(projectDeployment.getProjectId(), projectId))
            .filter(projectDeployment -> projectDeployment.getEnvironment() == Environment.DEVELOPMENT)
            .filter(projectDeployment -> getFeatureOwnedProjectDeploymentIds(List.of(projectDeploymentId)).isEmpty())
            .orElseThrow(() -> new ConfigurationException(
                "Project deployment %d is not a DEVELOPMENT deployment of project %d".formatted(
                    projectDeploymentId, projectId),
                ProjectDeploymentErrorType.INVALID_DEPLOYMENT));
    }

    private Set<Long> getFeatureOwnedProjectDeploymentIds(List<Long> projectDeploymentIds) {
        if (projectDeploymentIds.isEmpty()) {
            return Set.of();
        }

        Set<Long> ownedProjectDeploymentIds = new HashSet<>();

        for (ProjectDeploymentOwner projectDeploymentOwner : ProjectDeploymentOwner.values()) {
            ownedProjectDeploymentIds.addAll(
                projectOwnershipService.getOwnedProjectDeploymentIds(projectDeploymentIds, projectDeploymentOwner));
        }

        return ownedProjectDeploymentIds;
    }

    private List<ProjectDeploymentChangeListener> getProjectDeploymentChangeListeners(
        @Nullable Long projectDeploymentId) {

        Map<String, ProjectDeploymentChangeListener> projectDeploymentChangeListeners =
            applicationContext.getBeansOfType(ProjectDeploymentChangeListener.class);

        if (projectDeploymentChangeListeners.isEmpty()) {
            return List.of();
        }

        if (projectDeploymentId != null) {
            Set<Long> ownedProjectDeploymentIds = getFeatureOwnedProjectDeploymentIds(List.of(projectDeploymentId));

            if (!ownedProjectDeploymentIds.isEmpty()) {
                return List.of();
            }
        }

        return List.copyOf(projectDeploymentChangeListeners.values());
    }

    private static Optional<ConnectionDTO> findCandidate(List<ConnectionDTO> candidates, long connectionId) {
        return candidates.stream()
            .filter(candidate -> Objects.equals(candidate.id(), connectionId))
            .findFirst();
    }

    private List<ConnectionDTO> getCandidateConnections(long workspaceId, ComponentConnection componentConnection) {
        ConnectionDefinition connectionDefinition = connectionDefinitionService.getConnectionDefinition(
            componentConnection.componentName(), componentConnection.componentVersion());

        return workspaceConnectionFacade
            .getConnections(
                workspaceId, componentConnection.componentName(), connectionDefinition.getVersion(),
                (long) Environment.DEVELOPMENT.ordinal(), null)
            .stream()
            .filter(this::isUsableCandidate)
            .toList();
    }

    private int getDeployableProjectVersion(Project project) {
        long projectId = Objects.requireNonNull(project.getId(), "id");
        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        if (lastPublishedProjectVersion == null) {
            throw new ConfigurationException(
                "Project %d has never been published; call publishProject first".formatted(projectId),
                ProjectDeploymentErrorType.UNPUBLISHED_CHANGES);
        }

        int publishedProjectVersion = lastPublishedProjectVersion.getVersion();

        Map<String, String> draftWorkflowIds = getWorkflowIdsByUuid(projectId, project.getLastProjectVersion());
        Map<String, String> publishedWorkflowIds = getWorkflowIdsByUuid(projectId, publishedProjectVersion);

        boolean unpublishedChanges = !Objects.equals(draftWorkflowIds.keySet(), publishedWorkflowIds.keySet()) ||
            draftWorkflowIds.entrySet()
                .stream()
                .anyMatch(entry -> !hasSameDefinition(entry.getValue(), publishedWorkflowIds.get(entry.getKey())));

        if (unpublishedChanges ||
            ProjectContentChanges.hasUnpublishedChanges(
                applicationContext, projectId, project.getLastProjectVersion(), publishedProjectVersion)) {

            throw new ConfigurationException(
                "Project %d has unpublished changes; call publishProject first".formatted(projectId),
                ProjectDeploymentErrorType.UNPUBLISHED_CHANGES);
        }

        return publishedProjectVersion;
    }

    private static List<MissingInput> getMissingInputs(
        String workflowUuid, Workflow workflow, Map<String, ?> workflowInputs) {

        List<MissingInput> missingInputs = new ArrayList<>();

        for (Workflow.Input input : workflow.getInputs()) {
            Object value = workflowInputs.get(input.name());

            if (input.required() && (value == null || (value instanceof String string && string.isBlank()))) {
                missingInputs.add(new MissingInput(workflowUuid, input.name()));
            }
        }

        return missingInputs;
    }

    private Map<String, ProjectDeploymentWorkflow> getProjectDeploymentWorkflowsByUuid(
        ProjectDeployment projectDeployment) {

        long projectDeploymentId = Objects.requireNonNull(projectDeployment.getId(), "id");

        Map<String, ProjectDeploymentWorkflow> projectDeploymentWorkflows = new HashMap<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            projectDeploymentWorkflows.put(
                projectWorkflowService.getProjectWorkflowUuid(
                    projectDeploymentId, projectDeploymentWorkflow.getWorkflowId()),
                projectDeploymentWorkflow);
        }

        return projectDeploymentWorkflows;
    }

    private List<WorkflowTriggerRegistration> getEnabledWorkflowTriggerRegistrations(long projectDeploymentId) {
        return projectDeploymentWorkflowService.getProjectDeploymentWorkflows(projectDeploymentId)
            .stream()
            .filter(ProjectDeploymentWorkflow::isEnabled)
            .flatMap(projectDeploymentWorkflow -> getWorkflowTriggerRegistrations(projectDeploymentWorkflow).stream())
            .toList();
    }

    private List<RemovedWorkflow> getRemovedWorkflows(
        ProjectDeployment projectDeployment, List<ProjectWorkflow> projectWorkflows) {

        Set<String> workflowUuids = projectWorkflows.stream()
            .map(ProjectWorkflow::getUuidAsString)
            .collect(Collectors.toSet());

        return projectWorkflowService
            .getProjectWorkflows(projectDeployment.getProjectId(), projectDeployment.getProjectVersion())
            .stream()
            .filter(projectWorkflow -> !workflowUuids.contains(projectWorkflow.getUuidAsString()))
            .map(projectWorkflow -> new RemovedWorkflow(
                projectWorkflow.getUuidAsString(),
                getWorkflowName(workflowService.getWorkflow(projectWorkflow.getWorkflowId()))))
            .toList();
    }

    private List<WorkflowTriggerRegistration> getWorkflowTriggerRegistrations(
        ProjectDeploymentWorkflow projectDeploymentWorkflow) {

        Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

        return getWorkflowTriggerRegistrations(
            projectDeploymentWorkflow, workflow, WorkflowTrigger.ofEnabled(workflow));
    }

    private List<WorkflowTriggerRegistration> getWorkflowTriggerRegistrations(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, Workflow workflow,
        List<WorkflowTrigger> workflowTriggers) {

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflow.getId());
        long projectDeploymentId = projectDeploymentWorkflow.getProjectDeploymentId();

        List<WorkflowTriggerRegistration> workflowTriggerRegistrations = new ArrayList<>();

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            workflowTriggerRegistrations.add(
                new WorkflowTriggerRegistration(
                    projectDeploymentId, workflow.getId(),
                    WorkflowExecutionId.of(
                        PlatformType.AUTOMATION, projectDeploymentId, projectWorkflow.getUuidAsString(),
                        workflowTrigger.getName()),
                    workflowTrigger, WorkflowNodeType.ofType(workflowTrigger.getType()),
                    workflowTrigger.evaluateParameters(projectDeploymentWorkflow.getInputs(), evaluator),
                    getConnectionId(projectDeploymentWorkflow, workflowTrigger)));
        }

        return workflowTriggerRegistrations;
    }

    private Map<String, String> getWorkflowIdsByUuid(long projectId, int projectVersion) {
        return projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
            .stream()
            .collect(Collectors.toMap(ProjectWorkflow::getUuidAsString, ProjectWorkflow::getWorkflowId));
    }

    private static String getWorkflowName(Workflow workflow) {
        String label = workflow.getLabel();

        return label == null ? workflow.getId() : label;
    }

    private boolean hasSameDefinition(String workflowId, String otherWorkflowId) {
        Workflow workflow = workflowService.getWorkflow(workflowId);
        Workflow otherWorkflow = workflowService.getWorkflow(otherWorkflowId);

        return Objects.equals(workflow.getDefinition(), otherWorkflow.getDefinition());
    }

    private boolean isUsableCandidate(ConnectionDTO connection) {
        Long connectionId = connection.id();

        return connectionId != null && connectionId >= 0 && connection.credentialStatus() == CredentialStatus.VALID &&
            permissionService.hasResourceScope(connectionId, CONNECTION_RESOURCE_TYPE, CONNECTION_VIEW);
    }

    private static void notifyBeforeProjectDeploymentChange(
        List<ProjectDeploymentChangeListener> projectDeploymentChangeListeners,
        ProjectDeploymentChange projectDeploymentChange) {

        for (ProjectDeploymentChangeListener projectDeploymentChangeListener : projectDeploymentChangeListeners) {
            projectDeploymentChangeListener.onBeforeProjectDeploymentChange(projectDeploymentChange);
        }
    }

    private static void notifyProjectDeploymentChanged(
        List<ProjectDeploymentChangeListener> projectDeploymentChangeListeners,
        ProjectDeploymentChange projectDeploymentChange) {

        for (ProjectDeploymentChangeListener projectDeploymentChangeListener : projectDeploymentChangeListeners) {
            projectDeploymentChangeListener.onProjectDeploymentChanged(projectDeploymentChange);
        }
    }

    private long redeployDevelopmentProjectDeployment(
        ProjectDeployment projectDeployment, int projectVersion,
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows) {

        long projectDeploymentId = Objects.requireNonNull(projectDeployment.getId(), "id");
        int oldProjectVersion = projectDeployment.getProjectVersion();
        List<WorkflowTriggerRegistration> enabledWorkflowTriggerRegistrations = projectDeployment.isEnabled()
            ? getEnabledWorkflowTriggerRegistrations(projectDeploymentId) : List.of();
        List<ProjectDeploymentChangeListener> projectDeploymentChangeListeners = getProjectDeploymentChangeListeners(
            projectDeploymentId);
        ProjectDeploymentChange projectDeploymentChange = new ProjectDeploymentChange(
            projectDeployment.getProjectId(), projectDeploymentId, projectDeployment.getEnvironment(),
            oldProjectVersion, projectVersion);

        notifyBeforeProjectDeploymentChange(projectDeploymentChangeListeners, projectDeploymentChange);

        ProjectDeployment disabledProjectDeployment = projectDeploymentService.getProjectDeployment(
            projectDeploymentId);

        disabledProjectDeployment.setEnabled(false);
        disabledProjectDeployment.setProjectVersion(projectVersion);

        disabledProjectDeployment = projectDeploymentService.update(disabledProjectDeployment);

        notifyProjectDeploymentChanged(projectDeploymentChangeListeners, projectDeploymentChange);

        checkProjectDeploymentWorkflows(
            disabledProjectDeployment, oldProjectVersion, projectDeploymentWorkflows,
            projectWorkflowService.getProjectWorkflows(disabledProjectDeployment.getProjectId()));

        runAfterCommit(() -> disableWorkflowTriggersQuietly(enabledWorkflowTriggerRegistrations));

        return projectDeploymentId;
    }

    private static void runAfterCommit(Runnable runnable) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            runnable.run();

            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                runnable.run();
            }
        });
    }

    private static Map<String, ?> resolveInputs(
        String workflowUuid, Map<String, Map<String, ?>> inputs,
        @Nullable ProjectDeploymentWorkflow currentProjectDeploymentWorkflow) {

        Map<String, ?> workflowInputs = inputs.get(workflowUuid);

        if (workflowInputs != null) {
            return workflowInputs;
        }

        if (currentProjectDeploymentWorkflow != null) {
            return currentProjectDeploymentWorkflow.getInputs();
        }

        return Map.of();
    }

    private static ProjectDeploymentWorkflow toProjectDeploymentWorkflow(
        String workflowId, boolean enabled, Map<String, ?> workflowInputs,
        List<ProjectDeploymentWorkflowConnection> workflowConnections) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(workflowConnections);
        projectDeploymentWorkflow.setEnabled(enabled);
        projectDeploymentWorkflow.setInputs(workflowInputs);
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return projectDeploymentWorkflow;
    }

    private static UnresolvedConnection toUnresolvedConnection(
        String workflowUuid, Workflow workflow, ComponentConnection componentConnection,
        List<ConnectionDTO> candidates) {

        return new UnresolvedConnection(
            workflowUuid, getWorkflowName(workflow), componentConnection.workflowNodeName(),
            componentConnection.key(), componentConnection.componentName(), componentConnection.required(),
            candidates.stream()
                .map(candidate -> new Candidate(Objects.requireNonNull(candidate.id(), "id"), candidate.name()))
                .toList());
    }

    private List<Tag> checkTags(List<Tag> tags) {
        return CollectionUtils.isEmpty(tags) ? Collections.emptyList() : tagService.save(tags);
    }

    private static boolean containsTag(ProjectDeployment projectDeployment, Tag tag) {
        List<Long> tagIds = projectDeployment.getTagIds();

        return tagIds.contains(tag.getId());
    }

    private ProjectDeploymentWorkflow createEmptyProjectDeploymentWorkflow(
        long projectDeploymentId, String workflowId) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return projectDeploymentWorkflowService.create(projectDeploymentWorkflow);
    }

    private void disableWorkflowTriggers(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        disableWorkflowTriggers(getWorkflowTriggerRegistrations(projectDeploymentWorkflow));
    }

    private void disableWorkflowTriggers(List<WorkflowTriggerRegistration> workflowTriggerRegistrations) {
        for (WorkflowTriggerRegistration workflowTriggerRegistration : workflowTriggerRegistrations) {
            disableWorkflowTrigger(workflowTriggerRegistration);
        }
    }

    private void disableWorkflowTrigger(WorkflowTriggerRegistration workflowTriggerRegistration) {
        triggerLifecycleFacade.executeTriggerDisable(
            workflowTriggerRegistration.workflowId(), workflowTriggerRegistration.workflowExecutionId(),
            workflowTriggerRegistration.workflowNodeType(), workflowTriggerRegistration.triggerParameters(),
            workflowTriggerRegistration.connectionId());

        publishDiscordBotsChangedEvent(workflowTriggerRegistration.workflowTrigger());
    }

    private void disableWorkflowTriggersQuietly(List<WorkflowTriggerRegistration> workflowTriggerRegistrations) {
        for (WorkflowTriggerRegistration workflowTriggerRegistration : workflowTriggerRegistrations) {
            try {
                disableWorkflowTrigger(workflowTriggerRegistration);
            } catch (RuntimeException exception) {
                log.warn(
                    "Failed to disarm trigger {} of workflow {} after redeploying project deployment {}",
                    workflowTriggerRegistration.workflowExecutionId(), workflowTriggerRegistration.workflowId(),
                    workflowTriggerRegistration.projectDeploymentId(), exception);
            }
        }
    }

    private void doEnableProjectDeploymentWorkflow(
        long projectDeploymentId, String workflowId, boolean enable, boolean disableOnFailure) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                projectDeploymentId, workflowId);

        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

        if (enable) {
            Workflow workflow = workflowService.getWorkflow(workflowId);

            checkRequiredConnections(workflow, projectDeploymentWorkflow);
        }

        if (projectDeployment.isEnabled()) {
            if (enable) {
                enableWorkflowTriggers(projectDeploymentWorkflow, disableOnFailure);
            } else {
                disableWorkflowTriggers(projectDeploymentWorkflow);
                // Also stop any currently running jobs for this workflow under this project deployment
                stopRunningJobs(projectDeploymentWorkflow);
            }
        }
    }

    private void restoreWorkflowTriggers(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, RuntimeException runtimeException) {

        try {
            enableWorkflowTriggers(projectDeploymentWorkflow, false);
        } catch (RuntimeException restoreRuntimeException) {
            runtimeException.addSuppressed(restoreRuntimeException);

            log.error(
                "Unable to restore the triggers of workflow id={} in project deployment id={}",
                projectDeploymentWorkflow.getWorkflowId(), projectDeploymentWorkflow.getProjectDeploymentId(),
                restoreRuntimeException);
        }
    }

    private boolean canKeepRunningJobs(String oldWorkflowId, String workflowId) {
        if (Objects.equals(oldWorkflowId, workflowId)) {
            return true;
        }

        ProjectWorkflow oldProjectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(oldWorkflowId);
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        if (projectWorkflow.getProjectVersion() < oldProjectWorkflow.getProjectVersion()) {
            return false;
        }

        Set<WorkflowNodeConnection> workflowNodeConnections = getWorkflowNodeConnections(workflowId);

        return workflowNodeConnections.containsAll(getWorkflowNodeConnections(oldWorkflowId));
    }

    private List<ComponentConnection> getActiveComponentConnections(Workflow workflow) {
        List<String> disabledTaskNames = WorkflowTaskUtils.getDisabledTaskNames(workflow.getTasks());
        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);
        List<WorkflowTask> workflowTasks = workflow.getTasks(true);

        return CollectionUtils.concat(
            workflowTriggers.stream()
                .flatMap(workflowTrigger -> CollectionUtils.stream(
                    componentConnectionFacade.getComponentConnections(workflowTrigger)))
                .toList(),
            workflowTasks.stream()
                .filter(workflowTask -> !disabledTaskNames.contains(workflowTask.getName()))
                .flatMap(workflowTask -> CollectionUtils.stream(
                    componentConnectionFacade.getComponentConnections(workflowTask)))
                .toList());
    }

    private CalledWorkflows getCalledWorkflows(Workflow workflow, Map<String, String> workflowUuidIds) {
        Set<String> calledWorkflowIds = new LinkedHashSet<>();
        Set<String> otherWorkflowUuids = new LinkedHashSet<>();
        Deque<Workflow> callingWorkflows = new ArrayDeque<>(List.of(workflow));

        while (!callingWorkflows.isEmpty()) {
            Workflow callingWorkflow = callingWorkflows.pop();

            List<String> disabledTaskNames = WorkflowTaskUtils.getDisabledTaskNames(callingWorkflow.getTasks());
            Set<String> agentUuids = new LinkedHashSet<>();
            Set<String> workflowUuids = new LinkedHashSet<>();

            for (WorkflowTask workflowTask : callingWorkflow.getTasks(true)) {
                if (!disabledTaskNames.contains(workflowTask.getName())) {
                    collectValues(workflowTask.getParameters(), WORKFLOW_UUID, workflowUuids);
                    collectValues(workflowTask.getExtensions(), WORKFLOW_UUID, workflowUuids);
                    collectValues(workflowTask.getParameters(), AGENT_UUID, agentUuids);
                    collectValues(workflowTask.getExtensions(), AGENT_UUID, agentUuids);
                }
            }

            for (String agentUuid : agentUuids) {
                Optional<String> agentWorkflowUuid = fetchAgentWorkflowUuid(agentUuid, callingWorkflow.getId());

                agentWorkflowUuid.ifPresent(workflowUuids::add);
            }

            for (String workflowUuid : workflowUuids) {
                String calledWorkflowId = workflowUuidIds.get(workflowUuid);

                if (calledWorkflowId == null) {
                    otherWorkflowUuids.add(workflowUuid);
                } else if (!Objects.equals(calledWorkflowId, workflow.getId()) &&
                    calledWorkflowIds.add(calledWorkflowId)) {

                    callingWorkflows.push(workflowService.getWorkflow(calledWorkflowId));
                }
            }
        }

        return new CalledWorkflows(calledWorkflowIds, otherWorkflowUuids);
    }

    private Optional<String> fetchAgentWorkflowUuid(String agentUuid, @Nullable String callingWorkflowId) {
        SubflowAiAgentDataSource subflowAiAgentDataSource = subflowAiAgentDataSources.getIfAvailable();

        if (subflowAiAgentDataSource == null) {
            return Optional.empty();
        }

        try {
            ResolvedAiAgent resolvedAiAgent = subflowAiAgentDataSource.resolveAgent(
                agentUuid, callingWorkflowId, true);

            return Optional.of(resolvedAiAgent.workflowUuid());
        } catch (IllegalArgumentException exception) {
            log.warn(
                "Unable to check the agent uuid={} that workflow id={} calls: {}", agentUuid, callingWorkflowId,
                exception.getMessage());

            return Optional.empty();
        }
    }

    private List<String> getMissing(
        PreparedWorkflow preparedWorkflow, List<ProjectWorkflow> projectWorkflows,
        List<PreparedWorkflow> preparedWorkflows, List<ProjectDeploymentWorkflowDTO> keptWorkflows,
        Environment environment) {

        Map<String, String> workflowUuidIds = projectWorkflows.stream()
            .collect(Collectors.toMap(ProjectWorkflow::getUuidAsString, ProjectWorkflow::getWorkflowId));

        Map<String, PreparedWorkflow> preparedWorkflowsById = preparedWorkflows.stream()
            .collect(Collectors.toMap(PreparedWorkflow::workflowId, Function.identity()));

        Map<String, ProjectDeploymentWorkflowDTO> keptWorkflowsById = keptWorkflows.stream()
            .collect(Collectors.toMap(ProjectDeploymentWorkflowDTO::workflowId, Function.identity()));

        Workflow workflow = workflowService.getWorkflow(preparedWorkflow.workflowId());

        List<String> missing = new ArrayList<>(preparedWorkflow.missing());

        CalledWorkflows calledWorkflows = getCalledWorkflows(workflow, workflowUuidIds);

        for (String calledWorkflowId : calledWorkflows.workflowIds()) {
            Workflow calledWorkflow = workflowService.getWorkflow(calledWorkflowId);

            PreparedWorkflow calledPreparedWorkflow = preparedWorkflowsById.get(calledWorkflowId);
            ProjectDeploymentWorkflowDTO calledKeptWorkflow = keptWorkflowsById.get(calledWorkflowId);
            String label = getWorkflowLabel(calledWorkflow);

            if (calledPreparedWorkflow != null) {
                for (String calledMissing : calledPreparedWorkflow.missing()) {
                    missing.add("%s in the called workflow %s".formatted(calledMissing, label));
                }
            } else if (calledKeptWorkflow != null) {
                missing.addAll(
                    getMissingInCalledWorkflow(calledWorkflow, calledKeptWorkflow.toProjectDeploymentWorkflow()));
            } else {
                missing.add("the called workflow %s (not in the deployment)".formatted(label));
            }
        }

        ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

        missing.addAll(
            getMissingInOtherProjects(
                calledWorkflows.otherWorkflowUuids(), projectWorkflow.getProjectId(), environment));

        return missing;
    }

    private List<String> getMissingInCalledWorkflow(
        Workflow calledWorkflow, ProjectDeploymentWorkflow calledProjectDeploymentWorkflow) {

        return getMissingComponentConnections(calledWorkflow, calledProjectDeploymentWorkflow)
            .stream()
            .map(componentConnection -> "%s (none set in the deployment) in the called workflow %s".formatted(
                getConnectionLabel(componentConnection), getWorkflowLabel(calledWorkflow)))
            .toList();
    }

    private List<String> getMissingInOtherProjects(
        Set<String> workflowUuids, long callingProjectId, Environment environment) {

        List<String> missing = new ArrayList<>();

        Project callingProject = projectService.getProject(callingProjectId);

        for (String workflowUuid : workflowUuids) {
            List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getWorkflowUuidProjectWorkflows(
                workflowUuid);

            if (projectWorkflows.isEmpty()) {
                continue;
            }

            ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

            Project project = projectService.getProject(projectWorkflow.getProjectId());

            if (Objects.equals(project.getId(), callingProjectId) ||
                !Objects.equals(project.getWorkspaceId(), callingProject.getWorkspaceId())) {

                continue;
            }

            missing.addAll(getMissingInOtherProject(projectWorkflows, project, environment));
        }

        return missing;
    }

    private List<String> getMissingInOtherProject(
        List<ProjectWorkflow> projectWorkflows, Project project, Environment environment) {

        Optional<ProjectDeploymentWorkflow> projectDeploymentWorkflowOptional = fetchCallableProjectDeploymentWorkflow(
            projectWorkflows, project, environment);

        if (projectDeploymentWorkflowOptional.isEmpty()) {
            ProjectWorkflow lastProjectWorkflow = Collections.max(
                projectWorkflows, Comparator.comparingInt(ProjectWorkflow::getProjectVersion));

            Workflow lastWorkflow = workflowService.getWorkflow(lastProjectWorkflow.getWorkflowId());

            return List.of(
                "the called workflow %s (project %s has no enabled %s deployment of it)".formatted(
                    getWorkflowLabel(lastWorkflow), project.getName(), environment));
        }

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowOptional.get();

        Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

        return getMissingInCalledWorkflow(workflow, projectDeploymentWorkflow);
    }

    private Optional<ProjectDeploymentWorkflow> fetchCallableProjectDeploymentWorkflow(
        List<ProjectWorkflow> projectWorkflows, Project project, Environment environment) {

        Set<Integer> publishedVersions = project.getProjectVersions()
            .stream()
            .filter(projectVersion -> projectVersion.getStatus() == Status.PUBLISHED)
            .map(ProjectVersion::getVersion)
            .collect(Collectors.toSet());

        Optional<String> publishedWorkflowIdOptional = projectWorkflows.stream()
            .filter(projectWorkflow -> publishedVersions.contains(projectWorkflow.getProjectVersion()))
            .max(Comparator.comparingInt(ProjectWorkflow::getProjectVersion))
            .map(ProjectWorkflow::getWorkflowId);

        if (publishedWorkflowIdOptional.isEmpty()) {
            return Optional.empty();
        }

        String publishedWorkflowId = publishedWorkflowIdOptional.get();

        return projectDeploymentService.getAllProjectDeployments(project.getId())
            .stream()
            .filter(ProjectDeployment::isEnabled)
            .filter(projectDeployment -> projectDeployment.getEnvironment() == environment)
            .flatMap(projectDeployment -> projectDeploymentWorkflowService
                .fetchProjectDeploymentWorkflow(projectDeployment.getId(), publishedWorkflowId)
                .stream())
            .findFirst();
    }

    private static String getWorkflowLabel(Workflow workflow) {
        return StringUtils.defaultIfBlank(workflow.getLabel(), workflow.getId());
    }

    private List<ComponentConnection> getMissingComponentConnections(
        Workflow workflow, ProjectDeploymentWorkflow projectDeploymentWorkflow) {

        List<ComponentConnection> activeComponentConnections = getActiveComponentConnections(workflow);

        return activeComponentConnections.stream()
            .filter(ComponentConnection::required)
            .filter(componentConnection -> getConnectionId(
                projectDeploymentWorkflow, componentConnection.workflowNodeName(), componentConnection.key())
                    .isEmpty())
            .toList();
    }

    private List<String> getMissingConnections(
        Workflow workflow, ProjectDeploymentWorkflow projectDeploymentWorkflow) {

        return getMissingComponentConnections(workflow, projectDeploymentWorkflow)
            .stream()
            .map(componentConnection -> "%s/%s (%s)".formatted(
                componentConnection.workflowNodeName(), componentConnection.key(),
                componentConnection.componentName()))
            .toList();
    }

    private ProjectDeploymentWorkflowSettingsDTO getProjectDeploymentWorkflowSettings(
        String workflowId, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows) {

        Workflow workflow = workflowService.getWorkflow(workflowId);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflows.stream()
            .filter(curProjectDeploymentWorkflow -> Objects.equals(
                curProjectDeploymentWorkflow.getWorkflowId(), workflowId))
            .findFirst()
            .orElseGet(ProjectDeploymentWorkflow::new);

        Map<String, ?> inputs = projectDeploymentWorkflow.getInputs();
        List<ProjectDeploymentWorkflowConnection> connections = projectDeploymentWorkflow.getConnections();
        List<ComponentConnection> componentConnections = getActiveComponentConnections(workflow);
        List<Workflow.Input> workflowInputs = workflow.getInputs();

        return new ProjectDeploymentWorkflowSettingsDTO(
            workflowId, workflow.getLabel(), projectDeploymentWorkflow.isEnabled(),
            componentConnections.stream()
                .map(componentConnection -> new ConnectionSettings(
                    componentConnection.workflowNodeName(), componentConnection.key(),
                    componentConnection.componentName(), componentConnection.componentVersion(),
                    componentConnection.required(), getConnectionId(componentConnection, connections)))
                .toList(),
            workflowInputs.stream()
                .map(input -> new InputSettings(
                    input.name(), input.label(), input.type(), input.required(), isValueSet(inputs.get(input.name()))))
                .toList());
    }

    private static boolean isValueSet(@Nullable Object value) {
        return value instanceof String string ? StringUtils.isNotBlank(string) : value != null;
    }

    private static @Nullable Long getConnectionId(
        ComponentConnection componentConnection, List<ProjectDeploymentWorkflowConnection> connections) {

        return connections.stream()
            .filter(connection -> Objects.equals(
                connection.getWorkflowNodeName(), componentConnection.workflowNodeName()) &&
                Objects.equals(connection.getWorkflowConnectionKey(), componentConnection.key()))
            .map(ProjectDeploymentWorkflowConnection::getConnectionId)
            .findFirst()
            .orElse(null);
    }

    private Set<WorkflowNodeConnection> getWorkflowNodeConnections(String workflowId) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);
        List<WorkflowTask> workflowTasks = workflow.getTasks(true);

        return Stream.concat(
            workflowTriggers.stream()
                .flatMap(workflowTrigger -> CollectionUtils.stream(
                    componentConnectionFacade.getComponentConnections(workflowTrigger))),
            workflowTasks.stream()
                .flatMap(workflowTask -> CollectionUtils.stream(
                    componentConnectionFacade.getComponentConnections(workflowTask))))
            .map(WorkflowNodeConnection::of)
            .collect(Collectors.toSet());
    }

    private void enableWorkflowTriggers(
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows, boolean disableOnFailure) {

        List<ProjectDeploymentWorkflow> enabledProjectDeploymentWorkflows = new ArrayList<>();

        try {
            for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
                enableWorkflowTriggers(projectDeploymentWorkflow, disableOnFailure);

                enabledProjectDeploymentWorkflows.add(projectDeploymentWorkflow);
            }
        } catch (RuntimeException exception) {
            if (disableOnFailure) {
                for (ProjectDeploymentWorkflow projectDeploymentWorkflow : enabledProjectDeploymentWorkflows) {
                    disableAfterFailure(() -> disableWorkflowTriggers(projectDeploymentWorkflow), exception);
                }
            }

            throw exception;
        }
    }

    private void enableWorkflowTriggers(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, boolean disableOnFailure) {

        Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

        validateProjectDeploymentWorkflowInputs(projectDeploymentWorkflow.getInputs(), workflow);

        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.ofEnabled(workflow);
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflow.getId());
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(
            projectDeploymentWorkflow.getProjectDeploymentId());

        List<WorkflowTrigger> enabledWorkflowTriggers = new ArrayList<>();

        try {
            for (WorkflowTrigger workflowTrigger : workflowTriggers) {
                WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

                if (Objects.equals(workflowNodeType.name(), "manual")) {
                    continue;
                }

                WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
                    PlatformType.AUTOMATION, projectDeploymentWorkflow.getProjectDeploymentId(),
                    projectWorkflow.getUuidAsString(), workflowTrigger.getName());

                triggerLifecycleFacade.executeTriggerEnable(
                    workflow.getId(), workflowExecutionId, workflowNodeType,
                    workflowTrigger.evaluateParameters(projectDeploymentWorkflow.getInputs(), evaluator),
                    getConnectionId(projectDeploymentWorkflow, workflowTrigger),
                    getWebhookUrl(workflowExecutionId), projectDeployment.getEnvironmentId());

                enabledWorkflowTriggers.add(workflowTrigger);

                publishDiscordBotsChangedEvent(workflowTrigger);
            }
        } catch (RuntimeException exception) {
            if (disableOnFailure) {
                disableAfterFailure(
                    () -> disableWorkflowTriggers(
                        getWorkflowTriggerRegistrations(projectDeploymentWorkflow, workflow, enabledWorkflowTriggers)),
                    exception);
            }

            throw exception;
        }
    }

    private static void disableAfterFailure(Runnable disable, RuntimeException exception) {
        try {
            disable.run();
        } catch (RuntimeException disableException) {
            exception.addSuppressed(disableException);
        }
    }

    private void publishDiscordBotsChangedEvent(WorkflowTrigger workflowTrigger) {
        if (Objects.equals(workflowTrigger.getType(), DiscordBot.TRIGGER_TYPE)) {
            applicationEventPublisher.publishEvent(new DiscordBotsChangedEvent());
        }
    }

    private void stopRunningJobs(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        List<Long> principalIds = List.of(projectDeploymentWorkflow.getProjectDeploymentId());

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(
            projectDeploymentWorkflow.getWorkflowId());

        List<String> workflowIds = projectWorkflowService
            .getProjectWorkflows(projectWorkflow.getProjectId(), projectWorkflow.getUuidAsString())
            .stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        int pageNumber = 0;

        while (true) {
            Page<Long> page = principalJobService.getJobIds(
                Job.Status.STARTED, null, null, principalIds, PlatformType.AUTOMATION, workflowIds, false, pageNumber);

            List<Long> jobIds = page.getContent();

            if (jobIds.isEmpty()) {
                break;
            }

            for (Long jobId : jobIds) {
                jobFacade.stopJob(jobId);
            }

            if (page.hasNext()) {
                pageNumber++;
            } else {
                break;
            }
        }
    }

    private List<ProjectDeploymentWorkflowConnection> filterWorkflowConnections(
        String workflowId, List<ProjectDeploymentWorkflowConnection> connections) {

        Set<WorkflowNodeConnection> workflowNodeConnections = getWorkflowNodeConnections(workflowId);

        return connections.stream()
            .filter(connection -> workflowNodeConnections.stream()
                .anyMatch(workflowNodeConnection -> workflowNodeConnection.matches(connection)))
            .toList();
    }

    private List<Tag> filterTags(List<Tag> tags, ProjectDeployment projectDeployment) {
        return CollectionUtils.filter(tags, tag -> containsTag(projectDeployment, tag));
    }

    private List<String> getUnavailableComponents(Workflow workflow) {
        List<String> disabledTaskNames = WorkflowTaskUtils.getDisabledTaskNames(workflow.getTasks());
        List<String> unavailableComponents = new ArrayList<>();

        for (WorkflowTrigger workflowTrigger : WorkflowTrigger.of(workflow)) {
            addUnavailableComponents(
                workflowTrigger.getName(), workflowTrigger.getType(), workflowTrigger.getExtensions(),
                unavailableComponents);
        }

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            if (!disabledTaskNames.contains(workflowTask.getName())) {
                addUnavailableComponents(
                    workflowTask.getName(), workflowTask.getType(), workflowTask.getExtensions(),
                    unavailableComponents);
            }
        }

        return unavailableComponents;
    }

    private void addUnavailableComponents(
        String workflowNodeName, String type, Map<String, ?> extensions, List<String> unavailableComponents) {

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

        if (workflowNodeType.operation() != null) {
            Optional<ComponentDefinition> componentDefinitionOptional =
                componentDefinitionService.fetchComponentDefinition(
                    workflowNodeType.name(), workflowNodeType.version());

            if (componentDefinitionOptional.isEmpty()) {
                unavailableComponents.add(
                    "component %s of %s (not available)".formatted(workflowNodeType.name(), workflowNodeName));
            }
        }

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        for (Object value : clusterElementMap.values()) {
            List<?> clusterElements = value instanceof List<?> list ? list : List.of(value);

            for (Object item : clusterElements) {
                if (item instanceof ClusterElement clusterElement) {
                    addUnavailableComponents(
                        clusterElement.getWorkflowNodeName(), clusterElement.getType(), clusterElement.getExtensions(),
                        unavailableComponents);
                }
            }
        }
    }

    private List<ProjectWorkflow> getVersionProjectWorkflows(long projectId, int projectVersion) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(projectId, projectVersion);

        if (projectWorkflows.isEmpty() && !hasProjectVersionContent(projectId, projectVersion)) {
            throw new ConfigurationException(
                "Project %s has no workflows in version %s".formatted(projectId, projectVersion),
                ProjectDeploymentErrorType.PROJECT_VERSION_WITHOUT_WORKFLOWS);
        }

        return projectWorkflows;
    }

    private boolean hasProjectVersionContent(long projectId, int projectVersion) {
        Map<String, ProjectContentContributor> projectContentContributors = applicationContext.getBeansOfType(
            ProjectContentContributor.class);

        return projectContentContributors.values()
            .stream()
            .anyMatch(
                projectContentContributor -> projectContentContributor.hasProjectVersionContent(
                    projectId, projectVersion));
    }

    private Map<String, String> getDraftWorkflowIds(Project project) {
        return projectWorkflowService
            .getProjectWorkflows(project.getId(), project.getLastProjectVersion())
            .stream()
            .collect(Collectors.toMap(ProjectWorkflow::getUuidAsString, ProjectWorkflow::getWorkflowId));
    }

    private PreparedWorkflow prepareWorkflow(
        ProjectWorkflow projectWorkflow, Map<String, String> draftWorkflowIds, Environment environment) {

        Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

        List<ProjectDeploymentWorkflowConnection> connections = new ArrayList<>();
        List<String> missing = new ArrayList<>(getUnavailableComponents(workflow));

        collectConnections(
            workflow, draftWorkflowIds.get(projectWorkflow.getUuidAsString()), environment, connections, missing);

        for (Workflow.Input input : workflow.getInputs()) {
            if (input.required()) {
                missing.add("input " + input.name());
            }
        }

        return new PreparedWorkflow(
            workflow.getId(), projectWorkflow.getUuidAsString(), getWorkflowLabel(workflow), connections, missing);
    }

    private static ProjectDeploymentWorkflowDTO withWorkflowId(
        ProjectDeploymentWorkflowDTO projectDeploymentWorkflow, String workflowId) {

        return new ProjectDeploymentWorkflowDTO(
            projectDeploymentWorkflow.connections(), projectDeploymentWorkflow.createdBy(),
            projectDeploymentWorkflow.createdDate(), projectDeploymentWorkflow.inputs(),
            projectDeploymentWorkflow.enabled(), projectDeploymentWorkflow.id(),
            projectDeploymentWorkflow.lastExecutionDate(), projectDeploymentWorkflow.lastExecutionStartDate(),
            projectDeploymentWorkflow.lastExecutionStatus(), projectDeploymentWorkflow.lastModifiedBy(),
            projectDeploymentWorkflow.lastModifiedDate(), projectDeploymentWorkflow.projectDeploymentId(),
            projectDeploymentWorkflow.staticWebhookUrl(), projectDeploymentWorkflow.version(), workflowId,
            projectDeploymentWorkflow.workflowUuid());
    }

    private void collectConnections(
        Workflow workflow, @Nullable String draftWorkflowId, Environment environment,
        List<ProjectDeploymentWorkflowConnection> connections, List<String> missing) {

        for (ComponentConnection componentConnection : getActiveComponentConnections(workflow)) {
            Long connectionId = getDraftConnectionId(draftWorkflowId, componentConnection, environment);

            if (connectionId == null) {
                if (componentConnection.required() || isSelectedInDraft(draftWorkflowId, componentConnection)) {
                    missing.add(
                        "%s (none selected for %s)".formatted(getConnectionLabel(componentConnection), environment));
                }
            } else if (isConnectionUsable(
                workflow.getId(), connectionId, componentConnection.componentName(), environment)) {

                connections.add(
                    new ProjectDeploymentWorkflowConnection(
                        connectionId, componentConnection.key(), componentConnection.workflowNodeName()));
            } else {
                missing.add(
                    "%s (the selected one was deleted, belongs to another environment or is not available to you)"
                        .formatted(getConnectionLabel(componentConnection)));
            }
        }
    }

    private boolean isSelectedInDraft(@Nullable String draftWorkflowId, ComponentConnection componentConnection) {
        return Arrays.stream(Environment.values())
            .anyMatch(
                environment -> getDraftConnectionId(draftWorkflowId, componentConnection, environment) != null);
    }

    private static String getConnectionLabel(ComponentConnection componentConnection) {
        return "%s connection of %s".formatted(
            componentConnection.componentName(), componentConnection.workflowNodeName());
    }

    private @Nullable Long getDraftConnectionId(
        @Nullable String draftWorkflowId, ComponentConnection componentConnection, Environment environment) {

        return getDraftConnections(draftWorkflowId, environment)
            .stream()
            .filter(draftConnection -> Objects.equals(
                draftConnection.getWorkflowNodeName(), componentConnection.workflowNodeName()) &&
                Objects.equals(draftConnection.getWorkflowConnectionKey(), componentConnection.key()))
            .map(WorkflowTestConfigurationConnection::getConnectionId)
            .findFirst()
            .orElse(null);
    }

    private List<WorkflowTestConfigurationConnection> getDraftConnections(
        @Nullable String draftWorkflowId, Environment environment) {

        if (draftWorkflowId == null) {
            return List.of();
        }

        return workflowTestConfigurationService
            .fetchWorkflowTestConfiguration(draftWorkflowId, environment.ordinal())
            .map(WorkflowTestConfiguration::getConnections)
            .orElse(List.of());
    }

    private boolean isConnectionUsable(
        String workflowId, long connectionId, String componentName, Environment environment) {

        Optional<Connection> connectionOptional = connectionService.fetchConnection(connectionId);

        if (connectionOptional.isEmpty()) {
            return false;
        }

        Connection connection = connectionOptional.get();

        if (!Objects.equals(connection.getComponentName(), componentName) ||
            connection.getEnvironmentId() != environment.ordinal()) {

            return false;
        }

        if (!permissionService.hasResourceScope(connectionId, CONNECTION_RESOURCE_TYPE, CONNECTION_VIEW) ||
            !permissionService.canUseConnectionInWorkflow(connectionId, workflowId, environment)) {

            return false;
        }

        return SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN) ||
            hasConnectionAccess(workflowId, connectionId, environment.ordinal());
    }

    private Long getConnectionId(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, WorkflowTrigger workflowTrigger) {

        return componentConnectionFacade.getComponentConnections(workflowTrigger)
            .stream()
            .findFirst()
            .flatMap(workflowConnection -> getConnectionId(
                projectDeploymentWorkflow, workflowConnection.workflowNodeName(), workflowConnection.key()))
            .orElse(null);
    }

    private static Optional<Long> getConnectionId(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, String workflowNodeName, String workflowConnectionKey) {

        return projectDeploymentWorkflow.getConnections()
            .stream()
            .filter(projectDeploymentWorkflowConnection -> Objects.equals(
                projectDeploymentWorkflowConnection.getWorkflowNodeName(), workflowNodeName) &&
                Objects.equals(projectDeploymentWorkflowConnection.getWorkflowConnectionKey(), workflowConnectionKey))
            .findFirst()
            .map(ProjectDeploymentWorkflowConnection::getConnectionId);
    }

    private Optional<ProjectDeploymentWorkflow> getFirst(
        ProjectWorkflow curProjectWorkflow, List<ProjectDeploymentWorkflow> oldProjectDeploymentWorkflows,
        ProjectDeployment projectDeployment) {
        return oldProjectDeploymentWorkflows.stream()
            .filter(curProjectDeploymentWorkflow -> {
                String projectDeploymentWorkflowUuid =
                    projectWorkflowService.getProjectWorkflowUuid(
                        projectDeployment.getId(), curProjectDeploymentWorkflow.getWorkflowId());

                return Objects.equals(
                    projectDeploymentWorkflowUuid, curProjectWorkflow.getUuidAsString());
            })
            .findFirst();
    }

    private Job getProjectDeploymentLastJob(long projectDeploymentId) {
        return principalJobService.fetchLastJobId(projectDeploymentId, PlatformType.AUTOMATION)
            .map(jobService::getJob)
            .orElse(null);
    }

    private List<ProjectDeployment> filterVisibleProjectDeployments(List<ProjectDeployment> projectDeployments) {
        if (projectDeployments.isEmpty()) {
            return projectDeployments;
        }

        Set<Long> visibleProjectIds = projectVisibilityFilter.visibleProjectIds(getProjects(projectDeployments));

        return projectDeployments.stream()
            .filter(projectDeployment -> visibleProjectIds.contains(projectDeployment.getProjectId()))
            .toList();
    }

    private List<Project> getProjects(List<ProjectDeployment> projectDeployments) {
        return projectService.getProjects(
            projectDeployments
                .stream()
                .map(ProjectDeployment::getProjectId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
    }

    private String getStaticWebhookUrl(long projectDeploymentId, String workflowId) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.ofEnabled(workflow);

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            WorkflowNodeType triggerWorkflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

            if (AppEventComponentDefinition.isAppEventTrigger(triggerWorkflowNodeType)) {
                continue;
            }

            TriggerDefinition triggerDefinition;

            try {
                triggerDefinition = triggerDefinitionService.getTriggerDefinition(
                    triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                    Objects.requireNonNull(triggerWorkflowNodeType.operation()));
            } catch (Exception exception) {
                log.error(
                    "Failed to get trigger definition for workflow trigger type={}",
                    triggerWorkflowNodeType.name(),
                    exception);

                continue;
            }

            if (triggerDefinition.getType() == TriggerType.STATIC_WEBHOOK &&
                !Objects.equals(triggerDefinition.getName(), "manual")) {

                ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflow.getId());

                return getWebhookUrl(
                    WorkflowExecutionId.of(
                        PlatformType.AUTOMATION, projectDeploymentId, projectWorkflow.getUuidAsString(),
                        workflowTrigger.getName()));
            }
        }

        return null;
    }

    private List<Tag> getTags(List<ProjectDeployment> projectDeployments) {
        return tagService.getTags(
            projectDeployments.stream()
                .flatMap(projectDeployment -> CollectionUtils.stream(projectDeployment.getTagIds()))
                .filter(Objects::nonNull)
                .toList());
    }

    private String getWebhookUrl(WorkflowExecutionId workflowExecutionId) {
        return webhookUrl.replace("{id}", workflowExecutionId.toString());
    }

    private Job getWorkflowLastJob(long projectDeploymentId, List<String> workflowIds) {
        return principalJobService.fetchLastWorkflowJobId(projectDeploymentId, workflowIds, PlatformType.AUTOMATION)
            .map(jobService::getJob)
            .orElse(null);
    }

    private String getWorkflowUuid(
        String workflowId, int projectVersion, List<ProjectWorkflow> projectWorkflows) {

        return projectWorkflows.stream()
            .filter(projectWorkflow -> Objects.equals(projectWorkflow.getWorkflowId(), workflowId) &&
                projectWorkflow.getProjectVersion() == projectVersion)
            .findFirst()
            .map(ProjectWorkflow::getUuidAsString)
            .orElseThrow();
    }

    private ProjectDeploymentWorkflowDTO toProjectDeploymentWorkflowDTO(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, ProjectDeployment projectDeployment,
        List<ProjectWorkflow> projectWorkflows) {

        String workflowUuid = getWorkflowUuid(
            projectDeploymentWorkflow.getWorkflowId(), projectDeployment.getProjectVersion(),
            projectWorkflows);

        List<String> workflowUuidWorkflowIds = projectWorkflows.stream()
            .filter(projectWorkflow -> Objects.equals(
                projectWorkflow.getUuidAsString(), workflowUuid))
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        return new ProjectDeploymentWorkflowDTO(
            projectDeploymentWorkflow,
            getWorkflowLastJob(projectDeployment.getId(), workflowUuidWorkflowIds),
            getStaticWebhookUrl(
                projectDeploymentWorkflow.getProjectDeploymentId(),
                projectDeploymentWorkflow.getWorkflowId()),
            workflowUuid);
    }

    private void checkProjectDeploymentWorkflowConnectionUsage(
        List<ProjectDeploymentWorkflowConnection> projectDeploymentWorkflowConnections,
        List<ProjectDeploymentWorkflowConnection> storedProjectDeploymentWorkflowConnections, String workflowId,
        Environment environment) {

        Set<ConnectionSlot> storedConnectionSlots = storedProjectDeploymentWorkflowConnections.stream()
            .map(storedConnection -> ConnectionSlot.of(workflowId, storedConnection))
            .collect(Collectors.toSet());

        for (ProjectDeploymentWorkflowConnection projectDeploymentWorkflowConnection : projectDeploymentWorkflowConnections) {
            if (storedConnectionSlots.contains(ConnectionSlot.of(workflowId, projectDeploymentWorkflowConnection))) {
                continue;
            }

            long connectionId = projectDeploymentWorkflowConnection.getConnectionId();

            if (!permissionService.canUseConnectionInWorkflow(connectionId, workflowId, environment)) {
                throw new AccessDeniedException(
                    "Connection id=%s cannot be used by workflow id=%s".formatted(connectionId, workflowId));
            }
        }
    }

    private static Set<Long> getConnectionIds(List<ProjectDeploymentWorkflow> projectDeploymentWorkflows) {
        return projectDeploymentWorkflows.stream()
            .flatMap(projectDeploymentWorkflow -> projectDeploymentWorkflow.getConnections()
                .stream())
            .map(ProjectDeploymentWorkflowConnection::getConnectionId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    }

    private void validateConnectionsAccessible(
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows, Set<Long> attachedConnectionIds) {

        for (Long connectionId : getConnectionIds(projectDeploymentWorkflows)) {
            if (attachedConnectionIds.contains(connectionId)) {
                continue;
            }

            if (!permissionService.hasResourceScope(connectionId, CONNECTION_RESOURCE_TYPE, "CONNECTION_VIEW")) {
                throw new AccessDeniedException("Connection id=%s is not accessible".formatted(connectionId));
            }
        }
    }

    private void validateProjectDeploymentWorkflow(
        ProjectDeployment projectDeployment, ProjectDeploymentWorkflow projectDeploymentWorkflow) {

        if (projectDeploymentWorkflow.isEnabled()) {
            List<ProjectDeploymentWorkflowConnection> projectDeploymentWorkflowConnections =
                projectDeploymentWorkflow.getConnections();
            Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

            validateProjectDeploymentWorkflowConnections(
                projectDeploymentWorkflowConnections, workflow, projectDeployment.getEnvironmentId());
            validateProjectDeploymentWorkflowInputs(projectDeploymentWorkflow.getInputs(), workflow);
        }
    }

    private void validateProjectDeploymentWorkflowConnections(
        List<ProjectDeploymentWorkflowConnection> projectDeploymentWorkflowConnections, Workflow workflow,
        long environmentId) {

        for (ProjectDeploymentWorkflowConnection projectDeploymentWorkflowConnection : projectDeploymentWorkflowConnections) {
            Connection connection = connectionService.getConnection(
                projectDeploymentWorkflowConnection.getConnectionId());

            ComponentConnection componentConnection = componentConnectionFacade.getComponentConnection(
                workflow.getId(), projectDeploymentWorkflowConnection.getWorkflowNodeName(),
                projectDeploymentWorkflowConnection.getWorkflowConnectionKey());

            if (!Objects.equals(connection.getComponentName(), componentConnection.componentName())) {
                throw new ConfigurationException(
                    "Connection component name does not match workflow connection component name",
                    ConnectionErrorType.INVALID_CONNECTION_COMPONENT_NAME);
            }

            if (connection.getEnvironmentId() != environmentId) {
                throw new ConfigurationException(
                    "Connection id=%s does not belong to the deployment environment".formatted(
                        connection.getId()),
                    ConnectionErrorType.INVALID_CONNECTION_ENVIRONMENT);
            }
        }
    }

    static void validateProjectDeploymentWorkflowInputs(Map<String, ?> inputs, Workflow workflow) {
        for (Workflow.Input input : workflow.getInputs()) {
            if (input.required()) {
                Object value = inputs.get(input.name());

                Assert.notNull(value, "Missing required param: " + input.name());

                if (value instanceof String string) {
                    Assert.hasText(string, "Missing required param: " + input.name());
                }
            }
        }
    }

    private record ConnectionSlot(String workflowUuid, Long connectionId, String workflowNodeName,
        String workflowConnectionKey) {

        private static ConnectionSlot of(
            String workflowUuid, ProjectDeploymentWorkflowConnection projectDeploymentWorkflowConnection) {

            return new ConnectionSlot(
                workflowUuid, projectDeploymentWorkflowConnection.getConnectionId(),
                projectDeploymentWorkflowConnection.getWorkflowNodeName(),
                projectDeploymentWorkflowConnection.getWorkflowConnectionKey());
        }
    }

    private record TriggerDefinitionKey(String name, int version, String operation) {
    }

    private record WorkflowTriggerRegistration(
        long projectDeploymentId, String workflowId, WorkflowExecutionId workflowExecutionId,
        WorkflowTrigger workflowTrigger, WorkflowNodeType workflowNodeType, Map<String, ?> triggerParameters,
        @Nullable Long connectionId) {
    }

    private record WorkflowNodeConnection(
        String workflowNodeName, String key, String componentName, int componentVersion) {

        private static WorkflowNodeConnection of(ComponentConnection componentConnection) {
            return new WorkflowNodeConnection(
                componentConnection.workflowNodeName(), componentConnection.key(), componentConnection.componentName(),
                componentConnection.componentVersion());
        }

        private boolean matches(ProjectDeploymentWorkflowConnection connection) {
            return Objects.equals(workflowNodeName, connection.getWorkflowNodeName()) &&
                Objects.equals(key, connection.getWorkflowConnectionKey());
        }
    }

    private record CalledWorkflows(Set<String> workflowIds, Set<String> otherWorkflowUuids) {
    }

    private record PreparedWorkflow(
        String workflowId, String workflowUuid, String label, List<ProjectDeploymentWorkflowConnection> connections,
        List<String> missing) {

        ProjectDeploymentWorkflowDTO toProjectDeploymentWorkflowDTO(boolean enabled) {
            return new ProjectDeploymentWorkflowDTO(
                connections, null, null, Map.of(), enabled, null, null, null, null, null, null, null, null, 0,
                workflowId, workflowUuid);
        }
    }
}
