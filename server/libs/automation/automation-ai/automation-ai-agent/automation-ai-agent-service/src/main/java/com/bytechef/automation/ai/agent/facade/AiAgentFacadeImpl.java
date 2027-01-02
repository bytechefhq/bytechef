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

package com.bytechef.automation.ai.agent.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.ai.agent.audit.AiAgentAuditEvents;
import com.bytechef.automation.ai.agent.channel.AgentChannelResolver;
import com.bytechef.automation.ai.agent.channel.AiAgentChannelType;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.ApprovalDelivery;
import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.domain.AiAgentVersion;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.dto.AiAgentDeploymentDTO;
import com.bytechef.automation.ai.agent.dto.AiAgentDeploymentDTO.AiAgentDeploymentTriggerDTO;
import com.bytechef.automation.ai.agent.dto.AiAgentDeploymentDTO.AiAgentDeploymentWorkflowDTO;
import com.bytechef.automation.ai.agent.dto.AiAgentRespondentDTO;
import com.bytechef.automation.ai.agent.dto.AiAgentRespondentsProblem;
import com.bytechef.automation.ai.agent.dto.AiAgentVersionDTO;
import com.bytechef.automation.ai.agent.dto.ChatAgentDTO;
import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.automation.ai.agent.service.AiAgentChannelService;
import com.bytechef.automation.ai.agent.service.AiAgentElementService;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.ai.agent.service.AiAgentVersionService;
import com.bytechef.automation.ai.agent.util.AiAgentScheduleUtils;
import com.bytechef.automation.ai.agent.util.AiAgentSettingsUtils;
import com.bytechef.automation.ai.agent.util.AiAgentToolInputUtils;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.ChannelResolver;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.ResolvedTool;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.SubAgentRef;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.automation.knowledgebase.service.WorkspaceKnowledgeBaseService;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.service.AiSkillVersionService;
import com.bytechef.platform.ai.skill.util.AiSkillPinUtils;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermission;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.HostedChatTriggers;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.dto.McpClientToolDTO;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import com.bytechef.platform.configuration.workflow.WorkflowPublishListener;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class AiAgentFacadeImpl implements AiAgentFacade {

    private static final Logger log = LoggerFactory.getLogger(AiAgentFacadeImpl.class);

    private static final int MAX_NAME_LENGTH = 64;

    private static final int MCP_CLIENT_COMPONENT_VERSION = 1;

    private static final String MANUAL_TRIGGER_NAME = "manual";

    private static final String CHAT_COMPONENT_NAME = "chat";

    private static final String DEFAULT_NAME = "agent";

    private static final Set<String> CUSTOM_MODEL_NAME_PROVIDERS = Set.of("liteLlm");

    private static final String EXPORT_VERSION = "exportVersion";
    private static final int EXPORT_VERSION_VALUE = 1;
    private static final String EXPORT_NAME = "name";
    private static final String EXPORT_TITLE = "title";
    private static final String EXPORT_DESCRIPTION = "description";
    private static final String EXPORT_INSTRUCTIONS = "instructions";
    private static final String EXPORT_SETTINGS = "settings";
    private static final String EXPORT_CHANNELS = "channels";
    private static final String EXPORT_ELEMENTS = "elements";
    private static final String EXPORT_CHANNEL_TYPE = "channelType";
    private static final String EXPORT_KIND = "kind";
    private static final String EXPORT_NODE_NAME = "nodeName";
    private static final String EXPORT_POSITION = "position";
    private static final String EXPORT_PARAMETERS = "parameters";
    private static final String ELEMENT_PARAMETER_ACTION_NAME = "actionName";
    private static final String ELEMENT_PARAMETER_COMPONENT_NAME = AiAgentElement.PARAM_COMPONENT_NAME;
    private static final String ELEMENT_PARAMETER_PROVIDER = AiAgentElement.PARAM_PROVIDER;
    private static final String SNAPSHOT_CONNECTION_ID = "connectionId";
    private static final String SNAPSHOT_REFERENCE_ID = "referenceId";
    private static final String SNAPSHOT_REFERENCE_UUID = "referenceUuid";
    private static final String SNAPSHOT_UUID = "uuid";

    private static final Set<String> ELEMENT_KINDS = Set.of(
        AiAgentElement.KIND_APPROVAL_GATE, AiAgentElement.KIND_APPROVAL_TOOL, AiAgentElement.KIND_CHAT_MEMORY,
        AiAgentElement.KIND_KNOWLEDGE_BASE, AiAgentElement.KIND_MODEL, AiAgentElement.KIND_SKILL,
        AiAgentElement.KIND_SUB_AGENT, AiAgentElement.KIND_TOOL);

    private static final Set<String> REFERENCE_ELEMENT_KINDS = Set.of(
        AiAgentElement.KIND_SKILL, AiAgentElement.KIND_SUB_AGENT, AiAgentElement.KIND_KNOWLEDGE_BASE);

    private static final List<String> TOOL_OVERRIDE_INPUT_NAMES = List.of(
        AiAgentConstants.TOOL_NAME_PARAM, AiAgentConstants.TOOL_DESCRIPTION_PARAM);

    private static final List<String> TOOL_PARAMETER_NAMES = List.of(
        AiAgentConstants.TOOL_PARAM_COMPONENT_NAME, AiAgentConstants.TOOL_PARAM_COMPONENT_VERSION,
        AiAgentConstants.TOOL_PARAM_ACTION_NAME, AiAgentConstants.TOOL_PARAM_PARAMETERS,
        AiAgentConstants.TOOL_PARAM_MODEL_FILLED_INPUTS, AiAgentConstants.TOOL_PARAM_REQUIRES_APPROVAL);

    private final AiAgentService agentService;
    private final AgentChannelResolver agentChannelResolver;
    private final AiAgentChannelService agentChannelService;
    private final AiAgentElementService agentElementService;
    private final AiAgentVersionService agentVersionService;
    private final AiSkillVersionService aiSkillVersionService;
    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final ConnectionService connectionService;
    private final EnvironmentService environmentService;
    private final PlatformTransactionManager platformTransactionManager;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final TriggerDefinitionService triggerDefinitionService;
    private final TriggerScheduler triggerScheduler;
    private final List<WorkflowPreDeleteListener> workflowPreDeleteListeners;
    private final List<WorkflowPublishListener> workflowPublishListeners;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;
    private final WorkspaceConnectionService workspaceConnectionService;
    private final ObjectProvider<WorkspaceKnowledgeBaseService> workspaceKnowledgeBaseServiceProvider;
    private final PrincipalJobService principalJobService;
    private final JobService jobService;
    private final UserService userService;
    private final String webhookUrl;

    @SuppressFBWarnings("EI2")
    public AiAgentFacadeImpl(
        AiAgentService agentService, AgentChannelResolver agentChannelResolver,
        AiAgentChannelService agentChannelService,
        AiAgentElementService agentElementService, AiAgentVersionService agentVersionService,
        AiSkillVersionService aiSkillVersionService,
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService, ConnectionService connectionService,
        EnvironmentService environmentService, PlatformTransactionManager platformTransactionManager,
        ProjectOwnershipService projectOwnershipService,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        TriggerDefinitionService triggerDefinitionService, TriggerScheduler triggerScheduler,
        WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        WorkspaceConnectionService workspaceConnectionService,
        ObjectProvider<WorkspaceKnowledgeBaseService> workspaceKnowledgeBaseServiceProvider,
        PrincipalJobService principalJobService,
        JobService jobService, UserService userService,
        @Value("${bytechef.webhook-url}") String webhookUrl,
        List<WorkflowPreDeleteListener> workflowPreDeleteListeners,
        List<WorkflowPublishListener> workflowPublishListeners) {

        this.agentService = agentService;
        this.agentChannelResolver = agentChannelResolver;
        this.agentChannelService = agentChannelService;
        this.agentElementService = agentElementService;
        this.agentVersionService = agentVersionService;
        this.aiSkillVersionService = aiSkillVersionService;
        this.clusterElementDefinitionFacade = clusterElementDefinitionFacade;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentDefinitionService = componentDefinitionService;
        this.connectionService = connectionService;
        this.environmentService = environmentService;
        this.platformTransactionManager = platformTransactionManager;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.triggerDefinitionService = triggerDefinitionService;
        this.triggerScheduler = triggerScheduler;
        this.workflowService = workflowService;
        this.workflowPreDeleteListeners = workflowPreDeleteListeners;
        this.workflowPublishListeners = workflowPublishListeners;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.workspaceConnectionService = workspaceConnectionService;
        this.workspaceKnowledgeBaseServiceProvider = workspaceKnowledgeBaseServiceProvider;
        this.principalJobService = principalJobService;
        this.jobService = jobService;
        this.userService = userService;
        this.webhookUrl = webhookUrl;
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_CREATED, data = {
        @AuditData(key = "aiAgentId", value = "#result?.agent?.id"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "projectId", value = "#result?.projectId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AGENT_CREATE')")
    public AiAgentDTO createAgent(String title, String description, long workspaceId, @Nullable Long projectId) {
        Objects.requireNonNull(title, "title");

        return createAgent(title, description, workspaceId, projectId, title);
    }

    private AiAgentDTO createAgent(
        String title, @Nullable String description, long workspaceId, @Nullable Long projectId, String baseName) {

        String name = uniqueName(slugify(baseName), workspaceId);

        Project project = projectId == null
            ? createAgentProject(title, description, workspaceId)
            : getWorkspaceProject(projectId, workspaceId);

        AiAgent agent = new AiAgent();

        agent.setName(name);
        agent.setTitle(title);
        agent.setDescription(description);
        agent.setWorkspaceId(workspaceId);
        agent.setUuid(UUID.randomUUID());

        Workflow workflow = workflowService.create(
            JsonUtils.write(Map.of("label", name, "tasks", List.of())), Workflow.Format.JSON,
            Workflow.SourceType.JDBC);

        ProjectWorkflow projectWorkflow = projectWorkflowService.addWorkflow(
            project.getId(), project.getLastProjectVersion(), workflow.getId(), ProjectWorkflowType.AI_AGENT);

        agent.setProjectWorkflowUuid(projectWorkflow.getUuid());

        AiAgent savedAgent = agentService.create(agent);

        AiAgentChannel chatChannel = new AiAgentChannel(savedAgent.getId(), AiAgentChannelType.CHAT);

        chatChannel.setPosition(0);

        agentChannelService.create(chatChannel);

        AiAgentChannel workflowCallChannel = new AiAgentChannel(savedAgent.getId(), AiAgentChannelType.WORKFLOW_CALL);

        workflowCallChannel.setPosition(1);

        agentChannelService.create(workflowCallChannel);

        AiAgentElement chatMemoryElement = new AiAgentElement(savedAgent.getId(), AiAgentElement.KIND_CHAT_MEMORY);

        chatMemoryElement.setPosition(0);

        agentElementService.create(chatMemoryElement);

        regenerateAndSaveWorkflow(savedAgent, project.getId());

        return toAgentDTO(savedAgent, project.getId());
    }

    private Project createAgentProject(String title, @Nullable String description, long workspaceId) {
        Project project = new Project();

        project.setName(uniqueProjectName(title, workspaceId));
        project.setDescription(description);
        project.setWorkspaceId(workspaceId);

        return projectService.create(project);
    }

    private Project getWorkspaceProject(long projectId, long workspaceId) {
        Project project = projectService.getProject(projectId);

        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        if (!Objects.equals(project.getWorkspaceId(), workspaceId) || !ownedProjectIds.isEmpty()) {

            throw new IllegalArgumentException(
                "Project " + projectId + " is not available in workspace " + workspaceId);
        }

        return project;
    }

    private String uniqueProjectName(String title, long workspaceId) {
        Set<String> projectNames = projectService.getProjects(null, null, null, null, null, workspaceId)
            .stream()
            .map(Project::getName)
            .collect(Collectors.toSet());

        if (!projectNames.contains(title)) {
            return title;
        }

        int suffix = 2;

        while (projectNames.contains(title + " (" + suffix + ")")) {
            suffix++;
        }

        return title + " (" + suffix + ")";
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_DELETED, data = {
        @AuditData(key = "aiAgentId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_DELETE')")
    public void deleteAgent(long id) {
        AiAgent agent = agentService.getAgent(id);
        long projectId = agentService.getProjectId(agent);

        if (isEnabledInAnyDeployment(agent, projectId)) {
            throw new ConfigurationException(
                "Agent " + id + " cannot be deleted while it is enabled in a deployment",
                AiAgentErrorType.AGENT_HAS_DEPLOYMENTS);
        }

        List<AiAgent> referencingAgents = agentService.getSubAgentReferencingAgents(id);

        if (!referencingAgents.isEmpty()) {
            throw new ConfigurationException(
                "Agent " + id + " cannot be deleted while it is referenced as a sub-agent",
                AiAgentErrorType.AGENT_REFERENCED_AS_SUB_AGENT);
        }

        List<ProjectWorkflow> agentProjectWorkflows = projectWorkflowService.getProjectWorkflows(
            projectId, String.valueOf(agent.getProjectWorkflowUuid()));

        agentService.delete(id);

        List<String> workflowIds = agentProjectWorkflows.stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        for (WorkflowPublishListener workflowPublishListener : workflowPublishListeners) {
            workflowPublishListener.onPublishedWorkflowsDelete(workflowIds);
        }

        for (ProjectWorkflow agentProjectWorkflow : agentProjectWorkflows) {
            String workflowId = agentProjectWorkflow.getWorkflowId();

            projectWorkflowService.delete(
                agentProjectWorkflow.getProjectId(), agentProjectWorkflow.getProjectVersion(), workflowId);

            for (WorkflowPreDeleteListener workflowPreDeleteListener : workflowPreDeleteListeners) {
                workflowPreDeleteListener.onWorkflowPreDelete(workflowId);
            }

            for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
                .getWorkflowProjectDeploymentWorkflows(workflowId)) {

                projectDeploymentWorkflowService.delete(projectDeploymentWorkflow.getId());
            }

            workflowService.delete(workflowId);
        }

        workflowTestConfigurationService.delete(workflowIds);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'PROJECT_DELETE')")
    public void deleteProjectAgents(long projectId) {
        List<AiAgent> projectAgents = agentService.getProjectAgents(projectId);

        Set<Long> projectAgentIds = projectAgents.stream()
            .map(AiAgent::getId)
            .collect(Collectors.toSet());

        for (AiAgent projectAgent : projectAgents) {
            boolean referencedFromOutside = agentService.getSubAgentReferencingAgents(projectAgent.getId())
                .stream()
                .anyMatch(referencingAgent -> !projectAgentIds.contains(referencingAgent.getId()));

            if (referencedFromOutside) {
                throw new ConfigurationException(
                    "Project " + projectId + " cannot be deleted while its agent " + projectAgent.getId() +
                        " is referenced as a sub-agent from another project",
                    AiAgentErrorType.AGENT_REFERENCED_AS_SUB_AGENT);
            }
        }

        for (AiAgent projectAgent : projectAgents) {
            agentService.delete(projectAgent.getId());
        }
    }

    private boolean isEnabledInAnyDeployment(AiAgent agent, long projectId) {
        for (Environment environment : Environment.values()) {
            for (ProjectDeployment projectDeployment : projectDeployments(projectId, environment)) {
                boolean enabled = agentDeploymentWorkflows(agent, projectDeployment)
                    .stream()
                    .anyMatch(ProjectDeploymentWorkflow::isEnabled);

                if (enabled) {
                    return true;
                }
            }
        }

        return false;
    }

    private List<ProjectDeployment> projectDeployments(long projectId, Environment environment) {
        return projectDeploymentService.getAllProjectDeployments(projectId)
            .stream()
            .filter(projectDeployment -> projectDeployment.getEnvironment() == environment)
            .toList();
    }

    private List<ProjectDeploymentWorkflow> agentDeploymentWorkflows(
        AiAgent agent, ProjectDeployment projectDeployment) {

        Optional<String> agentWorkflowIdOptional = projectWorkflowService.fetchProjectWorkflowWorkflowId(
            projectDeployment.getId(), String.valueOf(agent.getProjectWorkflowUuid()));

        if (agentWorkflowIdOptional.isEmpty()) {
            return List.of();
        }

        String agentWorkflowId = agentWorkflowIdOptional.get();

        return projectDeploymentWorkflowService.getProjectDeploymentWorkflows(projectDeployment.getId())
            .stream()
            .filter(projectDeploymentWorkflow -> agentWorkflowId.equals(projectDeploymentWorkflow.getWorkflowId()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_VIEW')")
    @Transactional(readOnly = true)
    public AiAgentDTO getAgent(long id) {
        return toAgentDTO(agentService.getAgent(id));
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_VIEW')")
    @Transactional(readOnly = true)
    public Optional<AiAgentRespondentsProblem> fetchAgentRespondentsProblem(long id) {
        AiAgent agent = agentService.getAgent(id);

        Optional<List<Respondent>> respondentsOptional = fetchReadableRespondents(agent.getSettings());

        if (respondentsOptional.isEmpty()) {
            return Optional.of(AiAgentRespondentsProblem.UNREADABLE);
        }

        if (canSomebodyAnswer(agent, respondentsOptional.get())) {
            return Optional.empty();
        }

        return Optional.of(AiAgentRespondentsProblem.NOBODY_CAN_ANSWER);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_VIEW')")
    @Transactional(readOnly = true)
    public List<AiAgentRespondentDTO> getAgentRespondents(long id) {
        AiAgent agent = agentService.getAgent(id);

        List<Respondent> respondents = AiAgentSettingsUtils.getReadableRespondents(agent.getSettings());

        return respondents.stream()
            .map(this::toAgentRespondentDTO)
            .toList();
    }

    private AiAgentRespondentDTO toAgentRespondentDTO(Respondent respondent) {
        Boolean activeAccount = respondent.place() == Place.BYTECHEF ? hasActiveAccount(respondent) : null;

        return new AiAgentRespondentDTO(respondent.place(), respondent.id(), respondent.name(), activeAccount);
    }

    private boolean hasActiveAccount(Respondent respondent) {
        return userService.fetchUserByEmail(respondent.id())
            .filter(User::isActivated)
            .isPresent();
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AGENT_VIEW')")
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public List<AiAgentDTO> getAgents(long workspaceId) {
        return visibleAgents(workspaceId)
            .stream()
            .map(projectAgent -> toAgentDTO(projectAgent.agent(), projectAgent.projectId()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_VIEW')")
    @Transactional(readOnly = true)
    public List<AiAgentVersionDTO> getAgentVersions(long id) {
        AiAgent agent = agentService.getAgent(id);
        Project project = projectService.getProject(agentService.getProjectId(agent));

        return project.getProjectVersions()
            .stream()
            .sorted(Comparator.comparingInt(ProjectVersion::getVersion)
                .reversed())
            .map(
                projectVersion -> new AiAgentVersionDTO(
                    projectVersion.getVersion(), projectVersion.getDescription(), projectVersion.getPublishedDate(),
                    String.valueOf(projectVersion.getStatus())))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_VIEW')")
    @Transactional(readOnly = true)
    public String exportAgent(long id) {
        AiAgent agent = agentService.getAgent(id);

        return JsonUtils.writeWithDefaultPrettyPrinter(toExportedAgent(agent, false));
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<String> exportProjectAgentVersions(long projectId, int projectVersion) {
        List<String> exportedAgents = new ArrayList<>();

        for (AiAgentVersion agentVersion : agentVersionService.getProjectAgentVersions(projectId, projectVersion)) {
            Map<String, Object> exportedAgent = new LinkedHashMap<>(JsonUtils.readMap(agentVersion.getDefinition()));

            exportedAgent.remove(SNAPSHOT_UUID);
            exportedAgent.put(
                EXPORT_SETTINGS, withWebSearchConnectionId(exportedMap(exportedAgent.get(EXPORT_SETTINGS)), null));
            exportedAgent.put(EXPORT_CHANNELS, withoutSnapshotIds(exportedAgent.get(EXPORT_CHANNELS)));
            exportedAgent.put(EXPORT_ELEMENTS, withoutSnapshotIds(exportedAgent.get(EXPORT_ELEMENTS)));

            exportedAgents.add(JsonUtils.writeWithDefaultPrettyPrinter(exportedAgent));
        }

        return exportedAgents;
    }

    private Map<String, Object> toExportedAgent(AiAgent agent, boolean snapshot) {
        List<Map<String, Object>> channels = agentChannelService.getByAgentId(agent.getId())
            .stream()
            .map(channel -> toExportedChannel(channel, snapshot))
            .toList();

        List<Map<String, Object>> elements = agentElementService.getByAgentId(agent.getId())
            .stream()
            .map(element -> toExportedElement(element, snapshot))
            .toList();

        Map<String, Object> exportedAgent = new LinkedHashMap<>();

        exportedAgent.put(EXPORT_VERSION, EXPORT_VERSION_VALUE);
        exportedAgent.put(EXPORT_NAME, agent.getName());
        exportedAgent.put(EXPORT_TITLE, agent.getTitle());
        exportedAgent.put(EXPORT_DESCRIPTION, agent.getDescription());
        exportedAgent.put(EXPORT_INSTRUCTIONS, agent.getInstructions());
        exportedAgent.put(
            EXPORT_SETTINGS, snapshot ? agent.getSettings() : withWebSearchConnectionId(agent.getSettings(), null));
        exportedAgent.put(EXPORT_CHANNELS, channels);
        exportedAgent.put(EXPORT_ELEMENTS, elements);

        if (snapshot) {
            exportedAgent.put(SNAPSHOT_UUID, String.valueOf(agent.getUuid()));
        }

        return exportedAgent;
    }

    private static Map<String, Object> withWebSearchConnectionId(
        Map<String, ?> settings, @Nullable Long webSearchConnectionId) {

        Map<String, Object> updatedSettings = new LinkedHashMap<>(settings);
        Map<String, Object> builtInTools = new LinkedHashMap<>(
            MapUtils.getMap(settings, AiAgentConstants.BUILT_IN_TOOLS, Map.<String, Object>of()));

        if (webSearchConnectionId == null) {
            builtInTools.remove(AiAgentConstants.WEB_SEARCH_CONNECTION_ID);
        } else {
            builtInTools.put(AiAgentConstants.WEB_SEARCH_CONNECTION_ID, webSearchConnectionId);
        }

        if (!builtInTools.isEmpty() || settings.containsKey(AiAgentConstants.BUILT_IN_TOOLS)) {
            updatedSettings.put(AiAgentConstants.BUILT_IN_TOOLS, builtInTools);
        }

        return updatedSettings;
    }

    private static List<Map<String, Object>> withoutSnapshotIds(@Nullable Object value) {
        List<Map<String, Object>> entries = new ArrayList<>();

        for (Map<String, ?> entry : exportedList(value)) {
            Map<String, Object> exportedEntry = new LinkedHashMap<>(entry);

            exportedEntry.remove(SNAPSHOT_CONNECTION_ID);
            exportedEntry.remove(SNAPSHOT_REFERENCE_ID);
            exportedEntry.remove(SNAPSHOT_REFERENCE_UUID);

            entries.add(exportedEntry);
        }

        return entries;
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_IMPORTED, data = {
        @AuditData(key = "aiAgentId", value = "#result?.agent?.id"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "projectId", value = "#result?.projectId")
    })
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AGENT_CREATE')")
    public AiAgentDTO importAgent(long workspaceId, String json, @Nullable Long projectId) {
        Map<String, ?> exportedAgent;

        try {
            exportedAgent = JsonUtils.readMap(json);
        } catch (RuntimeException runtimeException) {
            throw new ConfigurationException(
                "Agent import is not valid JSON", AiAgentErrorType.INVALID_AGENT_IMPORT);
        }

        String title = exportedString(exportedAgent, EXPORT_TITLE);

        if (title == null || title.isBlank()) {
            throw new ConfigurationException("Agent import carries no title", AiAgentErrorType.INVALID_AGENT_IMPORT);
        }

        List<Map<String, ?>> exportedChannels = exportedList(exportedAgent.get(EXPORT_CHANNELS));
        List<Map<String, ?>> exportedElements = exportedList(exportedAgent.get(EXPORT_ELEMENTS));

        validateExportedChannels(title, exportedChannels);
        validateExportedModels(exportedElements, List.of());
        validateRespondents(exportedMap(exportedAgent.get(EXPORT_SETTINGS)));

        String exportedName = exportedString(exportedAgent, EXPORT_NAME);

        AiAgentDTO agentDTO = createAgent(
            title, exportedString(exportedAgent, EXPORT_DESCRIPTION), workspaceId, projectId,
            exportedName == null || exportedName.isBlank() ? title : exportedName);

        AiAgent agent = agentDTO.agent();

        agent.setInstructions(exportedString(exportedAgent, EXPORT_INSTRUCTIONS));

        saveSettings(agent, withWebSearchConnectionId(exportedMap(exportedAgent.get(EXPORT_SETTINGS)), null));

        long agentId = agent.getId();

        importChannels(agentId, exportedChannels);
        importElements(agentId, exportedElements);

        AiAgent importedAgent = agentService.getAgent(agentId);

        regenerateAndSaveWorkflow(importedAgent, agentDTO.projectId());

        return toAgentDTO(importedAgent, agentDTO.projectId());
    }

    private void importChannels(long agentId, List<Map<String, ?>> exportedChannels) {
        List<AiAgentChannel> channels = new ArrayList<>(agentChannelService.getByAgentId(agentId));

        for (Map<String, ?> exportedChannel : exportedChannels) {
            String channelType = exportedString(exportedChannel, EXPORT_CHANNEL_TYPE);

            if (channelType == null || !isKnownChannelType(channelType)) {
                continue;
            }

            Map<String, Object> parameters = exportedMap(exportedChannel.get(EXPORT_PARAMETERS));

            Optional<AiAgentChannel> permanentChannel = channels.stream()
                .filter(channel -> isPermanentChannelType(channelType) && channelType.equals(channel.getChannelType()))
                .findFirst();

            if (permanentChannel.isPresent()) {
                AiAgentChannel channel = permanentChannel.get();

                channel.setParameters(parameters);

                agentChannelService.update(channel);

                continue;
            }

            AiAgentChannel channel = new AiAgentChannel(agentId, channelType);

            channel.setNodeName(exportedString(exportedChannel, EXPORT_NODE_NAME));
            channel.setParameters(parameters);
            channel.setPosition(nextPosition(channels, AiAgentChannel::getPosition));

            channels.add(agentChannelService.create(channel));
        }
    }

    private void importElements(long agentId, List<Map<String, ?>> exportedElements) {
        List<AiAgentElement> elements = new ArrayList<>(agentElementService.getByAgentId(agentId));

        for (Map<String, ?> exportedElement : exportedElements) {
            String kind = exportedString(exportedElement, EXPORT_KIND);

            if (kind == null || REFERENCE_ELEMENT_KINDS.contains(kind) || !ELEMENT_KINDS.contains(kind)) {
                continue;
            }

            Map<String, Object> parameters = exportedMap(exportedElement.get(EXPORT_PARAMETERS));

            Optional<AiAgentElement> singletonElement = elements.stream()
                .filter(element -> isSingletonKind(kind) && kind.equals(element.getKind()))
                .findFirst();

            if (singletonElement.isPresent()) {
                AiAgentElement element = singletonElement.get();

                element.setParameters(parameters);

                agentElementService.update(element);

                continue;
            }

            AiAgentElement element = new AiAgentElement(agentId, kind);

            element.setNodeName(exportedString(exportedElement, EXPORT_NODE_NAME));
            element.setParameters(parameters);
            element.setPosition(nextPosition(elements, AiAgentElement::getPosition));

            elements.add(agentElementService.create(element));
        }
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AGENT_CREATE')")
    public List<AiAgentDTO> copyProjectAgents(long sourceProjectId, long targetProjectId, long workspaceId) {
        getWorkspaceProject(sourceProjectId, workspaceId);

        List<AiAgent> sourceAgents = agentService.getProjectAgents(sourceProjectId);

        Map<Long, AiAgent> copiedAgents = new LinkedHashMap<>();

        for (AiAgent sourceAgent : sourceAgents) {
            AiAgentDTO copiedAgentDTO = createAgent(
                sourceAgent.getTitle(), sourceAgent.getDescription(), workspaceId, targetProjectId,
                sourceAgent.getName());

            AiAgent copiedAgent = copiedAgentDTO.agent();

            copiedAgent.setInstructions(sourceAgent.getInstructions());

            copiedAgents.put(sourceAgent.getId(), saveSettings(copiedAgent, sourceAgent.getSettings()));
        }

        for (AiAgent sourceAgent : sourceAgents) {
            AiAgent copiedAgent = copiedAgents.get(sourceAgent.getId());

            copyAgentChannels(sourceAgent.getId(), copiedAgent.getId());
            copyAgentElements(sourceAgent.getId(), copiedAgent.getId(), copiedAgents);
        }

        List<AiAgentDTO> copiedAgentDTOs = new ArrayList<>();

        for (AiAgent copiedAgent : copiedAgents.values()) {
            regenerateAndSaveWorkflow(copiedAgent, targetProjectId);

            copiedAgentDTOs.add(toAgentDTO(agentService.getAgent(copiedAgent.getId()), targetProjectId));
        }

        return copiedAgentDTOs;
    }

    private void copyAgentChannels(long sourceAgentId, long copiedAgentId) {
        List<AiAgentChannel> permanentChannels = agentChannelService.getByAgentId(copiedAgentId);

        for (AiAgentChannel sourceChannel : agentChannelService.getByAgentId(sourceAgentId)) {
            AiAgentChannel channel = permanentChannels.stream()
                .filter(permanentChannel -> Objects.equals(
                    permanentChannel.getChannelType(), sourceChannel.getChannelType()))
                .findFirst()
                .orElseGet(() -> new AiAgentChannel(copiedAgentId, sourceChannel.getChannelType()));

            channel.setConnectionId(sourceChannel.getConnectionId());
            channel.setNodeName(sourceChannel.getNodeName());
            channel.setParameters(new HashMap<>(sourceChannel.getParameters()));
            channel.setPosition(sourceChannel.getPosition());

            if (channel.getId() == null) {
                agentChannelService.create(channel);
            } else {
                agentChannelService.update(channel);
            }
        }
    }

    private void copyAgentElements(long sourceAgentId, long copiedAgentId, Map<Long, AiAgent> copiedAgents) {
        for (AiAgentElement element : agentElementService.getByAgentId(copiedAgentId)) {
            agentElementService.delete(element.getId());
        }

        for (AiAgentElement sourceElement : agentElementService.getByAgentId(sourceAgentId)) {
            AiAgentElement element = new AiAgentElement(copiedAgentId, sourceElement.getKind());

            Long referenceId = sourceElement.getReferenceId();

            if (AiAgentElement.KIND_SUB_AGENT.equals(sourceElement.getKind()) && referenceId != null &&
                copiedAgents.containsKey(referenceId)) {

                referenceId = copiedAgents.get(referenceId)
                    .getId();
            }

            element.setConnectionId(sourceElement.getConnectionId());
            element.setNodeName(sourceElement.getNodeName());
            element.setParameters(new HashMap<>(sourceElement.getParameters()));
            element.setPosition(sourceElement.getPosition());
            element.setReferenceId(referenceId);

            agentElementService.create(element);
        }
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_UPDATED, data = {
        @AuditData(key = "aiAgentId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_EDIT')")
    public AiAgentDTO updateAgentFromExport(long id, String json) {
        Map<String, ?> exportedAgent;

        try {
            exportedAgent = JsonUtils.readMap(json);
        } catch (RuntimeException runtimeException) {
            throw new ConfigurationException(
                "Agent import is not valid JSON", AiAgentErrorType.INVALID_AGENT_IMPORT);
        }

        String title = exportedString(exportedAgent, EXPORT_TITLE);

        if (title == null || title.isBlank()) {
            throw new ConfigurationException("Agent import carries no title", AiAgentErrorType.INVALID_AGENT_IMPORT);
        }

        List<Map<String, ?>> exportedChannels = exportedList(exportedAgent.get(EXPORT_CHANNELS));
        List<Map<String, ?>> exportedElements = exportedList(exportedAgent.get(EXPORT_ELEMENTS));

        validateExportedChannels(title, exportedChannels);
        validateExportedModels(exportedElements, agentElementService.getByAgentId(id));
        validateRespondents(exportedMap(exportedAgent.get(EXPORT_SETTINGS)));

        AiAgent agent = agentService.getAgent(id);

        agent.setTitle(title);
        agent.setDescription(exportedString(exportedAgent, EXPORT_DESCRIPTION));
        agent.setInstructions(exportedString(exportedAgent, EXPORT_INSTRUCTIONS));

        AiAgent updatedAgent = saveSettings(
            agent,
            withWebSearchConnectionId(
                exportedMap(exportedAgent.get(EXPORT_SETTINGS)),
                AiAgentSettingsUtils.getWebSearchConnectionId(agent.getSettings())));

        applyExportedChannels(id, exportedChannels);
        applyExportedElements(id, exportedElements);

        regenerateAndSaveWorkflow(updatedAgent);

        return toAgentDTO(agentService.getAgent(id));
    }

    private void applyExportedChannels(long agentId, List<Map<String, ?>> exportedChannels) {
        List<AiAgentChannel> existingChannels = new ArrayList<>(agentChannelService.getByAgentId(agentId));

        Map<String, List<AiAgentChannel>> existingChannelsByType = existingChannels.stream()
            .collect(
                Collectors.groupingBy(
                    AiAgentChannel::getChannelType, LinkedHashMap::new, Collectors.toCollection(ArrayList::new)));

        Map<Map<String, ?>, AiAgentChannel> sameNodeNameChannels = matchSameNodeNameChannels(
            exportedChannels, existingChannels);

        for (Map<String, ?> exportedChannel : exportedChannels) {
            String channelType = exportedString(exportedChannel, EXPORT_CHANNEL_TYPE);

            if (channelType == null || !isKnownChannelType(channelType)) {
                continue;
            }

            List<AiAgentChannel> sameTypeChannels = existingChannelsByType.getOrDefault(channelType, new ArrayList<>());
            Map<String, Object> parameters = exportedMap(exportedChannel.get(EXPORT_PARAMETERS));

            Optional<AiAgentChannel> matchedChannel = Optional.ofNullable(sameNodeNameChannels.get(exportedChannel))
                .or(() -> sameTypeChannels.stream()
                    .filter(channel -> !sameNodeNameChannels.containsValue(channel))
                    .findFirst());

            if (matchedChannel.isEmpty()) {
                if (isPermanentChannelType(channelType)) {
                    continue;
                }

                AiAgentChannel channel = new AiAgentChannel(agentId, channelType);

                channel.setNodeName(exportedString(exportedChannel, EXPORT_NODE_NAME));
                channel.setParameters(parameters);
                channel.setPosition(nextPosition(existingChannels, AiAgentChannel::getPosition));

                existingChannels.add(agentChannelService.create(channel));
            } else {
                AiAgentChannel channel = matchedChannel.get();

                sameTypeChannels.remove(channel);

                channel.setParameters(parameters);

                if (AiAgentChannelType.SCHEDULE.equals(channelType)) {
                    channel.setConnectionId(
                        resolveScheduleConnectionId(parameters, null, channel.getConnectionId()));
                }

                agentChannelService.update(channel);
            }
        }

        for (List<AiAgentChannel> unmatchedChannels : existingChannelsByType.values()) {
            for (AiAgentChannel unmatchedChannel : unmatchedChannels) {
                if (!isPermanentChannelType(unmatchedChannel.getChannelType())) {
                    agentChannelService.delete(unmatchedChannel.getId());
                }
            }
        }
    }

    private void applyExportedElements(long agentId, List<Map<String, ?>> exportedElements) {
        List<AiAgentElement> existingElements = agentElementService.getByAgentId(agentId);

        Map<String, List<AiAgentElement>> existingElementsByKind = existingElements.stream()
            .filter(element -> !REFERENCE_ELEMENT_KINDS.contains(element.getKind()))
            .collect(
                Collectors.groupingBy(
                    AiAgentElement::getKind, LinkedHashMap::new, Collectors.toCollection(ArrayList::new)));

        List<AiAgentElement> positionedElements = new ArrayList<>(existingElements);

        Map<Map<String, ?>, AiAgentElement> sameElements = matchSameNodeNameElements(
            exportedElements, existingElements);

        matchSameToolElements(
            exportedElements, existingElementsByKind.getOrDefault(AiAgentElement.KIND_TOOL, new ArrayList<>()),
            sameElements);

        for (Map<String, ?> exportedElement : exportedElements) {
            String kind = exportedString(exportedElement, EXPORT_KIND);

            if (kind == null || REFERENCE_ELEMENT_KINDS.contains(kind)) {
                continue;
            }

            List<AiAgentElement> sameKindElements = existingElementsByKind.getOrDefault(kind, new ArrayList<>());
            Map<String, Object> parameters = exportedMap(exportedElement.get(EXPORT_PARAMETERS));

            Optional<AiAgentElement> matchedElement = Optional.ofNullable(sameElements.get(exportedElement))
                .or(() -> sameKindElements.stream()
                    .filter(element -> !sameElements.containsValue(element))
                    .findFirst());

            if (matchedElement.isEmpty()) {
                AiAgentElement element = new AiAgentElement(agentId, kind);

                element.setNodeName(exportedString(exportedElement, EXPORT_NODE_NAME));
                element.setParameters(parameters);
                element.setPosition(nextPosition(positionedElements, AiAgentElement::getPosition));

                positionedElements.add(agentElementService.create(element));
            } else {
                AiAgentElement element = matchedElement.get();

                sameKindElements.remove(element);

                if (!Objects.equals(elementComponent(element.getParameters()), elementComponent(parameters))) {
                    element.setConnectionId(null);
                }

                element.setParameters(parameters);

                agentElementService.update(element);
            }
        }

        for (List<AiAgentElement> unmatchedElements : existingElementsByKind.values()) {
            for (AiAgentElement unmatchedElement : unmatchedElements) {
                agentElementService.delete(unmatchedElement.getId());
            }
        }
    }

    private static Map<Map<String, ?>, AiAgentChannel> matchSameNodeNameChannels(
        List<Map<String, ?>> exportedChannels, List<AiAgentChannel> channels) {

        Map<Map<String, ?>, AiAgentChannel> sameNodeNameChannels = new IdentityHashMap<>();

        for (Map<String, ?> exportedChannel : exportedChannels) {
            String channelType = exportedString(exportedChannel, EXPORT_CHANNEL_TYPE);
            String nodeName = exportedString(exportedChannel, EXPORT_NODE_NAME);

            channels.stream()
                .filter(channel -> Objects.equals(channel.getChannelType(), channelType))
                .filter(channel -> isPermanentChannelType(channel.getChannelType())
                    || (nodeName != null && nodeName.equals(channel.getNodeName())))
                .filter(channel -> !sameNodeNameChannels.containsValue(channel))
                .findFirst()
                .ifPresent(channel -> sameNodeNameChannels.put(exportedChannel, channel));
        }

        return sameNodeNameChannels;
    }

    private static Map<Map<String, ?>, AiAgentElement> matchSameNodeNameElements(
        List<Map<String, ?>> exportedElements, List<AiAgentElement> elements) {

        Map<Map<String, ?>, AiAgentElement> sameNodeNameElements = new IdentityHashMap<>();

        for (Map<String, ?> exportedElement : exportedElements) {
            String kind = exportedString(exportedElement, EXPORT_KIND);
            String nodeName = exportedString(exportedElement, EXPORT_NODE_NAME);

            elements.stream()
                .filter(element -> nodeName != null && nodeName.equals(element.getNodeName()))
                .filter(element -> Objects.equals(element.getKind(), kind))
                .filter(element -> !sameNodeNameElements.containsValue(element))
                .findFirst()
                .ifPresent(element -> sameNodeNameElements.put(exportedElement, element));
        }

        return sameNodeNameElements;
    }

    private static void matchSameToolElements(
        List<Map<String, ?>> exportedElements, List<AiAgentElement> toolElements,
        Map<Map<String, ?>, AiAgentElement> sameElements) {

        for (Map<String, ?> exportedElement : exportedElements) {
            if (sameElements.containsKey(exportedElement)
                || !AiAgentElement.KIND_TOOL.equals(exportedString(exportedElement, EXPORT_KIND))) {

                continue;
            }

            Map<String, Object> parameters = exportedMap(exportedElement.get(EXPORT_PARAMETERS));

            toolElements.stream()
                .filter(toolElement -> !sameElements.containsValue(toolElement))
                .filter(toolElement -> isSameTool(toolElement.getParameters(), parameters))
                .findFirst()
                .ifPresent(toolElement -> sameElements.put(exportedElement, toolElement));
        }
    }

    private static boolean isSameTool(Map<String, ?> parameters, Map<String, ?> otherParameters) {
        return Objects.equals(
            parameters.get(ELEMENT_PARAMETER_COMPONENT_NAME), otherParameters.get(ELEMENT_PARAMETER_COMPONENT_NAME)) &&
            Objects.equals(
                parameters.get(ELEMENT_PARAMETER_ACTION_NAME), otherParameters.get(ELEMENT_PARAMETER_ACTION_NAME));
    }

    private static @Nullable Object elementComponent(Map<String, ?> parameters) {
        Object componentName = parameters.get(ELEMENT_PARAMETER_COMPONENT_NAME);

        return componentName == null ? parameters.get(ELEMENT_PARAMETER_PROVIDER) : componentName;
    }

    private static Map<String, Object> toExportedChannel(AiAgentChannel channel, boolean snapshot) {
        Map<String, Object> exportedChannel = new LinkedHashMap<>();

        exportedChannel.put(EXPORT_CHANNEL_TYPE, channel.getChannelType());
        exportedChannel.put(EXPORT_NODE_NAME, channel.getNodeName());
        exportedChannel.put(EXPORT_POSITION, channel.getPosition());
        exportedChannel.put(EXPORT_PARAMETERS, channel.getParameters());

        if (snapshot && channel.getConnectionId() != null) {
            exportedChannel.put(SNAPSHOT_CONNECTION_ID, channel.getConnectionId());
        }

        return exportedChannel;
    }

    private Map<String, Object> toExportedElement(AiAgentElement element, boolean snapshot) {
        Map<String, Object> exportedElement = new LinkedHashMap<>();

        exportedElement.put(EXPORT_KIND, element.getKind());

        if (element.getNodeName() != null) {
            exportedElement.put(EXPORT_NODE_NAME, element.getNodeName());
        }

        exportedElement.put(EXPORT_POSITION, element.getPosition());
        exportedElement.put(EXPORT_PARAMETERS, element.getParameters());

        if (snapshot && element.getConnectionId() != null) {
            exportedElement.put(SNAPSHOT_CONNECTION_ID, element.getConnectionId());
        }

        Long referenceId = element.getReferenceId();

        if (snapshot && referenceId != null) {
            exportedElement.put(SNAPSHOT_REFERENCE_ID, referenceId);

            if (AiAgentElement.KIND_SUB_AGENT.equals(element.getKind())) {
                Optional<AiAgent> subAgent = agentService.fetchAgent(referenceId);

                subAgent
                    .ifPresent(agent -> exportedElement.put(SNAPSHOT_REFERENCE_UUID, String.valueOf(agent.getUuid())));
            }
        }

        return exportedElement;
    }

    private static @Nullable Long exportedLong(Map<String, ?> exported, String key) {
        return exported.get(key) instanceof Number number ? number.longValue() : null;
    }

    private static int exportedPosition(Map<String, ?> exported) {
        return exported.get(EXPORT_POSITION) instanceof Number number ? number.intValue() : 0;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, ?>> exportedList(@Nullable Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }

        List<Map<String, ?>> entries = new ArrayList<>();

        for (Object entry : list) {
            if (entry instanceof Map<?, ?> map) {
                entries.add((Map<String, ?>) map);
            }
        }

        return entries;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> exportedMap(@Nullable Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return Map.of();
        }

        return (Map<String, Object>) map;
    }

    private static @Nullable String exportedString(Map<String, ?> exported, String key) {
        Object value = exported.get(key);

        return value instanceof String string ? string : null;
    }

    private boolean isKnownChannelType(String channelType) {
        Optional<ResolvedAgentChannel> resolvedAgentChannel = agentChannelResolver.resolve(channelType);

        return resolvedAgentChannel.isPresent();
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public boolean isAgentChannelConnectionRequired(
        String componentName, int componentVersion, String clusterElementName) {

        return clusterElementDefinitionService.clusterElementDefinesConnection(
            componentName, componentVersion, clusterElementName);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<ResolvedAgentChannel> getAgentChannelDefinitions() {
        return agentChannelResolver.resolveAll();
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AGENT_VIEW')")
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public List<AiAgentDeploymentDTO> getAgentDeployments(long workspaceId) {
        List<ProjectAgent> projectAgents = visibleAgents(workspaceId);

        List<AiAgentDeploymentDTO> agentDeployments = new ArrayList<>();

        for (ProjectAgent projectAgent : projectAgents) {
            for (Environment environment : Environment.values()) {
                for (ProjectDeployment projectDeployment : projectDeployments(projectAgent.projectId(), environment)) {
                    List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = agentDeploymentWorkflows(
                        projectAgent.agent(), projectDeployment);

                    if (projectDeploymentWorkflows.isEmpty()) {
                        continue;
                    }

                    agentDeployments.add(
                        toAgentDeploymentDTO(
                            projectAgent.agent(), projectAgent.projectId(), projectDeployment,
                            projectDeploymentWorkflows));
                }
            }
        }

        return agentDeployments;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AGENT_VIEW')")
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public List<ChatAgentDTO> getWorkspaceChatAgents(long workspaceId, long environmentId) {
        Environment environment = environmentService.getEnvironment(environmentId);

        List<ChatAgentDTO> chatAgents = new ArrayList<>();

        for (ProjectAgent projectAgent : visibleAgents(workspaceId)) {
            AiAgent agent = projectAgent.agent();

            for (ProjectDeployment projectDeployment : projectDeployments(projectAgent.projectId(), environment)) {
                if (!projectDeployment.isEnabled()) {
                    continue;
                }

                chatAgents.addAll(toChatAgents(agent, projectDeployment));
            }
        }

        return chatAgents;
    }

    private List<ChatAgentDTO> toChatAgents(AiAgent agent, ProjectDeployment projectDeployment) {
        long projectDeploymentId = projectDeployment.getId();

        List<ChatAgentDTO> chatAgents = new ArrayList<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : agentDeploymentWorkflows(agent, projectDeployment)) {
            if (!projectDeploymentWorkflow.isEnabled()) {
                continue;
            }

            Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

            List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);

            if (!HostedChatTriggers.hasHostedChatTrigger(workflowTriggers)) {
                continue;
            }

            String workflowExecutionId = resolveStaticWebhookExecutionId(
                projectDeploymentId, workflow, workflowTriggers);

            if (workflowExecutionId == null) {
                continue;
            }

            String workflowLabel = workflow.getLabel();

            chatAgents.add(
                new ChatAgentDTO(
                    agent.getId(), agent.getName(), agent.getTitle(), projectDeploymentId, workflowExecutionId,
                    workflowLabel == null ? "Untitled Workflow" : workflowLabel));
        }

        return chatAgents;
    }

    private @Nullable String resolveStaticWebhookExecutionId(
        long projectDeploymentId, Workflow workflow, List<WorkflowTrigger> workflowTriggers) {

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

            TriggerDefinition triggerDefinition = triggerDefinitionService.getTriggerDefinition(
                workflowNodeType.name(), workflowNodeType.version(),
                Objects.requireNonNull(workflowNodeType.operation()));

            if (triggerDefinition.getType() == TriggerType.STATIC_WEBHOOK &&
                !Objects.equals(triggerDefinition.getName(), MANUAL_TRIGGER_NAME)) {

                ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflow.getId());

                WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
                    PlatformType.AUTOMATION, projectDeploymentId, projectWorkflow.getUuidAsString(),
                    workflowTrigger.getName());

                return workflowExecutionId.toString();
            }
        }

        return null;
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_UPDATED, data = {
        @AuditData(key = "aiAgentId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_EDIT')")
    public AiAgentDTO updateAgent(long id, String title, String description, String instructions) {
        AiAgent agent = agentService.getAgent(id);

        if (title != null) {
            agent.setTitle(title);
        }

        if (description != null) {
            agent.setDescription(description);
        }

        if (instructions != null) {
            agent.setInstructions(instructions);
        }

        AiAgent updatedAgent = agentService.update(agent);

        regenerateAndSaveWorkflow(updatedAgent);

        return toAgentDTO(updatedAgent);
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_UPDATED, data = {
        @AuditData(key = "aiAgentId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_EDIT')")
    public void updateAgentSettings(long id, Map<String, Object> settings) {
        if (settings != null && settings.containsKey(Respondents.RESPONDENTS)) {
            throw new ConfigurationException(
                "Who Can Answer is changed on its own, not together with the other settings.",
                AiAgentErrorType.RESPONDENTS_INVALID);
        }

        AiAgent agent = agentService.getAgent(id);

        if (settings != null) {
            validateConnectionInAgentWorkspace(agent, AiAgentSettingsUtils.getWebSearchConnectionId(settings));
        }

        Map<String, ?> savedSettings = agent.getSettings();
        Map<String, Object> updatedSettings = new LinkedHashMap<>(settings == null ? Map.of() : settings);

        if (savedSettings.containsKey(Respondents.RESPONDENTS)) {
            updatedSettings.put(Respondents.RESPONDENTS, savedSettings.get(Respondents.RESPONDENTS));
        }

        AiAgent updatedAgent = saveSettings(agent, updatedSettings);

        regenerateAndSaveWorkflow(updatedAgent);
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_UPDATED, data = {
        @AuditData(key = "aiAgentId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'AiAgent', 'AGENT_EDIT')")
    public void updateAgentRespondents(
        long id, List<Respondent> baseRespondents, List<Respondent> respondents) {

        AiAgent agent = agentService.getAgent(id);

        List<Respondent> savedRespondents = AiAgentSettingsUtils.getReadableRespondents(agent.getSettings());

        if (!isSameList(baseRespondents, savedRespondents)) {
            throw createRespondentsChangedException();
        }

        for (Respondent respondent : respondents) {
            if (respondent.place() != Place.BYTECHEF && !containsPerson(savedRespondents, respondent)) {
                throw new ConfigurationException(
                    "Who Can Answer takes only ByteChef accounts here.", AiAgentErrorType.RESPONDENTS_INVALID);
            }
        }

        Map<String, Object> updatedSettings = withRespondents(agent.getSettings(), respondents);

        validateRespondents(updatedSettings);

        AiAgent updatedAgent;

        try {
            updatedAgent = saveSettings(agent, updatedSettings);
        } catch (OptimisticLockingFailureException exception) {
            log.debug("The agent id={} was saved by another request in the meantime", id, exception);

            throw createRespondentsChangedException();
        }

        regenerateAndSaveWorkflow(updatedAgent);
    }

    private static ConfigurationException createRespondentsChangedException() {
        return new ConfigurationException(
            "The Who Can Answer list was changed in the meantime. Check the current list and make your change again.",
            AiAgentErrorType.RESPONDENTS_CHANGED);
    }

    private AiAgent saveSettings(AiAgent agent, Map<String, ?> settings) {
        Map<String, ?> previousSettings = agent.getSettings();

        Map<String, ?> updatedSettings = fetchReadableRespondents(settings)
            .<Map<String, ?>>map(respondents -> withRespondents(settings, respondents))
            .orElse(settings);

        agent.setSettings(updatedSettings);

        if (hasSameRespondents(previousSettings, updatedSettings)) {
            return agentService.update(agent);
        }

        return agentService.updateRespondents(
            agent, countRespondents(previousSettings), countRespondents(updatedSettings));
    }

    private static boolean hasSameRespondents(Map<String, ?> settings, Map<String, ?> otherSettings) {
        Optional<List<Respondent>> respondentsOptional = fetchReadableRespondents(settings);

        if (respondentsOptional.isPresent()) {
            return respondentsOptional.equals(fetchReadableRespondents(otherSettings));
        }

        return otherSettings.containsKey(Respondents.RESPONDENTS) &&
            Objects.equals(settings.get(Respondents.RESPONDENTS), otherSettings.get(Respondents.RESPONDENTS));
    }

    private static int countRespondents(Map<String, ?> settings) {
        return settings.get(Respondents.RESPONDENTS) instanceof Collection<?> entries ? entries.size() : 0;
    }

    private static boolean isSameList(List<Respondent> respondents, List<Respondent> otherRespondents) {
        if (respondents.size() != otherRespondents.size()) {
            return false;
        }

        for (int i = 0; i < respondents.size(); i++) {
            Respondent respondent = respondents.get(i);
            Respondent otherRespondent = otherRespondents.get(i);

            String name = StringUtils.trimToNull(respondent.name());
            String otherName = StringUtils.trimToNull(otherRespondent.name());

            if (respondent.place() != otherRespondent.place() ||
                !Objects.equals(respondent.id(), otherRespondent.id()) || !Objects.equals(name, otherName)) {

                return false;
            }
        }

        return true;
    }

    private static boolean containsPerson(List<Respondent> respondents, Respondent respondent) {
        return respondents.stream()
            .anyMatch(curRespondent -> curRespondent.place() == respondent.place() &&
                Objects.equals(curRespondent.id(), respondent.id()));
    }

    private static Optional<List<Respondent>> fetchReadableRespondents(Map<String, ?> settings) {
        try {
            Optional<List<Respondent>> respondentsOptional = AiAgentSettingsUtils.getRespondents(settings);

            return Optional.of(respondentsOptional.orElse(List.of()));
        } catch (ConfigurationException configurationException) {
            return Optional.empty();
        }
    }

    private static void validateRespondents(Map<String, ?> settings) {
        AiAgentSettingsUtils.getRespondents(settings);
    }

    private static Map<String, Object> withRespondents(Map<String, ?> settings, List<Respondent> respondents) {
        Map<String, Object> updatedSettings = new LinkedHashMap<>(settings);

        if (respondents.isEmpty()) {
            updatedSettings.remove(Respondents.RESPONDENTS);
        } else {
            Map<String, Object> parameters = Respondents.toContinueParameters(respondents, List.of());

            updatedSettings.put(Respondents.RESPONDENTS, parameters.get(Respondents.RESPONDENTS));
        }

        return updatedSettings;
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_CHANNEL_ADDED, data = {
        @AuditData(key = "aiAgentId", value = "#agentId"),
        @AuditData(key = "aiAgentChannelId", value = "#result?.id"),
        @AuditData(key = "channelType", value = "#channelType")
    })
    @PreAuthorize("hasPermission(#agentId, 'AiAgent', 'AGENT_EDIT')")
    public AiAgentChannel addAgentChannel(
        long agentId, String channelType, @Nullable Map<String, Object> parameters, @Nullable Long connectionId) {

        AiAgent agent = agentService.getAgent(agentId);

        validateChannelType(channelType);
        validateConnectionInAgentWorkspace(agent, connectionId);
        validateSchedule(agent, channelType, parameters);
        validateQuestionChannel(getAgentLabel(agent), channelType, parameters);

        List<AiAgentChannel> existingChannels = agentChannelService.getByAgentId(agentId);

        if (isPermanentChannelType(channelType)) {
            boolean alreadyPresent = existingChannels.stream()
                .anyMatch(channel -> channelType.equals(channel.getChannelType()));

            if (alreadyPresent) {
                throw new ConfigurationException(
                    "Agent " + agentId + " already has a '" + channelType + "' channel",
                    AiAgentErrorType.CHANNEL_ALREADY_PRESENT);
            }
        }

        AiAgentChannel channel = new AiAgentChannel(agentId, channelType);

        channel.setPosition(nextPosition(existingChannels, AiAgentChannel::getPosition));

        if (parameters != null) {
            channel.setParameters(parameters);
        }

        if (AiAgentChannelType.SCHEDULE.equals(channelType)) {
            channel.setConnectionId(resolveScheduleConnectionId(channel.getParameters(), connectionId, null));
        } else {
            channel.setConnectionId(connectionId);
        }

        AiAgentChannel savedChannel = agentChannelService.create(channel);

        regenerateAndSaveWorkflow(agent);

        return savedChannel;
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_CHANNEL_UPDATED, data = {
        @AuditData(key = "aiAgentChannelId", value = "#channelId")
    })
    @PreAuthorize("hasPermission(#channelId, 'AiAgentChannel', 'AGENT_EDIT')")
    public void updateAgentChannel(
        long channelId, @Nullable Map<String, Object> parameters, @Nullable Long connectionId) {
        AiAgentChannel channel = agentChannelService.getAgentChannel(channelId);
        AiAgent agent = agentService.getAgent(channel.getAgentId());

        validateConnectionInAgentWorkspace(agent, connectionId);
        validateSchedule(agent, channel.getChannelType(), parameters);
        validateQuestionChannel(getAgentLabel(agent), channel.getChannelType(), parameters);

        if (parameters != null) {
            channel.setParameters(parameters);
        }

        if (AiAgentChannelType.SCHEDULE.equals(channel.getChannelType())) {
            channel.setConnectionId(
                resolveScheduleConnectionId(channel.getParameters(), connectionId, channel.getConnectionId()));
        } else if (connectionId != null) {
            channel.setConnectionId(connectionId);
        }

        agentChannelService.update(channel);

        regenerateAndSaveWorkflow(agent);
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_CHANNEL_DELETED, data = {
        @AuditData(key = "aiAgentChannelId", value = "#channelId")
    })
    @PreAuthorize("hasPermission(#channelId, 'AiAgentChannel', 'AGENT_EDIT')")
    public void deleteAgentChannel(long channelId) {
        AiAgentChannel channel = agentChannelService.getAgentChannel(channelId);

        if (isPermanentChannelType(channel.getChannelType())) {
            throw new ConfigurationException(
                "Channel " + channelId + " of type '" + channel.getChannelType() + "' cannot be deleted",
                AiAgentErrorType.CHANNEL_NOT_DELETABLE);
        }

        AiAgent agent = agentService.getAgent(channel.getAgentId());

        agentChannelService.delete(channelId);

        regenerateAndSaveWorkflow(agent);
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_ELEMENT_ADDED, data = {
        @AuditData(key = "aiAgentId", value = "#agentId"),
        @AuditData(key = "aiAgentElementId", value = "#result?.id"),
        @AuditData(key = "kind", value = "#kind")
    })
    @PreAuthorize("hasPermission(#agentId, 'AiAgent', 'AGENT_EDIT')")
    public AiAgentElement addAgentElement(
        long agentId, String kind, @Nullable Long referenceId, @Nullable Map<String, Object> parameters,
        @Nullable Long connectionId) {

        if (!ELEMENT_KINDS.contains(kind)) {
            throw new IllegalArgumentException(
                "Unknown AI Agent element kind '" + kind + "'; use one of " +
                    String.join(", ", new TreeSet<>(ELEMENT_KINDS)));
        }

        AiAgent agent = agentService.getAgent(agentId);

        validateConnectionInAgentWorkspace(agent, connectionId);

        List<AiAgentElement> existingElements = agentElementService.getByAgentId(agentId);

        if (isSingletonKind(kind)) {
            boolean alreadyPresent = existingElements.stream()
                .anyMatch(element -> kind.equals(element.getKind()));

            if (alreadyPresent) {
                throw new ConfigurationException(
                    "Agent " + agentId + " already has a '" + kind + "' element",
                    AiAgentErrorType.ELEMENT_KIND_ALREADY_PRESENT);
            }
        }

        if (AiAgentElement.KIND_SUB_AGENT.equals(kind)) {
            validateSubAgentReference(agent, referenceId);
        }

        if (AiAgentElement.KIND_KNOWLEDGE_BASE.equals(kind)) {
            validateKnowledgeBaseInAgentWorkspace(agent, referenceId);
        }

        if (AiAgentElement.KIND_TOOL.equals(kind)) {
            validateTool(parameters, connectionId, true);
            validateMcpToolApproval(parameters, true);
        }

        if (AiAgentElement.KIND_MODEL.equals(kind)) {
            validateModel(parameters);
        }

        if (AiAgentElement.KIND_SKILL.equals(kind)) {
            validateSkillVersion(referenceId, parameters);
        }

        validateConnectionComponent(kind, parameters, connectionId);

        AiAgentElement element = new AiAgentElement(agentId, kind);

        element.setReferenceId(referenceId);

        if (parameters != null) {
            element.setParameters(
                fillUnsetToolInputs(kind, fillMcpToolPermissions(kind, parameters, connectionId)));
        }

        element.setConnectionId(connectionId);
        element.setPosition(nextPosition(existingElements, AiAgentElement::getPosition));

        AiAgentElement savedElement = agentElementService.create(element);

        regenerateAndSaveWorkflow(agent);

        return savedElement;
    }

    @Override
    @PreAuthorize("hasPermission(#elementId, 'AiAgentElement', 'AGENT_VIEW')")
    @Transactional(readOnly = true)
    public AiAgentElement getAgentElement(long elementId) {
        return agentElementService.getAgentElement(elementId);
    }

    @Override
    @PreAuthorize("hasPermission(#agentId, 'AiAgent', 'AGENT_EDIT') " +
        "and hasPermission(#connectionId, 'Connection', 'WORKFLOW_VIEW')")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<McpClientToolDTO> getAgentMcpClientTools(long agentId, long connectionId) {
        validateConnectionInAgentWorkspace(agentService.getAgent(agentId), connectionId);
        validateConnectionComponent(
            AiAgentElement.KIND_TOOL,
            Map.of(AiAgentConstants.TOOL_PARAM_COMPONENT_NAME, McpToolPermissions.MCP_CLIENT_COMPONENT_NAME),
            connectionId);

        return listMcpClientTools(connectionId);
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_ELEMENT_UPDATED, data = {
        @AuditData(key = "aiAgentElementId", value = "#elementId")
    })
    @PreAuthorize("hasPermission(#elementId, 'AiAgentElement', 'AGENT_EDIT')")
    public void updateAgentElement(
        long elementId, @Nullable Map<String, Object> parameters, @Nullable Long connectionId) {
        AiAgentElement element = agentElementService.getAgentElement(elementId);
        AiAgent agent = agentService.getAgent(element.getAgentId());

        validateConnectionInAgentWorkspace(agent, connectionId);

        Map<String, ?> effectiveParameters = parameters == null ? element.getParameters() : parameters;

        if (AiAgentElement.KIND_TOOL.equals(element.getKind()) && (parameters != null || connectionId != null)) {
            ComponentDefinition componentDefinition = validateTool(
                effectiveParameters, connectionId, parameters != null);

            if (componentDefinition.getConnection() == null) {
                element.setConnectionId(null);
            }

            if (parameters != null) {
                validateMcpToolApproval(parameters, false);
            }
        }

        if (AiAgentElement.KIND_MODEL.equals(element.getKind()) &&
            !isSameModel(element.getParameters(), effectiveParameters)) {

            validateModel(effectiveParameters);
        }

        if (AiAgentElement.KIND_SKILL.equals(element.getKind())) {
            validateSkillVersion(element.getReferenceId(), parameters);
        }

        if (parameters != null || connectionId != null) {
            validateConnectionComponent(
                element.getKind(), effectiveParameters,
                connectionId == null ? element.getConnectionId() : connectionId);
        }

        if (parameters != null) {
            element.setParameters(fillUnsetToolInputs(element.getKind(), parameters));
        }

        if (connectionId != null) {
            element.setConnectionId(connectionId);
        }

        agentElementService.update(element);

        regenerateAndSaveWorkflow(agent);
    }

    @Override
    @Audited(event = AiAgentAuditEvents.AI_AGENT_ELEMENT_DELETED, data = {
        @AuditData(key = "aiAgentElementId", value = "#elementId")
    })
    @PreAuthorize("hasPermission(#elementId, 'AiAgentElement', 'AGENT_EDIT')")
    public void deleteAgentElement(long elementId) {
        AiAgentElement element = agentElementService.getAgentElement(elementId);
        AiAgent agent = agentService.getAgent(element.getAgentId());

        agentElementService.delete(elementId);

        regenerateAndSaveWorkflow(agent);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public boolean isProjectPublishable(long projectId) {
        for (AiAgent agent : agentService.getProjectAgents(projectId)) {
            try {
                validateForPublish(agent, projectId);
            } catch (ConfigurationException configurationException) {
                return false;
            }
        }

        return true;
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_EDIT')")
    public void prepareProjectPublish(long projectId) {
        Project project = projectService.getProject(projectId);

        for (AiAgent agent : agentService.getProjectAgents(projectId)) {
            validateForPublish(agent, projectId);

            regenerateAndSaveWorkflow(agent, projectId);

            agentVersionService.save(
                projectId, project.getLastProjectVersion(), agent.getProjectWorkflowUuid(),
                JsonUtils.write(toExportedAgent(agent, true)));
        }
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_EDIT')")
    public void restoreProjectAgent(long projectId, int projectVersion, UUID projectWorkflowUuid) {
        Project project = projectService.getProject(projectId);

        Optional<AiAgentVersion> agentVersionOptional = agentVersionService.fetchAgentVersion(
            projectWorkflowUuid, projectVersion);

        AiAgentVersion agentVersion = agentVersionOptional
            .filter(curAgentVersion -> curAgentVersion.getProjectId() == projectId)
            .orElseThrow(() -> new ConfigurationException(
                "Agent workflow %s has no saved agent in project %s version %s".formatted(
                    projectWorkflowUuid, projectId, projectVersion),
                AiAgentErrorType.AGENT_VERSION_NOT_FOUND));

        Map<String, ?> snapshot = JsonUtils.readMap(agentVersion.getDefinition());

        Optional<AiAgent> projectAgent = agentService.getProjectAgents(projectId)
            .stream()
            .filter(agent -> projectWorkflowUuid.equals(agent.getProjectWorkflowUuid()))
            .findFirst();

        AiAgent restoredAgent = restoreAgentFields(
            projectAgent.orElseGet(() -> recreateAgent(project, projectWorkflowUuid, snapshot)), snapshot);

        restoreChannels(restoredAgent.getId(), exportedList(snapshot.get(EXPORT_CHANNELS)));
        restoreElements(restoredAgent, exportedList(snapshot.get(EXPORT_ELEMENTS)));

        regenerateAndSaveWorkflow(agentService.getAgent(restoredAgent.getId()), projectId);
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_EDIT')")
    public void restoreProjectAgents(long projectId, int projectVersion) {
        Project project = projectService.getProject(projectId);

        Map<UUID, AiAgent> projectAgents = new LinkedHashMap<>();

        for (AiAgent projectAgent : agentService.getProjectAgents(projectId)) {
            projectAgents.put(projectAgent.getProjectWorkflowUuid(), projectAgent);
        }

        Map<AiAgent, Map<String, ?>> restoredAgents = new LinkedHashMap<>();

        for (AiAgentVersion agentVersion : agentVersionService.getProjectAgentVersions(projectId, projectVersion)) {
            Map<String, ?> snapshot = JsonUtils.readMap(agentVersion.getDefinition());

            AiAgent agent = projectAgents.remove(agentVersion.getProjectWorkflowUuid());

            if (agent == null) {
                agent = recreateAgent(project, agentVersion.getProjectWorkflowUuid(), snapshot);
            }

            restoredAgents.put(restoreAgentFields(agent, snapshot), snapshot);
        }

        for (Map.Entry<AiAgent, Map<String, ?>> restoredAgent : restoredAgents.entrySet()) {
            long agentId = restoredAgent.getKey()
                .getId();
            Map<String, ?> snapshot = restoredAgent.getValue();

            restoreChannels(agentId, exportedList(snapshot.get(EXPORT_CHANNELS)));
            restoreElements(restoredAgent.getKey(), exportedList(snapshot.get(EXPORT_ELEMENTS)));
        }

        for (AiAgent projectAgent : projectAgents.values()) {
            for (AiAgentElement element : agentElementService.getByAgentId(projectAgent.getId())) {
                if (AiAgentElement.KIND_SUB_AGENT.equals(element.getKind())) {
                    agentElementService.delete(element.getId());
                }
            }
        }

        for (AiAgent projectAgent : projectAgents.values()) {
            deleteDraftAgent(projectAgent, projectId, project.getLastProjectVersion());
        }

        for (AiAgent restoredAgent : restoredAgents.keySet()) {
            regenerateAndSaveWorkflow(agentService.getAgent(restoredAgent.getId()), projectId);
        }
    }

    private void deleteDraftAgent(AiAgent agent, long projectId, int draftProjectVersion) {
        List<AiAgent> referencingAgents = agentService.getSubAgentReferencingAgents(agent.getId());

        if (!referencingAgents.isEmpty()) {
            throw new ConfigurationException(
                "Agent " + agent.getId() + " cannot be removed while it is referenced as a sub-agent",
                AiAgentErrorType.AGENT_REFERENCED_AS_SUB_AGENT);
        }

        Optional<ProjectWorkflow> draftProjectWorkflow = projectWorkflowService.fetchProjectWorkflow(
            projectId, draftProjectVersion, String.valueOf(agent.getProjectWorkflowUuid()));

        agentService.delete(agent.getId());

        if (draftProjectWorkflow.isEmpty()) {
            return;
        }

        ProjectWorkflow projectWorkflow = draftProjectWorkflow.get();

        String workflowId = projectWorkflow.getWorkflowId();

        projectWorkflowService.delete(List.of(Objects.requireNonNull(projectWorkflow.getId())));

        for (WorkflowPreDeleteListener workflowPreDeleteListener : workflowPreDeleteListeners) {
            workflowPreDeleteListener.onWorkflowPreDelete(workflowId);
        }

        workflowTestConfigurationService.delete(workflowId);

        workflowService.delete(workflowId);
    }

    private AiAgent restoreAgentFields(AiAgent agent, Map<String, ?> snapshot) {
        agent.setTitle(Objects.requireNonNull(exportedString(snapshot, EXPORT_TITLE), "title"));
        agent.setDescription(exportedString(snapshot, EXPORT_DESCRIPTION));
        agent.setInstructions(exportedString(snapshot, EXPORT_INSTRUCTIONS));

        return saveSettings(agent, exportedMap(snapshot.get(EXPORT_SETTINGS)));
    }

    private AiAgent recreateAgent(Project project, UUID projectWorkflowUuid, Map<String, ?> snapshot) {
        long workspaceId = Objects.requireNonNull(project.getWorkspaceId(), "workspaceId");
        String name = uniqueName(
            Objects.requireNonNull(exportedString(snapshot, EXPORT_NAME), "name"), workspaceId);
        String uuid = exportedString(snapshot, SNAPSHOT_UUID);

        AiAgent agent = new AiAgent();

        agent.setName(name);
        agent.setTitle(Objects.requireNonNull(exportedString(snapshot, EXPORT_TITLE), "title"));
        agent.setWorkspaceId(workspaceId);
        agent.setUuid(uuid == null ? UUID.randomUUID() : UUID.fromString(uuid));
        agent.setProjectWorkflowUuid(projectWorkflowUuid);

        Workflow workflow = workflowService.create(
            JsonUtils.write(Map.of("label", name, "tasks", List.of())), Workflow.Format.JSON,
            Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(
            project.getId(), project.getLastProjectVersion(), workflow.getId(), projectWorkflowUuid,
            ProjectWorkflowType.AI_AGENT);

        return agentService.create(agent);
    }

    private void restoreChannels(long agentId, List<Map<String, ?>> snapshotChannels) {
        List<AiAgentChannel> existingChannels = agentChannelService.getByAgentId(agentId);
        Map<Map<String, ?>, AiAgentChannel> sameNodeNameChannels = matchSameNodeNameChannels(
            snapshotChannels, existingChannels);

        for (AiAgentChannel existingChannel : existingChannels) {
            if (!sameNodeNameChannels.containsValue(existingChannel)
                && !isPermanentChannelType(existingChannel.getChannelType())) {

                agentChannelService.delete(existingChannel.getId());
            }
        }

        for (Map<String, ?> snapshotChannel : snapshotChannels) {
            String channelType = exportedString(snapshotChannel, EXPORT_CHANNEL_TYPE);

            if (channelType == null || !isKnownChannelType(channelType)) {
                continue;
            }

            AiAgentChannel channel = sameNodeNameChannels.getOrDefault(
                snapshotChannel, new AiAgentChannel(agentId, channelType));

            channel.setNodeName(exportedString(snapshotChannel, EXPORT_NODE_NAME));
            channel.setConnectionId(exportedLong(snapshotChannel, SNAPSHOT_CONNECTION_ID));
            channel.setParameters(exportedMap(snapshotChannel.get(EXPORT_PARAMETERS)));
            channel.setPosition(exportedPosition(snapshotChannel));

            if (channel.getId() == null) {
                agentChannelService.create(channel);
            } else {
                agentChannelService.update(channel);
            }
        }
    }

    private Optional<AiAgent> fetchSnapshotSubAgent(Map<String, ?> snapshotElement, @Nullable Long referenceId) {
        String referenceUuid = exportedString(snapshotElement, SNAPSHOT_REFERENCE_UUID);

        if (referenceUuid != null) {
            return agentService.fetchAgentByUuid(UUID.fromString(referenceUuid));
        }

        return referenceId == null ? Optional.empty() : agentService.fetchAgent(referenceId);
    }

    private void restoreElements(
        AiAgent agent, List<Map<String, ?>> snapshotElements) {

        long agentId = agent.getId();

        List<AiAgentElement> existingElements = agentElementService.getByAgentId(agentId);

        Map<Map<String, ?>, AiAgentElement> sameNodeNameElements = matchSameNodeNameElements(
            snapshotElements, existingElements);

        Map<String, List<AiAgentElement>> unnamedElementsByKind = existingElements.stream()
            .filter(element -> element.getNodeName() == null)
            .collect(
                Collectors.groupingBy(
                    AiAgentElement::getKind, LinkedHashMap::new, Collectors.toCollection(ArrayList::new)));

        for (AiAgentElement existingElement : existingElements) {
            if (existingElement.getNodeName() != null && !sameNodeNameElements.containsValue(existingElement)) {
                agentElementService.delete(existingElement.getId());
            }
        }

        for (Map<String, ?> snapshotElement : snapshotElements) {
            String kind = exportedString(snapshotElement, EXPORT_KIND);

            if (kind == null) {
                continue;
            }

            Long referenceId = exportedLong(snapshotElement, SNAPSHOT_REFERENCE_ID);

            if (AiAgentElement.KIND_SUB_AGENT.equals(kind)) {
                Optional<AiAgent> snapshotSubAgent = fetchSnapshotSubAgent(snapshotElement, referenceId);

                Optional<AiAgent> subAgent = snapshotSubAgent
                    .filter(curSubAgent -> !Objects.equals(curSubAgent.getId(), agentId))
                    .filter(curSubAgent -> Objects.equals(curSubAgent.getWorkspaceId(), agent.getWorkspaceId()));

                if (subAgent.isEmpty()) {
                    continue;
                }

                referenceId = subAgent.get()
                    .getId();
            }

            List<AiAgentElement> unnamedElements = unnamedElementsByKind.getOrDefault(kind, new ArrayList<>());

            AiAgentElement element = sameNodeNameElements.get(snapshotElement);

            if (element == null) {
                element = unnamedElements.isEmpty()
                    ? new AiAgentElement(agentId, kind) : unnamedElements.removeFirst();
            }

            element.setNodeName(exportedString(snapshotElement, EXPORT_NODE_NAME));
            element.setConnectionId(exportedLong(snapshotElement, SNAPSHOT_CONNECTION_ID));
            element.setParameters(exportedMap(snapshotElement.get(EXPORT_PARAMETERS)));
            element.setPosition(exportedPosition(snapshotElement));
            element.setReferenceId(referenceId);

            if (element.getId() == null) {
                agentElementService.create(element);
            } else {
                agentElementService.update(element);
            }
        }

        for (List<AiAgentElement> unmatchedElements : unnamedElementsByKind.values()) {
            for (AiAgentElement unmatchedElement : unmatchedElements) {
                agentElementService.delete(unmatchedElement.getId());
            }
        }
    }

    @Override
    @PreAuthorize("hasPermission(#agentId, 'AiAgent', 'AGENT_VIEW')")
    @Transactional(readOnly = true)
    public String getDraftWorkflowId(long agentId) {
        AiAgent agent = agentService.getAgent(agentId);
        Project project = projectService.getProject(agentService.getProjectId(agent));

        return getVersionWorkflowId(agent, project.getId(), project.getLastProjectVersion());
    }

    private void validateForPublish(AiAgent agent, long projectId) {
        List<AiAgentElement> elements = agentElementService.getByAgentId(agent.getId());

        long modelCount = elements.stream()
            .filter(element -> AiAgentElement.KIND_MODEL.equals(element.getKind()))
            .count();

        if (modelCount != 1) {
            throw new ConfigurationException(
                modelCount == 0
                    ? "Agent '%s' has no model selected.".formatted(getAgentLabel(agent))
                    : "Agent '%s' has %d models; select exactly one.".formatted(getAgentLabel(agent), modelCount),
                AiAgentErrorType.MODEL_MISSING);
        }

        for (AiAgentChannel channel : agentChannelService.getByAgentId(agent.getId())) {
            ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve(channel.getChannelType())
                .orElseThrow(() -> new ConfigurationException(
                    "Agent '%s' has a channel of unknown type '%s'.".formatted(
                        getAgentLabel(agent), channel.getChannelType()),
                    AiAgentErrorType.UNKNOWN_CHANNEL_TYPE));

            if (resolvedAgentChannel.connectionRequired() && channel.getConnectionId() == null) {
                throw new ConfigurationException(
                    "Agent '%s' has a '%s' channel with no connection selected.".formatted(
                        getAgentLabel(agent), channel.getChannelType()),
                    AiAgentErrorType.CHANNEL_CONNECTION_MISSING);
            }

            validateRequiredChannelParameters(agent, channel, resolvedAgentChannel);
            validateSchedule(agent, channel.getChannelType(), channel.getParameters());
            validateQuestionChannelForPublish(agent, channel);
        }

        for (AiAgentElement element : elements) {
            if (!AiAgentElement.KIND_SUB_AGENT.equals(element.getKind())) {
                continue;
            }

            Long referenceId = Objects.requireNonNull(
                element.getReferenceId(), "SUB_AGENT element referenceId");

            AiAgent targetAgent = agentService.getAgent(referenceId);
            long targetProjectId = agentService.getProjectId(targetAgent);

            if (targetProjectId == projectId) {
                continue;
            }

            Project targetProject = projectService.getProject(targetProjectId);

            boolean targetHasPublishedVersion = targetProject.getProjectVersions()
                .stream()
                .anyMatch(projectVersion -> projectVersion.getStatus() == Status.PUBLISHED);

            if (!targetHasPublishedVersion) {
                throw new ConfigurationException(
                    "Agent '%s' uses sub-agent '%s', whose project has no published version.".formatted(
                        getAgentLabel(agent), getAgentLabel(targetAgent)),
                    AiAgentErrorType.SUB_AGENT_NOT_PUBLISHED);
            }
        }

        Map<String, ?> settings = agent.getSettings();

        if (AiAgentSettingsUtils.isConnectionBackedWebSearchEnabled(settings)
            && AiAgentSettingsUtils.getWebSearchConnectionId(settings) == null) {
            throw new ConfigurationException(
                "Agent '%s' has web search enabled but no web search connection selected.".formatted(
                    getAgentLabel(agent)),
                AiAgentErrorType.BUILT_IN_TOOL_CONNECTION_MISSING);
        }

        if (AiAgentSettingsUtils.isNativeWebSearchEnabled(settings)) {
            validateNativeWebSearchSupported(agent, elements);
        }

        if (AiAgentSettingsUtils.isThinkingEnabled(settings)) {
            validateThinkingSupported(agent, elements);
        }

        validateRespondentsForPublish(agent);
    }

    private void validateRespondentsForPublish(AiAgent agent) {
        List<Respondent> respondents = AiAgentSettingsUtils.getRespondents(agent.getSettings())
            .orElse(List.of());

        if (!canSomebodyAnswer(agent, respondents)) {
            throw new ConfigurationException(
                "Agent '%s' has nobody on its Who Can Answer list who can answer. Add the email of an active ByteChef account."
                    .formatted(getAgentLabel(agent)),
                AiAgentErrorType.NO_RESPONDENT_CAN_ANSWER);
        }
    }

    private boolean canSomebodyAnswer(AiAgent agent, List<Respondent> respondents) {
        if (respondents.isEmpty()) {
            return true;
        }

        List<Respondent> otherPlaceRespondents = new ArrayList<>();

        for (Respondent respondent : respondents) {
            if (respondent.place() != Place.BYTECHEF) {
                otherPlaceRespondents.add(respondent);
            } else if (hasActiveAccount(respondent)) {
                return true;
            }
        }

        return Respondents.canAnswerAfterDelivery(otherPlaceRespondents, getApprovalComponentNames(agent));
    }

    private List<String> getApprovalComponentNames(AiAgent agent) {
        List<String> componentNames = new ArrayList<>();

        for (AiAgentChannel channel : agentChannelService.getByAgentId(agent.getId())) {
            agentChannelResolver.resolve(channel.getChannelType())
                .map(ResolvedAgentChannel::approvalDelivery)
                .map(ApprovalDelivery::componentName)
                .ifPresent(componentNames::add);
        }

        return componentNames;
    }

    private void validateNativeWebSearchSupported(AiAgent agent, List<AiAgentElement> elements) {
        String provider = getModelProvider(elements);

        if (!AiAgentConstants.NATIVE_WEB_SEARCH_MODEL_PROVIDERS.contains(provider)) {
            throw new ConfigurationException(
                "Agent '" + getAgentLabel(agent) + "' uses native web search, which model provider '" + provider
                    + "' does not support; supported providers: "
                    + AiAgentConstants.NATIVE_WEB_SEARCH_MODEL_PROVIDERS,
                AiAgentErrorType.NATIVE_WEB_SEARCH_UNSUPPORTED);
        }
    }

    private void validateThinkingSupported(AiAgent agent, List<AiAgentElement> elements) {
        String provider = getModelProvider(elements);

        if (!AiAgentConstants.THINKING_MODEL_PROVIDERS.contains(provider)) {
            throw new ConfigurationException(
                "Agent '" + getAgentLabel(agent) + "' uses thinking, which model provider '" + provider
                    + "' does not support; supported providers: " + AiAgentConstants.THINKING_MODEL_PROVIDERS,
                AiAgentErrorType.THINKING_UNSUPPORTED);
        }
    }

    private static String getAgentLabel(AiAgent agent) {
        String title = agent.getTitle();

        return StringUtils.isBlank(title) ? agent.getName() : title;
    }

    private static String getModelProvider(List<AiAgentElement> elements) {
        AiAgentElement modelElement = elements.stream()
            .filter(element -> AiAgentElement.KIND_MODEL.equals(element.getKind()))
            .findFirst()
            .orElseThrow();

        return MapUtils.getString(modelElement.getParameters(), "provider", "");
    }

    private void validateSchedule(AiAgent agent, String channelType, @Nullable Map<String, ?> parameters) {
        validateSchedule(getAgentLabel(agent), channelType, parameters);
    }

    private void validateSchedule(String agentLabel, String channelType, @Nullable Map<String, ?> parameters) {
        if (parameters != null && AiAgentChannelType.SCHEDULE.equals(channelType)) {
            AiAgentScheduleUtils.validateSchedule(agentLabel, parameters, triggerScheduler);
        }
    }

    private ComponentDefinition validateQuestionChannel(String agentLabel, Map<String, ?> questionChannel) {
        Object parameters = questionChannel.get(AiAgentConstants.QUESTION_CHANNEL_PARAMETERS);

        if (!(questionChannel.get(AiAgentConstants.QUESTION_CHANNEL_COMPONENT_NAME) instanceof String componentName)
            || componentName.isBlank()
            || !(questionChannel.get(
                AiAgentConstants.QUESTION_CHANNEL_CLUSTER_ELEMENT_NAME) instanceof String clusterElementName)
            || clusterElementName.isBlank()
            || !(questionChannel.get(AiAgentConstants.QUESTION_CHANNEL_COMPONENT_VERSION) instanceof Number number)
            || (parameters != null && !(parameters instanceof Map))) {

            throw new ConfigurationException(
                ("Agent '%s' has a schedule whose questionChannel is incomplete; it needs componentName, " +
                    "componentVersion and clusterElementName, and parameters as an object.").formatted(agentLabel),
                AiAgentErrorType.QUESTION_CHANNEL_INVALID);
        }

        if (CHAT_COMPONENT_NAME.equals(componentName)) {
            throw new ConfigurationException(
                ("Agent '%s' has a schedule that asks its questions in the chat, but nobody chats with a " +
                    "scheduled run; choose another channel.").formatted(agentLabel),
                AiAgentErrorType.QUESTION_CHANNEL_INVALID);
        }

        int componentVersion = number.intValue();

        Optional<ComponentDefinition> componentDefinitionOptional =
            componentDefinitionService.fetchComponentDefinition(componentName, componentVersion);

        Optional<ClusterElementDefinition> approvalChannelOptional = componentDefinitionOptional.flatMap(
            componentDefinition -> fetchApprovalChannel(componentDefinition, clusterElementName));

        if (approvalChannelOptional.isEmpty()) {
            throw new ConfigurationException(
                "Agent '%s' has a schedule that asks its questions in '%s' of component '%s' v%d, which is no channel."
                    .formatted(agentLabel, clusterElementName, componentName, componentVersion),
                AiAgentErrorType.QUESTION_CHANNEL_INVALID);
        }

        return componentDefinitionOptional.get();
    }

    private static Optional<ClusterElementDefinition> fetchApprovalChannel(
        ComponentDefinition componentDefinition, String clusterElementName) {

        List<ClusterElementDefinition> clusterElementDefinitions = componentDefinition.getClusterElements();

        return clusterElementDefinitions.stream()
            .filter(clusterElementDefinition -> clusterElementName.equals(clusterElementDefinition.getName()))
            .filter(clusterElementDefinition -> ApprovalChannelFunction.APPROVAL_CHANNELS.equals(
                clusterElementDefinition.getType()))
            .findFirst();
    }

    private void validateQuestionChannel(String agentLabel, String channelType, @Nullable Map<String, ?> parameters) {
        Map<String, ?> questionChannel = getQuestionChannel(channelType, parameters);

        if (questionChannel != null) {
            validateQuestionChannel(agentLabel, questionChannel);
        }
    }

    private void validateQuestionChannelForPublish(AiAgent agent, AiAgentChannel channel) {
        if (!AiAgentSettingsUtils.isAskUserQuestionEnabled(agent.getSettings())) {
            return;
        }

        Map<String, ?> questionChannel = getQuestionChannel(channel.getChannelType(), channel.getParameters());

        if (questionChannel == null) {
            return;
        }

        ComponentDefinition componentDefinition = validateQuestionChannel(getAgentLabel(agent), questionChannel);

        if (componentDefinition.getConnection() != null && channel.getConnectionId() == null) {
            throw new ConfigurationException(
                "Agent '%s' has a schedule that asks its questions in '%s', but no connection is selected.".formatted(
                    getAgentLabel(agent), componentDefinition.getName()),
                AiAgentErrorType.CHANNEL_CONNECTION_MISSING);
        }

        validateRequiredQuestionChannelParameters(agent, questionChannel, componentDefinition);
    }

    private static void validateRequiredQuestionChannelParameters(
        AiAgent agent, Map<String, ?> questionChannel, ComponentDefinition componentDefinition) {

        Map<String, ?> parameters = MapUtils.getMap(
            questionChannel, AiAgentConstants.QUESTION_CHANNEL_PARAMETERS, Map.of());
        String clusterElementName = MapUtils.getRequiredString(
            questionChannel, AiAgentConstants.QUESTION_CHANNEL_CLUSTER_ELEMENT_NAME);

        List<? extends Property> properties = fetchApprovalChannel(componentDefinition, clusterElementName)
            .map(ClusterElementDefinition::getProperties)
            .orElse(List.of());

        for (Property property : properties) {
            if (!property.getRequired() || StringUtils.isNotBlank(property.getDisplayCondition())) {
                continue;
            }

            if (ObjectUtils.isEmpty(parameters.get(property.getName()))) {
                throw createChannelParameterMissingException(
                    agent, "schedule that asks its questions in '" + componentDefinition.getName() + "'",
                    property.getName(), "the channel requires");
            }
        }
    }

    private @Nullable Long resolveScheduleConnectionId(
        Map<String, ?> parameters, @Nullable Long connectionId, @Nullable Long storedConnectionId) {

        Map<String, ?> questionChannel = getQuestionChannel(AiAgentChannelType.SCHEDULE, parameters);
        String componentName = questionChannel == null
            ? null : (String) questionChannel.get(AiAgentConstants.QUESTION_CHANNEL_COMPONENT_NAME);

        if (connectionId == null) {
            if (storedConnectionId == null || componentName == null) {
                return null;
            }

            return connectionService.fetchConnection(storedConnectionId)
                .filter(connection -> componentName.equals(connection.getComponentName()))
                .map(connection -> storedConnectionId)
                .orElse(null);
        }

        if (componentName == null) {
            throw new ConfigurationException(
                "A schedule uses a connection only to ask its questions; set parameters.questionChannel or leave " +
                    "connectionId out.",
                AiAgentErrorType.QUESTION_CHANNEL_INVALID);
        }

        Connection connection = connectionService.getConnection(connectionId);

        String connectionComponentName = connection.getComponentName();

        if (!componentName.equals(connectionComponentName)) {
            throw new ConfigurationException(
                ("Connection %d is a '%s' connection, but the schedule asks its questions in '%s'. Use a connection " +
                    "to '%s'; find one with listConnections (listConnectionsForComponent in the Copilot) or create " +
                    "it first.").formatted(connectionId, connectionComponentName, componentName, componentName),
                AiAgentErrorType.CONNECTION_COMPONENT_MISMATCH);
        }

        return connectionId;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> getQuestionChannel(
        String channelType, @Nullable Map<String, ?> parameters) {

        if (parameters == null || !AiAgentChannelType.SCHEDULE.equals(channelType)) {
            return null;
        }

        Object questionChannel = parameters.get(AiAgentConstants.SCHEDULE_QUESTION_CHANNEL_PARAM);

        if (questionChannel == null) {
            return null;
        }

        if (!(questionChannel instanceof Map<?, ?> map)) {
            throw new ConfigurationException(
                "A schedule's questionChannel must be an object", AiAgentErrorType.QUESTION_CHANNEL_INVALID);
        }

        return (Map<String, ?>) map;
    }

    private static void validateRequiredChannelParameters(
        AiAgent agent, AiAgentChannel channel, ResolvedAgentChannel resolvedAgentChannel) {

        Set<String> requiredReplyPropertyNames = resolvedAgentChannel.requiredReplyPropertyNames();

        if (requiredReplyPropertyNames.isEmpty()) {
            return;
        }

        Map<String, ?> parameters = channel.getParameters();
        ResolvedAgentChannel.Binding binding = resolvedAgentChannel.binding();
        Map<String, String> replyChannelParameters = binding.replyChannelParameters();

        for (Map.Entry<String, String> entry : replyChannelParameters.entrySet()) {
            if (!requiredReplyPropertyNames.contains(entry.getValue())) {
                continue;
            }

            if (parameters.get(entry.getKey()) == null) {
                throw createChannelParameterMissingException(
                    agent, "'" + channel.getChannelType() + "' channel", entry.getKey(),
                    "supplies the reply action's required property '" + entry.getValue() + "'");
            }
        }
    }

    private static ConfigurationException createChannelParameterMissingException(
        AiAgent agent, String channelLabel, String parameterName, String parameterUse) {

        return new ConfigurationException(
            "Agent '%s' has a %s without parameter '%s' set, which %s.".formatted(
                getAgentLabel(agent), channelLabel, parameterName, parameterUse),
            AiAgentErrorType.CHANNEL_PARAMETER_MISSING);
    }

    private void regenerateAndSaveWorkflow(AiAgent agent) {
        regenerateAndSaveWorkflow(agent, agentService.getProjectId(agent));
    }

    private void regenerateAndSaveWorkflow(AiAgent agent, long projectId) {
        Project project = projectService.getProject(projectId);
        String workflowId = getVersionWorkflowId(agent, projectId, project.getLastProjectVersion());
        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<AiAgentChannel> channels = agentChannelService.getByAgentId(agent.getId());
        List<AiAgentElement> elements = agentElementService.getByAgentId(agent.getId());

        String definition = AiAgentWorkflowUtils.generate(
            agent, channels, elements, this::resolveSubAgentRef, resolveCreatorUserId(agent),
            resolveChannels(channels), this::resolveTool);

        workflowService.update(workflowId, definition, workflow.getVersion());

        syncTestConnections(agent, workflowId, channels, elements);
    }

    private ResolvedTool resolveTool(String componentName, int componentVersion, String clusterElementName) {
        Optional<ComponentDefinition> componentDefinitionOptional =
            componentDefinitionService.fetchComponentDefinition(componentName, componentVersion);

        if (componentDefinitionOptional.isEmpty()) {
            log.warn(
                "Component {} v{} is not available, the inputs of its tool {} are left as they are", componentName,
                componentVersion, clusterElementName);

            return ResolvedTool.UNRESOLVED;
        }

        ComponentDefinition componentDefinition = componentDefinitionOptional.get();

        boolean connection = componentDefinition.getConnection() != null;

        for (ClusterElementDefinition clusterElementDefinition : componentDefinition.getClusterElements()) {
            if (clusterElementName.equals(clusterElementDefinition.getName())
                && BaseToolFunction.TOOLS.equals(clusterElementDefinition.getType())) {

                return new ResolvedTool(
                    clusterElementDefinition.isToolsProvider() ? List.of() : clusterElementDefinition.getProperties(),
                    connection);
            }
        }

        log.warn(
            "Component {} v{} has no tool {}, the inputs of the tool are left as they are", componentName,
            componentVersion, clusterElementName);

        return new ResolvedTool(List.of(), connection);
    }

    private void syncTestConnections(
        AiAgent agent, String workflowId, List<AiAgentChannel> channels, List<AiAgentElement> elements) {

        Map<Long, Long> channelConnectionIds = channels.stream()
            .filter(channel -> channel.getConnectionId() != null)
            .collect(Collectors.toMap(AiAgentChannel::getId, AiAgentChannel::getConnectionId));

        Map<Long, Long> elementConnectionIds = elements.stream()
            .filter(element -> element.getConnectionId() != null)
            .collect(Collectors.toMap(AiAgentElement::getId, AiAgentElement::getConnectionId));

        Long webSearchConnectionId = AiAgentSettingsUtils.getWebSearchConnectionId(agent.getSettings());

        Map<AiAgentWorkflowUtils.ConnectionRef, Long> connectionIds = new LinkedHashMap<>();

        for (AiAgentWorkflowUtils.ConnectionRef connectionRef : AiAgentWorkflowUtils.buildConnectionRefs(
            agent, channels, elements, resolveChannels(channels))) {

            Long connectionId = switch (connectionRef.ownerKind()) {
                case CHANNEL -> channelConnectionIds.get(connectionRef.ownerId());
                case ELEMENT -> elementConnectionIds.get(connectionRef.ownerId());
                case AGENT_SETTINGS -> webSearchConnectionId;
            };

            if (connectionId != null) {
                connectionIds.put(connectionRef, connectionId);
            }
        }

        Set<String> connectedNodeKeys = connectionIds.keySet()
            .stream()
            .map(connectionRef -> connectionRef.workflowNodeName() + "/" + connectionRef.workflowConnectionKey())
            .collect(Collectors.toSet());

        for (WorkflowTestConfiguration workflowTestConfiguration : workflowTestConfigurationService
            .getWorkflowTestConfigurations(workflowId)) {

            for (WorkflowTestConfigurationConnection workflowTestConfigurationConnection : List.copyOf(
                workflowTestConfiguration.getConnections())) {

                String workflowNodeName = workflowTestConfigurationConnection.getWorkflowNodeName();
                String workflowConnectionKey = workflowTestConfigurationConnection.getWorkflowConnectionKey();

                if (!connectedNodeKeys.contains(workflowNodeName + "/" + workflowConnectionKey)) {
                    workflowTestConfigurationService.deleteWorkflowTestConfigurationConnection(
                        workflowId, workflowNodeName, workflowConnectionKey,
                        workflowTestConfiguration.getEnvironmentId());
                }
            }
        }

        for (Map.Entry<AiAgentWorkflowUtils.ConnectionRef, Long> entry : connectionIds.entrySet()) {
            AiAgentWorkflowUtils.ConnectionRef connectionRef = entry.getKey();

            for (Environment environment : Environment.values()) {
                workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
                    workflowId, connectionRef.workflowNodeName(), connectionRef.workflowConnectionKey(),
                    entry.getValue(), connectionRef.trigger(), environment.ordinal());
            }
        }
    }

    private void validateKnowledgeBaseInAgentWorkspace(AiAgent agent, @Nullable Long knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            throw new IllegalArgumentException("KNOWLEDGE_BASE element requires a referenceId");
        }

        Project project = projectService.getProject(agentService.getProjectId(agent));

        WorkspaceKnowledgeBaseService workspaceKnowledgeBaseService =
            workspaceKnowledgeBaseServiceProvider.getIfAvailable();

        boolean inWorkspace = workspaceKnowledgeBaseService != null &&
            workspaceKnowledgeBaseService.getWorkspaceKnowledgeBases(project.getWorkspaceId())
                .stream()
                .anyMatch(workspaceKnowledgeBase -> Objects.equals(
                    workspaceKnowledgeBase.getKnowledgeBaseId(), knowledgeBaseId));

        if (!inWorkspace) {
            throw new ConfigurationException(
                "Knowledge base " + knowledgeBaseId + " does not belong to the workspace of agent " + agent.getId(),
                AiAgentErrorType.REFERENCE_NOT_IN_WORKSPACE);
        }
    }

    private void validateConnectionComponent(
        String kind, @Nullable Map<String, ?> parameters, @Nullable Long connectionId) {

        if (connectionId == null) {
            return;
        }

        String componentName;

        if (AiAgentElement.KIND_TOOL.equals(kind)) {
            componentName = MapUtils.getString(parameters, AiAgentConstants.TOOL_PARAM_COMPONENT_NAME);
        } else if (AiAgentElement.KIND_MODEL.equals(kind)) {
            componentName = MapUtils.getString(parameters, AiAgentConstants.MODEL_PARAM_PROVIDER);
        } else {
            return;
        }

        if (componentName == null) {
            return;
        }

        Connection connection = connectionService.getConnection(connectionId);

        String connectionComponentName = connection.getComponentName();

        if (!componentName.equals(connectionComponentName)) {
            throw new ConfigurationException(
                ("Connection %d is a '%s' connection, but this %s element needs a '%s' connection. Use a connection " +
                    "to '%s'; find one with listConnections (listConnectionsForComponent in the Copilot) or create " +
                    "it first.").formatted(
                        connectionId, connectionComponentName, kind, componentName, componentName),
                AiAgentErrorType.CONNECTION_COMPONENT_MISMATCH);
        }
    }

    private void validateConnectionInAgentWorkspace(AiAgent agent, @Nullable Long connectionId) {
        if (connectionId == null) {
            return;
        }

        Project project = projectService.getProject(agentService.getProjectId(agent));

        boolean inWorkspace = workspaceConnectionService.getWorkspaceConnections(project.getWorkspaceId())
            .stream()
            .anyMatch(workspaceConnection -> Objects.equals(workspaceConnection.getConnectionId(), connectionId));

        if (!inWorkspace) {
            throw new ConfigurationException(
                "Connection " + connectionId + " does not belong to the workspace of agent " + agent.getId(),
                AiAgentErrorType.CONNECTION_NOT_IN_WORKSPACE);
        }
    }

    private ChannelResolver resolveChannels(List<AiAgentChannel> channels) {
        Map<String, ResolvedAgentChannel> resolvedChannels = new LinkedHashMap<>();

        for (AiAgentChannel channel : channels) {
            String channelType = channel.getChannelType();

            if (!resolvedChannels.containsKey(channelType)) {
                agentChannelResolver.resolve(channelType)
                    .ifPresent(resolvedAgentChannel -> resolvedChannels.put(channelType, resolvedAgentChannel));
            }
        }

        return resolvedChannels::get;
    }

    private SubAgentRef resolveSubAgentRef(Long targetAgentId) {
        AiAgent targetAgent = agentService.getAgent(targetAgentId);

        return new SubAgentRef(targetAgent.getName(), targetAgent.getDescription(), targetAgent.getUuid());
    }

    private @Nullable Long resolveCreatorUserId(AiAgent agent) {
        String createdBy = agent.getCreatedBy();

        if (createdBy == null) {
            return null;
        }

        return userService.fetchUserByLogin(createdBy)
            .map(User::getId)
            .orElse(null);
    }

    private String getVersionWorkflowId(AiAgent agent, long projectId, int projectVersion) {
        return projectWorkflowService
            .fetchProjectWorkflow(projectId, projectVersion, String.valueOf(agent.getProjectWorkflowUuid()))
            .map(ProjectWorkflow::getWorkflowId)
            .orElseThrow(() -> new IllegalStateException(
                "Agent " + agent.getId() + " has no workflow in project " + projectId + " version "
                    + projectVersion));
    }

    private AiAgentDTO toAgentDTO(AiAgent agent) {
        return toAgentDTO(agent, agentService.getProjectId(agent));
    }

    private AiAgentDTO toAgentDTO(AiAgent agent, long projectId) {
        List<AiAgentChannel> channels = agentChannelService.getByAgentId(agent.getId());
        List<AiAgentElement> elements = agentElementService.getByAgentId(agent.getId());

        Project project = projectService.getProject(projectId);
        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        boolean unpublishedChanges;
        int lastPublishedVersion;
        Instant publishedDate;

        if (lastPublishedProjectVersion == null) {
            unpublishedChanges = true;
            lastPublishedVersion = 0;
            publishedDate = null;
        } else {
            Optional<ProjectWorkflow> publishedProjectWorkflow = projectWorkflowService.fetchProjectWorkflow(
                project.getId(), lastPublishedProjectVersion.getVersion(),
                String.valueOf(agent.getProjectWorkflowUuid()));

            if (publishedProjectWorkflow.isEmpty()) {
                unpublishedChanges = true;
                lastPublishedVersion = 0;
                publishedDate = null;
            } else {
                lastPublishedVersion = lastPublishedProjectVersion.getVersion();
                publishedDate = lastPublishedProjectVersion.getPublishedDate();

                ProjectWorkflow projectWorkflow = publishedProjectWorkflow.get();

                String draftWorkflowId = getVersionWorkflowId(agent, projectId, project.getLastProjectVersion());

                unpublishedChanges = !Objects.equals(
                    workflowService.getWorkflow(draftWorkflowId)
                        .getDefinition(),
                    workflowService.getWorkflow(projectWorkflow.getWorkflowId())
                        .getDefinition());
            }
        }

        return new AiAgentDTO(
            agent, projectId, channels, elements, unpublishedChanges, lastPublishedVersion, publishedDate);
    }

    private List<ProjectAgent> visibleAgents(long workspaceId) {
        List<AiAgent> agents = agentService.getAgents(workspaceId);

        if (agents.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> projectIds = agentService.getProjectIds(agents);

        return agents.stream()
            .filter(agent -> projectIds.containsKey(agent.getId()))
            .map(agent -> new ProjectAgent(agent, projectIds.get(agent.getId())))
            .toList();
    }

    private AiAgentDeploymentDTO toAgentDeploymentDTO(
        AiAgent agent, long projectId, ProjectDeployment projectDeployment,
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows) {

        List<AiAgentDeploymentWorkflowDTO> agentDeploymentWorkflowDTOs = projectDeploymentWorkflows.stream()
            .map(projectDeploymentWorkflow -> toAgentDeploymentWorkflowDTO(
                projectDeployment.getId(), projectDeploymentWorkflow))
            .toList();

        return new AiAgentDeploymentDTO(
            projectDeployment.getId(), projectDeployment.getName(), agent.getId(), agent.getTitle(),
            projectId, (int) projectDeployment.getEnvironmentId(), projectDeployment.isEnabled(),
            projectDeployment.getProjectVersion(), agentDeploymentWorkflowDTOs,
            getLastExecutionDate(projectDeployment.getId(), projectDeploymentWorkflows));
    }

    private @Nullable Instant getLastExecutionDate(
        long projectDeploymentId, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows) {

        List<String> workflowIds = projectDeploymentWorkflows.stream()
            .map(ProjectDeploymentWorkflow::getWorkflowId)
            .toList();

        if (workflowIds.isEmpty()) {
            return null;
        }

        return principalJobService.fetchLastWorkflowJobId(projectDeploymentId, workflowIds, PlatformType.AUTOMATION)
            .map(jobId -> {
                Job job = jobService.getJob(jobId);

                return SuspendedJobs.getLastExecutionDate(job);
            })
            .orElse(null);
    }

    private AiAgentDeploymentWorkflowDTO toAgentDeploymentWorkflowDTO(
        long projectDeploymentId, ProjectDeploymentWorkflow projectDeploymentWorkflow) {

        Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());
        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);

        List<AiAgentDeploymentTriggerDTO> agentDeploymentTriggerDTOs = workflowTriggers.stream()
            .map(workflowTrigger -> new AiAgentDeploymentTriggerDTO(
                workflowTrigger.getName(), workflowTrigger.getType(), workflowTrigger.getParameters(),
                resolveStaticWebhookUrl(projectDeploymentId, workflow, workflowTrigger)))
            .toList();

        return new AiAgentDeploymentWorkflowDTO(
            projectDeploymentWorkflow.getWorkflowId(), projectDeploymentWorkflow.isEnabled(),
            agentDeploymentTriggerDTOs);
    }

    private @Nullable String resolveStaticWebhookUrl(
        long projectDeploymentId, Workflow workflow, WorkflowTrigger workflowTrigger) {

        WorkflowNodeType triggerWorkflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        TriggerDefinition triggerDefinition;

        try {
            triggerDefinition = triggerDefinitionService.getTriggerDefinition(
                triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                Objects.requireNonNull(triggerWorkflowNodeType.operation()));
        } catch (Exception exception) {
            log.warn(
                "Unable to resolve trigger definition for node type '{}' (workflow {}, trigger {}) while computing "
                    + "an agent deployment's static webhook URL; treating it as having no webhook URL",
                workflowTrigger.getType(), workflow.getId(), workflowTrigger.getName(), exception);

            return null;
        }

        if (triggerDefinition.getType() == TriggerType.STATIC_WEBHOOK &&
            !Objects.equals(triggerDefinition.getName(), MANUAL_TRIGGER_NAME)) {

            ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflow.getId());

            WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
                PlatformType.AUTOMATION, projectDeploymentId, projectWorkflow.getUuidAsString(),
                workflowTrigger.getName());

            return webhookUrl.replace("{id}", workflowExecutionId.toString());
        }

        return null;
    }

    private static boolean isPermanentChannelType(String channelType) {
        return AiAgentChannelType.CHAT.equals(channelType) || AiAgentChannelType.WORKFLOW_CALL.equals(channelType);
    }

    private void validateChannelType(String channelType) {
        resolveChannelType(channelType);
    }

    private ResolvedAgentChannel resolveChannelType(String channelType) {
        return agentChannelResolver.resolve(channelType)
            .orElseThrow(
                () -> new ConfigurationException(
                    "Unknown agent channel type: " + channelType, AiAgentErrorType.UNKNOWN_CHANNEL_TYPE));
    }

    private static boolean isSingletonKind(String kind) {
        return AiAgentElement.KIND_MODEL.equals(kind) || AiAgentElement.KIND_CHAT_MEMORY.equals(kind)
            || AiAgentElement.KIND_APPROVAL_GATE.equals(kind) || AiAgentElement.KIND_APPROVAL_TOOL.equals(kind);
    }

    private static boolean isSameModel(Map<String, ?> parameters, Map<String, ?> otherParameters) {
        return Stream.of(AiAgentConstants.MODEL_PARAM_PROVIDER, AiAgentConstants.MODEL_PARAM_MODEL)
            .allMatch(name -> Objects.equals(parameters.get(name), otherParameters.get(name)));
    }

    private void validateExportedChannels(String agentLabel, List<Map<String, ?>> exportedChannels) {
        for (Map<String, ?> exportedChannel : exportedChannels) {
            String channelType = exportedString(exportedChannel, EXPORT_CHANNEL_TYPE);

            if (channelType != null) {
                Map<String, Object> parameters = exportedMap(exportedChannel.get(EXPORT_PARAMETERS));

                validateSchedule(agentLabel, channelType, parameters);
                validateQuestionChannel(agentLabel, channelType, parameters);
            }
        }
    }

    private void validateExportedModels(
        List<Map<String, ?>> exportedElements, List<AiAgentElement> existingElements) {

        for (Map<String, ?> exportedElement : exportedElements) {
            if (!AiAgentElement.KIND_MODEL.equals(exportedString(exportedElement, EXPORT_KIND))) {
                continue;
            }

            Map<String, Object> parameters = exportedMap(exportedElement.get(EXPORT_PARAMETERS));

            boolean unchanged = existingElements.stream()
                .filter(element -> AiAgentElement.KIND_MODEL.equals(element.getKind()))
                .anyMatch(element -> isSameModel(element.getParameters(), parameters));

            if (!unchanged) {
                validateModel(parameters);
            }
        }
    }

    private void validateSkillVersion(@Nullable Long aiSkillId, @Nullable Map<String, ?> parameters) {
        Object value = parameters == null ? null : parameters.get(AiAgentConstants.SKILL_VERSION_PARAMETER);

        if (aiSkillId == null || value == null) {
            return;
        }

        Integer version = AiSkillPinUtils.toVersion(value);

        if (version != null) {
            Optional<AiSkillVersion> selectableVersion = aiSkillVersionService.fetchSelectableVersion(
                aiSkillId, version);

            if (selectableVersion.isPresent()) {
                return;
            }
        }

        throw new ConfigurationException(
            ("The skill with id %s has no version '%s'. Choose a version from its version history, or leave the " +
                "version out to use the latest one.").formatted(aiSkillId, value),
            AiAgentErrorType.SKILL_VERSION_NOT_FOUND);
    }

    private void validateModel(@Nullable Map<String, ?> parameters) {
        String provider = MapUtils.getString(parameters, AiAgentConstants.MODEL_PARAM_PROVIDER);
        String model = MapUtils.getString(parameters, AiAgentConstants.MODEL_PARAM_MODEL);

        if (StringUtils.isBlank(provider) || StringUtils.isBlank(model)) {
            throw new ConfigurationException(
                "A MODEL element requires the provider and model parameters", AiAgentErrorType.UNKNOWN_MODEL);
        }

        List<ClusterElementDefinition> modelDefinitions = componentDefinitionService.fetchComponentDefinition(
            provider, null)
            .map(AiAgentFacadeImpl::getModelDefinitions)
            .orElse(List.of());

        if (modelDefinitions.isEmpty()) {
            throw new ConfigurationException(
                "Unknown model provider '%s'".formatted(provider), AiAgentErrorType.UNKNOWN_MODEL);
        }

        if (CUSTOM_MODEL_NAME_PROVIDERS.contains(provider)) {
            return;
        }

        List<String> modelNames = getModelNames(modelDefinitions);

        if (!modelNames.isEmpty() && !modelNames.contains(model)) {
            throw new ConfigurationException(
                "The model provider '%s' has no model '%s'. Its models are: %s".formatted(
                    provider, model, String.join(", ", modelNames)),
                AiAgentErrorType.UNKNOWN_MODEL);
        }
    }

    private static List<ClusterElementDefinition> getModelDefinitions(ComponentDefinition componentDefinition) {
        List<ClusterElementDefinition> clusterElementDefinitions = componentDefinition.getClusterElements();

        return clusterElementDefinitions.stream()
            .filter(clusterElementDefinition -> ModelFunction.MODEL.equals(clusterElementDefinition.getType()))
            .toList();
    }

    private static List<String> getModelNames(List<ClusterElementDefinition> modelDefinitions) {
        return modelDefinitions.stream()
            .flatMap(modelDefinition -> CollectionUtils.stream(modelDefinition.getProperties()))
            .filter(property -> AiAgentConstants.MODEL_PARAM_MODEL.equals(property.getName()))
            .filter(StringProperty.class::isInstance)
            .map(StringProperty.class::cast)
            .flatMap(property -> CollectionUtils.stream(property.getOptions()))
            .map(option -> String.valueOf(option.getValue()))
            .toList();
    }

    private ComponentDefinition validateTool(
        @Nullable Map<String, ?> parameters, @Nullable Long connectionId, boolean validateInputs) {

        String componentName = MapUtils.getString(parameters, AiAgentConstants.TOOL_PARAM_COMPONENT_NAME);
        Integer componentVersion = MapUtils.getInteger(parameters, AiAgentConstants.TOOL_PARAM_COMPONENT_VERSION);
        String actionName = MapUtils.getString(parameters, AiAgentConstants.TOOL_PARAM_ACTION_NAME);

        if (componentName == null || componentVersion == null || actionName == null) {
            throw new IllegalArgumentException(
                "TOOL element requires the componentName, componentVersion and actionName parameters");
        }

        Optional<ComponentDefinition> componentDefinitionOptional =
            componentDefinitionService.fetchComponentDefinition(componentName, componentVersion);

        ComponentDefinition componentDefinition = componentDefinitionOptional.orElseThrow(
            () -> new ConfigurationException(
                "There is no component '%s' version %d.".formatted(componentName, componentVersion),
                AiAgentErrorType.UNKNOWN_TOOL));

        List<ClusterElementDefinition> clusterElementDefinitions = componentDefinition.getClusterElements();

        List<ClusterElementDefinition> toolDefinitions = clusterElementDefinitions.stream()
            .filter(clusterElementDefinition -> BaseToolFunction.TOOLS.equals(clusterElementDefinition.getType()))
            .toList();

        List<String> toolNames = toolDefinitions.stream()
            .map(ClusterElementDefinition::getName)
            .toList();

        if (!toolNames.contains(actionName)) {
            throw new ConfigurationException(
                "Component '%s' has no tool '%s'. %s".formatted(
                    componentName, actionName,
                    toolNames.isEmpty() ? "It has no tools." : "Its tools are: " + String.join(", ", toolNames)),
                AiAgentErrorType.UNKNOWN_TOOL);
        }

        if (connectionId != null && componentDefinition.getConnection() == null) {
            throw new ConfigurationException(
                "The '%s' tool of component '%s' needs no connection; leave connectionId out.".formatted(
                    actionName, componentName),
                AiAgentErrorType.TOOL_CONNECTION_NOT_NEEDED);
        }

        if (validateInputs) {
            ClusterElementDefinition toolDefinition = toolDefinitions.get(toolNames.indexOf(actionName));

            validateToolInputs(componentName, toolDefinition, parameters);
        }

        return componentDefinition;
    }

    private static void validateToolInputs(
        String componentName, ClusterElementDefinition toolDefinition, Map<String, ?> parameters) {

        String actionName = toolDefinition.getName();
        List<? extends Property> properties = toolDefinition.getProperties();

        validateToolParameterNames(componentName, actionName, parameters);

        Map<String, ?> fixedInputs = MapUtils.getMap(parameters, AiAgentConstants.TOOL_PARAM_PARAMETERS, Map.of());

        List<String> inputNames = properties.stream()
            .map(Property::getName)
            .toList();

        Set<String> fixedInputNames = fixedInputs.keySet();

        List<String> unknownFixedInputNames = fixedInputNames.stream()
            .filter(inputName -> !inputNames.contains(inputName))
            .filter(inputName -> toolDefinition.isToolsProvider() || !TOOL_OVERRIDE_INPUT_NAMES.contains(inputName))
            .toList();

        if (!unknownFixedInputNames.isEmpty()) {
            throw new ConfigurationException(
                "The '%s' tool of component '%s' has no input named %s. Its inputs are: %s".formatted(
                    actionName, componentName, String.join(", ", unknownFixedInputNames),
                    String.join(", ", inputNames)),
                AiAgentErrorType.UNKNOWN_TOOL_INPUT);
        }

        List<String> modelFilledInputs = getModelFilledInputs(parameters);

        if (modelFilledInputs != null) {
            List<String> modelFillableInputNames = getModelFillableInputNames(toolDefinition);

            List<String> unknownInputNames = modelFilledInputs.stream()
                .filter(inputName -> !modelFillableInputNames.contains(inputName))
                .toList();

            if (!unknownInputNames.isEmpty()) {
                throw new ConfigurationException(
                    "The '%s' tool of component '%s' has no input the model can fill named %s. %s".formatted(
                        actionName, componentName, String.join(", ", unknownInputNames),
                        modelFillableInputNames.isEmpty()
                            ? "The model can fill none of its inputs."
                            : "The inputs the model can fill are: " + String.join(", ", modelFillableInputNames)),
                    AiAgentErrorType.UNKNOWN_TOOL_INPUT);
            }

            List<String> fixedAndModelFilledInputNames = AiAgentToolInputUtils.getFixedAndModelFilledInputNames(
                fixedInputs, modelFilledInputs);

            if (!fixedAndModelFilledInputNames.isEmpty()) {
                throw new ConfigurationException(
                    ("The '%s' tool of component '%s' has both a fixed value and a model decision for %s. Keep " +
                        "only one: the fixed value in parameters.parameters when it must stay the same on every " +
                        "call, or the name in parameters.modelFilledInputs when the agent's model should choose it " +
                        "on every call.").formatted(
                            actionName, componentName, String.join(", ", fixedAndModelFilledInputNames)),
                    AiAgentErrorType.TOOL_INPUT_DECIDED_TWICE);
            }
        }

        List<String> undecidedInputNames = AiAgentToolInputUtils.getUndecidedInputNames(
            fixedInputs, modelFilledInputs, properties);

        if (undecidedInputNames.isEmpty()) {
            return;
        }

        String undecidedInputs = properties.stream()
            .filter(property -> undecidedInputNames.contains(property.getName()))
            .map(AiAgentFacadeImpl::describeInput)
            .collect(Collectors.joining("; "));

        List<String> modelFillableInputNames = getModelFillableInputNames(toolDefinition);

        String fixedOnlyInputs = undecidedInputNames.stream()
            .filter(inputName -> !modelFillableInputNames.contains(inputName))
            .collect(Collectors.joining(", "));

        String fixedOnlyInputsHint = fixedOnlyInputs.isEmpty()
            ? "" : " The agent's model cannot choose %s; only a fixed value works.".formatted(fixedOnlyInputs);

        throw new ConfigurationException(
            ("The '%s' tool of component '%s' needs a value or a decision for these required inputs: %s. Put the " +
                "value the user gave in parameters.parameters; list an input in parameters.modelFilledInputs when " +
                "the agent's model should choose it on every call, such as the message text; ask the user for any " +
                "other value, such as where the tool posts or whom it emails, instead of guessing it.%s").formatted(
                    actionName, componentName, undecidedInputs, fixedOnlyInputsHint),
            AiAgentErrorType.TOOL_INPUT_NOT_DECIDED);
    }

    private static void validateToolParameterNames(
        String componentName, String actionName, Map<String, ?> parameters) {

        Set<String> parameterNames = parameters.keySet();

        String unknownParameterNames = parameterNames.stream()
            .filter(parameterName -> !TOOL_PARAMETER_NAMES.contains(parameterName))
            .sorted()
            .collect(Collectors.joining(", "));

        if (!unknownParameterNames.isEmpty()) {
            throw new ConfigurationException(
                ("The '%s' tool of component '%s' got unknown parameters next to componentName: %s. Put the tool's " +
                    "own inputs inside parameters.parameters. The parameters of a TOOL element are: %s").formatted(
                        actionName, componentName, unknownParameterNames, String.join(", ", TOOL_PARAMETER_NAMES)),
                AiAgentErrorType.UNKNOWN_TOOL_INPUT);
        }
    }

    private static List<String> getModelFillableInputNames(ClusterElementDefinition toolDefinition) {
        return toolDefinition.isToolsProvider()
            ? List.of() : AiAgentToolInputUtils.getModelFillableInputNames(toolDefinition.getProperties());
    }

    private Map<String, Object> fillUnsetToolInputs(String kind, Map<String, Object> parameters) {
        if (!AiAgentElement.KIND_TOOL.equals(kind)) {
            return parameters;
        }

        ResolvedTool resolvedTool = resolveTool(
            MapUtils.getRequiredString(parameters, AiAgentConstants.TOOL_PARAM_COMPONENT_NAME),
            MapUtils.getRequiredInteger(parameters, AiAgentConstants.TOOL_PARAM_COMPONENT_VERSION),
            MapUtils.getRequiredString(parameters, AiAgentConstants.TOOL_PARAM_ACTION_NAME));

        Map<String, Object> storedParameters = new HashMap<>(parameters);

        storedParameters.remove(AiAgentConstants.TOOL_PARAM_MODEL_FILLED_INPUTS);
        storedParameters.put(
            AiAgentConstants.TOOL_PARAM_PARAMETERS,
            AiAgentToolInputUtils.fillUnsetInputs(
                MapUtils.getMap(parameters, AiAgentConstants.TOOL_PARAM_PARAMETERS, Map.of()),
                resolvedTool.properties(), getModelFilledInputs(parameters)));

        return storedParameters;
    }

    private static boolean isMcpToolsElement(Map<String, ?> parameters) {
        return McpToolPermissions.isMcpClientElement(
            MapUtils.getString(parameters, AiAgentConstants.TOOL_PARAM_COMPONENT_NAME),
            MapUtils.getString(parameters, AiAgentConstants.TOOL_PARAM_ACTION_NAME));
    }

    private static void validateMcpToolApproval(Map<String, ?> parameters, boolean newElement) {
        if (!isMcpToolsElement(parameters) ||
            !Boolean.TRUE.equals(parameters.get(AiAgentConstants.TOOL_PARAM_REQUIRES_APPROVAL))) {

            return;
        }

        Map<String, ?> toolParameters = MapUtils.getMap(parameters, AiAgentConstants.TOOL_PARAM_PARAMETERS, Map.of());

        boolean permissionsMode = McpToolPermissions.isPermissionsMode(toolParameters) ||
            (newElement && toolParameters.get(McpToolPermissions.TOOL_FILTER_TYPE) == null);

        if (permissionsMode) {
            throw new ConfigurationException(
                "Set Ask first in the tool permissions instead of requiresApproval.",
                AiAgentErrorType.APPROVAL_SET_BESIDE_PERMISSIONS);
        }
    }

    private Map<String, Object> fillMcpToolPermissions(
        String kind, Map<String, Object> parameters, @Nullable Long connectionId) {

        if (!AiAgentElement.KIND_TOOL.equals(kind) || !isMcpToolsElement(parameters)) {
            return parameters;
        }

        Map<String, Object> toolParameters = new HashMap<>(
            MapUtils.getMap(parameters, AiAgentConstants.TOOL_PARAM_PARAMETERS, Map.of()));

        if (toolParameters.get(McpToolPermissions.TOOL_FILTER_TYPE) != null &&
            !McpToolPermissions.isPermissionsMode(toolParameters)) {

            return parameters;
        }

        toolParameters.put(McpToolPermissions.TOOL_FILTER_TYPE, McpToolPermissions.PERMISSIONS);
        toolParameters.putIfAbsent(McpToolPermissions.READ_ONLY_TOOLS_PERMISSION, McpToolPermission.ALLOW.getValue());
        toolParameters.putIfAbsent(McpToolPermissions.WRITE_TOOLS_PERMISSION, McpToolPermission.ASK.getValue());

        if (toolParameters.get(McpToolPermissions.KNOWN_READ_ONLY_TOOLS) == null) {
            toolParameters.put(McpToolPermissions.KNOWN_READ_ONLY_TOOLS, getReadOnlyMcpToolNames(connectionId));
        }

        Map<String, Object> filledParameters = new HashMap<>(parameters);

        filledParameters.put(AiAgentConstants.TOOL_PARAM_PARAMETERS, toolParameters);

        return filledParameters;
    }

    private List<String> getReadOnlyMcpToolNames(@Nullable Long connectionId) {
        if (connectionId == null) {
            return List.of();
        }

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);

        try {
            List<McpClientToolDTO> mcpClientTools = transactionTemplate.execute(
                transactionStatus -> listMcpClientTools(connectionId));

            return mcpClientTools.stream()
                .filter(McpClientToolDTO::readOnly)
                .map(McpClientToolDTO::name)
                .toList();
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Could not list the tools of the MCP server of connection {}; none of them is stored as read-only: {}",
                connectionId, runtimeException.getMessage(), runtimeException);

            return List.of();
        }
    }

    private List<McpClientToolDTO> listMcpClientTools(long connectionId) {
        return clusterElementDefinitionFacade
            .listMcpTools(
                McpToolPermissions.MCP_CLIENT_COMPONENT_NAME, MCP_CLIENT_COMPONENT_VERSION,
                McpToolPermissions.MCP_TOOLS_ELEMENT_NAME, Map.of(), connectionId)
            .stream()
            .map(McpClientToolDTO::of)
            .toList();
    }

    private static String describeInput(Property property) {
        String description = AiAgentToolInputUtils.getDescription(property);

        return description == null ? property.getName() : property.getName() + " (" + description + ")";
    }

    private static @Nullable List<String> getModelFilledInputs(Map<String, ?> parameters) {
        Object modelFilledInputs = parameters.get(AiAgentConstants.TOOL_PARAM_MODEL_FILLED_INPUTS);

        if (modelFilledInputs == null) {
            return null;
        }

        if (!(modelFilledInputs instanceof List<?> inputNames) ||
            !inputNames.stream()
                .allMatch(String.class::isInstance)) {

            throw new IllegalArgumentException(
                "parameters.modelFilledInputs must be a list of the tool's input names");
        }

        return inputNames.stream()
            .map(String.class::cast)
            .toList();
    }

    private void validateSubAgentReference(AiAgent agent, @Nullable Long referenceId) {
        long agentId = agent.getId();

        if (referenceId == null) {
            throw new IllegalArgumentException("SUB_AGENT element requires a referenceId");
        }

        if (referenceId == agentId) {
            throw new ConfigurationException("Agent " + agentId + " cannot reference itself as a sub-agent",
                AiAgentErrorType.SUB_AGENT_CYCLE);
        }

        AiAgent targetAgent = agentService.getAgent(referenceId);

        if (!Objects.equals(targetAgent.getWorkspaceId(), agent.getWorkspaceId())) {
            throw new ConfigurationException(
                "Agent " + referenceId + " does not belong to the workspace of agent " + agentId,
                AiAgentErrorType.REFERENCE_NOT_IN_WORKSPACE);
        }

        if (isReachable(referenceId, agentId, new HashSet<>())) {
            throw new ConfigurationException(
                "Agent " + referenceId + " already (transitively) references agent " + agentId
                    + " as a sub-agent; adding this reference would create a cycle",
                AiAgentErrorType.SUB_AGENT_CYCLE);
        }
    }

    private boolean isReachable(long startAgentId, long targetAgentId, Set<Long> visited) {
        if (!visited.add(startAgentId)) {
            return false;
        }

        for (AiAgentElement element : agentElementService.getByAgentId(startAgentId)) {
            if (!AiAgentElement.KIND_SUB_AGENT.equals(element.getKind())) {
                continue;
            }

            Long subAgentId = element.getReferenceId();

            if (subAgentId == null) {
                continue;
            }

            if (subAgentId == targetAgentId || isReachable(subAgentId, targetAgentId, visited)) {
                return true;
            }
        }

        return false;
    }

    private static String slugify(String title) {
        if (title.isBlank()) {
            throw new IllegalArgumentException("title must not be blank");
        }

        String lower = title.toLowerCase(Locale.ROOT);
        String collapsed = lower.replaceAll("[^a-z0-9_-]+", "-");
        String trimmed = collapsed.replaceAll("^-+|-+$", "");

        if (trimmed.isEmpty()) {
            return DEFAULT_NAME;
        }

        return truncate(trimmed);
    }

    private static String truncate(String name) {
        if (name.length() <= MAX_NAME_LENGTH) {
            return name;
        }

        return name.substring(0, MAX_NAME_LENGTH)
            .replaceAll("-+$", "");
    }

    private String uniqueName(String baseName, Long workspaceId) {
        Set<String> existingNames = agentService.getAgents(workspaceId)
            .stream()
            .map(AiAgent::getName)
            .collect(Collectors.toSet());

        if (!existingNames.contains(baseName)) {
            return baseName;
        }

        for (int suffix = 2;; suffix++) {
            String suffixText = "-" + suffix;
            String truncatedBase = baseName.length() > MAX_NAME_LENGTH - suffixText.length()
                ? baseName.substring(0, MAX_NAME_LENGTH - suffixText.length())
                : baseName;
            String candidate = truncatedBase + suffixText;

            if (!existingNames.contains(candidate)) {
                return candidate;
            }
        }
    }

    private static <T> int nextPosition(List<T> existing, ToIntFunction<T> positionExtractor) {
        return existing.stream()
            .mapToInt(positionExtractor)
            .max()
            .orElse(-1) + 1;
    }

    private record ProjectAgent(AiAgent agent, long projectId) {
    }
}
