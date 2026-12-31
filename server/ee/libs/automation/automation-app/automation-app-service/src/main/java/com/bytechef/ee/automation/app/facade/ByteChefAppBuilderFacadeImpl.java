/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLinkTarget;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlanLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.dto.ProposedAppNeeds;
import com.bytechef.ee.automation.app.dto.WantedAppNeedsDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.facade.ByteChefAppPlanLinks.ResolvedLink;
import com.bytechef.ee.automation.app.facade.ByteChefAppWorkflowDeployer.OpenPlanSteps;
import com.bytechef.ee.automation.app.facade.ByteChefAppWorkflowDeployer.WorkflowDeployment;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppBuilderPlanService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.ee.automation.app.workflow.AppWorkflowSchemas;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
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
@Transactional
@ConditionalOnEEVersion
public class ByteChefAppBuilderFacadeImpl implements ByteChefAppBuilderFacade {

    private static final String PLAN_CHANGED_MESSAGE =
        "The app was changed since its plan was read. Call getByteChefApp again and apply the change to the new plan";

    private final AppAuditPublisher appAuditPublisher;
    private final AppBuilderPlanService appBuilderPlanService;
    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final AppDraftFacade appDraftFacade;
    private final AppFacade appFacade;
    private final AppInstanceService appInstanceService;
    private final AppNeedFillings appNeedFillings;
    private final AppNeedNormalizer appNeedNormalizer;
    private final AppPreviewFacade appPreviewFacade;
    private final AppProjectAccess appProjectAccess;
    private final AppService appService;
    private final ByteChefAppDraftFiles byteChefAppDraftFiles;
    private final ByteChefAppPlanAgents byteChefAppPlanAgents;
    private final ByteChefAppPlanLinks byteChefAppPlanLinks;
    private final ByteChefAppPlanNeeds byteChefAppPlanNeeds;
    private final ByteChefAppPlanReviewer byteChefAppPlanReviewer;
    private final ByteChefAppWorkflowDeployer byteChefAppWorkflowDeployer;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;
    private final ProjectDeploymentService projectDeploymentService;
    private final ObjectProvider<ProjectFacade> projectFacadeProvider;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final ObjectProvider<WorkspaceDataTableFacade> workspaceDataTableFacadeProvider;

    @SuppressFBWarnings("EI")
    public ByteChefAppBuilderFacadeImpl(
        AppAuditPublisher appAuditPublisher, AppBuilderPlanService appBuilderPlanService,
        AppCallableWorkflowResolver appCallableWorkflowResolver, AppDraftFacade appDraftFacade, AppFacade appFacade,
        AppInstanceService appInstanceService,
        AppNeedFillings appNeedFillings, AppPreviewFacade appPreviewFacade, AppProjectAccess appProjectAccess,
        AppService appService, ObjectProvider<AssetFileService> assetFileServiceProvider,
        ObjectProvider<AssetFileSystemFacade> assetFileSystemFacadeProvider,
        ByteChefAppPlanAgents byteChefAppPlanAgents, ByteChefAppPlanReviewer byteChefAppPlanReviewer,
        ByteChefAppWorkflowDeployer byteChefAppWorkflowDeployer,
        CallableWorkflowChecker callableWorkflowChecker, ObjectProvider<DataTableService> dataTableServiceProvider,
        ProjectDeploymentService projectDeploymentService, ObjectProvider<ProjectFacade> projectFacadeProvider,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService,
        ObjectProvider<WorkspaceDataTableFacade> workspaceDataTableFacadeProvider) {

        this.appAuditPublisher = appAuditPublisher;
        this.appBuilderPlanService = appBuilderPlanService;
        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.appDraftFacade = appDraftFacade;
        this.appFacade = appFacade;
        this.appInstanceService = appInstanceService;
        this.appNeedFillings = appNeedFillings;
        this.appNeedNormalizer = new AppNeedNormalizer(
            appProjectAccess, callableWorkflowChecker, projectService, projectWorkflowService, workflowService);
        this.appPreviewFacade = appPreviewFacade;
        this.appProjectAccess = appProjectAccess;
        this.appService = appService;
        this.byteChefAppDraftFiles = new ByteChefAppDraftFiles(
            assetFileServiceProvider, assetFileSystemFacadeProvider);
        this.byteChefAppPlanAgents = byteChefAppPlanAgents;
        this.byteChefAppPlanLinks = new ByteChefAppPlanLinks(dataTableServiceProvider);
        this.projectDeploymentService = projectDeploymentService;
        this.byteChefAppPlanNeeds = new ByteChefAppPlanNeeds(projectDeploymentService, projectService);
        this.byteChefAppPlanReviewer = byteChefAppPlanReviewer;
        this.byteChefAppWorkflowDeployer = byteChefAppWorkflowDeployer;
        this.dataTableServiceProvider = dataTableServiceProvider;
        this.projectFacadeProvider = projectFacadeProvider;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workspaceDataTableFacadeProvider = workspaceDataTableFacadeProvider;
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'APP_MANAGE', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public ByteChefAppBuilderStateDTO createApp(long workspaceId, ByteChefAppPlanDTO plan) {
        Long plannedProjectId = plan.projectId();

        if (plannedProjectId != null) {
            appProjectAccess.checkProjectAccess(plannedProjectId);
            appService.lockProject(plannedProjectId);
        }

        ByteChefAppPlanReviewDTO review = checkPlan(workspaceId, null, ByteChefAppCurrentPlan.empty(), plan);

        ByteChefAppPlanDTO builtPlan = ByteChefAppPlanNeeds.toBuiltPlan(
            plan, createDataTables(workspaceId, plan.tables(), review.links()));

        long projectId = plannedProjectId == null ? createProject(workspaceId, plan.name()) : plannedProjectId;

        AppDTO app = appFacade.createApp(
            projectId, plan.name(), plan.description(), AppKind.BYTECHEF, null, false);

        long appId = app.id();

        Project project = projectService.getProject(projectId);

        appDraftFacade.updateNeeds(appId, getNeeds(project, ByteChefAppCurrentPlan.empty(), builtPlan));
        appPreviewFacade.setChoices(appId, getChoices(builtPlan), null);

        App createdApp = appService.getApp(appId);

        AppBuilderPlan appBuilderPlan = savePlan(
            createdApp,
            new AppBuilderPlan(
                appId, JsonUtils.write(builtPlan), plannedProjectId == null, getWorkflowUuids(project)));

        byteChefAppPlanLinks.checkTargets(workspaceId, builtPlan.tables());

        return toState(createdApp, appBuilderPlan);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'APP_MANAGE', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppDraftDTO createProposedApp(long workspaceId, WantedAppNeedsDTO wantedNeeds) {
        ByteChefAppPlanDTO plan = wantedNeeds.plan();
        Long projectId = plan.projectId();

        if (projectId == null) {
            throw newPlanException("Give the projectId of the project the app belongs to");
        }

        checkNothingNew(plan);

        appProjectAccess.checkProjectAccess(projectId);
        appService.lockProject(projectId);

        checkPlan(workspaceId, null, ByteChefAppCurrentPlan.empty(), plan);
        checkWorkflowProjectDeployment(projectId, wantedNeeds.workflowProjectDeploymentId());

        AppDTO app = appFacade.createApp(projectId, plan.name(), plan.description(), AppKind.BYTECHEF, null, false);

        long appId = app.id();

        Project project = projectService.getProject(projectId);

        AppDraftDTO appDraft = appDraftFacade.proposeNeeds(
            appId,
            new ProposedAppNeeds(
                getNeeds(project, ByteChefAppCurrentPlan.empty(), plan), toPlanOfNeeds(plan), getChoices(plan),
                wantedNeeds.workflowProjectDeploymentId()),
            AppNeedRules.hashWithSchemas(AppNeeds.empty()));

        savePlan(
            appService.getApp(appId),
            new AppBuilderPlan(appId, JsonUtils.write(plan), false, getWorkflowUuids(project)));

        byteChefAppPlanLinks.checkTargets(workspaceId, plan.tables());

        return appDraft;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public ByteChefAppWorkflowDeploymentDTO deployWorkflows(long appId, Map<String, String> workflowUuids) {
        App app = lockByteChefApp(appId);

        AppBuilderPlan appBuilderPlan = fetchAppBuilderPlan(appId);

        List<String> pendingWorkflowKeys = ByteChefAppCurrentPlan.getPendingWorkflowKeys(app, appBuilderPlan);

        needProjectWorkflows(app, appBuilderPlan, workflowUuids);

        app = appService.getApp(appId);

        if (appBuilderPlan != null && !pendingWorkflowKeys.isEmpty()) {
            ByteChefAppPlanDTO plan = ByteChefAppCurrentPlan.withWorkflowUuids(
                ByteChefAppCurrentPlan.readPlan(appBuilderPlan), pendingWorkflowKeys,
                ByteChefAppCurrentPlan.getAcceptedNeeds(app));

            appBuilderPlan.setPlan(JsonUtils.write(plan));

            appBuilderPlan = appBuilderPlanService.save(appBuilderPlan);
        }

        WorkflowDeployment workflowDeployment = byteChefAppWorkflowDeployer.deploy(
            app, getPreview(appId), appBuilderPlan, getPlannedWorkflowUuids(app, appBuilderPlan));

        Long projectDeploymentId = workflowDeployment.projectDeploymentId();

        if (projectDeploymentId != null) {
            appPreviewFacade.setChoices(appId, AppNeedChoices.empty(), projectDeploymentId);
        }

        if (appBuilderPlan != null && workflowDeployment.planUsed()) {
            appBuilderPlan.setPlanDeploymentDone(true);

            appBuilderPlan = appBuilderPlanService.save(appBuilderPlan);
        }

        return new ByteChefAppWorkflowDeploymentDTO(
            workflowDeployment.outcome(), workflowDeployment.message(), toState(app, appBuilderPlan));
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'APP_MANAGE', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(readOnly = true)
    public List<ByteChefAppSummaryDTO> getApps(long workspaceId) {
        List<App> apps = appService.getApps(workspaceId)
            .stream()
            .filter(app -> app.getKind() == AppKind.BYTECHEF)
            .toList();

        List<App> accessibleApps = appProjectAccess.filterAccessible(workspaceId, apps);

        List<Long> appIds = accessibleApps.stream()
            .map(App::getId)
            .toList();

        Map<Long, AppBuilderPlan> appBuilderPlans = new HashMap<>();

        for (AppBuilderPlan appBuilderPlan : appBuilderPlanService.getAppBuilderPlans(appIds)) {
            appBuilderPlans.put(appBuilderPlan.getAppId(), appBuilderPlan);
        }

        return accessibleApps.stream()
            .map(app -> toSummary(app, appBuilderPlans.get(app.getId())))
            .sorted(Comparator.comparing(ByteChefAppSummaryDTO::name))
            .toList();
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(readOnly = true)
    public ByteChefAppPlanNamesDTO getChangedPlanNames(long workspaceId, long appId, ByteChefAppPlanDTO plan) {
        App app = getByteChefApp(appId);

        if (app.getWorkspaceId() != workspaceId) {
            throw new ConfigurationException("App %s not found".formatted(appId), AppErrorType.APP_NOT_FOUND);
        }

        return byteChefAppPlanReviewer.getNames(workspaceId, app, plan);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'APP_MANAGE', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(readOnly = true)
    public ByteChefAppPlanNamesDTO getNewPlanNames(long workspaceId, ByteChefAppPlanDTO plan) {
        return byteChefAppPlanReviewer.getNames(workspaceId, null, plan);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public ByteChefAppBuilderStateDTO getState(long appId) {
        App app = getByteChefApp(appId);

        return toState(app, fetchAppBuilderPlan(appId));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppDraftDTO proposeNeeds(
        long appId, WantedAppNeedsDTO wantedNeeds, String expectedNeedsSha256, String expectedPlanSha256) {

        ByteChefAppPlanDTO wantedPlan = wantedNeeds.plan();

        checkNothingNew(wantedPlan);

        App app = getByteChefApp(appId);

        appService.lockProject(app.getProjectId());
        appService.lockApp(appId);

        app = getByteChefApp(appId);

        ByteChefAppCurrentPlan currentPlan = getCurrentPlan(app, fetchAppBuilderPlan(appId));

        if (!isStartedFrom(currentPlan, expectedPlanSha256)) {
            throw new ConfigurationException(
                "The needs of app %s or what fills them changed since they were read".formatted(appId),
                AppErrorType.APP_NEEDS_CHANGED);
        }

        ByteChefAppPlanDTO plan = toPlanWithNeeds(currentPlan, wantedPlan);

        checkPlan(app.getWorkspaceId(), app, currentPlan, plan);
        checkWorkflowProjectDeployment(app.getProjectId(), wantedNeeds.workflowProjectDeploymentId());

        Project project = projectService.getProject(app.getProjectId());

        AppNeeds needs = withCurrentSchemas(app, project, getChangedNeeds(project, currentPlan, plan));

        AppDraftDTO appDraft = appDraftFacade.proposeNeeds(
            appId,
            new ProposedAppNeeds(
                needs, toPlanOfNeeds(wantedPlan), getChangedChoices(getPreview(appId), currentPlan, plan),
                wantedNeeds.workflowProjectDeploymentId()),
            expectedNeedsSha256);

        byteChefAppPlanLinks.checkTargets(app.getWorkspaceId(), plan.tables());

        return appDraft;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ByteChefAppPlanReviewDTO reviewChangedPlan(
        long workspaceId, long appId, ByteChefAppPlanDTO plan, String expectedPlanSha256) {

        App app = getByteChefApp(appId);

        if (app.getWorkspaceId() != workspaceId) {
            throw new ConfigurationException("App %s not found".formatted(appId), AppErrorType.APP_NOT_FOUND);
        }

        AppBuilderPlan appBuilderPlan = fetchAppBuilderPlan(appId);

        ByteChefAppCurrentPlan currentPlan = getCurrentPlan(app, appBuilderPlan);

        if (!isStartedFrom(currentPlan, expectedPlanSha256)) {
            return new ByteChefAppPlanReviewDTO(
                List.of(PLAN_CHANGED_MESSAGE), null, Map.of(), Map.of(), Map.of(), Map.of(), List.of(), List.of(),
                false, false, List.of(), List.of());
        }

        ByteChefAppPlanDTO changedPlan = currentPlan.withBuiltWorkflows(plan);

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(workspaceId, app, currentPlan, changedPlan);

        ByteChefAppPlanReviewDTO reviewWithKeys = review.withBuiltWorkflowKeys(currentPlan.getKeptWorkflowKeys(plan));

        OpenPlanSteps openPlanSteps = getOpenPlanStepsAfterChange(
            app, appBuilderPlan, currentPlan, changedPlan, review);

        return reviewWithKeys.withOpenPlanSteps(openPlanSteps.publishOpen(), openPlanSteps.deploymentOpen());
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'APP_MANAGE', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ByteChefAppPlanReviewDTO reviewNewPlan(long workspaceId, ByteChefAppPlanDTO plan) {
        return byteChefAppPlanReviewer.review(workspaceId, null, ByteChefAppCurrentPlan.empty(), plan);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public ByteChefAppBuilderStateDTO updatePlan(long appId, ByteChefAppPlanDTO plan, String expectedPlanSha256) {
        App app = lockByteChefApp(appId);

        AppBuilderPlan appBuilderPlan = fetchAppBuilderPlan(appId);

        ByteChefAppCurrentPlan currentPlan = getCurrentPlan(app, appBuilderPlan);

        if (!isStartedFrom(currentPlan, expectedPlanSha256)) {
            throw new ConfigurationException(PLAN_CHANGED_MESSAGE, AppErrorType.APP_PLAN_CHANGED);
        }

        ByteChefAppPlanDTO changedPlan = currentPlan.withBuiltWorkflows(plan);

        ByteChefAppPlanReviewDTO review = checkPlan(app.getWorkspaceId(), app, currentPlan, changedPlan);

        ByteChefAppPlanDTO builtPlan = ByteChefAppPlanNeeds.toBuiltPlan(
            changedPlan, createDataTables(app.getWorkspaceId(), changedPlan.tables(), review.links()));

        Project project = projectService.getProject(app.getProjectId());

        updateNeeds(appId, currentPlan, getChangedNeeds(project, currentPlan, builtPlan));
        updateChoices(appId, currentPlan, builtPlan);
        updateNameAndDescription(appId, currentPlan.plan(), builtPlan);

        if (appBuilderPlan == null) {
            appBuilderPlan = new AppBuilderPlan(appId, JsonUtils.write(builtPlan), false, List.of());
        } else {
            appBuilderPlan.setPlan(JsonUtils.write(builtPlan));
        }

        appBuilderPlan.setKnownWorkflowUuids(
            getKnownWorkflowUuids(project, appBuilderPlan, currentPlan, builtPlan));

        App changedApp = appService.getApp(appId);

        AppBuilderPlan savedAppBuilderPlan = savePlan(changedApp, appBuilderPlan);

        byteChefAppPlanLinks.checkTargets(app.getWorkspaceId(), builtPlan.tables());

        return toState(changedApp, savedAppBuilderPlan);
    }

    private static void checkNothingNew(ByteChefAppPlanDTO plan) {
        for (PlannedTable table : plan.tables()) {
            if (table != null && table.dataTableId() == null) {
                throw newPlanException(
                    "Data table '%s' has no dataTableId. Create a new table first and use its id"
                        .formatted(table.key()));
            }
        }

        for (PlannedWorkflow workflow : plan.workflows()) {
            if (workflow != null && workflow.workflowUuid() == null) {
                throw newPlanException(
                    "Workflow '%s' has no workflowUuid. Build a new workflow first, publish and deploy its project"
                        .formatted(workflow.key()));
            }
        }
    }

    private void checkWorkflowProjectDeployment(long projectId, @Nullable Long workflowProjectDeploymentId) {
        if (workflowProjectDeploymentId == null) {
            return;
        }

        boolean deploymentOfProject = projectDeploymentService.fetchProjectDeployment(workflowProjectDeploymentId)
            .filter(projectDeployment -> projectDeployment.getEnvironment() == Environment.DEVELOPMENT)
            .filter(projectDeployment -> Objects.equals(projectDeployment.getProjectId(), projectId))
            .isPresent();

        if (!deploymentOfProject) {
            throw newPlanException(
                "Project deployment %s is not a Development deployment of the app's project".formatted(
                    workflowProjectDeploymentId));
        }
    }

    private ByteChefAppPlanReviewDTO checkPlan(
        long workspaceId, @Nullable App existingApp, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.reviewForBuild(
            workspaceId, existingApp, currentPlan, plan);

        List<String> problems = review.problems();

        if (!problems.isEmpty()) {
            byteChefAppPlanLinks.checkTargets(workspaceId, plan.tables());

            throw newPlanException("The plan cannot be built. " + String.join("; ", problems));
        }

        return review;
    }

    private long createDataTable(
        long workspaceId, PlannedTable table, List<PlanLink> links, Map<String, Long> dataTableIds) {

        List<ColumnSpec> columnSpecs = table.newColumns()
            .stream()
            .map(column -> new ColumnSpec(
                column.name(), column.type(), toLinkSpec(table.key(), column, links, dataTableIds)))
            .toList();

        WorkspaceDataTableFacade workspaceDataTableFacade = workspaceDataTableFacadeProvider.getObject();

        return workspaceDataTableFacade.createTable(
            table.newTableName(), "", columnSpecs, workspaceId, Environment.DEVELOPMENT.ordinal());
    }

    private Map<String, Long> createDataTables(long workspaceId, List<PlannedTable> tables, List<PlanLink> links) {
        Map<String, Long> dataTableIds = new LinkedHashMap<>();

        for (PlannedTable table : tables) {
            Long dataTableId = table.dataTableId();

            if (dataTableId != null) {
                dataTableIds.put(table.key(), dataTableId);
            }
        }

        for (PlannedTable table : ByteChefAppPlanLinks.getCreationOrder(tables)) {
            dataTableIds.put(table.key(), createDataTable(workspaceId, table, links, dataTableIds));
        }

        return dataTableIds;
    }

    private long createProject(long workspaceId, String name) {
        ProjectFacade projectFacade = projectFacadeProvider.getObject();

        return projectFacade.createProject(
            ProjectDTO.builder()
                .name(name)
                .workspaceId(workspaceId)
                .build());
    }

    private @Nullable AppBuilderPlan fetchAppBuilderPlan(long appId) {
        Optional<AppBuilderPlan> appBuilderPlan = appBuilderPlanService.fetchAppBuilderPlan(appId);

        return appBuilderPlan.orElse(null);
    }

    private Optional<CallableWorkflow> fetchCallableWorkflow(
        Project project, AppInstance preview, ConfirmedNeeds confirmedNeeds, String key, WorkflowNeed workflowNeed) {

        if (Objects.equals(project.getUuid(), String.valueOf(workflowNeed.projectUuid()))) {
            return fetchCallableWorkflow(project, workflowNeed);
        }

        Map<String, List<Confirmed<WorkflowNeed>>> confirmedWorkflows = confirmedNeeds.workflows();

        return AppNeedRules
            .match(
                workflowNeed, confirmedWorkflows.getOrDefault(key, List.of()), UUID.fromString(project.getUuid()))
            .map(Confirmed::fillingId)
            .flatMap(projectDeploymentId -> appCallableWorkflowResolver.resolve(
                preview.getWorkspaceId(), Environment.DEVELOPMENT, projectDeploymentId, workflowNeed.workflowUuid()));
    }

    private Optional<CallableWorkflow> fetchCallableWorkflow(Project project, WorkflowNeed workflowNeed) {
        return projectWorkflowService
            .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), workflowNeed.workflowUuid())
            .map(ProjectWorkflow::getWorkflowId)
            .flatMap(appCallableWorkflowResolver::fetchCallableWorkflow);
    }

    private Map<String, AgentNeed> getAgentNeeds(
        Project project, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {

        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();

        Map<String, AgentNeed> acceptedAgentNeeds = acceptedNeeds.agents();
        Map<String, AgentNeed> agentNeeds = new LinkedHashMap<>();

        for (PlannedAgent agent : plan.agents()) {
            AgentNeed acceptedAgentNeed = acceptedAgentNeeds.get(agent.key());

            if (acceptedAgentNeed != null && currentPlan.isUnchangedAgent(agent)) {
                agentNeeds.put(agent.key(), acceptedAgentNeed);

                continue;
            }

            AgentNeed agentNeed = byteChefAppPlanNeeds.toAgentNeed(project, agent);

            boolean unchanged = acceptedAgentNeed != null && AppNeedRules.isWithin(agentNeed, acceptedAgentNeed);

            agentNeeds.put(agent.key(), unchanged ? acceptedAgentNeed : agentNeed);
        }

        return agentNeeds;
    }

    private App getByteChefApp(long appId) {
        App app = appService.getApp(appId);

        AppDraftChecks.checkInDraft(app);
        AppInstanceByteChefRules.checkSource(app);

        return app;
    }

    private AppNeedChoices getChangedChoices(
        AppInstance preview, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {

        AppNeedChoices previousChoices = getChoices(currentPlan.plan());
        AppNeedChoices choices = getChoices(plan);
        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(preview.getId());

        Map<String, Long> previousTableIds = previousChoices.tableIds();
        Map<String, ?> confirmedTables = confirmedNeeds.tables();
        Set<String> missingTableKeys = getMissingTableKeys(preview, plan);
        Map<String, Long> tableIds = new HashMap<>(choices.tableIds());

        tableIds.entrySet()
            .removeIf(entry -> confirmedTables.containsKey(entry.getKey()) &&
                !missingTableKeys.contains(entry.getKey()) &&
                Objects.equals(previousTableIds.get(entry.getKey()), entry.getValue()));

        Map<String, Long> projectDeploymentIds = new HashMap<>(choices.projectDeploymentIds());

        for (PlannedWorkflow workflow : plan.workflows()) {
            if (currentPlan.isUnchangedWorkflow(workflow)) {
                projectDeploymentIds.remove(workflow.key());
            }
        }

        Map<String, Long> agentProjectDeploymentIds = new HashMap<>(choices.agentProjectDeploymentIds());

        for (PlannedAgent agent : plan.agents()) {
            if (currentPlan.isUnchangedAgent(agent)) {
                agentProjectDeploymentIds.remove(agent.key());
            }
        }

        return new AppNeedChoices(tableIds, Map.of(), projectDeploymentIds, Map.of(), agentProjectDeploymentIds);
    }

    private AppNeeds getChangedNeeds(
        Project project, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {

        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();
        AppNeeds plannedNeeds = getNeeds(project, currentPlan, plan);
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>(currentPlan.hiddenTableNeeds());
        Map<String, WorkflowNeed> workflowNeeds = new LinkedHashMap<>(currentPlan.hiddenWorkflowNeeds());
        Map<String, AgentNeed> agentNeeds = new LinkedHashMap<>(currentPlan.hiddenAgentNeeds());

        tableNeeds.putAll(plannedNeeds.tables());
        workflowNeeds.putAll(plannedNeeds.workflows());
        agentNeeds.putAll(plannedNeeds.agents());

        return new AppNeeds(
            workflowNeeds, tableNeeds, acceptedNeeds.connections(), acceptedNeeds.apiCollections(), agentNeeds);
    }

    private static AppNeedChoices getChoices(ByteChefAppPlanDTO plan) {
        Map<String, Long> dataTableIds = new HashMap<>();

        for (PlannedTable table : plan.tables()) {
            dataTableIds.put(table.key(), table.dataTableId());
        }

        Map<String, Long> projectDeploymentIds = new HashMap<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            Long projectDeploymentId = workflow.projectDeploymentId();

            if (projectDeploymentId != null) {
                projectDeploymentIds.put(workflow.key(), projectDeploymentId);
            }
        }

        Map<String, Long> agentProjectDeploymentIds = new HashMap<>();

        for (PlannedAgent agent : plan.agents()) {
            Long projectDeploymentId = agent.projectDeploymentId();

            if (projectDeploymentId != null) {
                agentProjectDeploymentIds.put(agent.key(), projectDeploymentId);
            }
        }

        return new AppNeedChoices(
            dataTableIds, Map.of(), projectDeploymentIds, Map.of(), agentProjectDeploymentIds);
    }

    private ByteChefAppCurrentPlan getCurrentPlan(App app, @Nullable AppBuilderPlan appBuilderPlan) {
        AppInstance preview = getPreview(app.getId());
        Project project = projectService.getProject(app.getProjectId());

        return ByteChefAppCurrentPlan.of(
            app, UUID.fromString(project.getUuid()), appNeedFillings.getConfirmedNeeds(preview.getId()),
            appBuilderPlan);
    }

    private DataTableInfo getDataTableInfo(long dataTableId) {
        DataTableService dataTableService = dataTableServiceProvider.getObject();

        Optional<DataTableInfo> dataTableInfo = dataTableService.fetchDataTableInfo(
            dataTableId, Environment.DEVELOPMENT.ordinal());

        return dataTableInfo.orElseThrow(() -> AppDataTableBindingRules.newNotFoundException(dataTableId));
    }

    private List<String> getKnownWorkflowUuids(
        Project project, AppBuilderPlan appBuilderPlan, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {

        Set<String> knownWorkflowUuids = new LinkedHashSet<>(appBuilderPlan.getKnownWorkflowUuids());
        Set<String> builtWorkflowUuids = new HashSet<>();
        Set<String> pendingWorkflowKeys = currentPlan.pendingWorkflowKeys();
        boolean newWorkflowAdded = false;

        for (PlannedWorkflow workflow : plan.workflows()) {
            String workflowUuid = workflow.workflowUuid();

            if (workflowUuid == null) {
                newWorkflowAdded = newWorkflowAdded || !pendingWorkflowKeys.contains(workflow.key());
            } else if (currentPlan.isBuiltWorkflow(workflow)) {
                builtWorkflowUuids.add(workflowUuid.toLowerCase(Locale.ROOT));
            } else if (workflow.projectDeploymentId() == null) {
                knownWorkflowUuids.add(workflowUuid.toLowerCase(Locale.ROOT));
            }
        }

        if (newWorkflowAdded) {
            for (String workflowUuid : getWorkflowUuids(project)) {
                if (!builtWorkflowUuids.contains(workflowUuid)) {
                    knownWorkflowUuids.add(workflowUuid);
                }
            }
        }

        return List.copyOf(knownWorkflowUuids);
    }

    private AppNeeds getNeeds(Project project, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>();

        for (PlannedTable table : plan.tables()) {
            long dataTableId = Objects.requireNonNull(table.dataTableId(), "dataTableId");

            DataTableInfo dataTableInfo = getDataTableInfo(dataTableId);

            List<String> problems = new ArrayList<>();

            Map<String, ResolvedLink> links = byteChefAppPlanLinks.resolve(
                project.getWorkspaceId(), currentPlan, plan.tables(), table, dataTableInfo, problems);

            if (!problems.isEmpty()) {
                byteChefAppPlanLinks.checkTargets(project.getWorkspaceId(), plan.tables());

                throw newPlanException(
                    "The plan cannot be built. Data table '%s': %s".formatted(
                        table.key(), String.join("; ", problems)));
            }

            tableNeeds.put(table.key(), ByteChefAppPlanNeeds.toTableNeed(table, dataTableInfo, links, currentPlan));
        }

        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();

        Map<String, WorkflowNeed> acceptedWorkflowNeeds = acceptedNeeds.workflows();
        Map<String, WorkflowNeed> workflowNeeds = new LinkedHashMap<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            if (workflow.workflowUuid() == null) {
                continue;
            }

            WorkflowNeed acceptedWorkflowNeed = acceptedWorkflowNeeds.get(workflow.key());

            if (acceptedWorkflowNeed != null && currentPlan.isUnchangedWorkflow(workflow)) {
                workflowNeeds.put(workflow.key(), acceptedWorkflowNeed);

                continue;
            }

            WorkflowNeed workflowNeed = byteChefAppPlanNeeds.toWorkflowNeed(project, workflow);

            boolean unchanged = acceptedWorkflowNeed != null && AppNeedRules.isWithin(
                workflowNeed, acceptedWorkflowNeed);

            workflowNeeds.put(workflow.key(), unchanged ? acceptedWorkflowNeed : workflowNeed);
        }

        return new AppNeeds(
            workflowNeeds, tableNeeds, Map.of(), Map.of(), getAgentNeeds(project, currentPlan, plan));
    }

    private List<String> getMissingNeeds(App app, AppInstance preview, AppNeeds acceptedNeeds) {
        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(preview.getId());
        Project project = projectService.getProject(app.getProjectId());

        Map<String, List<Confirmed<WorkflowNeed>>> availableWorkflows = new LinkedHashMap<>(
            confirmedNeeds.workflows());
        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();

        for (Map.Entry<String, WorkflowNeed> entry : workflowNeeds.entrySet()) {
            String key = entry.getKey();
            List<Confirmed<WorkflowNeed>> confirmedWorkflows = availableWorkflows.getOrDefault(key, List.of());

            if (!isWorkflowAvailable(project, preview, entry.getValue(), confirmedWorkflows)) {
                availableWorkflows.remove(key);
            }
        }

        return appNeedFillings.getMissingNeeds(
            new ConfirmedNeeds(
                availableWorkflows, confirmedNeeds.tables(), confirmedNeeds.connections(),
                confirmedNeeds.apiCollections(),
                byteChefAppPlanAgents.getAvailableAgents(project, preview, acceptedNeeds, confirmedNeeds)),
            acceptedNeeds, UUID.fromString(project.getUuid()), preview.getWorkspaceId(), preview.getEnvironmentId());
    }

    private Set<String> getMissingTableKeys(AppInstance preview, ByteChefAppPlanDTO plan) {
        boolean hasLinks = plan.tables()
            .stream()
            .anyMatch(table -> !table.links()
                .isEmpty());

        if (!hasLinks) {
            return Set.of();
        }

        App app = appService.getApp(preview.getAppId());

        return appNeedFillings.getMissingNeedDTOs(preview, ByteChefAppCurrentPlan.getAcceptedNeeds(app))
            .stream()
            .filter(missingNeed -> AppNeedFillings.TABLE.equals(missingNeed.kind()))
            .map(MissingNeedDTO::key)
            .collect(Collectors.toSet());
    }

    private List<NeededAgent> getNeededAgents(App app, AppInstance preview, AppNeeds acceptedNeeds) {
        Map<String, AgentNeed> agentNeeds = acceptedNeeds.agents();

        if (agentNeeds.isEmpty()) {
            return List.of();
        }

        return byteChefAppPlanAgents.getNeededAgents(
            projectService.getProject(app.getProjectId()), preview, acceptedNeeds,
            appNeedFillings.getConfirmedNeeds(preview.getId()));
    }

    private static List<NeededTable> getNeededTables(AppNeeds acceptedNeeds) {
        List<NeededTable> neededTables = new ArrayList<>();

        Map<String, TableNeed> tableNeeds = acceptedNeeds.tables();

        for (Map.Entry<String, TableNeed> entry : tableNeeds.entrySet()) {
            TableNeed tableNeed = entry.getValue();

            Map<String, AppServerSetValue> serverSetValues = tableNeed.serverSetValues();

            neededTables.add(
                new NeededTable(
                    entry.getKey(), tableNeed.tableName(), tableNeed.columns(), tableNeed.operations(),
                    tableNeed.ownerColumn(), tableNeed.writableColumns(), List.copyOf(serverSetValues.keySet()),
                    tableNeed.links()));
        }

        return neededTables;
    }

    private List<NeededWorkflow> getNeededWorkflows(App app, AppInstance preview, AppNeeds acceptedNeeds) {
        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();

        if (workflowNeeds.isEmpty()) {
            return List.of();
        }

        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(preview.getId());
        List<NeededWorkflow> neededWorkflows = new ArrayList<>();
        Project project = projectService.getProject(app.getProjectId());

        for (Map.Entry<String, WorkflowNeed> entry : workflowNeeds.entrySet()) {
            String key = entry.getKey();

            NeededWorkflow neededWorkflow = fetchCallableWorkflow(
                project, preview, confirmedNeeds, key, entry.getValue())
                    .map(callableWorkflow -> new NeededWorkflow(
                        key, callableWorkflow.label(), callableWorkflow.inputSchema(),
                        callableWorkflow.outputSchema()))
                    .orElseGet(() -> new NeededWorkflow(key, null, null, null));

            neededWorkflows.add(neededWorkflow);
        }

        return neededWorkflows;
    }

    private static Set<String> getPlannedWorkflowUuids(App app, @Nullable AppBuilderPlan appBuilderPlan) {
        if (appBuilderPlan == null) {
            return Set.of();
        }

        List<String> knownWorkflowUuids = appBuilderPlan.getKnownWorkflowUuids();
        ByteChefAppPlanDTO plan = ByteChefAppCurrentPlan.readPlan(appBuilderPlan);
        Set<String> plannedWorkflowUuids = new HashSet<>();

        AppNeeds acceptedNeeds = ByteChefAppCurrentPlan.getAcceptedNeeds(app);

        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();

        for (PlannedWorkflow workflow : plan.workflows()) {
            String workflowUuid = workflow.workflowUuid();
            WorkflowNeed workflowNeed = workflowNeeds.get(workflow.key());

            if (workflowUuid != null) {
                plannedWorkflowUuids.add(workflowUuid.toLowerCase(Locale.ROOT));
            } else if (workflowNeed != null && !knownWorkflowUuids.contains(workflowNeed.workflowUuid())) {
                plannedWorkflowUuids.add(workflowNeed.workflowUuid());
            }
        }

        for (PlannedAgent agent : plan.agents()) {
            String workflowUuid = agent.workflowUuid();

            plannedWorkflowUuids.add(workflowUuid.toLowerCase(Locale.ROOT));
        }

        return plannedWorkflowUuids;
    }

    private OpenPlanSteps getOpenPlanSteps(
        App app, @Nullable AppBuilderPlan appBuilderPlan, int pendingWorkflowCount) {

        if (appBuilderPlan == null) {
            return OpenPlanSteps.NONE;
        }

        Project project = projectService.getProject(app.getProjectId());

        Set<String> neededWorkflowUuids = ByteChefAppWorkflowDeployer.getNeededWorkflowUuids(app, project);

        return getOpenPlanSteps(
            app, appBuilderPlan, project, getPlannedWorkflowUuids(app, appBuilderPlan), neededWorkflowUuids,
            appBuilderPlan.getKnownWorkflowUuids(), pendingWorkflowCount);
    }

    private OpenPlanSteps getOpenPlanSteps(
        App app, AppBuilderPlan appBuilderPlan, Project project, Set<String> plannedWorkflowUuids,
        Set<String> neededWorkflowUuids, List<String> knownWorkflowUuids, int pendingWorkflowCount) {

        if (neededWorkflowUuids.isEmpty() && pendingWorkflowCount == 0) {
            return OpenPlanSteps.NONE;
        }

        Set<String> newWorkflowUuids = new HashSet<>(getWorkflowUuids(project));

        newWorkflowUuids.removeAll(plannedWorkflowUuids);
        knownWorkflowUuids.forEach(newWorkflowUuids::remove);

        Set<String> deployableWorkflowUuids = new HashSet<>(plannedWorkflowUuids);

        if (newWorkflowUuids.size() <= pendingWorkflowCount) {
            deployableWorkflowUuids.addAll(newWorkflowUuids);
        }

        return byteChefAppWorkflowDeployer.getOpenPlanSteps(
            app, appBuilderPlan, deployableWorkflowUuids, pendingWorkflowCount > 0);
    }

    private OpenPlanSteps getOpenPlanStepsAfterChange(
        App app, @Nullable AppBuilderPlan appBuilderPlan, ByteChefAppCurrentPlan currentPlan,
        ByteChefAppPlanDTO changedPlan, ByteChefAppPlanReviewDTO review) {

        List<String> problems = review.problems();

        if (appBuilderPlan == null || !problems.isEmpty()) {
            return OpenPlanSteps.NONE;
        }

        Project project = projectService.getProject(app.getProjectId());

        Set<String> neededWorkflowUuids = new HashSet<>();
        Set<String> plannedWorkflowUuids = new HashSet<>();
        int pendingWorkflowCount = 0;

        for (PlannedWorkflow workflow : changedPlan.workflows()) {
            String workflowUuid = workflow.workflowUuid();

            if (workflowUuid == null) {
                pendingWorkflowCount++;

                continue;
            }

            plannedWorkflowUuids.add(workflowUuid.toLowerCase(Locale.ROOT));

            if (workflow.projectDeploymentId() == null) {
                neededWorkflowUuids.add(workflowUuid.toLowerCase(Locale.ROOT));
            }
        }

        for (PlannedAgent agent : changedPlan.agents()) {
            String workflowUuid = agent.workflowUuid();

            plannedWorkflowUuids.add(workflowUuid.toLowerCase(Locale.ROOT));

            if (agent.projectDeploymentId() == null) {
                neededWorkflowUuids.add(workflowUuid.toLowerCase(Locale.ROOT));
            }
        }

        return getOpenPlanSteps(
            app, appBuilderPlan, project, plannedWorkflowUuids, neededWorkflowUuids,
            getKnownWorkflowUuids(project, appBuilderPlan, currentPlan, changedPlan), pendingWorkflowCount);
    }

    private AppInstance getPreview(long appId) {
        Optional<AppInstance> preview = appInstanceService.fetchPreview(appId);

        if (preview.isPresent()) {
            return preview.get();
        }

        AppPreviewDTO appPreview = appPreviewFacade.getPreview(appId);

        AppInstanceDTO appInstance = appPreview.appInstance();

        return appInstanceService.getAppInstance(appInstance.id());
    }

    private static Map<String, WorkflowNeed> getProjectWorkflowNeeds(Project project, AppNeeds needs) {
        Map<String, WorkflowNeed> workflowNeeds = new LinkedHashMap<>(needs.workflows());

        workflowNeeds.values()
            .removeIf(workflowNeed -> !Objects.equals(
                project.getUuid(), String.valueOf(workflowNeed.projectUuid())));

        return workflowNeeds;
    }

    private List<String> getWorkflowUuids(Project project) {
        return projectWorkflowService.getProjectWorkflows(project.getId(), project.getLastProjectVersion())
            .stream()
            .filter(projectWorkflow -> projectWorkflow.getType() != ProjectWorkflowType.AI_AGENT)
            .map(ProjectWorkflow::getUuidAsString)
            .toList();
    }

    private static boolean isStartedFrom(ByteChefAppCurrentPlan currentPlan, @Nullable String expectedPlanSha256) {
        if (StringUtils.isBlank(expectedPlanSha256)) {
            throw newPlanException("expectedPlanSha256 is missing: give the planSha256 that getByteChefApp returned");
        }

        return AppHashes.isEqual(currentPlan.sha256(), expectedPlanSha256);
    }

    private boolean isWorkflowAvailable(
        Project project, AppInstance preview, WorkflowNeed workflowNeed,
        List<Confirmed<WorkflowNeed>> confirmedWorkflows) {

        String workflowUuid = workflowNeed.workflowUuid();

        if (Objects.equals(project.getUuid(), String.valueOf(workflowNeed.projectUuid()))) {
            Optional<ProjectWorkflow> projectWorkflow = projectWorkflowService.fetchProjectWorkflow(
                project.getId(), project.getLastProjectVersion(), workflowUuid);

            return projectWorkflow.isPresent();
        }

        Optional<Long> projectDeploymentId = AppNeedRules
            .match(workflowNeed, confirmedWorkflows, UUID.fromString(project.getUuid()))
            .map(Confirmed::fillingId)
            .filter(fillingId -> appNeedFillings.fitsShape(
                preview, AppNeedFillings.WORKFLOW, workflowNeed, fillingId))
            .filter(fillingId -> projectWorkflowService.fetchProjectWorkflowWorkflowId(fillingId, workflowUuid)
                .isPresent());

        return projectDeploymentId.isPresent();
    }

    private App lockByteChefApp(long appId) {
        App app = getByteChefApp(appId);

        appService.lockProject(app.getProjectId());
        appService.lockApp(appId);

        App lockedApp = getByteChefApp(appId);

        if (!lockedApp.areNeedsAccepted()) {
            throw new ConfigurationException(
                "The needs of app %s were changed and nobody accepted them. Ask the person to review the app first"
                    .formatted(appId),
                AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        }

        return lockedApp;
    }

    private void needProjectWorkflows(
        App app, @Nullable AppBuilderPlan appBuilderPlan, Map<String, String> workflowUuids) {

        AppNeeds acceptedNeeds = ByteChefAppCurrentPlan.getAcceptedNeeds(app);

        Map<String, WorkflowNeed> workflowNeeds = new LinkedHashMap<>(acceptedNeeds.workflows());

        List<String> pendingWorkflowKeys = ByteChefAppCurrentPlan.getPendingWorkflowKeys(app, appBuilderPlan);
        List<String> problems = new ArrayList<>();

        for (Map.Entry<String, String> entry : workflowUuids.entrySet()) {
            String key = entry.getKey();
            WorkflowNeed workflowNeed = workflowNeeds.get(key);
            String neededWorkflowUuid = workflowNeed == null ? null : workflowNeed.workflowUuid();

            boolean sameWorkflow = neededWorkflowUuid != null && neededWorkflowUuid.equalsIgnoreCase(entry.getValue());

            if (!pendingWorkflowKeys.contains(key) && !sameWorkflow) {
                problems.add(
                    "Workflow '%s': the plan has no new workflow of this key that is still to be built".formatted(key));
            }
        }

        Project project = projectService.getProject(app.getProjectId());

        for (Map.Entry<String, WorkflowNeed> entry : getProjectWorkflowNeeds(project, acceptedNeeds).entrySet()) {
            try {
                workflowNeeds.put(entry.getKey(), toCheckedWorkflowNeed(app, project, entry.getValue()));
            } catch (ConfigurationException configurationException) {
                ByteChefAppPlanProblems.add(problems, "Workflow '" + entry.getKey() + "'", configurationException);
            }
        }

        byteChefAppPlanAgents.checkProjectAgents(project, acceptedNeeds, problems);

        for (String key : pendingWorkflowKeys) {
            try {
                workflowNeeds.put(
                    key, toPendingWorkflowNeed(app, project, appBuilderPlan, workflowNeeds, workflowUuids.get(key)));
            } catch (ConfigurationException configurationException) {
                ByteChefAppPlanProblems.add(problems, "Workflow '" + key + "'", configurationException);
            }
        }

        if (!problems.isEmpty()) {
            throw new ConfigurationException(
                "The workflows do not fit the plan. " + String.join("; ", problems), AppErrorType.APP_PLAN_INVALID);
        }

        if (!workflowNeeds.equals(acceptedNeeds.workflows())) {
            appDraftFacade.updateNeeds(
                app.getId(),
                new AppNeeds(
                    workflowNeeds, acceptedNeeds.tables(), acceptedNeeds.connections(),
                    acceptedNeeds.apiCollections(), acceptedNeeds.agents()));
        }
    }

    private static ConfigurationException newPlanException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_PLAN_INVALID);
    }

    private AppBuilderPlan savePlan(App app, AppBuilderPlan appBuilderPlan) {
        AppBuilderPlan savedAppBuilderPlan = appBuilderPlanService.save(appBuilderPlan);

        String plan = savedAppBuilderPlan.getPlan();

        appAuditPublisher.publishAfterCommit(
            AppAuditEvent.APP_PLAN_SAVED, app.getId(),
            Map.of(
                "pendingWorkflowKeys", ByteChefAppCurrentPlan.getPendingWorkflowKeys(app, savedAppBuilderPlan),
                "projectId", app.getProjectId(),
                "sha256", AppHashes.toSha256(plan.getBytes(StandardCharsets.UTF_8))));

        return savedAppBuilderPlan;
    }

    private static ByteChefAppPlanDTO toPlanWithNeeds(
        ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO wantedNeeds) {

        ByteChefAppPlanDTO plan = currentPlan.plan();
        Set<String> pendingWorkflowKeys = currentPlan.pendingWorkflowKeys();

        List<String> wantedWorkflowKeys = wantedNeeds.workflows()
            .stream()
            .filter(Objects::nonNull)
            .map(PlannedWorkflow::key)
            .toList();

        List<PlannedWorkflow> workflows = new ArrayList<>(wantedNeeds.workflows());

        for (PlannedWorkflow workflow : plan.workflows()) {
            if (pendingWorkflowKeys.contains(workflow.key()) && !wantedWorkflowKeys.contains(workflow.key())) {
                workflows.add(workflow);
            }
        }

        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), plan.screens(), wantedNeeds.tables(), workflows,
            wantedNeeds.agents());
    }

    private static ByteChefAppPlanDTO toPlanOfNeeds(ByteChefAppPlanDTO plan) {
        return new ByteChefAppPlanDTO(null, null, null, null, plan.tables(), plan.workflows(), plan.agents());
    }

    private WorkflowNeed toCheckedWorkflowNeed(App app, Project project, WorkflowNeed workflowNeed) {
        appNeedNormalizer.checkWorkflow(app, workflowNeed);

        if (workflowNeed.inputSchema() == null && workflowNeed.outputSchema() == null) {
            return workflowNeed;
        }

        CallableWorkflow callableWorkflow = fetchCallableWorkflow(project, workflowNeed)
            .orElseThrow(() -> newPlanException(
                "The workflow %s is not in the project".formatted(workflowNeed.workflowUuid())));

        return new WorkflowNeed(
            workflowNeed.projectUuid(), workflowNeed.workflowUuid(),
            workflowNeed.inputSchema() == null ? null : AppWorkflowSchemas.parse(callableWorkflow.inputSchema()),
            workflowNeed.outputSchema() == null ? null : AppWorkflowSchemas.parse(callableWorkflow.outputSchema()));
    }

    private WorkflowNeed toPendingWorkflowNeed(
        App app, Project project, AppBuilderPlan appBuilderPlan, Map<String, WorkflowNeed> workflowNeeds,
        @Nullable String givenWorkflowUuid) {

        if (givenWorkflowUuid == null) {
            throw newPlanException("give the workflowUuid of the workflow built for it in workflowUuids");
        }

        String workflowUuid;

        try {
            workflowUuid = String.valueOf(UUID.fromString(givenWorkflowUuid));
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newPlanException("'%s' is not a workflowUuid".formatted(givenWorkflowUuid));
        }

        if (byteChefAppPlanAgents.isProjectAgent(project, workflowUuid)) {
            throw newPlanException("the workflow %s is an agent. Plan it under agents".formatted(workflowUuid));
        }

        List<String> knownWorkflowUuids = appBuilderPlan.getKnownWorkflowUuids();

        if (knownWorkflowUuids.contains(workflowUuid)) {
            throw newPlanException(
                ("the workflow %s is not new, it was in the project when the workflow was planned. Change the plan and "
                    + "list it there as an existing workflow, or build a new one").formatted(workflowUuid));
        }

        for (Map.Entry<String, WorkflowNeed> entry : workflowNeeds.entrySet()) {
            WorkflowNeed otherWorkflowNeed = entry.getValue();

            if (workflowUuid.equals(otherWorkflowNeed.workflowUuid())) {
                throw newPlanException(
                    "the workflow %s is already the workflow '%s' of the app".formatted(workflowUuid, entry.getKey()));
            }
        }

        return toCheckedWorkflowNeed(
            app, project, new WorkflowNeed(UUID.fromString(project.getUuid()), workflowUuid, null, null));
    }

    private boolean hasEarlierAcceptedSource(App app) {
        Optional<String> previousSha256 = appService.fetchPreviousAcceptedSourceHash(app.getId());

        return previousSha256.isPresent();
    }

    private ByteChefAppBuilderStateDTO toState(App app, @Nullable AppBuilderPlan appBuilderPlan) {
        AppInstance preview = getPreview(app.getId());
        ByteChefAppCurrentPlan currentPlan = getCurrentPlan(app, appBuilderPlan);

        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();
        Set<String> pendingWorkflowKeys = currentPlan.pendingWorkflowKeys();
        boolean draftAccepted = byteChefAppDraftFiles.isAccepted(app);
        boolean sourceUndoable = draftAccepted && hasEarlierAcceptedSource(app);
        Boolean workflowsDeployed = null;

        if (currentPlan.hasNewWorkflows()) {
            workflowsDeployed = pendingWorkflowKeys.isEmpty() &&
                byteChefAppWorkflowDeployer.areWorkflowsDeployed(app, preview);
        }

        OpenPlanSteps openPlanSteps = getOpenPlanSteps(app, appBuilderPlan, pendingWorkflowKeys.size());

        return new ByteChefAppBuilderStateDTO(
            app.getId(), preview.getId(), app.getProjectId(), app.getName(), currentPlan.plan(),
            currentPlan.sha256(), List.copyOf(pendingWorkflowKeys), getNeededTables(acceptedNeeds),
            getNeededWorkflows(app, preview, acceptedNeeds),
            getMissingNeeds(app, preview, acceptedNeeds), draftAccepted, app.areNeedsAccepted(),
            app.getAcceptedSourceHash(), app.isSourceUnread(), sourceUndoable, workflowsDeployed,
            openPlanSteps.publishOpen(), openPlanSteps.deploymentOpen(),
            getNeededAgents(app, preview, acceptedNeeds));
    }

    private static @Nullable LinkSpec toLinkSpec(
        String key, PlannedColumn column, List<PlanLink> links, Map<String, Long> dataTableIds) {

        PlannedLinkTarget linkTarget = column.linkTo();

        if (linkTarget == null) {
            return null;
        }

        PlanLink link = links.stream()
            .filter(planLink -> Objects.equals(planLink.key(), key))
            .filter(planLink -> Objects.equals(planLink.column(), column.name()))
            .findFirst()
            .orElseThrow();

        Long targetDataTableId = linkTarget.dataTableId();

        if (targetDataTableId == null) {
            targetDataTableId = Objects.requireNonNull(dataTableIds.get(linkTarget.tableKey()), "targetDataTableId");
        }

        return new LinkSpec(targetDataTableId, LinkDeleteRule.BLOCK, link.labelColumn());
    }

    private static ByteChefAppSummaryDTO toSummary(App app, @Nullable AppBuilderPlan appBuilderPlan) {
        return new ByteChefAppSummaryDTO(
            app.getId(), app.getProjectId(), app.getName(),
            ByteChefAppCurrentPlan.getPendingWorkflowKeys(app, appBuilderPlan));
    }

    private AppNeeds withCurrentSchemas(App app, Project project, AppNeeds needs) {
        Map<String, WorkflowNeed> workflowNeeds = new LinkedHashMap<>(needs.workflows());

        for (Map.Entry<String, WorkflowNeed> entry : getProjectWorkflowNeeds(project, needs).entrySet()) {
            workflowNeeds.put(entry.getKey(), toCheckedWorkflowNeed(app, project, entry.getValue()));
        }

        return new AppNeeds(
            workflowNeeds, needs.tables(), needs.connections(), needs.apiCollections(), needs.agents());
    }

    private void updateChoices(long appId, ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {
        AppInstance preview = getPreview(appId);

        AppNeedChoices choices = getChangedChoices(preview, currentPlan, plan);

        Map<String, Long> tableIds = choices.tableIds();
        Map<String, Long> projectDeploymentIds = choices.projectDeploymentIds();

        Map<String, Long> agentProjectDeploymentIds = choices.agentProjectDeploymentIds();

        if (!tableIds.isEmpty() || !projectDeploymentIds.isEmpty() || !agentProjectDeploymentIds.isEmpty()) {
            appPreviewFacade.setChoices(appId, choices, preview.getWorkflowProjectDeploymentId());
        }
    }

    private void updateNameAndDescription(long appId, ByteChefAppPlanDTO currentPlan, ByteChefAppPlanDTO plan) {
        String changedDescription = StringUtils.defaultString(plan.description());
        String name = Objects.equals(currentPlan.name(), plan.name()) ? null : plan.name();
        String description = changedDescription.equals(StringUtils.defaultString(currentPlan.description()))
            ? null : changedDescription;

        if (name != null || description != null) {
            appFacade.updateApp(appId, name, description, null, null);
        }
    }

    private void updateNeeds(long appId, ByteChefAppCurrentPlan currentPlan, AppNeeds changedNeeds) {
        String acceptedHash = AppNeedRules.hashWithSchemas(currentPlan.acceptedNeeds());

        if (!Objects.equals(acceptedHash, AppNeedRules.hashWithSchemas(changedNeeds))) {
            appDraftFacade.updateNeeds(appId, changedNeeds, NeedsAcceptance.ACCEPT_KEEPING_REMOVED_WORKFLOWS);
        }
    }
}
