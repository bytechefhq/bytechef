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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.CreateStrategy;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort.Direction;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.ExternalIdPatch;
import com.bytechef.platform.data.table.execution.domain.NewRow;
import com.bytechef.platform.data.table.execution.domain.UpsertResult;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import com.bytechef.platform.data.table.execution.exception.DataTableUnknownTimeZoneException;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TimeZone;
import java.util.stream.LongStream;
import javax.sql.DataSource;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@RecordApplicationEvents
class DataTableRowServiceIntTest {

    private static final long DEV_ENVIRONMENT_ID = 0;
    private static final long STAGE_ENVIRONMENT_ID = 1;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private DataTableFileColumnRepository dataTableFileColumnRepository;

    @Autowired
    private DataTableLinkColumnRepository dataTableLinkColumnRepository;

    @Autowired
    private DataTableRepository dataTableRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private DataTableRowService dataTableRowService;

    private final List<Long> itemIds = new ArrayList<>();

    private long itemsId;

    private long rowsId;

    private long typedId;

    private final List<Long> typedIds = new ArrayList<>();

    @AfterEach
    void afterEach() {
        DataTableIntTestUtils.dropAll(new JdbcTemplate(dataSource));
    }

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(new JdbcTemplate(dataSource));

        rowsId = dataTableService.createTable(
            null, "rows", null, List.of(new ColumnSpec("title", ColumnType.STRING)), DEV_ENVIRONMENT_ID);

        itemsId = dataTableService.createTable(
            null, "items", null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.INTEGER)),
            DEV_ENVIRONMENT_ID);

        itemIds.clear();

        insertItem("Apple", 5);
        insertItem("apricot", 10);
        insertItem("Banana", 20);
        insertItem("100%_off", 30);
        insertItem(null, 15);

        typedId = dataTableService.createTable(
            null, "typed", null,
            List.of(
                new ColumnSpec("active", ColumnType.BOOLEAN), new ColumnSpec("price", ColumnType.NUMBER),
                new ColumnSpec("due", ColumnType.DATE), new ColumnSpec("created", ColumnType.DATE_TIME)),
            DEV_ENVIRONMENT_ID);

        typedIds.clear();

        insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");
        insertTyped(false, "2.5", "2026-02-10", "2026-02-10T08:00:00");
        insertTyped(null, null, null, null);
    }

    @Test
    void testInsertRowReturnsTheStoredValues() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        assertNotNull(dataTableRow);
        assertEquals("first", dataTableRow.values()
            .get("title"));
    }

    @Test
    void testInsertRowStoresTextLongerThan255Characters() {
        String longTitle = "a".repeat(5000);

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", longTitle), DEV_ENVIRONMENT_ID);

        DataTableRow storedDataTableRow = Objects.requireNonNull(
            dataTableRowService.getRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));

        Map<String, Object> values = storedDataTableRow.values();

        assertEquals(longTitle, values.get("title"));
    }

    @Test
    void testInsertRowInsertsAndReadsInASingleStatement() {
        DataTableRow insertedDataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        assertStoredRow(insertedDataTableRow, "first");
    }

    @Test
    void testInsertRowReadsAfterInsertingWhenReturningIsUnsupported() throws SQLException {
        DataTableRowService returningUnsupportedDataTableRowService = createReturningUnsupportedDataTableRowService();

        DataTableRow insertedDataTableRow = returningUnsupportedDataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        assertStoredRow(insertedDataTableRow, "first");
    }

    @Test
    void testUpdateRowReturnsTheUpdatedValues() {
        DataTableRow insertedDataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        DataTableRow updatedDataTableRow = dataTableRowService.updateRow(
            rowsId, insertedDataTableRow.id(), Map.of("title", "second"), DEV_ENVIRONMENT_ID);

        assertEquals(insertedDataTableRow.id(), updatedDataTableRow.id());
        assertEquals("second", updatedDataTableRow.values()
            .get("title"));

        DataTableRow fetchedDataTableRow = Objects.requireNonNull(
            dataTableRowService.getRow(rowsId, insertedDataTableRow.id(), DEV_ENVIRONMENT_ID));

        assertEquals("second", fetchedDataTableRow.values()
            .get("title"));
    }

    @Test
    void testUpdateRowUpdatesAndReadsInASingleStatement() {
        DataTableRow insertedDataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        DataTableRow updatedDataTableRow = dataTableRowService.updateRow(
            rowsId, insertedDataTableRow.id(), Map.of("title", "second"), DEV_ENVIRONMENT_ID);

        assertEquals(insertedDataTableRow.id(), updatedDataTableRow.id());
        assertStoredRow(updatedDataTableRow, "second");
    }

    @Test
    void testUpdateRowReadsAfterUpdatingWhenReturningIsUnsupported() throws SQLException {
        DataTableRowService returningUnsupportedDataTableRowService = createReturningUnsupportedDataTableRowService();

        DataTableRow insertedDataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        DataTableRow updatedDataTableRow = returningUnsupportedDataTableRowService.updateRow(
            rowsId, insertedDataTableRow.id(), Map.of("title", "second"), DEV_ENVIRONMENT_ID);

        assertEquals(insertedDataTableRow.id(), updatedDataTableRow.id());
        assertStoredRow(updatedDataTableRow, "second");
    }

    @Test
    void testDeleteRowRemovesTheRow() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        assertTrue(dataTableRowService.deleteRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));

        assertNull(dataTableRowService.getRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));

        assertTrue(dataTableRowService.listRows(rowsId, 10, 0, DEV_ENVIRONMENT_ID)
            .isEmpty());
    }

    @Test
    void testDeleteRowPublishesTheDeletedRowValues() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        dataTableRowService.deleteRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID);

        List<DataTableWebhookEvent> dataTableWebhookEvents = getWebhookEvents(DataTableWebhookType.RECORD_DELETED);

        assertEquals(1, dataTableWebhookEvents.size());
        assertEquals(
            List.of(dataTableRow), dataTableWebhookEvents.getFirst()
                .getRows());
    }

    @Test
    void testDeleteRowReadsAndDeletesInASingleStatement() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "closed"), DEV_ENVIRONMENT_ID);

        assertTrue(dataTableRowService.deleteRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));

        assertNull(dataTableRowService.getRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));
        assertEquals(dataTableRow, deletedRow());
    }

    @Test
    void testDeleteRowReadsBeforeDeletingWhenReturningIsUnsupported() throws SQLException {
        DataTableRowService returningUnsupportedDataTableRowService = createReturningUnsupportedDataTableRowService();

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "closed"), DEV_ENVIRONMENT_ID);

        assertTrue(returningUnsupportedDataTableRowService.deleteRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));

        assertNull(dataTableRowService.getRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));
        assertEquals(dataTableRow, deletedRow());
    }

    @Test
    void testDeleteRowOfMissingRowReturnsFalseAndPublishesNothing() {
        assertFalse(dataTableRowService.deleteRow(rowsId, Long.MAX_VALUE, DEV_ENVIRONMENT_ID));

        assertTrue(getWebhookEvents(DataTableWebhookType.RECORD_DELETED).isEmpty());
    }

    @Test
    void testFindRowsWithoutFiltersReturnsAllRowsOrderedById() {
        assertEquals(itemIds, findItemIds(List.of(), null));
    }

    @Test
    void testFindRowsEquals() {
        assertEquals(
            List.of(itemIds.get(2)), findItemIds(List.of(filter("title", Operation.EQUALS, "Banana")), null));
    }

    @Test
    void testFindRowsNotEqualsIncludesRowsWithoutValue() {
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(1), itemIds.get(3), itemIds.get(4)),
            findItemIds(List.of(filter("title", Operation.NOT_EQUALS, "Banana")), null));
    }

    @Test
    void testFindRowsTextOperationsAreCaseSensitive() {
        assertEquals(
            List.of(itemIds.get(1)), findItemIds(List.of(filter("title", Operation.STARTS_WITH, "ap")), null));
        assertEquals(
            List.of(itemIds.get(2)), findItemIds(List.of(filter("title", Operation.ENDS_WITH, "na")), null));
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(1)),
            findItemIds(List.of(filter("title", Operation.CONTAINS, "p")), null));
        assertEquals(List.of(), findItemIds(List.of(filter("title", Operation.CONTAINS, "P")), null));
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(1)),
            findItemIds(List.of(filter("title", Operation.CONTAINS_IGNORE_CASE, "P")), null));
        assertEquals(
            List.of(itemIds.get(2), itemIds.get(3), itemIds.get(4)),
            findItemIds(List.of(filter("title", Operation.NOT_CONTAINS, "p")), null));
        assertEquals(List.of(), findItemIds(List.of(filter("title", Operation.EQUALS, "banana")), null));
        assertEquals(
            List.of(itemIds.get(2)),
            findItemIds(List.of(filter("title", Operation.EQUALS_IGNORE_CASE, "banana")), null));
    }

    @Test
    void testFindRowsContainsMatchesWildcardCharactersLiterally() {
        assertEquals(
            List.of(itemIds.get(3)), findItemIds(List.of(filter("title", Operation.CONTAINS, "%_")), null));
    }

    @Test
    void testFindRowsSearchesForPlainText() {
        DataTableRowSearchCases dataTableRowSearchCases = new DataTableRowSearchCases(dataTableRowService, rowsId);

        dataTableRowSearchCases.verify();
    }

    @Test
    void testFindRowsComparesNumbersGivenAsText() {
        assertEquals(
            List.of(itemIds.get(2), itemIds.get(3), itemIds.get(4)),
            findItemIds(List.of(filter("amount", Operation.GREATER, "10")), null));
        assertEquals(
            List.of(itemIds.get(1), itemIds.get(2), itemIds.get(3), itemIds.get(4)),
            findItemIds(List.of(filter("amount", Operation.GREATER_EQUALS, 10)), null));
        assertEquals(
            List.of(itemIds.get(0)), findItemIds(List.of(filter("amount", Operation.LESS, 10)), null));
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(1)),
            findItemIds(List.of(filter("amount", Operation.LESS_EQUALS, "10")), null));
    }

    @Test
    void testFindRowsInAndBetween() {
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(2)),
            findItemIds(List.of(filter("amount", Operation.IN, List.of(5, "20"))), null));
        assertEquals(
            List.of(itemIds.get(1), itemIds.get(2), itemIds.get(4)),
            findItemIds(List.of(filter("amount", Operation.BETWEEN, List.of("10", "20"))), null));
    }

    @Test
    void testFindRowsInMatchesEveryColumnType() {
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(2)),
            findItemIds(List.of(filter("title", Operation.IN, List.of("Apple", "Banana", "Cherry"))), null));
        assertEquals(List.of(typedIds.get(1)), findTypedIds(List.of(filter("active", Operation.IN, List.of("no")))));
        assertEquals(
            List.of(typedIds.get(0), typedIds.get(1)),
            findTypedIds(List.of(filter("price", Operation.IN, List.of("1.5", 2.5)))));
        assertEquals(
            List.of(typedIds.get(1)),
            findTypedIds(List.of(filter("due", Operation.IN, List.of("2026-02-10", "2026-03-10")))));
        assertEquals(
            List.of(typedIds.get(0)),
            findTypedIds(List.of(filter("created", Operation.IN, List.of("2026-01-10T08:00:00")))));
    }

    @Test
    void testFindRowsAndDeleteRowsAcceptMoreInValuesThanTheBindParameterLimit() {
        List<Object> ids = new ArrayList<>(LongStream.rangeClosed(1_000_000, 1_070_000)
            .boxed()
            .toList());

        ids.add(itemIds.get(0));
        ids.add(itemIds.get(2));

        List<DataTableRowFilter> filters = List.of(filter("id", Operation.IN, ids));

        assertEquals(List.of(itemIds.get(0), itemIds.get(2)), findItemIds(filters, null));

        List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteRows(
            itemsId, DataTableRowConditions.of(filters), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(itemIds.get(0), itemIds.get(2)), deletedDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
        assertEquals(List.of(itemIds.get(1), itemIds.get(3), itemIds.get(4)), findItemIds(List.of(), null));
    }

    @Test
    void testInValuesOverSeveralBindParametersStillNeedTheOtherConditionsOfTheGroup() {
        List<Object> ids = new ArrayList<>(List.of(itemIds.get(0), itemIds.get(2)));

        ids.addAll(
            LongStream.rangeClosed(1_000_000, 1_070_000)
                .boxed()
                .toList());

        DataTableRowConditions conditions = DataTableRowConditions.of(
            List.of(filter("id", Operation.IN, ids), filter("title", Operation.EQUALS, "Apple")));

        List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
            itemsId, conditions, Map.of("amount", 1), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(itemIds.get(0)), updatedDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());

        List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteRows(
            itemsId, conditions, DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(itemIds.get(0)), deletedDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
        assertEquals(
            List.of(itemIds.get(1), itemIds.get(2), itemIds.get(3), itemIds.get(4)), findItemIds(List.of(), null));
        assertEquals(List.of(itemIds.get(2)), findItemIds(List.of(filter("amount", Operation.EQUALS, 20)), null));
    }

    @Test
    void testDateTimesWithAnOffsetAreConvertedToUtc() {
        assertEquals(
            List.of(typedIds.get(1)),
            findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-02-10T10:00:00+02:00"))));
        assertEquals(
            List.of(typedIds.get(1)),
            findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-02-10T08:00:00Z"))));

        dataTableRowService.updateRows(
            typedId, DataTableRowConditions.of(List.of(filter("active", Operation.EQUALS, true))),
            Map.of("created", "2026-03-01T11:30:00+02:00"), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(typedIds.get(0)),
            findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-03-01T09:30:00"))));
    }

    @Test
    void testFindRowsIsEmptyAndIsNotEmpty() {
        assertEquals(List.of(itemIds.get(4)), findItemIds(List.of(filter("title", Operation.EMPTY, null)), null));
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(1), itemIds.get(2), itemIds.get(3)),
            findItemIds(List.of(filter("title", Operation.NOT_EMPTY, null)), null));
    }

    @Test
    void testFindRowsCombinesFiltersWithAnd() {
        assertEquals(
            List.of(itemIds.get(1)),
            findItemIds(
                List.of(filter("title", Operation.STARTS_WITH, "a"), filter("amount", Operation.GREATER, 5)),
                null));
    }

    @Test
    void testFindRowsMatchesAnyAndCondition() {
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(2)),
            findItemIdsMatchingAny(
                List.of(
                    List.of(filter("title", Operation.EQUALS, "Banana")),
                    List.of(filter("amount", Operation.LESS, 10)))));
        assertEquals(
            List.of(itemIds.get(1), itemIds.get(2)),
            findItemIdsMatchingAny(
                List.of(
                    List.of(filter("title", Operation.STARTS_WITH, "a"), filter("amount", Operation.GREATER, 5)),
                    List.of(filter("title", Operation.EQUALS, "Banana")))));
    }

    @Test
    void testFindRowsFiltersById() {
        assertEquals(
            List.of(itemIds.get(1)), findItemIds(List.of(filter("id", Operation.EQUALS, itemIds.get(1))), null));
    }

    @Test
    void testFindRowsSortsAndPaginates() {
        assertEquals(
            List.of(itemIds.get(3), itemIds.get(2), itemIds.get(4), itemIds.get(1), itemIds.get(0)),
            findItemIds(List.of(), new DataTableRowSort("amount", Direction.DESC)));

        List<DataTableRow> dataTableRows = dataTableRowService.findRows(
            itemsId, DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER, 5))),
            List.of(new DataTableRowSort("amount", Direction.ASC)), 2, 1, DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(itemIds.get(4), itemIds.get(2)),
            dataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
    }

    @Test
    void testHostileColumnNamesAreRejected() {
        for (String columnName : List.of("title\" OR \"1\"=\"1", "title; DROP TABLE items")) {
            assertMessageContains(
                "Unknown column", () -> findItemIds(List.of(filter(columnName, Operation.EQUALS, "x")), null));
            assertMessageContains(
                "Unknown column",
                () -> findItemIds(List.of(), new DataTableRowSort(columnName, Direction.ASC)));
            assertMessageContains(
                "Unknown column",
                () -> dataTableRowService.updateRows(
                    itemsId, toConditions(List.of(filter("title", Operation.EQUALS, "Apple"))),
                    Map.of(columnName, "x"), DEV_ENVIRONMENT_ID));
        }

        assertEquals(5, findItemIds(List.of(), null).size());
        assertEquals(
            List.of(itemIds.getFirst()), findItemIds(List.of(filter("title", Operation.EQUALS, "Apple")), null));
        assertTrue(getWebhookEvents(DataTableWebhookType.RECORD_UPDATED).isEmpty());
    }

    @Test
    void testFindRowsRejectsInvalidFilters() {
        assertMessageContains(
            "Unknown column: missing", () -> findItemIds(List.of(filter("missing", Operation.EQUALS, "x")), null));
        assertMessageContains(
            "Unknown column: missing",
            () -> findItemIds(List.of(), new DataTableRowSort("missing", Direction.ASC)));
        assertMessageContains(
            "only supported on text columns",
            () -> findItemIds(List.of(filter("amount", Operation.CONTAINS, "1")), null));
        assertMessageContains(
            "only supported on text columns",
            () -> findItemIds(List.of(filter("amount", Operation.CONTAINS_IGNORE_CASE, "1")), null));
        assertMessageContains(
            "requires a value", () -> findItemIds(List.of(filter("amount", Operation.EQUALS, null)), null));
        assertMessageContains(
            "requires exactly two values",
            () -> findItemIds(List.of(filter("amount", Operation.BETWEEN, List.of(1))), null));
        assertMessageContains(
            "requires every value to be set",
            () -> findItemIds(List.of(filter("amount", Operation.BETWEEN, Arrays.asList(1, null))), null));
        assertMessageContains(
            "requires a list of values", () -> findItemIds(List.of(filter("amount", Operation.IN, 1)), null));
        assertMessageContains(
            "requires at least one value", () -> findItemIds(List.of(filter("amount", Operation.IN, List.of())), null));
        assertMessageContains(
            "requires a single value, not a list",
            () -> findItemIds(List.of(filter("title", Operation.NOT_EQUALS, List.of("a", "b"))), null));
        assertMessageContains(
            "requires single values, not lists or objects",
            () -> findItemIds(List.of(filter("title", Operation.IN, List.of(List.of("a")))), null));
    }

    @Test
    void testFindRowsRejectsNegativePaging() {
        assertMessageContains(
            "must not be negative",
            () -> dataTableRowService.findRows(itemsId, DataTableRowConditions.matchAll(), List.of(), -1, 0,
                DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "must not be negative",
            () -> dataTableRowService.findRows(itemsId, DataTableRowConditions.matchAll(), List.of(), 10, -1,
                DEV_ENVIRONMENT_ID));
    }

    @Test
    void testFindRowsRejectsWholeNumbersForDateColumns() {
        assertMessageContains(
            "Value '2025' is not a valid date for column 'due'; use an ISO format",
            () -> findTypedIds(List.of(filter("due", Operation.GREATER, "2025"))));
        assertMessageContains(
            "Value '20250101' is not a valid date_time for column 'created'",
            () -> findTypedIds(List.of(filter("created", Operation.LESS, "20250101"))));
        assertMessageContains(
            "Value '1760000000' is not a valid date for column 'due'; use an ISO format",
            () -> findTypedIds(List.of(filter("due", Operation.GREATER, 1760000000L))));
        assertMessageContains(
            "Value '20250101' is not a valid date_time for column 'created'",
            () -> findTypedIds(List.of(filter("created", Operation.LESS, 20250101))));
        assertMessageContains(
            "Value '1760000000' is not a valid date for column 'due'",
            () -> findTypedIds(List.of(filter("due", Operation.IN, List.of("2026-01-10", 1760000000)))));
    }

    @Test
    void testDeleteRowsRejectsNumbersForDateColumnsWithoutChangingRows() {
        DataTableRowConditions conditions = DataTableRowConditions.of(
            List.of(filter("due", Operation.GREATER, 1760000000L)));

        assertMessageContains(
            "is not a valid date for column 'due'",
            () -> dataTableRowService.deleteRows(typedId, conditions, DEV_ENVIRONMENT_ID));

        assertEquals(typedIds, findTypedIds(List.of()));
        assertEquals(List.of(typedIds.get(1)), findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-02-10"))));
    }

    @Test
    void testInsertRowAndUpdateRowsReadWholeNumbersForDateColumnsAsUtcEpochMilliseconds() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            typedId, Map.of("due", 1769817600000L, "created", "1769846400000"), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(dataTableRow.id()), findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-01-31"))));
        assertEquals(
            List.of(dataTableRow.id()),
            findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-01-31T08:00:00Z"))));

        dataTableRowService.updateRows(
            typedId, DataTableRowConditions.of(List.of(filter("id", Operation.EQUALS, dataTableRow.id()))),
            Map.of("created", 1769850000000L), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(dataTableRow.id()),
            findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-01-31T09:00:00"))));
    }

    @Test
    void testDateObjectsAreStoredInUtcWhateverTheDefaultZone() {
        TimeZone defaultTimeZone = TimeZone.getDefault();

        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Zagreb"));

            DataTableRow fromDate = dataTableRowService.insertRow(
                typedId,
                Map.of(
                    "due", Date.from(Instant.parse("2026-01-31T23:30:00Z")),
                    "created", Date.from(Instant.parse("2026-01-31T08:00:00Z"))),
                DEV_ENVIRONMENT_ID);
            DataTableRow fromTimestamp = dataTableRowService.insertRow(
                typedId, Map.of("created", Timestamp.from(Instant.parse("2026-01-31T09:00:00Z"))),
                DEV_ENVIRONMENT_ID);
            DataTableRow fromText = dataTableRowService.insertRow(
                typedId, Map.of("created", "2026-01-31T10:00:00Z"), DEV_ENVIRONMENT_ID);

            assertEquals(
                List.of(fromDate.id()), findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-01-31"))));
            assertEquals(
                List.of(fromDate.id()),
                findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-01-31T08:00:00"))));
            assertEquals(
                List.of(fromTimestamp.id()),
                findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-01-31T09:00:00"))));
            assertEquals(
                List.of(fromText.id()),
                findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-01-31T10:00:00"))));
        } finally {
            TimeZone.setDefault(defaultTimeZone);
        }
    }

    @Test
    void testDateTimeReadBackAndWrittenAgainKeepsItsValueWhateverTheDefaultZone() {
        TimeZone defaultTimeZone = TimeZone.getDefault();

        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Zagreb"));

            DataTableRow insertedRow = dataTableRowService.insertRow(
                typedId, Map.of("created", "2026-01-31T08:00:00"), DEV_ENVIRONMENT_ID);

            DataTableRow readRow = Objects.requireNonNull(
                dataTableRowService.getRow(typedId, insertedRow.id(), DEV_ENVIRONMENT_ID));

            Map<String, Object> readValues = readRow.values();

            Timestamp created = (Timestamp) readValues.get("created");

            assertEquals(Instant.parse("2026-01-31T08:00:00Z"), created.toInstant());

            dataTableRowService.updateRow(
                typedId, insertedRow.id(), Map.of("created", created), DEV_ENVIRONMENT_ID);
            dataTableRowService.updateRow(
                typedId, insertedRow.id(), Map.of("created", created.getTime()), DEV_ENVIRONMENT_ID);

            assertEquals(
                List.of(insertedRow.id()),
                findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-01-31T08:00:00"))));
            assertEquals(
                List.of(insertedRow.id()), findTypedIds(List.of(filter("created", Operation.EQUALS, created))));
        } finally {
            TimeZone.setDefault(defaultTimeZone);
        }
    }

    @Test
    void testFindRowsRejectsDatesThatDoNotExist() {
        assertMessageContains(
            "Value '2026-02-30' is not a valid date for column 'due'",
            () -> findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-02-30"))));
        assertMessageContains(
            "Value '2026-2-30' is not a valid date for column 'due'",
            () -> findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-2-30"))));
        assertMessageContains(
            "Value '2026-02-30 08:00:00' is not a valid date_time for column 'created'",
            () -> findTypedIds(List.of(filter("created", Operation.EQUALS, "2026-02-30 08:00:00"))));
        assertMessageContains(
            "Value '2026-04-31T08:00:00' is not a valid date_time for column 'created'",
            () -> findTypedIds(List.of(filter("created", Operation.LESS, "2026-04-31T08:00:00"))));
    }

    @Test
    void testDeleteRowsAndUpdateRowsRejectDatesThatDoNotExistWithoutChangingRows() {
        assertMessageContains(
            "Value '2026-02-30' is not a valid date for column 'due'",
            () -> dataTableRowService.deleteRows(
                typedId, DataTableRowConditions.of(List.of(filter("due", Operation.EQUALS, "2026-02-30"))),
                DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Value '2026-02-30' is not a valid date for column 'due'",
            () -> dataTableRowService.updateRows(
                typedId, DataTableRowConditions.of(List.of(filter("price", Operation.NOT_EMPTY, null))),
                Map.of("due", "2026-02-30"), DEV_ENVIRONMENT_ID));

        assertEquals(typedIds, findTypedIds(List.of()));
        assertEquals(List.of(typedIds.get(1)), findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-02-10"))));
    }

    @Test
    void testFindRowsComparesDateColumnsWithTheUtcDateOfADateTime() {
        assertEquals(
            List.of(typedIds.get(0)),
            findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-01-09T23:30:00-05:00"))));
        assertEquals(
            List.of(), findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-01-10T23:30:00-05:00"))));
        assertEquals(
            List.of(typedIds.get(1)),
            findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-02-11T03:00:00+05:00"))));
        assertEquals(
            List.of(typedIds.get(0)), findTypedIds(List.of(filter("due", Operation.EQUALS, "2026-01-10 23:30"))));
    }

    @Test
    void testFindRowsTreatsEmptyTextAsEmpty() {
        insertItem("", 50);

        assertEquals(
            List.of(itemIds.get(4), itemIds.get(5)),
            findItemIds(List.of(filter("title", Operation.EMPTY, null)), null));
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(1), itemIds.get(2), itemIds.get(3)),
            findItemIds(List.of(filter("title", Operation.NOT_EMPTY, null)), null));
    }

    @Test
    void testFindRowsRejectsBlankValues() {
        for (Operation operation : List.of(
            Operation.EQUALS, Operation.EQUALS_IGNORE_CASE, Operation.NOT_EQUALS, Operation.CONTAINS,
            Operation.CONTAINS_IGNORE_CASE, Operation.NOT_CONTAINS, Operation.STARTS_WITH, Operation.ENDS_WITH)) {

            assertMessageContains(
                "requires a value", () -> findItemIds(List.of(filter("title", operation, "")), null));
            assertMessageContains(
                "requires a value", () -> findItemIds(List.of(filter("title", operation, "   ")), null));
        }

        assertMessageContains(
            "requires every value to be set",
            () -> findItemIds(List.of(filter("title", Operation.IN, List.of("Apple", ""))), null));
    }

    @Test
    void testFindRowsRejectsValuesInvalidForTheColumnType() {
        assertMessageContains(
            "Value 'abc' is not a valid integer for column 'amount'",
            () -> findItemIds(List.of(filter("amount", Operation.GREATER, "abc")), null));
        assertMessageContains(
            "Value '10.5' is not a valid integer",
            () -> findItemIds(List.of(filter("amount", Operation.LESS, "10.5")), null));
        assertMessageContains(
            "Value '5.5' is not a valid integer",
            () -> findItemIds(List.of(filter("id", Operation.EQUALS, 5.5)), null));
        assertMessageContains(
            "Value '99999999999999999999' is not a valid integer",
            () -> findItemIds(List.of(filter("amount", Operation.EQUALS, "99999999999999999999")), null));
        assertMessageContains(
            "Value 'ture' is not a valid boolean for column 'active'",
            () -> findTypedIds(List.of(filter("active", Operation.EQUALS, "ture"))));
        assertMessageContains(
            "Value '31/12/2026' is not a valid date for column 'due'",
            () -> findTypedIds(List.of(filter("due", Operation.GREATER, "31/12/2026"))));
        assertMessageContains(
            "Value 'cheap' is not a valid number for column 'price'",
            () -> findTypedIds(List.of(filter("price", Operation.LESS, "cheap"))));
    }

    @Test
    void testFindRowsComparesIntegersGivenAsWholeDecimals() {
        assertEquals(List.of(itemIds.get(1)), findItemIds(List.of(filter("amount", Operation.EQUALS, "10.0")), null));
    }

    @Test
    void testFindRowsFiltersBooleanNumberDateAndDateTimeColumns() {
        assertEquals(List.of(typedIds.get(0)), findTypedIds(List.of(filter("active", Operation.EQUALS, "yes"))));
        assertEquals(List.of(typedIds.get(1)), findTypedIds(List.of(filter("active", Operation.EQUALS, false))));
        assertEquals(
            List.of(typedIds.get(0), typedIds.get(2)),
            findTypedIds(List.of(filter("active", Operation.NOT_EQUALS, "false"))));
        assertEquals(List.of(typedIds.get(0)), findTypedIds(List.of(filter("price", Operation.LESS, "2.5"))));
        assertEquals(
            List.of(typedIds.get(1)), findTypedIds(List.of(filter("due", Operation.GREATER, "2026-01-31"))));
        assertEquals(
            List.of(typedIds.get(0), typedIds.get(1)),
            findTypedIds(List.of(filter("due", Operation.BETWEEN, List.of("2026-01-10", "2026-02-10")))));
        assertEquals(
            List.of(typedIds.get(1)),
            findTypedIds(List.of(filter("created", Operation.GREATER_EQUALS, "2026-02-10T08:00:00"))));
        assertEquals(List.of(typedIds.get(2)), findTypedIds(List.of(filter("due", Operation.EMPTY, null))));
        assertEquals(
            List.of(typedIds.get(0), typedIds.get(1)),
            findTypedIds(List.of(filter("price", Operation.NOT_EMPTY, null))));
    }

    @Test
    void testErrorsAboutOneColumnNameTheStoredColumn() {
        assertColumnException(
            "title", "Value for column 'title' must be a single value, not a list or an object",
            () -> dataTableRowService.insertRow(itemsId, Map.of("TITLE", List.of("a")), DEV_ENVIRONMENT_ID));
        assertColumnException(
            "amount", "Value 'abc' is not a valid integer for column 'amount'",
            () -> dataTableRowService.updateRow(
                itemsId, itemIds.getFirst(), Map.of("Amount", "abc"), DEV_ENVIRONMENT_ID));
        assertColumnException(
            "due", "Value '5' is not a valid date for column 'due'; use an ISO format such as 2026-01-31",
            () -> findTypedIds(List.of(filter("DUE", Operation.EQUALS, 5))));
        assertColumnException(
            "due", "Value '2026-02-30' is not a valid date for column 'due'",
            () -> findTypedIds(List.of(filter("Due", Operation.EQUALS, "2026-02-30"))));
        assertColumnException(
            "id", "Value 'abc' is not a valid integer for column 'id'",
            () -> findItemIds(List.of(filter("ID", Operation.EQUALS, "abc")), null));
        assertColumnException(
            "amount", "Filter operation CONTAINS is only supported on text columns, but column 'amount' is INTEGER",
            () -> findItemIds(List.of(filter("AMOUNT", Operation.CONTAINS, "1")), null));
        assertColumnException(
            "amount", "Filter on column 'amount' with operation BETWEEN has Value 9 after To Value 1",
            () -> findItemIds(List.of(filter("Amount", Operation.BETWEEN, List.of(9, 1))), null));

        DataTableRowSummary dataTableRowSummary = new DataTableRowSummary(
            List.of(), List.of(new Measure("total", Function.SUM, "TITLE")), List.of(), 1, ZoneOffset.UTC);

        assertColumnException(
            "title", "The function SUM does not fit column 'title' of type STRING; it fits columns of type",
            () -> dataTableRowService.summarizeRows(
                itemsId, DataTableRowConditions.matchAll(), dataTableRowSummary, Duration.ofSeconds(10),
                DEV_ENVIRONMENT_ID));
    }

    @Test
    void testErrorsThatListOtherColumnsAreNotAboutOneColumn() {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> findItemIds(List.of(filter("missing", Operation.EQUALS, "x")), null));

        assertFalse(illegalArgumentException instanceof DataTableColumnException);
    }

    @Test
    void testMissingTableIsReportedByItsId() {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> dataTableRowService.findRows(
                itemsId, DataTableRowConditions.matchAll(), List.of(), 100, 0, STAGE_ENVIRONMENT_ID));

        assertEquals(
            "Data table " + itemsId + " not found in this environment", illegalArgumentException.getMessage());
    }

    @Test
    void testFindRowsSortsRowsWithoutValueLastAndBreaksTiesById() {
        insertItem("Cherry", 10);

        List<List<DataTableRowFilter>> collationSafeTitles = List.of(
            List.of(filter("title", Operation.IN, List.of("Apple", "Banana", "Cherry"))),
            List.of(filter("title", Operation.EMPTY, null)));

        assertEquals(
            List.of(itemIds.get(0), itemIds.get(2), itemIds.get(5), itemIds.get(4)),
            findItemIdsMatchingAny(collationSafeTitles, new DataTableRowSort("title", Direction.ASC)));
        assertEquals(
            List.of(itemIds.get(5), itemIds.get(2), itemIds.get(0), itemIds.get(4)),
            findItemIdsMatchingAny(collationSafeTitles, new DataTableRowSort("title", Direction.DESC)));
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(1), itemIds.get(5), itemIds.get(4), itemIds.get(2), itemIds.get(3)),
            findItemIds(List.of(), new DataTableRowSort("amount", Direction.ASC)));
        assertEquals(
            List.of(itemIds.get(3), itemIds.get(2), itemIds.get(4), itemIds.get(1), itemIds.get(5), itemIds.get(0)),
            findItemIds(List.of(), new DataTableRowSort("amount", Direction.DESC)));
    }

    @Test
    void testFindRowsBindsParametersOfSeveralGroupsInOrder() {
        List<DataTableRow> dataTableRows = dataTableRowService.findRows(
            itemsId,
            DataTableRowConditions.anyOf(
                List.of(
                    List.of(
                        filter("amount", Operation.IN, List.of(5, 20)), filter("title", Operation.NOT_EMPTY, null)),
                    List.of(filter("amount", Operation.BETWEEN, List.of(25, 35))))),
            List.of(new DataTableRowSort("amount", Direction.DESC)), 2, 1, DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(itemIds.get(2), itemIds.get(0)),
            dataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
    }

    @Test
    void testFindRowsKeepsSpacesInTextMatchValues() {
        insertItem("Big Apple", 40);

        assertEquals(
            List.of(itemIds.get(5)), findItemIds(List.of(filter("title", Operation.CONTAINS, " Apple")), null));
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(5)),
            findItemIds(List.of(filter("title", Operation.ENDS_WITH, "Apple")), null));
        assertEquals(List.of(), findItemIds(List.of(filter("title", Operation.STARTS_WITH, "Apple ")), null));
    }

    @Test
    void testFindRowsRejectsNonFiniteAndArrayValues() {
        assertMessageContains(
            "Value 'NaN' is not a valid number for column 'price'",
            () -> findTypedIds(List.of(filter("price", Operation.EQUALS, Double.NaN))));
        assertMessageContains(
            "Value 'Infinity' is not a valid number for column 'price'",
            () -> findTypedIds(List.of(filter("price", Operation.GREATER, Double.POSITIVE_INFINITY))));
        assertMessageContains(
            "requires a single value, not a list or an object",
            () -> findItemIds(List.of(filter("title", Operation.EQUALS, new String[] {
                "Apple"
            })), null));
    }

    @Test
    void testFindRowsMatchesBackslashLiterally() {
        insertItem("a\\b", 40);

        assertEquals(
            List.of(itemIds.get(5)), findItemIds(List.of(filter("title", Operation.CONTAINS, "\\")), null));
    }

    @Test
    void testDeleteRowsDeletesEveryMatchingRow() {
        List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteRows(
            itemsId, DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER, 10))), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(itemIds.get(2), itemIds.get(3), itemIds.get(4)),
            deletedDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
        assertEquals("Banana", deletedDataTableRows.getFirst()
            .values()
            .get("title"));
        assertEquals(List.of(itemIds.get(0), itemIds.get(1)), findItemIds(List.of(), null));

        List<DataTableWebhookEvent> dataTableWebhookEvents = getWebhookEvents(DataTableWebhookType.RECORD_DELETED);

        assertEquals(1, dataTableWebhookEvents.size());

        DataTableWebhookEvent dataTableWebhookEvent = dataTableWebhookEvents.getFirst();

        assertEquals(itemsId, dataTableWebhookEvent.getDataTableId());
        assertEquals(DEV_ENVIRONMENT_ID, dataTableWebhookEvent.getEnvironmentId());

        assertEquals(deletedDataTableRows, dataTableWebhookEvent.getRows());
    }

    @Test
    void testDeleteRowsAndUpdateRowsLeaveOtherEnvironmentsUnchanged() {
        dataTableService.createTable(
            null, "items", null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.INTEGER)),
            STAGE_ENVIRONMENT_ID);

        DataTableRow stageDataTableRow = dataTableRowService.insertRow(
            itemsId, Map.of("title", "Stage", "amount", 50), STAGE_ENVIRONMENT_ID);

        DataTableRowConditions conditions = DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER, 0)));

        dataTableRowService.updateRows(itemsId, conditions, Map.of("title", "changed"), DEV_ENVIRONMENT_ID);
        dataTableRowService.deleteRows(itemsId, conditions, DEV_ENVIRONMENT_ID);

        assertEquals(List.of(), findItemIds(List.of(), null));

        List<DataTableRow> stageDataTableRows = dataTableRowService.listRows(itemsId, 10, 0, STAGE_ENVIRONMENT_ID);

        assertEquals(List.of(stageDataTableRow), stageDataTableRows);
    }

    @Test
    void testDeleteRowsWithoutMatchDeletesNothing() {
        assertEquals(
            List.of(),
            dataTableRowService.deleteRows(
                itemsId, DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER, 100))),
                DEV_ENVIRONMENT_ID));
        assertEquals(itemIds, findItemIds(List.of(), null));
        assertEquals(List.of(), getWebhookEvents(DataTableWebhookType.RECORD_DELETED));
    }

    @Test
    void testDeleteRowsRejectsMissingConditionsAndInvalidFilters() {
        assertMessageContains(
            "At least one condition is required",
            () -> dataTableRowService.deleteRows(itemsId, DataTableRowConditions.matchAll(), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "At least one condition is required",
            () -> dataTableRowService.deleteRows(itemsId + 1000, DataTableRowConditions.matchAll(),
                DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "requires a value",
            () -> dataTableRowService.deleteRows(
                itemsId, DataTableRowConditions.of(List.of(filter("title", Operation.CONTAINS, ""))),
                DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Unknown column: missing",
            () -> dataTableRowService.deleteRows(
                itemsId, DataTableRowConditions.of(List.of(filter("missing", Operation.EQUALS, "x"))),
                DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "only supported on text columns",
            () -> dataTableRowService.deleteRows(
                itemsId, DataTableRowConditions.of(List.of(filter("amount", Operation.STARTS_WITH, "1"))),
                DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Value 'abc' is not a valid integer for column 'amount'",
            () -> dataTableRowService.deleteRows(
                itemsId, DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER, "abc"))),
                DEV_ENVIRONMENT_ID));

        assertEquals(itemIds, findItemIds(List.of(), null));
        assertEquals(List.of(), getWebhookEvents(DataTableWebhookType.RECORD_DELETED));
    }

    @Test
    void testBetweenRejectsAValueAfterToValueOnlyOnNonTextColumns() {
        assertMessageContains(
            "Filter on column 'amount' with operation BETWEEN has Value 30 after To Value 10",
            () -> findItemIds(List.of(filter("amount", Operation.BETWEEN, List.of(30, 10))), null));

        assertEquals(List.of(), findItemIds(List.of(filter("title", Operation.BETWEEN, List.of("z", "a"))), null));
    }

    @Test
    void testDeleteAllRowsDeletesEveryRowAndPublishesOneEvent() {
        List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteAllRows(itemsId, DEV_ENVIRONMENT_ID);

        assertEquals(
            itemIds, deletedDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
        assertEquals(List.of(), findItemIds(List.of(), null));

        List<DataTableWebhookEvent> dataTableWebhookEvents = getWebhookEvents(DataTableWebhookType.RECORD_DELETED);

        assertEquals(1, dataTableWebhookEvents.size());

        DataTableWebhookEvent dataTableWebhookEvent = dataTableWebhookEvents.getFirst();

        assertEquals(
            itemIds, dataTableWebhookEvent.getRows()
                .stream()
                .map(DataTableRow::id)
                .toList());
    }

    @Test
    void testDeleteAllRowsOfAnEmptyTablePublishesNothing() {
        assertEquals(List.of(), dataTableRowService.deleteAllRows(rowsId, DEV_ENVIRONMENT_ID));
        assertEquals(List.of(), getWebhookEvents(DataTableWebhookType.RECORD_DELETED));
    }

    @Test
    void testUpdateRowsUpdatesEveryMatchingRow() {
        List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
            itemsId, DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER_EQUALS, 20))),
            Map.of("title", "sold"),
            DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(itemIds.get(2), itemIds.get(3)),
            updatedDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
        assertTrue(updatedDataTableRows.stream()
            .allMatch(dataTableRow -> "sold".equals(dataTableRow.values()
                .get("title"))));
        assertEquals(
            List.of(itemIds.get(2), itemIds.get(3)),
            findItemIds(List.of(filter("title", Operation.EQUALS, "sold")), null));
        assertEquals(
            "Apple", Objects.requireNonNull(dataTableRowService.getRow(itemsId, itemIds.get(0), DEV_ENVIRONMENT_ID))
                .values()
                .get("title"));

        List<DataTableWebhookEvent> dataTableWebhookEvents = getWebhookEvents(DataTableWebhookType.RECORD_UPDATED);

        assertEquals(1, dataTableWebhookEvents.size());

        DataTableWebhookEvent dataTableWebhookEvent = dataTableWebhookEvents.getFirst();

        assertEquals(itemsId, dataTableWebhookEvent.getDataTableId());
        assertEquals(DEV_ENVIRONMENT_ID, dataTableWebhookEvent.getEnvironmentId());

        assertEquals(updatedDataTableRows, dataTableWebhookEvent.getRows());
    }

    @Test
    void testUpdateRowsWithoutMatchUpdatesNothing() {
        assertEquals(
            List.of(),
            dataTableRowService.updateRows(
                itemsId, DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER, 100))),
                Map.of("title", "sold"),
                DEV_ENVIRONMENT_ID));
        assertEquals(List.of(), getWebhookEvents(DataTableWebhookType.RECORD_UPDATED));
    }

    @Test
    void testUpdateRowsRejectsInvalidInputWithoutChangingRows() {
        DataTableRowConditions conditions = DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER, 0)));

        assertMessageContains(
            "At least one condition is required",
            () -> dataTableRowService.updateRows(itemsId, DataTableRowConditions.matchAll(), Map.of("title", "x"),
                DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "At least one condition is required",
            () -> dataTableRowService.updateRows(itemsId + 1000, DataTableRowConditions.matchAll(),
                Map.of("title", "x"),
                DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "requires a value for at least one column",
            () -> dataTableRowService.updateRows(itemsId, conditions, Map.of(), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Unknown column(s): stauts",
            () -> dataTableRowService.updateRows(itemsId, conditions, Map.of("stauts", "x"), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Value 'abc' is not a valid integer for column 'amount'",
            () -> dataTableRowService.updateRows(itemsId, conditions, Map.of("amount", "abc"), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "The id column cannot be updated",
            () -> dataTableRowService.updateRows(
                itemsId, conditions, Map.of("id", 5, "title", "x"), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Value for column 'amount' is empty",
            () -> dataTableRowService.updateRows(itemsId, conditions, Map.of("amount", "  "), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Value for column 'title' is empty",
            () -> dataTableRowService.updateRows(itemsId, conditions, nullValue("title"), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "must be a single value, not a list",
            () -> dataTableRowService.updateRows(
                itemsId, conditions, Map.of("title", List.of("a")), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "must be a single value, not a list",
            () -> dataTableRowService.updateRows(
                itemsId, conditions, Map.of("title", new String[] {
                    "a"
                }), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Value 'NaN' is not a valid number for column 'price'",
            () -> dataTableRowService.updateRows(
                typedId, DataTableRowConditions.of(List.of(filter("price", Operation.NOT_EMPTY, null))),
                Map.of("price", Double.NaN), DEV_ENVIRONMENT_ID));
        assertMessageContains(
            "Column 'title' is given more than once",
            () -> dataTableRowService.updateRows(
                itemsId, conditions, Map.of("title", "x", "Title", "x"), DEV_ENVIRONMENT_ID));

        assertEquals(
            List.of(itemIds.get(1)), findItemIds(List.of(filter("amount", Operation.EQUALS, 10)), null));
        assertEquals(
            List.of(itemIds.get(0)), findItemIds(List.of(filter("title", Operation.EQUALS, "Apple")), null));
        assertEquals(List.of(), findItemIds(List.of(filter("title", Operation.EQUALS, "x")), null));
        assertEquals(List.of(), getWebhookEvents(DataTableWebhookType.RECORD_UPDATED));
    }

    @Test
    void testUpdateRowsSetsSeveralColumnsOnRowsMatchingAnyGroup() {
        List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
            itemsId,
            DataTableRowConditions.anyOf(
                List.of(
                    List.of(filter("amount", Operation.IN, List.of(5, 20))),
                    List.of(
                        filter("amount", Operation.BETWEEN, List.of(25, 35)),
                        filter("title", Operation.STARTS_WITH, "100")))),
            Map.of("title", "sold", "amount", 1), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(itemIds.get(0), itemIds.get(2), itemIds.get(3)),
            updatedDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
        assertEquals(
            List.of(itemIds.get(0), itemIds.get(2), itemIds.get(3)),
            findItemIds(
                List.of(filter("title", Operation.EQUALS, "sold"), filter("amount", Operation.EQUALS, 1)), null));
        assertEquals(
            List.of(itemIds.get(1), itemIds.get(4)),
            findItemIds(List.of(filter("amount", Operation.NOT_EQUALS, 1)), null));
    }

    @Test
    void testUpdateRowWithoutColumnValuesReturnsTheRow() {
        DataTableRow dataTableRow = dataTableRowService.updateRow(
            itemsId, itemIds.get(2), Map.of("id", 1), DEV_ENVIRONMENT_ID);

        assertEquals(itemIds.get(2), dataTableRow.id());
        assertEquals("Banana", dataTableRow.values()
            .get("title"));

        assertMessageContains(
            "Row not found",
            () -> dataTableRowService.updateRow(itemsId, Long.MAX_VALUE, Map.of(), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testUpdateRowIgnoresUnknownColumns() {
        DataTableRow dataTableRow = dataTableRowService.updateRow(
            itemsId, itemIds.get(0), Map.of("stauts", "x", "title", "Avocado"), DEV_ENVIRONMENT_ID);

        assertEquals("Avocado", dataTableRow.values()
            .get("title"));
        assertFalse(dataTableRow.values()
            .containsKey("stauts"));

        assertMessageContains(
            "Unknown column(s): stauts; available columns: title, amount",
            () -> dataTableRowService.updateRow(
                itemsId, itemIds.get(1), Map.of("stauts", "x"), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testUpdateRowRejectsInvalidValues() {
        assertMessageContains(
            "Value 'ture' is not a valid boolean",
            () -> dataTableRowService.updateRow(
                typedId, typedIds.get(0), Map.of("active", "ture"), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testUpdateRowClearsColumnsGivenNullOrBlankValues() {
        DataTableRow dataTableRow = dataTableRowService.updateRow(
            itemsId, itemIds.get(0), Map.of("amount", "  ", "title", ""), DEV_ENVIRONMENT_ID);

        assertNull(dataTableRow.values()
            .get("amount"));
        assertEquals("", dataTableRow.values()
            .get("title"));

        dataTableRow = dataTableRowService.updateRow(itemsId, itemIds.get(1), nullValue("amount"), DEV_ENVIRONMENT_ID);

        assertNull(dataTableRow.values()
            .get("amount"));
    }

    @Test
    void testInsertRowIgnoresUnknownColumns() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            itemsId, Map.of("stauts", "x", "title", "Pear"), DEV_ENVIRONMENT_ID);

        assertEquals("Pear", dataTableRow.values()
            .get("title"));
        assertFalse(dataTableRow.values()
            .containsKey("stauts"));

        List<DataTableRow> insertedDataTableRows = dataTableRowService.insertRows(
            itemsId, List.of(Map.of("stauts", "x", "title", "Plum"), Map.of("title", "Fig")), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of("Plum", "Fig"),
            insertedDataTableRows.stream()
                .map(insertedDataTableRow -> insertedDataTableRow.values()
                    .get("title"))
                .toList());
    }

    @Test
    void testInsertRowRejectsValuesThatNameOnlyUnknownColumns() {
        assertMessageContains(
            "Unknown column(s): stauts; available columns: title, amount",
            () -> dataTableRowService.insertRow(itemsId, Map.of("id", 1, "stauts", "x"), DEV_ENVIRONMENT_ID));

        assertMessageContains(
            "Record 2: Unknown column(s): stauts",
            () -> dataTableRowService.insertRows(
                itemsId, List.of(Map.of("title", "Plum"), Map.of("stauts", "x")), DEV_ENVIRONMENT_ID));

        assertEquals(itemIds, findItemIds(List.of(), null));
    }

    @Test
    void testInsertRowRejectsInvalidValues() {
        assertMessageContains(
            "Value 'abc' is not a valid integer for column 'amount'",
            () -> dataTableRowService.insertRow(itemsId, Map.of("amount", "abc"), DEV_ENVIRONMENT_ID));

        assertEquals(itemIds, findItemIds(List.of(), null));
    }

    @Test
    void testInsertRowIgnoresId() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            itemsId, Map.of("id", itemIds.getFirst(), "title", "copy"), DEV_ENVIRONMENT_ID);

        assertFalse(itemIds.contains(dataTableRow.id()));
        assertEquals("copy", dataTableRow.values()
            .get("title"));
    }

    @Test
    void testImportCsvImportsRowsAndLeavesBlankCellsEmpty() {
        dataTableRowService.importCsv(rowsId, "id,title,unknown\n7,first,x\n8,,y\n", DEV_ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(rowsId, 10, 0, DEV_ENVIRONMENT_ID);

        assertEquals(2, dataTableRows.size());
        assertEquals("first", dataTableRows.getFirst()
            .values()
            .get("title"));
        assertNull(dataTableRows.getLast()
            .values()
            .get("title"));
    }

    @Test
    void testInsertRowPublishesCreatedEventForRowWithValues() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();

        DataTableRow insertedDataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        List<DataTableWebhookEvent> createdEvents = getWebhookEvents(DataTableWebhookType.RECORD_CREATED);

        assertEquals(createdEventCount + 1, createdEvents.size());
        assertEquals(
            List.of(insertedDataTableRow), createdEvents.getLast()
                .getRows());
    }

    @Test
    void testInsertRowPublishesNoCreatedEventForEmptyRow() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();

        DataTableRow insertedDataTableRow = dataTableRowService.insertRow(rowsId, Map.of(), DEV_ENVIRONMENT_ID);

        assertStoredRow(insertedDataTableRow, null);
        assertEquals(createdEventCount, getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size());
    }

    @Test
    void testInsertRowsPublishesCreatedEventOnlyForRowsWithValues() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();

        List<DataTableRow> insertedDataTableRows = dataTableRowService.insertRows(
            itemsId, List.of(Map.of("title", "Pear"), nullValue("title")), DEV_ENVIRONMENT_ID);

        List<DataTableWebhookEvent> createdEvents = getWebhookEvents(DataTableWebhookType.RECORD_CREATED);

        assertEquals(2, insertedDataTableRows.size());
        assertEquals(createdEventCount + 1, createdEvents.size());
        assertEquals(
            List.of(insertedDataTableRows.getFirst()), createdEvents.getLast()
                .getRows());
    }

    @Test
    void testInsertRowsPublishesNoCreatedEventWhenEveryRowIsEmpty() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();

        dataTableRowService.insertRows(itemsId, List.of(Map.of(), nullValue("amount")), DEV_ENVIRONMENT_ID);

        assertEquals(createdEventCount, getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size());
    }

    @Test
    void testInsertRowsInsertsEveryRowAndPublishesOneEvent() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();

        List<DataTableRow> insertedDataTableRows = dataTableRowService.insertRows(
            itemsId, List.of(Map.of("title", "Pear", "amount", 1), Map.of("title", "Plum", "amount", "2")),
            DEV_ENVIRONMENT_ID);

        List<Long> insertedIds = insertedDataTableRows.stream()
            .map(DataTableRow::id)
            .toList();

        assertEquals(insertedIds, findItemIds(List.of(filter("title", Operation.IN, List.of("Pear", "Plum"))), null));

        List<DataTableWebhookEvent> createdEvents = getWebhookEvents(DataTableWebhookType.RECORD_CREATED);

        assertEquals(createdEventCount + 1, createdEvents.size());
        assertEquals(
            2, createdEvents.getLast()
                .getRows()
                .size());
    }

    @Test
    void testInsertRowsRejectsInvalidRowWithoutInsertingAnyRow() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> dataTableRowService.insertRows(
                itemsId, List.of(Map.of("title", "Pear", "amount", 1), Map.of("title", "Plum", "amount", "abc")),
                DEV_ENVIRONMENT_ID));

        assertEquals(
            "Record 2: Value 'abc' is not a valid integer for column 'amount'; no record was inserted",
            ExceptionUtils.getRootCause(illegalArgumentException)
                .getMessage());

        assertEquals(itemIds, findItemIds(List.of(), null));
        assertEquals(createdEventCount, getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size());
    }

    @Test
    void testInsertRowsNamesTheRecordThatTheDatabaseRejectsWithoutInsertingAnyRow() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();

        DataIntegrityViolationException dataIntegrityViolationException = assertThrows(
            DataIntegrityViolationException.class,
            () -> dataTableRowService.insertRows(
                itemsId, List.of(Map.of("title", "Pear"), Map.of("amount", 3_000_000_000L)), DEV_ENVIRONMENT_ID));

        assertEquals(
            "Record 2: ERROR: integer out of range; no record was inserted",
            ExceptionUtils.getRootCause(dataIntegrityViolationException)
                .getMessage());
        assertEquals(itemIds, findItemIds(List.of(), null));
        assertEquals(createdEventCount, getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size());
    }

    @Test
    void testImportCsvRejectsInvalidCellWithoutImportingAnyRow() {
        assertMessageContains(
            "CSV line 3: Value 'abc' is not a valid integer for column 'amount'; no row was imported",
            () -> dataTableRowService.importCsv(
                itemsId, "title,amount\nPear,1\nPlum,abc\nFig,2\n", DEV_ENVIRONMENT_ID));

        assertEquals(itemIds, findItemIds(List.of(), null));
    }

    @Test
    void testImportCsvRejectsHeaderThatMatchesNoColumnWithoutImportingAnyRow() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();

        assertMessageContains(
            "CSV header [title;amount] matches no column of data table " + itemsId,
            () -> dataTableRowService.importCsv(itemsId, "title;amount\nPear;1\nPlum;2\n", DEV_ENVIRONMENT_ID));

        assertEquals(itemIds, findItemIds(List.of(), null));
        assertEquals(createdEventCount, getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size());
    }

    @Test
    void testUpdateRowsSetsTypedColumns() {
        List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
            typedId, DataTableRowConditions.of(List.of(filter("active", Operation.NOT_EMPTY, null))),
            Map.of("active", "no", "price", "3.25", "due", "2026-03-01", "created", "2026-03-01T09:30:00"),
            DEV_ENVIRONMENT_ID);

        List<Long> expectedIds = typedIds.subList(0, 2);

        assertEquals(
            expectedIds, updatedDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());

        List<DataTableRow> matchingDataTableRows = dataTableRowService.findRows(
            typedId,
            DataTableRowConditions.of(
                List.of(
                    filter("active", Operation.EQUALS, false), filter("price", Operation.EQUALS, "3.25"),
                    filter("due", Operation.EQUALS, "2026-03-01"),
                    filter("created", Operation.EQUALS, "2026-03-01T09:30:00"))),
            List.of(), 100, 0, DEV_ENVIRONMENT_ID);

        assertEquals(
            expectedIds, matchingDataTableRows.stream()
                .map(DataTableRow::id)
                .toList());
    }

    @Test
    void testExportCsvCanBeImportedAgain() {
        String csv = dataTableRowService.exportCsv(typedId, DEV_ENVIRONMENT_ID);

        dataTableRowService.importCsv(typedId, csv, DEV_ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(typedId, 10, 0, DEV_ENVIRONMENT_ID);

        assertEquals(5, dataTableRows.size());
        assertEquals(
            dataTableRows.get(0)
                .values(),
            dataTableRows.get(3)
                .values());
        assertEquals(
            dataTableRows.get(1)
                .values(),
            dataTableRows.get(4)
                .values());
    }

    @Test
    void testInsertRowWithAnExternalIdReturnsItOutsideTheValues() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "a"), "ORD-1", DEV_ENVIRONMENT_ID);

        assertEquals("ORD-1", dataTableRow.externalId());
        assertEquals(Map.of("title", "a"), dataTableRow.values());

        DataTableRow readDataTableRow = dataTableRowService.getRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID);

        assertNotNull(readDataTableRow);
        assertEquals("ORD-1", readDataTableRow.externalId());
        assertEquals(Map.of("title", "a"), readDataTableRow.values());
    }

    @Test
    void testInsertRowWithoutAnExternalIdLeavesItNull() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(rowsId, Map.of("title", "a"), DEV_ENVIRONMENT_ID);

        assertNull(dataTableRow.externalId());
    }

    @Test
    void testInsertRowIgnoresAnExternalIdPassedAsAValue() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "a", "external_id", "ORD-1"), DEV_ENVIRONMENT_ID);

        assertNull(dataTableRow.externalId());
        assertEquals(Map.of("title", "a"), dataTableRow.values());
    }

    @Test
    void testFetchRowByExternalId() {
        dataTableRowService.insertRow(rowsId, Map.of("title", "a"), "ORD-1", DEV_ENVIRONMENT_ID);
        dataTableRowService.insertRow(rowsId, Map.of("title", "b"), "ORD-2", DEV_ENVIRONMENT_ID);

        Optional<DataTableRow> dataTableRowOptional = dataTableRowService.fetchRowByExternalId(
            rowsId, "ORD-2", DEV_ENVIRONMENT_ID);

        assertTrue(dataTableRowOptional.isPresent());
        assertEquals("b", dataTableRowOptional.get()
            .values()
            .get("title"));
        assertTrue(
            dataTableRowService.fetchRowByExternalId(rowsId, "missing", DEV_ENVIRONMENT_ID)
                .isEmpty());
    }

    @Test
    void testFindRowsFiltersAndSortsByExternalId() {
        dataTableRowService.insertRow(rowsId, Map.of("title", "a"), "ORD-2", DEV_ENVIRONMENT_ID);
        dataTableRowService.insertRow(rowsId, Map.of("title", "b"), "ORD-1", DEV_ENVIRONMENT_ID);
        dataTableRowService.insertRow(rowsId, Map.of("title", "c"), DEV_ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = dataTableRowService.findRows(
            rowsId, DataTableRowConditions.of(List.of(filter("external_id", Operation.STARTS_WITH, "ORD-"))),
            List.of(new DataTableRowSort("external_id", Direction.ASC)), 10, 0, DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of("ORD-1", "ORD-2"),
            dataTableRows.stream()
                .map(DataTableRow::externalId)
                .toList());
    }

    @Test
    void testInsertRowWithATakenExternalIdIsATypedConflict() {
        dataTableRowService.insertRow(rowsId, Map.of("title", "a"), "ORD-1", DEV_ENVIRONMENT_ID);

        DataTableException dataTableException = assertThrows(
            DataTableException.class,
            () -> dataTableRowService.insertRow(rowsId, Map.of("title", "b"), "ORD-1", DEV_ENVIRONMENT_ID));

        assertEquals(DataTableErrorType.ROW_EXTERNAL_ID_CONFLICT, dataTableException.getErrorType());
    }

    @Test
    void testUpdateRowSetsKeepsAndClearsTheExternalId() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(rowsId, Map.of("title", "a"), DEV_ENVIRONMENT_ID);

        DataTableRow keyedDataTableRow = dataTableRowService.updateRow(
            rowsId, dataTableRow.id(), Map.of(), new ExternalIdPatch("ORD-9"), DEV_ENVIRONMENT_ID);

        assertEquals("ORD-9", keyedDataTableRow.externalId());

        DataTableRow untouchedDataTableRow = dataTableRowService.updateRow(
            rowsId, dataTableRow.id(), Map.of("title", "b"), DEV_ENVIRONMENT_ID);

        assertEquals("ORD-9", untouchedDataTableRow.externalId());
        assertEquals("b", untouchedDataTableRow.values()
            .get("title"));

        DataTableRow clearedDataTableRow = dataTableRowService.updateRow(
            rowsId, dataTableRow.id(), Map.of(), new ExternalIdPatch(null), DEV_ENVIRONMENT_ID);

        assertNull(clearedDataTableRow.externalId());
    }

    @Test
    void testUpsertRowCreatesThenMerges() {
        int createdEventCount = getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size();
        int updatedEventCount = getWebhookEvents(DataTableWebhookType.RECORD_UPDATED).size();

        UpsertResult createdUpsertResult = dataTableRowService.upsertRow(
            rowsId, "ORD-1", Map.of("title", "a"), DEV_ENVIRONMENT_ID);

        assertTrue(createdUpsertResult.created());
        assertEquals("ORD-1", createdUpsertResult.row()
            .externalId());

        UpsertResult updatedUpsertResult = dataTableRowService.upsertRow(
            rowsId, "ORD-1", Map.of("title", "b"), DEV_ENVIRONMENT_ID);

        assertFalse(updatedUpsertResult.created());
        assertEquals(
            createdUpsertResult.row()
                .id(),
            updatedUpsertResult.row()
                .id());
        assertEquals("b", updatedUpsertResult.row()
            .values()
            .get("title"));
        assertEquals(1, dataTableRowService.countRows(rowsId, DataTableRowConditions.matchAll(), DEV_ENVIRONMENT_ID));
        assertEquals(createdEventCount + 1, getWebhookEvents(DataTableWebhookType.RECORD_CREATED).size());
        assertEquals(updatedEventCount + 1, getWebhookEvents(DataTableWebhookType.RECORD_UPDATED).size());
    }

    @Test
    void testUpsertRowWithoutValuesReturnsTheExistingRowUnchanged() {
        dataTableRowService.upsertRow(rowsId, "ORD-1", Map.of("title", "a"), DEV_ENVIRONMENT_ID);

        UpsertResult upsertResult = dataTableRowService.upsertRow(rowsId, "ORD-1", Map.of(), DEV_ENVIRONMENT_ID);

        assertFalse(upsertResult.created());
        assertEquals("a", upsertResult.row()
            .values()
            .get("title"));
    }

    @Test
    void testInsertRowsUpsertsKeyedRowsInOrder() {
        dataTableRowService.insertRow(rowsId, Map.of("title", "old"), "ORD-1", DEV_ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = dataTableRowService.insertRows(
            rowsId,
            List.of(new NewRow(Map.of("title", "new"), "ORD-1"), new NewRow(Map.of("title", "other"), "ORD-2")),
            CreateStrategy.UPSERT, DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of("new", "other"),
            dataTableRows.stream()
                .map(dataTableRow -> dataTableRow.values()
                    .get("title"))
                .toList());
        assertEquals(2, dataTableRowService.countRows(rowsId, DataTableRowConditions.matchAll(), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testInsertRowsUnderUpsertRequiresEveryExternalId() {
        DataTableException dataTableException = assertThrows(
            DataTableException.class,
            () -> dataTableRowService.insertRows(
                rowsId, List.of(new NewRow(Map.of("title", "a"), null)), CreateStrategy.UPSERT, DEV_ENVIRONMENT_ID));

        assertEquals(DataTableErrorType.ROW_EXTERNAL_ID_REQUIRED, dataTableException.getErrorType());
        assertEquals(0, dataTableRowService.countRows(rowsId, DataTableRowConditions.matchAll(), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testInsertRowsRollsBackOnATakenExternalId() {
        dataTableRowService.insertRow(rowsId, Map.of("title", "a"), "ORD-1", DEV_ENVIRONMENT_ID);

        DataTableException dataTableException = assertThrows(
            DataTableException.class,
            () -> dataTableRowService.insertRows(
                rowsId,
                List.of(new NewRow(Map.of("title", "b"), "ORD-2"), new NewRow(Map.of("title", "c"), "ORD-1")),
                CreateStrategy.INSERT, DEV_ENVIRONMENT_ID));

        assertEquals(DataTableErrorType.ROW_EXTERNAL_ID_CONFLICT, dataTableException.getErrorType());
        assertTrue(dataTableException.getMessage()
            .startsWith("Record 2: "));
        assertEquals(1, dataTableRowService.countRows(rowsId, DataTableRowConditions.matchAll(), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testCountRowsAppliesTheConditions() {
        assertEquals(
            2, dataTableRowService.countRows(
                itemsId, DataTableRowConditions.of(List.of(filter("amount", Operation.GREATER, 15))),
                DEV_ENVIRONMENT_ID));
        assertEquals(5, dataTableRowService.countRows(itemsId, DataTableRowConditions.matchAll(), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testFindRowsSortsByEverySortInOrder() {
        insertItem("Apple", 1);

        List<DataTableRow> dataTableRows = dataTableRowService.findRows(
            itemsId, DataTableRowConditions.of(List.of(filter("title", Operation.EQUALS, "Apple"))),
            List.of(new DataTableRowSort("title", Direction.ASC), new DataTableRowSort("amount", Direction.DESC)),
            10, 0, DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(5L, 1L),
            dataTableRows.stream()
                .map(dataTableRow -> ((Number) dataTableRow.values()
                    .get("amount")).longValue())
                .toList());
    }

    @Test
    void testCsvRoundTripCarriesTheExternalId() {
        dataTableRowService.insertRow(rowsId, Map.of("title", "a"), "ORD-1", DEV_ENVIRONMENT_ID);

        String csv = dataTableRowService.exportCsv(rowsId, DEV_ENVIRONMENT_ID);

        assertTrue(csv.startsWith("external_id,title"), csv);
        assertTrue(csv.contains("ORD-1,a"), csv);

        dataTableService.dropTable(rowsId, DEV_ENVIRONMENT_ID);

        rowsId = dataTableService.createTable(
            null, "rows", null, List.of(new ColumnSpec("title", ColumnType.STRING)), DEV_ENVIRONMENT_ID);

        assertEquals(1, dataTableRowService.importCsv(rowsId, csv, DEV_ENVIRONMENT_ID));

        Optional<DataTableRow> dataTableRowOptional = dataTableRowService.fetchRowByExternalId(
            rowsId, "ORD-1", DEV_ENVIRONMENT_ID);

        assertTrue(dataTableRowOptional.isPresent());
        assertEquals("a", dataTableRowOptional.get()
            .values()
            .get("title"));
    }

    private static void assertColumnException(String columnName, String messageStart, Executable executable) {
        DataTableColumnException dataTableColumnException = assertThrows(DataTableColumnException.class, executable);

        String message = dataTableColumnException.getMessage();

        assertEquals(columnName, dataTableColumnException.getColumnName());
        assertTrue(message.startsWith(messageStart), message);
    }

    private static void assertMessageContains(String expectedMessagePart, Executable executable) {
        IllegalArgumentException illegalArgumentException = assertThrows(IllegalArgumentException.class, executable);

        String message = illegalArgumentException.getMessage();

        assertTrue(
            message.contains(expectedMessagePart),
            () -> "Expected message to contain '%s' but was '%s'".formatted(expectedMessagePart, message));
    }

    private List<DataTableWebhookEvent> getWebhookEvents(DataTableWebhookType dataTableWebhookType) {
        return applicationEvents.stream(DataTableWebhookEvent.class)
            .filter(dataTableWebhookEvent -> dataTableWebhookEvent.getType() == dataTableWebhookType)
            .toList();
    }

    private static Map<String, Object> nullValue(String columnName) {
        Map<String, Object> values = new HashMap<>();

        values.put(columnName, null);

        return values;
    }

    private void assertStoredRow(DataTableRow dataTableRow, String expectedTitle) {
        assertNotNull(dataTableRow);
        assertEquals(expectedTitle, dataTableRow.values()
            .get("title"));

        DataTableRow fetchedDataTableRow = dataTableRowService.getRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID);

        assertEquals(fetchedDataTableRow, dataTableRow);
    }

    /**
     * Builds a service over the real Postgres data source whose connection metadata reports H2, so the code path used
     * for databases without RETURNING runs against the real database.
     */
    private DataTableRowService createReturningUnsupportedDataTableRowService() {
        DataSource h2ReportingDataSource = new DelegatingDataSource(dataSource) {

            @Override
            public Connection getConnection() throws SQLException {
                return reportH2(super.getConnection());
            }
        };

        return new DataTableRowServiceImpl(
            applicationEventPublisher, dataTableFileColumnRepository,
            mock(DataTableFileService.class), dataTableLinkColumnRepository, dataTableRepository,
            new JdbcTemplate(h2ReportingDataSource));
    }

    private DataTableRow deletedRow() {
        List<DataTableWebhookEvent> deletedEvents = applicationEvents.stream(DataTableWebhookEvent.class)
            .filter(dataTableWebhookEvent -> dataTableWebhookEvent.getType() == DataTableWebhookType.RECORD_DELETED)
            .toList();

        assertEquals(1, deletedEvents.size());

        DataTableWebhookEvent deletedEvent = deletedEvents.getFirst();

        List<DataTableRow> deletedRows = deletedEvent.getRows();

        assertEquals(1, deletedRows.size());

        return deletedRows.getFirst();
    }

    @SuppressWarnings("PMD.UnusedReturnValue")
    private static Connection reportH2(Connection connection) throws SQLException {
        DatabaseMetaData databaseMetaData = connection.getMetaData();

        DatabaseMetaData h2DatabaseMetaData = mock(DatabaseMetaData.class, delegatesTo(databaseMetaData));

        doReturn("H2").when(h2DatabaseMetaData)
            .getDatabaseProductName();

        Connection h2Connection = mock(Connection.class, delegatesTo(connection));

        doReturn(h2DatabaseMetaData).when(h2Connection)
            .getMetaData();

        return h2Connection;
    }

    private static DataTableRowFilter filter(String column, Operation operation, Object value) {
        return new DataTableRowFilter(column, operation, value);
    }

    private List<Long> findItemIds(List<DataTableRowFilter> filters, DataTableRowSort sort) {
        List<DataTableRow> dataTableRows = dataTableRowService.findRows(
            itemsId, toConditions(filters), sort == null ? List.of() : List.of(sort), 100, 0, DEV_ENVIRONMENT_ID);

        return dataTableRows.stream()
            .map(DataTableRow::id)
            .toList();
    }

    private List<Long> findItemIdsMatchingAny(List<List<DataTableRowFilter>> conditions) {
        return findItemIdsMatchingAny(conditions, null);
    }

    private List<Long> findItemIdsMatchingAny(
        List<List<DataTableRowFilter>> conditions, DataTableRowSort sort) {

        List<DataTableRow> dataTableRows = dataTableRowService.findRows(
            itemsId, DataTableRowConditions.anyOf(conditions), sort == null ? List.of() : List.of(sort), 100, 0,
            DEV_ENVIRONMENT_ID);

        return dataTableRows.stream()
            .map(DataTableRow::id)
            .toList();
    }

    private List<Long> findTypedIds(List<DataTableRowFilter> filters) {
        List<DataTableRow> dataTableRows = dataTableRowService.findRows(
            typedId, toConditions(filters), List.of(), 100, 0, DEV_ENVIRONMENT_ID);

        return dataTableRows.stream()
            .map(DataTableRow::id)
            .toList();
    }

    private void insertTyped(Boolean active, String price, String due, String created) {
        Map<String, Object> values = new HashMap<>();

        values.put("active", active);
        values.put("price", price);
        values.put("due", due);
        values.put("created", created);

        DataTableRow dataTableRow = dataTableRowService.insertRow(typedId, values, DEV_ENVIRONMENT_ID);

        typedIds.add(dataTableRow.id());
    }

    private void insertItem(String title, int amount) {
        Map<String, Object> values = new HashMap<>();

        values.put("title", title);
        values.put("amount", amount);

        DataTableRow dataTableRow = dataTableRowService.insertRow(itemsId, values, DEV_ENVIRONMENT_ID);

        itemIds.add(dataTableRow.id());
    }

    private static DataTableRowConditions toConditions(List<DataTableRowFilter> filters) {
        return filters.isEmpty() ? DataTableRowConditions.matchAll() : DataTableRowConditions.of(filters);
    }

    @Nested
    class Summaries {

        private TimeZone defaultTimeZone;

        private Long customersId;

        private Long summariesId;

        @AfterEach
        void afterEach() throws SQLException {
            DataTableRowSummaryCases.setDefaultTimeZone(defaultTimeZone, dataSource);
        }

        @BeforeEach
        void beforeEach() throws SQLException {
            defaultTimeZone = TimeZone.getDefault();

            DataTableRowSummaryCases.setDefaultTimeZone(TimeZone.getTimeZone("America/New_York"), dataSource);

            customersId = dataTableService.createTable(
                null, "customers", null, DataTableRowSummaryCases.customerColumnSpecs(), DEV_ENVIRONMENT_ID);
            summariesId = dataTableService.createTable(
                null, "summaries", null, DataTableRowSummaryCases.columnSpecs(customersId), DEV_ENVIRONMENT_ID);
        }

        @ParameterizedTest
        @MethodSource("com.bytechef.platform.data.table.execution.service.DataTableRowSummaryCases#all")
        void testSummarizeRows(DataTableRowSummaryCases.SummaryCase summaryCase) {
            summaryCase.verify(
                new DataTableRowSummaryCases(new JdbcTemplate(dataSource), customersId), dataTableRowService,
                summariesId);
        }

        @Test
        @SuppressFBWarnings("SQL_INJECTION_JDBC")
        void testSummarizeRowsStopsAtTheTimeout() throws SQLException {
            DataTableRowSummary summary = createSummary(List.of());

            try (Connection connection = dataSource.getConnection(); Statement statement = connection
                .createStatement()) {

                connection.setAutoCommit(false);

                try {
                    statement.execute(
                        "LOCK TABLE \"" + DataTablePhysicalNameUtils.getPhysicalName(DEV_ENVIRONMENT_ID, summariesId)
                            + "\" IN ACCESS EXCLUSIVE MODE");

                    assertTimeout(
                        Duration.ofSeconds(3),
                        () -> assertThrows(
                            QueryTimeoutException.class,
                            () -> dataTableRowService.summarizeRows(
                                summariesId, DataTableRowConditions.matchAll(), summary, Duration.ofSeconds(1),
                                DEV_ENVIRONMENT_ID)));
                } finally {
                    connection.rollback();
                    connection.setAutoCommit(true);
                }
            }

            DataTableRowGroups dataTableRowGroups = dataTableRowService.summarizeRows(
                summariesId, DataTableRowConditions.matchAll(), summary, Duration.ofSeconds(1), DEV_ENVIRONMENT_ID);

            List<DataTableRowGroups.Group> groups = dataTableRowGroups.groups();

            assertEquals(1, groups.size());
        }

        @Test
        @SuppressFBWarnings("SQL_INJECTION_JDBC")
        void testFindRowsAndCountRowsStopAtTheTimeout() throws SQLException {
            DataTableRowConditions conditions = DataTableRowConditions.matchAll();
            Duration timeout = Duration.ofSeconds(1);

            try (Connection connection = dataSource.getConnection(); Statement statement = connection
                .createStatement()) {

                connection.setAutoCommit(false);

                try {
                    statement.execute(
                        "LOCK TABLE \"" + DataTablePhysicalNameUtils.getPhysicalName(DEV_ENVIRONMENT_ID, summariesId)
                            + "\" IN ACCESS EXCLUSIVE MODE");

                    assertTimeout(
                        Duration.ofSeconds(3),
                        () -> assertThrows(
                            QueryTimeoutException.class,
                            () -> dataTableRowService.findRows(
                                summariesId, conditions, List.of(), 10, 0, timeout, DEV_ENVIRONMENT_ID)));
                    assertTimeout(
                        Duration.ofSeconds(3),
                        () -> assertThrows(
                            QueryTimeoutException.class,
                            () -> dataTableRowService.countRows(
                                summariesId, conditions, timeout, DEV_ENVIRONMENT_ID)));
                } finally {
                    connection.rollback();
                    connection.setAutoCommit(true);
                }
            }

            assertEquals(
                List.of(),
                dataTableRowService.findRows(
                    summariesId, conditions, List.of(), 10, 0, timeout, DEV_ENVIRONMENT_ID));
            assertEquals(0, dataTableRowService.countRows(summariesId, conditions, timeout, DEV_ENVIRONMENT_ID));
        }

        @Test
        void testSummarizeRowsRejectsATimeoutThatIsNotPositive() {
            assertThrows(
                IllegalArgumentException.class,
                () -> dataTableRowService.summarizeRows(
                    summariesId, DataTableRowConditions.matchAll(), createSummary(List.of()), Duration.ZERO,
                    DEV_ENVIRONMENT_ID));
        }

        @Test
        void testSummarizeRowsReportsAnUnknownTimeZoneOnlyForQueriesWithOne() {
            for (String sqlState : List.of("22023", "90008")) {
                DataTableRowService refusingDataTableRowService = createRefusingDataTableRowService(sqlState);

                DataTableUnknownTimeZoneException dataTableUnknownTimeZoneException = assertThrows(
                    DataTableUnknownTimeZoneException.class,
                    () -> refusingDataTableRowService.summarizeRows(
                        summariesId, DataTableRowConditions.matchAll(), createSummary(List.of("at")),
                        Duration.ofSeconds(10), DEV_ENVIRONMENT_ID));

                String message = dataTableUnknownTimeZoneException.getMessage();

                assertTrue(message.contains("Europe/Zagreb"), message);

                assertThrows(
                    DataAccessException.class,
                    () -> refusingDataTableRowService.summarizeRows(
                        summariesId, DataTableRowConditions.matchAll(), createSummary(List.of("day")),
                        Duration.ofSeconds(10), DEV_ENVIRONMENT_ID));
            }

            DataTableRowService refusingDataTableRowService = createRefusingDataTableRowService("22012");

            assertThrows(
                DataAccessException.class,
                () -> refusingDataTableRowService.summarizeRows(
                    summariesId, DataTableRowConditions.matchAll(), createSummary(List.of("at")),
                    Duration.ofSeconds(10), DEV_ENVIRONMENT_ID));
        }

        @Test
        void testSummarizeRowsReportsATimeZoneThatTheDatabaseDoesNotKnow() {
            DataTableRowSummaryCases.verifyUnknownTimeZone(
                new DataTableRowServiceImpl(
                    applicationEventPublisher, dataTableFileColumnRepository,
                    mock(DataTableFileService.class), dataTableLinkColumnRepository, dataTableRepository,
                    DataTableRowSummaryCases.createJdbcTemplateWithUnknownTimeZones(dataSource)),
                summariesId);
        }

        @Test
        void testSummarizeRowsRefusesZonesThatPostgreSqlReadsWithOtherRules() {
            List<String> zones = List.of(
                "SystemV/AST4ADT", "SystemV/CST6CDT", "SystemV/EST5EDT", "SystemV/MST7MDT", "SystemV/PST8PDT",
                "SystemV/YST9YDT");

            for (String zone : zones) {
                DataTableRowSummary summary = createSummary(List.of("at"), ZoneId.of(zone));

                assertThrows(
                    DataTableUnknownTimeZoneException.class,
                    () -> dataTableRowService.summarizeRows(
                        summariesId, DataTableRowConditions.matchAll(), summary, Duration.ofSeconds(10),
                        DEV_ENVIRONMENT_ID));
            }

            DataTableRowGroups dataTableRowGroups = dataTableRowService.summarizeRows(
                summariesId, DataTableRowConditions.matchAll(),
                createSummary(List.of("at"), ZoneId.of("SystemV/EST5")), Duration.ofSeconds(10), DEV_ENVIRONMENT_ID);

            assertEquals(List.of(), dataTableRowGroups.groups());
        }

        @Test
        void testSummarizeRowsKeepsADayThatTheTimeZoneOfTheSessionSkipped() throws SQLException {
            dataTableRowService.insertRow(summariesId, Map.of("day", "2011-12-30"), DEV_ENVIRONMENT_ID);

            DataTableRowSummaryCases.setDefaultTimeZone(TimeZone.getTimeZone("Pacific/Apia"), dataSource);

            DataTableRowGroups dataTableRowGroups = dataTableRowService.summarizeRows(
                summariesId, DataTableRowConditions.matchAll(), createSummary(List.of("day")), Duration.ofSeconds(10),
                DEV_ENVIRONMENT_ID);

            List<DataTableRowGroups.Group> groups = dataTableRowGroups.groups();

            DataTableRowGroups.Group group = groups.getFirst();

            assertEquals(Map.of("day", LocalDate.of(2011, 12, 30)), group.keys());
        }

        private DataTableRowService createRefusingDataTableRowService(String sqlState) {
            JdbcTemplate refusingJdbcTemplate = new JdbcTemplate(dataSource) {

                @Override
                @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
                public <T> @Nullable T execute(String sql, PreparedStatementCallback<T> preparedStatementCallback) {
                    if (sql.contains("summary_rows")) {
                        throw new DataIntegrityViolationException("refused", new SQLException("refused", sqlState));
                    }

                    return super.execute(sql, preparedStatementCallback);
                }
            };

            return new DataTableRowServiceImpl(
                applicationEventPublisher, dataTableFileColumnRepository,
                mock(DataTableFileService.class), dataTableLinkColumnRepository, dataTableRepository,
                refusingJdbcTemplate);
        }

        private static DataTableRowSummary createSummary(List<String> columns) {
            return createSummary(columns, ZoneId.of("Europe/Zagreb"));
        }

        private static DataTableRowSummary createSummary(List<String> columns, ZoneId timeZone) {
            return new DataTableRowSummary(
                columns.stream()
                    .map(column -> new GroupColumn(column, null))
                    .toList(),
                List.of(new Measure("rows", Function.COUNT, null)), List.of(), 100, timeZone);
        }
    }

    @Nested
    class WithJdbcTemplateSpy {

        @MockitoSpyBean
        private JdbcTemplate jdbcTemplate;

        @Test
        void testRowsAreChangedAndReadInASingleStatement() {
            clearInvocations(jdbcTemplate);

            DataTableRow dataTableRow = dataTableRowService.insertRow(
                rowsId, Map.of("title", "Apple"), DEV_ENVIRONMENT_ID);

            dataTableRowService.updateRow(rowsId, dataTableRow.id(), Map.of("title", "Banana"), DEV_ENVIRONMENT_ID);
            dataTableRowService.deleteRow(rowsId, dataTableRow.id(), DEV_ENVIRONMENT_ID);

            assertEquals(0, countUpdates());
            assertEquals(0, countStatementsContaining("FOR UPDATE"));
            assertEquals(0, countStatementsContaining("FOR NO KEY UPDATE"));
        }

        @Test
        void testMatchingRowsAreChangedAndReadInASingleStatement() {
            dataTableRowService.insertRows(
                rowsId, List.of(Map.of("title", "Apple"), Map.of("title", "Banana"), Map.of("title", "Cherry")),
                DEV_ENVIRONMENT_ID);

            clearInvocations(jdbcTemplate);

            List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
                rowsId, DataTableRowConditions.of(List.of(filter("title", Operation.EQUALS, "Apple"))),
                Map.of("title", "Apricot"), DEV_ENVIRONMENT_ID);
            List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteRows(
                rowsId, DataTableRowConditions.of(List.of(filter("title", Operation.EQUALS, "Banana"))),
                DEV_ENVIRONMENT_ID);
            List<DataTableRow> clearedDataTableRows = dataTableRowService.deleteAllRows(rowsId, DEV_ENVIRONMENT_ID);

            assertEquals(1, updatedDataTableRows.size());
            assertEquals(1, deletedDataTableRows.size());
            assertEquals(2, clearedDataTableRows.size());
            assertEquals(0, countUpdates());
            assertEquals(0, countStatementsContaining("FOR UPDATE"));
            assertEquals(3, countStatementsContaining("RETURNING"));
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "23001", "23503"
        })
        @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
        void testDeleteThatALinkBlocksIsRecognizedByItsSqlState(String sqlState) {
            DataIntegrityViolationException dataIntegrityViolationException = new DataIntegrityViolationException(
                "delete", new SQLException("violates foreign key constraint \"fk_dt_link_1\"", sqlState));

            doThrow(dataIntegrityViolationException).when(jdbcTemplate)
                .query(contains("DELETE FROM"), any(PreparedStatementSetter.class), any(RowMapper.class));

            DataTableException dataTableException = assertThrows(
                DataTableException.class,
                () -> dataTableRowService.deleteRows(
                    rowsId, DataTableRowConditions.of(List.of(filter("title", Operation.EQUALS, "Apple"))),
                    DEV_ENVIRONMENT_ID));

            assertEquals(DataTableErrorType.ROW_STILL_LINKED, dataTableException.getErrorType());
        }

        private long countStatementsContaining(String text) {
            return mockingDetails(jdbcTemplate).getInvocations()
                .stream()
                .filter(invocation -> {
                    Method method = invocation.getMethod();
                    Object[] arguments = invocation.getArguments();

                    return "query".equals(method.getName()) && arguments.length > 0
                        && arguments[0] instanceof String sql && sql.contains(text);
                })
                .map(invocation -> invocation.getArgument(0))
                .distinct()
                .count();
        }

        private long countUpdates() {
            return mockingDetails(jdbcTemplate).getInvocations()
                .stream()
                .filter(invocation -> {
                    Method method = invocation.getMethod();

                    return "update".equals(method.getName());
                })
                .count();
        }
    }
}
