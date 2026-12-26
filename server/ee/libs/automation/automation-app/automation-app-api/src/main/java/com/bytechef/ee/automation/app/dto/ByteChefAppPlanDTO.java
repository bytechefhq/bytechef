/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.platform.data.table.domain.ColumnType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record ByteChefAppPlanDTO(
    String name, @Nullable String description, @Nullable Long projectId, List<String> screens,
    List<PlannedTable> tables, List<PlannedWorkflow> workflows) {

    public ByteChefAppPlanDTO {
        screens = screens == null ? List.of() : screens;
        tables = tables == null ? List.of() : tables;
        workflows = workflows == null ? List.of() : workflows;
    }

    @SuppressFBWarnings("EI")
    public record PlannedTable(
        String key, @Nullable Long dataTableId, @Nullable String newTableName, List<PlannedColumn> newColumns,
        List<String> columns, Set<AppDataTableOperation> operations, @Nullable String ownerColumn,
        List<String> writableColumns, Map<String, AppServerSetValue> serverSetValues) {

        public PlannedTable {
            newColumns = newColumns == null ? List.of() : newColumns;
            columns = columns == null ? List.of() : columns;
            operations = operations == null ? Set.of() : operations;
            writableColumns = writableColumns == null ? List.of() : writableColumns;
            serverSetValues = serverSetValues == null ? Map.of() : serverSetValues;
        }
    }

    public record PlannedColumn(String name, ColumnType type) {
    }

    public record PlannedWorkflow(
        String key, String purpose, @Nullable String workflowUuid, @Nullable Long projectDeploymentId) {
    }
}
