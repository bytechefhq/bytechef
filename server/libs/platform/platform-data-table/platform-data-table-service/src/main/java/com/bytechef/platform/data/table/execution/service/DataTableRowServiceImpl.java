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

package com.bytechef.platform.data.table.execution.service;

import com.bytechef.commons.util.DateUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileColumn;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DateColumnValues;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.domain.NumberColumnValues;
import com.bytechef.platform.data.table.domain.ReservedColumns;
import com.bytechef.platform.data.table.execution.domain.CreateStrategy;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary;
import com.bytechef.platform.data.table.execution.domain.ExternalIdPatch;
import com.bytechef.platform.data.table.execution.domain.NewRow;
import com.bytechef.platform.data.table.execution.domain.UpsertResult;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import com.bytechef.platform.data.table.execution.exception.DataTableUnknownTimeZoneException;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import de.siegmar.fastcsv.reader.CsvReader;
import de.siegmar.fastcsv.reader.CsvRow;
import de.siegmar.fastcsv.writer.CsvWriter;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.RowMapperResultSetExtractor;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
public class DataTableRowServiceImpl implements DataTableRowService {

    private static final Logger log = LoggerFactory.getLogger(DataTableRowServiceImpl.class);

    static final int MAX_ARRAY_PARAMETER_LENGTH = 50_000;

    private static final int MAX_EXTERNAL_ID_LENGTH = 255;

    private static final int NO_TIMEOUT = 0;

    private static final TimeZone UTC_TIME_ZONE = TimeZone.getTimeZone(ZoneOffset.UTC);

    private static final String LINK_EXTERNAL_ID_SUFFIX = ".externalId";

    private static final Pattern LINK_CONSTRAINT_PATTERN =
        Pattern.compile("fk_dt_link_(\\d+)", Pattern.CASE_INSENSITIVE);

    private static final Set<String> FOREIGN_KEY_VIOLATION_SQL_STATES = Set.of("23001", "23503", "23506");

    private static final Set<String> UNKNOWN_TIME_ZONE_SQL_STATES = Set.of("22023", "90008");

    private static final Set<DataTableRowFilter.Operation> FILE_FILTER_OPERATIONS = EnumSet.of(
        DataTableRowFilter.Operation.EMPTY, DataTableRowFilter.Operation.NOT_EMPTY);

    private static final Set<DataTableRowFilter.Operation> LINK_FILTER_OPERATIONS = EnumSet.of(
        DataTableRowFilter.Operation.EQUALS, DataTableRowFilter.Operation.NOT_EQUALS,
        DataTableRowFilter.Operation.IN, DataTableRowFilter.Operation.EMPTY, DataTableRowFilter.Operation.NOT_EMPTY);

    private final ApplicationEventPublisher applicationEventPublisher;
    private final DataTableFileColumnRepository dataTableFileColumnRepository;
    private final DataTableFileService dataTableFileService;
    private final DataTableLinkColumnRepository dataTableLinkColumnRepository;
    private final DataTableRepository dataTableRepository;
    private final JdbcTemplate jdbcTemplate;

    private Boolean h2;

    @SuppressFBWarnings("EI")
    public DataTableRowServiceImpl(
        ApplicationEventPublisher applicationEventPublisher,
        DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileService dataTableFileService,
        DataTableLinkColumnRepository dataTableLinkColumnRepository, DataTableRepository dataTableRepository,
        JdbcTemplate jdbcTemplate) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.dataTableFileColumnRepository = dataTableFileColumnRepository;
        this.dataTableFileService = dataTableFileService;
        this.dataTableLinkColumnRepository = dataTableLinkColumnRepository;
        this.dataTableRepository = dataTableRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    @Transactional
    public boolean deleteRow(long dataTableId, long id, long environmentId) {
        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        List<String> columnNames = getNonIdColumnNames(columnSpecs);

        List<DataTableLinkColumn> targetingLinkColumns =
            dataTableLinkColumnRepository.findAllByTargetDataTableIdAndEnvironmentId(dataTableId, environmentId);

        List<BlockingLink> blockingLinks = loadBlockingLinks(
            targetingLinkColumns, physicalName, environmentId, id, null);
        List<ClearedLinks> clearedLinks =
            selectClearedLinks(targetingLinkColumns, physicalName, environmentId, id, null);

        DataTableRow deletedDataTableRow;

        try {
            if (isReturningSupported()) {
                deletedDataTableRow = deleteRowReturningValues(physicalName, columnNames, id);
            } else {
                deletedDataTableRow = deleteRowAfterReadingValues(physicalName, columnNames, id);
            }
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw toRowStillLinked(dataTableId, id, blockingLinks, dataIntegrityViolationException);
        }

        if (deletedDataTableRow == null) {
            return false;
        }

        markFilesDeleted(
            dataTableId, getFileIds(getFileColumnNames(columnSpecs), List.of(deletedDataTableRow)), environmentId);

        publishWebhookEvent(
            dataTableId, DataTableWebhookType.RECORD_DELETED,
            toRowsWithFiles(dataTableId, columnSpecs, List.of(deletedDataTableRow), DataTableRowConditions.matchAll(),
                environmentId),
            environmentId);
        publishClearedLinkEvents(clearedLinks, environmentId);

        return true;
    }

    @Override
    @Transactional
    public List<DataTableRow> deleteAllRows(long dataTableId, long environmentId) {
        return deleteMatchingRows(dataTableId, DataTableRowConditions.matchAll(), environmentId);
    }

    @Override
    @Transactional
    public List<DataTableRow> deleteRows(long dataTableId, DataTableRowConditions conditions, long environmentId) {
        Objects.requireNonNull(conditions, "conditions");

        conditions.requireAtLeastOneCondition();

        return deleteMatchingRows(dataTableId, conditions, environmentId);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<DataTableRow> deleteMatchingRows(
        long dataTableId, DataTableRowConditions conditions, long environmentId) {

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        List<String> columnNames = getNonIdColumnNames(columnSpecs);

        WhereClause whereClause = buildWhereClause(columnSpecs, conditions);

        String tableName = escapeIdentifier(physicalName);

        List<DataTableLinkColumn> targetingLinkColumns =
            dataTableLinkColumnRepository.findAllByTargetDataTableIdAndEnvironmentId(dataTableId, environmentId);

        List<BlockingLink> blockingLinks = loadBlockingLinks(
            targetingLinkColumns, physicalName, environmentId, null, whereClause);
        List<ClearedLinks> clearedLinks = selectClearedLinks(
            targetingLinkColumns, physicalName, environmentId, null, whereClause);

        List<DataTableRow> deletedDataTableRows;

        try {
            if (isReturningSupported()) {
                String sql = "DELETE FROM " + tableName + whereClause.sql() + " RETURNING " +
                    buildSelectColumns(columnNames);

                deletedDataTableRows = jdbcTemplate.query(
                    sql,
                    preparedStatement -> setFilterParameters(preparedStatement, 1, whereClause.filterParameters()),
                    (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));
            } else {
                deletedDataTableRows = selectRowsForUpdate(tableName, columnNames, whereClause);

                List<Long> ids = deletedDataTableRows.stream()
                    .map(DataTableRow::id)
                    .toList();

                if (!ids.isEmpty()) {
                    jdbcTemplate.update(
                        "DELETE FROM " + tableName + " WHERE " + buildAnyCondition("\"id\"", ids.size()),
                        (PreparedStatementSetter) preparedStatement -> setIds(preparedStatement, 1, ids));
                }
            }
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw toRowStillLinked(dataTableId, null, blockingLinks, dataIntegrityViolationException);
        }

        markFilesDeleted(
            dataTableId, getFileIds(getFileColumnNames(columnSpecs), deletedDataTableRows), environmentId);

        List<DataTableRow> sortedDataTableRows = toRowsWithFiles(
            dataTableId, columnSpecs, sortById(deletedDataTableRows), DataTableRowConditions.matchAll(), environmentId);

        publishWebhookEvent(dataTableId, DataTableWebhookType.RECORD_DELETED, sortedDataTableRows, environmentId);
        publishClearedLinkEvents(clearedLinks, environmentId);

        return sortedDataTableRows;
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public @Nullable DataTableRow getRow(long dataTableId, long id, long environmentId) {
        return getRow(dataTableId, id, List.of(), environmentId);
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public @Nullable DataTableRow getRow(long dataTableId, long id, List<String> expand, long environmentId) {
        Objects.requireNonNull(expand, "expand");

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        Map<String, LinkSpec> expandLinkSpecs = resolveExpandLinkSpecs(columnSpecs, expand);

        DataTableRow dataTableRow = selectRow(physicalName, getNonIdColumnNames(columnSpecs), id);

        if (dataTableRow == null) {
            return null;
        }

        List<DataTableRow> dataTableRows = expandLinks(
            toRowsWithFiles(dataTableId, columnSpecs, List.of(dataTableRow), DataTableRowConditions.matchAll(),
                environmentId),
            expandLinkSpecs, environmentId);

        return dataTableRows.getFirst();
    }

    @Override
    public String exportCsv(long dataTableId, long environmentId) {
        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);
        List<String> columnNames = columnSpecs.stream()
            .map(ColumnSpec::name)
            .filter(n -> !"id".equalsIgnoreCase(n))
            .toList();

        List<String> headerNames = new ArrayList<>();

        for (String columnName : columnNames) {
            headerNames.add(columnName);

            if (isLinkColumn(columnSpecs, columnName)) {
                headerNames.add(columnName + LINK_EXTERNAL_ID_SUFFIX);
            }
        }

        StringWriter stringWriter = new StringWriter();

        CsvWriter csvWriter = CsvWriter.builder()
            .build(stringWriter);

        // Header
        csvWriter.writeRow(headerNames);

        List<DataTableRow> dataTableRows = listRows(dataTableId, Integer.MAX_VALUE, 0, environmentId);

        Map<String, Map<Long, String>> targetExternalIds = selectLinkTargetExternalIds(
            columnSpecs, dataTableRows, environmentId);

        for (DataTableRow dataTableRow : dataTableRows) {
            List<String> curValues = new ArrayList<>();

            for (String columnName : columnNames) {
                Map<String, Object> values = dataTableRow.values();

                Object value = ReservedColumns.EXTERNAL_ID.equalsIgnoreCase(columnName)
                    ? dataTableRow.externalId() : values.get(columnName);

                curValues.add(toCsvValue(value));

                if (isLinkColumn(columnSpecs, columnName)) {
                    Map<Long, String> externalIdsByRowId = targetExternalIds.get(columnName);

                    curValues.add(
                        value instanceof Number number ? toCsvValue(externalIdsByRowId.get(number.longValue())) : "");
                }
            }

            csvWriter.writeRow(curValues);
        }

        try {
            csvWriter.close();
        } catch (IOException exception) {
            if (log.isTraceEnabled()) {
                log.trace(exception.getMessage());
            }
        }

        return stringWriter.toString();
    }

    @Override
    @Transactional
    public int importCsv(long dataTableId, String csv, long environmentId) {
        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        if (csv == null) {
            return 0;
        }

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        CsvReader.CsvReaderBuilder csvReaderBuilder = CsvReader.builder();

        List<DataTableRow> insertedDataTableRows = new ArrayList<>();

        try (CsvReader csvReader = csvReaderBuilder.build(new StringReader(csv))) {
            List<String> headers = null;
            List<String> mappedColumnNames = null;
            List<Boolean> externalIdHeaderFlags = null;
            Set<String> externalIdLinkColumnNames = new HashSet<>();
            List<Map<String, Object>> parsedValues = new ArrayList<>();
            List<@Nullable String> parsedExternalIds = new ArrayList<>();
            List<Long> parsedLineNumbers = new ArrayList<>();

            for (CsvRow csvRow : csvReader) {
                List<String> fields = csvRow.getFields();

                Stream<String> fieldStream = fields.stream();

                if (headers == null) {
                    headers = fieldStream.map(s -> s == null ? "" : s.trim())
                        .toList();

                    // Build mapping from file index -> actual column name (skip unknown and id)
                    mappedColumnNames = new ArrayList<>(headers.size());
                    externalIdHeaderFlags = new ArrayList<>(headers.size());

                    for (String header : headers) {
                        if (header.equalsIgnoreCase("id")) {
                            mappedColumnNames.add(null);
                            externalIdHeaderFlags.add(false);

                            continue;
                        }

                        String columnName = getCsvColumnName(columnSpecs, header);
                        boolean externalIdHeader = false;

                        if (columnName == null && header.toLowerCase(Locale.ROOT)
                            .endsWith(LINK_EXTERNAL_ID_SUFFIX.toLowerCase(Locale.ROOT))) {

                            String linkColumnName =
                                header.substring(0, header.length() - LINK_EXTERNAL_ID_SUFFIX.length());

                            Optional<ColumnSpec> linkColumnSpecOptional = findColumnSpec(columnSpecs, linkColumnName);

                            if (linkColumnSpecOptional.isPresent() && linkColumnSpecOptional.get()
                                .type() == ColumnType.LINK) {

                                columnName = linkColumnSpecOptional.get()
                                    .name();
                                externalIdHeader = true;
                            }
                        }

                        if (externalIdHeader) {
                            externalIdLinkColumnNames.add(columnName);
                        }

                        mappedColumnNames.add(columnName);
                        externalIdHeaderFlags.add(externalIdHeader);
                    }

                    if (mappedColumnNames.stream()
                        .allMatch(Objects::isNull)) {

                        List<String> tableColumnNames = getUserColumnNames(columnSpecs);

                        throw new IllegalArgumentException(
                            "CSV header %s matches no column of data table %d; its columns are %s; no row was imported"
                                .formatted(headers, dataTableId, tableColumnNames));
                    }

                    continue;
                }

                if (fieldStream.allMatch(field -> field == null || field.isBlank())) {
                    continue;
                }

                Map<String, Object> values = new HashMap<>();
                Map<String, Object> externalIdLinkValues = new HashMap<>();

                int limit = Math.min(mappedColumnNames.size(), fields.size());

                for (int col = 0; col < limit; col++) {
                    String curColumnName = mappedColumnNames.get(col);

                    if (curColumnName == null) {
                        continue;
                    }

                    String field = fields.get(col);

                    if (externalIdHeaderFlags.get(col)) {
                        externalIdLinkValues.put(
                            curColumnName,
                            (field == null || field.isBlank()) ? null : Map.of("externalId", field.trim()));
                    } else {
                        values.put(curColumnName, (field == null || field.isEmpty()) ? null : field);
                    }
                }

                for (String externalIdLinkColumnName : externalIdLinkColumnNames) {
                    values.put(externalIdLinkColumnName, externalIdLinkValues.get(externalIdLinkColumnName));
                }

                parsedValues.add(values);
                parsedExternalIds.add(toExternalId(values.remove(ReservedColumns.EXTERNAL_ID)));
                parsedLineNumbers.add(csvRow.getOriginalLineNumber());
            }

            List<Map<String, Object>> resolvedValues = resolveLinkValues(
                columnSpecs, parsedValues, environmentId,
                (index, message) -> "CSV line %d: %s; no row was imported".formatted(
                    parsedLineNumbers.get(index), message));

            insertedDataTableRows.addAll(
                toRowsWithFiles(
                    dataTableId, columnSpecs,
                    insertCsvRows(
                        dataTableId, physicalName, columnSpecs, resolvedValues, parsedExternalIds,
                        parsedLineNumbers, environmentId),
                    DataTableRowConditions.matchAll(), environmentId));
        } catch (IOException exception) {
            throw new RuntimeException("Failed to import CSV", exception);
        }

        publishWebhookEvent(dataTableId, DataTableWebhookType.RECORD_CREATED, insertedDataTableRows, environmentId);

        return insertedDataTableRows.size();
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    @Transactional
    public DataTableRow insertRow(long dataTableId, Map<String, Object> values, long environmentId) {
        return insertRow(dataTableId, values, null, environmentId);
    }

    @Override
    @Transactional
    public DataTableRow insertRow(
        long dataTableId, Map<String, Object> values, @Nullable String externalId, long environmentId) {

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        Set<String> ignoredColumnNames = new LinkedHashSet<>();

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        if (hasLinkToLookUp(columnSpecs, values)) {
            lockTable(physicalName);
        }

        DataTableRow insertedDataTableRow = insertRowWithoutEvent(
            dataTableId, physicalName, columnSpecs, resolveLinkValues(columnSpecs, values, environmentId),
            externalId, ValuePolicy.SINGLE_INSERT, ignoredColumnNames, environmentId);

        logIgnoredColumnNames(dataTableId, environmentId, ignoredColumnNames);

        List<DataTableRow> dataTableRows = toRowsWithFiles(
            dataTableId, columnSpecs, List.of(insertedDataTableRow), DataTableRowConditions.matchAll(), environmentId);

        publishWebhookEvent(dataTableId, DataTableWebhookType.RECORD_CREATED, dataTableRows, environmentId);

        return dataTableRows.getFirst();
    }

    @Override
    @Transactional
    public List<DataTableRow> insertRows(long dataTableId, List<Map<String, Object>> rowValues, long environmentId) {
        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);
        List<DataTableRow> insertedDataTableRows = new ArrayList<>();
        Set<String> ignoredColumnNames = new LinkedHashSet<>();

        List<Map<String, Object>> resolvedRowValues = resolveLinkValues(
            columnSpecs, rowValues, environmentId,
            (index, message) -> "Record %d: %s; no record was inserted".formatted(index + 1, message));

        for (int index = 0; index < resolvedRowValues.size(); index++) {
            try {
                insertedDataTableRows.add(
                    insertRowWithoutEvent(
                        dataTableId, physicalName, columnSpecs, resolvedRowValues.get(index), null,
                        ValuePolicy.WITHOUT_FILES, ignoredColumnNames, environmentId));
            } catch (DataTableException dataTableException) {
                throw new DataTableException(
                    "Record %d: %s; no record was inserted".formatted(index + 1, dataTableException.getMessage()),
                    dataTableException, dataTableException.getErrorType());
            } catch (IllegalArgumentException exception) {
                IllegalArgumentException illegalArgumentException = new IllegalArgumentException(
                    "Record %d: %s; no record was inserted".formatted(index + 1, exception.getMessage()));

                illegalArgumentException.addSuppressed(exception);

                throw illegalArgumentException;
            } catch (DataIntegrityViolationException dataIntegrityViolationException) {
                throw withRowPosition("Record " + (index + 1), "no record was inserted",
                    dataIntegrityViolationException);
            }
        }

        logIgnoredColumnNames(dataTableId, environmentId, ignoredColumnNames);

        List<DataTableRow> dataTableRows = toRowsWithFiles(
            dataTableId, columnSpecs, insertedDataTableRows, DataTableRowConditions.matchAll(), environmentId);

        publishWebhookEvent(dataTableId, DataTableWebhookType.RECORD_CREATED, dataTableRows, environmentId);

        return dataTableRows;
    }

    @Override
    @Transactional
    public List<DataTableRow> insertRows(
        long dataTableId, List<NewRow> newRows, CreateStrategy createStrategy, long environmentId) {

        Objects.requireNonNull(createStrategy, "createStrategy");

        if (createStrategy == CreateStrategy.UPSERT && newRows.stream()
            .anyMatch(DataTableRowServiceImpl::hasNoExternalId)) {

            throw new DataTableException(
                "Every row needs an external id under the UPSERT strategy",
                DataTableErrorType.ROW_EXTERNAL_ID_REQUIRED);
        }

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);
        List<UpsertResult> writtenUpsertResults = new ArrayList<>();
        Set<String> ignoredColumnNames = new LinkedHashSet<>();

        List<Map<String, Object>> resolvedRowValues = resolveLinkValues(
            columnSpecs, newRows.stream()
                .map(NewRow::values)
                .toList(),
            environmentId, (index, message) -> "Record %d: %s; no record was inserted".formatted(index + 1, message));

        for (int index = 0; index < newRows.size(); index++) {
            NewRow newRow = newRows.get(index);
            Map<String, Object> resolvedValues = resolvedRowValues.get(index);

            try {
                if (createStrategy == CreateStrategy.UPSERT) {
                    writtenUpsertResults.add(
                        upsertRowWithoutEvent(
                            dataTableId, physicalName, columnSpecs, newRow.externalId(), resolvedValues,
                            ignoredColumnNames, environmentId));
                } else {
                    DataTableRow dataTableRow = insertRowWithoutEvent(
                        dataTableId, physicalName, columnSpecs, resolvedValues, newRow.externalId(),
                        ValuePolicy.WITHOUT_FILES, ignoredColumnNames, environmentId);

                    writtenUpsertResults.add(new UpsertResult(dataTableRow, true));
                }
            } catch (DataTableException dataTableException) {
                throw new DataTableException(
                    "Record %d: %s; no record was inserted".formatted(index + 1, dataTableException.getMessage()),
                    dataTableException, dataTableException.getErrorType());
            } catch (IllegalArgumentException exception) {
                IllegalArgumentException illegalArgumentException = new IllegalArgumentException(
                    "Record %d: %s; no record was inserted".formatted(index + 1, exception.getMessage()));

                illegalArgumentException.addSuppressed(exception);

                throw illegalArgumentException;
            } catch (DataIntegrityViolationException dataIntegrityViolationException) {
                throw withRowPosition(
                    "Record " + (index + 1), "no record was inserted", dataIntegrityViolationException);
            }
        }

        logIgnoredColumnNames(dataTableId, environmentId, ignoredColumnNames);

        List<UpsertResult> upsertResults = clearFiles(
            dataTableId, physicalName, columnSpecs, writtenUpsertResults, resolvedRowValues, environmentId);

        List<DataTableRow> dataTableRows = toRowsWithFiles(
            dataTableId, columnSpecs, upsertResults.stream()
                .map(UpsertResult::row)
                .toList(),
            DataTableRowConditions.matchAll(), environmentId);

        List<DataTableRow> createdDataTableRows = new ArrayList<>();
        List<DataTableRow> updatedDataTableRows = new ArrayList<>();

        for (int index = 0; index < dataTableRows.size(); index++) {
            UpsertResult upsertResult = upsertResults.get(index);

            if (upsertResult.created()) {
                createdDataTableRows.add(dataTableRows.get(index));
            } else {
                updatedDataTableRows.add(dataTableRows.get(index));
            }
        }

        publishWebhookEvent(dataTableId, DataTableWebhookType.RECORD_CREATED, createdDataTableRows, environmentId);
        publishWebhookEvent(dataTableId, DataTableWebhookType.RECORD_UPDATED, updatedDataTableRows, environmentId);

        return dataTableRows;
    }

    private static DataIntegrityViolationException withRowPosition(
        String rowPosition, String outcome, DataIntegrityViolationException dataIntegrityViolationException) {

        Throwable mostSpecificCause = dataIntegrityViolationException.getMostSpecificCause();

        String message = mostSpecificCause.getMessage();

        if (message == null || message.isBlank()) {
            Class<? extends Throwable> mostSpecificCauseClass = mostSpecificCause.getClass();

            message = mostSpecificCauseClass.getSimpleName();
        }

        String firstLine = message.lines()
            .findFirst()
            .orElse(message)
            .strip();

        DataIntegrityViolationException positionedDataIntegrityViolationException = new DataIntegrityViolationException(
            "%s: %s; %s".formatted(rowPosition, firstLine, outcome));

        positionedDataIntegrityViolationException.addSuppressed(dataIntegrityViolationException);

        return positionedDataIntegrityViolationException;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private DataTableRow insertRowWithoutEvent(
        long dataTableId, String physicalName, List<ColumnSpec> columnSpecs, Map<String, Object> values,
        @Nullable String externalId, ValuePolicy valuePolicy, Set<String> ignoredColumnNames, long environmentId) {

        List<String> allColumnNames = getColumnNames(columnSpecs);

        List<ColumnValue> givenColumnValues = new ArrayList<>(
            getColumnValues(columnSpecs, values, valuePolicy, ignoredColumnNames));

        if (externalId != null) {
            givenColumnValues.add(toExternalIdColumnValue(dataTableId, columnSpecs, externalId));
        }

        if (hasUpload(givenColumnValues)) {
            lockTable(physicalName);
        }

        List<ColumnValue> columnValues = claimUploads(dataTableId, columnSpecs, givenColumnValues, environmentId);

        String columnsClause = columnValues.stream()
            .map(columnValue -> {
                ColumnSpec columnSpec = columnValue.columnSpec();

                return escapeIdentifier(columnSpec.name());
            })
            .collect(Collectors.joining(", "));

        String valuesClause = columnValues.isEmpty()
            ? " DEFAULT VALUES"
            : (" (" + columnsClause + ") VALUES (" + buildPlaceholders(columnValues.size()) + ")");

        PreparedStatementSetter preparedStatementSetter =
            preparedStatement -> setColumnValues(preparedStatement, 1, columnValues);

        DataTableRow result;

        try {
            if (isReturningSupported()) {
                result = insertRowReturningValues(
                    physicalName, valuesClause, allColumnNames, preparedStatementSetter);
            } else {
                result = insertRowAfterInserting(
                    physicalName, valuesClause, getNonIdColumnNames(columnSpecs), preparedStatementSetter);
            }
        } catch (DuplicateKeyException duplicateKeyException) {
            throw toExternalIdConflict(externalId, duplicateKeyException);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw toLinkedRowNotFound(dataTableId, columnSpecs, values, dataIntegrityViolationException);
        }

        if (result == null) {
            throw new IllegalStateException("Failed to insert row");
        }

        return result;
    }

    @Override
    public List<DataTableRow> listRows(long dataTableId, int limit, int offset, long environmentId) {
        return findRows(dataTableId, DataTableRowConditions.matchAll(), List.of(), limit, offset, environmentId);
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public List<DataTableRow> findRows(
        long dataTableId, DataTableRowConditions conditions, List<DataTableRowSort> sorts, int limit,
        int offset, long environmentId) {

        return findRows(dataTableId, conditions, sorts, limit, offset, List.of(), environmentId);
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public List<DataTableRow> findRows(
        long dataTableId, DataTableRowConditions conditions, List<DataTableRowSort> sorts, int limit,
        int offset, Duration timeout, long environmentId) {

        return findRows(
            dataTableId, conditions, sorts, limit, offset, List.of(), toTimeoutSeconds(timeout), environmentId);
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public List<DataTableRow> findRows(
        long dataTableId, DataTableRowConditions conditions, List<DataTableRowSort> sorts, int limit,
        int offset, List<String> expand, long environmentId) {

        return findRows(dataTableId, conditions, sorts, limit, offset, expand, NO_TIMEOUT, environmentId);
    }

    @Override
    public long countRows(long dataTableId, DataTableRowConditions conditions, long environmentId) {
        return countRows(dataTableId, conditions, NO_TIMEOUT, environmentId);
    }

    @Override
    public long countRows(
        long dataTableId, DataTableRowConditions conditions, Duration timeout, long environmentId) {

        return countRows(dataTableId, conditions, toTimeoutSeconds(timeout), environmentId);
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public DataTableRowGroups summarizeRows(
        long dataTableId, DataTableRowConditions conditions, DataTableRowSummary summary, Duration timeout,
        long environmentId) {

        Objects.requireNonNull(conditions, "conditions");
        Objects.requireNonNull(summary, "summary");

        int timeoutSeconds = toTimeoutSeconds(timeout);

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        DataTableSummaryQuery summaryQuery = new DataTableSummaryQuery(
            columnSpecs, summary, isH2(), this::escapeIdentifier,
            linkSpec -> getLinkedTable(linkSpec, environmentId));
        WhereClause whereClause = buildWhereClause(columnSpecs, conditions);

        List<String> zoneParameters = summaryQuery.zoneParameters();

        try {
            List<DataTableRowGroups.Group> groups = jdbcTemplate.execute(
                summaryQuery.toSql(escapeIdentifier(physicalName), whereClause.sql()),
                (PreparedStatementCallback<List<DataTableRowGroups.Group>>) preparedStatement -> {
                    preparedStatement.setQueryTimeout(timeoutSeconds);

                    try (QueryTimeoutReset ignored = () -> preparedStatement.setQueryTimeout(NO_TIMEOUT)) {
                        int index = 1;

                        for (String zoneParameter : zoneParameters) {
                            preparedStatement.setString(index++, zoneParameter);
                        }

                        index = setFilterParameters(preparedStatement, index, whereClause.filterParameters());

                        preparedStatement.setInt(index, summary.limit() + 1);

                        return readGroups(preparedStatement, summaryQuery);
                    }
                });

            return summaryQuery.toDataTableRowGroups(Objects.requireNonNull(groups));
        } catch (DataAccessException dataAccessException) {
            if (!zoneParameters.isEmpty() && isUnknownTimeZone(dataAccessException)) {
                throw new DataTableUnknownTimeZoneException(summary.timeZone(), dataAccessException);
            }

            throw dataAccessException;
        }
    }

    @Override
    public Optional<DataTableRow> fetchRowByExternalId(long dataTableId, String externalId, long environmentId) {
        Assert.hasText(externalId, "externalId must not be empty");

        List<DataTableRow> dataTableRows = findRows(
            dataTableId, externalIdConditions(externalId), List.of(), 1, 0, environmentId);

        return dataTableRows.stream()
            .findFirst();
    }

    @Override
    @Transactional
    public DataTableRow updateRow(long dataTableId, long id, Map<String, Object> values, long environmentId) {
        return updateRow(dataTableId, id, values, null, environmentId);
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    @Transactional
    public DataTableRow updateRow(
        long dataTableId, long id, Map<String, Object> values, @Nullable ExternalIdPatch externalIdPatch,
        long environmentId) {

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        List<String> allColumnNames = getColumnNames(columnSpecs);

        Set<String> ignoredColumnNames = new LinkedHashSet<>();

        if (hasLinkToLookUp(columnSpecs, values)) {
            lockTable(physicalName);
        }

        Map<String, Object> resolvedValues = resolveLinkValues(columnSpecs, values, environmentId);

        List<ColumnValue> givenColumnValues = new ArrayList<>(
            getColumnValues(columnSpecs, resolvedValues, ValuePolicy.SINGLE_UPDATE, ignoredColumnNames));

        if (externalIdPatch != null) {
            givenColumnValues.add(toExternalIdColumnValue(dataTableId, columnSpecs, externalIdPatch.externalId()));
        }

        logIgnoredColumnNames(dataTableId, environmentId, ignoredColumnNames);

        if (givenColumnValues.isEmpty()) {
            DataTableRow dataTableRow = selectRow(physicalName, getNonIdColumnNames(columnSpecs), id);

            if (dataTableRow == null) {
                throw new IllegalArgumentException("Row not found: id=" + id);
            }

            List<DataTableRow> unchangedDataTableRows = toRowsWithFiles(
                dataTableId, columnSpecs, List.of(dataTableRow), DataTableRowConditions.matchAll(), environmentId);

            return unchangedDataTableRows.getFirst();
        }

        Map<String, Object> currentFileIds = lockFileCells(physicalName, givenColumnValues, id);

        checkKeptFiles(givenColumnValues, currentFileIds);

        List<ColumnValue> columnValues = claimUploads(dataTableId, columnSpecs, givenColumnValues, environmentId);

        String setClause = buildSetClause(columnValues);

        PreparedStatementSetter preparedStatementSetter = preparedStatement -> {
            int index = setColumnValues(preparedStatement, 1, columnValues);

            preparedStatement.setLong(index, id);
        };

        DataTableRow updatedDataTableRow;

        try {
            if (isReturningSupported()) {
                updatedDataTableRow = updateRowReturningValues(
                    physicalName, setClause, allColumnNames, preparedStatementSetter);
            } else {
                updatedDataTableRow = updateRowAfterUpdating(
                    physicalName, setClause, getNonIdColumnNames(columnSpecs), id, preparedStatementSetter);
            }
        } catch (DuplicateKeyException duplicateKeyException) {
            throw toExternalIdConflict(
                externalIdPatch == null ? null : externalIdPatch.externalId(), duplicateKeyException);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw toLinkedRowNotFound(dataTableId, columnSpecs, resolvedValues, dataIntegrityViolationException);
        }

        if (updatedDataTableRow == null) {
            throw new IllegalArgumentException("Row not found: id=" + id);
        }

        markFilesDeleted(dataTableId, getReplacedFileIds(columnValues, currentFileIds), environmentId);

        List<DataTableRow> updatedDataTableRows = toRowsWithFiles(
            dataTableId, columnSpecs, List.of(updatedDataTableRow), DataTableRowConditions.matchAll(), environmentId);

        publishWebhookEvent(dataTableId, DataTableWebhookType.RECORD_UPDATED, updatedDataTableRows, environmentId);

        return updatedDataTableRows.getFirst();
    }

    @Override
    @Transactional
    public UpsertResult upsertRow(
        long dataTableId, String externalId, Map<String, Object> values, long environmentId) {

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        Set<String> ignoredColumnNames = new LinkedHashSet<>();

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        Map<String, Object> resolvedValues = resolveLinkValues(columnSpecs, values, environmentId);

        UpsertResult writtenUpsertResult = upsertRowWithoutEvent(
            dataTableId, physicalName, columnSpecs, externalId, resolvedValues, ignoredColumnNames, environmentId);

        logIgnoredColumnNames(dataTableId, environmentId, ignoredColumnNames);

        List<UpsertResult> upsertResults = clearFiles(
            dataTableId, physicalName, columnSpecs, List.of(writtenUpsertResult), List.of(resolvedValues),
            environmentId);

        UpsertResult upsertResult = upsertResults.getFirst();

        List<DataTableRow> dataTableRows = toRowsWithFiles(
            dataTableId, columnSpecs, List.of(upsertResult.row()), DataTableRowConditions.matchAll(), environmentId);

        publishWebhookEvent(
            dataTableId,
            upsertResult.created() ? DataTableWebhookType.RECORD_CREATED : DataTableWebhookType.RECORD_UPDATED,
            dataTableRows, environmentId);

        return new UpsertResult(dataTableRows.getFirst(), upsertResult.created());
    }

    private UpsertResult upsertRowWithoutEvent(
        long dataTableId, String physicalName, List<ColumnSpec> columnSpecs, @Nullable String externalId,
        Map<String, Object> values, Set<String> ignoredColumnNames, long environmentId) {

        try {
            return upsertRowStatement(
                dataTableId, physicalName, columnSpecs, externalId, values, ignoredColumnNames, environmentId);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw toLinkedRowNotFound(dataTableId, columnSpecs, values, dataIntegrityViolationException);
        }
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private UpsertResult upsertRowStatement(
        long dataTableId, String physicalName, List<ColumnSpec> columnSpecs, @Nullable String externalId,
        Map<String, Object> values, Set<String> ignoredColumnNames, long environmentId) {

        if (externalId == null || externalId.isBlank()) {
            throw new DataTableException(
                "An upsert needs an external id", DataTableErrorType.ROW_EXTERNAL_ID_REQUIRED);
        }

        ColumnValue externalIdColumnValue = toExternalIdColumnValue(dataTableId, columnSpecs, externalId);

        List<ColumnValue> givenColumnValues = getColumnValues(
            columnSpecs, values, ValuePolicy.WITHOUT_FILES, ignoredColumnNames);

        List<ColumnValue> columnValues = givenColumnValues.stream()
            .filter(columnValue -> !isFileColumn(columnValue.columnSpec()))
            .toList();

        List<String> columnNames = getNonIdColumnNames(columnSpecs);

        if (!isReturningSupported()) {
            Optional<DataTableRow> existingDataTableRow = selectRows(
                physicalName, columnSpecs, externalIdConditions(externalId), List.of(), 1, 0, NO_TIMEOUT).stream()
                    .findFirst();

            if (existingDataTableRow.isEmpty()) {
                return new UpsertResult(
                    insertRowWithoutEvent(
                        dataTableId, physicalName, columnSpecs, values, externalId, ValuePolicy.WITHOUT_FILES,
                        ignoredColumnNames, environmentId),
                    true);
            }

            DataTableRow dataTableRow = existingDataTableRow.get();

            if (columnValues.isEmpty()) {
                return new UpsertResult(dataTableRow, false);
            }

            String setClause = buildSetClause(columnValues);

            DataTableRow updatedDataTableRow = updateRowAfterUpdating(
                physicalName, setClause, columnNames, dataTableRow.id(), preparedStatement -> {
                    int index = setColumnValues(preparedStatement, 1, columnValues);

                    preparedStatement.setLong(index, dataTableRow.id());
                });

            return new UpsertResult(Objects.requireNonNull(updatedDataTableRow, "updatedDataTableRow"), false);
        }

        List<ColumnValue> insertedColumnValues = new ArrayList<>();

        insertedColumnValues.add(externalIdColumnValue);
        insertedColumnValues.addAll(columnValues);

        String columnsClause = insertedColumnValues.stream()
            .map(columnValue -> {
                ColumnSpec columnSpec = columnValue.columnSpec();

                return escapeIdentifier(columnSpec.name());
            })
            .collect(Collectors.joining(", "));

        List<ColumnValue> updatedColumnValues = columnValues.isEmpty() ? List.of(externalIdColumnValue) : columnValues;

        String updateClause = updatedColumnValues.stream()
            .map(columnValue -> {
                ColumnSpec columnSpec = columnValue.columnSpec();

                String column = escapeIdentifier(columnSpec.name());

                return column + " = EXCLUDED." + column;
            })
            .collect(Collectors.joining(", "));

        String sql = "INSERT INTO " + escapeIdentifier(physicalName) + " (" + columnsClause + ") VALUES (" +
            buildPlaceholders(insertedColumnValues.size()) + ") ON CONFLICT (" +
            escapeIdentifier(ReservedColumns.EXTERNAL_ID) + ") DO UPDATE SET " + updateClause + " RETURNING " +
            buildSelectColumns(columnNames) + ", (xmax = 0) AS \"created\"";

        UpsertResult upsertResult = jdbcTemplate.query(
            sql, preparedStatement -> setColumnValues(preparedStatement, 1, insertedColumnValues), resultSet -> {
                if (!resultSet.next()) {
                    return null;
                }

                return new UpsertResult(toDataTableRow(resultSet, columnNames), resultSet.getBoolean("created"));
            });

        return Objects.requireNonNull(upsertResult, "upsertResult");
    }

    @Override
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    @Transactional
    public List<DataTableRow> updateRows(
        long dataTableId, DataTableRowConditions conditions, Map<String, Object> values, long environmentId) {

        Objects.requireNonNull(conditions, "conditions");

        conditions.requireAtLeastOneCondition();

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        WhereClause whereClause = buildWhereClause(columnSpecs, conditions);

        Map<String, Object> resolvedValues = resolveLinkValues(columnSpecs, values, environmentId);

        List<ColumnValue> columnValues = getColumnValues(
            columnSpecs, resolvedValues, ValuePolicy.BULK_UPDATE, Set.of());

        if (columnValues.isEmpty()) {
            throw new IllegalArgumentException("Updating rows requires a value for at least one column");
        }

        String tableName = escapeIdentifier(physicalName);
        String setClause = buildSetClause(columnValues);

        try {
            return updateMatchingRows(
                dataTableId, tableName, setClause, columnSpecs, whereClause, columnValues, environmentId);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw toLinkedRowNotFound(dataTableId, columnSpecs, resolvedValues, dataIntegrityViolationException);
        }
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<DataTableRow> updateMatchingRows(
        long dataTableId, String tableName, String setClause, List<ColumnSpec> columnSpecs, WhereClause whereClause,
        List<ColumnValue> columnValues, long environmentId) {

        List<String> columnNames = getNonIdColumnNames(columnSpecs);

        List<DataTableRow> updatedDataTableRows;

        if (isReturningSupported()) {
            String sql = "UPDATE " + tableName + " SET " + setClause + whereClause.sql() + " RETURNING " +
                buildSelectColumns(columnNames);

            updatedDataTableRows = jdbcTemplate.query(sql, preparedStatement -> {
                int index = setColumnValues(preparedStatement, 1, columnValues);

                setFilterParameters(preparedStatement, index, whereClause.filterParameters());
            }, (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));
        } else {
            List<Long> ids = selectRowsForUpdate(tableName, columnNames, whereClause).stream()
                .map(DataTableRow::id)
                .toList();

            if (ids.isEmpty()) {
                return List.of();
            }

            String idsClause = " WHERE " + buildAnyCondition("\"id\"", ids.size());

            jdbcTemplate.update("UPDATE " + tableName + " SET " + setClause + idsClause,
                (PreparedStatementSetter) preparedStatement -> {
                    int index = setColumnValues(preparedStatement, 1, columnValues);

                    setIds(preparedStatement, index, ids);
                });

            updatedDataTableRows = jdbcTemplate.query(
                "SELECT " + buildSelectColumns(columnNames) + " FROM " + tableName + idsClause,
                preparedStatement -> setIds(preparedStatement, 1, ids),
                (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));
        }

        List<DataTableRow> sortedDataTableRows = toRowsWithFiles(
            dataTableId, columnSpecs, sortById(updatedDataTableRows), DataTableRowConditions.matchAll(), environmentId);

        publishWebhookEvent(dataTableId, DataTableWebhookType.RECORD_UPDATED, sortedDataTableRows, environmentId);

        return sortedDataTableRows;
    }

    private List<DataTableRow> insertCsvRows(
        long dataTableId, String physicalName, List<ColumnSpec> columnSpecs, List<Map<String, Object>> rowValues,
        List<@Nullable String> externalIds, List<Long> lineNumbers, long environmentId) {

        List<DataTableRow> insertedDataTableRows = new ArrayList<>();

        for (int index = 0; index < rowValues.size(); index++) {
            long lineNumber = lineNumbers.get(index);

            try {
                insertedDataTableRows.add(
                    insertRowWithoutEvent(
                        dataTableId, physicalName, columnSpecs, rowValues.get(index), externalIds.get(index),
                        ValuePolicy.WITHOUT_FILES, new HashSet<>(), environmentId));
            } catch (DataTableException dataTableException) {
                throw new DataTableException(
                    "CSV line %d: %s; no row was imported".formatted(lineNumber, dataTableException.getMessage()),
                    dataTableException, dataTableException.getErrorType());
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                    "CSV line %d: %s; no row was imported".formatted(lineNumber, exception.getMessage()), exception);
            } catch (DataIntegrityViolationException dataIntegrityViolationException) {
                throw withRowPosition(
                    "CSV line " + lineNumber, "no row was imported", dataIntegrityViolationException);
            }
        }

        return insertedDataTableRows;
    }

    private static boolean isLinkColumn(List<ColumnSpec> columnSpecs, String columnName) {
        return findColumnSpec(columnSpecs, columnName).filter(columnSpec -> columnSpec.type() == ColumnType.LINK)
            .isPresent();
    }

    private Map<String, Map<Long, String>> selectLinkTargetExternalIds(
        List<ColumnSpec> columnSpecs, List<DataTableRow> dataTableRows, long environmentId) {

        Map<String, Map<Long, String>> targetExternalIds = new HashMap<>();

        for (ColumnSpec columnSpec : columnSpecs) {
            if (columnSpec.type() != ColumnType.LINK) {
                continue;
            }

            Set<Long> targetRowIds = new LinkedHashSet<>();

            for (DataTableRow dataTableRow : dataTableRows) {
                if (dataTableRow.values()
                    .get(columnSpec.name()) instanceof Number number) {

                    targetRowIds.add(number.longValue());
                }
            }

            Map<Long, String> externalIdsByRowId = new HashMap<>();

            if (!targetRowIds.isEmpty()) {
                LinkSpec linkSpec = Objects.requireNonNull(columnSpec.link());

                String targetPhysicalName = DataTablePhysicalNameUtils.getPhysicalName(
                    environmentId, linkSpec.targetDataTableId());

                for (DataTableRow targetDataTableRow : selectRowsByIds(
                    targetPhysicalName, List.of(ReservedColumns.EXTERNAL_ID), new ArrayList<>(targetRowIds))) {

                    externalIdsByRowId.put(targetDataTableRow.id(), targetDataTableRow.externalId());
                }
            }

            targetExternalIds.put(columnSpec.name(), externalIdsByRowId);
        }

        return targetExternalIds;
    }

    private static String toCsvValue(@Nullable Object value) {
        if (value == null) {
            return "";
        }

        if (value instanceof Timestamp timestamp) {
            LocalDateTime localDateTime = LocalDateTime.ofInstant(timestamp.toInstant(), ZoneOffset.UTC);

            return localDateTime.toString();
        }

        if (value instanceof Map<?, ?> fileValue) {
            return String.valueOf(fileValue.get("name"));
        }

        return String.valueOf(value);
    }

    private String buildPlaceholders(int count) {
        return String.join(", ", Collections.nCopies(count, "?"));
    }

    private String buildSelectColumns(List<String> columnNames) {
        return "\"id\"" + (columnNames.isEmpty() ? "" : ", " + columnNames.stream()
            .map(this::escapeIdentifier)
            .collect(Collectors.joining(", ")));
    }

    private String buildSetClause(List<ColumnValue> columnValues) {
        return columnValues.stream()
            .map(columnValue -> {
                ColumnSpec columnSpec = columnValue.columnSpec();

                return escapeIdentifier(columnSpec.name()) + " = ?";
            })
            .collect(Collectors.joining(", "));
    }

    private WhereClause buildWhereClause(List<ColumnSpec> columnSpecs, DataTableRowConditions conditions) {
        List<FilterParameter> filterParameters = new ArrayList<>();

        String sql = conditions.isMatchAll()
            ? "" : " WHERE " + buildConditions(columnSpecs, conditions, filterParameters);

        return new WhereClause(sql, filterParameters);
    }

    private WhereClause buildWhereClause(
        List<ColumnSpec> columnSpecs, DataTableRowConditions conditions, List<Long> ids) {

        WhereClause idsWhereClause = buildIdsWhereClause(ids);

        if (conditions.isMatchAll()) {
            return idsWhereClause;
        }

        List<FilterParameter> filterParameters = new ArrayList<>();

        String sql = " WHERE (" + buildConditions(columnSpecs, conditions, filterParameters) + ") AND " +
            buildAnyCondition("\"id\"", ids.size());

        filterParameters.addAll(idsWhereClause.filterParameters());

        return new WhereClause(sql, filterParameters);
    }

    private String buildConditions(
        List<ColumnSpec> columnSpecs, DataTableRowConditions conditions, List<FilterParameter> filterParameters) {

        List<String> orConditions = new ArrayList<>();

        for (List<DataTableRowFilter> andFilters : conditions.groups()) {
            List<String> andConditions = new ArrayList<>();

            for (DataTableRowFilter filter : andFilters) {
                andConditions.add(
                    buildCondition(getColumnSpec(columnSpecs, filter.column()), filter, filterParameters));
            }

            orConditions.add("(" + String.join(" AND ", andConditions) + ")");
        }

        return String.join(" OR ", orConditions);
    }

    private List<ColumnValue> getColumnValues(
        List<ColumnSpec> columnSpecs, Map<String, Object> values, ValuePolicy valuePolicy,
        Set<String> ignoredColumnNames) {

        List<ColumnValue> columnValues = new ArrayList<>();
        List<String> unknownColumnNames = new ArrayList<>();
        Set<String> givenColumnNames = new HashSet<>();

        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String columnName = entry.getKey();
            Object value = entry.getValue();

            if ("id".equalsIgnoreCase(columnName)) {
                if (valuePolicy == ValuePolicy.BULK_UPDATE) {
                    throw new IllegalArgumentException(
                        "The id column cannot be updated; add a condition on id to select the rows to change");
                }

                continue;
            }

            if (ReservedColumns.EXTERNAL_ID.equalsIgnoreCase(columnName)) {
                if (valuePolicy == ValuePolicy.BULK_UPDATE) {
                    throw new IllegalArgumentException("The external_id column cannot be updated by conditions");
                }

                continue;
            }

            if (valuePolicy == ValuePolicy.BULK_UPDATE
                && (value == null || (value instanceof String string && string.isBlank()))) {
                throw new IllegalArgumentException(
                    ("Value for column '%s' is empty; updating rows by conditions does not clear columns, use " +
                        "Update Record to clear a column of a single record").formatted(columnName));
            }

            findColumnSpec(columnSpecs, columnName).ifPresentOrElse(
                columnSpec -> {
                    if (!givenColumnNames.add(columnSpec.name())) {
                        throw new IllegalArgumentException(
                            "Column '%s' is given more than once".formatted(columnSpec.name()));
                    }

                    Object columnValue = isFileColumn(columnSpec)
                        ? toFileCellValue(columnSpec, value, valuePolicy)
                        : coerceValueStrictly(columnSpec, value, true);

                    columnValues.add(new ColumnValue(columnSpec, columnValue));
                },
                () -> unknownColumnNames.add(columnName));
        }

        if (!unknownColumnNames.isEmpty()) {
            if (valuePolicy == ValuePolicy.BULK_UPDATE || columnValues.isEmpty()) {
                throw new IllegalArgumentException(
                    "Unknown column(s): %s; available columns: %s".formatted(
                        String.join(", ", unknownColumnNames), String.join(", ", getUserColumnNames(columnSpecs))));
            }

            ignoredColumnNames.addAll(unknownColumnNames);
        }

        return columnValues;
    }

    private static void logIgnoredColumnNames(long dataTableId, long environmentId, Set<String> ignoredColumnNames) {
        if (!ignoredColumnNames.isEmpty()) {
            log.warn(
                "Ignored values for unknown column(s) {} of data table {} in environment {}",
                String.join(", ", ignoredColumnNames), dataTableId, environmentId);
        }
    }

    private static List<String> getColumnNames(List<ColumnSpec> columnSpecs) {
        return columnSpecs.stream()
            .map(ColumnSpec::name)
            .toList();
    }

    private static List<String> getNonIdColumnNames(List<ColumnSpec> columnSpecs) {
        return columnSpecs.stream()
            .map(ColumnSpec::name)
            .filter(name -> !"id".equalsIgnoreCase(name))
            .toList();
    }

    private static List<String> getUserColumnNames(List<ColumnSpec> columnSpecs) {
        return columnSpecs.stream()
            .map(ColumnSpec::name)
            .filter(name -> !ReservedColumns.isReserved(name))
            .toList();
    }

    private static DataTableRowConditions externalIdConditions(String externalId) {
        return DataTableRowConditions.anyOf(
            List.of(
                List.of(
                    new DataTableRowFilter(
                        ReservedColumns.EXTERNAL_ID, DataTableRowFilter.Operation.EQUALS, externalId))));
    }

    private static ColumnValue toExternalIdColumnValue(
        long dataTableId, List<ColumnSpec> columnSpecs, @Nullable String externalId) {

        ColumnSpec externalIdColumnSpec = findColumnSpec(columnSpecs, ReservedColumns.EXTERNAL_ID)
            .orElseThrow(() -> new IllegalStateException(
                "Data table %d has no external_id column".formatted(dataTableId)));

        if (externalId != null && (externalId.isBlank() || externalId.length() > MAX_EXTERNAL_ID_LENGTH)) {
            throw new DataTableException(
                "An external id must be 1-%d characters".formatted(MAX_EXTERNAL_ID_LENGTH),
                DataTableErrorType.ROW_VALUE_INVALID);
        }

        return new ColumnValue(externalIdColumnSpec, externalId);
    }

    private static RuntimeException toExternalIdConflict(
        @Nullable String externalId, DuplicateKeyException duplicateKeyException) {

        if (externalId == null) {
            return duplicateKeyException;
        }

        return new DataTableException(
            "External id '%s' is already used by another row".formatted(externalId), duplicateKeyException,
            DataTableErrorType.ROW_EXTERNAL_ID_CONFLICT);
    }

    private static @Nullable String toExternalId(@Nullable Object value) {
        if (value == null) {
            return null;
        }

        String externalId = String.valueOf(value)
            .trim();

        return externalId.isEmpty() ? null : externalId;
    }

    private void publishWebhookEvent(
        long dataTableId, DataTableWebhookType dataTableWebhookType, List<DataTableRow> dataTableRows,
        long environmentId) {

        List<DataTableRow> publishedDataTableRows = dataTableRows;

        if (dataTableWebhookType == DataTableWebhookType.RECORD_CREATED) {
            publishedDataTableRows = dataTableRows.stream()
                .filter(DataTableRowServiceImpl::hasValues)
                .toList();
        }

        if (publishedDataTableRows.isEmpty()) {
            return;
        }

        applicationEventPublisher.publishEvent(
            new DataTableWebhookEvent(dataTableId, dataTableWebhookType, publishedDataTableRows, environmentId));
    }

    private static boolean hasValues(DataTableRow dataTableRow) {
        Map<String, Object> values = dataTableRow.values();

        return values.values()
            .stream()
            .anyMatch(Objects::nonNull);
    }

    private @Nullable DataTableRow selectRowForUpdate(String physicalName, List<String> columnNames, long id) {
        List<DataTableRow> dataTableRows = selectRowsForUpdate(
            escapeIdentifier(physicalName), columnNames, buildIdsWhereClause(List.of(id)));

        return dataTableRows.isEmpty() ? null : dataTableRows.getFirst();
    }

    private List<DataTableRow> selectRowsForUpdate(
        String tableName, List<String> columnNames, WhereClause whereClause) {

        return selectLockedRows(tableName, columnNames, whereClause, "FOR UPDATE");
    }

    private List<DataTableRow> selectRowsForNoKeyUpdate(
        String tableName, List<String> columnNames, WhereClause whereClause) {

        return selectLockedRows(
            tableName, columnNames, whereClause, isReturningSupported() ? "FOR NO KEY UPDATE" : "FOR UPDATE");
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<DataTableRow> selectLockedRows(
        String tableName, List<String> columnNames, WhereClause whereClause, String lockClause) {

        String sql = "SELECT " + buildSelectColumns(columnNames) + " FROM " + tableName + whereClause.sql() +
            " ORDER BY \"id\" " + lockClause;

        return jdbcTemplate.query(
            sql, preparedStatement -> setFilterParameters(preparedStatement, 1, whereClause.filterParameters()),
            (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));
    }

    private int setColumnValues(PreparedStatement preparedStatement, int index, List<ColumnValue> columnValues)
        throws SQLException {

        int parameterIndex = index;

        for (ColumnValue columnValue : columnValues) {
            ColumnSpec columnSpec = columnValue.columnSpec();

            setParam(preparedStatement, parameterIndex++, columnSpec.type(), columnValue.value());
        }

        return parameterIndex;
    }

    private int
        setFilterParameters(PreparedStatement preparedStatement, int index, List<FilterParameter> filterParameters)
            throws SQLException {

        int parameterIndex = index;

        for (FilterParameter filterParameter : filterParameters) {
            if (filterParameter.value() instanceof Object[] values) {
                setArrayParam(preparedStatement, parameterIndex++, filterParameter.columnType(), values);
            } else {
                setParam(preparedStatement, parameterIndex++, filterParameter.columnType(), filterParameter.value());
            }
        }

        return parameterIndex;
    }

    private static void setArrayParam(PreparedStatement preparedStatement, int index, ColumnType type, Object[] values)
        throws SQLException {

        Object[] elements = new Object[values.length];

        for (int elementIndex = 0; elementIndex < values.length; elementIndex++) {
            elements[elementIndex] = toArrayElement(type, values[elementIndex]);
        }

        Connection connection = preparedStatement.getConnection();

        Array array = connection.createArrayOf(getArrayElementTypeName(type), elements);

        preparedStatement.setArray(index, array);
    }

    private static void setIds(PreparedStatement preparedStatement, int index, List<Long> ids) throws SQLException {
        int parameterIndex = index;

        for (List<Long> chunk : partition(ids)) {
            setArrayParam(preparedStatement, parameterIndex++, ColumnType.INTEGER, chunk.toArray());
        }
    }

    private static WhereClause buildIdsWhereClause(List<Long> ids) {
        List<FilterParameter> filterParameters = new ArrayList<>();

        for (List<Long> chunk : partition(ids)) {
            filterParameters.add(new FilterParameter(ColumnType.INTEGER, chunk.toArray()));
        }

        return new WhereClause(" WHERE " + buildAnyCondition("\"id\"", ids.size()), filterParameters);
    }

    private static String buildAnyCondition(String column, int valueCount) {
        int chunkCount = Math.max(1, (valueCount + MAX_ARRAY_PARAMETER_LENGTH - 1) / MAX_ARRAY_PARAMETER_LENGTH);

        String condition = String.join(" OR ", Collections.nCopies(chunkCount, column + " = ANY(?)"));

        return chunkCount == 1 ? condition : "(" + condition + ")";
    }

    private static <T> List<List<T>> partition(List<T> values) {
        List<List<T>> chunks = new ArrayList<>();

        for (int start = 0; start < values.size(); start += MAX_ARRAY_PARAMETER_LENGTH) {
            chunks.add(values.subList(start, Math.min(start + MAX_ARRAY_PARAMETER_LENGTH, values.size())));
        }

        return chunks;
    }

    private static String getArrayElementTypeName(ColumnType type) {
        return switch (type) {
            case STRING -> "varchar";
            case NUMBER -> "numeric";
            case INTEGER, LINK, FILE -> "bigint";
            case DATE -> "date";
            case DATE_TIME -> "timestamp";
            case BOOLEAN -> "boolean";
        };
    }

    private static Object toArrayElement(ColumnType type, Object value) {
        return switch (type) {
            case STRING -> String.valueOf(value);
            case NUMBER -> toBigDecimal((Number) value);
            case INTEGER, LINK, FILE -> ((Number) value).longValue();
            case DATE -> value instanceof java.sql.Date date ? date : new java.sql.Date(((Date) value).getTime());
            case DATE_TIME -> switch (value) {
                case LocalDateTime localDateTime -> localDateTime.toString();
                case Timestamp timestamp -> timestamp;
                default -> new Timestamp(((Date) value).getTime());
            };
            case BOOLEAN -> value;
        };
    }

    private static List<DataTableRow> sortById(List<DataTableRow> dataTableRows) {
        return dataTableRows.stream()
            .sorted(Comparator.comparingLong(DataTableRow::id))
            .toList();
    }

    private String buildCondition(
        ColumnSpec columnSpec, DataTableRowFilter filter, List<FilterParameter> filterParameters) {

        String column = escapeIdentifier(columnSpec.name());
        ColumnType columnType = columnSpec.type();
        DataTableRowFilter.Operation operation = filter.operation();

        if (columnType == ColumnType.LINK && !LINK_FILTER_OPERATIONS.contains(operation)) {
            throw new DataTableException(
                "Filter operation %s is not supported on link column '%s'; use EQUALS, NOT_EQUALS, IN, EMPTY or NOT_EMPTY"
                    .formatted(operation, columnSpec.name()),
                DataTableErrorType.FILTER_INVALID);
        }

        if (columnType == ColumnType.FILE && !FILE_FILTER_OPERATIONS.contains(operation)) {
            throw new DataTableException(
                "Filter operation %s is not supported on file column '%s'; use EMPTY or NOT_EMPTY".formatted(
                    operation, columnSpec.name()),
                DataTableErrorType.FILTER_INVALID);
        }

        if (operation.textOnly() && columnType != ColumnType.STRING) {
            throw new DataTableColumnException(
                columnSpec.name(),
                "Filter operation %s is only supported on text columns, but column '%s' is %s".formatted(
                    operation, columnSpec.name(), columnType));
        }

        return switch (operation) {
            case EQUALS -> addComparison(column, "=", columnSpec, filter, filterParameters);
            case EQUALS_IGNORE_CASE -> {
                filterParameters.add(
                    new FilterParameter(ColumnType.STRING, coerceFilterValue(columnSpec, filter.singleValue())));

                yield "LOWER(" + column + ") = LOWER(?)";
            }
            case NOT_EQUALS -> addComparison(column, "IS DISTINCT FROM", columnSpec, filter, filterParameters);
            case GREATER -> addComparison(column, ">", columnSpec, filter, filterParameters);
            case GREATER_EQUALS -> addComparison(column, ">=", columnSpec, filter, filterParameters);
            case LESS -> addComparison(column, "<", columnSpec, filter, filterParameters);
            case LESS_EQUALS -> addComparison(column, "<=", columnSpec, filter, filterParameters);
            case CONTAINS -> addLike(column, "%", "%", false, false, columnSpec, filter, filterParameters);
            case CONTAINS_IGNORE_CASE -> addLike(column, "%", "%", false, true, columnSpec, filter, filterParameters);
            case NOT_CONTAINS -> addLike(column, "%", "%", true, false, columnSpec, filter, filterParameters);
            case STARTS_WITH -> addLike(column, "", "%", false, false, columnSpec, filter, filterParameters);
            case ENDS_WITH -> addLike(column, "%", "", false, false, columnSpec, filter, filterParameters);
            case IN -> {
                List<Object> values = filter.values();

                List<Object> coercedValues = values.stream()
                    .map(value -> coerceFilterValue(columnSpec, value))
                    .toList();

                for (List<Object> chunk : partition(coercedValues)) {
                    filterParameters.add(new FilterParameter(columnType, chunk.toArray()));
                }

                yield buildAnyCondition(column, coercedValues.size());
            }
            case BETWEEN -> {
                List<Object> values = filter.values();

                Object lowerValue = coerceFilterValue(columnSpec, values.getFirst());
                Object upperValue = coerceFilterValue(columnSpec, values.getLast());

                if (columnType != ColumnType.STRING && isGreater(lowerValue, upperValue)) {
                    throw new DataTableColumnException(
                        columnSpec.name(),
                        "Filter on column '%s' with operation BETWEEN has Value %s after To Value %s".formatted(
                            columnSpec.name(), values.getFirst(), values.getLast()));
                }

                filterParameters.add(new FilterParameter(columnType, lowerValue));
                filterParameters.add(new FilterParameter(columnType, upperValue));

                yield column + " BETWEEN ? AND ?";
            }
            case EMPTY -> columnType == ColumnType.STRING
                ? "(" + column + " IS NULL OR " + column + " = '')" : column + " IS NULL";
            case NOT_EMPTY -> columnType == ColumnType.STRING
                ? "(" + column + " IS NOT NULL AND " + column + " <> '')" : column + " IS NOT NULL";
        };
    }

    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    private static boolean isGreater(Object value, Object otherValue) {
        Class<?> valueClass = value.getClass();

        return value instanceof Comparable comparable && valueClass.equals(otherValue.getClass())
            && comparable.compareTo(otherValue) > 0;
    }

    private String addComparison(
        String column, String comparisonOperator, ColumnSpec columnSpec, DataTableRowFilter filter,
        List<FilterParameter> filterParameters) {

        filterParameters.add(
            new FilterParameter(columnSpec.type(), coerceFilterValue(columnSpec, filter.singleValue())));

        return column + " " + comparisonOperator + " ?";
    }

    private String addLike(
        String column, String prefix, String suffix, boolean negated, boolean ignoreCase, ColumnSpec columnSpec,
        DataTableRowFilter filter, List<FilterParameter> filterParameters) {

        Object rawValue = filter.singleValue();

        String value = rawValue instanceof String string ? string : (String) coerceFilterValue(columnSpec, rawValue);

        filterParameters.add(new FilterParameter(ColumnType.STRING, prefix + escapeLikePattern(value) + suffix));

        if (negated) {
            return "(" + column + " IS NULL OR " + column + " NOT LIKE ? ESCAPE '\\')";
        }

        if (ignoreCase) {
            return "LOWER(" + column + ") LIKE LOWER(?) ESCAPE '\\'";
        }

        return column + " LIKE ? ESCAPE '\\'";
    }

    private Object coerceFilterValue(ColumnSpec columnSpec, @Nullable Object rawValue) {
        return Objects.requireNonNull(
            coerceValueStrictly(columnSpec, rawValue, false), "filter values are checked by DataTableRowFilter");
    }

    private @Nullable Object coerceValueStrictly(
        ColumnSpec columnSpec, @Nullable Object rawValue, boolean epochMillisecondsAllowed) {

        if (rawValue == null) {
            return null;
        }

        ColumnType columnType = columnSpec.type();

        if (rawValue instanceof String string && string.isBlank()) {
            return columnType == ColumnType.STRING ? "" : null;
        }

        if (rawValue instanceof DataTableFileUpload) {
            throw new DataTableColumnException(
                columnSpec.name(), "Column '%s' does not accept a file".formatted(columnSpec.name()));
        }

        if (columnType == ColumnType.LINK) {
            return toLinkId(columnSpec, rawValue);
        }

        if (rawValue instanceof Collection<?> || rawValue instanceof Map<?, ?> || isArray(rawValue)) {
            throw new DataTableColumnException(
                columnSpec.name(),
                "Value for column '%s' must be a single value, not a list or an object".formatted(columnSpec.name()));
        }

        boolean dateColumn = columnType == ColumnType.DATE || columnType == ColumnType.DATE_TIME;

        if (dateColumn && DateColumnValues.isEpochLike(rawValue)) {
            Object dateValue =
                epochMillisecondsAllowed ? DateColumnValues.fromEpochMilliseconds(columnType, rawValue) : null;

            if (dateValue != null) {
                return dateValue;
            }

            throw new DataTableColumnException(
                columnSpec.name(),
                "Value '%s' is not a valid %s for column '%s'; use an ISO format such as %s".formatted(
                    toMessageValue(rawValue), columnType == ColumnType.DATE ? "date" : "date_time", columnSpec.name(),
                    columnType == ColumnType.DATE ? "2026-01-31" : "2026-01-31T08:00:00"));
        }

        Object coercedValue = switch (columnType) {
            case BOOLEAN -> toBoolean(rawValue);
            case INTEGER -> NumberColumnValues.toLong(rawValue);
            case NUMBER -> NumberColumnValues.toNumber(rawValue);
            case DATE -> DateColumnValues.toDate(rawValue);
            case DATE_TIME -> DateColumnValues.toTimestamp(rawValue);
            default -> rawValue instanceof String string ? string.trim() : String.valueOf(rawValue);
        };

        if (coercedValue == null) {
            throw new DataTableColumnException(
                columnSpec.name(),
                "Value '%s' is not a valid %s for column '%s'".formatted(
                    toMessageValue(rawValue), columnType.name()
                        .toLowerCase(Locale.ROOT),
                    columnSpec.name()));
        }

        return coercedValue;
    }

    private static boolean isArray(Object value) {
        Class<?> valueClass = value.getClass();

        return valueClass.isArray();
    }

    private static @Nullable Boolean toBoolean(Object rawValue) {
        if (rawValue instanceof Boolean booleanValue) {
            return booleanValue;
        }

        String value = String.valueOf(rawValue)
            .trim()
            .toLowerCase(Locale.ROOT);

        return switch (value) {
            case "true", "t", "yes", "y", "1" -> Boolean.TRUE;
            case "false", "f", "no", "n", "0" -> Boolean.FALSE;
            default -> null;
        };
    }

    private static String escapeLikePattern(String value) {
        return value.replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
    }

    private static Optional<ColumnSpec> findColumnSpec(List<ColumnSpec> columnSpecs, String columnName) {
        return columnSpecs.stream()
            .filter(columnSpec -> {
                String name = columnSpec.name();

                return name.equalsIgnoreCase(columnName);
            })
            .findFirst();
    }

    static ColumnSpec getColumnSpec(List<ColumnSpec> columnSpecs, String columnName) {
        return findColumnSpec(columnSpecs, columnName)
            .orElseThrow(() -> new IllegalArgumentException(
                "Unknown column: %s; available columns: %s".formatted(
                    columnName, String.join(", ", getColumnNames(columnSpecs)))));
    }

    private DataTableSummaryQuery.LinkedTable getLinkedTable(LinkSpec linkSpec, long environmentId) {
        long targetDataTableId = linkSpec.targetDataTableId();

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, targetDataTableId);

        return new DataTableSummaryQuery.LinkedTable(
            escapeIdentifier(physicalName), listColumns(targetDataTableId, physicalName, environmentId));
    }

    private void checkHasId(long dataTableId, String physicalName) {
        String sql =
            "SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = ? AND " +
                "column_name = 'id'";

        List<Integer> exists = jdbcTemplate.query(
            sql, preparedStatement -> preparedStatement.setString(1, physicalName), (resultSet, rowNum) -> 1);

        if (!exists.isEmpty()) {
            return;
        }

        List<ColumnSpec> columnSpecs = listPhysicalColumns(physicalName);

        if (columnSpecs.isEmpty()) {
            throw new IllegalArgumentException("Data table %d not found in this environment".formatted(dataTableId));
        }

        throw new IllegalStateException("Table does not have primary key column 'id': " + physicalName);
    }

    private String escapeIdentifier(String identifier) {
        Assert.hasText(identifier, "identifier must not be empty");

        String normalizedName = identifier.toLowerCase(Locale.ROOT);

        Assert.isTrue(normalizedName.matches("[a-z_][a-z0-9_]*"), "Invalid identifier: " + identifier);

        return '"' + normalizedName + '"';
    }

    private static DataTableRow toDataTableRow(ResultSet resultSet, List<String> columnNames) throws SQLException {
        Map<String, Object> values = new HashMap<>();
        String externalId = null;

        for (String columnName : columnNames) {
            if (ReservedColumns.EXTERNAL_ID.equalsIgnoreCase(columnName)) {
                externalId = resultSet.getString(columnName);

                continue;
            }

            values.put(columnName, readValue(resultSet, columnName));
        }

        return new DataTableRow(resultSet.getLong("id"), externalId, values);
    }

    private List<DataTableRow> toRowsWithFiles(
        long dataTableId, List<ColumnSpec> columnSpecs, List<DataTableRow> dataTableRows,
        DataTableRowConditions conditions, long environmentId) {

        List<String> fileColumnNames = getFileColumnNames(columnSpecs);

        if (fileColumnNames.isEmpty()) {
            return dataTableRows;
        }

        Set<Long> fileIds = getFileIds(fileColumnNames, dataTableRows);

        if (fileIds.isEmpty()) {
            return dataTableRows;
        }

        Map<Long, DataTableFileInfo> dataTableFileInfos = dataTableFileService.getFiles(
            dataTableId, environmentId, fileIds);

        Map<Long, DataTableRow> currentDataTableRows = getCurrentFileCells(
            dataTableId, columnSpecs, dataTableRows, dataTableFileInfos.keySet(), conditions, environmentId);

        Set<Long> currentFileIds = getFileIds(fileColumnNames, List.copyOf(currentDataTableRows.values()));

        Map<Long, DataTableFileInfo> currentDataTableFileInfos = currentFileIds.isEmpty()
            ? Map.of() : dataTableFileService.getFiles(dataTableId, environmentId, currentFileIds);

        Map<String, Integer> missingFileCounts = new LinkedHashMap<>();
        List<DataTableRow> dataTableRowsWithFiles = new ArrayList<>(dataTableRows.size());

        for (DataTableRow dataTableRow : dataTableRows) {
            Map<String, Object> values = new HashMap<>(dataTableRow.values());

            for (String fileColumnName : fileColumnNames) {
                Long fileId = getFileId(dataTableRow, fileColumnName);

                if (fileId == null) {
                    continue;
                }

                Long currentFileId = getFileId(currentDataTableRows.get(dataTableRow.id()), fileColumnName);

                DataTableFileInfo dataTableFileInfo = getFile(
                    fileId, currentFileId, dataTableFileInfos, currentDataTableFileInfos);

                if (dataTableFileInfo == null && fileId.equals(currentFileId)) {
                    missingFileCounts.merge(fileColumnName, 1, Integer::sum);
                }

                values.put(fileColumnName, dataTableFileInfo == null ? null : toFileValue(dataTableFileInfo));
            }

            dataTableRowsWithFiles.add(new DataTableRow(dataTableRow.id(), dataTableRow.externalId(), values));
        }

        missingFileCounts.forEach(
            (columnName, missingFileCount) -> log.warn(
                "Column '{}' of data table {} in environment {} names {} file(s) that do not exist", columnName,
                dataTableId, environmentId, missingFileCount));

        return dataTableRowsWithFiles;
    }

    private static void checkKeptFiles(List<ColumnValue> columnValues, Map<String, Object> currentFileIds) {
        for (ColumnValue columnValue : columnValues) {
            ColumnSpec columnSpec = columnValue.columnSpec();

            if (isFileColumn(columnSpec) && columnValue.value() instanceof Long fileId
                && !fileId.equals(currentFileIds.get(columnSpec.name()))) {

                throw createFileValueRefusedException(columnSpec, ValuePolicy.SINGLE_UPDATE);
            }
        }
    }

    private List<ColumnValue> claimUploads(
        long dataTableId, List<ColumnSpec> columnSpecs, List<ColumnValue> columnValues, long environmentId) {

        if (!hasUpload(columnValues)) {
            return columnValues;
        }

        List<ColumnValue> sortedColumnValues = columnValues.stream()
            .sorted(Comparator.comparingInt(columnValue -> columnSpecs.indexOf(columnValue.columnSpec())))
            .toList();

        List<ColumnValue> claimedColumnValues = new ArrayList<>(sortedColumnValues.size());

        for (ColumnValue columnValue : sortedColumnValues) {
            if (columnValue.value() instanceof DataTableFileUpload dataTableFileUpload) {
                ColumnSpec columnSpec = columnValue.columnSpec();

                long fileId = dataTableFileService.claimUpload(
                    dataTableFileUpload, dataTableId, environmentId, columnSpec.name());

                claimedColumnValues.add(new ColumnValue(columnSpec, fileId));
            } else {
                claimedColumnValues.add(columnValue);
            }
        }

        return claimedColumnValues;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<UpsertResult> clearFiles(
        long dataTableId, String physicalName, List<ColumnSpec> columnSpecs, List<UpsertResult> upsertResults,
        List<Map<String, Object>> rowValues, long environmentId) {

        List<String> fileColumnNames = getFileColumnNames(columnSpecs);

        if (fileColumnNames.isEmpty()) {
            return upsertResults;
        }

        Map<String, Set<Long>> rowIdsByColumnName = getClearedRowIds(fileColumnNames, upsertResults, rowValues);

        if (rowIdsByColumnName.isEmpty()) {
            return upsertResults;
        }

        List<Long> rowIds = rowIdsByColumnName.values()
            .stream()
            .flatMap(Set::stream)
            .distinct()
            .toList();

        String tableName = escapeIdentifier(physicalName);

        List<DataTableRow> lockedDataTableRows = selectRowsForNoKeyUpdate(
            tableName, List.copyOf(rowIdsByColumnName.keySet()), buildIdsWhereClause(rowIds));

        Set<Long> fileIds = new LinkedHashSet<>();

        for (Map.Entry<String, Set<Long>> entry : rowIdsByColumnName.entrySet()) {
            Set<Long> clearedRowIds = entry.getValue();

            List<DataTableRow> clearedDataTableRows = lockedDataTableRows.stream()
                .filter(dataTableRow -> clearedRowIds.contains(dataTableRow.id()))
                .toList();

            fileIds.addAll(getFileIds(List.of(entry.getKey()), clearedDataTableRows));
        }

        if (!fileIds.isEmpty()) {
            for (Map.Entry<String, Set<Long>> entry : rowIdsByColumnName.entrySet()) {
                WhereClause whereClause = buildIdsWhereClause(List.copyOf(entry.getValue()));

                jdbcTemplate.update(
                    "UPDATE " + tableName + " SET " + escapeIdentifier(entry.getKey()) + " = NULL" + whereClause.sql(),
                    preparedStatement -> setFilterParameters(
                        preparedStatement, 1, whereClause.filterParameters()));
            }

            markFilesDeleted(dataTableId, fileIds, environmentId);
        }

        List<UpsertResult> clearedUpsertResults = new ArrayList<>(upsertResults.size());

        for (UpsertResult upsertResult : upsertResults) {
            DataTableRow dataTableRow = upsertResult.row();

            Map<String, Object> values = new HashMap<>(dataTableRow.values());

            for (Map.Entry<String, Set<Long>> entry : rowIdsByColumnName.entrySet()) {
                Set<Long> clearedRowIds = entry.getValue();

                if (clearedRowIds.contains(dataTableRow.id())) {
                    values.put(entry.getKey(), null);
                }
            }

            clearedUpsertResults.add(
                new UpsertResult(
                    new DataTableRow(dataTableRow.id(), dataTableRow.externalId(), values), upsertResult.created()));
        }

        return clearedUpsertResults;
    }

    private static DataTableColumnException createFileValueRefusedException(
        ColumnSpec columnSpec, ValuePolicy valuePolicy) {

        String message = switch (valuePolicy) {
            case BULK_UPDATE, WITHOUT_FILES -> "Column '%s' accepts no files here";
            case SINGLE_INSERT -> "Column '%s' accepts only an uploaded file or nothing";
            case SINGLE_UPDATE -> "Column '%s' accepts only an uploaded file, the file it already has, or nothing";
        };

        return new DataTableColumnException(columnSpec.name(), message.formatted(columnSpec.name()));
    }

    private static Map<String, Set<Long>> getClearedRowIds(
        List<String> fileColumnNames, List<UpsertResult> upsertResults, List<Map<String, Object>> rowValues) {

        Map<String, Set<Long>> rowIdsByColumnName = new LinkedHashMap<>();

        for (int index = 0; index < upsertResults.size(); index++) {
            UpsertResult upsertResult = upsertResults.get(index);

            if (upsertResult.created()) {
                continue;
            }

            DataTableRow dataTableRow = upsertResult.row();
            Map<String, Object> values = rowValues.get(index);

            Set<String> givenColumnNames = values.keySet();

            for (String fileColumnName : fileColumnNames) {
                if (givenColumnNames.stream()
                    .anyMatch(fileColumnName::equalsIgnoreCase)) {

                    Set<Long> rowIds = rowIdsByColumnName.computeIfAbsent(fileColumnName, key -> new TreeSet<>());

                    rowIds.add(dataTableRow.id());
                }
            }
        }

        return rowIdsByColumnName;
    }

    private static List<String> getFileColumnNames(List<ColumnSpec> columnSpecs) {
        return columnSpecs.stream()
            .filter(DataTableRowServiceImpl::isFileColumn)
            .map(ColumnSpec::name)
            .toList();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private Map<Long, DataTableRow> getCurrentFileCells(
        long dataTableId, List<ColumnSpec> columnSpecs, List<DataTableRow> dataTableRows, Set<Long> foundFileIds,
        DataTableRowConditions conditions, long environmentId) {

        List<String> fileColumnNames = getFileColumnNames(columnSpecs);

        List<Long> rowIds = dataTableRows.stream()
            .filter(dataTableRow -> !foundFileIds.containsAll(getFileIds(fileColumnNames, List.of(dataTableRow))))
            .map(DataTableRow::id)
            .distinct()
            .toList();

        if (rowIds.isEmpty()) {
            return Map.of();
        }

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        WhereClause whereClause = buildWhereClause(columnSpecs, conditions, rowIds);

        try {
            List<DataTableRow> currentDataTableRows = jdbcTemplate.query(
                "SELECT " + buildSelectColumns(fileColumnNames) + " FROM " + escapeIdentifier(physicalName) +
                    whereClause.sql(),
                preparedStatement -> setFilterParameters(preparedStatement, 1, whereClause.filterParameters()),
                (resultSet, rowNum) -> toDataTableRow(resultSet, fileColumnNames));

            return currentDataTableRows.stream()
                .collect(Collectors.toMap(DataTableRow::id, Function.identity()));
        } catch (BadSqlGrammarException badSqlGrammarException) {
            Class<?> exceptionClass = badSqlGrammarException.getClass();
            SQLException sqlException = badSqlGrammarException.getSQLException();

            log.warn(
                "A column of data table {} in environment {} was removed while its rows were read again: {} (SQL state {})",
                dataTableId, environmentId, exceptionClass.getName(), sqlException.getSQLState());

            return Map.of();
        }
    }

    private static @Nullable String getCsvColumnName(List<ColumnSpec> columnSpecs, String header) {
        ColumnSpec columnSpec = findColumnSpec(columnSpecs, header).orElse(null);

        if (columnSpec == null) {
            return null;
        }

        String columnName = columnSpec.name();

        if (isFileColumn(columnSpec)) {
            throw new DataTableColumnException(
                columnName,
                "Column '%s' holds files and cannot be imported. Remove it from the CSV".formatted(columnName));
        }

        return columnName;
    }

    private static @Nullable DataTableFileInfo getFile(
        Long fileId, @Nullable Long currentFileId, Map<Long, DataTableFileInfo> dataTableFileInfos,
        Map<Long, DataTableFileInfo> currentDataTableFileInfos) {

        DataTableFileInfo dataTableFileInfo = dataTableFileInfos.get(fileId);

        if (dataTableFileInfo != null || currentFileId == null) {
            return dataTableFileInfo;
        }

        return currentDataTableFileInfos.get(currentFileId);
    }

    private static @Nullable Long getFileId(@Nullable DataTableRow dataTableRow, String fileColumnName) {
        if (dataTableRow == null) {
            return null;
        }

        Map<String, Object> values = dataTableRow.values();

        return values.get(fileColumnName) instanceof Number number ? number.longValue() : null;
    }

    private static Set<Long> getFileIds(List<String> fileColumnNames, List<DataTableRow> dataTableRows) {
        Set<Long> fileIds = new LinkedHashSet<>();

        for (DataTableRow dataTableRow : dataTableRows) {
            Map<String, Object> values = dataTableRow.values();

            for (String fileColumnName : fileColumnNames) {
                if (values.get(fileColumnName) instanceof Number number) {
                    fileIds.add(number.longValue());
                }
            }
        }

        return fileIds;
    }

    private static Set<Long> getReplacedFileIds(List<ColumnValue> columnValues, Map<String, Object> currentFileIds) {
        Set<Long> fileIds = new LinkedHashSet<>();

        for (ColumnValue columnValue : columnValues) {
            ColumnSpec columnSpec = columnValue.columnSpec();

            if (isFileColumn(columnSpec) && currentFileIds.get(columnSpec.name()) instanceof Long currentFileId
                && !currentFileId.equals(columnValue.value())) {

                fileIds.add(currentFileId);
            }
        }

        return fileIds;
    }

    private static boolean hasLinkToLookUp(List<ColumnSpec> columnSpecs, Map<String, Object> values) {
        Set<Map.Entry<String, Object>> entries = values.entrySet();

        return entries.stream()
            .filter(entry -> entry.getValue() instanceof Map<?, ?>)
            .map(Map.Entry::getKey)
            .anyMatch(name -> columnSpecs.stream()
                .anyMatch(columnSpec -> columnSpec.type() == ColumnType.LINK
                    && name.equalsIgnoreCase(columnSpec.name())));
    }

    private static boolean hasUpload(List<ColumnValue> columnValues) {
        return columnValues.stream()
            .anyMatch(columnValue -> columnValue.value() instanceof DataTableFileUpload);
    }

    private static boolean isFileColumn(ColumnSpec columnSpec) {
        return columnSpec.type() == ColumnType.FILE;
    }

    private Map<String, Object> lockFileCells(String physicalName, List<ColumnValue> columnValues, long id) {
        List<String> fileColumnNames = getFileColumnNames(
            columnValues.stream()
                .map(ColumnValue::columnSpec)
                .toList());

        if (fileColumnNames.isEmpty()) {
            return Map.of();
        }

        List<DataTableRow> dataTableRows = selectRowsForNoKeyUpdate(
            escapeIdentifier(physicalName), fileColumnNames, buildIdsWhereClause(List.of(id)));

        if (dataTableRows.isEmpty()) {
            throw new IllegalArgumentException("Row not found: id=" + id);
        }

        DataTableRow dataTableRow = dataTableRows.getFirst();

        return dataTableRow.values();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private void lockTable(String physicalName) {
        jdbcTemplate.queryForList("SELECT 1 FROM " + escapeIdentifier(physicalName) + " WHERE 1 = 0", Integer.class);
    }

    private void markFilesDeleted(long dataTableId, Set<Long> fileIds, long environmentId) {
        if (!fileIds.isEmpty()) {
            dataTableFileService.markFilesDeleted(dataTableId, environmentId, fileIds);
        }
    }

    private static @Nullable Object toFileCellValue(
        ColumnSpec columnSpec, @Nullable Object rawValue, ValuePolicy valuePolicy) {

        if (rawValue == null) {
            return null;
        }

        if (rawValue instanceof DataTableFileUpload
            && (valuePolicy == ValuePolicy.SINGLE_INSERT || valuePolicy == ValuePolicy.SINGLE_UPDATE)) {

            return rawValue;
        }

        Long fileId = valuePolicy == ValuePolicy.SINGLE_UPDATE ? toFileId(rawValue) : null;

        if (fileId == null) {
            throw createFileValueRefusedException(columnSpec, valuePolicy);
        }

        return fileId;
    }

    private static @Nullable Long toFileId(Object rawValue) {
        Object id = rawValue instanceof Map<?, ?> fileValue ? fileValue.get("id") : rawValue;

        return id instanceof Number || id instanceof String ? NumberColumnValues.toLong(id) : null;
    }

    private static Map<String, Object> toFileValue(DataTableFileInfo dataTableFileInfo) {
        Map<String, Object> fileValue = new LinkedHashMap<>();

        fileValue.put("id", dataTableFileInfo.id());
        fileValue.put("name", dataTableFileInfo.name());
        fileValue.put("size", dataTableFileInfo.sizeBytes());
        fileValue.put("type", dataTableFileInfo.mimeType());
        fileValue.put("isPicture", dataTableFileInfo.picture());

        return Collections.unmodifiableMap(fileValue);
    }

    static @Nullable Object readValue(ResultSet resultSet, String columnName) throws SQLException {
        Object value = resultSet.getObject(columnName);

        if (value instanceof Timestamp) {
            return resultSet.getTimestamp(columnName, Calendar.getInstance(UTC_TIME_ZONE));
        }

        return value;
    }

    private List<ColumnSpec> listColumns(long dataTableId, String physicalName, long environmentId) {
        List<ColumnSpec> physicalColumnSpecs = listPhysicalColumns(physicalName);

        List<ColumnSpec> columnSpecs = overlayLinkColumns(
            physicalColumnSpecs,
            dataTableLinkColumnRepository.findAllByDataTableIdAndEnvironmentId(dataTableId, environmentId));

        return overlayFileColumns(
            columnSpecs,
            dataTableFileColumnRepository.findAllByDataTableIdAndEnvironmentId(dataTableId, environmentId));
    }

    private static List<ColumnSpec> overlayFileColumns(
        List<ColumnSpec> columnSpecs, List<DataTableFileColumn> dataTableFileColumns) {

        if (dataTableFileColumns.isEmpty()) {
            return columnSpecs;
        }

        Set<String> fileColumnNames = dataTableFileColumns.stream()
            .map(DataTableFileColumn::getColumnName)
            .collect(Collectors.toSet());

        List<ColumnSpec> overlaidColumnSpecs = new ArrayList<>(columnSpecs.size());

        for (ColumnSpec columnSpec : columnSpecs) {
            if (fileColumnNames.contains(columnSpec.name()) && columnSpec.type() == ColumnType.INTEGER) {
                overlaidColumnSpecs.add(new ColumnSpec(columnSpec.name(), ColumnType.FILE));
            } else {
                overlaidColumnSpecs.add(columnSpec);
            }
        }

        return overlaidColumnSpecs;
    }

    private static List<ColumnSpec> overlayLinkColumns(
        List<ColumnSpec> physicalColumnSpecs, List<DataTableLinkColumn> dataTableLinkColumns) {

        if (dataTableLinkColumns.isEmpty()) {
            return physicalColumnSpecs;
        }

        Map<String, LinkSpec> linkSpecs = new HashMap<>();

        for (DataTableLinkColumn dataTableLinkColumn : dataTableLinkColumns) {
            linkSpecs.put(dataTableLinkColumn.getColumnName(), dataTableLinkColumn.toLinkSpec());
        }

        List<ColumnSpec> columnSpecs = new ArrayList<>(physicalColumnSpecs.size());

        for (ColumnSpec columnSpec : physicalColumnSpecs) {
            LinkSpec linkSpec = linkSpecs.get(columnSpec.name());

            columnSpecs.add(
                linkSpec == null ? columnSpec : new ColumnSpec(columnSpec.name(), ColumnType.LINK, linkSpec));
        }

        return columnSpecs;
    }

    private Map<String, Object> resolveLinkValues(
        List<ColumnSpec> columnSpecs, Map<String, Object> values, long environmentId) {

        List<Map<String, Object>> resolvedRowValues = resolveLinkValues(
            columnSpecs, List.of(values), environmentId, (index, message) -> message);

        return resolvedRowValues.getFirst();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<Map<String, Object>> resolveLinkValues(
        List<ColumnSpec> columnSpecs, List<Map<String, Object>> rowValues, long environmentId,
        BiFunction<Integer, String, String> messageDecorator) {

        Map<String, ColumnSpec> linkColumnSpecs = new HashMap<>();

        for (ColumnSpec columnSpec : columnSpecs) {
            if (columnSpec.type() == ColumnType.LINK) {
                linkColumnSpecs.put(columnSpec.name(), columnSpec);
            }
        }

        if (linkColumnSpecs.isEmpty()) {
            return rowValues;
        }

        Map<String, Set<String>> externalIdsByColumnName = new HashMap<>();

        for (int index = 0; index < rowValues.size(); index++) {
            for (Map.Entry<String, Object> entry : rowValues.get(index)
                .entrySet()) {

                ColumnSpec linkColumnSpec = linkColumnSpecs.get(entry.getKey()
                    .toLowerCase(Locale.ROOT));

                if (linkColumnSpec != null && entry.getValue() instanceof Map<?, ?> linkValue) {
                    Set<String> externalIds = externalIdsByColumnName.computeIfAbsent(
                        linkColumnSpec.name(), columnName -> new LinkedHashSet<>());

                    externalIds.add(toLinkExternalId(linkColumnSpec, linkValue, index, messageDecorator));
                }
            }
        }

        if (externalIdsByColumnName.isEmpty()) {
            return rowValues;
        }

        Map<String, Map<String, Long>> idsByColumnName = new HashMap<>();

        for (Map.Entry<String, Set<String>> entry : externalIdsByColumnName.entrySet()) {
            LinkSpec linkSpec = Objects.requireNonNull(linkColumnSpecs.get(entry.getKey())
                .link());

            idsByColumnName.put(
                entry.getKey(),
                selectIdsByExternalId(
                    DataTablePhysicalNameUtils.getPhysicalName(environmentId, linkSpec.targetDataTableId()),
                    new ArrayList<>(entry.getValue())));
        }

        List<Map<String, Object>> resolvedRowValues = new ArrayList<>(rowValues.size());

        for (int index = 0; index < rowValues.size(); index++) {
            Map<String, Object> resolvedValues = new LinkedHashMap<>(rowValues.get(index));

            for (Map.Entry<String, Object> entry : resolvedValues.entrySet()) {
                ColumnSpec linkColumnSpec = linkColumnSpecs.get(entry.getKey()
                    .toLowerCase(Locale.ROOT));

                if (linkColumnSpec == null || !(entry.getValue() instanceof Map<?, ?> linkValue)) {
                    continue;
                }

                String externalId = toLinkExternalId(linkColumnSpec, linkValue, index, messageDecorator);

                Map<String, Long> idsByExternalId = idsByColumnName.get(linkColumnSpec.name());

                Long id = idsByExternalId.get(externalId);

                if (id == null) {
                    LinkSpec linkSpec = Objects.requireNonNull(linkColumnSpec.link());

                    throw new DataTableException(
                        messageDecorator.apply(
                            index,
                            "Column '%s' links to external id '%s' which matches no row of data table %d".formatted(
                                linkColumnSpec.name(), externalId, linkSpec.targetDataTableId())),
                        DataTableErrorType.LINKED_ROW_NOT_FOUND);
                }

                entry.setValue(id);
            }

            resolvedRowValues.add(resolvedValues);
        }

        return resolvedRowValues;
    }

    private static String toLinkExternalId(
        ColumnSpec linkColumnSpec, Map<?, ?> linkValue, int index,
        BiFunction<Integer, String, String> messageDecorator) {

        Object externalId = linkValue.get("externalId");

        if (linkValue.size() != 1 || externalId == null || String.valueOf(externalId)
            .isBlank()) {

            throw new DataTableException(
                messageDecorator.apply(
                    index,
                    "Value for link column '%s' must be a row id or {\"externalId\": \"...\"}".formatted(
                        linkColumnSpec.name())),
                DataTableErrorType.ROW_VALUE_INVALID);
        }

        return String.valueOf(externalId)
            .trim();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private Map<String, Long> selectIdsByExternalId(String targetPhysicalName, List<String> externalIds) {
        String sql = "SELECT \"id\", " + escapeIdentifier(ReservedColumns.EXTERNAL_ID) + " FROM " +
            escapeIdentifier(targetPhysicalName) + " WHERE " +
            buildAnyCondition(escapeIdentifier(ReservedColumns.EXTERNAL_ID), externalIds.size());

        Map<String, Long> idsByExternalId = jdbcTemplate.query(sql, preparedStatement -> {
            int index = 1;

            for (List<String> chunk : partition(externalIds)) {
                setArrayParam(preparedStatement, index++, ColumnType.STRING, chunk.toArray());
            }
        }, resultSet -> {
            Map<String, Long> result = new HashMap<>();

            while (resultSet.next()) {
                result.put(resultSet.getString(ReservedColumns.EXTERNAL_ID), resultSet.getLong("id"));
            }

            return result;
        });

        return Objects.requireNonNull(idsByExternalId, "idsByExternalId");
    }

    private static Long toLinkId(ColumnSpec columnSpec, Object rawValue) {
        Long id = null;

        if (!(rawValue instanceof Collection<?>) && !(rawValue instanceof Map<?, ?>) && !isArray(rawValue)
            && !(rawValue instanceof Boolean)) {

            id = NumberColumnValues.toLong(rawValue);
        }

        if (id == null) {
            throw new DataTableException(
                "Value '%s' is not a valid link for column '%s'; use a row id or {\"externalId\": \"...\"}".formatted(
                    toMessageValue(rawValue), columnSpec.name()),
                DataTableErrorType.ROW_VALUE_INVALID);
        }

        return id;
    }

    private static Object toMessageValue(Object rawValue) {
        return NumberColumnValues.isTooLong(rawValue) ? "(too long)" : rawValue;
    }

    private static boolean isForeignKeyViolation(DataIntegrityViolationException dataIntegrityViolationException) {
        Throwable mostSpecificCause = dataIntegrityViolationException.getMostSpecificCause();

        return mostSpecificCause instanceof SQLException sqlException
            && FOREIGN_KEY_VIOLATION_SQL_STATES.contains(sqlException.getSQLState());
    }

    private static @Nullable Long parseLinkColumnId(DataIntegrityViolationException dataIntegrityViolationException) {
        Throwable mostSpecificCause = dataIntegrityViolationException.getMostSpecificCause();

        Matcher matcher = LINK_CONSTRAINT_PATTERN.matcher(String.valueOf(mostSpecificCause.getMessage()));

        return matcher.find() ? Long.valueOf(matcher.group(1)) : null;
    }

    private static RuntimeException toLinkedRowNotFound(
        long dataTableId, List<ColumnSpec> columnSpecs, Map<String, Object> values,
        DataIntegrityViolationException dataIntegrityViolationException) {

        if (!isForeignKeyViolation(dataIntegrityViolationException)) {
            return dataIntegrityViolationException;
        }

        Throwable mostSpecificCause = dataIntegrityViolationException.getMostSpecificCause();

        String causeMessage = String.valueOf(mostSpecificCause.getMessage())
            .toLowerCase(Locale.ROOT);

        Map<String, Object> writtenLinkValues = new LinkedHashMap<>();

        for (ColumnSpec columnSpec : columnSpecs) {
            if (columnSpec.type() != ColumnType.LINK) {
                continue;
            }

            for (Map.Entry<String, Object> entry : values.entrySet()) {
                if (columnSpec.name()
                    .equalsIgnoreCase(entry.getKey()) && entry.getValue() != null) {

                    writtenLinkValues.put(columnSpec.name(), entry.getValue());
                }
            }
        }

        Map<String, Object> mentionedLinkValues = new LinkedHashMap<>();

        for (Map.Entry<String, Object> entry : writtenLinkValues.entrySet()) {
            if (causeMessage.contains(entry.getKey()
                .toLowerCase(Locale.ROOT))) {
                mentionedLinkValues.put(entry.getKey(), entry.getValue());
            }
        }

        Map<String, Object> reportedLinkValues = mentionedLinkValues.isEmpty()
            ? writtenLinkValues : mentionedLinkValues;

        String linkedValues = reportedLinkValues.entrySet()
            .stream()
            .map(entry -> "%s=%s".formatted(entry.getKey(), entry.getValue()))
            .collect(Collectors.joining(", "));

        return new DataTableException(
            "Data table %d links to a row that does not exist: %s".formatted(dataTableId, linkedValues),
            dataIntegrityViolationException, DataTableErrorType.LINKED_ROW_NOT_FOUND);
    }

    private List<BlockingLink> loadBlockingLinks(
        List<DataTableLinkColumn> targetingLinkColumns, String physicalName, long environmentId, @Nullable Long rowId,
        @Nullable WhereClause whereClause) {

        List<BlockingLink> blockingLinks = new ArrayList<>();

        for (DataTableLinkColumn dataTableLinkColumn : targetingLinkColumns) {
            if (dataTableLinkColumn.getOnDelete() != LinkDeleteRule.BLOCK) {
                continue;
            }

            Optional<DataTable> sourceDataTableOptional = dataTableRepository.findById(
                dataTableLinkColumn.getDataTableId());
            String tableName;

            if (sourceDataTableOptional.isPresent()) {
                DataTable sourceDataTable = sourceDataTableOptional.get();

                tableName = sourceDataTable.getName();
            } else {
                tableName = String.valueOf(dataTableLinkColumn.getDataTableId());
            }

            long linkingRowCount = countLinkingRows(
                DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableLinkColumn.getDataTableId()),
                dataTableLinkColumn.getColumnName(), physicalName, rowId, whereClause);

            blockingLinks.add(
                new BlockingLink(
                    dataTableLinkColumn.getId(), tableName, dataTableLinkColumn.getColumnName(), linkingRowCount));
        }

        return blockingLinks;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private long countLinkingRows(
        String sourcePhysicalName, String columnName, String targetPhysicalName, @Nullable Long rowId,
        @Nullable WhereClause whereClause) {

        String column = escapeIdentifier(columnName);
        String sourceTableName = escapeIdentifier(sourcePhysicalName);

        Long count;

        if (rowId != null) {
            count = jdbcTemplate.query(
                "SELECT COUNT(*) FROM " + sourceTableName + " WHERE " + column + " = ?",
                preparedStatement -> preparedStatement.setLong(1, rowId), resultSet -> {
                    resultSet.next();

                    return resultSet.getLong(1);
                });
        } else {
            WhereClause targetWhereClause = Objects.requireNonNull(whereClause, "whereClause");

            count = jdbcTemplate.query(
                "SELECT COUNT(*) FROM " + sourceTableName + " WHERE " + column + " IN (SELECT \"id\" FROM " +
                    escapeIdentifier(targetPhysicalName) + targetWhereClause.sql() + ")",
                preparedStatement -> setFilterParameters(preparedStatement, 1, targetWhereClause.filterParameters()),
                resultSet -> {
                    resultSet.next();

                    return resultSet.getLong(1);
                });
        }

        return count == null ? 0L : count;
    }

    private List<ClearedLinks> selectClearedLinks(
        List<DataTableLinkColumn> targetingLinkColumns, String targetPhysicalName, long environmentId,
        @Nullable Long rowId, @Nullable WhereClause whereClause) {

        Map<Long, Set<Long>> sourceRowIdsByDataTableId = new LinkedHashMap<>();

        for (DataTableLinkColumn dataTableLinkColumn : targetingLinkColumns) {
            if (dataTableLinkColumn.getOnDelete() != LinkDeleteRule.CLEAR) {
                continue;
            }

            List<Long> sourceRowIds = selectLinkingRowIds(
                DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableLinkColumn.getDataTableId()),
                dataTableLinkColumn.getColumnName(), targetPhysicalName, rowId, whereClause);

            if (!sourceRowIds.isEmpty()) {
                Set<Long> mergedSourceRowIds = sourceRowIdsByDataTableId.computeIfAbsent(
                    dataTableLinkColumn.getDataTableId(), key -> new TreeSet<>());

                mergedSourceRowIds.addAll(sourceRowIds);
            }
        }

        List<ClearedLinks> clearedLinks = new ArrayList<>();

        for (Map.Entry<Long, Set<Long>> entry : sourceRowIdsByDataTableId.entrySet()) {
            clearedLinks.add(new ClearedLinks(entry.getKey(), new ArrayList<>(entry.getValue())));
        }

        return clearedLinks;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<Long> selectLinkingRowIds(
        String sourcePhysicalName, String columnName, String targetPhysicalName, @Nullable Long rowId,
        @Nullable WhereClause whereClause) {

        String column = escapeIdentifier(columnName);
        String sourceTableName = escapeIdentifier(sourcePhysicalName);

        if (rowId != null) {
            return jdbcTemplate.query(
                "SELECT \"id\" FROM " + sourceTableName + " WHERE " + column + " = ?",
                preparedStatement -> preparedStatement.setLong(1, rowId),
                (resultSet, rowNum) -> resultSet.getLong(1));
        }

        WhereClause targetWhereClause = Objects.requireNonNull(whereClause, "whereClause");

        return jdbcTemplate.query(
            "SELECT \"id\" FROM " + sourceTableName + " WHERE " + column + " IN (SELECT \"id\" FROM " +
                escapeIdentifier(targetPhysicalName) + targetWhereClause.sql() + ")",
            preparedStatement -> setFilterParameters(preparedStatement, 1, targetWhereClause.filterParameters()),
            (resultSet, rowNum) -> resultSet.getLong(1));
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private void publishClearedLinkEvents(List<ClearedLinks> clearedLinks, long environmentId) {
        for (ClearedLinks clearedLink : clearedLinks) {
            long sourceDataTableId = clearedLink.dataTableId();

            String sourcePhysicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, sourceDataTableId);

            List<ColumnSpec> columnSpecs = listColumns(sourceDataTableId, sourcePhysicalName, environmentId);

            List<DataTableRow> sourceDataTableRows = selectRowsByIds(
                sourcePhysicalName, getNonIdColumnNames(columnSpecs), clearedLink.rowIds());

            publishWebhookEvent(
                sourceDataTableId, DataTableWebhookType.RECORD_UPDATED,
                toRowsWithFiles(sourceDataTableId, columnSpecs, sourceDataTableRows, DataTableRowConditions.matchAll(),
                    environmentId),
                environmentId);
        }
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private @Nullable DataTableRow selectRow(String physicalName, List<String> columnNames, long id) {
        String sql = "SELECT " + buildSelectColumns(columnNames) + " FROM " + escapeIdentifier(physicalName) +
            " WHERE \"id\" = ?";

        List<DataTableRow> dataTableRows = jdbcTemplate.query(
            sql, preparedStatement -> preparedStatement.setLong(1, id),
            (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));

        return dataTableRows.isEmpty() ? null : dataTableRows.getFirst();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<DataTableRow> selectRowsByIds(String physicalName, List<String> columnNames, List<Long> rowIds) {
        return jdbcTemplate.query(
            "SELECT " + buildSelectColumns(columnNames) + " FROM " + escapeIdentifier(physicalName) + " WHERE " +
                buildAnyCondition("\"id\"", rowIds.size()) + " ORDER BY \"id\"",
            (PreparedStatementSetter) preparedStatement -> setIds(preparedStatement, 1, rowIds),
            (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));
    }

    private static Map<String, LinkSpec> resolveExpandLinkSpecs(List<ColumnSpec> columnSpecs, List<String> expand) {
        if (expand.isEmpty()) {
            return Map.of();
        }

        Map<String, LinkSpec> expandLinkSpecs = new LinkedHashMap<>();

        for (String columnName : expand) {
            Optional<ColumnSpec> columnSpecOptional = findColumnSpec(columnSpecs, columnName);

            if (columnSpecOptional.isEmpty() || columnSpecOptional.get()
                .type() != ColumnType.LINK) {

                throw new DataTableException(
                    "Column '" + columnName + "' is not a link column", DataTableErrorType.COLUMN_NOT_FOUND);
            }

            ColumnSpec columnSpec = columnSpecOptional.get();

            expandLinkSpecs.put(columnSpec.name(), columnSpec.link());
        }

        return expandLinkSpecs;
    }

    private List<DataTableRow> expandLinks(
        List<DataTableRow> dataTableRows, Map<String, LinkSpec> expandLinkSpecs, long environmentId) {

        if (expandLinkSpecs.isEmpty() || dataTableRows.isEmpty()) {
            return dataTableRows;
        }

        List<Map<String, Object>> expandedValues = new ArrayList<>(dataTableRows.size());

        for (DataTableRow dataTableRow : dataTableRows) {
            expandedValues.add(new HashMap<>(dataTableRow.values()));
        }

        for (Map.Entry<String, LinkSpec> entry : expandLinkSpecs.entrySet()) {
            String columnName = entry.getKey();

            Set<Long> targetRowIds = new LinkedHashSet<>();

            for (DataTableRow dataTableRow : dataTableRows) {
                if (dataTableRow.values()
                    .get(columnName) instanceof Number number) {

                    targetRowIds.add(number.longValue());
                }
            }

            Map<Long, DataTableRow> targetDataTableRows = new HashMap<>();

            if (!targetRowIds.isEmpty()) {
                LinkSpec linkSpec = entry.getValue();

                long targetDataTableId = linkSpec.targetDataTableId();

                String targetPhysicalName = DataTablePhysicalNameUtils.getPhysicalName(
                    environmentId, targetDataTableId);

                List<ColumnSpec> targetColumnSpecs = listColumns(targetDataTableId, targetPhysicalName, environmentId);

                List<DataTableRow> linkedDataTableRows = selectRowsByIds(
                    targetPhysicalName, getNonIdColumnNames(targetColumnSpecs), new ArrayList<>(targetRowIds));

                for (DataTableRow targetDataTableRow : toRowsWithFiles(
                    targetDataTableId, targetColumnSpecs, linkedDataTableRows, DataTableRowConditions.matchAll(),
                    environmentId)) {

                    targetDataTableRows.put(targetDataTableRow.id(), targetDataTableRow);
                }
            }

            for (int index = 0; index < dataTableRows.size(); index++) {
                Object linkValue = dataTableRows.get(index)
                    .values()
                    .get(columnName);

                expandedValues.get(index)
                    .put(
                        columnName,
                        linkValue instanceof Number number ? targetDataTableRows.get(number.longValue()) : null);
            }
        }

        List<DataTableRow> expandedDataTableRows = new ArrayList<>(dataTableRows.size());

        for (int index = 0; index < dataTableRows.size(); index++) {
            DataTableRow dataTableRow = dataTableRows.get(index);

            expandedDataTableRows.add(
                new DataTableRow(dataTableRow.id(), dataTableRow.externalId(), expandedValues.get(index)));
        }

        return expandedDataTableRows;
    }

    private static RuntimeException toRowStillLinked(
        long dataTableId, @Nullable Long rowId, List<BlockingLink> blockingLinks,
        DataIntegrityViolationException dataIntegrityViolationException) {

        if (!isForeignKeyViolation(dataIntegrityViolationException)) {
            return dataIntegrityViolationException;
        }

        Long linkColumnId = parseLinkColumnId(dataIntegrityViolationException);

        List<BlockingLink> firedBlockingLinks = blockingLinks.stream()
            .filter(blockingLink -> linkColumnId != null && linkColumnId.equals(blockingLink.linkColumnId()))
            .toList();

        if (firedBlockingLinks.isEmpty()) {
            firedBlockingLinks = blockingLinks.stream()
                .filter(blockingLink -> blockingLink.linkingRowCount() > 0)
                .toList();
        }

        String linkedFrom = firedBlockingLinks.stream()
            .map(blockingLink -> "%d %s in %s.%s".formatted(
                blockingLink.linkingRowCount(), blockingLink.linkingRowCount() == 1 ? "row" : "rows",
                blockingLink.tableName(), blockingLink.columnName()))
            .collect(Collectors.joining(", "));

        String subject = rowId == null
            ? "Rows to delete from data table %d are".formatted(dataTableId) : "Row %d is".formatted(rowId);

        return new DataTableException(
            "%s linked from %s; no row was deleted".formatted(subject, linkedFrom), dataIntegrityViolationException,
            DataTableErrorType.ROW_STILL_LINKED);
    }

    private List<ColumnSpec> listPhysicalColumns(String physicalName) {
        String sql = "SELECT column_name, data_type FROM information_schema.columns " +
            "WHERE table_schema = current_schema() AND table_name = ? ORDER BY ordinal_position";

        return jdbcTemplate.query(sql, preparedStatement -> preparedStatement.setString(1, physicalName),
            (resultSet, rowNum) -> {
                String name = resultSet.getString("column_name");
                String dataType = resultSet.getString("data_type");

                return new ColumnSpec(name, mapType(dataType));
            });
    }

    private ColumnType mapType(String pgType) {
        String type = StringUtils.lowerCase(String.valueOf(pgType));

        if (type.startsWith("timestamp")) {
            return ColumnType.DATE_TIME;
        }

        if (type.equals("boolean") || type.equals("bool")) {
            return ColumnType.BOOLEAN;
        }

        switch (type) {
            case "integer", "int4", "smallint", "int2", "bigint", "int8", "serial", "bigserial" -> {

                return ColumnType.INTEGER;
            }
            case "numeric", "decimal", "double precision", "real" -> {

                return ColumnType.NUMBER;
            }
            case "date" -> {
                return ColumnType.DATE;
            }
            default -> {
                return ColumnType.STRING;
            }
        }
    }

    private void setParam(PreparedStatement preparedStatement, int index, ColumnType type, Object value)
        throws SQLException {
        if (value == null) {
            int sqlType = switch (type) {
                case STRING -> Types.VARCHAR;
                case NUMBER -> Types.DECIMAL;
                case INTEGER, LINK, FILE -> Types.BIGINT;
                case DATE -> Types.DATE;
                case DATE_TIME -> Types.TIMESTAMP;
                case BOOLEAN -> Types.BOOLEAN;
            };

            preparedStatement.setNull(index, sqlType);

            return;
        }

        switch (type) {
            case STRING -> preparedStatement.setString(index, String.valueOf(value));
            case NUMBER ->
                preparedStatement.setBigDecimal(index,
                    (value instanceof BigDecimal bigDecimal) ? bigDecimal : toBigDecimal((Number) value));
            case INTEGER, LINK, FILE -> {
                switch (value) {
                    case Integer integer -> preparedStatement.setInt(index, integer);
                    case Long longValue -> preparedStatement.setLong(index, longValue);
                    case Number number -> preparedStatement.setLong(index, number.longValue());
                    default -> preparedStatement.setObject(index, value, Types.BIGINT);
                }
            }
            case DATE -> {
                if (value instanceof java.sql.Date sqlDate) {
                    preparedStatement.setDate(index, sqlDate);
                } else if (value instanceof Date date) {
                    preparedStatement.setDate(index, new java.sql.Date(date.getTime()));
                } else {
                    preparedStatement.setDate(index, DateUtils.parseSqlDate(String.valueOf(value)));
                }
            }
            case DATE_TIME -> {
                if (value instanceof LocalDateTime localDateTime) {
                    preparedStatement.setObject(index, localDateTime);
                } else if (value instanceof Timestamp timestamp) {
                    preparedStatement.setTimestamp(index, timestamp);
                } else if (value instanceof Date date) {
                    preparedStatement.setTimestamp(index, new Timestamp(date.getTime()));
                } else {
                    preparedStatement.setTimestamp(index, DateUtils.parseSqlTimestamp(String.valueOf(value)));
                }
            }
            case BOOLEAN -> {
                if (value instanceof Boolean booleanValue) {
                    preparedStatement.setBoolean(index, booleanValue);
                } else {
                    preparedStatement.setBoolean(index, Boolean.parseBoolean(String.valueOf(value)));
                }
            }
            default -> throw new IllegalArgumentException("Unsupported type: " + type);
        }
    }

    private static boolean hasNoExternalId(NewRow newRow) {
        String externalId = newRow.externalId();

        return externalId == null || externalId.isBlank();
    }

    private static BigDecimal toBigDecimal(Number number) {
        if (number instanceof BigDecimal bd) {
            return bd;
        }

        if (number instanceof Long || number instanceof Integer || number instanceof Short || number instanceof Byte) {
            return BigDecimal.valueOf(number.longValue());
        }

        return new BigDecimal(String.valueOf(number));
    }

    @SuppressFBWarnings({
        "SQL_INJECTION_JDBC", "OBL_UNSATISFIED_OBLIGATION_EXCEPTION_EDGE"
    })
    private PreparedStatement createInsertPreparedStatement(
        Connection connection, String sql, PreparedStatementSetter preparedStatementSetter) throws SQLException {

        PreparedStatement preparedStatement = connection.prepareStatement(sql, new String[] {
            "id"
        });

        preparedStatementSetter.setValues(preparedStatement);

        return preparedStatement;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private DataTableRow deleteRowReturningValues(String physicalName, List<String> columnNames, long id) {
        String sql = "DELETE FROM " + escapeIdentifier(physicalName) + " WHERE \"id\" = ? RETURNING " +
            buildSelectColumns(columnNames);

        List<DataTableRow> deletedDataTableRows = jdbcTemplate.query(
            sql, preparedStatement -> preparedStatement.setLong(1, id),
            (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));

        return deletedDataTableRows.isEmpty() ? null : deletedDataTableRows.getFirst();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private DataTableRow deleteRowAfterReadingValues(String physicalName, List<String> columnNames, long id) {
        DataTableRow dataTableRow = selectRowForUpdate(physicalName, columnNames, id);

        if (dataTableRow == null) {
            return null;
        }

        String sql = "DELETE FROM " + escapeIdentifier(physicalName) + " WHERE \"id\" = ?";

        int deletedRowCount =
            jdbcTemplate.update(sql, (PreparedStatementSetter) preparedStatement -> preparedStatement.setLong(1, id));

        return deletedRowCount == 0 ? null : dataTableRow;
    }

    private boolean isH2() {
        if (h2 == null) {
            h2 = jdbcTemplate.execute((ConnectionCallback<Boolean>) connection -> {
                DatabaseMetaData databaseMetaData = connection.getMetaData();

                String databaseProductName = databaseMetaData.getDatabaseProductName();

                databaseProductName = databaseProductName.toLowerCase(Locale.ROOT);

                return databaseProductName.contains("h2");
            });
        }

        return h2;
    }

    private boolean isReturningSupported() {
        try {
            return !isH2();
        } catch (DataAccessException dataAccessException) {
            log.warn(
                "Unable to determine the database product name, writing without RETURNING", dataAccessException);

            return false;
        }
    }

    private static boolean isUnknownTimeZone(DataAccessException dataAccessException) {
        return dataAccessException.getMostSpecificCause() instanceof SQLException sqlException
            && UNKNOWN_TIME_ZONE_SQL_STATES.contains(sqlException.getSQLState());
    }

    private static List<DataTableRowGroups.Group> readGroups(
        PreparedStatement preparedStatement, DataTableSummaryQuery summaryQuery) throws SQLException {

        List<DataTableRowGroups.Group> groups = new ArrayList<>();

        try (ResultSet resultSet = preparedStatement.executeQuery()) {
            while (resultSet.next()) {
                groups.add(summaryQuery.readGroup(resultSet));
            }
        }

        return groups;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<DataTableRow> findRows(
        long dataTableId, DataTableRowConditions conditions, List<DataTableRowSort> sorts, int limit,
        int offset, List<String> expand, int timeoutSeconds, long environmentId) {

        Objects.requireNonNull(conditions, "conditions");
        Objects.requireNonNull(sorts, "sorts");
        Objects.requireNonNull(expand, "expand");

        if (limit < 0 || offset < 0) {
            throw new IllegalArgumentException(
                "limit and offset must not be negative, got limit=%d and offset=%d".formatted(limit, offset));
        }

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        List<ColumnSpec> columnSpecs = listColumns(dataTableId, physicalName, environmentId);

        Map<String, LinkSpec> expandLinkSpecs = resolveExpandLinkSpecs(columnSpecs, expand);

        List<DataTableRow> dataTableRows = selectRows(
            physicalName, columnSpecs, conditions, sorts, limit, offset, timeoutSeconds);

        return expandLinks(
            toRowsWithFiles(dataTableId, columnSpecs, dataTableRows, conditions, environmentId), expandLinkSpecs,
            environmentId);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<DataTableRow> selectRows(
        String physicalName, List<ColumnSpec> columnSpecs, DataTableRowConditions conditions,
        List<DataTableRowSort> sorts, int limit, int offset, int timeoutSeconds) {

        List<String> columnNames = getNonIdColumnNames(columnSpecs);

        WhereClause whereClause = buildWhereClause(columnSpecs, conditions);

        StringBuilder orderByClause = new StringBuilder(" ORDER BY ");

        for (DataTableRowSort sort : sorts) {
            ColumnSpec sortColumnSpec = getColumnSpec(columnSpecs, sort.column());
            DataTableRowSort.Direction direction = sort.direction();

            if (sortColumnSpec.type() == ColumnType.FILE) {
                throw new DataTableColumnException(
                    sortColumnSpec.name(),
                    "Column '%s' holds files and cannot be sorted".formatted(sortColumnSpec.name()));
            }

            orderByClause.append(escapeIdentifier(sortColumnSpec.name()))
                .append(' ')
                .append(direction.name())
                .append(" NULLS LAST, ");
        }

        orderByClause.append("\"id\"");

        String sql = "SELECT " + buildSelectColumns(columnNames) + " FROM " + escapeIdentifier(physicalName) +
            whereClause.sql() + orderByClause + " LIMIT ? OFFSET ?";

        return queryRows(sql, timeoutSeconds, preparedStatement -> {
            int index = setFilterParameters(preparedStatement, 1, whereClause.filterParameters());

            preparedStatement.setInt(index++, limit);
            preparedStatement.setInt(index, offset);
        }, (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private long countRows(
        long dataTableId, DataTableRowConditions conditions, int timeoutSeconds, long environmentId) {

        Objects.requireNonNull(conditions, "conditions");

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        checkHasId(dataTableId, physicalName);

        WhereClause whereClause = buildWhereClause(listColumns(dataTableId, physicalName, environmentId), conditions);

        Long count = query(
            "SELECT COUNT(*) FROM " + escapeIdentifier(physicalName) + whereClause.sql(), timeoutSeconds,
            preparedStatement -> setFilterParameters(preparedStatement, 1, whereClause.filterParameters()),
            resultSet -> {
                if (!resultSet.next()) {
                    return 0L;
                }

                return resultSet.getLong(1);
            });

        return count == null ? 0L : count;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<DataTableRow> queryRows(
        String sql, int timeoutSeconds, PreparedStatementSetter preparedStatementSetter,
        RowMapper<DataTableRow> rowMapper) {

        if (timeoutSeconds == NO_TIMEOUT) {
            return jdbcTemplate.query(sql, preparedStatementSetter, rowMapper);
        }

        return Objects.requireNonNull(
            query(sql, timeoutSeconds, preparedStatementSetter, new RowMapperResultSetExtractor<>(rowMapper)));
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private <T> @Nullable T query(
        String sql, int timeoutSeconds, PreparedStatementSetter preparedStatementSetter,
        ResultSetExtractor<T> resultSetExtractor) {

        if (timeoutSeconds == NO_TIMEOUT) {
            return jdbcTemplate.query(sql, preparedStatementSetter, resultSetExtractor);
        }

        return jdbcTemplate.execute(sql, (PreparedStatementCallback<T>) preparedStatement -> {
            preparedStatement.setQueryTimeout(timeoutSeconds);

            try (QueryTimeoutReset ignored = () -> preparedStatement.setQueryTimeout(NO_TIMEOUT)) {
                preparedStatementSetter.setValues(preparedStatement);

                try (ResultSet resultSet = preparedStatement.executeQuery()) {
                    return resultSetExtractor.extractData(resultSet);
                }
            }
        });
    }

    private static int toTimeoutSeconds(Duration timeout) {
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("timeout must be positive, got " + timeout);
        }

        long seconds = timeout.toSeconds();

        return Math.toIntExact(timeout.getNano() > 0 ? seconds + 1 : seconds);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private DataTableRow insertRowReturningValues(
        String physicalName, String valuesClause, List<String> allColumnNames,
        PreparedStatementSetter preparedStatementSetter) {

        List<String> columnNames = allColumnNames.stream()
            .filter(columnName -> !"id".equalsIgnoreCase(columnName))
            .toList();

        String returningColumns = "\"id\"" + (columnNames.isEmpty() ? "" : ", " + columnNames.stream()
            .map(this::escapeIdentifier)
            .collect(Collectors.joining(", ")));

        String sql = "INSERT INTO " + escapeIdentifier(physicalName) + valuesClause + " RETURNING " + returningColumns;

        List<DataTableRow> insertedDataTableRows = jdbcTemplate.query(
            sql, preparedStatementSetter, (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));

        return insertedDataTableRows.isEmpty() ? null : insertedDataTableRows.getFirst();
    }

    private DataTableRow insertRowAfterInserting(
        String physicalName, String valuesClause, List<String> columnNames,
        PreparedStatementSetter preparedStatementSetter) {

        String sql = "INSERT INTO " + escapeIdentifier(physicalName) + valuesClause;

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(
            connection -> createInsertPreparedStatement(connection, sql, preparedStatementSetter), keyHolder);

        Number generatedKey = keyHolder.getKey();

        if (generatedKey == null) {
            return null;
        }

        return selectRow(physicalName, columnNames, generatedKey.longValue());
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private DataTableRow updateRowAfterUpdating(
        String physicalName, String setClause, List<String> columnNames, long id,
        PreparedStatementSetter preparedStatementSetter) {

        String sql = "UPDATE " + escapeIdentifier(physicalName) + " SET " + setClause + " WHERE \"id\" = ?";

        int updatedRowCount = jdbcTemplate.update(sql, preparedStatementSetter);

        if (updatedRowCount == 0) {
            return null;
        }

        return selectRow(physicalName, columnNames, id);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private DataTableRow updateRowReturningValues(
        String physicalName, String setClause, List<String> allColumnNames,
        PreparedStatementSetter preparedStatementSetter) {

        List<String> columnNames = allColumnNames.stream()
            .filter(columnName -> !"id".equalsIgnoreCase(columnName))
            .toList();

        String returningColumns = "\"id\"" + (columnNames.isEmpty() ? "" : ", " + columnNames.stream()
            .map(this::escapeIdentifier)
            .collect(Collectors.joining(", ")));

        String sql = "UPDATE " + escapeIdentifier(physicalName) + " SET " + setClause +
            " WHERE \"id\" = ? RETURNING " + returningColumns;

        List<DataTableRow> updatedDataTableRows = jdbcTemplate.query(
            sql, preparedStatementSetter, (resultSet, rowNum) -> toDataTableRow(resultSet, columnNames));

        return updatedDataTableRows.isEmpty() ? null : updatedDataTableRows.getFirst();
    }

    private record BlockingLink(
        @Nullable Long linkColumnId, String tableName, String columnName, long linkingRowCount) {
    }

    private record ClearedLinks(long dataTableId, List<Long> rowIds) {
    }

    private record ColumnValue(ColumnSpec columnSpec, @Nullable Object value) {
    }

    private record FilterParameter(ColumnType columnType, Object value) {
    }

    @FunctionalInterface
    private interface QueryTimeoutReset extends AutoCloseable {

        @Override
        void close() throws SQLException;
    }

    private enum ValuePolicy {

        BULK_UPDATE,
        SINGLE_INSERT,
        SINGLE_UPDATE,
        WITHOUT_FILES
    }

    private record WhereClause(String sql, List<FilterParameter> filterParameters) {
    }
}
