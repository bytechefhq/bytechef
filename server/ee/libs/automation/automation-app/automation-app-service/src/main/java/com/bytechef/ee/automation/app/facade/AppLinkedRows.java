/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppLinkedRows {

    private static final int MAX_ID_BIT_LENGTH = 63;
    private static final Pattern ID_PATTERN = Pattern.compile("[1-9][0-9]{0,18}");

    private final Map<String, LinkedTable> linkedTables = new HashMap<>();

    AppLinkedRows(Map<String, LinkNeed> links, Map<String, DataTableInfo> linkedDataTableInfos) {
        for (Map.Entry<String, LinkNeed> entry : links.entrySet()) {
            String linkColumn = entry.getKey();

            linkedTables.put(
                AppDataTableBindingRules.toColumnKey(linkColumn),
                new LinkedTable(entry.getValue(), getColumnTypes(linkedDataTableInfos.get(linkColumn))));
        }
    }

    static List<String> getLinkColumns(TableNeed need) {
        Map<String, LinkNeed> links = need.links();
        Map<String, ColumnType> columns = need.columns();

        Set<String> linkColumns = new TreeSet<>(links.keySet());

        for (Map.Entry<String, ColumnType> entry : columns.entrySet()) {
            if (entry.getValue() == ColumnType.LINK) {
                linkColumns.add(entry.getKey());
            }
        }

        return List.copyOf(linkColumns);
    }

    static boolean hasConfirmedTargets(DataTableInfo dataTableInfo, TableReach tableReach) {
        TableNeed need = tableReach.need();

        Map<String, LinkNeed> links = need.links();
        Map<String, Long> linkedDataTableIds = tableReach.linkedDataTableIds();

        for (String linkColumn : getLinkColumns(need)) {
            Long linkedDataTableId = linkedDataTableIds.get(linkColumn);

            if (links.get(linkColumn) == null || linkedDataTableId == null ||
                !linkedDataTableId.equals(AppLinkedTables.getTargetDataTableId(dataTableInfo, linkColumn))) {

                return false;
            }
        }

        return true;
    }

    static @Nullable Long toLinkedRowId(@Nullable Object value) {
        BigInteger linkedRowId = switch (value) {
            case Integer number -> BigInteger.valueOf(number);
            case Long number -> BigInteger.valueOf(number);
            case BigInteger number -> number;
            case String text -> {
                Matcher matcher = ID_PATTERN.matcher(text);

                yield matcher.matches() ? new BigInteger(text) : null;
            }
            case null, default -> null;
        };

        if (linkedRowId == null || linkedRowId.signum() <= 0 || linkedRowId.bitLength() > MAX_ID_BIT_LENGTH) {
            return null;
        }

        return linkedRowId.longValue();
    }

    @Nullable
    String fetchLabelColumn(String linkColumn) {
        LinkedTable linkedTable = linkedTables.get(AppDataTableBindingRules.toColumnKey(linkColumn));

        return linkedTable == null ? null : linkedTable.fetchLabelColumn();
    }

    boolean isLinkColumn(String columnName) {
        return linkedTables.containsKey(AppDataTableBindingRules.toColumnKey(columnName));
    }

    @Nullable
    Map<String, @Nullable Object> toLinkedRow(String linkColumn, @Nullable Object value) {
        if (value == null) {
            return null;
        }

        LinkedTable linkedTable = linkedTables.get(AppDataTableBindingRules.toColumnKey(linkColumn));

        if (linkedTable == null || !(value instanceof DataTableRow dataTableRow)) {
            throw new IllegalStateException("The link column '%s' holds no linked row".formatted(linkColumn));
        }

        Map<String, @Nullable Object> storedValues = new HashMap<>();
        Map<String, Object> rowValues = dataTableRow.values();

        for (Map.Entry<String, Object> entry : rowValues.entrySet()) {
            storedValues.put(AppDataTableBindingRules.toColumnKey(entry.getKey()), entry.getValue());
        }

        LinkNeed link = linkedTable.link();

        Map<String, ColumnType> columns = link.columns();
        Map<String, @Nullable Object> values = new LinkedHashMap<>();

        for (Map.Entry<String, ColumnType> entry : columns.entrySet()) {
            String columnKey = AppDataTableBindingRules.toColumnKey(entry.getKey());

            if (linkedTable.hasColumn(columnKey, entry.getValue()) && storedValues.containsKey(columnKey)) {
                values.put(entry.getKey(), storedValues.get(columnKey));
            }
        }

        Map<String, @Nullable Object> linkedRow = new LinkedHashMap<>();

        linkedRow.put("id", dataTableRow.id());
        linkedRow.put("label", getLabel(dataTableRow.id(), linkedTable, storedValues));
        linkedRow.put("values", values);

        return linkedRow;
    }

    private static Map<String, ColumnType> getColumnTypes(@Nullable DataTableInfo dataTableInfo) {
        Map<String, ColumnType> columnTypes = new HashMap<>();

        if (dataTableInfo != null) {
            for (ColumnSpec columnSpec : dataTableInfo.columns()) {
                columnTypes.put(AppDataTableBindingRules.toColumnKey(columnSpec.name()), columnSpec.type());
            }
        }

        return columnTypes;
    }

    private static String getLabel(
        long linkedRowId, LinkedTable linkedTable, Map<String, @Nullable Object> storedValues) {

        String labelColumn = linkedTable.fetchLabelColumn();

        if (labelColumn != null &&
            storedValues.get(AppDataTableBindingRules.toColumnKey(labelColumn)) instanceof String label &&
            !label.isEmpty()) {

            return label;
        }

        return String.valueOf(linkedRowId);
    }

    private record LinkedTable(LinkNeed link, Map<String, ColumnType> columnTypes) {

        @Nullable
        String fetchLabelColumn() {
            String labelColumn = link.labelColumn();

            if (labelColumn == null ||
                !hasColumn(AppDataTableBindingRules.toColumnKey(labelColumn), ColumnType.STRING)) {

                return null;
            }

            return labelColumn;
        }

        boolean hasColumn(String columnKey, ColumnType columnType) {
            return columnTypes.get(columnKey) == columnType;
        }
    }
}
