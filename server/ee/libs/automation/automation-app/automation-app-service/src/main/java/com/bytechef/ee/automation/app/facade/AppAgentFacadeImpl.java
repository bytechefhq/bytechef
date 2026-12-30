/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.agent.AppAgentResolver.ResolvedAgent;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentDTO;
import com.bytechef.ee.automation.app.dto.AppBindableAgentDTO;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.reach.AppLiveVersions;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.BindableWorkflow;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
@ConditionalOnEEVersion
public class AppAgentFacadeImpl implements AppAgentFacade {

    private final AiAgentService aiAgentService;
    private final AppAgentAbilitiesReader appAgentAbilitiesReader;
    private final AppAgentResolver appAgentResolver;
    private final AppAgentService appAgentService;
    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final AppInstanceService appInstanceService;
    private final AppLiveVersions appLiveVersions;
    private final AppProjectAccess appProjectAccess;
    private final AppService appService;
    private final AppWorkflowService appWorkflowService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public AppAgentFacadeImpl(
        AiAgentService aiAgentService, AppAgentAbilitiesReader appAgentAbilitiesReader,
        AppAgentResolver appAgentResolver, AppAgentService appAgentService,
        AppCallableWorkflowResolver appCallableWorkflowResolver, AppInstanceService appInstanceService,
        AppLiveVersions appLiveVersions, AppProjectAccess appProjectAccess, AppService appService,
        AppWorkflowService appWorkflowService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService) {

        this.aiAgentService = aiAgentService;
        this.appAgentAbilitiesReader = appAgentAbilitiesReader;
        this.appAgentResolver = appAgentResolver;
        this.appAgentService = appAgentService;
        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.appInstanceService = appInstanceService;
        this.appLiveVersions = appLiveVersions;
        this.appProjectAccess = appProjectAccess;
        this.appService = appService;
        this.appWorkflowService = appWorkflowService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasPermission(#appId, 'App', 'APP_VIEW')")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<AppAgentDTO> getAppAgents(long appId) {
        App app = appService.getApp(appId);
        long workspaceId = app.getWorkspaceId();

        List<AppAgentDTO> appAgents = new ArrayList<>();

        for (NeededAgent neededAgent : getNeededAgents(app.getNeeds())) {
            appAgents.add(
                toAppAgentDTO(
                    neededAgent, null, workspaceId,
                    project -> readUndeployed(
                        workspaceId, project, Objects.equals(project.getId(), app.getProjectId()),
                        neededAgent.need())));
        }

        return appAgents;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_VIEW')")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<AppAgentDTO> getAppInstanceAgents(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        Map<List<Object>, NeededAgent> neededAgents = new LinkedHashMap<>();

        for (AppNeeds needs : getLiveNeeds(appInstance)) {
            for (NeededAgent neededAgent : getNeededAgents(needs)) {
                neededAgents.putIfAbsent(neededAgent.getIdentity(), neededAgent);
            }
        }

        if (neededAgents.isEmpty()) {
            return List.of();
        }

        List<AppAgent> agentRows = appAgentService.getConfirmedRows(appInstanceId);
        List<AppWorkflow> workflowRows = appWorkflowService.getConfirmedRows(appInstanceId);
        long workspaceId = appInstance.getWorkspaceId();

        List<AppAgentDTO> appAgents = new ArrayList<>();

        for (NeededAgent neededAgent : neededAgents.values()) {
            Long projectDeploymentId = getProjectDeploymentId(appInstance, neededAgent, agentRows, workflowRows);

            appAgents.add(
                toAppAgentDTO(
                    neededAgent, projectDeploymentId, workspaceId,
                    project -> projectDeploymentId == null
                        ? readUndeployed(
                            workspaceId, project,
                            Objects.equals(project.getUuid(), appInstance.getProjectUuid()), neededAgent.need())
                        : readDeployed(
                            workspaceId, appInstance.getEnvironment(), projectDeploymentId, neededAgent.need())));
        }

        return appAgents;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    public List<AppBindableAgentDTO> getBindableAgents(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        List<AppBindableAgentDTO> bindableAgents = new ArrayList<>();
        Map<Long, Boolean> visibilities = new HashMap<>();

        for (BindableWorkflow bindableWorkflow : getBindableAgentWorkflows(
            appInstance.getWorkspaceId(), appInstance.getEnvironment())) {

            Project project = bindableWorkflow.project();

            if (isAgentVisible(project, visibilities)) {
                CallableWorkflow callableWorkflow = bindableWorkflow.callableWorkflow();

                bindableAgents.add(
                    toBindableAgentDTO(
                        project, bindableWorkflow.projectDeployment(), bindableWorkflow.workflowUuid(),
                        callableWorkflow.label()));
            }
        }

        return bindableAgents;
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_VIEW', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public List<AppBindableAgentDTO> getWorkspaceAgents(long workspaceId, @Nullable Long projectId) {
        List<AiAgent> aiAgents = aiAgentService.getAgents(workspaceId);

        Map<Long, Long> projectIds = aiAgentService.getProjectIds(aiAgents);

        List<Long> agentProjectIds = projectIds.values()
            .stream()
            .filter(agentProjectId -> projectId == null || Objects.equals(agentProjectId, projectId))
            .distinct()
            .toList();

        if (agentProjectIds.isEmpty()) {
            return List.of();
        }

        Map<Long, Project> projects = new HashMap<>();

        for (Project project : projectService.getProjects(agentProjectIds)) {
            if (agentProjectIds.contains(project.getId()) && appProjectAccess.isAgentVisible(project)) {
                projects.put(project.getId(), project);
            }
        }

        Map<String, List<ProjectDeployment>> projectDeployments = new HashMap<>();

        for (BindableWorkflow bindableWorkflow : getBindableAgentWorkflows(workspaceId, Environment.DEVELOPMENT)) {
            projectDeployments.computeIfAbsent(bindableWorkflow.workflowUuid(), workflowUuid -> new ArrayList<>())
                .add(bindableWorkflow.projectDeployment());
        }

        List<AppBindableAgentDTO> workspaceAgents = new ArrayList<>();

        for (AiAgent aiAgent : aiAgents) {
            Project project = projects.get(projectIds.get(aiAgent.getId()));

            if (project == null) {
                continue;
            }

            String workflowUuid = String.valueOf(aiAgent.getProjectWorkflowUuid());

            List<ProjectDeployment> agentDeployments = projectDeployments.getOrDefault(workflowUuid, List.of());

            if (agentDeployments.isEmpty()) {
                workspaceAgents.add(toBindableAgentDTO(project, null, workflowUuid, aiAgent.getTitle()));
            }

            for (ProjectDeployment projectDeployment : agentDeployments) {
                workspaceAgents.add(
                    toBindableAgentDTO(project, projectDeployment, workflowUuid, aiAgent.getTitle()));
            }
        }

        return workspaceAgents;
    }

    private Optional<Project> fetchProject(long workspaceId, UUID projectUuid) {
        try {
            return Optional.of(projectService.getProject(projectUuid))
                .filter(project -> Objects.equals(project.getWorkspaceId(), workspaceId));
        } catch (IllegalArgumentException illegalArgumentException) {
            return Optional.empty();
        }
    }

    private List<BindableWorkflow> getBindableAgentWorkflows(long workspaceId, Environment environment) {
        return appCallableWorkflowResolver.getBindableWorkflows(workspaceId, environment)
            .stream()
            .filter(BindableWorkflow::agent)
            .toList();
    }

    private List<AppNeeds> getLiveNeeds(AppInstance appInstance) {
        if (appInstance.isPreview()) {
            App app = appService.getApp(appInstance.getAppId());

            AppNeeds acceptedNeeds = app.getAcceptedNeeds();

            return acceptedNeeds == null ? List.of() : List.of(acceptedNeeds);
        }

        return appLiveVersions.getLiveAppVersions(appInstance)
            .stream()
            .map(AppVersion::getNeeds)
            .toList();
    }

    private List<NeededAgent> getNeededAgents(AppNeeds needs) {
        List<NeededAgent> neededAgents = new ArrayList<>();

        Map<String, AgentNeed> agentNeeds = needs.agents();

        for (Map.Entry<String, AgentNeed> entry : agentNeeds.entrySet()) {
            neededAgents.add(new NeededAgent(entry.getKey(), entry.getValue(), null));
        }

        Map<String, WorkflowNeed> workflowNeeds = needs.workflows();

        for (Map.Entry<String, WorkflowNeed> entry : workflowNeeds.entrySet()) {
            WorkflowNeed workflowNeed = entry.getValue();

            if (isAgent(workflowNeed.workflowUuid())) {
                neededAgents.add(
                    new NeededAgent(
                        entry.getKey(), new AgentNeed(workflowNeed.projectUuid(), workflowNeed.workflowUuid(), null),
                        workflowNeed));
            }
        }

        return neededAgents;
    }

    private static @Nullable Long getProjectDeploymentId(
        AppInstance appInstance, NeededAgent neededAgent, List<AppAgent> agentRows, List<AppWorkflow> workflowRows) {

        UUID appProjectUuid = UUID.fromString(appInstance.getProjectUuid());
        AgentNeed need = neededAgent.need();
        WorkflowNeed workflowNeed = neededAgent.workflowNeed();

        Confirmed<?> confirmed;

        if (workflowNeed == null) {
            List<Confirmed<AgentNeed>> confirmedNeeds = agentRows.stream()
                .filter(row -> Objects.equals(row.getAgentKey(), neededAgent.key()))
                .map(row -> new Confirmed<>(
                    JsonUtils.read(row.getNeed(), AgentNeed.class), row.getProjectDeploymentId()))
                .toList();

            confirmed = AppNeedRules.match(need, confirmedNeeds, appProjectUuid)
                .orElse(null);
        } else {
            List<Confirmed<WorkflowNeed>> confirmedNeeds = workflowRows.stream()
                .filter(row -> Objects.equals(row.getWorkflowKey(), neededAgent.key()))
                .map(row -> new Confirmed<>(
                    JsonUtils.read(row.getNeed(), WorkflowNeed.class), row.getProjectDeploymentId()))
                .toList();

            confirmed = AppNeedRules.match(workflowNeed, confirmedNeeds, appProjectUuid)
                .orElse(null);
        }

        if (confirmed == null) {
            return null;
        }

        if (!Objects.equals(need.projectUuid(), appProjectUuid)) {
            return confirmed.fillingId();
        }

        return appInstance.isPreview()
            ? appInstance.getWorkflowProjectDeploymentId() : appInstance.getProjectDeploymentId();
    }

    private boolean isAgent(String workflowUuid) {
        return projectWorkflowService.getWorkflowUuidProjectWorkflows(workflowUuid)
            .stream()
            .anyMatch(AppAgentFacadeImpl::isAgent);
    }

    private static boolean isAgent(ProjectWorkflow projectWorkflow) {
        return projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT;
    }

    private boolean isAgentVisible(Project project, Map<Long, Boolean> visibilities) {
        return visibilities.computeIfAbsent(project.getId(), projectId -> appProjectAccess.isAgentVisible(project));
    }

    private AppAgentAbilitiesDTO read(long workspaceId, String workflowId, Source source) {
        return appAgentAbilitiesReader.read(workspaceId, workflowId, source, appProjectAccess::isAgentVisible);
    }

    private AppAgentAbilitiesDTO readDeployed(
        long workspaceId, Environment environment, long projectDeploymentId, AgentNeed need) {

        return appAgentResolver.resolve(workspaceId, environment, projectDeploymentId, need)
            .map(ResolvedAgent::workflowId)
            .map(workflowId -> read(workspaceId, workflowId, Source.DEPLOYED))
            .orElseGet(() -> AppAgentAbilitiesDTO.unavailable(need.label()));
    }

    private AppAgentAbilitiesDTO readUndeployed(
        long workspaceId, Project project, boolean appProject, AgentNeed need) {

        Optional<String> workflowId;

        if (appProject) {
            workflowId = projectWorkflowService
                .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), need.workflowUuid())
                .filter(AppAgentFacadeImpl::isAgent)
                .map(ProjectWorkflow::getWorkflowId);
        } else {
            workflowId = appAgentAbilitiesReader.fetchPublishedWorkflowId(project, need.workflowUuid());
        }

        return workflowId
            .map(agentWorkflowId -> read(
                workspaceId, agentWorkflowId, appProject ? Source.DRAFT : Source.PUBLISHED))
            .orElseGet(() -> AppAgentAbilitiesDTO.unavailable(need.label()));
    }

    private AppAgentDTO toAppAgentDTO(
        NeededAgent neededAgent, @Nullable Long projectDeploymentId, long workspaceId,
        Function<Project, AppAgentAbilitiesDTO> abilitiesReader) {

        AgentNeed need = neededAgent.need();

        Project project = fetchProject(workspaceId, need.projectUuid())
            .orElse(null);

        AppAgentAbilitiesDTO abilities;
        String projectName = null;

        if (project == null) {
            abilities = AppAgentAbilitiesDTO.unavailable(need.label());
        } else {
            abilities = appProjectAccess.isAgentVisible(project)
                ? abilitiesReader.apply(project) : AppAgentAbilitiesDTO.hidden(need.label());

            if (appProjectAccess.isProjectAccessible(project)) {
                projectName = project.getName();
            }
        }

        return new AppAgentDTO(
            neededAgent.key(), need.projectUuid(), projectName, need.workflowUuid(), projectDeploymentId,
            neededAgent.workflowNeed() != null, abilities);
    }

    private static AppBindableAgentDTO toBindableAgentDTO(
        Project project, @Nullable ProjectDeployment projectDeployment, String workflowUuid, String label) {

        return new AppBindableAgentDTO(
            projectDeployment == null ? null : projectDeployment.getId(),
            projectDeployment == null ? null : projectDeployment.getName(), project.getId(), project.getUuid(),
            project.getName(), workflowUuid, label);
    }

    private record NeededAgent(String key, AgentNeed need, @Nullable WorkflowNeed workflowNeed) {

        List<Object> getIdentity() {
            return List.of(
                key, workflowNeed != null, workflowNeed == null ? AppNeedRules.hash(need)
                    : AppNeedRules.hash(workflowNeed));
        }
    }
}
