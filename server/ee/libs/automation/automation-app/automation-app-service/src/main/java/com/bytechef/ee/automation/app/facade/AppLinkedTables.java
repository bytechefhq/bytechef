/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkSpec;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.LongPredicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppLinkedTables {

    private static final Logger log = LoggerFactory.getLogger(AppLinkedTables.class);

    private final ObjectProvider<DataTableService> dataTableServiceProvider;

    @SuppressFBWarnings("EI")
    AppLinkedTables(ObjectProvider<DataTableService> dataTableServiceProvider) {
        this.dataTableServiceProvider = dataTableServiceProvider;
    }

    public Map<String, Long> resolve(
        long workspaceId, long environmentId, DataTableInfo dataTableInfo, TableNeed need,
        @Nullable Confirmed<TableNeed> confirmed, boolean chosen) {

        return resolve(
            workspaceId, environmentId, dataTableInfo, need, confirmed, chosen, linkedDataTableId -> true);
    }

    Map<String, Long> resolve(
        long workspaceId, long environmentId, DataTableInfo dataTableInfo, TableNeed need,
        @Nullable Confirmed<TableNeed> confirmed, boolean chosen, LongPredicate linkedDataTablePredicate) {

        Map<String, LinkNeed> links = need.links();
        Map<String, Long> storedDataTableIds = confirmed == null ? Map.of() : confirmed.linkedDataTableIds();
        Map<String, Long> confirmedDataTableIds = confirmed == null
            ? Map.of() : AppNeedRules.getLinkedDataTableIds(need, confirmed);
        Map<String, Long> linkedDataTableIds = new TreeMap<>();

        for (Map.Entry<String, LinkNeed> entry : links.entrySet()) {
            String linkColumn = entry.getKey();
            LinkNeed link = entry.getValue();

            Long targetDataTableId = getTargetDataTableId(dataTableInfo, linkColumn);

            if (targetDataTableId == null) {
                throw newInvalidException(
                    "Column '%s' of data table '%s' is not a link column".formatted(
                        linkColumn, dataTableInfo.name()));
            }

            DataTableInfo targetDataTableInfo = fetchDataTableInfo(workspaceId, environmentId, targetDataTableId)
                .filter(linkedDataTableInfo -> linkedDataTablePredicate.test(linkedDataTableInfo.id()))
                .orElseThrow(() -> newInvalidException(
                    ("The link column '%s' of data table '%s' links to a table that was not found in the workspace "
                        + "and environment of the app").formatted(linkColumn, dataTableInfo.name())));

            Long storedDataTableId = storedDataTableIds.get(linkColumn);

            if (!chosen && storedDataTableId != null && !storedDataTableId.equals(targetDataTableId)) {
                throw newInvalidException(
                    "The link column '%s' points to another table than the one that was confirmed".formatted(
                        linkColumn));
            }

            if (!targetDataTableId.equals(confirmedDataTableIds.get(linkColumn))) {
                checkName(linkColumn, link, targetDataTableInfo);
            }

            checkColumns(linkColumn, link, targetDataTableInfo);

            linkedDataTableIds.put(linkColumn, targetDataTableId);
        }

        return linkedDataTableIds;
    }

    @Nullable
    String findMovedLinkColumn(
        long workspaceId, long environmentId, TableNeed need, Confirmed<TableNeed> confirmed) {

        List<String> movedLinkColumns = getMovedLinkColumns(workspaceId, environmentId, need, confirmed);

        return movedLinkColumns.isEmpty() ? null : movedLinkColumns.getFirst();
    }

    List<String> getMovedLinkColumns(
        long workspaceId, long environmentId, TableNeed need, Confirmed<TableNeed> confirmed) {

        Map<String, LinkNeed> links = need.links();
        Long dataTableId = confirmed.fillingId();

        if (links.isEmpty() || dataTableId == null) {
            return List.of();
        }

        Optional<DataTableInfo> dataTableInfo;

        try {
            dataTableInfo = fetchDataTableInfo(workspaceId, environmentId, dataTableId);
        } catch (UnsupportedOperationException unsupportedOperationException) {
            log.warn("The links of data table {} could not be compared", dataTableId, unsupportedOperationException);

            return List.of();
        }

        if (dataTableInfo.isEmpty()) {
            return List.of();
        }

        Map<String, Long> storedDataTableIds = confirmed.linkedDataTableIds();
        List<String> movedLinkColumns = new ArrayList<>();

        for (String linkColumn : new TreeSet<>(links.keySet())) {
            Long targetDataTableId = getTargetDataTableId(dataTableInfo.get(), linkColumn);

            if (targetDataTableId == null || !targetDataTableId.equals(storedDataTableIds.get(linkColumn))) {
                movedLinkColumns.add(linkColumn);
            }
        }

        return movedLinkColumns;
    }

    private static void checkColumns(String linkColumn, LinkNeed link, DataTableInfo targetDataTableInfo) {
        Map<String, ColumnType> targetColumnTypes = new HashMap<>();

        for (ColumnSpec columnSpec : targetDataTableInfo.columns()) {
            targetColumnTypes.put(AppDataTableBindingRules.toColumnKey(columnSpec.name()), columnSpec.type());
        }

        Map<String, ColumnType> columns = link.columns();

        for (Map.Entry<String, ColumnType> entry : columns.entrySet()) {
            String columnKey = AppDataTableBindingRules.toColumnKey(entry.getKey());
            ColumnType columnType = entry.getValue();

            if (columnType == null || targetColumnTypes.get(columnKey) != columnType) {
                throw newInvalidException(
                    "The link column '%s' links to data table '%s', which has no column '%s' of type %s".formatted(
                        linkColumn, targetDataTableInfo.name(), entry.getKey(), columnType));
            }
        }

        String labelColumn = link.labelColumn();

        if (labelColumn == null ||
            targetColumnTypes.get(AppDataTableBindingRules.toColumnKey(labelColumn)) != ColumnType.STRING) {

            throw newInvalidException(
                "The link column '%s' links to data table '%s', which has no text column '%s' for the label".formatted(
                    linkColumn, targetDataTableInfo.name(), labelColumn));
        }
    }

    private static void checkName(String linkColumn, LinkNeed link, DataTableInfo targetDataTableInfo) {
        String targetTableName = targetDataTableInfo.name();

        if (!targetTableName.equalsIgnoreCase(link.tableName())) {
            throw newInvalidException(
                "The link column '%s' links to data table '%s', but the app needs a link to '%s'".formatted(
                    linkColumn, targetTableName, link.tableName()));
        }
    }

    private Optional<DataTableInfo> fetchDataTableInfo(long workspaceId, long environmentId, long dataTableId) {
        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (dataTableService == null) {
            return Optional.empty();
        }

        return dataTableService.fetchDataTableInfo(dataTableId, environmentId)
            .filter(dataTableInfo -> Objects.equals(dataTableInfo.workspaceId(), workspaceId));
    }

    static @Nullable Long getTargetDataTableId(DataTableInfo dataTableInfo, String linkColumn) {
        String linkColumnKey = AppDataTableBindingRules.toColumnKey(linkColumn);

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            String columnKey = AppDataTableBindingRules.toColumnKey(columnSpec.name());
            LinkSpec linkSpec = columnSpec.link();

            if (columnKey.equals(linkColumnKey) && columnSpec.type() == ColumnType.LINK && linkSpec != null) {
                return linkSpec.targetDataTableId();
            }
        }

        return null;
    }

    private static ConfigurationException newInvalidException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }
}
