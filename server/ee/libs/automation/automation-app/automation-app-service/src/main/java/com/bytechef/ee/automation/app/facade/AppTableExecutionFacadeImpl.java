/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.dto.AppTableDTO;
import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableRows;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceUsageService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.table.AppFilePurpose;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.ReservedColumns;
import com.bytechef.platform.data.table.exception.DataTableStorageLimitExceededException;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import com.bytechef.platform.data.table.execution.exception.DataTableUnknownTimeZoneException;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class AppTableExecutionFacadeImpl implements AppTableExecutionFacade {

    private static final Logger log = LoggerFactory.getLogger(AppTableExecutionFacadeImpl.class);

    private static final String CALL_REFUSED_MESSAGE = "The request could not be carried out.";
    private static final Duration DEFAULT_SUMMARY_TIMEOUT = Duration.ofSeconds(10);
    private static final String DELETE_NOT_ALLOWED_MESSAGE =
        "Rows of this table cannot be deleted here, because other data would change.";
    private static final String FILE_NAME_MISSING_MESSAGE = "The name of the file is missing or not valid";
    private static final String FILE_NOT_FOUND_MESSAGE = "The file does not exist";
    private static final String FILE_NOT_STORED_MESSAGE = "The file could not be stored";
    private static final String LINKED_ROW_NOT_FOUND_MESSAGE = "The chosen entry no longer exists.";
    private static final int MAX_LIMIT = 200;
    private static final int MAX_OPTIONS_LIMIT = 50;
    private static final int MAX_OPTIONS_OFFSET = 10_000;
    private static final int MAX_SEARCH_LENGTH = 200;
    private static final int MAX_UPLOAD_ID_LENGTH = 64;
    private static final String OPTIONS_OPERATION_NAME = "OPTIONS";
    private static final String READ_FILE_OPERATION_NAME = "READ_FILE";
    private static final String ROW_IN_USE_MESSAGE = "This row is still used by other data and cannot be deleted.";
    private static final String SUMMARIZE_OPERATION_NAME = "SUMMARIZE";
    private static final String UPLOAD_ID_NAME = "uploadId";
    private static final String UPLOAD_NOT_FOUND_MESSAGE = "The file is no longer there. Please choose it again.";
    private static final String UPLOAD_OPERATION_NAME = "UPLOAD";
    private static final ZoneId UTC = ZoneId.of("UTC");

    private static final Map<DataTableErrorType, AppErrorType> FILE_ERROR_TYPES = Map.of(
        DataTableErrorType.FILE_EMPTY, AppErrorType.APP_FILE_EMPTY,
        DataTableErrorType.FILE_NAME_INVALID, AppErrorType.APP_FILE_NAME_INVALID,
        DataTableErrorType.FILE_NOT_READ, AppErrorType.APP_FILE_NOT_READ,
        DataTableErrorType.FILE_NOT_STORED, AppErrorType.APP_FILE_NOT_STORED,
        DataTableErrorType.FILE_SPACE_EXCEEDED, AppErrorType.APP_FILE_SPACE_EXCEEDED,
        DataTableErrorType.FILE_TOO_LARGE, AppErrorType.APP_FILE_TOO_LARGE,
        DataTableErrorType.FILE_UPLOAD_NOT_FOUND, AppErrorType.APP_FILE_UPLOAD_NOT_FOUND);

    private static final Set<String> FIXED_MESSAGES = Set.of(
        CALL_REFUSED_MESSAGE, LINKED_ROW_NOT_FOUND_MESSAGE, ROW_IN_USE_MESSAGE);

    private final AppFileBodyReader appFileBodyReader;
    private final AppFileUploadLimiter appFileUploadLimiter;
    private final AppInstanceService appInstanceService;
    private final AppInstanceUsageService appInstanceUsageService;
    private final ApplicationProperties applicationProperties;
    private final AppReachResolver appReachResolver;
    private final AppService appService;
    private final AppTableSummaryPlaces appTableSummaryPlaces;
    private final ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider;
    private final ObjectProvider<DataTableRowFacade> dataTableRowFacadeProvider;
    private final ObjectProvider<DataTableRowService> dataTableRowServiceProvider;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;
    private final ExternalInvocationRecorder externalInvocationRecorder;
    private final TransactionTemplate transactionTemplate;

    @SuppressFBWarnings("EI")
    public AppTableExecutionFacadeImpl(
        AppFileBodyReader appFileBodyReader, AppFileUploadLimiter appFileUploadLimiter,
        AppInstanceService appInstanceService, AppInstanceUsageService appInstanceUsageService,
        ApplicationProperties applicationProperties, AppReachResolver appReachResolver, AppService appService,
        AppTableSummaryPlaces appTableSummaryPlaces, ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider,
        ObjectProvider<DataTableRowFacade> dataTableRowFacadeProvider,
        ObjectProvider<DataTableRowService> dataTableRowServiceProvider,
        ObjectProvider<DataTableService> dataTableServiceProvider,
        ExternalInvocationRecorder externalInvocationRecorder, PlatformTransactionManager platformTransactionManager) {

        this.appFileBodyReader = appFileBodyReader;
        this.appFileUploadLimiter = appFileUploadLimiter;
        this.appInstanceService = appInstanceService;
        this.appInstanceUsageService = appInstanceUsageService;
        this.applicationProperties = applicationProperties;
        this.appReachResolver = appReachResolver;
        this.appService = appService;
        this.appTableSummaryPlaces = appTableSummaryPlaces;
        this.dataTableFileFacadeProvider = dataTableFileFacadeProvider;
        this.dataTableRowFacadeProvider = dataTableRowFacadeProvider;
        this.dataTableRowServiceProvider = dataTableRowServiceProvider;
        this.dataTableServiceProvider = dataTableServiceProvider;
        this.externalInvocationRecorder = externalInvocationRecorder;
        this.transactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    @Override
    public void delete(String key, @Nullable AppTableRows rows, long rowId) {
        execute(key, rows, AppDataTableOperation.DELETE, tableCall -> {
            checkDataTable(tableCall, Set.of());

            return transactionTemplate.execute(status -> deleteRow(tableCall, rowId));
        });
    }

    @Override
    public DataTableFileContent getFile(
        String key, @Nullable AppTableRows rows, long rowId, @Nullable String column,
        @Nullable AppFilePurpose purpose) {

        return execute(
            key, rows, READ_FILE_OPERATION_NAME, principal -> {},
            tableReaches -> getAllowedTableReaches(
                AppInvocationTexts.toName(key), AppDataTableOperation.READ, tableReaches),
            tableCall -> {
                checkDataTable(tableCall, Set.of());

                String columnName = getFileColumnName(tableCall, column);

                DataTableFileFacade dataTableFileFacade = getAvailable(dataTableFileFacadeProvider, key);

                return fetchFile(tableCall, rowId, columnName)
                    .flatMap(
                        dataTableFileInfo -> dataTableFileFacade.fetchFileContent(
                            tableCall.dataTableId(), tableCall.environmentId(), dataTableFileInfo))
                    .orElseThrow(
                        () -> newFileRefusal(
                            tableCall, FILE_NOT_FOUND_MESSAGE, AppErrorType.APP_FILE_NOT_FOUND));
            },
            dataTableFileContent -> purpose != AppFilePurpose.SHOW);
    }

    @Override
    public List<AppTableDTO> getTables() {
        AppInstance appInstance = AppInstanceAccessChecks.getEnabledAppInstance(
            AppPrincipal.getCurrent(), appInstanceService, appService);

        if (AppInstanceAccessChecks.isByteChef(appInstance)) {
            throw new IllegalArgumentException("Only an app that ByteChef does not run lists its data tables");
        }

        AppReach appReach = appReachResolver.getReach(appInstance);

        List<TableReach> tableReaches = appReach.getTables();

        Set<String> keys = tableReaches.stream()
            .map(TableReach::key)
            .collect(Collectors.toCollection(LinkedHashSet::new));

        List<List<TableReach>> listedTableReaches = new ArrayList<>();

        for (String key : keys) {
            for (AppTableRows rows : AppTableRows.values()) {
                List<TableReach> tableReachesOfRows = tableReaches.stream()
                    .filter(tableReach -> key.equals(tableReach.key()) && isNeedOfRows(rows, tableReach.need()))
                    .toList();

                if (!tableReachesOfRows.isEmpty()) {
                    listedTableReaches.add(getTableReachesOfFirstTable(tableReachesOfRows));
                }
            }
        }

        Map<Long, DataTableInfo> dataTableInfos = getDataTableInfos(appInstance, listedTableReaches);

        return listedTableReaches.stream()
            .map(tableReachesOfFirstTable -> toTable(tableReachesOfFirstTable, dataTableInfos))
            .toList();
    }

    @Override
    public Map<String, Object> insert(String key, @Nullable AppTableRows rows, Map<String, Object> values) {
        return execute(key, rows, AppDataTableOperation.CREATE, tableCall -> {
            Map<String, Object> rowValues = toWritableValues(tableCall, values);

            checkDataTable(tableCall, rowValues.keySet());

            Map<String, Object> serverSetValues = getServerSetValues(tableCall);

            rowValues.putAll(serverSetValues);

            try {
                return Objects.requireNonNull(
                    transactionTemplate.execute(status -> toWrittenRow(tableCall, insertRow(tableCall, rowValues))));
            } catch (
                DataIntegrityViolationException | DataTableException | IllegalArgumentException exception) {

                if (!canStore(tableCall, serverSetValues)) {
                    throw newUnavailableException(key, "The server-set values of the binding cannot be stored");
                }

                throw exception;
            }
        });
    }

    @Override
    public AppTablePageDTO list(String key, @Nullable AppTableRows rows, AppTableQueryDTO query) {
        return execute(key, rows, AppDataTableOperation.READ, tableCall -> {
            if (query == null) {
                throw newRequestInvalidException("The query is missing");
            }

            int limit = query.limit();
            int offset = query.offset();

            if (limit < 1 || limit > MAX_LIMIT) {
                throw newRequestInvalidException("limit must be between 1 and %s".formatted(MAX_LIMIT));
            }

            if (offset < 0) {
                throw newRequestInvalidException("offset must not be negative");
            }

            checkDataTable(tableCall, Set.of());

            AppDataTableColumnNames columnNames = getFilterableColumnNames(tableCall);

            DataTableRowConditions conditions = toConditions(
                tableCall, toFilterGroups(tableCall, columnNames, query.conditions()));
            List<DataTableRowSort> sorts = toSorts(tableCall, columnNames, query.sorts());

            DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, key);

            List<String> linkColumns = tableCall.linkColumns();

            List<DataTableRow> dataTableRows = readRows(
                tableCall,
                () -> linkColumns.isEmpty()
                    ? dataTableRowService.findRows(
                        tableCall.dataTableId(), conditions, sorts, limit, offset, tableCall.environmentId())
                    : dataTableRowService.findRows(
                        tableCall.dataTableId(), conditions, sorts, limit, offset, linkColumns,
                        tableCall.environmentId()));

            List<Map<String, Object>> listedRows = toRows(tableCall, dataTableRows);

            long total = readRows(
                tableCall,
                () -> dataTableRowService.countRows(
                    tableCall.dataTableId(), conditions, tableCall.environmentId()));

            return new AppTablePageDTO(listedRows, total);
        });
    }

    @Override
    public AppTableOptionsDTO options(
        String key, @Nullable AppTableRows rows, String column, @Nullable String search, int limit, int offset) {

        return execute(
            key, rows, OPTIONS_OPERATION_NAME, tableReaches -> getOptionTableReaches(key, column, tableReaches),
            tableCall -> {
                checkOptionsQuery(search, limit, offset);

                AppLinkedRows linkedRows = getLinkedRows(tableCall, Set.of(column));

                List<DataTableRow> dataTableRows;

                try {
                    dataTableRows = readRows(
                        tableCall,
                        () -> findOptionRows(
                            tableCall, column, linkedRows.fetchLabelColumn(column), search, limit + 1, offset));
                } catch (QueryTimeoutException queryTimeoutException) {
                    throw new ConfigurationException(
                        "Loading the options took too long. Try again.", queryTimeoutException,
                        AppErrorType.APP_DATA_TABLE_TIMEOUT);
                } catch (IllegalArgumentException illegalArgumentException) {
                    throw newRefusal(
                        tableCall, CALL_REFUSED_MESSAGE, illegalArgumentException,
                        AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
                }

                AppLinkedRows currentLinkedRows = getLinkedRows(tableCall, Set.of(column));

                List<Map<String, Object>> options = dataTableRows.stream()
                    .limit(limit)
                    .map(dataTableRow -> currentLinkedRows.toLinkedRow(column, dataTableRow))
                    .toList();

                return new AppTableOptionsDTO(options, dataTableRows.size() > limit);
            });
    }

    @Override
    public AppTableSummaryDTO summarize(String key, @Nullable AppTableRows rows, AppTableSummaryQueryDTO query) {
        return execute(key, rows, AppDataTableOperation.READ, SUMMARIZE_OPERATION_NAME, tableCall -> {
            if (query == null) {
                throw newRequestInvalidException("The query is missing");
            }

            checkDataTable(tableCall, Set.of());

            DataTableRowConditions conditions = toConditions(
                tableCall, toFilterGroups(tableCall, getFilterableColumnNames(tableCall), query.conditions()));
            DataTableRowSummary rowSummary = toRowSummary(tableCall, query);

            checkLabelColumns(tableCall, rowSummary);

            DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, key);

            AppPrincipal principal = AppPrincipal.getCurrent();
            Duration timeout = getSummaryTimeout();

            AppTableSummaryDTO summary;

            try {
                summary = appTableSummaryPlaces.runWithPlace(
                    principal.tenantId(), principal.appInstanceId(),
                    () -> summarizeRows(dataTableRowService, tableCall, conditions, rowSummary, timeout));
            } catch (QueryTimeoutException queryTimeoutException) {
                throw new ConfigurationException(
                    "The summary took too long. Narrow the filter.", queryTimeoutException,
                    AppErrorType.APP_DATA_TABLE_TIMEOUT);
            } catch (DataTableException | IllegalArgumentException exception) {
                checkDataTable(tableCall, Set.of());
                checkLabelColumns(tableCall, rowSummary);

                throw exception;
            }

            checkLabelColumns(tableCall, rowSummary);

            return summary;
        });
    }

    @Override
    public Map<String, Object> update(String key, @Nullable AppTableRows rows, long rowId, Map<String, Object> values) {
        return execute(key, rows, AppDataTableOperation.UPDATE, tableCall -> {
            Map<String, Object> rowValues = toWritableValues(tableCall, values);

            checkDataTable(tableCall, rowValues.keySet());

            return Objects.requireNonNull(
                transactionTemplate.execute(status -> updateRow(tableCall, rowId, rowValues)));
        });
    }

    @Override
    public AppFileUploadDTO uploadFile(
        String key, @Nullable AppTableRows rows, @Nullable String column, @Nullable String name,
        OptionalLong announcedLength, InputStream inputStream) {

        return execute(
            key, rows, UPLOAD_OPERATION_NAME, principal -> checkUploadingPerson(principal, key),
            tableReaches -> getUploadTableReaches(column, tableReaches),
            tableCall -> {
                checkDataTable(tableCall, Set.of(column));

                return appFileUploadLimiter.runWithPlace(
                    AppPrincipal.getCurrent(),
                    () -> storeUpload(tableCall, column, name, announcedLength.orElse(-1), inputStream));
            },
            appFileUpload -> true);
    }

    private boolean canStore(TableCall tableCall, Map<String, Object> serverSetValues) {
        TableReach tableReach = tableCall.tableReach();

        DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, tableReach.key());

        try {
            transactionTemplate.executeWithoutResult(status -> {
                status.setRollbackOnly();

                dataTableRowService.insertRow(tableCall.dataTableId(), serverSetValues, tableCall.environmentId());
            });

            return true;
        } catch (DataIntegrityViolationException | DataTableException | IllegalArgumentException exception) {
            AppInstance appInstance = tableCall.appInstance();

            log.warn(
                "The server-set values of the data table binding '{}' of app instance {} cannot be stored",
                tableReach.key(), appInstance.getId(), exception);

            return false;
        }
    }

    private void checkDataTable(TableCall tableCall, Collection<String> sentColumnNames) {
        TableReach tableReach = tableCall.tableReach();
        TableNeed need = tableReach.need();
        String key = tableReach.key();

        if (!isNeedOfRows(tableCall.rows(), need)) {
            throw newUnavailableException(key, "The need is not one for the rows that were asked for");
        }

        DataTableService dataTableService = getAvailable(dataTableServiceProvider, key);

        try {
            DataTableInfo dataTableInfo = AppDataTableBindingRules.getBindableDataTableInfo(
                tableCall.appInstance(), dataTableService, tableCall.dataTableId());

            checkDataTableInfo(dataTableInfo, tableReach, sentColumnNames);
        } catch (ConfigurationException configurationException) {
            throw newUnavailableException(key, configurationException);
        }
    }

    private static void checkDataTableInfo(
        DataTableInfo dataTableInfo, TableReach tableReach, Collection<String> sentColumnNames) {

        TableNeed need = tableReach.need();

        AppDataTableBindingRules.checkColumns(dataTableInfo, need.columns());

        AppDataTableBindingRules.normalize(
            dataTableInfo,
            new AppDataTableBindingDTO(
                tableReach.key(), tableReach.dataTableId(), need.operations(), need.ownerColumn(),
                List.copyOf(sentColumnNames), need.serverSetValues()));

        if (!AppLinkedRows.hasConfirmedTargets(dataTableInfo, tableReach)) {
            throw new ConfigurationException(
                "A link column does not point to the table that was confirmed",
                AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        }
    }

    private void checkDeleteChangesNoOtherData(TableCall tableCall) {
        TableReach tableReach = tableCall.tableReach();

        DataTableService dataTableService = getAvailable(dataTableServiceProvider, tableReach.key());

        List<DataTableLinkColumn> linksToDataTable = dataTableService.getLinksTo(
            tableCall.dataTableId(), tableCall.environmentId());

        for (DataTableLinkColumn linkToDataTable : linksToDataTable) {
            if (linkToDataTable.getOnDelete() != LinkDeleteRule.BLOCK) {
                throw new ConfigurationException(
                    DELETE_NOT_ALLOWED_MESSAGE, AppErrorType.APP_DATA_TABLE_DELETE_NOT_ALLOWED);
            }
        }
    }

    private void checkLabelColumns(TableCall tableCall, DataTableRowSummary rowSummary) {
        List<GroupColumn> groupColumns = rowSummary.groupColumns();

        List<String> groupedLinkColumns = groupColumns.stream()
            .map(GroupColumn::column)
            .filter(tableCall::isLinkColumn)
            .toList();

        if (groupedLinkColumns.isEmpty()) {
            return;
        }

        AppLinkedRows linkedRows = getLinkedRows(tableCall, groupedLinkColumns);

        for (String linkColumn : groupedLinkColumns) {
            if (linkedRows.fetchLabelColumn(linkColumn) == null) {
                TableReach tableReach = tableCall.tableReach();

                throw newUnavailableException(
                    tableReach.key(), "The label column of a link is missing or holds no text");
            }
        }
    }

    private static void checkOptionsQuery(@Nullable String search, int limit, int offset) {
        if (limit < 1 || limit > MAX_OPTIONS_LIMIT) {
            throw newRequestInvalidException("limit must be between 1 and %s".formatted(MAX_OPTIONS_LIMIT));
        }

        if (offset < 0) {
            throw newRequestInvalidException("offset must not be negative");
        }

        if (offset > MAX_OPTIONS_OFFSET) {
            throw newRequestInvalidException("offset must be at most %s".formatted(MAX_OPTIONS_OFFSET));
        }

        if (search == null) {
            return;
        }

        if (search.length() > MAX_SEARCH_LENGTH) {
            throw newRequestInvalidException(
                "search must have at most %s characters".formatted(MAX_SEARCH_LENGTH));
        }

        CharsetEncoder charsetEncoder = StandardCharsets.UTF_8.newEncoder();

        if (search.indexOf('\0') >= 0 || !charsetEncoder.canEncode(search)) {
            throw newRequestInvalidException("The search is not valid text");
        }
    }

    private void checkUploadingPerson(AppPrincipal principal, String sentKey) {
        if (principal.userId() == null) {
            throw newUserRequiredException(AppInvocationTexts.toName(sentKey));
        }

        appFileUploadLimiter.count(principal);
    }

    private void checkRowExists(TableCall tableCall, long rowId) {
        TableReach tableReach = tableCall.tableReach();
        String key = tableReach.key();

        DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, key);

        long rowCount = dataTableRowService.countRows(
            tableCall.dataTableId(), toRowConditions(tableCall, rowId), tableCall.environmentId());

        if (rowCount == 0) {
            throw newRowNotFoundException(key, rowId);
        }
    }

    private List<DataTableRow> deleteRow(TableCall tableCall, long rowId) {
        TableReach tableReach = tableCall.tableReach();
        String key = tableReach.key();

        checkDeleteChangesNoOtherData(tableCall);

        DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, key);

        List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteRows(
            tableCall.dataTableId(), toRowConditions(tableCall, rowId), tableCall.environmentId());

        if (deletedDataTableRows.isEmpty()) {
            throw newRowNotFoundException(key, rowId);
        }

        checkDeleteChangesNoOtherData(tableCall);

        return deletedDataTableRows;
    }

    private <T> T execute(
        String sentKey, @Nullable AppTableRows rows, AppDataTableOperation operation,
        Function<TableCall, T> function) {

        return execute(sentKey, rows, operation, operation.name(), function);
    }

    private <T> T execute(
        String sentKey, @Nullable AppTableRows rows, AppDataTableOperation operation, String operationName,
        Function<TableCall, T> function) {

        return execute(
            sentKey, rows, operationName,
            tableReaches -> getAllowedTableReaches(AppInvocationTexts.toName(sentKey), operation, tableReaches),
            function);
    }

    private <T> T execute(
        String sentKey, @Nullable AppTableRows rows, String operationName,
        UnaryOperator<List<TableReach>> allowedTableReachesOperator, Function<TableCall, T> function) {

        return execute(
            sentKey, rows, operationName, principal -> {}, allowedTableReachesOperator, function, result -> true);
    }

    private <T> T execute(
        String sentKey, @Nullable AppTableRows rows, String operationName, Consumer<AppPrincipal> principalCheck,
        UnaryOperator<List<TableReach>> allowedTableReachesOperator, Function<TableCall, T> function,
        Predicate<T> successRecorded) {

        AppPrincipal principal = AppPrincipal.getCurrent();
        String key = AppInvocationTexts.toName(sentKey);

        long start = System.nanoTime();

        T result;

        try {
            principalCheck.accept(principal);

            result = executeTranslated(getTableCall(principal, rows, key, allowedTableReachesOperator), function);
        } catch (AppCallLimitExceededException limitExceededException) {
            throw limitExceededException;
        } catch (RuntimeException runtimeException) {
            recordFailure(principal, key, operationName, start, runtimeException);

            throw runtimeException;
        }

        if (successRecorded.test(result)) {
            ExternalInvocationEvent.Builder builder = eventBuilder(principal, key, operationName, start)
                .status(ExternalInvocationStatus.SUCCESS);

            externalInvocationRecorder.record(builder.build());
        }

        Long userId = principal.userId();

        if (rows != null && userId != null) {
            touchLastUsedDate(userId, principal.appInstanceId());
        }

        return result;
    }

    private static <T> T executeTranslated(TableCall tableCall, Function<TableCall, T> function) {
        try {
            return function.apply(tableCall);
        } catch (DataTableStorageLimitExceededException storageLimitExceededException) {
            throw new ConfigurationException(
                "The data table storage limit is reached", storageLimitExceededException,
                AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            AppInstance appInstance = tableCall.appInstance();
            TableReach tableReach = tableCall.tableReach();

            Class<?> exceptionClass = dataIntegrityViolationException.getClass();

            log.info(
                "The database refused a value of app instance {} under '{}': {}", appInstance.getId(),
                tableReach.key(), exceptionClass.getName());

            throw new ConfigurationException(
                "The data table cannot hold a value that was sent", dataIntegrityViolationException,
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        } catch (DataTableException dataTableException) {
            throw toRefusal(tableCall, dataTableException);
        } catch (DataTableColumnException dataTableColumnException) {
            AppDataTableColumnNames columnNames = getFilterableColumnNames(tableCall);

            if (columnNames.contains(dataTableColumnException.getColumnName())) {
                throw newRequestInvalidException(dataTableColumnException);
            }

            throw newRefusal(
                tableCall, CALL_REFUSED_MESSAGE, dataTableColumnException, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        } catch (DataTableUnknownTimeZoneException unknownTimeZoneException) {
            throw newRequestInvalidException(unknownTimeZoneException);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newRefusal(
                tableCall, CALL_REFUSED_MESSAGE, illegalArgumentException, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        }
    }

    private static ExternalInvocationEvent.Builder eventBuilder(
        AppPrincipal principal, String key, String operationName, long start) {

        Duration duration = Duration.ofNanos(System.nanoTime() - start);
        Environment environment = principal.environment();

        return ExternalInvocationEvent
            .builder(
                PlatformType.AUTOMATION, ExternalInvocationSource.APP_DATA_TABLE, ExternalInvocationKind.COMPONENT,
                key)
            .appId(principal.appId())
            .appInstanceId(principal.appInstanceId())
            .userId(principal.userId())
            .workspaceId(principal.workspaceId())
            .environment(environment.ordinal())
            .operationName(operationName)
            .durationMs(duration.toMillis());
    }

    private Optional<DataTableFileInfo> fetchFile(TableCall tableCall, long rowId, String columnName) {
        TableReach tableReach = tableCall.tableReach();

        DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, tableReach.key());

        List<DataTableRow> dataTableRows = readRows(
            tableCall,
            () -> dataTableRowService.findRows(
                tableCall.dataTableId(), toRowConditions(tableCall, rowId), List.of(), 1, 0,
                tableCall.environmentId()));

        String columnKey = AppDataTableBindingRules.toColumnKey(columnName);

        return dataTableRows.stream()
            .map(DataTableRow::values)
            .map(Map::entrySet)
            .flatMap(Set::stream)
            .filter(entry -> columnKey.equals(AppDataTableBindingRules.toColumnKey(entry.getKey())))
            .filter(entry -> entry.getValue() instanceof Map<?, ?>)
            .map(entry -> toFileInfo((Map<?, ?>) entry.getValue()))
            .findFirst();
    }

    private List<DataTableRow> findOptionRows(
        TableCall tableCall, String linkColumn, @Nullable String labelColumn, @Nullable String search, int limit,
        int offset) {

        boolean searched = search != null && !search.isBlank();

        if (labelColumn == null && searched) {
            throw newSearchUnavailableException(tableCall, linkColumn);
        }

        if (labelColumn == null) {
            return findOptionRows(tableCall, linkColumn, DataTableRowConditions.matchAll(), null, limit, offset);
        }

        if (searched) {
            return findOptionRows(
                tableCall, linkColumn,
                toConditions(labelColumn, DataTableRowFilter.Operation.CONTAINS_IGNORE_CASE, search), labelColumn,
                limit, offset);
        }

        DataTableRowConditions labeledConditions = toConditions(
            labelColumn, DataTableRowFilter.Operation.NOT_EMPTY, null);

        List<DataTableRow> dataTableRows = new ArrayList<>(
            findOptionRows(tableCall, linkColumn, labeledConditions, labelColumn, limit, offset));

        if (dataTableRows.size() < limit) {
            TableReach tableReach = tableCall.tableReach();

            DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, tableReach.key());

            long labeledRowCount = dataTableRowService.countRows(
                tableCall.linkedDataTableId(linkColumn), labeledConditions, getSummaryTimeout(),
                tableCall.environmentId());

            dataTableRows.addAll(
                findOptionRows(
                    tableCall, linkColumn, toConditions(labelColumn, DataTableRowFilter.Operation.EMPTY, null), null,
                    limit - dataTableRows.size(), Math.toIntExact(Math.max(0, offset - labeledRowCount))));
        }

        return dataTableRows;
    }

    private List<DataTableRow> findOptionRows(
        TableCall tableCall, String linkColumn, DataTableRowConditions conditions, @Nullable String sortColumn,
        int limit, int offset) {

        TableReach tableReach = tableCall.tableReach();

        DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, tableReach.key());

        List<DataTableRowSort> sorts = sortColumn == null
            ? List.of() : List.of(new DataTableRowSort(sortColumn, DataTableRowSort.Direction.ASC));

        return dataTableRowService.findRows(
            tableCall.linkedDataTableId(linkColumn), conditions, sorts, limit, offset, getSummaryTimeout(),
            tableCall.environmentId());
    }

    private static List<TableReach> getAllowedTableReaches(
        String key, AppDataTableOperation operation, List<TableReach> tableReaches) {

        List<TableReach> allowedTableReaches = tableReaches.stream()
            .filter(tableReach -> tableReach.allows(operation))
            .toList();

        if (allowedTableReaches.isEmpty()) {
            throw new ConfigurationException(
                "The app may not use the operation %s on the data table '%s'".formatted(operation, key),
                AppErrorType.APP_OPERATION_NOT_ALLOWED);
        }

        return allowedTableReaches;
    }

    private static <T> T getAvailable(ObjectProvider<T> objectProvider, String key) {
        T service = objectProvider.getIfAvailable();

        if (service == null) {
            throw new ConfigurationException(
                "The data table bound under '%s' is unavailable".formatted(key),
                AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        }

        return service;
    }

    private static String getFileColumnName(TableCall tableCall, @Nullable String column) {
        if (column == null) {
            throw newRequestInvalidException("The column is missing");
        }

        String columnName = resolveColumnName(new AppDataTableColumnNames(getNamedColumnNames(tableCall)), column);

        if (!tableCall.isFileColumn(columnName)) {
            throw newNoFilesException(columnName);
        }

        return columnName;
    }

    private static AppDataTableColumnNames getFilterableColumnNames(TableCall tableCall) {
        List<String> columnNames = new ArrayList<>(getNamedColumnNames(tableCall));

        columnNames.add(ReservedColumns.ID);

        return new AppDataTableColumnNames(columnNames);
    }

    private Map<Long, DataTableInfo> getDataTableInfos(
        AppInstance appInstance, List<List<TableReach>> listedTableReaches) {

        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (dataTableService == null) {
            return Map.of();
        }

        Set<Long> dataTableIds = listedTableReaches.stream()
            .map(List::getFirst)
            .map(TableReach::dataTableId)
            .collect(Collectors.toSet());

        List<DataTableInfo> dataTableInfos = dataTableService.getDataTableInfos(
            dataTableIds, appInstance.getEnvironmentId());

        return dataTableInfos.stream()
            .filter(dataTableInfo -> Objects.equals(dataTableInfo.workspaceId(), appInstance.getWorkspaceId()))
            .collect(Collectors.toMap(DataTableInfo::id, Function.identity()));
    }

    private AppLinkedRows getLinkedRows(TableCall tableCall, Collection<String> usedLinkColumns) {
        List<String> linkColumns = tableCall.linkColumns();

        if (linkColumns.isEmpty()) {
            return new AppLinkedRows(Map.of(), Map.of());
        }

        checkDataTable(tableCall, Set.of());

        AppInstance appInstance = tableCall.appInstance();
        TableReach tableReach = tableCall.tableReach();
        String key = tableReach.key();
        TableNeed need = tableReach.need();

        DataTableService dataTableService = getAvailable(dataTableServiceProvider, key);

        Map<String, Long> linkedDataTableIds = tableReach.linkedDataTableIds();
        Map<String, DataTableInfo> linkedDataTableInfos = new HashMap<>();

        for (String linkColumn : usedLinkColumns) {
            try {
                linkedDataTableInfos.put(
                    linkColumn,
                    AppDataTableBindingRules.getBindableDataTableInfo(
                        appInstance, dataTableService, linkedDataTableIds.get(linkColumn)));
            } catch (ConfigurationException configurationException) {
                throw newUnavailableException(key, configurationException);
            }
        }

        return new AppLinkedRows(need.links(), linkedDataTableInfos);
    }

    private static AppDataTableColumnNames getListedColumnNames(List<TableReach> tableReaches) {
        Set<String> columnNames = new LinkedHashSet<>();

        for (TableReach tableReach : tableReaches) {
            TableNeed need = tableReach.need();

            Map<String, ColumnType> columns = need.columns();

            columnNames.addAll(columns.keySet());
        }

        return new AppDataTableColumnNames(columnNames);
    }

    private static String getLogMessage(RuntimeException runtimeException) {
        Throwable cause = runtimeException.getCause();
        String message = runtimeException.getMessage();

        if (message != null && FIXED_MESSAGES.contains(message)) {
            return message;
        }

        if (cause instanceof ConfigurationException) {
            return "%s: %s".formatted(runtimeException.getMessage(), cause.getMessage());
        }

        if (cause == null && (runtimeException instanceof ConfigurationException ||
            runtimeException instanceof AccessDeniedException)) {

            return runtimeException.getMessage();
        }

        return "The data table call failed";
    }

    private static @Nullable String getNamedLabelColumn(TableCall tableCall, String columnName) {
        TableReach tableReach = tableCall.tableReach();
        TableNeed need = tableReach.need();

        Map<String, LinkNeed> links = need.links();

        LinkNeed link = links.get(columnName);

        return link == null ? null : link.labelColumn();
    }

    private static Set<String> getNamedColumnNames(TableCall tableCall) {
        TableReach tableReach = tableCall.tableReach();
        TableNeed need = tableReach.need();

        Map<String, ColumnType> columns = need.columns();

        return columns.keySet();
    }

    private static List<TableReach> getOptionTableReaches(
        String sentKey, @Nullable String column, List<TableReach> tableReaches) {

        if (column == null) {
            throw newRequestInvalidException("The column is missing");
        }

        List<TableReach> linkTableReaches = tableReaches.stream()
            .filter(tableReach -> isListedColumn(tableReach.need(), column, ColumnType.LINK))
            .toList();

        if (linkTableReaches.isEmpty()) {
            throw newRequestInvalidException(
                "'%s' is not a link".formatted(resolveColumnName(getListedColumnNames(tableReaches), column)));
        }

        List<TableReach> optionTableReaches = linkTableReaches.stream()
            .filter(tableReach -> isWritableColumn(tableReach, column))
            .toList();

        if (optionTableReaches.isEmpty()) {
            throw new ConfigurationException(
                "The app may not choose rows for '%s' of the data table '%s'".formatted(
                    column, AppInvocationTexts.toName(sentKey)),
                AppErrorType.APP_OPERATION_NOT_ALLOWED);
        }

        return optionTableReaches;
    }

    private Duration getSummaryTimeout() {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.DataTable dataTable = app.getDataTable();

        Duration summaryTimeout = dataTable.getSummaryTimeout();

        if (summaryTimeout == null) {
            return DEFAULT_SUMMARY_TIMEOUT;
        }

        if (!summaryTimeout.isPositive()) {
            throw new IllegalStateException(
                "bytechef.app.data-table.summary-timeout must be a positive duration, but was " + summaryTimeout);
        }

        return summaryTimeout;
    }

    private static List<String> getUsedLinkColumns(TableCall tableCall, List<DataTableRow> dataTableRows) {
        Set<String> usedColumnKeys = new HashSet<>();

        for (DataTableRow dataTableRow : dataTableRows) {
            Map<String, Object> values = dataTableRow.values();

            for (Map.Entry<String, Object> entry : values.entrySet()) {
                if (entry.getValue() instanceof DataTableRow) {
                    usedColumnKeys.add(AppDataTableBindingRules.toColumnKey(entry.getKey()));
                }
            }
        }

        List<String> linkColumns = tableCall.linkColumns();

        return linkColumns.stream()
            .filter(linkColumn -> usedColumnKeys.contains(AppDataTableBindingRules.toColumnKey(linkColumn)))
            .toList();
    }

    private TableCall getTableCall(
        AppPrincipal principal, @Nullable AppTableRows rows, String key,
        UnaryOperator<List<TableReach>> allowedTableReachesOperator) {

        AppInstance appInstance = AppInstanceAccessChecks.getEnabledAppInstance(
            principal, appInstanceService, appService);

        if (AppInstanceAccessChecks.isByteChef(appInstance) != (rows == null)) {
            throw new IllegalArgumentException("Only an app that ByteChef does not run says whose rows it wants");
        }

        AppReach appReach = appReachResolver.getReach(appInstance);

        List<TableReach> tableReaches = appReach.getTables(key);

        if (tableReaches.isEmpty()) {
            throw new ConfigurationException(
                "No data table is bound to the app under '%s'".formatted(key), AppErrorType.APP_DATA_TABLE_NOT_FOUND);
        }

        List<TableReach> allowedTableReaches = allowedTableReachesOperator.apply(
            getTableReachesOfFirstTable(getTableReachesOfRows(rows, key, tableReaches)));

        Long userId = principal.userId();

        if (userId == null && allowedTableReaches.stream()
            .map(TableReach::need)
            .anyMatch(TableNeed::dependsOnPerson)) {

            throw newUserRequiredException(key);
        }

        TableReach tableReach = allowedTableReaches.getFirst();

        if (allowedTableReaches.size() > 1) {
            tableReach = allowedTableReaches.stream()
                .filter(allowedTableReach -> hasConfirmedTargets(appInstance, allowedTableReach))
                .findFirst()
                .orElse(tableReach);
        }

        return new TableCall(appInstance, tableReach, rows, userId);
    }

    private static TableReach getAnsweringTableReach(
        @Nullable DataTableInfo dataTableInfo, List<TableReach> tableReaches, AppDataTableOperation operation) {

        List<TableReach> allowedTableReaches = tableReaches.stream()
            .filter(tableReach -> tableReach.allows(operation))
            .toList();

        if (allowedTableReaches.isEmpty()) {
            return tableReaches.getFirst();
        }

        return allowedTableReaches.stream()
            .filter(
                tableReach -> dataTableInfo != null && AppLinkedRows.hasConfirmedTargets(dataTableInfo, tableReach))
            .findFirst()
            .orElse(allowedTableReaches.getFirst());
    }

    private static List<TableReach> getTableReachesOfFirstTable(List<TableReach> tableReaches) {
        TableReach firstTableReach = tableReaches.getFirst();

        return tableReaches.stream()
            .filter(tableReach -> tableReach.dataTableId() == firstTableReach.dataTableId())
            .toList();
    }

    private static List<TableReach> getTableReachesOfRows(
        @Nullable AppTableRows rows, String key, List<TableReach> tableReaches) {

        List<TableReach> tableReachesOfRows = tableReaches.stream()
            .filter(tableReach -> isNeedOfRows(rows, tableReach.need()))
            .toList();

        if (tableReachesOfRows.isEmpty()) {
            String message = rows == AppTableRows.OWN
                ? "The live version of the app has no owner column for '%s', so there are no own rows."
                : "Each person sees only their own rows of '%s'. Ask for rows=OWN.";

            throw newRequestInvalidException(message.formatted(key));
        }

        return tableReachesOfRows;
    }

    private static List<TableReach> getUploadTableReaches(@Nullable String column, List<TableReach> tableReaches) {
        if (column == null) {
            throw newRequestInvalidException("The column is missing");
        }

        List<TableReach> fileTableReaches = tableReaches.stream()
            .filter(tableReach -> isListedColumn(tableReach.need(), column, ColumnType.FILE))
            .toList();

        if (fileTableReaches.isEmpty()) {
            throw newNoFilesException(resolveColumnName(getListedColumnNames(tableReaches), column));
        }

        for (AppDataTableOperation operation : List.of(AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE)) {
            List<TableReach> uploadTableReaches = fileTableReaches.stream()
                .filter(tableReach -> tableReach.allows(operation) && isWritableColumn(tableReach, column))
                .toList();

            if (!uploadTableReaches.isEmpty()) {
                return uploadTableReaches;
            }
        }

        throw new ConfigurationException(
            "The app may not upload files for '%s'".formatted(column), AppErrorType.APP_OPERATION_NOT_ALLOWED);
    }

    private static long getUserId(TableCall tableCall) {
        Long userId = tableCall.userId();

        if (userId == null) {
            TableReach tableReach = tableCall.tableReach();

            throw newUnavailableException(tableReach.key(), "The need depends on a person, but nobody is signed in");
        }

        return userId;
    }

    private boolean hasConfirmedTargets(AppInstance appInstance, TableReach tableReach) {
        List<String> linkColumns = AppLinkedRows.getLinkColumns(tableReach.need());

        if (linkColumns.isEmpty()) {
            return true;
        }

        DataTableService dataTableService = getAvailable(dataTableServiceProvider, tableReach.key());

        return dataTableService.fetchDataTableInfo(tableReach.dataTableId(), appInstance.getEnvironmentId())
            .filter(dataTableInfo -> AppLinkedRows.hasConfirmedTargets(dataTableInfo, tableReach))
            .isPresent();
    }

    private static boolean isAvailable(
        @Nullable DataTableInfo dataTableInfo, List<TableReach> tableReaches, AppDataTableOperation operation) {

        if (dataTableInfo == null) {
            return false;
        }

        try {
            checkDataTableInfo(
                dataTableInfo, getAnsweringTableReach(dataTableInfo, tableReaches, operation), Set.of());

            return true;
        } catch (ConfigurationException configurationException) {
            return false;
        }
    }

    private static boolean isListedColumn(TableNeed need, String column, ColumnType columnType) {
        Map<String, ColumnType> columns = need.columns();

        return columns.get(column) == columnType;
    }

    private static boolean isNeedOfRows(@Nullable AppTableRows rows, TableNeed need) {
        return switch (rows) {
            case ALL -> need.ownerColumn() == null;
            case OWN -> need.ownerColumn() != null;
            case null -> true;
        };
    }

    private static boolean isSortName(String sortName, List<GroupColumn> groupColumns, List<Measure> measures) {
        return groupColumns.stream()
            .anyMatch(groupColumn -> sortName.equalsIgnoreCase(groupColumn.column())) ||
            measures.stream()
                .anyMatch(measure -> sortName.equalsIgnoreCase(measure.name()));
    }

    private static boolean isWritableColumn(TableReach tableReach, String column) {
        TableNeed need = tableReach.need();

        List<String> writableColumns = need.writableColumns();

        return writableColumns.contains(column) &&
            (tableReach.allows(AppDataTableOperation.CREATE) || tableReach.allows(AppDataTableOperation.UPDATE));
    }

    private static ConfigurationException newFileRefusal(
        TableCall tableCall, String message, AppErrorType appErrorType) {

        AppInstance appInstance = tableCall.appInstance();
        TableReach tableReach = tableCall.tableReach();

        log.info(
            "The file call of app instance {} under '{}' was refused: {}", appInstance.getId(), tableReach.key(),
            AppErrorType.nameOf(appErrorType.getErrorKey()));

        return new ConfigurationException(message, appErrorType);
    }

    private static ConfigurationException newLinkComparisonException(String columnName) {
        return newRequestInvalidException("'%s' can only be compared with an id.".formatted(columnName));
    }

    private static ConfigurationException newNoFilesException(String columnName) {
        return newRequestInvalidException("'%s' does not hold files".formatted(columnName));
    }

    private static ConfigurationException newRefusal(
        TableCall tableCall, String message, RuntimeException runtimeException, AppErrorType appErrorType) {

        AppInstance appInstance = tableCall.appInstance();
        TableReach tableReach = tableCall.tableReach();

        log.info(
            "The data table call of app instance {} under '{}' was refused", appInstance.getId(), tableReach.key(),
            runtimeException);

        return new ConfigurationException(message, runtimeException, appErrorType);
    }

    private static ConfigurationException newSearchUnavailableException(TableCall tableCall, String linkColumn) {
        AppInstance appInstance = tableCall.appInstance();
        TableReach tableReach = tableCall.tableReach();

        log.warn(
            "The entries of app instance {} for the data table '{}' cannot be searched: the table that the column '{}' "
                + "links to has no usable label column",
            appInstance.getId(), tableReach.key(), linkColumn);

        return new ConfigurationException(
            "This list cannot be searched.", AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    private static ConfigurationException newRequestInvalidException(
        IllegalArgumentException illegalArgumentException) {

        return new ConfigurationException(
            illegalArgumentException.getMessage(), illegalArgumentException,
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
    }

    private static ConfigurationException newRequestInvalidException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
    }

    private static ConfigurationException newRowNotFoundException(String key, long rowId) {
        return new ConfigurationException(
            "No row %s in the data table '%s'".formatted(rowId, key), AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    private static Map<String, Object> getServerSetValues(TableCall tableCall) {
        TableReach tableReach = tableCall.tableReach();
        TableNeed need = tableReach.need();

        Map<String, Object> values = new LinkedHashMap<>();

        Map<String, AppServerSetValue> serverSetValues = need.serverSetValues();

        for (Map.Entry<String, AppServerSetValue> entry : serverSetValues.entrySet()) {
            AppServerSetValue serverSetValue = entry.getValue();

            Object value = switch (serverSetValue.type()) {
                case CONSTANT -> serverSetValue.value();
                case NOW -> String.valueOf(Instant.now());
                case CALLER_ID -> getUserId(tableCall);
            };

            values.put(entry.getKey(), value);
        }

        String ownerColumn = need.ownerColumn();

        if (ownerColumn != null) {
            values.put(ownerColumn, getUserId(tableCall));
        }

        return values;
    }

    private static boolean holdsUserId(@Nullable Object value, long userId) {
        if (value instanceof BigDecimal decimal) {
            return decimal.compareTo(BigDecimal.valueOf(userId)) == 0;
        }

        return Objects.equals(String.valueOf(value), String.valueOf(userId));
    }

    private DataTableRow insertRow(TableCall tableCall, Map<String, Object> rowValues) {
        TableReach tableReach = tableCall.tableReach();
        TableNeed need = tableReach.need();
        String key = tableReach.key();

        String ownerColumn = need.ownerColumn();
        Long ownerUserId = ownerColumn == null ? null : getUserId(tableCall);

        DataTableRowFacade dataTableRowFacade = getAvailable(dataTableRowFacadeProvider, key);

        DataTableRow dataTableRow = dataTableRowFacade.insertRow(
            tableCall.dataTableId(), rowValues, tableCall.environmentId());

        Map<String, Object> storedValues = dataTableRow.values();
        Set<String> storedColumnNames = storedValues.keySet();

        if (!storedColumnNames.containsAll(rowValues.keySet()) ||
            (ownerUserId != null && !holdsUserId(storedValues.get(ownerColumn), ownerUserId))) {

            throw newUnavailableException(key, "The columns of the data table changed during the insert");
        }

        return dataTableRow;
    }

    private static ConfigurationException newUnavailableException(String key, String reason) {
        return newUnavailableException(
            key, new ConfigurationException(reason, AppErrorType.APP_DATA_TABLE_UNAVAILABLE));
    }

    private static ConfigurationException newUnavailableException(
        String key, ConfigurationException configurationException) {

        return new ConfigurationException(
            "The data table bound under '%s' no longer fits its binding".formatted(key), configurationException,
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    private static ConfigurationException newUserRequiredException(String key) {
        return new ConfigurationException(
            "The data table '%s' needs a signed-in person.".formatted(key), AppErrorType.APP_USER_REQUIRED);
    }

    private <T> T readRows(TableCall tableCall, Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (DataTableException | IllegalArgumentException exception) {
            checkDataTable(tableCall, Set.of());

            throw exception;
        }
    }

    private void recordFailure(
        AppPrincipal principal, String key, String operationName, long start, RuntimeException runtimeException) {

        Class<?> exceptionClass = runtimeException.getClass();

        ExternalInvocationEvent.Builder builder = eventBuilder(principal, key, operationName, start)
            .status(ExternalInvocationStatus.ERROR)
            .errorType(exceptionClass.getName())
            .errorMessage(getLogMessage(runtimeException));

        try {
            externalInvocationRecorder.record(builder.build());
        } catch (RuntimeException recordException) {
            runtimeException.addSuppressed(recordException);
        }
    }

    private static String resolveColumnName(AppDataTableColumnNames columnNames, String columnName) {
        String resolvedColumnName = columnNames.fetchColumnName(columnName);

        if (resolvedColumnName == null) {
            throw newRequestInvalidException(
                "'%s' is not a column of the data table".formatted(AppInvocationTexts.toName(columnName)));
        }

        return resolvedColumnName;
    }

    private AppFileUploadDTO storeUpload(
        TableCall tableCall, String column, @Nullable String name, long announcedLength, InputStream inputStream) {

        if (name == null) {
            throw newFileRefusal(tableCall, FILE_NAME_MISSING_MESSAGE, AppErrorType.APP_FILE_NAME_INVALID);
        }

        AppInstance appInstance = tableCall.appInstance();
        TableReach tableReach = tableCall.tableReach();

        DataTableFileFacade dataTableFileFacade = getAvailable(dataTableFileFacadeProvider, tableReach.key());

        DataTableFileUploadRequest dataTableFileUploadRequest = new DataTableFileUploadRequest(
            tableCall.dataTableId(), tableCall.environmentId(), column, name, getUserId(tableCall),
            Objects.requireNonNull(appInstance.getId()));

        DataTableStoredUpload dataTableStoredUpload;

        try {
            dataTableFileFacade.checkUpload(dataTableFileUploadRequest);

            long maxFileSizeBytes = dataTableFileFacade.getMaxFileSizeBytes();

            if (announcedLength > maxFileSizeBytes) {
                throw AppFileBodyReader.newTooLargeException(maxFileSizeBytes);
            }

            dataTableStoredUpload = dataTableFileFacade.uploadFile(
                dataTableFileUploadRequest, appFileBodyReader.read(inputStream, announcedLength, maxFileSizeBytes));
        } catch (DataTableException dataTableException) {
            if (dataTableException.getErrorType() == DataTableErrorType.COLUMN_NOT_FOUND) {
                throw newNoFilesException(column);
            }

            throw dataTableException;
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            Class<?> exceptionClass = dataIntegrityViolationException.getClass();

            log.error(
                "The file of app instance {} under '{}' could not be stored: {}", appInstance.getId(),
                tableReach.key(), exceptionClass.getName());

            throw new ConfigurationException(FILE_NOT_STORED_MESSAGE, AppErrorType.APP_FILE_NOT_STORED);
        }

        return new AppFileUploadDTO(
            dataTableStoredUpload.uploadId(), dataTableStoredUpload.name(), dataTableStoredUpload.sizeBytes(),
            dataTableStoredUpload.mimeType(), dataTableStoredUpload.picture());
    }

    private AppTableSummaryDTO summarizeRows(
        DataTableRowService dataTableRowService, TableCall tableCall, DataTableRowConditions conditions,
        DataTableRowSummary rowSummary, Duration timeout) {

        ZoneId timeZone = rowSummary.timeZone();

        DataTableRowGroups rowGroups;

        try {
            rowGroups = dataTableRowService.summarizeRows(
                tableCall.dataTableId(), conditions, rowSummary, timeout, tableCall.environmentId());
        } catch (DataTableUnknownTimeZoneException unknownTimeZoneException) {
            if (UTC.equals(timeZone)) {
                throw unknownTimeZoneException;
            }

            log.warn(
                "The database does not know the time zone '{}'. The totals are grouped in UTC.", timeZone.getId());

            timeZone = UTC;

            DataTableRowSummary utcRowSummary = new DataTableRowSummary(
                rowSummary.groupColumns(), rowSummary.measures(), rowSummary.sorts(), rowSummary.limit(), UTC);

            rowGroups = dataTableRowService.summarizeRows(
                tableCall.dataTableId(), conditions, utcRowSummary, timeout, tableCall.environmentId());
        }

        return new AppTableSummaryDTO(rowGroups.groups(), rowGroups.truncated(), timeZone.getId());
    }

    private static DataTableRowConditions toConditions(
        String columnName, DataTableRowFilter.Operation operation, @Nullable Object value) {

        return DataTableRowConditions.anyOf(List.of(List.of(new DataTableRowFilter(columnName, operation, value))));
    }

    private static DataTableRowConditions toConditions(
        TableCall tableCall, List<List<DataTableRowFilter>> filterGroups) {

        TableReach tableReach = tableCall.tableReach();
        TableNeed need = tableReach.need();

        String ownerColumn = need.ownerColumn();

        List<List<DataTableRowFilter>> conditionGroups = new ArrayList<>();

        for (List<DataTableRowFilter> filterGroup : filterGroups) {
            List<DataTableRowFilter> conditionGroup = new ArrayList<>(filterGroup);

            if (ownerColumn != null) {
                conditionGroup.add(
                    new DataTableRowFilter(ownerColumn, DataTableRowFilter.Operation.EQUALS, getUserId(tableCall)));
            }

            if (conditionGroup.isEmpty()) {
                return DataTableRowConditions.matchAll();
            }

            conditionGroups.add(conditionGroup);
        }

        return DataTableRowConditions.anyOf(conditionGroups);
    }

    private static DataTableFileInfo toFileInfo(Map<?, ?> fileValue) {
        return new DataTableFileInfo(
            (Long) fileValue.get("id"), (String) fileValue.get("name"), (String) fileValue.get("type"),
            (Long) fileValue.get("size"), (Boolean) fileValue.get("isPicture"));
    }

    private static @Nullable Object toFileValue(TableCall tableCall, @Nullable Object value) {
        if (!(value instanceof Map<?, ?> fileValue) || fileValue.size() != 1 ||
            !(fileValue.get(UPLOAD_ID_NAME) instanceof String uploadId) || uploadId.length() > MAX_UPLOAD_ID_LENGTH) {

            return value;
        }

        Long userId = tableCall.userId();

        if (userId == null) {
            throw newFileRefusal(tableCall, UPLOAD_NOT_FOUND_MESSAGE, AppErrorType.APP_FILE_UPLOAD_NOT_FOUND);
        }

        AppInstance appInstance = tableCall.appInstance();

        return new DataTableFileUpload(uploadId, userId, Objects.requireNonNull(appInstance.getId()));
    }

    private static DataTableRowFilter toFilter(
        TableCall tableCall, AppDataTableColumnNames columnNames, DataTableRowFilter filter) {

        String columnName = resolveColumnName(columnNames, filter.column());
        DataTableRowFilter.Operation operation = filter.operation();

        if (tableCall.isFileColumn(columnName) && operation != DataTableRowFilter.Operation.EMPTY &&
            operation != DataTableRowFilter.Operation.NOT_EMPTY) {

            throw newRequestInvalidException(
                "'%s' holds files and can only be checked for EMPTY or NOT_EMPTY".formatted(columnName));
        }

        if (!tableCall.isLinkColumn(columnName)) {
            return new DataTableRowFilter(columnName, operation, filter.value());
        }

        Object value = switch (operation) {
            case EMPTY, NOT_EMPTY -> filter.value();
            case EQUALS, NOT_EQUALS -> {
                Long linkedRowId = AppLinkedRows.toLinkedRowId(filter.value());

                if (linkedRowId == null) {
                    throw newLinkComparisonException(columnName);
                }

                yield linkedRowId;
            }
            default -> throw newLinkComparisonException(columnName);
        };

        return new DataTableRowFilter(columnName, operation, value);
    }

    private static List<List<DataTableRowFilter>> toFilterGroups(
        TableCall tableCall, AppDataTableColumnNames columnNames,
        @Nullable List<List<DataTableRowFilter>> conditions) {

        if (conditions == null || conditions.isEmpty()) {
            return List.of(List.of());
        }

        List<List<DataTableRowFilter>> filterGroups = new ArrayList<>();

        for (List<DataTableRowFilter> condition : conditions) {
            List<DataTableRowFilter> filterGroup = new ArrayList<>();

            if (condition != null) {
                for (DataTableRowFilter filter : condition) {
                    if (filter == null) {
                        throw newRequestInvalidException("A filter must not be null");
                    }

                    filterGroup.add(toFilter(tableCall, columnNames, filter));
                }
            }

            filterGroups.add(filterGroup);
        }

        return filterGroups;
    }

    private static ConfigurationException toRefusal(TableCall tableCall, DataTableException dataTableException) {
        DataTableErrorType dataTableErrorType = dataTableException.getErrorType();

        if (dataTableErrorType == DataTableErrorType.LINKED_ROW_NOT_FOUND) {
            return newRefusal(
                tableCall, LINKED_ROW_NOT_FOUND_MESSAGE, dataTableException,
                AppErrorType.APP_DATA_TABLE_LINKED_ROW_NOT_FOUND);
        }

        if (dataTableErrorType == DataTableErrorType.ROW_STILL_LINKED) {
            return newRefusal(
                tableCall, ROW_IN_USE_MESSAGE, dataTableException, AppErrorType.APP_DATA_TABLE_ROW_IN_USE);
        }

        AppErrorType fileErrorType = FILE_ERROR_TYPES.get(dataTableErrorType);

        if (fileErrorType != null) {
            return newFileRefusal(tableCall, dataTableException.getMessage(), fileErrorType);
        }

        return newRefusal(
            tableCall, CALL_REFUSED_MESSAGE, dataTableException, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
    }

    private static AppTableDTO toTable(List<TableReach> tableReaches, Map<Long, DataTableInfo> dataTableInfos) {
        TableReach firstTableReach = tableReaches.getFirst();

        TableNeed firstNeed = firstTableReach.need();

        AppTableRows rows = firstNeed.ownerColumn() == null ? AppTableRows.ALL : AppTableRows.OWN;
        DataTableInfo dataTableInfo = dataTableInfos.get(firstTableReach.dataTableId());

        TableReach readingTableReach = getAnsweringTableReach(dataTableInfo, tableReaches, AppDataTableOperation.READ);

        TableNeed readingNeed = readingTableReach.need();

        TableReach writingTableReach = tableReaches.stream()
            .filter(tableReach -> tableReach.allows(AppDataTableOperation.CREATE) ||
                tableReach.allows(AppDataTableOperation.UPDATE))
            .findFirst()
            .orElse(firstTableReach);

        TableNeed writingNeed = writingTableReach.need();

        List<AppDataTableOperation> operations = Arrays.stream(AppDataTableOperation.values())
            .filter(operation -> tableReaches.stream()
                .anyMatch(tableReach -> tableReach.allows(operation)))
            .toList();
        boolean available = operations.stream()
            .allMatch(operation -> isAvailable(dataTableInfo, tableReaches, operation));
        boolean needsUser = tableReaches.stream()
            .map(TableReach::need)
            .anyMatch(TableNeed::dependsOnPerson);

        Map<String, AppTableDTO.Link> links = new LinkedHashMap<>();
        Map<String, LinkNeed> linkNeeds = readingNeed.links();

        for (Map.Entry<String, LinkNeed> entry : linkNeeds.entrySet()) {
            LinkNeed linkNeed = entry.getValue();

            links.put(entry.getKey(), new AppTableDTO.Link(linkNeed.columns(), linkNeed.labelColumn()));
        }

        return new AppTableDTO(
            firstTableReach.key(), rows, available, readingNeed.columns(), writingNeed.writableColumns(), operations,
            links, needsUser);
    }

    private static Map<String, Object> toRow(
        TableCall tableCall, DataTableRow dataTableRow, AppLinkedRows linkedRows) {

        Map<String, Object> row = new LinkedHashMap<>();

        row.put(ReservedColumns.ID, dataTableRow.id());

        TableReach tableReach = tableCall.tableReach();

        if (tableReach.allows(AppDataTableOperation.READ)) {
            AppDataTableColumnNames namedColumnNames = new AppDataTableColumnNames(getNamedColumnNames(tableCall));

            for (Map.Entry<String, Object> entry : dataTableRow.values()
                .entrySet()) {

                String columnName = entry.getKey();

                if (linkedRows.isLinkColumn(columnName)) {
                    row.put(columnName, linkedRows.toLinkedRow(columnName, entry.getValue()));
                } else if (namedColumnNames.contains(columnName)) {
                    row.put(columnName, entry.getValue());
                }
            }
        }

        return row;
    }

    private List<Map<String, Object>> toRows(TableCall tableCall, List<DataTableRow> dataTableRows) {
        if (dataTableRows.isEmpty()) {
            return List.of();
        }

        AppLinkedRows linkedRows = getLinkedRows(tableCall, getUsedLinkColumns(tableCall, dataTableRows));

        List<Map<String, Object>> rows = new ArrayList<>();

        for (DataTableRow dataTableRow : dataTableRows) {
            rows.add(toRow(tableCall, dataTableRow, linkedRows));
        }

        return rows;
    }

    private static DataTableRowConditions toRowConditions(TableCall tableCall, long rowId) {
        return toConditions(
            tableCall,
            List.of(
                List.of(new DataTableRowFilter(ReservedColumns.ID, DataTableRowFilter.Operation.EQUALS, rowId))));
    }

    private static DataTableRowSummary toRowSummary(TableCall tableCall, AppTableSummaryQueryDTO query) {
        AppDataTableColumnNames columnNames = new AppDataTableColumnNames(getNamedColumnNames(tableCall));

        List<GroupColumn> groupColumns = new ArrayList<>();

        for (GroupColumn groupColumn : query.groupBy()) {
            String columnName = resolveColumnName(columnNames, groupColumn.column());

            groupColumns.add(
                new GroupColumn(columnName, groupColumn.unit(), getNamedLabelColumn(tableCall, columnName)));
        }

        List<Measure> measures = new ArrayList<>();

        for (Measure measure : query.measures()) {
            String columnName = measure.column();

            measures.add(
                new Measure(
                    measure.name(), measure.function(),
                    columnName == null ? null : resolveColumnName(columnNames, columnName)));
        }

        for (DataTableRowSort sort : query.sorts()) {
            if (!isSortName(sort.column(), groupColumns, measures)) {
                throw newRequestInvalidException(
                    "Sort '%s' names neither a group column nor a measure".formatted(
                        AppInvocationTexts.toName(sort.column())));
            }
        }

        ZoneId timeZone = toTimeZone(query.timeZone());

        try {
            return new DataTableRowSummary(groupColumns, measures, query.sorts(), query.limit(), timeZone);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newRequestInvalidException(illegalArgumentException);
        }
    }

    private static List<DataTableRowSort> toSorts(
        TableCall tableCall, AppDataTableColumnNames columnNames, @Nullable List<DataTableRowSort> sorts) {

        List<DataTableRowSort> resolvedSorts = new ArrayList<>();

        if (sorts != null) {
            for (DataTableRowSort sort : sorts) {
                if (sort == null) {
                    throw newRequestInvalidException("A sort must not be null");
                }

                String columnName = resolveColumnName(columnNames, sort.column());

                if (tableCall.isLinkColumn(columnName)) {
                    throw newRequestInvalidException(
                        "Rows cannot be sorted by '%s', because it is a link.".formatted(columnName));
                }

                resolvedSorts.add(new DataTableRowSort(columnName, sort.direction()));
            }
        }

        return resolvedSorts;
    }

    private static ZoneId toTimeZone(@Nullable String timeZone) {
        Set<String> availableZoneIds = ZoneId.getAvailableZoneIds();

        if (timeZone != null && availableZoneIds.contains(timeZone)) {
            return ZoneId.of(timeZone);
        }

        if (timeZone != null) {
            log.info(
                "The time zone '{}' is unknown. The totals are grouped in UTC.", AppInvocationTexts.toName(timeZone));
        }

        return UTC;
    }

    private static Map<String, Object> toWritableValues(TableCall tableCall, @Nullable Map<String, Object> values) {
        if (values == null) {
            throw newRequestInvalidException("The values are missing");
        }

        TableReach tableReach = tableCall.tableReach();
        TableNeed need = tableReach.need();

        AppDataTableColumnNames writableColumnNames = new AppDataTableColumnNames(need.writableColumns());

        Map<String, Object> writableValues = new LinkedHashMap<>();

        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String columnName = writableColumnNames.fetchColumnName(entry.getKey());

            if (columnName == null) {
                throw newRequestInvalidException(
                    "The app may not write the column '%s'".formatted(AppInvocationTexts.toName(entry.getKey())));
            }

            Object value = entry.getValue();

            if (value != null && tableCall.isLinkColumn(columnName)) {
                value = AppLinkedRows.toLinkedRowId(value);

                if (value == null) {
                    throw newRequestInvalidException(
                        "The value of '%s' must be the id of a row or null.".formatted(columnName));
                }
            }

            if (tableCall.isFileColumn(columnName)) {
                value = toFileValue(tableCall, value);
            }

            writableValues.put(columnName, value);
        }

        return writableValues;
    }

    private void touchLastUsedDate(long userId, long appInstanceId) {
        try {
            appInstanceUsageService.touchLastUsedDate(userId, appInstanceId);
        } catch (RuntimeException runtimeException) {
            Class<?> exceptionClass = runtimeException.getClass();

            log.warn(
                "Failed to record the last use of app instance {}: {}", appInstanceId, exceptionClass.getName());
        }
    }

    private Map<String, Object> toWrittenRow(TableCall tableCall, DataTableRow writtenDataTableRow) {
        TableReach tableReach = tableCall.tableReach();
        List<String> linkColumns = tableCall.linkColumns();

        if (linkColumns.isEmpty() || !tableReach.allows(AppDataTableOperation.READ)) {
            return toRow(tableCall, writtenDataTableRow, getLinkedRows(tableCall, Set.of()));
        }

        String key = tableReach.key();

        DataTableRowService dataTableRowService = getAvailable(dataTableRowServiceProvider, key);

        DataTableRow dataTableRow = readRows(
            tableCall,
            () -> dataTableRowService.getRow(
                tableCall.dataTableId(), writtenDataTableRow.id(), linkColumns, tableCall.environmentId()));

        if (dataTableRow == null) {
            throw newRowNotFoundException(key, writtenDataTableRow.id());
        }

        List<Map<String, Object>> rows = toRows(tableCall, List.of(dataTableRow));

        return rows.getFirst();
    }

    private Map<String, Object> updateRow(TableCall tableCall, long rowId, Map<String, Object> rowValues) {
        TableReach tableReach = tableCall.tableReach();

        DataTableRowFacade dataTableRowFacade = getAvailable(dataTableRowFacadeProvider, tableReach.key());

        checkRowExists(tableCall, rowId);

        DataTableRow dataTableRow;

        try {
            dataTableRow = dataTableRowFacade.updateRow(
                tableCall.dataTableId(), rowId, rowValues, tableCall.environmentId());
        } catch (IllegalArgumentException illegalArgumentException) {
            checkRowExists(tableCall, rowId);

            throw illegalArgumentException;
        }

        Map<String, Object> row = toWrittenRow(tableCall, dataTableRow);

        checkRowExists(tableCall, rowId);

        return row;
    }

    private record TableCall(
        AppInstance appInstance, TableReach tableReach, @Nullable AppTableRows rows, @Nullable Long userId) {

        long dataTableId() {
            return tableReach.dataTableId();
        }

        long environmentId() {
            return appInstance.getEnvironmentId();
        }

        boolean isFileColumn(String columnName) {
            TableNeed need = tableReach.need();

            Map<String, ColumnType> columns = need.columns();

            return columns.get(columnName) == ColumnType.FILE;
        }

        boolean isLinkColumn(String columnName) {
            List<String> linkColumns = linkColumns();

            return linkColumns.contains(columnName);
        }

        long linkedDataTableId(String linkColumn) {
            Map<String, Long> linkedDataTableIds = tableReach.linkedDataTableIds();

            return Objects.requireNonNull(linkedDataTableIds.get(linkColumn));
        }

        List<String> linkColumns() {
            return AppLinkedRows.getLinkColumns(tableReach.need());
        }
    }
}
