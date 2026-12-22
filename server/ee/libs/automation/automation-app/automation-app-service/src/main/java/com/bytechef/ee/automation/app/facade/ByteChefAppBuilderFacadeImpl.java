/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppBuilderPlanService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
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

    private final AppBuilderPlanService appBuilderPlanService;
    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final AppDraftFacade appDraftFacade;
    private final AppFacade appFacade;
    private final AppInstanceService appInstanceService;
    private final AppNeedFillings appNeedFillings;
    private final AppPreviewFacade appPreviewFacade;
    private final AppProjectAccess appProjectAccess;
    private final AppService appService;
    private final ByteChefAppDraftFiles byteChefAppDraftFiles;
    private final ByteChefAppPlanNeeds byteChefAppPlanNeeds;
    private final ByteChefAppPlanReviewer byteChefAppPlanReviewer;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;
    private final ObjectProvider<ProjectFacade> projectFacadeProvider;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final ObjectProvider<WorkspaceDataTableFacade> workspaceDataTableFacadeProvider;

    @SuppressFBWarnings("EI")
    public ByteChefAppBuilderFacadeImpl(
        AppBuilderPlanService appBuilderPlanService, AppCallableWorkflowResolver appCallableWorkflowResolver,
        AppDraftFacade appDraftFacade, AppFacade appFacade, AppInstanceService appInstanceService,
        AppNeedFillings appNeedFillings, AppPreviewFacade appPreviewFacade, AppProjectAccess appProjectAccess,
        AppService appService, ObjectProvider<AssetFileService> assetFileServiceProvider,
        ObjectProvider<AssetFileSystemFacade> assetFileSystemFacadeProvider,
        ByteChefAppPlanReviewer byteChefAppPlanReviewer, ObjectProvider<DataTableService> dataTableServiceProvider,
        ProjectDeploymentService projectDeploymentService, ObjectProvider<ProjectFacade> projectFacadeProvider,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        ObjectProvider<WorkspaceDataTableFacade> workspaceDataTableFacadeProvider) {

        this.appBuilderPlanService = appBuilderPlanService;
        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.appDraftFacade = appDraftFacade;
        this.appFacade = appFacade;
        this.appInstanceService = appInstanceService;
        this.appNeedFillings = appNeedFillings;
        this.appPreviewFacade = appPreviewFacade;
        this.appProjectAccess = appProjectAccess;
        this.appService = appService;
        this.byteChefAppDraftFiles = new ByteChefAppDraftFiles(
            assetFileServiceProvider, assetFileSystemFacadeProvider);
        this.byteChefAppPlanNeeds = new ByteChefAppPlanNeeds(projectDeploymentService, projectService);
        this.byteChefAppPlanReviewer = byteChefAppPlanReviewer;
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

        checkPlan(workspaceId, plan);

        Map<String, Long> dataTableIds = createDataTables(workspaceId, plan.tables());

        long projectId = plannedProjectId == null ? createProject(workspaceId, plan.name()) : plannedProjectId;

        AppDTO app = appFacade.createApp(
            projectId, plan.name(), plan.description(), AppKind.BYTECHEF, null, false);

        long appId = app.id();

        Project project = projectService.getProject(projectId);

        appDraftFacade.updateNeeds(appId, getNeeds(project, plan, dataTableIds));
        appPreviewFacade.setChoices(appId, getChoices(plan, dataTableIds), null);

        AppBuilderPlan appBuilderPlan = appBuilderPlanService.save(
            new AppBuilderPlan(appId, JsonUtils.write(plan), plannedProjectId == null, getWorkflowUuids(project)));

        return toState(appService.getApp(appId), appBuilderPlan);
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
    public ByteChefAppBuilderStateDTO getState(long appId) {
        App app = getByteChefApp(appId);

        Optional<AppBuilderPlan> appBuilderPlan = appBuilderPlanService.fetchAppBuilderPlan(appId);

        return toState(app, appBuilderPlan.orElse(null));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ByteChefAppPlanReviewDTO reviewChangedPlan(long appId, ByteChefAppPlanDTO plan) {
        App app = getByteChefApp(appId);

        return byteChefAppPlanReviewer.review(app.getWorkspaceId(), app, plan);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'APP_MANAGE', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ByteChefAppPlanReviewDTO reviewNewPlan(long workspaceId, ByteChefAppPlanDTO plan) {
        return byteChefAppPlanReviewer.review(workspaceId, null, plan);
    }

    private void checkPlan(long workspaceId, ByteChefAppPlanDTO plan) {
        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(workspaceId, null, plan);

        List<String> problems = review.problems();

        if (!problems.isEmpty()) {
            throw new ConfigurationException(
                "The plan cannot be built. " + String.join("; ", problems), AppErrorType.APP_PLAN_INVALID);
        }
    }

    private long createDataTable(long workspaceId, PlannedTable table) {
        List<ColumnSpec> columnSpecs = table.newColumns()
            .stream()
            .map(column -> new ColumnSpec(column.name(), column.type()))
            .toList();

        WorkspaceDataTableFacade workspaceDataTableFacade = workspaceDataTableFacadeProvider.getObject();

        return workspaceDataTableFacade.createTable(
            table.newTableName(), "", columnSpecs, workspaceId, Environment.DEVELOPMENT.ordinal());
    }

    private Map<String, Long> createDataTables(long workspaceId, List<PlannedTable> tables) {
        Map<String, Long> dataTableIds = new LinkedHashMap<>();

        for (PlannedTable table : tables) {
            Long dataTableId = table.dataTableId();

            if (dataTableId == null) {
                dataTableId = createDataTable(workspaceId, table);
            }

            dataTableIds.put(table.key(), dataTableId);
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

    private Optional<CallableWorkflow> fetchCallableWorkflow(
        Project project, AppInstance preview, ConfirmedNeeds confirmedNeeds, String key, WorkflowNeed workflowNeed) {

        if (Objects.equals(project.getUuid(), String.valueOf(workflowNeed.projectUuid()))) {
            return projectWorkflowService
                .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), workflowNeed.workflowUuid())
                .map(ProjectWorkflow::getWorkflowId)
                .flatMap(appCallableWorkflowResolver::fetchCallableWorkflow);
        }

        Map<String, List<Confirmed<WorkflowNeed>>> confirmedWorkflows = confirmedNeeds.workflows();

        return AppNeedRules
            .match(
                workflowNeed, confirmedWorkflows.getOrDefault(key, List.of()), UUID.fromString(project.getUuid()))
            .map(Confirmed::fillingId)
            .flatMap(projectDeploymentId -> appCallableWorkflowResolver.resolve(
                preview.getWorkspaceId(), Environment.DEVELOPMENT, projectDeploymentId, workflowNeed.workflowUuid()));
    }

    private static AppNeeds getAcceptedNeeds(App app) {
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        return acceptedNeeds == null ? AppNeeds.empty() : acceptedNeeds;
    }

    private App getByteChefApp(long appId) {
        App app = appService.getApp(appId);

        AppDraftChecks.checkInDraft(app);
        AppInstanceByteChefRules.checkSource(app);

        return app;
    }

    private static AppNeedChoices getChoices(ByteChefAppPlanDTO plan, Map<String, Long> dataTableIds) {
        Map<String, Long> projectDeploymentIds = new HashMap<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            Long projectDeploymentId = workflow.projectDeploymentId();

            if (projectDeploymentId != null) {
                projectDeploymentIds.put(workflow.key(), projectDeploymentId);
            }
        }

        return new AppNeedChoices(dataTableIds, Map.of(), projectDeploymentIds, Map.of());
    }

    private DataTableInfo getDataTableInfo(long dataTableId) {
        DataTableService dataTableService = dataTableServiceProvider.getObject();

        Optional<DataTableInfo> dataTableInfo = dataTableService.fetchDataTableInfo(
            dataTableId, Environment.DEVELOPMENT.ordinal());

        return dataTableInfo.orElseThrow(() -> AppDataTableBindingRules.newNotFoundException(dataTableId));
    }

    private AppNeeds getNeeds(Project project, ByteChefAppPlanDTO plan, Map<String, Long> dataTableIds) {
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>();

        for (PlannedTable table : plan.tables()) {
            DataTableInfo dataTableInfo = getDataTableInfo(dataTableIds.get(table.key()));

            tableNeeds.put(table.key(), ByteChefAppPlanNeeds.toTableNeed(table, dataTableInfo));
        }

        Map<String, WorkflowNeed> workflowNeeds = new LinkedHashMap<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            if (workflow.workflowUuid() != null) {
                workflowNeeds.put(workflow.key(), byteChefAppPlanNeeds.toWorkflowNeed(project, workflow));
            }
        }

        return new AppNeeds(workflowNeeds, tableNeeds, Map.of(), Map.of());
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
                    tableNeed.ownerColumn(), tableNeed.writableColumns(), List.copyOf(serverSetValues.keySet())));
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

    private static List<String> getPendingWorkflowKeys(App app, @Nullable AppBuilderPlan appBuilderPlan) {
        if (appBuilderPlan == null) {
            return List.of();
        }

        AppNeeds acceptedNeeds = getAcceptedNeeds(app);

        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();

        ByteChefAppPlanDTO plan = readPlan(appBuilderPlan);

        List<String> pendingWorkflowKeys = new ArrayList<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            if (workflow.workflowUuid() == null && !workflowNeeds.containsKey(workflow.key())) {
                pendingWorkflowKeys.add(workflow.key());
            }
        }

        return pendingWorkflowKeys;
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

    private List<String> getWorkflowUuids(Project project) {
        return projectWorkflowService.getProjectWorkflows(project.getId(), project.getLastProjectVersion())
            .stream()
            .map(ProjectWorkflow::getUuidAsString)
            .toList();
    }

    private static ByteChefAppPlanDTO readPlan(AppBuilderPlan appBuilderPlan) {
        return JsonUtils.read(appBuilderPlan.getPlan(), ByteChefAppPlanDTO.class);
    }

    private ByteChefAppBuilderStateDTO toState(App app, @Nullable AppBuilderPlan appBuilderPlan) {
        AppInstance preview = getPreview(app.getId());
        AppNeeds acceptedNeeds = getAcceptedNeeds(app);

        return new ByteChefAppBuilderStateDTO(
            app.getId(), preview.getId(), app.getProjectId(), app.getName(),
            appBuilderPlan == null ? null : readPlan(appBuilderPlan), getPendingWorkflowKeys(app, appBuilderPlan),
            getNeededTables(acceptedNeeds), getNeededWorkflows(app, preview, acceptedNeeds),
            appNeedFillings.getMissingNeeds(preview, acceptedNeeds), byteChefAppDraftFiles.isAccepted(app),
            app.getAcceptedSourceHash(), app.isSourceUnread(),
            appBuilderPlan != null && appBuilderPlan.isWorkflowsDeployed());
    }

    private static ByteChefAppSummaryDTO toSummary(App app, @Nullable AppBuilderPlan appBuilderPlan) {
        return new ByteChefAppSummaryDTO(
            app.getId(), app.getProjectId(), app.getName(), getPendingWorkflowKeys(app, appBuilderPlan));
    }
}
