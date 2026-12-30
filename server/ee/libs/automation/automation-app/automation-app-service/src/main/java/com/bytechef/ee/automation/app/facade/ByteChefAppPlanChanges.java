/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.facade.ByteChefAppPlanLinks.ResolvedLink;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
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
        Map<String, Map<String, ResolvedLink>> links, Function<PlannedTable, String> toTableName,
        Function<PlannedWorkflow, String> toWorkflowName, Function<PlannedAgent, String> toAgentName) {

        ByteChefAppPlanDTO currentPlanDTO = currentPlan.plan();
        Set<String> changes = new LinkedHashSet<>();

        if (!StringUtils.isEmpty(currentPlanDTO.description()) && StringUtils.isEmpty(plan.description())) {
            changes.add("The app loses its description");
        }

        addRemovedTables(currentPlanDTO.tables(), plan.tables(), toTableName, changes);

        for (PlannedTable table : plan.tables()) {
            addTableChanges(
                currentPlan, table, tableNeeds.get(table.key()), links.getOrDefault(table.key(), Map.of()), changes);
        }

        addWorkflowChanges(currentPlanDTO.workflows(), plan.workflows(), toWorkflowName, changes);

        if (currentPlanDTO.name() != null) {
            addAgentChanges(currentPlanDTO.agents(), plan.agents(), toAgentName, changes);
        }

        return List.copyOf(changes);
    }

    private static void addAgentChanges(
        List<PlannedAgent> currentAgents, List<PlannedAgent> agents, Function<PlannedAgent, String> toAgentName,
        Set<String> changes) {

        Map<String, PlannedAgent> agentsByKey = new HashMap<>();

        for (PlannedAgent agent : agents) {
            agentsByKey.put(agent.key(), agent);
        }

        for (PlannedAgent currentAgent : currentAgents) {
            String key = currentAgent.key();
            PlannedAgent agent = agentsByKey.get(key);

            String currentWorkflowUuid = currentAgent.workflowUuid();

            if (agent == null || !currentWorkflowUuid.equalsIgnoreCase(agent.workflowUuid())) {
                changes.add(
                    "The app no longer uses the agent '%s' as '%s'".formatted(toAgentName.apply(currentAgent), key));
            } else if (!Objects.equals(currentAgent.projectDeploymentId(), agent.projectDeploymentId())) {
                changes.add(
                    "The app uses the agent '%s' as '%s' through another deployment".formatted(
                        toAgentName.apply(currentAgent), key));
            }
        }

        for (PlannedAgent agent : agents) {
            boolean used = currentAgents.stream()
                .anyMatch(currentAgent -> Objects.equals(currentAgent.key(), agent.key()) &&
                    Strings.CI.equals(currentAgent.workflowUuid(), agent.workflowUuid()));

            if (!used) {
                changes.add(
                    "The app can now also use the agent '%s' as '%s', with everything the agent can do".formatted(
                        toAgentName.apply(agent), agent.key()));
            }
        }
    }

    private static void addColumnDifferences(
        TableNeed currentTableNeed, TableNeed tableNeed, List<String> differences) {

        Map<String, ColumnType> currentColumns = toColumnKeys(currentTableNeed.columns());
        Set<AppDataTableOperation> currentOperations = currentTableNeed.operations();
        boolean currentlyReadable = currentOperations.contains(AppDataTableOperation.READ);
        Set<AppDataTableOperation> operations = tableNeed.operations();
        boolean readable = operations.contains(AppDataTableOperation.READ);
        Map<String, ColumnType> columns = new TreeMap<>(tableNeed.columns());

        for (Map.Entry<String, ColumnType> entry : columns.entrySet()) {
            String column = entry.getKey();
            ColumnType columnType = entry.getValue();
            ColumnType currentColumnType = currentColumns.get(AppDataTableBindingRules.toColumnKey(column));

            if (currentColumnType == null) {
                if (readable && columnType != ColumnType.FILE) {
                    differences.add(
                        "the app can now also read '%s'".formatted(column) +
                            toRowsText(tableNeed.ownerColumn(), " of all people"));
                }
            } else if (currentColumnType != columnType) {
                differences.add(
                    "the column '%s' is now of type %s instead of %s".formatted(
                        column, toText(columnType), toText(currentColumnType)));
            }

            boolean currentlyOpened = currentlyReadable && currentColumnType == ColumnType.FILE;

            if (readable && columnType == ColumnType.FILE && !currentlyOpened) {
                differences.add(
                    "the app can now also open the files in '%s'".formatted(column) +
                        toRowsText(tableNeed.ownerColumn(), " of all people"));
            }
        }
    }

    private static void addLinkDifferences(
        CurrentTable currentTable, TableNeed tableNeed, Map<String, ResolvedLink> links, List<String> differences) {

        TableNeed currentTableNeed = currentTable.need();

        Map<String, LinkNeed> currentLinks = toColumnKeys(currentTableNeed.links());
        Set<AppDataTableOperation> currentOperations = currentTableNeed.operations();
        Set<AppDataTableOperation> operations = tableNeed.operations();
        Map<String, Long> linkedDataTableIds = toColumnKeys(currentTable.linkedDataTableIds());

        for (Map.Entry<String, ResolvedLink> entry : new TreeMap<>(links).entrySet()) {
            String linkColumn = entry.getKey();
            ResolvedLink resolvedLink = entry.getValue();
            String linkColumnKey = AppDataTableBindingRules.toColumnKey(linkColumn);

            LinkNeed link = resolvedLink.need();
            LinkNeed currentLink = currentLinks.get(linkColumnKey);

            boolean writable = AppDataTableBindingRules.isWritable(tableNeed, linkColumn);

            if (!writable && !operations.contains(AppDataTableOperation.READ)) {
                continue;
            }

            boolean currentlyWritable = AppDataTableBindingRules.isWritable(currentTableNeed, linkColumn);
            boolean shown = currentLink != null &&
                (currentlyWritable || currentOperations.contains(AppDataTableOperation.READ));

            boolean opened;

            if (!shown) {
                differences.add(
                    "the app now follows the link '%s' and can show %s of '%s'".formatted(
                        linkColumn, toText(link.columns()), link.tableName()));

                opened = true;
            } else if (isMoved(currentLink, linkedDataTableIds.get(linkColumnKey), resolvedLink)) {
                differences.add(toMovedText(linkColumn, currentLink, link));

                opened = true;
            } else {
                opened = addLinkedColumnDifferences(linkColumn, currentLink, link, differences);
            }

            if (writable && (opened || !currentlyWritable)) {
                Map<String, ColumnType> linkedColumns = link.columns();

                differences.add(
                    "everyone who can use the app can now look through all rows of '%s' (%s)".formatted(
                        link.tableName(), String.join(", ", linkedColumns.keySet())));
            }
        }
    }

    private static boolean addLinkedColumnDifferences(
        String linkColumn, LinkNeed currentLink, LinkNeed link, List<String> differences) {

        Map<String, ColumnType> currentLinkedColumns = toColumnKeys(currentLink.columns());
        Map<String, ColumnType> linkedColumns = link.columns();
        Map<String, ColumnType> addedColumns = new LinkedHashMap<>();

        for (Map.Entry<String, ColumnType> entry : linkedColumns.entrySet()) {
            String column = entry.getKey();
            ColumnType columnType = entry.getValue();
            ColumnType currentColumnType = currentLinkedColumns.get(AppDataTableBindingRules.toColumnKey(column));

            if (currentColumnType == null) {
                addedColumns.put(column, columnType);
            } else if (currentColumnType != columnType) {
                differences.add(
                    "the column '%s' of '%s' is now of type %s instead of %s".formatted(
                        column, link.tableName(), toText(columnType), toText(currentColumnType)));
            }
        }

        if (!addedColumns.isEmpty()) {
            differences.add(
                "the app can now also show %s of '%s'".formatted(toText(addedColumns), link.tableName()));
        }

        String labelColumn = link.labelColumn();

        if (!labelColumn.equalsIgnoreCase(currentLink.labelColumn())) {
            differences.add(
                "the link '%s' now shows '%s' of '%s' as its label instead of '%s'".formatted(
                    linkColumn, labelColumn, link.tableName(), currentLink.labelColumn()));
        }

        return !addedColumns.isEmpty();
    }

    private static void addLostAccessDifferences(
        TableNeed currentTableNeed, TableNeed tableNeed, List<String> differences) {

        Set<AppDataTableOperation> currentOperations = currentTableNeed.operations();
        Set<AppDataTableOperation> operations = tableNeed.operations();

        for (AppDataTableOperation operation : AppDataTableOperation.values()) {
            if (currentOperations.contains(operation) && !operations.contains(operation)) {
                differences.add("the app can no longer %s rows".formatted(toVerb(operation)));
            }
        }

        if (currentOperations.contains(AppDataTableOperation.READ)) {
            Map<String, ColumnType> currentColumns = currentTableNeed.columns();
            Map<String, ColumnType> columns = tableNeed.columns();

            addLostColumnDifferences("read", currentColumns.keySet(), columns.keySet(), differences);
        }

        addLostColumnDifferences(
            "write", currentTableNeed.writableColumns(), tableNeed.writableColumns(), differences);
    }

    private static void addLostColumnDifferences(
        String verb, Collection<String> currentColumns, Collection<String> columns, List<String> differences) {

        Set<String> columnKeys = columns.stream()
            .map(AppDataTableBindingRules::toColumnKey)
            .collect(Collectors.toSet());

        for (String currentColumn : new TreeSet<>(currentColumns)) {
            if (!columnKeys.contains(AppDataTableBindingRules.toColumnKey(currentColumn))) {
                differences.add("the app can no longer %s '%s'".formatted(verb, currentColumn));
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
        ByteChefAppCurrentPlan currentPlan, PlannedTable table, TableNeed tableNeed, Map<String, ResolvedLink> links,
        Set<String> changes) {

        String key = table.key();
        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();
        Map<String, TableNeed> currentTableNeeds = acceptedNeeds.tables();
        PlannedTable currentTable = currentPlan.fetchTable(key)
            .orElse(null);
        List<String> differences = new ArrayList<>();

        if (isSameTable(table, currentTable)) {
            TableNeed currentTableNeed = currentTableNeeds.get(key);

            differences.addAll(getDifferences(
                new CurrentTable(currentTableNeed, currentPlan.getLinkedDataTableIds(key)), tableNeed, links));

            addLostAccessDifferences(currentTableNeed, tableNeed, differences);
        } else {
            if (currentTable != null && tableNeed.ownerColumn() == null) {
                addOwnerColumnDifference(currentTableNeeds.get(key), tableNeed, differences);
            }

            differences.addAll(
                getClosestDifferences(getCurrentTablesOfTheSameTable(currentPlan, table, tableNeed), tableNeed, links));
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

        Map<String, ColumnType> currentColumns = toColumnKeys(currentTableNeed.columns());
        Map<String, ColumnType> columns = toColumnKeys(tableNeed.columns());

        for (String writableColumn : tableNeed.writableColumns()) {
            String writableColumnKey = AppDataTableBindingRules.toColumnKey(writableColumn);

            boolean takesFiles = columns.get(writableColumnKey) == ColumnType.FILE &&
                AppDataTableBindingRules.isWritable(tableNeed, writableColumn);

            if (takesFiles) {
                boolean tookFiles = currentColumns.get(writableColumnKey) == ColumnType.FILE &&
                    AppDataTableBindingRules.isWritable(currentTableNeed, writableColumn);

                if (!tookFiles) {
                    differences.add("people can now also add files to '%s'".formatted(writableColumn) + rowsText);
                }
            } else if (!currentWritableColumns.contains(writableColumnKey)) {
                differences.add("the app can now also write '%s'".formatted(writableColumn) + rowsText);
            }
        }
    }

    private static List<String> getClosestDifferences(
        List<CurrentTable> currentTables, TableNeed tableNeed, Map<String, ResolvedLink> links) {

        return currentTables.stream()
            .map(currentTable -> getDifferences(currentTable, tableNeed, links))
            .min(Comparator.comparingInt(List::size))
            .orElse(List.of());
    }

    private static List<String> getDifferences(
        CurrentTable currentTable, TableNeed tableNeed, Map<String, ResolvedLink> links) {

        TableNeed currentTableNeed = currentTable.need();
        List<String> differences = new ArrayList<>();

        addOwnerColumnDifference(currentTableNeed, tableNeed, differences);
        addOperationDifferences(currentTableNeed, tableNeed, differences);
        addColumnDifferences(currentTableNeed, tableNeed, differences);
        addWritableColumnDifferences(currentTableNeed, tableNeed, differences);
        addServerSetValueDifferences(currentTableNeed, tableNeed, differences);
        addLinkDifferences(currentTable, tableNeed, links, differences);

        return differences;
    }

    private static List<CurrentTable> getCurrentTablesOfTheSameTable(
        ByteChefAppCurrentPlan currentPlan, PlannedTable table, TableNeed tableNeed) {

        ByteChefAppPlanDTO currentPlanDTO = currentPlan.plan();
        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();
        Map<String, TableNeed> currentTableNeeds = acceptedNeeds.tables();
        List<CurrentTable> currentTables = new ArrayList<>();

        for (PlannedTable currentTable : currentPlanDTO.tables()) {
            if (isSameTable(table, currentTable)) {
                String key = currentTable.key();

                currentTables.add(
                    new CurrentTable(currentTableNeeds.get(key), currentPlan.getLinkedDataTableIds(key)));
            }
        }

        if (!currentTables.isEmpty()) {
            return currentTables;
        }

        Map<String, TableNeed> hiddenTableNeeds = currentPlan.hiddenTableNeeds();
        String tableName = tableNeed.tableName();

        return hiddenTableNeeds.values()
            .stream()
            .filter(hiddenTableNeed -> tableName.equalsIgnoreCase(hiddenTableNeed.tableName()))
            .map(hiddenTableNeed -> new CurrentTable(hiddenTableNeed, Map.of()))
            .toList();
    }

    private static boolean isFirstUpdate(TableNeed currentTableNeed, TableNeed tableNeed) {
        Set<AppDataTableOperation> operations = tableNeed.operations();
        List<String> currentWritableColumns = currentTableNeed.writableColumns();
        List<String> writableColumns = tableNeed.writableColumns();

        return operations.contains(AppDataTableOperation.UPDATE) && currentWritableColumns.isEmpty() &&
            !writableColumns.isEmpty();
    }

    private static boolean isMoved(
        LinkNeed currentLink, @Nullable Long linkedDataTableId, ResolvedLink resolvedLink) {

        if (linkedDataTableId != null) {
            return !linkedDataTableId.equals(resolvedLink.dataTableId());
        }

        LinkNeed link = resolvedLink.need();

        String tableName = link.tableName();

        return !tableName.equalsIgnoreCase(currentLink.tableName());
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

    private static String toMovedText(String linkColumn, LinkNeed currentLink, LinkNeed link) {
        String tableName = link.tableName();

        if (tableName.equalsIgnoreCase(currentLink.tableName())) {
            return "the column '%s' now links to another table, which is also named '%s'. The app can show %s of it"
                .formatted(
                    linkColumn, tableName, toText(link.columns()));
        }

        return "the column '%s' now links to the table '%s' instead of '%s'. The app can show %s of '%s'".formatted(
            linkColumn, tableName, currentLink.tableName(), toText(link.columns()), tableName);
    }

    private static String toRowsText(@Nullable String ownerColumn, String allPeopleText) {
        return ownerColumn == null ? allPeopleText : ", each person only in their own rows";
    }

    private static TableNeed toTableNeed(AppServerSetValue serverSetValue) {
        return new TableNeed("table", Map.of(), Set.of(), null, List.of(), Map.of("column", serverSetValue));
    }

    private static String toText(ColumnType columnType) {
        return switch (columnType) {
            case BOOLEAN -> "Boolean";
            case DATE -> "Date";
            case DATE_TIME -> "Date and time";
            case FILE -> "File";
            case INTEGER -> "Integer";
            case LINK -> "Link";
            case NUMBER -> "Number";
            case STRING -> "Text";
        };
    }

    private static String toText(Map<String, ColumnType> columns) {
        return columns.keySet()
            .stream()
            .map("'%s'"::formatted)
            .collect(Collectors.joining(", "));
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

    private record CurrentTable(TableNeed need, Map<String, Long> linkedDataTableIds) {
    }
}
