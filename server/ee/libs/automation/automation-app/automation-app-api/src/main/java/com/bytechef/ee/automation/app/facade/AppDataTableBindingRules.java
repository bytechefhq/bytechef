/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.ColumnValues;
import com.bytechef.platform.data.table.domain.DataTableNames;
import com.bytechef.platform.data.table.domain.DateColumnValues;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.domain.ReservedColumns;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppDataTableBindingRules {

    private static final Set<ColumnType> CALLER_ID_COLUMN_TYPES = Set.of(ColumnType.NUMBER, ColumnType.STRING);
    private static final Set<ColumnType> NOW_COLUMN_TYPES = Set.of(ColumnType.DATE, ColumnType.DATE_TIME);

    private static final LinkSpec UNRESOLVED_LINK_SPEC = new LinkSpec(1L, LinkDeleteRule.BLOCK, null);

    private static final Pattern COLUMN_NAME_PATTERN = Pattern.compile("[a-z_][a-z0-9_]*");
    private static final java.sql.Date MIN_DATE = java.sql.Date.valueOf(LocalDate.of(1, 1, 1));
    private static final java.sql.Date MAX_DATE = java.sql.Date.valueOf(LocalDate.of(9999, 12, 31));

    private AppDataTableBindingRules() {
    }

    public static DataTableInfo getBindableDataTableInfo(
        AppInstance appInstance, DataTableService dataTableService, long dataTableId) {

        return dataTableService.fetchDataTableInfo(dataTableId, appInstance.getEnvironmentId())
            .filter(info -> Objects.equals(info.workspaceId(), appInstance.getWorkspaceId()))
            .orElseThrow(() -> newNotFoundException(dataTableId));
    }

    public static void checkColumns(DataTableInfo dataTableInfo, Map<String, ColumnType> columns) {
        Map<String, ColumnType> columnTypes = new HashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            columnTypes.put(toColumnKey(columnSpec.name()), columnSpec.type());
        }

        for (Map.Entry<String, ColumnType> column : columns.entrySet()) {
            if (columnTypes.get(toColumnKey(column.getKey())) != column.getValue()) {
                throw new ConfigurationException(
                    "Data table '%s' has no column '%s' of type %s".formatted(
                        dataTableInfo.name(), column.getKey(), column.getValue()),
                    AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
            }
        }
    }

    public static boolean isWritable(TableNeed tableNeed, String columnName) {
        Set<AppDataTableOperation> operations = tableNeed.operations();
        List<String> writableColumns = tableNeed.writableColumns();

        return (operations.contains(AppDataTableOperation.CREATE) ||
            operations.contains(AppDataTableOperation.UPDATE)) &&
            writableColumns.stream()
                .anyMatch(writableColumn -> toColumnKey(writableColumn).equals(toColumnKey(columnName)));
    }

    public static ConfigurationException newNotFoundException(long dataTableId) {
        return new ConfigurationException(
            "Data table %s was not found in the workspace and environment of the app instance".formatted(dataTableId),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }

    private static ConfigurationException newInvalidException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    public static AppDataTableBindingDTO normalize(DataTableInfo dataTableInfo, AppDataTableBindingDTO binding) {
        Set<AppDataTableOperation> operations = binding.operations();

        if (operations.isEmpty()) {
            throw newInvalidException("A data table binding needs at least one operation");
        }

        Map<String, ColumnSpec> columnSpecs = new HashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            columnSpecs.put(toColumnKey(columnSpec.name()), columnSpec);
        }

        String ownerColumn = normalizeOwnerColumn(columnSpecs, binding.ownerColumn());

        Set<String> writableColumnKeys = new HashSet<>();
        List<String> writableColumns = new ArrayList<>();

        for (String writableColumn : binding.writableColumns()) {
            ColumnSpec writableColumnSpec = getColumnSpec(columnSpecs, writableColumn, "Writable column");

            String columnName = writableColumnSpec.name();

            if (!writableColumnKeys.add(toColumnKey(columnName))) {
                throw newInvalidException("Writable column '%s' is listed more than once".formatted(columnName));
            }

            if (columnName.equals(ownerColumn)) {
                throw newInvalidException("The owner column '%s' cannot be writable".formatted(columnName));
            }

            writableColumns.add(columnName);
        }

        Map<String, AppServerSetValue> serverSetValues = new LinkedHashMap<>();

        Map<String, AppServerSetValue> requestedServerSetValues = binding.serverSetValues();

        for (Map.Entry<String, AppServerSetValue> entry : requestedServerSetValues.entrySet()) {
            ColumnSpec columnSpec = getColumnSpec(columnSpecs, entry.getKey(), "Server-set column");

            String columnName = columnSpec.name();

            if (columnName.equals(ownerColumn)) {
                throw newInvalidException("The owner column '%s' cannot have a server-set value".formatted(columnName));
            }

            if (writableColumnKeys.contains(toColumnKey(columnName))) {
                throw newInvalidException(
                    "Column '%s' cannot be both writable and have a server-set value".formatted(columnName));
            }

            checkServerSetValue(columnSpec, entry.getValue());

            if (serverSetValues.put(columnName, entry.getValue()) != null) {
                throw newInvalidException("Column '%s' has more than one server-set value".formatted(columnName));
            }
        }

        return new AppDataTableBindingDTO(
            binding.key(), binding.dataTableId(), operations, ownerColumn, writableColumns,
            serverSetValues);
    }

    public static Map<String, TableNeed> normalizeNeeds(Map<String, TableNeed> tableNeeds) {
        Map<String, TableNeed> normalizedNeeds = new LinkedHashMap<>();
        Map<String, List<AppDataTableBindingDTO>> bindingsByTableName = new HashMap<>();

        for (Map.Entry<String, TableNeed> entry : tableNeeds.entrySet()) {
            TableNeed tableNeed = entry.getValue();

            String tableName = DataTableNames.normalize(tableNeed.tableName());

            Map<String, LinkNeed> links = normalizeLinks(tableName, tableNeed);

            AppDataTableBindingDTO binding = normalize(
                toDataTableInfo(tableName, tableNeed.columns()),
                new AppDataTableBindingDTO(
                    entry.getKey(), 0, tableNeed.operations(), tableNeed.ownerColumn(), tableNeed.writableColumns(),
                    tableNeed.serverSetValues()));

            List<AppDataTableBindingDTO> bindingsOfTable = bindingsByTableName.computeIfAbsent(
                tableName, key -> new ArrayList<>());

            checkOwnerColumnConflicts(binding, bindingsOfTable);

            bindingsOfTable.add(binding);

            normalizedNeeds.put(
                entry.getKey(),
                new TableNeed(
                    tableName, tableNeed.columns(), binding.operations(), binding.ownerColumn(),
                    binding.writableColumns(), binding.serverSetValues(), links));
        }

        checkLinkedOwnerColumns(normalizedNeeds);

        return normalizedNeeds;
    }

    private static void checkLinkedOwnerColumns(Map<String, TableNeed> tableNeeds) {
        Map<String, String> ownedKeysByTableName = new HashMap<>();

        for (Map.Entry<String, TableNeed> entry : tableNeeds.entrySet()) {
            TableNeed tableNeed = entry.getValue();

            if (tableNeed.ownerColumn() != null) {
                ownedKeysByTableName.put(tableNeed.tableName(), entry.getKey());
            }
        }

        for (TableNeed tableNeed : tableNeeds.values()) {
            Map<String, LinkNeed> links = tableNeed.links();

            for (Map.Entry<String, LinkNeed> entry : links.entrySet()) {
                LinkNeed link = entry.getValue();

                String ownedKey = ownedKeysByTableName.get(link.tableName());

                if (ownedKey != null) {
                    throw newInvalidException(
                        "The link column '%s' of data table '%s' links to a table of which '%s' shows only own rows"
                            .formatted(entry.getKey(), tableNeed.tableName(), ownedKey));
                }
            }
        }
    }

    private static Map<String, LinkNeed> normalizeLinks(String tableName, TableNeed tableNeed) {
        Map<String, ColumnType> columns = tableNeed.columns();
        Map<String, LinkNeed> links = tableNeed.links();

        for (Map.Entry<String, ColumnType> entry : columns.entrySet()) {
            if (entry.getValue() == ColumnType.LINK && links.get(entry.getKey()) == null) {
                throw newInvalidException(
                    "The link column '%s' of data table '%s' needs an entry in links".formatted(
                        entry.getKey(), tableName));
            }
        }

        Map<String, LinkNeed> normalizedLinks = new LinkedHashMap<>();

        for (Map.Entry<String, LinkNeed> entry : links.entrySet()) {
            String columnName = entry.getKey();

            if (columns.get(columnName) != ColumnType.LINK) {
                throw newInvalidException(
                    "Column '%s' has an entry in links, but is not a listed link column of data table '%s'".formatted(
                        columnName, tableName));
            }

            normalizedLinks.put(columnName, normalizeLink(tableName, columnName, entry.getValue()));
        }

        return normalizedLinks;
    }

    private static LinkNeed normalizeLink(String tableName, String columnName, LinkNeed link) {
        String linkedTableName = normalizeLinkedTableName(tableName, columnName, link.tableName());

        if (linkedTableName.equals(tableName)) {
            throw newInvalidException(
                "The link column '%s' links to its own data table '%s'".formatted(columnName, tableName));
        }

        Map<String, ColumnType> linkedColumns = link.columns();

        if (linkedColumns.isEmpty()) {
            throw newInvalidException(
                "The link column '%s' lists no column of data table '%s'".formatted(columnName, linkedTableName));
        }

        for (Map.Entry<String, ColumnType> entry : linkedColumns.entrySet()) {
            String linkedColumnName = entry.getKey();

            checkColumnName(linkedTableName, linkedColumnName);

            if (entry.getValue() == null) {
                throw newInvalidException(
                    "The link column '%s' lists '%s' without a type".formatted(columnName, linkedColumnName));
            }

            if (entry.getValue() == ColumnType.LINK) {
                throw newInvalidException(
                    "The link column '%s' lists '%s', which is a link column itself".formatted(
                        columnName, linkedColumnName));
            }

            if (entry.getValue() == ColumnType.FILE) {
                throw newInvalidException(
                    "The link column '%s' lists '%s', which is a file column that an app cannot use".formatted(
                        columnName, linkedColumnName));
            }
        }

        String labelColumn = link.labelColumn();

        if (labelColumn == null) {
            throw newInvalidException("The link column '%s' needs a label column".formatted(columnName));
        }

        if (linkedColumns.get(labelColumn) != ColumnType.STRING) {
            throw newInvalidException(
                "The label column '%s' of the link column '%s' must be one of its listed text columns".formatted(
                    labelColumn, columnName));
        }

        return new LinkNeed(linkedTableName, linkedColumns, labelColumn);
    }

    private static String normalizeLinkedTableName(
        String tableName, String columnName, @Nullable String linkedTableName) {

        try {
            return DataTableNames.normalize(linkedTableName);
        } catch (DataTableException dataTableException) {
            throw newInvalidException(
                "The link column '%s' of data table '%s' does not name a valid data table: %s".formatted(
                    columnName, tableName, dataTableException.getMessage()));
        }
    }

    private static void checkColumnName(String tableName, String columnName) {
        if (ReservedColumns.isReserved(columnName)) {
            throw newInvalidException("Column '%s' is a built-in column".formatted(columnName));
        }

        Matcher matcher = COLUMN_NAME_PATTERN.matcher(columnName);

        if (!matcher.matches()) {
            throw newInvalidException(
                "Column '%s' of data table '%s' must match %s".formatted(
                    columnName, tableName, COLUMN_NAME_PATTERN.pattern()));
        }
    }

    private static DataTableInfo toDataTableInfo(String tableName, Map<String, ColumnType> columns) {
        List<ColumnSpec> columnSpecs = new ArrayList<>();

        for (Map.Entry<String, ColumnType> entry : columns.entrySet()) {
            String columnName = entry.getKey();

            checkColumnName(tableName, columnName);

            ColumnType columnType = entry.getValue();

            if (columnType == ColumnType.FILE) {
                throw newInvalidException(
                    "Column '%s' of data table '%s' is a file column that an app cannot use".formatted(
                        columnName, tableName));
            }

            columnSpecs.add(
                new ColumnSpec(columnName, columnType, columnType == ColumnType.LINK ? UNRESOLVED_LINK_SPEC : null));
        }

        return new DataTableInfo(0L, tableName, null, null, columnSpecs, Instant.EPOCH);
    }

    private static void checkServerSetValue(ColumnSpec columnSpec, @Nullable AppServerSetValue serverSetValue) {
        if (serverSetValue == null) {
            throw newInvalidException("Column '%s' has no server-set value".formatted(columnSpec.name()));
        }

        AppServerSetValueType type = serverSetValue.type();
        Object value = serverSetValue.value();
        ColumnType columnType = columnSpec.type();

        boolean valid = columnType != ColumnType.LINK && switch (type) {
            case CONSTANT ->
                isScalar(value) && ColumnValues.isCoercible(columnType, value) && fitsColumn(columnType, value);
            case NOW -> value == null && NOW_COLUMN_TYPES.contains(columnType);
            case CALLER_ID -> value == null && CALLER_ID_COLUMN_TYPES.contains(columnType);
        };

        if (!valid) {
            throw newInvalidException(
                "Column '%s' of type %s cannot hold the server-set value %s"
                    .formatted(columnSpec.name(), columnType, type));
        }
    }

    public static void checkOwnerColumnConflicts(
        AppDataTableBindingDTO binding, List<AppDataTableBindingDTO> otherBindingsOfTable) {

        Set<String> ownColumnKeys = new HashSet<>();

        for (String writableColumn : binding.writableColumns()) {
            ownColumnKeys.add(toColumnKey(writableColumn));
        }

        Set<String> ownServerSetColumns = binding.serverSetValues()
            .keySet();

        for (String serverSetColumn : ownServerSetColumns) {
            ownColumnKeys.add(toColumnKey(serverSetColumn));
        }

        String ownerColumn = binding.ownerColumn();

        for (AppDataTableBindingDTO other : otherBindingsOfTable) {
            String otherOwnerColumn = other.ownerColumn();

            if (otherOwnerColumn != null && ownColumnKeys.contains(toColumnKey(otherOwnerColumn))) {
                throw newInvalidException(
                    "Column '%s' is the owner column of the binding '%s' and cannot be written or server-set"
                        .formatted(otherOwnerColumn, other.key()));
            }

            if (ownerColumn != null && writesColumn(other, toColumnKey(ownerColumn))) {
                throw newInvalidException(
                    "The owner column '%s' is written or server-set by the binding '%s'"
                        .formatted(ownerColumn, other.key()));
            }
        }
    }

    private static boolean writesColumn(AppDataTableBindingDTO binding, String columnKey) {
        for (String writableColumn : binding.writableColumns()) {
            if (toColumnKey(writableColumn).equals(columnKey)) {
                return true;
            }
        }

        Set<String> serverSetColumns = binding.serverSetValues()
            .keySet();

        for (String serverSetColumn : serverSetColumns) {
            if (toColumnKey(serverSetColumn).equals(columnKey)) {
                return true;
            }
        }

        return false;
    }

    private static boolean fitsColumn(ColumnType columnType, @Nullable Object value) {
        return switch (columnType) {
            case INTEGER -> fitsInteger(value);
            case DATE, DATE_TIME -> fitsDate(columnType, value);
            default -> true;
        };
    }

    private static boolean fitsInteger(@Nullable Object value) {
        long longValue;

        if (value instanceof Number number) {
            longValue = number.longValue();
        } else {
            String text = String.valueOf(value);

            longValue = Long.parseLong(text.trim());
        }

        return longValue >= Integer.MIN_VALUE && longValue <= Integer.MAX_VALUE;
    }

    private static boolean fitsDate(ColumnType columnType, @Nullable Object value) {
        if (value == null) {
            return false;
        }

        Object dateValue;

        if (DateColumnValues.isEpochLike(value)) {
            dateValue = DateColumnValues.fromEpochMilliseconds(columnType, value);
        } else if (columnType == ColumnType.DATE) {
            dateValue = DateColumnValues.toDate(value);
        } else {
            dateValue = DateColumnValues.toTimestamp(value);
        }

        if (dateValue instanceof LocalDateTime localDateTime) {
            dateValue = java.sql.Date.valueOf(localDateTime.toLocalDate());
        }

        return dateValue instanceof java.sql.Date date && date.compareTo(MIN_DATE) >= 0 &&
            date.compareTo(MAX_DATE) <= 0;
    }

    private static ColumnSpec getColumnSpec(Map<String, ColumnSpec> columnSpecs, String columnName, String role) {
        if (ReservedColumns.isReserved(columnName)) {
            throw newInvalidException("%s '%s' is a built-in column".formatted(role, columnName));
        }

        ColumnSpec columnSpec = columnSpecs.get(toColumnKey(columnName));

        if (columnSpec == null) {
            throw newInvalidException("%s '%s' is not a column of the data table".formatted(role, columnName));
        }

        return columnSpec;
    }

    private static boolean isScalar(@Nullable Object value) {
        return value instanceof String || value instanceof Number || value instanceof Boolean;
    }

    private static @Nullable String normalizeOwnerColumn(
        Map<String, ColumnSpec> columnSpecs, @Nullable String ownerColumn) {

        if (ownerColumn == null) {
            return null;
        }

        ColumnSpec columnSpec = getColumnSpec(columnSpecs, ownerColumn, "Owner column");

        if (!CALLER_ID_COLUMN_TYPES.contains(columnSpec.type())) {
            throw newInvalidException(
                "Owner column '%s' of type %s cannot hold a user id; use a STRING or NUMBER column"
                    .formatted(columnSpec.name(), columnSpec.type()));
        }

        return columnSpec.name();
    }

    public static String toColumnKey(String columnName) {
        return columnName.toLowerCase(Locale.ROOT);
    }
}
