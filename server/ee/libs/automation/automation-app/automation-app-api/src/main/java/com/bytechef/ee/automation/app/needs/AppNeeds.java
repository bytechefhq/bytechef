/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import com.bytechef.platform.data.table.domain.ColumnType;
import com.fasterxml.jackson.annotation.JsonInclude;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AppNeeds(
    Map<String, WorkflowNeed> workflows, Map<String, TableNeed> tables, Map<String, ConnectionNeed> connections,
    Map<String, ApiCollectionNeed> apiCollections) {

    public static AppNeeds empty() {
        return new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of());
    }

    @SuppressFBWarnings("EI")
    public record WorkflowNeed(
        UUID projectUuid, String workflowUuid, @Nullable Map<String, ?> inputSchema,
        @Nullable Map<String, ?> outputSchema) {
    }

    @SuppressFBWarnings("EI")
    public record TableNeed(
        String tableName, Map<String, ColumnType> columns, Set<AppDataTableOperation> operations,
        @Nullable String ownerColumn, List<String> writableColumns, Map<String, AppServerSetValue> serverSetValues,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, LinkNeed> links) {

        public TableNeed {
            links = withoutNullValues(links);
        }

        public TableNeed(
            String tableName, Map<String, ColumnType> columns, Set<AppDataTableOperation> operations,
            @Nullable String ownerColumn, List<String> writableColumns,
            Map<String, AppServerSetValue> serverSetValues) {

            this(tableName, columns, operations, ownerColumn, writableColumns, serverSetValues, Map.of());
        }
    }

    @SuppressFBWarnings("EI")
    public record LinkNeed(String tableName, Map<String, ColumnType> columns, String labelColumn) {

        public LinkNeed {
            columns = withoutNullValues(columns);
        }
    }

    @SuppressFBWarnings("EI")
    public record ConnectionNeed(
        String componentName, int connectionVersion, List<String> actionNames, List<String> toolNames,
        boolean proxyEnabled, List<String> proxyAllowedMethods) {
    }

    @SuppressFBWarnings("EI")
    public record ApiCollectionNeed(String name, List<String> endpoints) {
    }

    private static <T> Map<String, T> withoutNullValues(@Nullable Map<String, T> values) {
        if (values == null) {
            return Map.of();
        }

        Map<String, T> presentValues = new LinkedHashMap<>();

        for (Map.Entry<String, T> entry : values.entrySet()) {
            if (entry.getValue() != null) {
                presentValues.put(entry.getKey(), entry.getValue());
            }
        }

        return Collections.unmodifiableMap(presentValues);
    }
}
