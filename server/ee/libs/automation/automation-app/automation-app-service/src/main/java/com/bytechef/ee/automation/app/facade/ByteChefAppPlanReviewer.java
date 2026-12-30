/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlanLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlannedAgentReview;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.ByteChefAppPlanLinks.ResolvedLink;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.domain.ColumnType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class ByteChefAppPlanReviewer {

    private static final int MAX_NAME_LENGTH = 256;
    private static final int MAX_PURPOSE_LENGTH = 500;
    private static final int MAX_SCREEN_LENGTH = 200;
    private static final int MAX_SCREENS = 20;
    private static final int MAX_WORKFLOWS = 20;
    private static final String PROJECT_CREATE = "PROJECT_CREATE";
    private static final String WORKFLOW = "Workflow";

    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final AppNeedFillings appNeedFillings;
    private final AppNeedNormalizer appNeedNormalizer;
    private final AppProjectAccess appProjectAccess;
    private final AppService appService;
    private final ByteChefAppPlanAgents byteChefAppPlanAgents;
    private final ByteChefAppPlanNeeds byteChefAppPlanNeeds;
    private final ByteChefAppPlanTableReviewer byteChefAppPlanTableReviewer;
    private final PermissionService permissionService;
    private final ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    ByteChefAppPlanReviewer(
        AppCallableWorkflowResolver appCallableWorkflowResolver, AppNeedFillings appNeedFillings,
        AppProjectAccess appProjectAccess, AppService appService, ByteChefAppPlanAgents byteChefAppPlanAgents,
        CallableWorkflowChecker callableWorkflowChecker,
        ObjectProvider<DataTableService> dataTableServiceProvider,
        ObjectProvider<DataTableWebhookService> dataTableWebhookServiceProvider, PermissionService permissionService,
        ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider,
        ProjectDeploymentService projectDeploymentService, ProjectOwnershipService projectOwnershipService,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.appNeedFillings = appNeedFillings;
        this.appNeedNormalizer = new AppNeedNormalizer(
            appProjectAccess, callableWorkflowChecker, projectService, projectWorkflowService, workflowService);
        this.appProjectAccess = appProjectAccess;
        this.appService = appService;
        this.byteChefAppPlanAgents = byteChefAppPlanAgents;
        this.byteChefAppPlanNeeds = new ByteChefAppPlanNeeds(projectDeploymentService, projectService);
        this.byteChefAppPlanTableReviewer = new ByteChefAppPlanTableReviewer(
            appProjectAccess, byteChefAppPlanNeeds, dataTableServiceProvider, dataTableWebhookServiceProvider,
            permissionService, projectWorkflowService, workflowService);
        this.permissionService = permissionService;
        this.projectCodeWorkflowInfoSupplierProvider = projectCodeWorkflowInfoSupplierProvider;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    ByteChefAppPlanNamesDTO getNames(long workspaceId, @Nullable App app, ByteChefAppPlanDTO plan) {
        Long projectId = app == null ? plan.projectId() : app.getProjectId();

        Project project = projectId == null ? null : fetchProject(workspaceId, projectId).orElse(null);

        AppInstance appInstance = newAppInstance(workspaceId);

        Map<String, String> workflowNames = new LinkedHashMap<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            if (workflow != null && workflow.key() != null &&
                ByteChefAppPlanAgents.isUuid(workflow.workflowUuid()) &&
                isWorkflowNameVisible(appInstance, project, workflow)) {

                fetchCallableWorkflow(appInstance, project, workflow)
                    .ifPresent(callableWorkflow -> workflowNames.put(workflow.key(), callableWorkflow.label()));
            }
        }

        return new ByteChefAppPlanNamesDTO(
            app == null || project == null ? null : app.getName(), project == null ? null : project.getId(),
            project == null ? null : project.getName(),
            byteChefAppPlanTableReviewer.getTableNames(appInstance, plan.tables()), workflowNames,
            byteChefAppPlanAgents.getAgentNames(appInstance, project, plan.agents()));
    }

    ByteChefAppPlanReviewDTO review(
        long workspaceId, @Nullable App existingApp, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {

        return review(workspaceId, existingApp, currentPlan, plan, false);
    }

    private ByteChefAppPlanReviewDTO review(
        long workspaceId, @Nullable App existingApp, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan,
        boolean building) {

        List<String> problems = new ArrayList<>();

        Project project = getProject(workspaceId, existingApp, plan, problems);

        if (existingApp == null && plan.projectId() == null &&
            !permissionService.hasWorkspaceScope(workspaceId, PROJECT_CREATE)) {

            problems.add(
                ("The plan creates a project, but you do not have %s in the workspace. Plan the app with the projectId "
                    + "of an existing project").formatted(PROJECT_CREATE));
        }

        reviewName(workspaceId, existingApp, currentPlan, project, plan, problems);
        reviewDescription(currentPlan, plan.description(), problems);
        reviewScreens(plan.screens(), problems);

        App app = existingApp == null ? newApp(workspaceId, project) : existingApp;

        AppInstance appInstance = newAppInstance(workspaceId);

        Map<String, String> tableNames = new LinkedHashMap<>();
        Map<String, List<String>> fileColumnNames = new LinkedHashMap<>();
        Map<String, List<String>> triggeredWorkflowNames = new LinkedHashMap<>();
        Map<String, Map<String, ResolvedLink>> links = new LinkedHashMap<>();

        Map<String, TableNeed> tableNeeds = byteChefAppPlanTableReviewer.review(
            appInstance, currentPlan, plan.tables(), tableNames, fileColumnNames, triggeredWorkflowNames, links,
            problems);

        Map<String, String> workflowNames = reviewWorkflows(
            app, appInstance, currentPlan, project, plan, problems);

        List<PlannedAgentReview> plannedAgentReviews = byteChefAppPlanAgents.review(
            app, appInstance, currentPlan, project, plan, building, problems);

        List<String> changes = problems.isEmpty() && !building
            ? getChanges(appInstance, currentPlan, project, plan, tableNeeds, links) : List.of();

        return new ByteChefAppPlanReviewDTO(
            problems, project == null ? null : project.getName(), tableNames, fileColumnNames, workflowNames,
            triggeredWorkflowNames, changes, List.of(), false, false, getPlanLinks(tableNeeds, links),
            plannedAgentReviews);
    }

    ByteChefAppPlanReviewDTO reviewForBuild(
        long workspaceId, @Nullable App existingApp, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {

        return review(workspaceId, existingApp, currentPlan, plan, true);
    }

    private Optional<CallableWorkflow> fetchCallableWorkflow(
        AppInstance appInstance, @Nullable Project project, PlannedWorkflow workflow) {

        Long projectDeploymentId = workflow.projectDeploymentId();

        if (projectDeploymentId != null) {
            return appCallableWorkflowResolver.resolve(
                appInstance.getWorkspaceId(), appInstance.getEnvironment(), projectDeploymentId,
                workflow.workflowUuid());
        }

        return project == null ? Optional.empty() : fetchProjectWorkflow(project, workflow.workflowUuid());
    }

    private Optional<Project> fetchProject(long workspaceId, long projectId) {
        return projectService.fetchProject(projectId)
            .filter(project -> Objects.equals(project.getWorkspaceId(), workspaceId))
            .filter(appProjectAccess::isProjectAccessible);
    }

    private Optional<CallableWorkflow> fetchProjectWorkflow(Project project, String workflowUuid) {
        return projectWorkflowService
            .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), workflowUuid)
            .map(ProjectWorkflow::getWorkflowId)
            .flatMap(appCallableWorkflowResolver::fetchCallableWorkflow);
    }

    private @Nullable Project getProject(
        long workspaceId, @Nullable App existingApp, ByteChefAppPlanDTO plan, List<String> problems) {

        Long projectId = plan.projectId();

        if (existingApp != null) {
            if (projectId != null && !Objects.equals(projectId, existingApp.getProjectId())) {
                problems.add(
                    "The app belongs to project %s and cannot move to project %s".formatted(
                        existingApp.getProjectId(), projectId));
            }

            projectId = existingApp.getProjectId();
        }

        if (projectId == null) {
            return null;
        }

        Optional<Project> fetchedProject = fetchProject(workspaceId, projectId);

        if (fetchedProject.isEmpty()) {
            problems.add("Project %s not found".formatted(projectId));

            return null;
        }

        Project project = fetchedProject.get();

        reviewProject(project, plan.workflows(), problems);

        return project;
    }

    private List<String> getChanges(
        AppInstance appInstance, ByteChefAppCurrentPlan currentPlan, @Nullable Project project,
        ByteChefAppPlanDTO plan, Map<String, TableNeed> tableNeeds, Map<String, Map<String, ResolvedLink>> links) {

        return ByteChefAppPlanChanges.getChanges(
            currentPlan, plan, tableNeeds, links,
            table -> byteChefAppPlanTableReviewer.getTableName(appInstance, table),
            workflow -> getWorkflowName(appInstance, project, workflow),
            agent -> byteChefAppPlanAgents.getAgentName(appInstance, currentPlan, project, agent));
    }

    private static List<PlanLink> getPlanLinks(
        Map<String, TableNeed> tableNeeds, Map<String, Map<String, ResolvedLink>> links) {

        List<PlanLink> planLinks = new ArrayList<>();

        for (Map.Entry<String, Map<String, ResolvedLink>> entry : links.entrySet()) {
            String key = entry.getKey();
            TableNeed tableNeed = tableNeeds.get(key);
            Map<String, ResolvedLink> linksOfTable = entry.getValue();

            for (Map.Entry<String, ResolvedLink> linkEntry : linksOfTable.entrySet()) {
                String linkColumn = linkEntry.getKey();
                ResolvedLink resolvedLink = linkEntry.getValue();

                LinkNeed link = resolvedLink.need();

                Map<String, ColumnType> linkedColumns = link.columns();

                planLinks.add(
                    new PlanLink(
                        key, linkColumn, link.tableName(), List.copyOf(linkedColumns.keySet()), link.labelColumn(),
                        AppDataTableBindingRules.isWritable(tableNeed, linkColumn), resolvedLink.blocksDeletes()));
            }
        }

        return planLinks;
    }

    private String getWorkflowName(AppInstance appInstance, @Nullable Project project, PlannedWorkflow workflow) {
        return fetchCallableWorkflow(appInstance, project, workflow)
            .map(CallableWorkflow::label)
            .orElse(workflow.key());
    }

    private static boolean hasControlCharacter(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (Character.isISOControl(text.charAt(index))) {
                return true;
            }
        }

        return false;
    }

    private boolean isInDraft(Project project, String workflowUuid) {
        Optional<ProjectWorkflow> projectWorkflow = projectWorkflowService.fetchProjectWorkflow(
            project.getId(), project.getLastProjectVersion(), workflowUuid);

        return projectWorkflow.isPresent();
    }

    private static boolean isNew(@Nullable PlannedWorkflow workflow) {
        return workflow != null && workflow.workflowUuid() == null && workflow.projectDeploymentId() == null;
    }

    private boolean isWorkflowNameVisible(
        AppInstance appInstance, @Nullable Project project, PlannedWorkflow workflow) {

        Long projectDeploymentId = workflow.projectDeploymentId();

        Project workflowProject = projectDeploymentId == null
            ? project : byteChefAppPlanNeeds.fetchDeployedProject(projectDeploymentId);

        if (workflowProject == null ||
            !Objects.equals(workflowProject.getWorkspaceId(), appInstance.getWorkspaceId()) ||
            !appProjectAccess.isProjectAccessible(workflowProject)) {

            return false;
        }

        boolean agent = projectDeploymentId == null
            ? byteChefAppPlanAgents.isProjectAgent(workflowProject, workflow.workflowUuid())
            : byteChefAppPlanAgents.isDeployedAgent(appInstance, workflow.workflowUuid(), projectDeploymentId);

        return !agent || appProjectAccess.isAgentVisible(workflowProject);
    }

    private static App newApp(long workspaceId, @Nullable Project project) {
        App app = new App();

        app.setKind(AppKind.BYTECHEF);
        app.setWorkspaceId(workspaceId);

        if (project != null) {
            app.setProjectId(project.getId());
        }

        return app;
    }

    private static AppInstance newAppInstance(long workspaceId) {
        AppInstance appInstance = new AppInstance();

        appInstance.setEnvironment(Environment.DEVELOPMENT);
        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);
        appInstance.setWorkspaceId(workspaceId);

        return appInstance;
    }

    private static void reviewDescription(
        ByteChefAppCurrentPlan currentPlan, @Nullable String description, List<String> problems) {

        ByteChefAppPlanDTO currentPlanDTO = currentPlan.plan();

        if (description != null && !description.equals(currentPlanDTO.description())
            && hasControlCharacter(description)) {
            problems.add("The description of the app must not contain a control character, such as a line break");
        }
    }

    private void reviewName(
        long workspaceId, @Nullable App existingApp, ByteChefAppCurrentPlan currentPlan, @Nullable Project project,
        ByteChefAppPlanDTO plan, List<String> problems) {

        String name = plan.name();
        ByteChefAppPlanDTO currentPlanDTO = currentPlan.plan();
        boolean unchanged = Objects.equals(name, currentPlanDTO.name());

        if (StringUtils.isBlank(name)) {
            problems.add("The app needs a name");
        } else if (!unchanged && name.length() > MAX_NAME_LENGTH) {
            problems.add("The name of the app must not be longer than %s characters".formatted(MAX_NAME_LENGTH));
        } else if (!unchanged && hasControlCharacter(name)) {
            problems.add("The name of the app must not contain a control character");
        } else if (project != null) {
            reviewNameInProject(existingApp, project, name, problems);
        } else if (plan.projectId() == null) {
            reviewNameOfNewProject(workspaceId, name, problems);
        }
    }

    private void reviewNameInProject(
        @Nullable App existingApp, Project project, String name, List<String> problems) {

        for (App app : appService.getProjectApps(project.getId())) {
            boolean sameApp = existingApp != null && Objects.equals(app.getId(), existingApp.getId());

            if (!sameApp && name.equals(app.getName())) {
                problems.add(
                    ("The project '%s' already has an app named '%s', app %s. For a new app choose another name. "
                        + "Change app %s only if the person asked to change that app.").formatted(
                            project.getName(), name, app.getId(), app.getId()));
            }
        }
    }

    private void reviewNameOfNewProject(long workspaceId, String name, List<String> problems) {
        List<Project> projects = projectService.getProjects(projectService.getWorkspaceProjectIds(workspaceId));

        List<Project> sameNameProjects = projects.stream()
            .filter(project -> name.equalsIgnoreCase(project.getName()))
            .toList();

        if (sameNameProjects.isEmpty()) {
            return;
        }

        Optional<Project> accessibleProject = sameNameProjects.stream()
            .filter(appProjectAccess::isProjectAccessible)
            .findFirst();

        if (accessibleProject.isPresent()) {
            Project project = accessibleProject.get();

            problems.add(
                ("The app gets a project of its own name, but the project '%s' already exists. Use it with projectId "
                    + "%s, or choose another name").formatted(project.getName(), project.getId()));
        } else {
            problems.add(
                ("The app gets a project of its own name, but '%s' is already taken in the workspace. Choose another "
                    + "name").formatted(name));
        }
    }

    private void reviewProject(Project project, List<PlannedWorkflow> workflows, List<String> problems) {
        try {
            AppProjectChecks.checkSupported(projectOwnershipService, project.getId());
        } catch (ConfigurationException configurationException) {
            problems.add(configurationException.getMessage());

            return;
        }

        boolean hasNewWorkflow = workflows.stream()
            .anyMatch(ByteChefAppPlanReviewer::isNew);

        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
            projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

        if (!hasNewWorkflow || projectCodeWorkflowInfoSupplier == null) {
            return;
        }

        Optional<CodeWorkflowInfo> codeWorkflowInfo = projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(
            project.getId());

        if (codeWorkflowInfo.isPresent()) {
            problems.add(
                "The workflows of the project '%s' are written in code, so no new workflow can be added to it"
                    .formatted(project.getName()));
        }
    }

    private static void reviewScreens(List<String> screens, List<String> problems) {
        if (screens.size() > MAX_SCREENS) {
            problems.add("The plan can have at most %s screens".formatted(MAX_SCREENS));

            return;
        }

        for (int index = 0; index < screens.size(); index++) {
            String screen = screens.get(index);

            if (StringUtils.isBlank(screen)) {
                problems.add("Screen %s is empty".formatted(index + 1));
            } else if (screen.length() > MAX_SCREEN_LENGTH) {
                problems.add(
                    "Screen %s must not be longer than %s characters".formatted(index + 1, MAX_SCREEN_LENGTH));
            }
        }
    }

    private Map<String, String> reviewWorkflows(
        App app, AppInstance appInstance, ByteChefAppCurrentPlan currentPlan, @Nullable Project project,
        ByteChefAppPlanDTO plan, List<String> problems) {

        ByteChefAppPlanDTO currentAppPlan = currentPlan.plan();
        List<PlannedWorkflow> workflows = plan.workflows();

        List<PlannedWorkflow> currentWorkflows = currentAppPlan.workflows();

        if (workflows.size() > Math.max(MAX_WORKFLOWS, currentWorkflows.size())) {
            problems.add("The plan can have at most %s workflows".formatted(MAX_WORKFLOWS));

            return Map.of();
        }

        Set<String> keys = new HashSet<>();
        Map<String, WorkflowNeed> hiddenWorkflowNeeds = currentPlan.hiddenWorkflowNeeds();
        Map<String, String> workflowNames = new LinkedHashMap<>();
        boolean projectMissing = project == null && plan.projectId() != null;

        for (int index = 0; index < workflows.size(); index++) {
            PlannedWorkflow workflow = workflows.get(index);

            if (workflow == null) {
                problems.add("Workflow %s is empty".formatted(index + 1));

                continue;
            }

            String key = workflow.key();

            String label = ByteChefAppPlanProblems.getLabel(WORKFLOW, index, key);

            boolean keyValid = ByteChefAppPlanProblems.checkKey(
                WORKFLOW, label, key, keys, hiddenWorkflowNeeds.keySet(), problems);

            reviewPurpose(label, workflow, problems);

            if (isNew(workflow)) {
                continue;
            }

            if (workflow.workflowUuid() == null) {
                problems.add("%s: projectDeploymentId needs a workflowUuid".formatted(label));

                continue;
            }

            if (projectMissing && workflow.projectDeploymentId() == null) {
                continue;
            }

            try {
                Optional<CallableWorkflow> callableWorkflow = reviewExistingWorkflow(
                    app, appInstance, currentPlan, project, workflow);

                if (keyValid && callableWorkflow.isPresent()) {
                    CallableWorkflow existingWorkflow = callableWorkflow.get();

                    workflowNames.put(key, existingWorkflow.label());
                }
            } catch (ConfigurationException configurationException) {
                ByteChefAppPlanProblems.add(problems, label, configurationException);
            }
        }

        return workflowNames;
    }

    private Optional<CallableWorkflow> reviewExistingWorkflow(
        App app, AppInstance appInstance, ByteChefAppCurrentPlan currentPlan, @Nullable Project project,
        PlannedWorkflow workflow) {

        WorkflowNeed workflowNeed = byteChefAppPlanNeeds.toWorkflowNeed(project, workflow);

        Long projectDeploymentId = workflow.projectDeploymentId();

        if (projectDeploymentId == null) {
            if (project == null) {
                throw newPlanException(
                    "the workflow %s cannot be in the new project this plan creates. Give projectId, or a "
                        + "projectDeploymentId that runs it",
                    workflow.workflowUuid());
            }

            boolean unchanged = currentPlan.isUnchangedWorkflow(workflow);

            if (!unchanged && byteChefAppPlanAgents.isProjectAgent(project, workflow.workflowUuid())) {
                throw newAgentException(workflow.workflowUuid());
            }

            if (!unchanged || isInDraft(project, workflow.workflowUuid())) {
                appNeedNormalizer.checkWorkflow(app, workflowNeed);
            }

            return fetchProjectWorkflow(project, workflow.workflowUuid());
        }

        if (project != null && Objects.equals(project.getUuid(), String.valueOf(workflowNeed.projectUuid()))) {
            throw newPlanException(
                "the workflow %s belongs to the app's own project. Plan it without projectDeploymentId",
                workflow.workflowUuid());
        }

        if (!currentPlan.isUnchangedWorkflow(workflow)) {
            appNeedFillings.checkWorkflow(app, appInstance, workflowNeed, projectDeploymentId);

            if (byteChefAppPlanAgents.isDeployedAgent(appInstance, workflow.workflowUuid(), projectDeploymentId)) {
                throw newAgentException(workflow.workflowUuid());
            }
        }

        return appCallableWorkflowResolver.resolve(
            appInstance.getWorkspaceId(), appInstance.getEnvironment(), projectDeploymentId, workflow.workflowUuid());
    }

    private static ConfigurationException newAgentException(String workflowUuid) {
        return newPlanException("the workflow %s is an agent. Plan it under agents", workflowUuid);
    }

    private static ConfigurationException newPlanException(String message, String workflowUuid) {
        return new ConfigurationException(message.formatted(workflowUuid), AppErrorType.APP_PLAN_INVALID);
    }

    private static void reviewPurpose(String label, PlannedWorkflow workflow, List<String> problems) {
        String purpose = workflow.purpose();

        if (isNew(workflow) && StringUtils.isBlank(purpose)) {
            problems.add("%s: a new workflow needs a purpose".formatted(label));
        } else if (purpose != null && purpose.length() > MAX_PURPOSE_LENGTH) {
            problems.add(
                "%s: the purpose must not be longer than %s characters".formatted(label, MAX_PURPOSE_LENGTH));
        }
    }
}
