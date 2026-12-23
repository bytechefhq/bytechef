/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppPlanChanges {

    private ByteChefAppPlanChanges() {
    }

    static List<String> getChanges(
        ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan, Map<String, TableNeed> tableNeeds,
        Function<PlannedTable, String> toTableName, Function<PlannedWorkflow, String> toWorkflowName) {

        ByteChefAppPlanDTO currentPlanDTO = currentPlan.plan();
        Set<String> changes = new LinkedHashSet<>();

        if (!StringUtils.isEmpty(currentPlanDTO.description()) && StringUtils.isEmpty(plan.description())) {
            changes.add("The app loses its description");
        }

        addRemovedTables(currentPlanDTO.tables(), plan.tables(), toTableName, changes);

        for (PlannedTable table : plan.tables()) {
            addTableChanges(currentPlan, table, tableNeeds.get(table.key()), changes);
        }

        addWorkflowChanges(currentPlanDTO.workflows(), plan.workflows(), toWorkflowName, changes);

        return List.copyOf(changes);
    }

    private static void addColumnDifferences(
        TableNeed currentTableNeed, TableNeed tableNeed, List<String> differences) {

        Map<String, ColumnType> currentColumns = toColumnKeys(currentTableNeed.columns());
        Set<AppDataTableOperation> operations = tableNeed.operations();
        Map<String, ColumnType> columns = new TreeMap<>(tableNeed.columns());

        for (Map.Entry<String, ColumnType> entry : columns.entrySet()) {
            String column = entry.getKey();
            ColumnType columnType = entry.getValue();
            ColumnType currentColumnType = currentColumns.get(AppDataTableBindingRules.toColumnKey(column));

            if (currentColumnType == null) {
                if (operations.contains(AppDataTableOperation.READ)) {
                    differences.add(
                        "the app can now also read '%s'".formatted(column) +
                            toRowsText(tableNeed.ownerColumn(), " of all people"));
                }
            } else if (currentColumnType != columnType) {
                differences.add(
                    "the column '%s' is now of type %s instead of %s".formatted(
                        column, columnType, currentColumnType));
            }
        }
    }

    private static void addOperationDifferences(
        TableNeed currentTableNeed, TableNeed tableNeed, List<String> differences) {

        Set<AppDataTableOperation> currentOperations = currentTableNeed.operations();
        Set<AppDataTableOperation> operations = tableNeed.operations();

        for (AppDataTableOperation operation : AppDataTableOperation.values()) {
            boolean gained = operations.contains(operation) && !currentOperations.contains(operation);

            if (gained || (operation == AppDataTableOperation.UPDATE && isFirstUpdate(currentTableNeed, tableNeed))) {
                differences.add("the app can now also " + toText(operation, tableNeed.ownerColumn()));
            }
        }
    }

    private static void addOwnerColumnDifference(
        TableNeed currentTableNeed, TableNeed tableNeed, List<String> differences) {

        String currentOwnerColumn = toColumnKey(currentTableNeed.ownerColumn());
        String ownerColumn = toColumnKey(tableNeed.ownerColumn());

        if (currentOwnerColumn == null || currentOwnerColumn.equals(ownerColumn)) {
            return;
        }

        if (ownerColumn == null) {
            differences.add(
                "people are no longer limited to their own rows (owner column '%s')".formatted(currentOwnerColumn));
        } else {
            differences.add(
                "the owner of a row is read from '%s' instead of '%s'".formatted(ownerColumn, currentOwnerColumn));
        }
    }

    private static void addRemovedTables(
        List<PlannedTable> currentTables, List<PlannedTable> tables, Function<PlannedTable, String> toTableName,
        Set<String> changes) {

        Map<String, PlannedTable> tablesByKey = new HashMap<>();

        for (PlannedTable table : tables) {
            tablesByKey.put(table.key(), table);
        }

        for (PlannedTable currentTable : currentTables) {
            if (!isSameTable(currentTable, tablesByKey.get(currentTable.key()))) {
                changes.add(
                    "The app no longer uses the data table '%s' as '%s'".formatted(
                        toTableName.apply(currentTable), currentTable.key()));
            }
        }
    }

    private static void addServerSetValueDifferences(
        TableNeed currentTableNeed, TableNeed tableNeed, List<String> differences) {

        Map<String, AppServerSetValue> currentServerSetValues = toColumnKeys(currentTableNeed.serverSetValues());
        Map<String, AppServerSetValue> serverSetValues = toColumnKeys(tableNeed.serverSetValues());

        for (Map.Entry<String, AppServerSetValue> entry : currentServerSetValues.entrySet()) {
            String column = entry.getKey();
            AppServerSetValue serverSetValue = serverSetValues.get(column);

            if (serverSetValue == null) {
                differences.add("the server no longer sets '%s'".formatted(column));
            } else if (!isSameValue(entry.getValue(), serverSetValue)) {
                differences.add("the server sets another value in '%s'".formatted(column));
            }
        }

        for (String column : serverSetValues.keySet()) {
            if (!currentServerSetValues.containsKey(column)) {
                differences.add("the server now sets '%s'".formatted(column));
            }
        }
    }

    private static void addTableChanges(
        ByteChefAppCurrentPlan currentPlan, PlannedTable table, TableNeed tableNeed, Set<String> changes) {

        String key = table.key();
        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();
        Map<String, TableNeed> currentTableNeeds = acceptedNeeds.tables();
        PlannedTable currentTable = currentPlan.fetchTable(key)
            .orElse(null);
        List<String> differences = new ArrayList<>();

        if (isSameTable(table, currentTable)) {
            differences.addAll(getDifferences(currentTableNeeds.get(key), tableNeed));
        } else {
            if (currentTable != null && tableNeed.ownerColumn() == null) {
                addOwnerColumnDifference(currentTableNeeds.get(key), tableNeed, differences);
            }

            differences.addAll(
                getClosestDifferences(getTableNeedsOfTheSameTable(currentPlan, table, tableNeed), tableNeed));
        }

        for (String difference : differences) {
            changes.add("Data table '%s': %s".formatted(key, difference));
        }
    }

    private static void addWorkflowChanges(
        List<PlannedWorkflow> currentWorkflows, List<PlannedWorkflow> workflows,
        Function<PlannedWorkflow, String> toWorkflowName, Set<String> changes) {

        Map<String, PlannedWorkflow> workflowsByKey = new HashMap<>();

        for (PlannedWorkflow workflow : workflows) {
            workflowsByKey.put(workflow.key(), workflow);
        }

        for (PlannedWorkflow currentWorkflow : currentWorkflows) {
            String key = currentWorkflow.key();
            PlannedWorkflow workflow = workflowsByKey.get(key);

            String currentWorkflowUuid = currentWorkflow.workflowUuid();

            if (currentWorkflowUuid == null) {
                if (workflow == null) {
                    changes.add("The planned workflow '%s' is no longer built".formatted(key));
                }
            } else if (workflow == null || !currentWorkflowUuid.equalsIgnoreCase(workflow.workflowUuid())) {
                changes.add(
                    "The app no longer uses the workflow '%s' as '%s'".formatted(
                        toWorkflowName.apply(currentWorkflow), key));
            } else if (!Objects.equals(currentWorkflow.projectDeploymentId(), workflow.projectDeploymentId())) {
                changes.add(
                    "The app calls the workflow '%s' as '%s' through another deployment".formatted(
                        toWorkflowName.apply(currentWorkflow), key));
            }
        }
    }

    private static void addWritableColumnDifferences(
        TableNeed currentTableNeed, TableNeed tableNeed, List<String> differences) {

        Set<String> currentWritableColumns = new HashSet<>();

        for (String writableColumn : currentTableNeed.writableColumns()) {
            currentWritableColumns.add(AppDataTableBindingRules.toColumnKey(writableColumn));
        }

        Set<AppDataTableOperation> operations = tableNeed.operations();
        String rowsText = operations.contains(AppDataTableOperation.UPDATE)
            ? toRowsText(tableNeed.ownerColumn(), " in the rows of all people") : "";

        for (String writableColumn : tableNeed.writableColumns()) {
            if (!currentWritableColumns.contains(AppDataTableBindingRules.toColumnKey(writableColumn))) {
                differences.add("the app can now also write '%s'".formatted(writableColumn) + rowsText);
            }
        }
    }

    private static List<String> getClosestDifferences(List<TableNeed> currentTableNeeds, TableNeed tableNeed) {
        return currentTableNeeds.stream()
            .map(currentTableNeed -> getDifferences(currentTableNeed, tableNeed))
            .min(Comparator.comparingInt(List::size))
            .orElse(List.of());
    }

    private static List<String> getDifferences(TableNeed currentTableNeed, TableNeed tableNeed) {
        List<String> differences = new ArrayList<>();

        addOwnerColumnDifference(currentTableNeed, tableNeed, differences);
        addOperationDifferences(currentTableNeed, tableNeed, differences);
        addColumnDifferences(currentTableNeed, tableNeed, differences);
        addWritableColumnDifferences(currentTableNeed, tableNeed, differences);
        addServerSetValueDifferences(currentTableNeed, tableNeed, differences);

        return differences;
    }

    private static List<TableNeed> getTableNeedsOfTheSameTable(
        ByteChefAppCurrentPlan currentPlan, PlannedTable table, TableNeed tableNeed) {

        ByteChefAppPlanDTO currentPlanDTO = currentPlan.plan();
        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();
        Map<String, TableNeed> currentTableNeeds = acceptedNeeds.tables();
        List<TableNeed> tableNeeds = new ArrayList<>();

        for (PlannedTable currentTable : currentPlanDTO.tables()) {
            if (isSameTable(table, currentTable)) {
                tableNeeds.add(currentTableNeeds.get(currentTable.key()));
            }
        }

        if (!tableNeeds.isEmpty()) {
            return tableNeeds;
        }

        Map<String, TableNeed> hiddenTableNeeds = currentPlan.hiddenTableNeeds();
        String tableName = tableNeed.tableName();

        return hiddenTableNeeds.values()
            .stream()
            .filter(hiddenTableNeed -> tableName.equalsIgnoreCase(hiddenTableNeed.tableName()))
            .toList();
    }

    private static boolean isFirstUpdate(TableNeed currentTableNeed, TableNeed tableNeed) {
        Set<AppDataTableOperation> operations = tableNeed.operations();
        List<String> currentWritableColumns = currentTableNeed.writableColumns();
        List<String> writableColumns = tableNeed.writableColumns();

        return operations.contains(AppDataTableOperation.UPDATE) && currentWritableColumns.isEmpty() &&
            !writableColumns.isEmpty();
    }

    private static boolean isSameTable(PlannedTable table, @Nullable PlannedTable otherTable) {
        return otherTable != null && table.dataTableId() != null &&
            Objects.equals(table.dataTableId(), otherTable.dataTableId());
    }

    private static boolean isSameValue(AppServerSetValue serverSetValue, AppServerSetValue otherServerSetValue) {
        return Objects.equals(
            AppNeedRules.hash(toTableNeed(serverSetValue)), AppNeedRules.hash(toTableNeed(otherServerSetValue)));
    }

    private static @Nullable String toColumnKey(@Nullable String column) {
        return column == null ? null : AppDataTableBindingRules.toColumnKey(column);
    }

    private static <T> Map<String, T> toColumnKeys(Map<String, T> valuesByColumn) {
        Map<String, T> valuesByColumnKey = new TreeMap<>();

        for (Map.Entry<String, T> entry : valuesByColumn.entrySet()) {
            valuesByColumnKey.put(AppDataTableBindingRules.toColumnKey(entry.getKey()), entry.getValue());
        }

        return valuesByColumnKey;
    }

    private static String toRowsText(@Nullable String ownerColumn, String allPeopleText) {
        return ownerColumn == null ? allPeopleText : ", each person only in their own rows";
    }

    private static TableNeed toTableNeed(AppServerSetValue serverSetValue) {
        return new TableNeed("table", Map.of(), Set.of(), null, List.of(), Map.of("column", serverSetValue));
    }

    private static String toText(AppDataTableOperation operation, @Nullable String ownerColumn) {
        if (operation == AppDataTableOperation.CREATE) {
            return "add rows";
        }

        String verb = toVerb(operation);

        return ownerColumn == null
            ? verb + " the rows of all people" : verb + " rows, each person only their own";
    }

    private static String toVerb(AppDataTableOperation operation) {
        return switch (operation) {
            case READ -> "read";
            case CREATE -> "add";
            case UPDATE -> "change";
            case DELETE -> "delete";
        };
    }
}
