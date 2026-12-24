/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLinkTarget;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkSpec;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppPlanLinks {

    private final ObjectProvider<DataTableService> dataTableServiceProvider;

    ByteChefAppPlanLinks(ObjectProvider<DataTableService> dataTableServiceProvider) {
        this.dataTableServiceProvider = dataTableServiceProvider;
    }

    static List<String> getCircleProblems(List<PlannedTable> tables) {
        Map<String, PlannedTable> newTables = getNewTables(tables);
        Set<String> visitedKeys = new HashSet<>();
        List<String> problems = new ArrayList<>();

        for (String key : newTables.keySet()) {
            addCircleProblems(newTables, key, new ArrayList<>(), visitedKeys, problems);
        }

        return problems;
    }

    static List<PlannedTable> getCreationOrder(List<PlannedTable> tables) {
        Map<String, PlannedTable> newTables = getNewTables(tables);
        Map<String, PlannedTable> orderedTables = new LinkedHashMap<>();

        for (String key : newTables.keySet()) {
            addInCreationOrder(newTables, key, new HashSet<>(), orderedTables);
        }

        return List.copyOf(orderedTables.values());
    }

    static @Nullable String getTargetProblem(
        PlannedTable table, PlannedColumn column, List<PlannedTable> tables) {

        PlannedLinkTarget linkTarget = column.linkTo();

        if (column.type() != ColumnType.LINK) {
            return linkTarget == null
                ? null
                : "Column '%s' of type %s cannot have linkTo. Give it the type LINK, or leave linkTo out".formatted(
                    column.name(), column.type());
        }

        if (linkTarget == null || (linkTarget.tableKey() == null) == (linkTarget.dataTableId() == null)) {
            return ("Column '%s' of type LINK needs linkTo with either tableKey, the key of a table of the plan, or "
                + "dataTableId, the id of an existing table").formatted(column.name());
        }

        String tableKey = linkTarget.tableKey();

        if (tableKey == null) {
            return null;
        }

        if (tableKey.equals(table.key())) {
            return "Column '%s' links to its own table, which an app cannot show. Leave the column out".formatted(
                column.name());
        }

        if (fetchTable(tables, tableKey).isEmpty()) {
            return ("Column '%s' links to '%s', which is not the key of a table of the plan. Use the key of a planned "
                + "table, or dataTableId for an existing one").formatted(column.name(), tableKey);
        }

        return null;
    }

    static boolean isWritable(TableNeed tableNeed, String linkColumn) {
        Set<AppDataTableOperation> operations = tableNeed.operations();
        List<String> writableColumns = tableNeed.writableColumns();

        return (operations.contains(AppDataTableOperation.CREATE) ||
            operations.contains(AppDataTableOperation.UPDATE)) &&
            findColumn(writableColumns, linkColumn).isPresent();
    }

    void checkTargets(long workspaceId, List<PlannedTable> tables) {
        for (PlannedTable table : tables) {
            Long dataTableId = table == null ? null : table.dataTableId();

            if (dataTableId == null) {
                continue;
            }

            Map<String, PlannedLink> links = table.links();

            if (links.isEmpty()) {
                continue;
            }

            Optional<DataTableInfo> dataTableInfo = fetchDataTableInfo(workspaceId, dataTableId);

            if (dataTableInfo.isPresent()) {
                checkTargets(table, dataTableInfo.get());
            }
        }
    }

    Map<String, ResolvedLink> resolve(
        long workspaceId, ByteChefAppCurrentPlan currentPlan, List<PlannedTable> tables, PlannedTable table,
        DataTableInfo dataTableInfo, List<String> problems) {

        Map<String, PlannedLink> plannedLinks = getPlannedLinks(table, problems);
        Set<String> listedColumnKeys = new HashSet<>();

        for (String column : table.columns()) {
            listedColumnKeys.add(AppDataTableBindingRules.toColumnKey(column));
        }

        Map<String, ResolvedLink> resolvedLinks = new LinkedHashMap<>();
        Set<String> linkColumnKeys = new HashSet<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            String columnKey = AppDataTableBindingRules.toColumnKey(columnSpec.name());

            boolean listed = table.dataTableId() == null || listedColumnKeys.contains(columnKey);

            if (columnSpec.type() != ColumnType.LINK || !listed) {
                continue;
            }

            linkColumnKeys.add(columnKey);

            try {
                LinkTarget linkTarget = getLinkTarget(workspaceId, tables, table, dataTableInfo, columnSpec);

                checkOwnRows(currentPlan, tables, columnSpec.name(), linkTarget);

                PlannedLink plannedLink = plannedLinks.get(columnKey);

                String plannedTargetProblem = getPlannedTargetProblem(
                    table, columnSpec.name(), linkTarget, plannedLink);

                if (plannedTargetProblem != null) {
                    problems.add(plannedTargetProblem);
                }

                LinkNeed linkNeed = toLinkNeed(columnSpec.name(), linkTarget, plannedLink);

                resolvedLinks.put(
                    columnSpec.name(),
                    new ResolvedLink(
                        linkNeed, linkTarget.dataTableId(),
                        table.dataTableId() == null && linkTarget.dataTableId() != null,
                        isAcceptedNameTaken(workspaceId, currentPlan, tables, table, columnSpec.name(), linkTarget)));
            } catch (ConfigurationException configurationException) {
                problems.add(configurationException.getMessage());
            }
        }

        for (String columnKey : plannedLinks.keySet()) {
            if (!linkColumnKeys.contains(columnKey)) {
                problems.add(
                    ("'%s' in links is not a link column that the plan lists. List the link column, or leave the entry "
                        + "out of links").formatted(columnKey));
            }
        }

        return resolvedLinks;
    }

    private static void addCircleProblems(
        Map<String, PlannedTable> newTables, String key, List<String> path, Set<String> visitedKeys,
        List<String> problems) {

        int index = path.indexOf(key);

        if (index >= 0) {
            List<String> circle = path.subList(index, path.size());

            if (circle.size() > 1) {
                problems.add(
                    "Data table '%s': the new tables %s link to each other. Leave one of the links out".formatted(
                        circle.getFirst(), toText(circle)));
            }

            return;
        }

        if (!visitedKeys.add(key)) {
            return;
        }

        path.add(key);

        for (String targetKey : getTargetKeys(newTables, key)) {
            addCircleProblems(newTables, targetKey, path, visitedKeys, problems);
        }

        path.removeLast();
    }

    private static void addInCreationOrder(
        Map<String, PlannedTable> newTables, String key, Set<String> visitedKeys,
        Map<String, PlannedTable> orderedTables) {

        if (orderedTables.containsKey(key) || !visitedKeys.add(key)) {
            return;
        }

        for (String targetKey : getTargetKeys(newTables, key)) {
            addInCreationOrder(newTables, targetKey, visitedKeys, orderedTables);
        }

        orderedTables.put(key, newTables.get(key));
    }

    private static void checkOwnRows(
        ByteChefAppCurrentPlan currentPlan, List<PlannedTable> tables, String linkColumn, LinkTarget linkTarget) {

        String ownedKey = findOwnedKey(currentPlan, tables, linkTarget);

        if (ownedKey != null) {
            throw newLinkException(
                ("the column '%s' links to the table '%s', of which '%s' shows each person only their own rows. The "
                    + "link would show the rows of all people, so leave the column out").formatted(
                        linkColumn, linkTarget.tableName(), ownedKey));
        }
    }

    private static void checkTargets(PlannedTable table, DataTableInfo dataTableInfo) {
        Map<String, PlannedLink> plannedLinks = getPlannedLinks(table, new ArrayList<>());

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            LinkSpec linkSpec = columnSpec.link();
            PlannedLink plannedLink = plannedLinks.get(AppDataTableBindingRules.toColumnKey(columnSpec.name()));

            Long plannedDataTableId = plannedLink == null ? null : plannedLink.dataTableId();

            if (linkSpec != null && plannedDataTableId != null &&
                plannedDataTableId != linkSpec.targetDataTableId()) {

                throw new ConfigurationException(
                    ("The column '%s' of the data table '%s' links to another table than the plan says. Call "
                        + "reviewByteChefAppPlan again and solve its problems").formatted(
                            columnSpec.name(), table.key()),
                    AppErrorType.APP_PLAN_CHANGED);
            }
        }
    }

    private Optional<DataTableInfo> fetchDataTableInfo(long workspaceId, long dataTableId) {
        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (dataTableService == null) {
            return Optional.empty();
        }

        return dataTableService.fetchDataTableInfo(dataTableId, Environment.DEVELOPMENT.ordinal())
            .filter(dataTableInfo -> Objects.equals(dataTableInfo.workspaceId(), workspaceId));
    }

    private static Optional<PlannedTable> fetchTable(List<PlannedTable> tables, @Nullable String key) {
        return tables.stream()
            .filter(table -> table != null && key != null && key.equals(table.key()))
            .findFirst();
    }

    private static @Nullable String findOwnedKey(
        ByteChefAppCurrentPlan currentPlan, List<PlannedTable> tables, LinkTarget linkTarget) {

        for (PlannedTable table : tables) {
            if (table == null || table.ownerColumn() == null) {
                continue;
            }

            Long targetDataTableId = linkTarget.dataTableId();

            boolean sameTable = targetDataTableId == null
                ? Objects.equals(table.key(), linkTarget.tableKey())
                : targetDataTableId.equals(table.dataTableId());

            if (sameTable) {
                return table.key();
            }
        }

        Map<String, TableNeed> hiddenTableNeeds = currentPlan.hiddenTableNeeds();

        for (Map.Entry<String, TableNeed> entry : hiddenTableNeeds.entrySet()) {
            TableNeed tableNeed = entry.getValue();

            String tableName = linkTarget.tableName();

            if (tableNeed.ownerColumn() != null && tableName.equalsIgnoreCase(tableNeed.tableName())) {
                return entry.getKey();
            }
        }

        return null;
    }

    private static @Nullable PlannedColumn findNewColumn(PlannedTable table, String columnName) {
        for (PlannedColumn column : table.newColumns()) {
            if (columnName.equals(column.name())) {
                return column;
            }
        }

        return null;
    }

    private static String getLabelColumn(
        String linkColumn, LinkTarget linkTarget, Collection<String> linkedColumns, List<String> textColumns,
        @Nullable String plannedLabelColumn) {

        List<String> listedTextColumns = linkedColumns.stream()
            .filter(textColumns::contains)
            .toList();

        if (plannedLabelColumn != null) {
            return findColumn(listedTextColumns, plannedLabelColumn).orElseThrow(
                () -> newLinkException(
                    ("labelColumn of the link '%s' must be a text column that is listed in its columns, and '%s' is "
                        + "not. Text columns of '%s' are %s").formatted(
                            linkColumn, plannedLabelColumn, linkTarget.tableName(), String.join(", ", textColumns))));
        }

        if (listedTextColumns.isEmpty()) {
            throw newLinkException(
                "the link '%s' needs a text column as its label. Add one of %s to its columns".formatted(
                    linkColumn, String.join(", ", textColumns)));
        }

        String displayColumn = linkTarget.displayColumn();

        return displayColumn == null
            ? listedTextColumns.getFirst()
            : findColumn(listedTextColumns, displayColumn).orElse(listedTextColumns.getFirst());
    }

    private static Optional<String> findColumn(Collection<String> columns, String columnName) {
        return columns.stream()
            .filter(column -> column.equalsIgnoreCase(columnName))
            .findFirst();
    }

    private LinkTarget getLinkTarget(
        long workspaceId, List<PlannedTable> tables, PlannedTable table, DataTableInfo dataTableInfo,
        ColumnSpec columnSpec) {

        String linkColumn = columnSpec.name();
        Long targetDataTableId = null;
        String displayColumn = null;

        if (table.dataTableId() == null) {
            PlannedColumn column = Objects.requireNonNull(findNewColumn(table, linkColumn), "column");

            PlannedLinkTarget plannedLinkTarget = Objects.requireNonNull(column.linkTo(), "linkTo");

            targetDataTableId = plannedLinkTarget.dataTableId();

            if (targetDataTableId == null) {
                PlannedTable targetTable = fetchTable(tables, plannedLinkTarget.tableKey()).orElseThrow();

                if (targetTable.dataTableId() == null) {
                    return toLinkTarget(targetTable);
                }

                targetDataTableId = targetTable.dataTableId();
            }
        } else {
            LinkSpec linkSpec = columnSpec.link();

            if (linkSpec != null) {
                targetDataTableId = linkSpec.targetDataTableId();
                displayColumn = linkSpec.displayColumnName();
            }
        }

        if (targetDataTableId != null && targetDataTableId.equals(dataTableInfo.id())) {
            throw newLinkException(
                "the column '%s' links to its own table, which an app cannot show. Leave the column out".formatted(
                    linkColumn));
        }

        Optional<DataTableInfo> targetDataTableInfo = targetDataTableId == null
            ? Optional.empty() : fetchDataTableInfo(workspaceId, targetDataTableId);

        if (targetDataTableInfo.isEmpty()) {
            throw newLinkException(
                "the column '%s' links to a table that was not found in the workspace. Leave the column out".formatted(
                    linkColumn));
        }

        return toLinkTarget(targetDataTableInfo.get(), displayColumn);
    }

    private static Map<String, PlannedTable> getNewTables(List<PlannedTable> tables) {
        Map<String, PlannedTable> newTables = new LinkedHashMap<>();

        for (PlannedTable table : tables) {
            if (table != null && table.key() != null && table.dataTableId() == null) {
                newTables.putIfAbsent(table.key(), table);
            }
        }

        return newTables;
    }

    private static Map<String, PlannedLink> getPlannedLinks(PlannedTable table, List<String> problems) {
        Map<String, PlannedLink> links = table.links();
        Map<String, PlannedLink> plannedLinks = new LinkedHashMap<>();

        for (Map.Entry<String, PlannedLink> entry : links.entrySet()) {
            String columnKey = AppDataTableBindingRules.toColumnKey(entry.getKey());

            if (plannedLinks.containsKey(columnKey)) {
                problems.add("links has more than one entry for the column '%s'".formatted(columnKey));
            }

            plannedLinks.put(columnKey, entry.getValue());
        }

        return plannedLinks;
    }

    private static @Nullable String getPlannedTargetProblem(
        PlannedTable table, String linkColumn, LinkTarget linkTarget, @Nullable PlannedLink plannedLink) {

        Long plannedDataTableId = plannedLink == null ? null : plannedLink.dataTableId();
        Long dataTableId = linkTarget.dataTableId();

        if (table.dataTableId() == null) {
            return plannedDataTableId == null || plannedDataTableId.equals(dataTableId)
                ? null
                : "linkTo already names the table of the column '%s'. Leave dataTableId out of its link".formatted(
                    linkColumn);
        }

        if (plannedDataTableId == null) {
            return "the link '%s' needs the id of the table it links to. Give it dataTableId %s, the id of '%s'"
                .formatted(linkColumn, dataTableId, linkTarget.tableName());
        }

        if (plannedDataTableId.equals(dataTableId)) {
            return null;
        }

        return ("the column '%s' links to another table than the plan says. It links to '%s' now, so give the link "
            + "dataTableId %s and columns of that table").formatted(linkColumn, linkTarget.tableName(), dataTableId);
    }

    private static List<String> getTargetKeys(Map<String, PlannedTable> newTables, String key) {
        PlannedTable table = newTables.get(key);
        List<String> targetKeys = new ArrayList<>();

        for (PlannedColumn column : table.newColumns()) {
            PlannedLinkTarget linkTarget = column == null ? null : column.linkTo();

            if (linkTarget != null && linkTarget.tableKey() != null && newTables.containsKey(linkTarget.tableKey())) {
                targetKeys.add(linkTarget.tableKey());
            }
        }

        return targetKeys;
    }

    private boolean isAcceptedNameTaken(
        long workspaceId, ByteChefAppCurrentPlan currentPlan, List<PlannedTable> tables, PlannedTable table,
        String linkColumn, LinkTarget linkTarget) {

        String acceptedTableName = currentPlan.getAcceptedLinkedTableName(table.key(), linkColumn);

        if (acceptedTableName == null || acceptedTableName.equalsIgnoreCase(linkTarget.tableName())) {
            return false;
        }

        for (PlannedTable otherTable : tables) {
            if (otherTable == null) {
                continue;
            }

            Long otherDataTableId = otherTable.dataTableId();

            Optional<String> otherTableName = otherDataTableId == null
                ? Optional.ofNullable(otherTable.newTableName())
                : fetchDataTableInfo(workspaceId, otherDataTableId).map(DataTableInfo::name);

            if (otherTableName.filter(acceptedTableName::equalsIgnoreCase)
                .isPresent()) {

                return true;
            }
        }

        return false;
    }

    private static ConfigurationException newLinkException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_PLAN_INVALID);
    }

    private static LinkNeed toLinkNeed(
        String linkColumn, LinkTarget linkTarget, @Nullable PlannedLink plannedLink) {

        Map<String, ColumnType> targetColumns = linkTarget.columns();
        String tableName = linkTarget.tableName();

        List<String> showableColumns = targetColumns.keySet()
            .stream()
            .filter(column -> targetColumns.get(column) != ColumnType.LINK)
            .toList();
        List<String> textColumns = showableColumns.stream()
            .filter(column -> targetColumns.get(column) == ColumnType.STRING)
            .toList();

        if (textColumns.isEmpty()) {
            throw newLinkException(
                ("the column '%s' links to the table '%s', which has no text column for the label. Leave the column "
                    + "out, or give that table a text column").formatted(linkColumn, tableName));
        }

        List<String> plannedColumns = plannedLink == null ? List.of() : plannedLink.columns();

        if (plannedColumns.isEmpty()) {
            throw newLinkException(
                ("the column '%s' links to the table '%s'. List in links which of its columns the app may show. It has "
                    + "the columns %s").formatted(linkColumn, tableName, String.join(", ", showableColumns)));
        }

        Map<String, ColumnType> linkedColumns = new LinkedHashMap<>();

        for (String plannedColumn : plannedColumns) {
            if (plannedColumn == null) {
                throw newLinkException("a column in the link '%s' has no name".formatted(linkColumn));
            }

            String targetColumn = findColumn(targetColumns.keySet(), plannedColumn).orElseThrow(
                () -> newLinkException(
                    "the column '%s' links to the table '%s', which has no column '%s'. It has the columns %s"
                        .formatted(
                            linkColumn, tableName, plannedColumn, String.join(", ", showableColumns))));

            ColumnType columnType = targetColumns.get(targetColumn);

            if (columnType == ColumnType.LINK) {
                throw newLinkException(
                    ("the column '%s' links to the table '%s', whose column '%s' is a link too. An app cannot show it, "
                        + "so leave it out of links").formatted(linkColumn, tableName, targetColumn));
            }

            linkedColumns.put(targetColumn, columnType);
        }

        return new LinkNeed(
            tableName, linkedColumns,
            getLabelColumn(
                linkColumn, linkTarget, linkedColumns.keySet(), textColumns, plannedLink.labelColumn()));
    }

    private static LinkTarget toLinkTarget(DataTableInfo dataTableInfo, @Nullable String displayColumn) {
        Map<String, ColumnType> columns = new LinkedHashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            columns.put(columnSpec.name(), columnSpec.type());
        }

        return new LinkTarget(dataTableInfo.id(), null, dataTableInfo.name(), columns, displayColumn);
    }

    private static LinkTarget toLinkTarget(PlannedTable table) {
        Map<String, ColumnType> columns = new LinkedHashMap<>();

        for (PlannedColumn column : table.newColumns()) {
            if (column != null && column.name() != null && column.type() != null) {
                columns.put(column.name(), column.type());
            }
        }

        String newTableName = table.newTableName();

        return new LinkTarget(
            null, table.key(), newTableName == null ? table.key() : newTableName, columns, null);
    }

    private static String toText(List<String> keys) {
        List<String> quotedKeys = keys.stream()
            .map("'%s'"::formatted)
            .toList();

        return String.join(", ", quotedKeys.subList(0, quotedKeys.size() - 1)) + " and " + quotedKeys.getLast();
    }

    @SuppressFBWarnings("EI")
    record ResolvedLink(
        LinkNeed need, @Nullable Long dataTableId, boolean blocksDeletes, boolean acceptedNameTaken) {
    }

    private record LinkTarget(
        @Nullable Long dataTableId, @Nullable String tableKey, String tableName, Map<String, ColumnType> columns,
        @Nullable String displayColumn) {
    }
}
