/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.ColumnValues;
import com.bytechef.platform.data.table.domain.DateColumnValues;
import com.bytechef.platform.data.table.domain.ReservedColumns;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppDataTableBindingRules {

    private static final Set<ColumnType> CALLER_ID_COLUMN_TYPES = Set.of(ColumnType.NUMBER, ColumnType.STRING);
    private static final Set<ColumnType> NOW_COLUMN_TYPES = Set.of(ColumnType.DATE, ColumnType.DATE_TIME);

    private static final int NUMBER_PRECISION = 38;
    private static final int NUMBER_SCALE = 9;
    private static final java.sql.Date MIN_DATE = java.sql.Date.valueOf(LocalDate.of(1, 1, 1));
    private static final java.sql.Date MAX_DATE = java.sql.Date.valueOf(LocalDate.of(9999, 12, 31));

    private AppDataTableBindingRules() {
    }

    static DataTableInfo getBindableDataTableInfo(
        AppInstance appInstance, DataTableService dataTableService, long dataTableId) {

        DataTableInfo dataTableInfo = dataTableService.fetchDataTableInfo(dataTableId, appInstance.getEnvironmentId())
            .filter(info -> Objects.equals(info.workspaceId(), appInstance.getWorkspaceId()))
            .orElseThrow(() -> newNotFoundException(dataTableId));

        checkNoLinkColumns(dataTableInfo);

        List<DataTableLinkColumn> linksToDataTable =
            dataTableService.getLinksTo(dataTableId, appInstance.getEnvironmentId());

        if (!linksToDataTable.isEmpty()) {
            throw newInvalidException(
                "Data table '%s' is the target of a link column and cannot be bound".formatted(dataTableInfo.name()));
        }

        return dataTableInfo;
    }

    private static void checkNoLinkColumns(DataTableInfo dataTableInfo) {
        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            if (columnSpec.type() == ColumnType.LINK) {
                throw newInvalidException(
                    "Data table '%s' has the link column '%s' and cannot be bound"
                        .formatted(dataTableInfo.name(), columnSpec.name()));
            }
        }
    }

    static ConfigurationException newNotFoundException(long dataTableId) {
        return new ConfigurationException(
            "Data table %s was not found in the workspace and environment of the app instance".formatted(dataTableId),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }

    private static ConfigurationException newInvalidException(String message) {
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

    private static void checkServerSetValue(ColumnSpec columnSpec, @Nullable AppServerSetValue serverSetValue) {
        if (serverSetValue == null) {
            throw newInvalidException("Column '%s' has no server-set value".formatted(columnSpec.name()));
        }

        AppServerSetValueType type = serverSetValue.type();
        Object value = serverSetValue.value();
        ColumnType columnType = columnSpec.type();

        boolean valid = switch (type) {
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

    static void checkOwnerColumnConflicts(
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
            case NUMBER -> fitsNumber(value);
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

    private static boolean fitsNumber(@Nullable Object value) {
        BigDecimal decimal;

        try {
            String text = String.valueOf(value);

            if (value instanceof Number number) {
                text = number.toString();
            }

            decimal = new BigDecimal(text.trim());
        } catch (NumberFormatException numberFormatException) {
            return false;
        }

        BigDecimal rounded = decimal.setScale(NUMBER_SCALE, RoundingMode.HALF_UP);

        return rounded.precision() <= NUMBER_PRECISION;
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

    static String toColumnKey(String columnName) {
        return columnName.toLowerCase(Locale.ROOT);
    }
}
