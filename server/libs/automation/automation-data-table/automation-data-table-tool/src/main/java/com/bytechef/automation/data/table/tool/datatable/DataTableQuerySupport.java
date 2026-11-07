/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.data.table.tool.datatable;

import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/**
 * @author Ivica Cardic
 */
public final class DataTableQuerySupport {

    public static final int MAX_LIMIT = 50;

    private DataTableQuerySupport() {
    }

    static @Nullable Object getColumnValue(Map<String, Object> values, String columnName) {
        if (values.containsKey(columnName)) {
            return values.get(columnName);
        }

        return values.get(columnName.toLowerCase(Locale.ROOT));
    }

    public static int resolveLimit(@Nullable Integer requestedLimit) {
        if (requestedLimit == null || requestedLimit <= 0) {
            return MAX_LIMIT;
        }

        return Math.min(requestedLimit, MAX_LIMIT);
    }

    public static String resolveBaseName(
        WorkspaceDataTableFacade workspaceDataTableFacade, long dataTableId, long workspaceId, long environmentId)
        throws DataTableNotFoundException {

        List<DataTableInfo> dataTableInfos = workspaceDataTableFacade.listTables(workspaceId, environmentId);

        for (DataTableInfo dataTableInfo : dataTableInfos) {
            Long id = dataTableInfo.id();

            if (id == null || id != dataTableId) {
                continue;
            }

            String baseName = dataTableInfo.name();

            if (StringUtils.isNotBlank(baseName)) {
                return baseName;
            }
        }

        throw new DataTableNotFoundException();
    }

    public static @Nullable DataTableInfo resolveTableInWorkspace(
        WorkspaceDataTableFacade workspaceDataTableFacade, long dataTableId, long workspaceId, long environmentId) {

        List<DataTableInfo> dataTableInfos = workspaceDataTableFacade.listTables(workspaceId, environmentId);

        return dataTableInfos.stream()
            .filter(dataTableInfo -> dataTableInfo.id() != null && dataTableInfo.id() == dataTableId)
            .findFirst()
            .orElse(null);
    }

    public static List<DataTableRow> queryRows(
        WorkspaceDataTableFacade workspaceDataTableFacade, long dataTableId, @Nullable String where, int fetchLimit,
        long environmentId) throws WhereParseException {

        if (StringUtils.isBlank(where)) {
            return workspaceDataTableFacade.listRows(dataTableId, fetchLimit, 0, environmentId);
        }

        DataTableRowConditions conditions = DataTableRowConditions.of(List.of(parseWhere(where)));

        Page<DataTableRow> page = workspaceDataTableFacade.listRows(
            dataTableId, conditions, List.of(), 0, fetchLimit, environmentId);

        return page.getContent();
    }

    private static DataTableRowFilter parseWhere(String where) throws WhereParseException {
        int equalsIndex = where.indexOf('=');

        if (equalsIndex < 0) {
            throw new WhereParseException("Missing '=' operator in: " + where);
        }

        String columnName = where.substring(0, equalsIndex)
            .trim();
        String rawValue = where.substring(equalsIndex + 1)
            .trim();

        if (columnName.isEmpty()) {
            throw new WhereParseException("Column name is empty in: " + where);
        }

        String value = rawValue;

        if ((value.startsWith("'") && value.endsWith("'")) || (value.startsWith("\"") && value.endsWith("\""))) {
            value = value.substring(1, value.length() - 1);
        }

        if (value.isBlank()) {
            return new DataTableRowFilter(columnName, DataTableRowFilter.Operation.EMPTY, null);
        }

        return new DataTableRowFilter(columnName, DataTableRowFilter.Operation.EQUALS, value);
    }

    public static final class DataTableNotFoundException extends Exception {

        DataTableNotFoundException() {
            super("Data table not found");
        }
    }

    public static final class WhereParseException extends Exception {

        WhereParseException(String message) {
            super(message);
        }
    }
}
