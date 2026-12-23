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
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import java.util.ArrayList;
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
final class ByteChefAppPlanRemovals {

    private ByteChefAppPlanRemovals() {
    }

    static List<String> getRemovals(
        ByteChefAppPlanDTO currentPlan, ByteChefAppPlanDTO plan, Function<PlannedTable, String> toTableName,
        Function<PlannedWorkflow, String> toWorkflowName) {

        List<String> removals = new ArrayList<>();

        if (!StringUtils.isEmpty(currentPlan.description()) && StringUtils.isEmpty(plan.description())) {
            removals.add("The app loses its description");
        }

        addTableRemovals(currentPlan.tables(), plan.tables(), toTableName, removals);
        addWorkflowRemovals(currentPlan.workflows(), plan.workflows(), toWorkflowName, removals);

        return removals;
    }

    private static void addLoosenedRestrictions(
        List<PlannedTable> currentTables, PlannedTable table, List<String> removals) {

        String label = "Data table '%s': ".formatted(table.key());

        addOwnerColumnRemoval(label, currentTables, table, removals);

        Set<AppDataTableOperation> currentOperations = new HashSet<>();
        Set<String> currentWritableColumns = new HashSet<>();
        Map<String, AppServerSetValue> currentServerSetValues = new TreeMap<>();

        for (PlannedTable currentTable : currentTables) {
            currentOperations.addAll(currentTable.operations());

            for (String writableColumn : currentTable.writableColumns()) {
                currentWritableColumns.add(AppDataTableBindingRules.toColumnKey(writableColumn));
            }

            currentServerSetValues.putAll(toColumnKeys(currentTable.serverSetValues()));
        }

        Set<AppDataTableOperation> operations = table.operations();

        for (AppDataTableOperation operation : AppDataTableOperation.values()) {
            if (operations.contains(operation) && !currentOperations.contains(operation)) {
                removals.add(label + "the app can now also " + toText(operation));
            }
        }

        if (!operations.contains(AppDataTableOperation.CREATE) &&
            !operations.contains(AppDataTableOperation.UPDATE)) {

            return;
        }

        for (String writableColumn : table.writableColumns()) {
            if (!currentWritableColumns.contains(AppDataTableBindingRules.toColumnKey(writableColumn))) {
                removals.add(label + "the app can now also write '%s'".formatted(writableColumn));
            }
        }

        Map<String, AppServerSetValue> serverSetValues = toColumnKeys(table.serverSetValues());

        for (Map.Entry<String, AppServerSetValue> entry : currentServerSetValues.entrySet()) {
            String column = entry.getKey();
            AppServerSetValue serverSetValue = serverSetValues.get(column);

            if (serverSetValue == null) {
                removals.add(label + "the server no longer sets '%s'".formatted(column));
            } else if (!isSameValue(entry.getValue(), serverSetValue)) {
                removals.add(label + "the server sets another value in '%s'".formatted(column));
            }
        }
    }

    private static void addOwnerColumnRemoval(
        String label, List<PlannedTable> currentTables, PlannedTable table, List<String> removals) {

        String ownerColumn = toColumnKey(table.ownerColumn());
        Set<String> currentOwnerColumns = new LinkedHashSet<>();

        for (PlannedTable currentTable : currentTables) {
            String currentOwnerColumn = toColumnKey(currentTable.ownerColumn());

            if (currentOwnerColumn == null || currentOwnerColumn.equals(ownerColumn)) {
                return;
            }

            currentOwnerColumns.add(currentOwnerColumn);
        }

        String currentOwnerColumn = String.join("', '", currentOwnerColumns);

        if (ownerColumn == null) {
            removals.add(
                label + "people are no longer limited to their own rows (owner column '%s')".formatted(
                    currentOwnerColumn));
        } else {
            removals.add(
                label + "the owner of a row is read from '%s' instead of '%s'".formatted(
                    ownerColumn, currentOwnerColumn));
        }
    }

    private static void addTableRemovals(
        List<PlannedTable> currentTables, List<PlannedTable> tables, Function<PlannedTable, String> toTableName,
        List<String> removals) {

        Map<String, PlannedTable> currentTablesByKey = new HashMap<>();
        Map<String, PlannedTable> tablesByKey = new HashMap<>();

        for (PlannedTable currentTable : currentTables) {
            currentTablesByKey.put(currentTable.key(), currentTable);
        }

        for (PlannedTable table : tables) {
            tablesByKey.put(table.key(), table);
        }

        for (PlannedTable currentTable : currentTables) {
            if (!isSameTable(currentTable, tablesByKey.get(currentTable.key()))) {
                removals.add(
                    "The app no longer uses the data table '%s' as '%s'".formatted(
                        toTableName.apply(currentTable), currentTable.key()));
            }
        }

        for (PlannedTable table : tables) {
            PlannedTable currentTable = currentTablesByKey.get(table.key());

            List<PlannedTable> comparedTables = isSameTable(table, currentTable)
                ? List.of(currentTable)
                : currentTables.stream()
                    .filter(otherTable -> isSameTable(table, otherTable))
                    .toList();

            if (!comparedTables.isEmpty()) {
                addLoosenedRestrictions(comparedTables, table, removals);
            }
        }
    }

    private static void addWorkflowRemovals(
        List<PlannedWorkflow> currentWorkflows, List<PlannedWorkflow> workflows,
        Function<PlannedWorkflow, String> toWorkflowName, List<String> removals) {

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
                    removals.add("The planned workflow '%s' is no longer built".formatted(key));
                }
            } else if (workflow == null || !currentWorkflowUuid.equalsIgnoreCase(workflow.workflowUuid())) {
                removals.add(
                    "The app no longer uses the workflow '%s' as '%s'".formatted(
                        toWorkflowName.apply(currentWorkflow), key));
            }
        }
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

    private static Map<String, AppServerSetValue> toColumnKeys(Map<String, AppServerSetValue> serverSetValues) {
        Map<String, AppServerSetValue> serverSetValuesByColumnKey = new HashMap<>();

        for (Map.Entry<String, AppServerSetValue> entry : serverSetValues.entrySet()) {
            serverSetValuesByColumnKey.put(AppDataTableBindingRules.toColumnKey(entry.getKey()), entry.getValue());
        }

        return serverSetValuesByColumnKey;
    }

    private static TableNeed toTableNeed(AppServerSetValue serverSetValue) {
        return new TableNeed("table", Map.of(), Set.of(), null, List.of(), Map.of("column", serverSetValue));
    }

    private static String toText(AppDataTableOperation operation) {
        return switch (operation) {
            case READ -> "read rows";
            case CREATE -> "add rows";
            case UPDATE -> "change rows";
            case DELETE -> "delete rows";
        };
    }
}
