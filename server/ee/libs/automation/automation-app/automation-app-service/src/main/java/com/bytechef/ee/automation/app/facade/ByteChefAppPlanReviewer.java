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
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService.Webhook;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableNames;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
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

    private static final String DATA_TABLE = "Data table";
    private static final String HIDDEN_WORKFLOW_NAME = "a workflow you cannot see";
    private static final int MAX_COLUMN_NAME_LENGTH = 63;
    private static final int MAX_COLUMNS = 50;
    private static final int MAX_NAME_LENGTH = 256;
    private static final int MAX_PURPOSE_LENGTH = 500;
    private static final int MAX_SCREEN_LENGTH = 200;
    private static final int MAX_SCREENS = 20;
    private static final int MAX_TABLES = 10;
    private static final int MAX_WORKFLOWS = 20;
    private static final String WORKFLOW = "Workflow";
    private static final String WORKFLOW_KEY = "workflow";

    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final AppNeedFillings appNeedFillings;
    private final AppNeedNormalizer appNeedNormalizer;
    private final AppProjectAccess appProjectAccess;
    private final AppService appService;
    private final ByteChefAppPlanNeeds byteChefAppPlanNeeds;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;
    private final ObjectProvider<DataTableWebhookService> dataTableWebhookServiceProvider;
    private final ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    ByteChefAppPlanReviewer(
        AppCallableWorkflowResolver appCallableWorkflowResolver, AppNeedFillings appNeedFillings,
        AppProjectAccess appProjectAccess, AppService appService, CallableWorkflowChecker callableWorkflowChecker,
        ObjectProvider<DataTableService> dataTableServiceProvider,
        ObjectProvider<DataTableWebhookService> dataTableWebhookServiceProvider,
        ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider,
        ProjectDeploymentService projectDeploymentService, ProjectOwnershipService projectOwnershipService,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.appNeedFillings = appNeedFillings;
        this.appNeedNormalizer = new AppNeedNormalizer(
            appProjectAccess, callableWorkflowChecker, projectService, projectWorkflowService);
        this.appProjectAccess = appProjectAccess;
        this.appService = appService;
        this.byteChefAppPlanNeeds = new ByteChefAppPlanNeeds(projectDeploymentService, projectService);
        this.dataTableServiceProvider = dataTableServiceProvider;
        this.dataTableWebhookServiceProvider = dataTableWebhookServiceProvider;
        this.projectCodeWorkflowInfoSupplierProvider = projectCodeWorkflowInfoSupplierProvider;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    ByteChefAppPlanReviewDTO review(long workspaceId, @Nullable App existingApp, ByteChefAppPlanDTO plan) {
        List<String> problems = new ArrayList<>();

        Project project = getProject(workspaceId, existingApp, plan, problems);

        reviewName(workspaceId, existingApp, project, plan, problems);
        reviewDescription(plan.description(), problems);
        reviewScreens(plan.screens(), problems);

        App app = existingApp == null ? newApp(workspaceId, project) : existingApp;

        AppInstance appInstance = newAppInstance(workspaceId);

        Map<String, String> tableNames = new LinkedHashMap<>();
        Map<String, List<String>> triggeredWorkflowNames = new LinkedHashMap<>();

        reviewTables(appInstance, plan.tables(), tableNames, triggeredWorkflowNames, problems);

        Map<String, String> workflowNames = reviewWorkflows(app, appInstance, project, plan, problems);

        return new ByteChefAppPlanReviewDTO(
            problems, project == null ? null : project.getName(), tableNames, workflowNames, triggeredWorkflowNames);
    }

    private static void addProblem(List<String> problems, String label, Exception exception) {
        problems.add(label + ": " + exception.getMessage());
    }

    private static boolean checkKey(
        String kind, String label, @Nullable String key, Set<String> keys, List<String> problems) {

        if (keys.contains(key)) {
            problems.add("%s: the key is planned more than once".formatted(label));

            return false;
        }

        Set<String> keysWithKey = new HashSet<>(keys);

        keysWithKey.add(key);

        try {
            AppNeedNormalizer.checkKeys(kind, keysWithKey);
        } catch (ConfigurationException configurationException) {
            addProblem(problems, label, configurationException);

            return false;
        }

        keys.add(key);

        return true;
    }

    private static boolean checkNewTableName(
        String label, long workspaceId, String newTableName, Set<String> newTableNames,
        DataTableService dataTableService, List<String> problems) {

        String normalizedName;

        try {
            normalizedName = DataTableNames.normalize(newTableName);
        } catch (DataTableException dataTableException) {
            problems.add(
                ("%s: %s. Use lower case letters, digits and underscores, start with a letter or an underscore, and "
                    + "don't start with 'dt_'").formatted(label, dataTableException.getMessage()));

            return false;
        }

        if (!newTableNames.add(normalizedName)) {
            problems.add(
                "%s: the new table '%s' is planned more than once. Give each new table its own name".formatted(
                    label, normalizedName));

            return true;
        }

        Optional<DataTable> existingDataTable = dataTableService.fetchDataTable(workspaceId, normalizedName);

        if (existingDataTable.isEmpty()) {
            return true;
        }

        DataTable dataTable = existingDataTable.get();

        Optional<DataTableInfo> developmentDataTableInfo = dataTableService.fetchDataTableInfo(
            dataTable.getId(), Environment.DEVELOPMENT.ordinal());

        String advice = developmentDataTableInfo.isPresent()
            ? "Use it with dataTableId %s, or choose another name".formatted(dataTable.getId())
            : "Choose another name";

        problems.add(
            "%s: a data table named '%s' already exists in the workspace. %s".formatted(
                label, normalizedName, advice));

        return true;
    }

    private Optional<CallableWorkflow> fetchProjectWorkflow(Project project, String workflowUuid) {
        return projectWorkflowService
            .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), workflowUuid)
            .map(ProjectWorkflow::getWorkflowId)
            .flatMap(appCallableWorkflowResolver::fetchCallableWorkflow);
    }

    private static @Nullable String getColumnProblem(@Nullable PlannedColumn column, Set<String> columnKeys) {
        if (column == null || StringUtils.isBlank(column.name())) {
            return "Every column needs a name";
        }

        String columnName = column.name();

        if (columnName.length() > MAX_COLUMN_NAME_LENGTH) {
            return "Column '%s' must not be longer than %s characters".formatted(columnName, MAX_COLUMN_NAME_LENGTH);
        }

        if (!columnKeys.add(AppDataTableBindingRules.toColumnKey(columnName))) {
            return "Column '%s' is planned more than once".formatted(columnName);
        }

        if (column.type() == null || column.type() == ColumnType.LINK) {
            List<ColumnType> columnTypes = Arrays.stream(ColumnType.values())
                .filter(columnType -> columnType != ColumnType.LINK)
                .toList();

            return "Column '%s' needs a type that an app can use, one of %s".formatted(columnName, columnTypes);
        }

        return null;
    }

    private @Nullable DataTableInfo getDataTableInfo(
        String label, AppInstance appInstance, PlannedTable table, Set<String> newTableNames, List<String> problems) {

        Long dataTableId = table.dataTableId();
        String newTableName = table.newTableName();

        if ((dataTableId == null) == (newTableName == null)) {
            problems.add(
                "%s: give either dataTableId for an existing table or newTableName for a new one".formatted(label));

            return null;
        }

        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (dataTableService == null) {
            problems.add("%s: data tables are turned off on this server".formatted(label));

            return null;
        }

        if (dataTableId == null) {
            boolean nameValid = checkNewTableName(
                label, appInstance.getWorkspaceId(), newTableName, newTableNames, dataTableService, problems);

            DataTableInfo newDataTableInfo = getNewDataTableInfo(label, newTableName, table, problems);

            return nameValid ? newDataTableInfo : null;
        }

        try {
            return AppDataTableBindingRules.getBindableDataTableInfo(appInstance, dataTableService, dataTableId);
        } catch (ConfigurationException configurationException) {
            addProblem(problems, label, configurationException);

            return null;
        }
    }

    private static @Nullable String getExistingColumnsProblem(PlannedTable table, DataTableInfo dataTableInfo) {
        Map<String, String> existingColumns = new LinkedHashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            existingColumns.put(AppDataTableBindingRules.toColumnKey(columnSpec.name()), columnSpec.name());
        }

        String existingColumnNames = String.join(", ", existingColumns.values());

        List<String> columns = table.columns();

        if (columns.isEmpty()) {
            return "list in columns what the app may read of the table '%s'. It has the columns %s".formatted(
                dataTableInfo.name(), existingColumnNames);
        }

        Set<String> columnKeys = new HashSet<>();

        for (String column : columns) {
            String columnKey = AppDataTableBindingRules.toColumnKey(column);

            if (!existingColumns.containsKey(columnKey)) {
                return "the table '%s' has no column '%s'. It has the columns %s".formatted(
                    dataTableInfo.name(), column, existingColumnNames);
            }

            columnKeys.add(columnKey);
        }

        for (String usedColumn : getUsedColumns(table)) {
            String usedColumnKey = AppDataTableBindingRules.toColumnKey(usedColumn);

            if (existingColumns.containsKey(usedColumnKey) && !columnKeys.contains(usedColumnKey)) {
                return "the column '%s' must also be listed in columns".formatted(usedColumn);
            }
        }

        return null;
    }

    private static String getLabel(String kind, int index, @Nullable String key) {
        return StringUtils.isBlank(key) ? kind + " " + (index + 1) : kind + " '" + key + "'";
    }

    private static @Nullable String getMalformedProblem(PlannedTable table) {
        for (AppDataTableOperation operation : table.operations()) {
            if (operation == null) {
                return "an operation is empty";
            }
        }

        for (String column : table.columns()) {
            if (column == null) {
                return "a column has no name";
            }
        }

        for (String writableColumn : table.writableColumns()) {
            if (writableColumn == null) {
                return "a writable column has no name";
            }
        }

        Map<String, AppServerSetValue> serverSetValues = table.serverSetValues();

        for (Map.Entry<String, AppServerSetValue> entry : serverSetValues.entrySet()) {
            AppServerSetValue serverSetValue = entry.getValue();

            if (serverSetValue == null || serverSetValue.type() == null) {
                return "the server-set value of column '%s' needs a type".formatted(entry.getKey());
            }
        }

        List<PlannedColumn> newColumns = table.newColumns();

        if (table.dataTableId() != null && !newColumns.isEmpty()) {
            return "newColumns can only be given together with newTableName";
        }

        List<String> columns = table.columns();

        if (table.dataTableId() == null && !columns.isEmpty()) {
            return "columns can only be given together with dataTableId; an app reads every column of a new table";
        }

        return null;
    }

    private static @Nullable DataTableInfo getNewDataTableInfo(
        String label, String newTableName, PlannedTable table, List<String> problems) {

        List<PlannedColumn> newColumns = table.newColumns();

        if (newColumns.isEmpty()) {
            problems.add("%s: a new table needs at least one column".formatted(label));

            return null;
        }

        if (newColumns.size() > MAX_COLUMNS) {
            problems.add("%s: a new table can have at most %s columns".formatted(label, MAX_COLUMNS));

            return null;
        }

        List<ColumnSpec> columnSpecs = new ArrayList<>();
        Set<String> columnKeys = new HashSet<>();

        for (PlannedColumn column : newColumns) {
            String problem = getColumnProblem(column, columnKeys);

            if (problem == null) {
                columnSpecs.add(new ColumnSpec(column.name(), column.type()));
            } else {
                problems.add(label + ": " + problem);
            }
        }

        if (columnSpecs.size() < newColumns.size()) {
            return null;
        }

        return new DataTableInfo(0L, newTableName, null, null, columnSpecs, Instant.EPOCH);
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

        Optional<Project> fetchedProject = projectService.fetchProject(projectId)
            .filter(curProject -> Objects.equals(curProject.getWorkspaceId(), workspaceId))
            .filter(appProjectAccess::isProjectAccessible);

        if (fetchedProject.isEmpty()) {
            problems.add("Project %s not found".formatted(projectId));

            return null;
        }

        Project project = fetchedProject.get();

        reviewProject(project, plan.workflows(), problems);

        return project;
    }

    private List<String> getTriggeredWorkflowNames(AppInstance appInstance, long dataTableId) {
        DataTableWebhookService dataTableWebhookService = dataTableWebhookServiceProvider.getIfAvailable();

        if (dataTableWebhookService == null) {
            return List.of();
        }

        Set<String> workflowNames = new TreeSet<>();

        for (Webhook webhook : dataTableWebhookService.listWebhooks(dataTableId, appInstance.getEnvironmentId())) {
            if (webhook.workflowExecutionId() == null) {
                continue;
            }

            WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.parse(webhook.workflowExecutionId());

            if (workflowExecutionId.getJobPrincipalId() >= 0) {
                workflowNames.add(getTriggeredWorkflowName(workflowExecutionId));
            }
        }

        return List.copyOf(workflowNames);
    }

    private String getTriggeredWorkflowName(WorkflowExecutionId workflowExecutionId) {
        if (workflowExecutionId.getType() != PlatformType.AUTOMATION) {
            return HIDDEN_WORKFLOW_NAME;
        }

        long projectDeploymentId = workflowExecutionId.getJobPrincipalId();

        Project project = byteChefAppPlanNeeds.fetchDeployedProject(projectDeploymentId);

        if (project == null || !appProjectAccess.isProjectAccessible(project)) {
            return HIDDEN_WORKFLOW_NAME;
        }

        return projectWorkflowService
            .fetchProjectWorkflowWorkflowId(projectDeploymentId, workflowExecutionId.getWorkflowUuid())
            .flatMap(workflowService::fetchWorkflow)
            .map(Workflow::getLabel)
            .orElse(HIDDEN_WORKFLOW_NAME);
    }

    private static List<String> getUsedColumns(PlannedTable table) {
        List<String> usedColumns = new ArrayList<>(table.writableColumns());

        String ownerColumn = table.ownerColumn();

        if (ownerColumn != null) {
            usedColumns.add(ownerColumn);
        }

        Map<String, AppServerSetValue> serverSetValues = table.serverSetValues();

        usedColumns.addAll(serverSetValues.keySet());

        return usedColumns;
    }

    private static boolean hasControlCharacter(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (Character.isISOControl(text.charAt(index))) {
                return true;
            }
        }

        return false;
    }

    private static boolean isNew(@Nullable PlannedWorkflow workflow) {
        return workflow != null && workflow.workflowUuid() == null && workflow.projectDeploymentId() == null;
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

    private static void reviewDescription(@Nullable String description, List<String> problems) {
        if (description != null && hasControlCharacter(description)) {
            problems.add("The description of the app must not contain a control character, such as a line break");
        }
    }

    private void reviewName(
        long workspaceId, @Nullable App existingApp, @Nullable Project project, ByteChefAppPlanDTO plan,
        List<String> problems) {

        String name = plan.name();

        if (StringUtils.isBlank(name)) {
            problems.add("The app needs a name");
        } else if (name.length() > MAX_NAME_LENGTH) {
            problems.add("The name of the app must not be longer than %s characters".formatted(MAX_NAME_LENGTH));
        } else if (hasControlCharacter(name)) {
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
                    ("The project '%s' already has an app named '%s', app %s. Change that app, or choose another "
                        + "name").formatted(project.getName(), name, app.getId()));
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

    private void reviewTables(
        AppInstance appInstance, List<PlannedTable> tables, Map<String, String> tableNames,
        Map<String, List<String>> triggeredWorkflowNames, List<String> problems) {

        if (tables.size() > MAX_TABLES) {
            problems.add("The plan can have at most %s data tables".formatted(MAX_TABLES));

            return;
        }

        Set<String> keys = new HashSet<>();
        Set<String> newTableNames = new HashSet<>();
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>();

        for (int index = 0; index < tables.size(); index++) {
            PlannedTable table = tables.get(index);

            if (table == null) {
                problems.add("Data table %s is empty".formatted(index + 1));

                continue;
            }

            String key = table.key();

            String label = getLabel(DATA_TABLE, index, key);

            boolean keyValid = checkKey(DATA_TABLE, label, key, keys, problems);

            DataTableInfo dataTableInfo = getDataTableInfo(label, appInstance, table, newTableNames, problems);

            if (dataTableInfo == null) {
                continue;
            }

            TableNeed tableNeed = reviewTableNeed(label, table, dataTableInfo, tableNeeds, problems);

            if (!keyValid) {
                continue;
            }

            if (tableNeed != null) {
                tableNeeds.put(key, tableNeed);
            }

            Long dataTableId = table.dataTableId();

            if (dataTableId == null) {
                continue;
            }

            tableNames.put(key, dataTableInfo.name());

            if (writes(table)) {
                List<String> workflowNames = getTriggeredWorkflowNames(appInstance, dataTableId);

                if (!workflowNames.isEmpty()) {
                    triggeredWorkflowNames.put(key, workflowNames);
                }
            }
        }
    }

    private static @Nullable TableNeed reviewTableNeed(
        String label, PlannedTable table, DataTableInfo dataTableInfo, Map<String, TableNeed> otherTableNeeds,
        List<String> problems) {

        String problem = getMalformedProblem(table);

        if (problem == null && table.dataTableId() != null) {
            problem = getExistingColumnsProblem(table, dataTableInfo);
        }

        if (problem != null) {
            problems.add(label + ": " + problem);

            return null;
        }

        TableNeed tableNeed = ByteChefAppPlanNeeds.toTableNeed(table, dataTableInfo);

        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>(otherTableNeeds);

        tableNeeds.remove(table.key());
        tableNeeds.put(table.key(), tableNeed);

        try {
            AppDataTableBindingRules.normalizeNeeds(tableNeeds);

            return tableNeed;
        } catch (ConfigurationException configurationException) {
            addProblem(problems, label, configurationException);

            return null;
        }
    }

    private Map<String, String> reviewWorkflows(
        App app, AppInstance appInstance, @Nullable Project project, ByteChefAppPlanDTO plan, List<String> problems) {

        List<PlannedWorkflow> workflows = plan.workflows();

        if (workflows.size() > MAX_WORKFLOWS) {
            problems.add("The plan can have at most %s workflows".formatted(MAX_WORKFLOWS));

            return Map.of();
        }

        Set<String> keys = new HashSet<>();
        Map<String, String> workflowNames = new LinkedHashMap<>();
        boolean projectMissing = project == null && plan.projectId() != null;

        for (int index = 0; index < workflows.size(); index++) {
            PlannedWorkflow workflow = workflows.get(index);

            if (workflow == null) {
                problems.add("Workflow %s is empty".formatted(index + 1));

                continue;
            }

            String key = workflow.key();

            String label = getLabel(WORKFLOW, index, key);

            boolean keyValid = checkKey(WORKFLOW, label, key, keys, problems);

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
                    app, appInstance, project, workflow);

                if (keyValid && callableWorkflow.isPresent()) {
                    CallableWorkflow existingWorkflow = callableWorkflow.get();

                    workflowNames.put(key, existingWorkflow.label());
                }
            } catch (ConfigurationException configurationException) {
                addProblem(problems, label, configurationException);
            }
        }

        return workflowNames;
    }

    private Optional<CallableWorkflow> reviewExistingWorkflow(
        App app, AppInstance appInstance, @Nullable Project project, PlannedWorkflow workflow) {

        WorkflowNeed workflowNeed = byteChefAppPlanNeeds.toWorkflowNeed(project, workflow);

        Long projectDeploymentId = workflow.projectDeploymentId();

        if (projectDeploymentId == null) {
            if (project == null) {
                throw newPlanException(
                    "the workflow %s cannot be in the new project this plan creates. Give projectId, or a "
                        + "projectDeploymentId that runs it",
                    workflow.workflowUuid());
            }

            appNeedNormalizer.normalize(
                app, new AppNeeds(Map.of(WORKFLOW_KEY, workflowNeed), Map.of(), Map.of(), Map.of()));

            return fetchProjectWorkflow(project, workflow.workflowUuid());
        }

        if (project != null && Objects.equals(project.getUuid(), String.valueOf(workflowNeed.projectUuid()))) {
            throw newPlanException(
                "the workflow %s belongs to the app's own project. Plan it without projectDeploymentId",
                workflow.workflowUuid());
        }

        appNeedFillings.checkWorkflow(app, appInstance, workflowNeed, projectDeploymentId);

        return appCallableWorkflowResolver.resolve(
            appInstance.getWorkspaceId(), appInstance.getEnvironment(), projectDeploymentId, workflow.workflowUuid());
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

    private static boolean writes(PlannedTable table) {
        for (AppDataTableOperation operation : table.operations()) {
            if (operation != AppDataTableOperation.READ) {
                return true;
            }
        }

        return false;
    }
}
