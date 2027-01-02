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
    Map<String, ApiCollectionNeed> apiCollections,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, AgentNeed> agents) {

    public AppNeeds {
        agents = agents == null ? Map.of() : agents;
    }

    public AppNeeds(
        Map<String, WorkflowNeed> workflows, Map<String, TableNeed> tables, Map<String, ConnectionNeed> connections,
        Map<String, ApiCollectionNeed> apiCollections) {

        this(workflows, tables, connections, apiCollections, Map.of());
    }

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
            links = links == null ? Map.of() : links;
        }

        public TableNeed(
            String tableName, Map<String, ColumnType> columns, Set<AppDataTableOperation> operations,
            @Nullable String ownerColumn, List<String> writableColumns,
            Map<String, AppServerSetValue> serverSetValues) {

            this(tableName, columns, operations, ownerColumn, writableColumns, serverSetValues, Map.of());
        }

        public List<String> callerIdColumns() {
            return serverSetValues.entrySet()
                .stream()
                .filter(TableNeed::isCallerId)
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
        }

        public boolean dependsOnPerson() {
            return ownerColumn != null || serverSetValues.entrySet()
                .stream()
                .anyMatch(TableNeed::isCallerId);
        }

        private static boolean isCallerId(Map.Entry<String, AppServerSetValue> entry) {
            AppServerSetValue serverSetValue = entry.getValue();

            return serverSetValue.type() == AppServerSetValueType.CALLER_ID;
        }
    }

    @SuppressFBWarnings("EI")
    public record LinkNeed(String tableName, Map<String, ColumnType> columns, String labelColumn) {

        public LinkNeed {
            columns = columns == null ? Map.of() : columns;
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

    public record AgentNeed(UUID projectUuid, String workflowUuid, @Nullable String label) {
    }
}
