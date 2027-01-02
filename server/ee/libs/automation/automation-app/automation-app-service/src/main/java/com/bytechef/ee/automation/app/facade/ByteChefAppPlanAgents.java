/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.agent.AppAgentResolver.ResolvedAgent;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO.PlannedAgentName;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlannedAgentReview;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class ByteChefAppPlanAgents {

    private static final Logger log = LoggerFactory.getLogger(ByteChefAppPlanAgents.class);

    private static final String AGENT = "Agent";
    private static final int MAX_AGENTS = 20;

    private final AppAgentAbilitiesReader appAgentAbilitiesReader;
    private final AppAgentResolver appAgentResolver;
    private final AppNeedFillings appNeedFillings;
    private final AppNeedNormalizer appNeedNormalizer;
    private final AppProjectAccess appProjectAccess;
    private final ByteChefAppPlanNeeds byteChefAppPlanNeeds;
    private final TransactionTemplate nestedTransactionTemplate;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    ByteChefAppPlanAgents(
        AppAgentAbilitiesReader appAgentAbilitiesReader, AppAgentResolver appAgentResolver,
        AppNeedFillings appNeedFillings, AppProjectAccess appProjectAccess,
        CallableWorkflowChecker callableWorkflowChecker, PlatformTransactionManager platformTransactionManager,
        ProjectDeploymentService projectDeploymentService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService) {

        this.appAgentAbilitiesReader = appAgentAbilitiesReader;
        this.appAgentResolver = appAgentResolver;
        this.appNeedFillings = appNeedFillings;
        this.appNeedNormalizer = new AppNeedNormalizer(
            appProjectAccess, callableWorkflowChecker, projectService, projectWorkflowService, workflowService);
        this.appProjectAccess = appProjectAccess;
        this.byteChefAppPlanNeeds = new ByteChefAppPlanNeeds(projectDeploymentService, projectService);
        this.nestedTransactionTemplate = new TransactionTemplate(platformTransactionManager);

        this.nestedTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);

        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    void checkProjectAgents(Project project, AppNeeds needs, List<String> problems) {
        Map<String, AgentNeed> agentNeeds = needs.agents();

        for (Map.Entry<String, AgentNeed> entry : agentNeeds.entrySet()) {
            try {
                appNeedNormalizer.checkStoredAgent(project, entry.getKey(), entry.getValue());
            } catch (ConfigurationException configurationException) {
                ByteChefAppPlanProblems.add(problems, "Agent '" + entry.getKey() + "'", configurationException);
            }
        }
    }

    String getAgentName(
        AppInstance appInstance, ByteChefAppCurrentPlan currentPlan, @Nullable Project project, PlannedAgent agent) {

        AgentNeed need = currentPlan.isUnchangedAgent(agent)
            ? getAcceptedNeed(currentPlan, agent.key()) : byteChefAppPlanNeeds.toAgentNeed(project, agent);

        return fetchLabel(appInstance, getAgentProject(project, agent), agent, need)
            .or(() -> Optional.ofNullable(need.label()))
            .orElse(agent.key());
    }

    List<PlannedAgentName> getAgentNames(
        AppInstance appInstance, @Nullable Project project, List<PlannedAgent> agents) {

        List<PlannedAgentName> agentNames = new ArrayList<>();

        for (PlannedAgent agent : agents) {
            if (agent == null || agent.key() == null || !isUuid(agent.workflowUuid())) {
                continue;
            }

            Project agentProject = getAgentProject(project, agent);

            if (agentProject == null ||
                !Objects.equals(agentProject.getWorkspaceId(), appInstance.getWorkspaceId())) {

                continue;
            }

            AgentNeed need = byteChefAppPlanNeeds.toAgentNeed(project, agent);

            fetchLabel(appInstance, agentProject, agent, need)
                .ifPresent(label -> agentNames.add(
                    new PlannedAgentName(agent.key(), label, agentProject.getName())));
        }

        return agentNames;
    }

    Map<String, List<Confirmed<AgentNeed>>> getAvailableAgents(
        Project project, AppInstance preview, AppNeeds acceptedNeeds, ConfirmedNeeds confirmedNeeds) {

        Map<String, List<Confirmed<AgentNeed>>> availableAgents = new LinkedHashMap<>(confirmedNeeds.agents());
        Map<String, AgentNeed> agentNeeds = acceptedNeeds.agents();

        for (Map.Entry<String, AgentNeed> entry : agentNeeds.entrySet()) {
            String key = entry.getKey();
            List<Confirmed<AgentNeed>> confirmedAgents = availableAgents.getOrDefault(key, List.of());

            if (!isAvailable(project, preview, entry.getValue(), confirmedAgents)) {
                availableAgents.remove(key);
            }
        }

        return availableAgents;
    }

    List<NeededAgent> getNeededAgents(
        Project project, AppInstance preview, AppNeeds acceptedNeeds, ConfirmedNeeds confirmedNeeds) {

        Map<String, List<Confirmed<AgentNeed>>> confirmedAgents = confirmedNeeds.agents();
        List<NeededAgent> neededAgents = new ArrayList<>();
        UUID projectUuid = UUID.fromString(project.getUuid());

        Map<String, AgentNeed> agentNeeds = acceptedNeeds.agents();

        for (Map.Entry<String, AgentNeed> entry : agentNeeds.entrySet()) {
            String key = entry.getKey();
            AgentNeed need = entry.getValue();

            if (Objects.equals(need.projectUuid(), projectUuid)) {
                neededAgents.add(
                    new NeededAgent(
                        key,
                        readProjectAgent(preview, project, need, preview.getWorkflowProjectDeploymentId())));
            } else {
                Long projectDeploymentId = AppNeedRules
                    .match(need, confirmedAgents.getOrDefault(key, List.of()), projectUuid)
                    .map(Confirmed::fillingId)
                    .orElse(null);

                neededAgents.add(new NeededAgent(key, readOtherAgent(preview, need, projectDeploymentId)));
            }
        }

        return neededAgents;
    }

    boolean isDeployedAgent(AppInstance appInstance, String workflowUuid, long projectDeploymentId) {
        AgentNeed need = byteChefAppPlanNeeds.toAgentNeed(
            null, new PlannedAgent(null, workflowUuid, projectDeploymentId));

        return appAgentResolver
            .resolve(appInstance.getWorkspaceId(), appInstance.getEnvironment(), projectDeploymentId, need)
            .isPresent();
    }

    boolean isProjectAgent(Project project, String workflowUuid) {
        return isUuid(workflowUuid) && projectWorkflowService
            .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), workflowUuid)
            .filter(ByteChefAppPlanAgents::isAgent)
            .isPresent();
    }

    List<PlannedAgentReview> review(
        App app, AppInstance appInstance, ByteChefAppCurrentPlan currentPlan, @Nullable Project project,
        ByteChefAppPlanDTO plan, boolean building, List<String> problems) {

        ByteChefAppPlanDTO currentPlanDTO = currentPlan.plan();
        List<PlannedAgent> agents = plan.agents();

        List<PlannedAgent> currentAgents = currentPlanDTO.agents();

        if (agents.size() > Math.max(MAX_AGENTS, currentAgents.size())) {
            problems.add("The plan can have at most %s agents".formatted(MAX_AGENTS));

            return List.of();
        }

        Set<String> keys = new HashSet<>();
        Map<String, AgentNeed> hiddenAgentNeeds = currentPlan.hiddenAgentNeeds();
        List<PlannedAgentReview> plannedAgentReviews = new ArrayList<>();
        boolean projectMissing = project == null && plan.projectId() != null;

        for (int index = 0; index < agents.size(); index++) {
            PlannedAgent agent = agents.get(index);

            if (agent == null) {
                problems.add("Agent %s is empty".formatted(index + 1));

                continue;
            }

            String key = agent.key();

            String label = ByteChefAppPlanProblems.getLabel(AGENT, index, key);

            boolean keyValid = ByteChefAppPlanProblems.checkKey(
                AGENT, label, key, keys, hiddenAgentNeeds.keySet(), problems);

            if (StringUtils.isBlank(agent.workflowUuid())) {
                problems.add(
                    "%s: an agent cannot be built here. Choose one that exists and give its workflowUuid"
                        .formatted(label));

                continue;
            }

            if (projectMissing && agent.projectDeploymentId() == null) {
                continue;
            }

            try {
                AgentNeed need = checkAgent(app, appInstance, currentPlan, project, agent);

                boolean unchanged = currentPlan.isUnchangedAgent(agent);

                if (!keyValid || (building && unchanged)) {
                    continue;
                }

                PlannedAgentReview plannedAgentReview = toPlannedAgentReview(appInstance, project, agent, need);

                plannedAgentReviews.add(plannedAgentReview);

                AppAgentAbilitiesDTO abilities = plannedAgentReview.abilities();

                if (!unchanged && abilities.state() != State.AVAILABLE) {
                    problems.add("%s: what the agent can do could not be read. Try again.".formatted(label));
                }
            } catch (ConfigurationException configurationException) {
                ByteChefAppPlanProblems.add(problems, label, configurationException);
            }
        }

        return plannedAgentReviews;
    }

    private AgentNeed checkAgent(
        App app, AppInstance appInstance, ByteChefAppCurrentPlan currentPlan, @Nullable Project project,
        PlannedAgent agent) {

        if (!isUuid(agent.workflowUuid())) {
            throw newPlanException("'%s' is not a workflowUuid", agent.workflowUuid());
        }

        AgentNeed need = byteChefAppPlanNeeds.toAgentNeed(project, agent);
        boolean unchanged = currentPlan.isUnchangedAgent(agent);

        Long projectDeploymentId = agent.projectDeploymentId();

        if (projectDeploymentId == null) {
            if (project == null) {
                throw newPlanException(
                    "the agent %s cannot be in the new project this plan creates. Give projectId, or a "
                        + "projectDeploymentId that runs it",
                    agent.workflowUuid());
            }

            return unchanged ? getAcceptedNeed(currentPlan, agent.key())
                : appNeedNormalizer.checkAgent(app, agent.key(), need);
        }

        if (project != null && Objects.equals(project.getUuid(), String.valueOf(need.projectUuid()))) {
            throw newPlanException(
                "the agent %s belongs to the app's own project. Plan it without projectDeploymentId",
                agent.workflowUuid());
        }

        if (unchanged) {
            return getAcceptedNeed(currentPlan, agent.key());
        }

        appNeedFillings.checkAgent(app, appInstance, agent.key(), need, projectDeploymentId);

        return need;
    }

    private Optional<String> fetchDraftWorkflowId(Project project, AgentNeed need) {
        return projectWorkflowService
            .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), need.workflowUuid())
            .filter(ByteChefAppPlanAgents::isAgent)
            .map(ProjectWorkflow::getWorkflowId);
    }

    private Optional<String> fetchLabel(
        AppInstance appInstance, @Nullable Project agentProject, PlannedAgent agent, AgentNeed need) {

        if (agentProject == null || !appProjectAccess.isAgentVisible(agentProject)) {
            return Optional.empty();
        }

        Long projectDeploymentId = agent.projectDeploymentId();

        if (projectDeploymentId == null) {
            return fetchDraftWorkflowId(agentProject, need)
                .flatMap(workflowService::fetchWorkflow)
                .map(Workflow::getLabel);
        }

        return appAgentResolver
            .resolve(appInstance.getWorkspaceId(), appInstance.getEnvironment(), projectDeploymentId, need)
            .map(ResolvedAgent::label);
    }

    private Optional<Project> fetchProject(long workspaceId, UUID projectUuid) {
        try {
            return Optional.of(projectService.getProject(projectUuid))
                .filter(project -> Objects.equals(project.getWorkspaceId(), workspaceId));
        } catch (IllegalArgumentException illegalArgumentException) {
            return Optional.empty();
        }
    }

    private static AgentNeed getAcceptedNeed(ByteChefAppCurrentPlan currentPlan, String key) {
        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();

        Map<String, AgentNeed> agentNeeds = acceptedNeeds.agents();

        return Objects.requireNonNull(agentNeeds.get(key), "agentNeed");
    }

    private @Nullable Project getAgentProject(@Nullable Project project, PlannedAgent agent) {
        Long projectDeploymentId = agent.projectDeploymentId();

        return projectDeploymentId == null
            ? project : byteChefAppPlanNeeds.fetchDeployedProject(projectDeploymentId);
    }

    private static boolean isAgent(ProjectWorkflow projectWorkflow) {
        return projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT;
    }

    private boolean isAvailable(
        Project project, AppInstance preview, AgentNeed need, List<Confirmed<AgentNeed>> confirmedAgents) {

        if (Objects.equals(project.getUuid(), String.valueOf(need.projectUuid()))) {
            Optional<String> workflowId = fetchDraftWorkflowId(project, need);

            return workflowId.isPresent();
        }

        Optional<Long> projectDeploymentId = AppNeedRules
            .match(need, confirmedAgents, UUID.fromString(project.getUuid()))
            .map(Confirmed::fillingId)
            .filter(fillingId -> appNeedFillings.fitsShape(preview, AppNeedFillings.AGENT, need, fillingId))
            .filter(fillingId -> projectWorkflowService
                .fetchProjectWorkflowWorkflowId(fillingId, need.workflowUuid())
                .isPresent());

        return projectDeploymentId.isPresent();
    }

    static boolean isUuid(String workflowUuid) {
        return AppNeedNormalizer.parseUuid(workflowUuid)
            .isPresent();
    }

    private static ConfigurationException newPlanException(String message, String workflowUuid) {
        return new ConfigurationException(message.formatted(workflowUuid), AppErrorType.APP_PLAN_INVALID);
    }

    private AppAgentAbilitiesDTO read(
        AppInstance appInstance, AgentNeed need, @Nullable Project project, @Nullable Long projectDeploymentId,
        Source otherSource) {

        if (project == null) {
            return AppAgentAbilitiesDTO.unavailable(need.label());
        }

        if (!appProjectAccess.isAgentVisible(project)) {
            return AppAgentAbilitiesDTO.hidden(need.label());
        }

        Source source = Source.DEPLOYED;
        Optional<String> workflowId = Optional.empty();

        if (projectDeploymentId != null) {
            workflowId = appAgentResolver
                .resolve(appInstance.getWorkspaceId(), appInstance.getEnvironment(), projectDeploymentId, need)
                .map(ResolvedAgent::workflowId);
        }

        if (workflowId.isEmpty() && otherSource == Source.DRAFT) {
            source = Source.DRAFT;
            workflowId = fetchDraftWorkflowId(project, need);
        } else if (projectDeploymentId == null && otherSource == Source.PUBLISHED) {
            source = Source.PUBLISHED;
            workflowId = appAgentAbilitiesReader.fetchPublishedWorkflowId(project, need.workflowUuid());
        }

        if (workflowId.isEmpty()) {
            return AppAgentAbilitiesDTO.unavailable(need.label());
        }

        return appAgentAbilitiesReader.read(
            appInstance.getWorkspaceId(), workflowId.get(), source, appProjectAccess::isAgentVisible);
    }

    private AppAgentAbilitiesDTO readInNestedTransaction(
        AppInstance appInstance, AgentNeed need, @Nullable Project project, @Nullable Long projectDeploymentId,
        Source otherSource) {

        return readInNestedTransaction(need, () -> read(appInstance, need, project, projectDeploymentId, otherSource));
    }

    private AppAgentAbilitiesDTO readInNestedTransaction(
        AgentNeed need, Supplier<AppAgentAbilitiesDTO> abilitiesSupplier) {

        try {
            return nestedTransactionTemplate.execute(transactionStatus -> {
                transactionStatus.setRollbackOnly();

                return abilitiesSupplier.get();
            });
        } catch (RuntimeException runtimeException) {
            log.warn("Could not read what the agent {} can do", need.workflowUuid(), runtimeException);

            return AppAgentAbilitiesDTO.unreadable(need.label());
        }
    }

    private AppAgentAbilitiesDTO readOtherAgent(
        AppInstance appInstance, AgentNeed need, @Nullable Long projectDeploymentId) {

        return readInNestedTransaction(need, () -> {
            Project project = fetchProject(appInstance.getWorkspaceId(), need.projectUuid())
                .orElse(null);

            return read(appInstance, need, project, projectDeploymentId, Source.PUBLISHED);
        });
    }

    private AppAgentAbilitiesDTO readProjectAgent(
        AppInstance appInstance, Project project, AgentNeed need, @Nullable Long projectDeploymentId) {

        return readInNestedTransaction(appInstance, need, project, projectDeploymentId, Source.DRAFT);
    }

    private PlannedAgentReview toPlannedAgentReview(
        AppInstance appInstance, @Nullable Project project, PlannedAgent agent, AgentNeed need) {

        Long projectDeploymentId = agent.projectDeploymentId();

        if (projectDeploymentId == null) {
            return new PlannedAgentReview(
                agent.key(), project.getName(), readProjectAgent(appInstance, project, need, null));
        }

        Project agentProject = byteChefAppPlanNeeds.fetchDeployedProject(projectDeploymentId);

        String projectName = agentProject != null && appProjectAccess.isProjectAccessible(agentProject)
            ? agentProject.getName() : null;

        return new PlannedAgentReview(
            agent.key(), projectName,
            readInNestedTransaction(appInstance, need, agentProject, projectDeploymentId, Source.PUBLISHED));
    }
}
