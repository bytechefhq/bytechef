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
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.domain.AppColumnTypes;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.facade.ByteChefAppPlanLinks.ResolvedLink;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.exception.ConfigurationException;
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
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.time.Instant;
import java.util.ArrayList;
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

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppPlanTableReviewer {

    private static final String DATA_TABLE = "Data table";
    private static final String DATA_TABLE_CREATE = "DATA_TABLE_CREATE";
    private static final String HIDDEN_WORKFLOW_NAME = "a workflow you cannot see";
    private static final int MAX_COLUMN_NAME_LENGTH = 63;
    private static final int MAX_COLUMNS = 50;
    private static final int MAX_TABLES = 10;
    private static final LinkSpec PLANNED_LINK_SPEC = new LinkSpec(1L, LinkDeleteRule.BLOCK, null);

    private final AppProjectAccess appProjectAccess;
    private final ByteChefAppPlanLinks byteChefAppPlanLinks;
    private final ByteChefAppPlanNeeds byteChefAppPlanNeeds;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;
    private final ObjectProvider<DataTableWebhookService> dataTableWebhookServiceProvider;
    private final PermissionService permissionService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    ByteChefAppPlanTableReviewer(
        AppProjectAccess appProjectAccess, ByteChefAppPlanNeeds byteChefAppPlanNeeds,
        ObjectProvider<DataTableService> dataTableServiceProvider,
        ObjectProvider<DataTableWebhookService> dataTableWebhookServiceProvider, PermissionService permissionService,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService) {

        this.appProjectAccess = appProjectAccess;
        this.byteChefAppPlanLinks = new ByteChefAppPlanLinks(dataTableServiceProvider);
        this.byteChefAppPlanNeeds = byteChefAppPlanNeeds;
        this.dataTableServiceProvider = dataTableServiceProvider;
        this.dataTableWebhookServiceProvider = dataTableWebhookServiceProvider;
        this.permissionService = permissionService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    Map<String, TableNeed> review(
        AppInstance appInstance, ByteChefAppCurrentPlan currentPlan, List<PlannedTable> tables,
        Map<String, String> tableNames, Map<String, List<String>> triggeredWorkflowNames,
        Map<String, Map<String, ResolvedLink>> links, List<String> problems) {

        ByteChefAppPlanDTO currentAppPlan = currentPlan.plan();

        List<PlannedTable> currentTables = currentAppPlan.tables();

        if (tables.size() > Math.max(MAX_TABLES, currentTables.size())) {
            problems.add("The plan can have at most %s data tables".formatted(MAX_TABLES));

            return Map.of();
        }

        reviewCreatePermission(appInstance.getWorkspaceId(), tables, problems);

        Set<String> keys = new HashSet<>();
        Set<String> newTableNames = new HashSet<>();
        Map<String, TableNeed> hiddenTableNeeds = currentPlan.hiddenTableNeeds();
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>(hiddenTableNeeds);

        for (int index = 0; index < tables.size(); index++) {
            PlannedTable table = tables.get(index);

            if (table == null) {
                problems.add("Data table %s is empty".formatted(index + 1));

                continue;
            }

            String key = table.key();

            String label = ByteChefAppPlanProblems.getLabel(DATA_TABLE, index, key);

            boolean keyValid = ByteChefAppPlanProblems.checkKey(
                DATA_TABLE, label, key, keys, hiddenTableNeeds.keySet(), problems);

            DataTableInfo dataTableInfo = getDataTableInfo(
                label, appInstance, tables, table, newTableNames, problems);

            if (dataTableInfo == null) {
                continue;
            }

            Map<String, ResolvedLink> linksOfTable = new LinkedHashMap<>();

            TableNeed tableNeed = reviewTableNeed(
                label, appInstance.getWorkspaceId(), tables, table, dataTableInfo, currentPlan, tableNeeds,
                linksOfTable, problems);

            if (!keyValid) {
                continue;
            }

            if (tableNeed != null) {
                tableNeeds.put(key, tableNeed);
                links.put(key, linksOfTable);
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

        problems.addAll(ByteChefAppPlanLinks.getCircleProblems(tables));

        return tableNeeds;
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

    private static boolean deletes(PlannedTable table) {
        Set<AppDataTableOperation> operations = table.operations();

        return operations.contains(AppDataTableOperation.DELETE);
    }

    private static @Nullable String getColumnProblem(
        List<PlannedTable> tables, PlannedTable table, @Nullable PlannedColumn column, Set<String> columnKeys) {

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

        if (column.type() == null || !AppColumnTypes.PLAN_TYPES.contains(column.type())) {
            return "Column '%s' needs a type that an app can use, one of %s".formatted(
                columnName, AppColumnTypes.PLAN_TYPES);
        }

        return ByteChefAppPlanLinks.getTargetProblem(table, column, tables);
    }

    private @Nullable DataTableInfo getDataTableInfo(
        String label, AppInstance appInstance, List<PlannedTable> tables, PlannedTable table,
        Set<String> newTableNames, List<String> problems) {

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

            DataTableInfo newDataTableInfo = getNewDataTableInfo(label, newTableName, tables, table, problems);

            return nameValid ? newDataTableInfo : null;
        }

        try {
            DataTableInfo dataTableInfo = AppDataTableBindingRules.getBindableDataTableInfo(
                appInstance, dataTableService, dataTableId);

            if (deletes(table) && hasClearedLinks(dataTableService, appInstance, dataTableId)) {
                problems.add(
                    ("%s: an app cannot delete rows of the table '%s', because the links to them would be "
                        + "cleared. Leave DELETE out of operations").formatted(label, dataTableInfo.name()));
            }

            return dataTableInfo;
        } catch (ConfigurationException configurationException) {
            ByteChefAppPlanProblems.add(problems, label, configurationException);

            return null;
        }
    }

    private static @Nullable String getExistingColumnsProblem(
        PlannedTable table, DataTableInfo dataTableInfo, ByteChefAppCurrentPlan currentPlan) {

        Optional<PlannedTable> currentTable = currentPlan.fetchTable(table.key())
            .filter(plannedTable -> Objects.equals(plannedTable.dataTableId(), table.dataTableId()));

        Set<String> currentFileColumnKeys = currentTable
            .map(plannedTable -> getFileColumnKeys(plannedTable, currentPlan.acceptedNeeds()))
            .orElse(Set.of());

        String fileColumnProblem = getFileColumnProblem(table, dataTableInfo, currentTable, currentFileColumnKeys);

        if (fileColumnProblem != null) {
            return fileColumnProblem;
        }

        Map<String, String> existingColumns = new LinkedHashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            existingColumns.put(AppDataTableBindingRules.toColumnKey(columnSpec.name()), columnSpec.name());
        }

        String usableColumnsText = getUsableColumnsText(dataTableInfo, currentFileColumnKeys);

        List<String> columns = table.columns();

        boolean readsNoColumn = currentTable.map(PlannedTable::columns)
            .map(List::isEmpty)
            .orElse(false);

        if (columns.isEmpty() && !readsNoColumn) {
            return "list in columns what the app may read of the table '%s'. %s".formatted(
                dataTableInfo.name(), usableColumnsText);
        }

        Set<String> columnKeys = new HashSet<>();

        for (String column : columns) {
            String columnKey = AppDataTableBindingRules.toColumnKey(column);

            if (!existingColumns.containsKey(columnKey)) {
                return "the table '%s' has no column '%s'. %s".formatted(
                    dataTableInfo.name(), column, usableColumnsText);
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

    private static Set<String> getFileColumnKeys(PlannedTable currentTable, AppNeeds acceptedNeeds) {
        Map<String, TableNeed> tableNeeds = acceptedNeeds.tables();

        TableNeed tableNeed = tableNeeds.get(currentTable.key());

        Map<String, ColumnType> columns = tableNeed.columns();

        Set<String> fileColumnKeys = new HashSet<>();

        for (Map.Entry<String, ColumnType> entry : columns.entrySet()) {
            if (entry.getValue() == ColumnType.FILE) {
                fileColumnKeys.add(AppDataTableBindingRules.toColumnKey(entry.getKey()));
            }
        }

        return fileColumnKeys;
    }

    private static @Nullable String getFileColumnProblem(
        PlannedTable table, DataTableInfo dataTableInfo, Optional<PlannedTable> currentTable,
        Set<String> currentFileColumnKeys) {

        Set<String> namedColumnKeys = toColumnKeys(table.columns());

        namedColumnKeys.addAll(toColumnKeys(getUsedColumns(table)));

        Set<String> newWritableColumnKeys = toColumnKeys(table.writableColumns());

        newWritableColumnKeys.removeAll(
            toColumnKeys(
                currentTable.map(PlannedTable::writableColumns)
                    .orElse(List.of())));

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            String columnKey = AppDataTableBindingRules.toColumnKey(columnSpec.name());

            if (columnSpec.type() != ColumnType.FILE || !namedColumnKeys.contains(columnKey)) {
                continue;
            }

            if (!currentFileColumnKeys.contains(columnKey)) {
                return ("Column '%s' holds files, which a plan cannot add. Leave it out; a person can add it in the "
                    + "app's needs").formatted(columnSpec.name());
            }

            if (newWritableColumnKeys.contains(columnKey)) {
                return ("Column '%s' holds files, and a plan cannot make it writable. Keep it in columns and take "
                    + "it out of writableColumns; a person can change it in the app's needs")
                        .formatted(columnSpec.name());
            }
        }

        return null;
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
        String label, String newTableName, List<PlannedTable> tables, PlannedTable table, List<String> problems) {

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
            String problem = getColumnProblem(tables, table, column, columnKeys);

            if (problem == null) {
                columnSpecs.add(
                    new ColumnSpec(
                        column.name(), column.type(), column.type() == ColumnType.LINK ? PLANNED_LINK_SPEC : null));
            } else {
                problems.add(label + ": " + problem);
            }
        }

        if (columnSpecs.size() < newColumns.size()) {
            return null;
        }

        return new DataTableInfo(0L, newTableName, null, null, columnSpecs, Instant.EPOCH);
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

    String getTableName(AppInstance appInstance, PlannedTable table) {
        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();
        Long dataTableId = table.dataTableId();

        if (dataTableService == null || dataTableId == null) {
            return table.key();
        }

        return dataTableService.fetchDataTableInfo(dataTableId, appInstance.getEnvironmentId())
            .map(DataTableInfo::name)
            .orElse(table.key());
    }

    private static String getUsableColumnsText(DataTableInfo dataTableInfo, Set<String> currentFileColumnKeys) {
        List<String> usableColumns = new ArrayList<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            if (columnSpec.type() != ColumnType.FILE ||
                currentFileColumnKeys.contains(AppDataTableBindingRules.toColumnKey(columnSpec.name()))) {

                usableColumns.add(columnSpec.name());
            }
        }

        return usableColumns.isEmpty()
            ? "It has no columns that the app can use" : "It has the columns " + String.join(", ", usableColumns);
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

    private static boolean hasClearedLinks(
        DataTableService dataTableService, AppInstance appInstance, long dataTableId) {

        return dataTableService.getLinksTo(dataTableId, appInstance.getEnvironmentId())
            .stream()
            .anyMatch(linkColumn -> linkColumn.getOnDelete() != LinkDeleteRule.BLOCK);
    }

    private void reviewCreatePermission(long workspaceId, List<PlannedTable> tables, List<String> problems) {
        boolean hasNewTable = tables.stream()
            .anyMatch(table -> table != null && table.newTableName() != null);

        if (hasNewTable && !permissionService.hasWorkspaceScope(workspaceId, DATA_TABLE_CREATE)) {
            problems.add(
                "The plan creates a data table, but you do not have %s in the workspace. Plan only existing data tables"
                    .formatted(DATA_TABLE_CREATE));
        }
    }

    private @Nullable TableNeed reviewTableNeed(
        String label, long workspaceId, List<PlannedTable> tables, PlannedTable table, DataTableInfo dataTableInfo,
        ByteChefAppCurrentPlan currentPlan, Map<String, TableNeed> otherTableNeeds, Map<String, ResolvedLink> links,
        List<String> problems) {

        String problem = getMalformedProblem(table);

        if (problem == null && table.dataTableId() != null) {
            problem = getExistingColumnsProblem(table, dataTableInfo, currentPlan);
        }

        if (problem != null) {
            problems.add(label + ": " + problem);

            return null;
        }

        List<String> linkProblems = new ArrayList<>();

        links.putAll(
            byteChefAppPlanLinks.resolve(workspaceId, currentPlan, tables, table, dataTableInfo, linkProblems));

        if (!linkProblems.isEmpty()) {
            for (String linkProblem : linkProblems) {
                problems.add(label + ": " + linkProblem);
            }

            return null;
        }

        TableNeed tableNeed = ByteChefAppPlanNeeds.toTableNeed(table, dataTableInfo, links, currentPlan);

        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>(otherTableNeeds);

        tableNeeds.remove(table.key());
        tableNeeds.put(table.key(), tableNeed);

        try {
            AppDataTableBindingRules.normalizeNeeds(tableNeeds);

            return tableNeed;
        } catch (ConfigurationException configurationException) {
            ByteChefAppPlanProblems.add(problems, label, configurationException);

            return null;
        }
    }

    private static Set<String> toColumnKeys(List<String> columns) {
        Set<String> columnKeys = new HashSet<>();

        for (String column : columns) {
            columnKeys.add(AppDataTableBindingRules.toColumnKey(column));
        }

        return columnKeys;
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
