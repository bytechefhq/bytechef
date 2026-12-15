/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.ColumnValues;
import com.bytechef.platform.data.table.domain.ReservedColumns;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppDataTableBindingRules {

    private static final Set<ColumnType> CALLER_ID_COLUMN_TYPES = Set.of(ColumnType.NUMBER, ColumnType.STRING);
    private static final Set<ColumnType> NOW_COLUMN_TYPES = Set.of(ColumnType.DATE, ColumnType.DATE_TIME);

    private AppDataTableBindingRules() {
    }

    static void checkNoLinkColumns(DataTableInfo dataTableInfo) {
        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            if (columnSpec.type() == ColumnType.LINK) {
                throw newInvalidException(
                    "Data table '%s' has the link column '%s' and cannot be bound"
                        .formatted(dataTableInfo.name(), columnSpec.name()));
            }
        }
    }

    static ConfigurationException newInvalidException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    static AppDataTableBindingDTO normalize(DataTableInfo dataTableInfo, AppDataTableBindingDTO binding) {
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
            String columnName = getColumnSpec(columnSpecs, writableColumn, "Writable column").name();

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

    private static void checkServerSetValue(ColumnSpec columnSpec, @Nullable AppServerSetValue serverSetValue) {
        if (serverSetValue == null) {
            throw newInvalidException("Column '%s' has no server-set value".formatted(columnSpec.name()));
        }

        AppServerSetValueType type = serverSetValue.type();
        Object value = serverSetValue.value();
        ColumnType columnType = columnSpec.type();

        boolean valid = switch (type) {
            case CONSTANT -> isScalar(value) && ColumnValues.isCoercible(columnType, value);
            case NOW -> value == null && NOW_COLUMN_TYPES.contains(columnType);
            case CALLER_ID -> value == null && CALLER_ID_COLUMN_TYPES.contains(columnType);
        };

        if (!valid) {
            throw newInvalidException(
                "Column '%s' of type %s cannot hold the server-set value %s"
                    .formatted(columnSpec.name(), columnType, type));
        }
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

    private static String toColumnKey(String columnName) {
        return columnName.toLowerCase(Locale.ROOT);
    }
}
