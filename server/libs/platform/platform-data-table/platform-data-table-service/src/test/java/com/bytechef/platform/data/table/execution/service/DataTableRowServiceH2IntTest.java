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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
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
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort.Direction;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.NewRow;
import com.bytechef.platform.data.table.execution.domain.UpsertResult;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import com.zaxxer.hikari.HikariDataSource;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@Import(H2DataSourceConfiguration.class)
@RecordApplicationEvents
class DataTableRowServiceH2IntTest {

    private static final long DEV_ENVIRONMENT_ID = 0;
    private static final long STAGE_ENVIRONMENT_ID = 1;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableFileColumnRepository dataTableFileColumnRepository;

    @Autowired
    private DataTableLinkColumnRepository dataTableLinkColumnRepository;

    @Autowired
    private DataTableRepository dataTableRepository;

    @Autowired
    private DataSource dataSource;

    private Long itemsId;

    private Long typedId;

    @AfterEach
    void afterEach() {
        DataTableIntTestUtils.dropAll(new JdbcTemplate(dataSource));
    }

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(new JdbcTemplate(dataSource));

        itemsId = dataTableService.createTable(
            null, "items", null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.INTEGER)),
            DEV_ENVIRONMENT_ID);
    }

    @Test
    void testInsertRowStoresTextLongerThan255Characters() {
        String longTitle = "a".repeat(5000);

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            itemsId, Map.of("title", longTitle), DEV_ENVIRONMENT_ID);

        DataTableRow storedDataTableRow = Objects.requireNonNull(
            dataTableRowService.getRow(itemsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));

        Map<String, Object> values = storedDataTableRow.values();

        assertEquals(longTitle, values.get("title"));
    }

    @Test
    void testHostileColumnNamesAreRejected() {
        long appleId = insertItem("Apple", 5);

        for (String columnName : List.of("title\" OR \"1\"=\"1", "title; DROP TABLE items")) {
            assertThrows(
                IllegalArgumentException.class,
                () -> findItemIds(List.of(new DataTableRowFilter(columnName, Operation.EQUALS, "x")), null));
            assertThrows(
                IllegalArgumentException.class,
                () -> findItemIds(List.of(), new DataTableRowSort(columnName, Direction.ASC)));
            IllegalArgumentException updateValuesException = assertThrows(
                IllegalArgumentException.class,
                () -> dataTableRowService.updateRows(
                    itemsId, toConditions(List.of(new DataTableRowFilter("title", Operation.EQUALS, "Apple"))),
                    Map.of(columnName, "x"), DEV_ENVIRONMENT_ID));

            assertTrue(
                updateValuesException.getMessage()
                    .contains("Unknown column"),
                updateValuesException.getMessage());
        }

        assertEquals(
            List.of(appleId), findItemIds(List.of(new DataTableRowFilter("title", Operation.EQUALS, "Apple")), null));
        assertTrue(getWebhookEventIds(DataTableWebhookType.RECORD_UPDATED).isEmpty());
    }

    @Test
    void testInsertRowsRejectsInvalidRowWithoutInsertingAnyRow() {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> dataTableRowService.insertRows(
                itemsId, List.of(Map.of("title", "Pear", "amount", 1), Map.of("title", "Plum", "amount", "abc")),
                DEV_ENVIRONMENT_ID));

        assertTrue(
            illegalArgumentException.getMessage()
                .startsWith("Record 2: "),
            illegalArgumentException.getMessage());
        assertEquals(List.of(), findItemIds(List.of(), null));
        assertTrue(getWebhookEventIds(DataTableWebhookType.RECORD_CREATED).isEmpty());
    }

    @Test
    void testInsertRowsNamesTheRecordThatTheDatabaseRejectsWithoutInsertingAnyRow() {
        DataIntegrityViolationException dataIntegrityViolationException = assertThrows(
            DataIntegrityViolationException.class,
            () -> dataTableRowService.insertRows(
                itemsId, List.of(Map.of("title", "Pear"), Map.of("amount", 3_000_000_000L)), DEV_ENVIRONMENT_ID));

        String message = dataIntegrityViolationException.getMessage();

        assertTrue(message.startsWith("Record 2: "), message);
        assertTrue(message.endsWith("; no record was inserted"), message);
        assertEquals(List.of(), findItemIds(List.of(), null));
        assertTrue(getWebhookEventIds(DataTableWebhookType.RECORD_CREATED).isEmpty());
    }

    @Test
    void testFindRowsSearchesForPlainText() {
        DataTableRowSearchCases dataTableRowSearchCases = new DataTableRowSearchCases(dataTableRowService, itemsId);

        dataTableRowSearchCases.verify();
    }

    @Test
    void testFindRowsFiltersAndSorts() {
        long appleId = insertItem("Apple", 5);
        long offerId = insertItem("100%_off", 30);
        long untitledId = insertItem(null, null);

        assertEquals(
            List.of(appleId, untitledId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.NOT_EQUALS, "100%_off")), null));
        assertEquals(
            List.of(offerId), findItemIds(List.of(new DataTableRowFilter("title", Operation.CONTAINS, "%_")), null));
        assertEquals(
            List.of(appleId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.CONTAINS_IGNORE_CASE, "APP")), null));
        assertEquals(
            List.of(offerId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.CONTAINS_IGNORE_CASE, "%_")), null));
        assertEquals(
            List.of(appleId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.STARTS_WITH, "App")), null));
        assertEquals(
            List.of(appleId, offerId),
            findItemIds(List.of(new DataTableRowFilter("amount", Operation.IN, List.of("5", 30))), null));
        assertEquals(
            List.of(appleId),
            findItemIds(List.of(new DataTableRowFilter("amount", Operation.BETWEEN, List.of(1, 10))), null));
        assertEquals(
            List.of(untitledId), findItemIds(List.of(new DataTableRowFilter("title", Operation.EMPTY, null)), null));
        assertEquals(
            List.of(appleId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.EQUALS_IGNORE_CASE, "APPLE")), null));
        assertEquals(
            List.of(offerId, appleId, untitledId),
            findItemIds(List.of(), new DataTableRowSort("amount", Direction.DESC)));
    }

    @Test
    void testUpdateRowsAndDeleteRowsByConditions() {
        long appleId = insertItem("Apple", 5);
        long bananaId = insertItem("Banana", 20);
        long cherryId = insertItem("Cherry", 30);

        DataTableRowConditions conditions = DataTableRowConditions.of(
            List.of(new DataTableRowFilter("amount", Operation.GREATER, 10)));

        List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
            itemsId, conditions, Map.of("title", "sold"), DEV_ENVIRONMENT_ID);

        assertEquals(List.of(bananaId, cherryId), getIds(updatedDataTableRows));
        assertEquals("sold", updatedDataTableRows.getFirst()
            .values()
            .get("title"));
        assertEquals(
            "Apple", Objects.requireNonNull(dataTableRowService.getRow(itemsId, appleId, DEV_ENVIRONMENT_ID))
                .values()
                .get("title"));

        List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteRows(
            itemsId, conditions, DEV_ENVIRONMENT_ID);

        assertEquals(List.of(bananaId, cherryId), getIds(deletedDataTableRows));
        assertEquals(List.of(appleId), getIds(dataTableRowService.listRows(itemsId, 100, 0, DEV_ENVIRONMENT_ID)));
        assertEquals(List.of(), dataTableRowService.deleteRows(itemsId, conditions, DEV_ENVIRONMENT_ID));

        assertEquals(List.of(bananaId, cherryId), getWebhookEventIds(DataTableWebhookType.RECORD_UPDATED));
        assertEquals(List.of(bananaId, cherryId), getWebhookEventIds(DataTableWebhookType.RECORD_DELETED));
        assertEquals(1, getWebhookEvents(DataTableWebhookType.RECORD_DELETED).size());
    }

    @Test
    void testUpdateRowsWithoutMatchUpdatesNothing() {
        long appleId = insertItem("Apple", 5);

        assertEquals(
            List.of(),
            dataTableRowService.updateRows(
                itemsId, DataTableRowConditions.of(List.of(new DataTableRowFilter("amount", Operation.GREATER, 100))),
                Map.of("title", "sold"), DEV_ENVIRONMENT_ID));
        assertEquals(
            "Apple", Objects.requireNonNull(dataTableRowService.getRow(itemsId, appleId, DEV_ENVIRONMENT_ID))
                .values()
                .get("title"));
        assertEquals(List.of(), getWebhookEvents(DataTableWebhookType.RECORD_UPDATED));
    }

    @Test
    void testUpdateRowsSetsSeveralColumnsOnRowsMatchingAnyGroup() {
        long appleId = insertItem("Apple", 5);
        long apricotId = insertItem("apricot", 10);
        long bananaId = insertItem("Banana", 20);
        long offerId = insertItem("100%_off", 30);

        List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
            itemsId,
            DataTableRowConditions.anyOf(
                List.of(
                    List.of(new DataTableRowFilter("amount", Operation.IN, List.of(5, 20))),
                    List.of(
                        new DataTableRowFilter("amount", Operation.BETWEEN, List.of(25, 35)),
                        new DataTableRowFilter("title", Operation.STARTS_WITH, "100")))),
            Map.of("title", "sold", "amount", 1), DEV_ENVIRONMENT_ID);

        assertEquals(List.of(appleId, bananaId, offerId), getIds(updatedDataTableRows));
        assertEquals(
            List.of(appleId, bananaId, offerId),
            findItemIds(
                List.of(
                    new DataTableRowFilter("title", Operation.EQUALS, "sold"),
                    new DataTableRowFilter("amount", Operation.EQUALS, 1)),
                null));
        assertEquals(
            List.of(apricotId), findItemIds(List.of(new DataTableRowFilter("amount", Operation.NOT_EQUALS, 1)), null));
    }

    @Test
    void testFindRowsSortsRowsWithoutValueLastInBothDirections() {
        long untitledId = insertItem(null, null);
        long appleId = insertItem("Apple", 5);
        long cherryId = insertItem("Cherry", 30);

        assertEquals(
            List.of(appleId, cherryId, untitledId),
            findItemIds(List.of(), new DataTableRowSort("amount", Direction.ASC)));
        assertEquals(
            List.of(cherryId, appleId, untitledId),
            findItemIds(List.of(), new DataTableRowSort("amount", Direction.DESC)));
    }

    @Test
    void testFindRowsTextAndComparisonOperations() {
        long appleId = insertItem("Apple", 5);
        long pathId = insertItem("C:\\temp", 10);
        long untitledId = insertItem(null, 20);

        assertEquals(
            List.of(pathId, untitledId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.NOT_CONTAINS, "pp")), null));
        assertEquals(
            List.of(appleId), findItemIds(List.of(new DataTableRowFilter("title", Operation.ENDS_WITH, "ple")), null));
        assertEquals(
            List.of(pathId), findItemIds(List.of(new DataTableRowFilter("title", Operation.CONTAINS, "\\")), null));
        assertEquals(
            List.of(appleId, pathId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.NOT_EMPTY, null)), null));
        assertEquals(
            List.of(appleId), findItemIds(List.of(new DataTableRowFilter("amount", Operation.LESS, 10)), null));
        assertEquals(
            List.of(appleId, pathId),
            findItemIds(List.of(new DataTableRowFilter("amount", Operation.LESS_EQUALS, 10)), null));
        assertEquals(
            List.of(pathId, untitledId),
            findItemIds(List.of(new DataTableRowFilter("amount", Operation.GREATER_EQUALS, 10)), null));
    }

    @Test
    void testFindRowsFiltersTypedColumns() {
        createTypedTable();

        long firstId = insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");
        long secondId = insertTyped(false, "2.5", "2026-02-10", "2026-02-10T08:00:00");

        assertEquals(List.of(firstId), findTypedIds(new DataTableRowFilter("active", Operation.EQUALS, "yes")));
        assertEquals(List.of(firstId), findTypedIds(new DataTableRowFilter("price", Operation.LESS, "2.5")));
        assertEquals(
            List.of(secondId), findTypedIds(new DataTableRowFilter("due", Operation.GREATER, "2026-01-31")));
        assertEquals(
            List.of(secondId),
            findTypedIds(new DataTableRowFilter("created", Operation.GREATER_EQUALS, "2026-02-10T08:00:00")));

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> findTypedIds(new DataTableRowFilter("due", Operation.GREATER, 1760000000L)));

        assertTrue(illegalArgumentException.getMessage()
            .startsWith("Value '1760000000' is not a valid date for column 'due'"));
    }

    @Test
    void testFindRowsInMatchesEveryColumnType() {
        createTypedTable();

        long appleId = insertItem("Apple", 5);

        insertItem("Banana", 20);

        long firstId = insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");
        long secondId = insertTyped(false, "2.5", "2026-02-10", "2026-02-10T08:00:00");

        assertEquals(
            List.of(appleId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.IN, List.of("Apple", "Cherry"))), null));
        assertEquals(List.of(secondId), findTypedIds(new DataTableRowFilter("active", Operation.IN, List.of("no"))));
        assertEquals(
            List.of(firstId, secondId),
            findTypedIds(new DataTableRowFilter("price", Operation.IN, List.of("1.5", 2.5))));
        assertEquals(
            List.of(secondId),
            findTypedIds(new DataTableRowFilter("due", Operation.IN, List.of("2026-02-10", "2026-03-10"))));
        assertEquals(
            List.of(firstId),
            findTypedIds(new DataTableRowFilter("created", Operation.IN, List.of("2026-01-10T08:00:00"))));
    }

    @Test
    void testFindRowsUpdateRowsAndDeleteRowsAcceptMoreInValuesThanTheBindParameterLimit() {
        long appleId = insertItem("Apple", 5);
        long bananaId = insertItem("Banana", 20);
        long cherryId = insertItem("Cherry", 30);

        List<Object> ids = new ArrayList<>(LongStream.rangeClosed(1_000_000, 1_070_000)
            .boxed()
            .toList());

        ids.add(appleId);
        ids.add(cherryId);

        List<DataTableRowFilter> filters = List.of(new DataTableRowFilter("id", Operation.IN, ids));

        assertEquals(List.of(appleId, cherryId), findItemIds(filters, null));
        assertEquals(
            List.of(appleId, cherryId),
            getIds(
                dataTableRowService.updateRows(
                    itemsId, DataTableRowConditions.of(filters), Map.of("amount", 1), DEV_ENVIRONMENT_ID)));
        assertEquals(
            List.of(appleId, cherryId),
            getIds(dataTableRowService.deleteRows(itemsId, DataTableRowConditions.of(filters), DEV_ENVIRONMENT_ID)));
        assertEquals(List.of(bananaId), findItemIds(List.of(), null));
    }

    @Test
    void testInValuesOverSeveralBindParametersStillNeedTheOtherConditionsOfTheGroup() {
        long appleId = insertItem("Apple", 5);
        long bananaId = insertItem("Banana", 20);
        long cherryId = insertItem("Cherry", 30);

        List<Object> ids = new ArrayList<>(List.of(appleId, cherryId));

        ids.addAll(
            LongStream.rangeClosed(1_000_000, 1_070_000)
                .boxed()
                .toList());

        DataTableRowConditions conditions = DataTableRowConditions.of(
            List.of(
                new DataTableRowFilter("id", Operation.IN, ids),
                new DataTableRowFilter("title", Operation.EQUALS, "Apple")));

        assertEquals(
            List.of(appleId),
            getIds(dataTableRowService.updateRows(itemsId, conditions, Map.of("amount", 1), DEV_ENVIRONMENT_ID)));
        assertEquals(List.of(appleId), getIds(dataTableRowService.deleteRows(itemsId, conditions, DEV_ENVIRONMENT_ID)));
        assertEquals(List.of(bananaId, cherryId), findItemIds(List.of(), null));
        assertEquals(
            List.of(cherryId), findItemIds(List.of(new DataTableRowFilter("amount", Operation.EQUALS, 30)), null));
    }

    @Test
    void testFindRowsEmptyAndNotEmptyTreatAnEmptyTextAsEmpty() {
        long appleId = insertItem("Apple", 5);
        long blankId = insertItem("", 10);
        long nullTitleId = insertItem(null, null);

        assertEquals(
            List.of(blankId, nullTitleId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.EMPTY, null)), null));
        assertEquals(
            List.of(appleId), findItemIds(List.of(new DataTableRowFilter("title", Operation.NOT_EMPTY, null)), null));
        assertEquals(
            List.of(nullTitleId), findItemIds(List.of(new DataTableRowFilter("amount", Operation.EMPTY, null)), null));
        assertEquals(
            List.of(appleId, blankId),
            findItemIds(List.of(new DataTableRowFilter("amount", Operation.NOT_EMPTY, null)), null));
    }

    @Test
    void testFindRowsComparesBooleansAndMatchesRowsWithoutValueForNotEquals() {
        createTypedTable();

        long activeId = insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");
        long inactiveId = insertTyped(false, "2.5", "2026-02-10", "2026-02-10T08:00:00");
        long unknownId = insertTyped(null, "3.5", "2026-03-10", "2026-03-10T08:00:00");

        assertEquals(List.of(activeId), findTypedIds(new DataTableRowFilter("active", Operation.EQUALS, true)));
        assertEquals(
            List.of(inactiveId, unknownId), findTypedIds(new DataTableRowFilter("active", Operation.NOT_EQUALS, true)));
    }

    @Test
    void testFindRowsBetweenIncludesBothDateBounds() {
        createTypedTable();

        insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");

        long secondId = insertTyped(false, "2.5", "2026-02-10", "2026-02-10T08:00:00");
        long thirdId = insertTyped(true, "3.5", "2026-03-10", "2026-03-10T08:00:00");

        assertEquals(
            List.of(secondId, thirdId),
            findTypedIds(new DataTableRowFilter("due", Operation.BETWEEN, List.of("2026-02-10", "2026-03-10"))));
        assertEquals(
            List.of(secondId),
            findTypedIds(
                new DataTableRowFilter(
                    "created", Operation.BETWEEN, List.of("2026-02-10T08:00:00", "2026-03-10T07:59:59"))));
    }

    @Test
    void testDateColumnsConvertDateTimesWithAnOffsetToUtcBeforeTakingTheDate() {
        createTypedTable();

        insertTyped(true, "1.5", "2026-01-31", "2026-01-31T08:00:00");

        long februaryId = insertTyped(false, "2.5", "2026-02-01", "2026-02-01T08:00:00");

        assertEquals(
            List.of(februaryId),
            findTypedIds(new DataTableRowFilter("due", Operation.EQUALS, "2026-01-31T23:30:00-05:00")));
        assertEquals(
            List.of(februaryId), findTypedIds(new DataTableRowFilter("due", Operation.EQUALS, "2026-02-01T10:00:00")));
    }

    @Test
    void testFindRowsWithLimitZeroReturnsNoRows() {
        insertItem("Apple", 5);

        assertEquals(
            List.of(),
            dataTableRowService.findRows(itemsId, DataTableRowConditions.matchAll(), List.of(), 0, 0,
                DEV_ENVIRONMENT_ID));
    }

    @Test
    void testUpdateRowsAndDeleteRowsChangeMoreRowsThanTheBindParameterLimit() {
        int rowCount = 50_001;

        StringBuilder csv = new StringBuilder("title,amount\n");

        for (int index = 0; index < rowCount; index++) {
            csv.append("Item ")
                .append(index)
                .append(",1\n");
        }

        dataTableRowService.importCsv(itemsId, csv.toString(), DEV_ENVIRONMENT_ID);

        long bananaId = insertItem("Banana", 20);

        List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
            itemsId, toConditions(List.of(new DataTableRowFilter("amount", Operation.EQUALS, 1))),
            Map.of("amount", 2), DEV_ENVIRONMENT_ID);

        assertEquals(rowCount, updatedDataTableRows.size());

        List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteRows(
            itemsId, toConditions(List.of(new DataTableRowFilter("amount", Operation.EQUALS, 2))),
            DEV_ENVIRONMENT_ID);

        assertEquals(rowCount, deletedDataTableRows.size());
        assertEquals(List.of(bananaId), findItemIds(List.of(), null));
    }

    @Test
    void testInsertRowRejectsWholeNumbersTooSmallToBeEpochMilliseconds() {
        createTypedTable();

        IllegalArgumentException compactDateException = assertThrows(
            IllegalArgumentException.class,
            () -> dataTableRowService.insertRow(typedId, Map.of("due", "20260131"), DEV_ENVIRONMENT_ID));

        assertTrue(
            compactDateException.getMessage()
                .contains("Value '20260131' is not a valid date for column 'due'"),
            compactDateException.getMessage());

        IllegalArgumentException epochSecondsException = assertThrows(
            IllegalArgumentException.class,
            () -> dataTableRowService.insertRow(typedId, Map.of("created", 1769846400L), DEV_ENVIRONMENT_ID));

        assertTrue(
            epochSecondsException.getMessage()
                .contains("Value '1769846400' is not a valid date_time for column 'created'"),
            epochSecondsException.getMessage());
        assertEquals(List.of(), findTypedIds(new DataTableRowFilter("due", Operation.NOT_EMPTY, null)));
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
    void testFindRowsMatchesTheLastInValueAtEveryChunkBoundary() {
        long appleId = insertItem("Apple", 5);

        insertItem("Banana", 20);

        int chunkLength = DataTableRowServiceImpl.MAX_ARRAY_PARAMETER_LENGTH;

        for (int valueCount : List.of(chunkLength, chunkLength + 1, chunkLength * 2, chunkLength * 2 + 1)) {
            List<Object> ids = new ArrayList<>(LongStream.range(1_000_000, 1_000_000 + valueCount - 1)
                .boxed()
                .toList());

            ids.add(appleId);

            assertEquals(
                List.of(appleId), findItemIds(List.of(new DataTableRowFilter("id", Operation.IN, ids)), null),
                "IN with " + valueCount + " values");
        }
    }

    @Test
    void testFindRowsMatchesTheLastInValueBeyondOneChunkForTextAndDateColumns() {
        int valueCount = DataTableRowServiceImpl.MAX_ARRAY_PARAMETER_LENGTH + 1;

        long appleId = insertItem("Apple", 5);

        insertItem("Banana", 20);

        List<Object> titles = new ArrayList<>(IntStream.range(0, valueCount - 1)
            .mapToObj(index -> "Missing " + index)
            .toList());

        titles.add("Apple");

        assertEquals(List.of(appleId),
            findItemIds(List.of(new DataTableRowFilter("title", Operation.IN, titles)), null));

        createTypedTable();

        long typedId = insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");

        insertTyped(false, "2.5", "2026-02-10", "2026-02-10T08:00:00");

        LocalDate firstDate = LocalDate.of(1800, 1, 1);

        List<Object> dates = new ArrayList<>(IntStream.range(0, valueCount - 1)
            .mapToObj(index -> String.valueOf(firstDate.plusDays(index)))
            .toList());

        dates.add("2026-01-10");

        assertEquals(List.of(typedId), findTypedIds(new DataTableRowFilter("due", Operation.IN, dates)));

        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
        LocalDateTime firstDateTime = LocalDateTime.of(1990, 1, 1, 0, 0);

        List<Object> dateTimes = new ArrayList<>(IntStream.range(0, valueCount - 1)
            .mapToObj(index -> dateTimeFormatter.format(firstDateTime.plusSeconds(index)))
            .toList());

        dateTimes.add("2026-01-10T08:00:00");

        assertEquals(List.of(typedId), findTypedIds(new DataTableRowFilter("created", Operation.IN, dateTimes)));
    }

    @Test
    void testInsertRowsInATransactionChecksTheDatabaseOnTheTransactionConnection() {
        AtomicInteger openedConnectionCount = new AtomicInteger();

        DataSource countingDataSource = new DelegatingDataSource(dataSource) {

            @Override
            public Connection getConnection() throws SQLException {
                openedConnectionCount.incrementAndGet();

                return super.getConnection();
            }
        };

        DataTableRowService transactionDataTableRowService = new DataTableRowServiceImpl(
            mock(ApplicationEventPublisher.class), dataTableFileColumnRepository,
            mock(DataTableFileService.class), dataTableLinkColumnRepository, dataTableRepository,
            new JdbcTemplate(countingDataSource));
        TransactionTemplate transactionTemplate = new TransactionTemplate(
            new DataSourceTransactionManager(countingDataSource));

        List<DataTableRow> insertedDataTableRows = transactionTemplate.execute(
            transactionStatus -> transactionDataTableRowService.insertRows(
                itemsId, List.of(Map.of("title", "Pear", "amount", 1), Map.of("title", "Plum", "amount", 2)),
                DEV_ENVIRONMENT_ID));

        assertEquals(2, Objects.requireNonNull(insertedDataTableRows)
            .size());
        assertEquals(1, openedConnectionCount.get());
    }

    @Test
    void testInsertRowsAfterAFailedDatabaseCheckDoesNotAssumeReturningIsSupported() {
        AtomicBoolean failDatabaseCheck = new AtomicBoolean(true);

        DataSource failingDataSource = new DelegatingDataSource(dataSource) {

            @Override
            public Connection getConnection() throws SQLException {
                Connection connection = super.getConnection();

                return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(), new Class<?>[] {
                        Connection.class
                },
                    (proxy, method, arguments) -> {
                        if (Objects.equals(method.getName(), "getMetaData") && failDatabaseCheck.getAndSet(false)) {
                            throw new SQLException("Database metadata is unavailable");
                        }

                        try {
                            return method.invoke(connection, arguments);
                        } catch (InvocationTargetException invocationTargetException) {
                            throw invocationTargetException.getCause();
                        }
                    });
            }
        };

        DataTableRowService failingDataTableRowService = new DataTableRowServiceImpl(
            mock(ApplicationEventPublisher.class), dataTableFileColumnRepository,
            mock(DataTableFileService.class), dataTableLinkColumnRepository, dataTableRepository,
            new JdbcTemplate(failingDataSource));

        List<DataTableRow> firstInsertedDataTableRows = failingDataTableRowService.insertRows(
            itemsId, List.of(Map.of("title", "Pear", "amount", 1)), DEV_ENVIRONMENT_ID);
        List<DataTableRow> secondInsertedDataTableRows = failingDataTableRowService.insertRows(
            itemsId, List.of(Map.of("title", "Plum", "amount", 2)), DEV_ENVIRONMENT_ID);

        assertEquals(1, firstInsertedDataTableRows.size());
        assertEquals(1, secondInsertedDataTableRows.size());
        assertFalse(failDatabaseCheck.get());
    }

    @Test
    void testInsertRowsOfNoRowsInsertsNothingAndPublishesNoEvent() {
        assertEquals(List.of(), dataTableRowService.insertRows(itemsId, List.of(), DEV_ENVIRONMENT_ID));
        assertEquals(0, applicationEvents.stream(DataTableWebhookEvent.class)
            .count());
    }

    @Test
    void testDateTimesWithAnOffsetAreConvertedToUtc() {
        createTypedTable();

        long firstId = insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");
        long secondId = insertTyped(false, "2.5", "2026-02-10", "2026-02-10T08:00:00");

        assertEquals(
            List.of(secondId),
            findTypedIds(new DataTableRowFilter("created", Operation.EQUALS, "2026-02-10T10:00:00+02:00")));
        assertEquals(
            List.of(secondId),
            findTypedIds(new DataTableRowFilter("created", Operation.EQUALS, "2026-02-10T08:00:00Z")));

        dataTableRowService.updateRows(
            typedId, DataTableRowConditions.of(List.of(new DataTableRowFilter("active", Operation.EQUALS, true))),
            Map.of("created", "2026-03-01T11:30:00+02:00"), DEV_ENVIRONMENT_ID);

        assertEquals(
            List.of(firstId), findTypedIds(new DataTableRowFilter("created", Operation.EQUALS, "2026-03-01T09:30:00")));
    }

    @Test
    void testDateTimesWithAnOffsetAreConvertedToUtcInADaylightSavingGapOfTheDefaultZone() {
        createTypedTable();

        long firstId = insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");

        TimeZone defaultTimeZone = TimeZone.getDefault();

        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"));

            dataTableRowService.updateRows(
                typedId, DataTableRowConditions.of(List.of(new DataTableRowFilter("active", Operation.EQUALS, true))),
                Map.of("created", "2026-03-29T02:30:00Z"), DEV_ENVIRONMENT_ID);

            assertEquals(
                List.of(firstId),
                findTypedIds(new DataTableRowFilter("created", Operation.LESS, "2026-03-29T03:15:00Z")));
            assertEquals(
                List.of(firstId),
                findTypedIds(new DataTableRowFilter("created", Operation.IN, List.of("2026-03-29T02:30:00Z"))));
        } finally {
            TimeZone.setDefault(defaultTimeZone);
        }
    }

    @Test
    void testDeleteRowsAndUpdateRowsLeaveOtherEnvironmentsUnchanged() {
        insertItem("Apple", 5);

        dataTableService.createTable(
            null, "items", null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.INTEGER)),
            STAGE_ENVIRONMENT_ID);

        DataTableRow stageDataTableRow = dataTableRowService.insertRow(
            itemsId, Map.of("title", "Stage", "amount", 50), STAGE_ENVIRONMENT_ID);

        DataTableRowConditions conditions = DataTableRowConditions.of(
            List.of(new DataTableRowFilter("amount", Operation.GREATER, 0)));

        dataTableRowService.updateRows(itemsId, conditions, Map.of("title", "changed"), DEV_ENVIRONMENT_ID);
        dataTableRowService.deleteRows(itemsId, conditions, DEV_ENVIRONMENT_ID);

        assertEquals(List.of(), dataTableRowService.listRows(itemsId, 10, 0, DEV_ENVIRONMENT_ID));
        assertEquals(List.of(stageDataTableRow), dataTableRowService.listRows(itemsId, 10, 0, STAGE_ENVIRONMENT_ID));
    }

    @Test
    void testImportCsvRejectsHeaderThatMatchesNoColumnWithoutImportingAnyRow() {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> dataTableRowService.importCsv(itemsId, "title;amount\nPear;1\n", DEV_ENVIRONMENT_ID));

        assertTrue(illegalArgumentException.getMessage()
            .startsWith("CSV header [title;amount] matches no column of data table " + itemsId));
        assertTrue(illegalArgumentException.getMessage()
            .endsWith("; no row was imported"));
        assertEquals(List.of(), dataTableRowService.listRows(itemsId, 10, 0, DEV_ENVIRONMENT_ID));
    }

    @Test
    void testImportCsvRejectsInvalidCellWithoutImportingAnyRow() {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> dataTableRowService.importCsv(itemsId, "title,amount\nPear,1\nPlum,abc\n", DEV_ENVIRONMENT_ID));

        assertTrue(illegalArgumentException.getMessage()
            .startsWith("CSV line 3: Value 'abc' is not a valid integer for column 'amount'"));
        assertEquals(List.of(), dataTableRowService.listRows(itemsId, 10, 0, DEV_ENVIRONMENT_ID));
    }

    @Test
    void testImportCsvNamesTheLineThatTheDatabaseRejectsWithoutImportingAnyRow() {
        DataIntegrityViolationException dataIntegrityViolationException = assertThrows(
            DataIntegrityViolationException.class,
            () -> dataTableRowService.importCsv(
                itemsId, "title,amount\nPear,1\nPlum,3000000000\n", DEV_ENVIRONMENT_ID));

        String message = dataIntegrityViolationException.getMessage();

        assertTrue(message.startsWith("CSV line 3: "), message);
        assertTrue(message.endsWith("; no row was imported"), message);
        assertEquals(List.of(), dataTableRowService.listRows(itemsId, 10, 0, DEV_ENVIRONMENT_ID));
    }

    @Test
    void testExportCsvCanBeImportedAgain() {
        typedId = dataTableService.createTable(
            null, "typed", null,
            List.of(
                new ColumnSpec("active", ColumnType.BOOLEAN), new ColumnSpec("price", ColumnType.NUMBER),
                new ColumnSpec("due", ColumnType.DATE), new ColumnSpec("created", ColumnType.DATE_TIME)),
            DEV_ENVIRONMENT_ID);

        insertTyped(true, "1.5", "2026-01-10", "2026-01-10T08:00:00");
        insertTyped(false, "2.5", "2026-02-10", "2026-02-10T08:00:30.250");

        String csv = dataTableRowService.exportCsv(typedId, DEV_ENVIRONMENT_ID);

        dataTableRowService.importCsv(typedId, csv, DEV_ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(typedId, 10, 0, DEV_ENVIRONMENT_ID);

        assertEquals(4, dataTableRows.size());
        assertEquals(
            dataTableRows.get(0)
                .values(),
            dataTableRows.get(2)
                .values());
        assertEquals(
            dataTableRows.get(1)
                .values(),
            dataTableRows.get(3)
                .values());
    }

    @Test
    void testDeleteRowPublishesTheDeletedRowValues() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            itemsId, Map.of("title", "Apple", "amount", 5), DEV_ENVIRONMENT_ID);

        assertTrue(dataTableRowService.deleteRow(itemsId, dataTableRow.id(), DEV_ENVIRONMENT_ID));

        List<DataTableWebhookEvent> dataTableWebhookEvents = getWebhookEvents(DataTableWebhookType.RECORD_DELETED);

        assertEquals(1, dataTableWebhookEvents.size());
        assertEquals(
            List.of(dataTableRow), dataTableWebhookEvents.getFirst()
                .getRows());
    }

    @Test
    void testInsertRowReturnsAndPublishesTheStoredValues() {
        createTypedTable();

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            typedId, Map.of("active", true, "price", "1.5", "due", "2026-01-10", "created", "2026-01-10T08:00:00"),
            DEV_ENVIRONMENT_ID);

        Map<String, Object> values = dataTableRow.values();

        assertEquals(Set.of("active", "price", "due", "created"), values.keySet());
        assertEquals(true, values.get("active"));
        assertEquals(0, new BigDecimal("1.5").compareTo(new BigDecimal(String.valueOf(values.get("price")))));
        assertEquals(dataTableRowService.getRow(typedId, dataTableRow.id(), DEV_ENVIRONMENT_ID), dataTableRow);

        List<DataTableWebhookEvent> dataTableWebhookEvents = getWebhookEvents(DataTableWebhookType.RECORD_CREATED);

        assertEquals(
            List.of(dataTableRow), dataTableWebhookEvents.getLast()
                .getRows());
    }

    @Test
    void testDeleteAllRowsDeletesEveryRowAndPublishesOneEvent() {
        List<Long> ids = List.of(insertItem("Apple", 5), insertItem("Banana", 20));

        List<DataTableRow> deletedDataTableRows = dataTableRowService.deleteAllRows(itemsId, DEV_ENVIRONMENT_ID);

        assertEquals(ids, getIds(deletedDataTableRows));
        assertEquals(List.of(), dataTableRowService.listRows(itemsId, 10, 0, DEV_ENVIRONMENT_ID));

        List<DataTableWebhookEvent> dataTableWebhookEvents = getWebhookEvents(DataTableWebhookType.RECORD_DELETED);

        assertEquals(1, dataTableWebhookEvents.size());
        assertEquals(
            ids, dataTableWebhookEvents.getFirst()
                .getRows()
                .stream()
                .map(DataTableRow::id)
                .toList());
    }

    @Test
    void testDeleteRowOfMissingRowReturnsFalseAndPublishesNothing() {
        assertFalse(dataTableRowService.deleteRow(itemsId, Long.MAX_VALUE, DEV_ENVIRONMENT_ID));

        assertTrue(getWebhookEvents(DataTableWebhookType.RECORD_DELETED).isEmpty());
    }

    @Test
    void testUpdateRowsReturnsRowsThatNoLongerMatchTheConditions() {
        insertItem("Apple", 5);

        long bananaId = insertItem("Banana", 20);
        long cherryId = insertItem("Cherry", 30);

        List<DataTableRow> updatedDataTableRows = dataTableRowService.updateRows(
            itemsId, DataTableRowConditions.of(List.of(new DataTableRowFilter("amount", Operation.GREATER, 10))),
            Map.of("amount", 0), DEV_ENVIRONMENT_ID);

        assertEquals(List.of(bananaId, cherryId), getIds(updatedDataTableRows));
        assertTrue(updatedDataTableRows.stream()
            .allMatch(dataTableRow -> dataTableRow.values()
                .get("amount") instanceof Number amount && amount.longValue() == 0));
    }

    @Test
    void testUpdateRowReturnsTheUpdatedValues() {
        long appleId = insertItem("Apple", 5);

        insertItem("Banana", 20);

        DataTableRow updatedDataTableRow = dataTableRowService.updateRow(
            itemsId, appleId, Map.of("title", "Green Apple"), DEV_ENVIRONMENT_ID);

        assertEquals(appleId, updatedDataTableRow.id());
        assertEquals("Green Apple", updatedDataTableRow.values()
            .get("title"));
        assertEquals(5L, ((Number) updatedDataTableRow.values()
            .get("amount")).longValue());

        DataTableRow fetchedDataTableRow = Objects.requireNonNull(
            dataTableRowService.getRow(itemsId, appleId, DEV_ENVIRONMENT_ID));

        assertEquals("Green Apple", fetchedDataTableRow.values()
            .get("title"));
        assertEquals(List.of(appleId), getWebhookEventIds(DataTableWebhookType.RECORD_UPDATED));
    }

    @Test
    void testUpdateRowClearsColumnsGivenNullOrBlankValues() {
        long appleId = insertItem("Apple", 5);
        long bananaId = insertItem("Banana", 20);

        DataTableRow dataTableRow = dataTableRowService.updateRow(
            itemsId, appleId, Map.of("amount", "  ", "title", ""), DEV_ENVIRONMENT_ID);

        assertNull(dataTableRow.values()
            .get("amount"));
        assertEquals("", dataTableRow.values()
            .get("title"));

        Map<String, Object> values = new HashMap<>();

        values.put("amount", null);

        dataTableRow = dataTableRowService.updateRow(itemsId, bananaId, values, DEV_ENVIRONMENT_ID);

        assertNull(dataTableRow.values()
            .get("amount"));
        assertEquals("Banana", dataTableRow.values()
            .get("title"));
    }

    @Test
    void testExternalIdIsUniquePerTable() {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            itemsId, Map.of("title", "Apple"), "SKU-1", DEV_ENVIRONMENT_ID);

        assertEquals("SKU-1", dataTableRow.externalId());

        DataTableException dataTableException = assertThrows(
            DataTableException.class,
            () -> dataTableRowService.insertRow(itemsId, Map.of("title", "Pear"), "SKU-1", DEV_ENVIRONMENT_ID));

        assertEquals(DataTableErrorType.ROW_EXTERNAL_ID_CONFLICT, dataTableException.getErrorType());
        assertTrue(
            dataTableRowService.fetchRowByExternalId(itemsId, "SKU-1", DEV_ENVIRONMENT_ID)
                .isPresent());
    }

    @Test
    void testUpsertRowCreatesThenMerges() {
        UpsertResult createdUpsertResult = dataTableRowService.upsertRow(
            itemsId, "SKU-1", Map.of("title", "Apple", "amount", 1), DEV_ENVIRONMENT_ID);

        assertTrue(createdUpsertResult.created());

        UpsertResult updatedUpsertResult = dataTableRowService.upsertRow(
            itemsId, "SKU-1", Map.of("amount", 2), DEV_ENVIRONMENT_ID);

        assertFalse(updatedUpsertResult.created());
        assertEquals(
            createdUpsertResult.row()
                .id(),
            updatedUpsertResult.row()
                .id());
        assertEquals("Apple", updatedUpsertResult.row()
            .values()
            .get("title"));
        assertEquals(
            2L, ((Number) updatedUpsertResult.row()
                .values()
                .get("amount")).longValue());
        assertEquals(1, dataTableRowService.countRows(itemsId, DataTableRowConditions.matchAll(), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testInsertRowsUpsertsKeyedRows() {
        dataTableRowService.insertRow(itemsId, Map.of("title", "old"), "SKU-1", DEV_ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = dataTableRowService.insertRows(
            itemsId, List.of(new NewRow(Map.of("title", "new"), "SKU-1"), new NewRow(Map.of("title", "x"), "SKU-2")),
            CreateStrategy.UPSERT, DEV_ENVIRONMENT_ID);

        assertEquals(2, dataTableRows.size());
        assertEquals(2, dataTableRowService.countRows(itemsId, DataTableRowConditions.matchAll(), DEV_ENVIRONMENT_ID));
        assertEquals(2, getWebhookEventIds(DataTableWebhookType.RECORD_CREATED).size());
        assertEquals(1, getWebhookEventIds(DataTableWebhookType.RECORD_UPDATED).size());
    }

    private static List<Long> getIds(List<DataTableRow> dataTableRows) {
        return dataTableRows.stream()
            .map(DataTableRow::id)
            .toList();
    }

    private List<Long> findItemIds(List<DataTableRowFilter> filters, DataTableRowSort sort) {
        return getIds(
            dataTableRowService.findRows(
                itemsId, toConditions(filters), sort == null ? List.of() : List.of(sort), 100, 0, DEV_ENVIRONMENT_ID));
    }

    private List<Long> findTypedIds(DataTableRowFilter filter) {
        return getIds(
            dataTableRowService.findRows(
                typedId, DataTableRowConditions.of(List.of(filter)), List.of(), 100, 0, DEV_ENVIRONMENT_ID));
    }

    private List<DataTableWebhookEvent> getWebhookEvents(DataTableWebhookType dataTableWebhookType) {
        return applicationEvents.stream(DataTableWebhookEvent.class)
            .filter(dataTableWebhookEvent -> dataTableWebhookEvent.getType() == dataTableWebhookType)
            .toList();
    }

    private List<Long> getWebhookEventIds(DataTableWebhookType dataTableWebhookType) {
        return applicationEvents.stream(DataTableWebhookEvent.class)
            .filter(dataTableWebhookEvent -> dataTableWebhookEvent.getType() == dataTableWebhookType)
            .flatMap(dataTableWebhookEvent -> dataTableWebhookEvent.getRows()
                .stream())
            .map(DataTableRow::id)
            .toList();
    }

    private void createTypedTable() {
        typedId = dataTableService.createTable(
            null, "typed", null,
            List.of(
                new ColumnSpec("active", ColumnType.BOOLEAN), new ColumnSpec("price", ColumnType.NUMBER),
                new ColumnSpec("due", ColumnType.DATE), new ColumnSpec("created", ColumnType.DATE_TIME)),
            DEV_ENVIRONMENT_ID);
    }

    private long insertTyped(Boolean active, String price, String due, String created) {
        Map<String, Object> values = new HashMap<>();

        values.put("active", active);
        values.put("price", price);
        values.put("due", due);
        values.put("created", created);

        DataTableRow dataTableRow = dataTableRowService.insertRow(typedId, values, DEV_ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    private long insertItem(String title, Integer amount) {
        Map<String, Object> values = new HashMap<>();

        values.put("title", title);
        values.put("amount", amount);

        DataTableRow dataTableRow = dataTableRowService.insertRow(itemsId, values, DEV_ENVIRONMENT_ID);

        return dataTableRow.id();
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
        void testSummarizeRowsReportsATimeZoneThatTheDatabaseDoesNotKnow() {
            DataTableRowSummaryCases.verifyUnknownTimeZone(
                createDataTableRowService(
                    DataTableRowSummaryCases.createJdbcTemplateWithUnknownTimeZones(dataSource)),
                summariesId);
        }

        @Test
        void testSummarizeRowsLeavesNoTimeoutOnThePooledConnection() throws SQLException {
            dataTableRowService.insertRow(summariesId, Map.of("status", "open"), DEV_ENVIRONMENT_ID);

            try (HikariDataSource hikariDataSource = createSingleConnectionPool()) {
                DataTableRowService pooledDataTableRowService = createDataTableRowService(
                    new JdbcTemplate(hikariDataSource));

                summarizeWithinOneSecond(pooledDataTableRowService);

                assertEquals(0, getQueryTimeout(hikariDataSource));
            }
        }

        @Test
        void testSummarizeRowsLeavesNoTimeoutOnThePooledConnectionAfterATimeout() throws SQLException {
            dataTableRowService.insertRow(summariesId, Map.of("status", "open"), DEV_ENVIRONMENT_ID);

            try (HikariDataSource hikariDataSource = createSingleConnectionPool()) {
                DataTableRowService slowDataTableRowService = createDataTableRowService(
                    createSlowJdbcTemplate(hikariDataSource));

                assertThrows(QueryTimeoutException.class, () -> summarizeWithinOneSecond(slowDataTableRowService));

                assertEquals(0, getQueryTimeout(hikariDataSource));
            }
        }

        @Test
        void testFindRowsAndCountRowsLeaveNoTimeoutOnThePooledConnection() throws SQLException {
            DataTableRowConditions conditions = DataTableRowConditions.matchAll();
            Duration timeout = Duration.ofSeconds(1);

            dataTableRowService.insertRow(summariesId, Map.of("status", "open"), DEV_ENVIRONMENT_ID);

            try (HikariDataSource hikariDataSource = createSingleConnectionPool()) {
                DataTableRowService pooledDataTableRowService = createDataTableRowService(
                    new JdbcTemplate(hikariDataSource));

                List<DataTableRow> dataTableRows = pooledDataTableRowService.findRows(
                    summariesId, conditions, List.of(), 10, 0, timeout, DEV_ENVIRONMENT_ID);

                assertEquals(1, dataTableRows.size());
                assertEquals(0, getQueryTimeout(hikariDataSource));

                assertEquals(
                    1, pooledDataTableRowService.countRows(summariesId, conditions, timeout, DEV_ENVIRONMENT_ID));
                assertEquals(0, getQueryTimeout(hikariDataSource));
            }
        }

        private HikariDataSource createSingleConnectionPool() throws SQLException {
            DriverManagerDataSource driverManagerDataSource = dataSource.unwrap(DriverManagerDataSource.class);

            HikariDataSource hikariDataSource = new HikariDataSource();

            hikariDataSource.setJdbcUrl(driverManagerDataSource.getUrl());
            hikariDataSource.setUsername(driverManagerDataSource.getUsername());
            hikariDataSource.setPassword(driverManagerDataSource.getPassword());
            hikariDataSource.setMaximumPoolSize(1);

            return hikariDataSource;
        }

        private DataTableRowService createDataTableRowService(JdbcTemplate jdbcTemplate) {
            return new DataTableRowServiceImpl(
                mock(ApplicationEventPublisher.class), dataTableFileColumnRepository,
                mock(DataTableFileService.class), dataTableLinkColumnRepository, dataTableRepository,
                jdbcTemplate);
        }

        private static JdbcTemplate createSlowJdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource) {

                @Override
                @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
                public <T> @Nullable T execute(String sql, PreparedStatementCallback<T> preparedStatementCallback) {
                    return super.execute(
                        sql.replace(") AS summary_rows", ", SYSTEM_RANGE(1, 100000000000)) AS summary_rows"),
                        preparedStatementCallback);
                }
            };
        }

        private static int getQueryTimeout(DataSource dataSource) throws SQLException {
            try (Connection connection = dataSource.getConnection(); Statement statement = connection
                .createStatement()) {

                return statement.getQueryTimeout();
            }
        }

        private void summarizeWithinOneSecond(DataTableRowService dataTableRowService) {
            DataTableRowSummary summary = new DataTableRowSummary(
                List.of(), List.of(new Measure("rows", Function.COUNT, null)), List.of(), 100, ZoneOffset.UTC);

            dataTableRowService.summarizeRows(
                summariesId, DataTableRowConditions.matchAll(), summary, Duration.ofSeconds(1), DEV_ENVIRONMENT_ID);
        }
    }

    @Nested
    class WithJdbcTemplateSpy {

        @MockitoSpyBean
        private JdbcTemplate jdbcTemplate;

        @Test
        void testRowsAreReadAndChangedInSeparateStatements() {
            clearInvocations(jdbcTemplate);

            long appleId = insertItem("Apple", 5);

            assertTrue(countUpdates() > 0);

            clearInvocations(jdbcTemplate);

            dataTableRowService.updateRow(itemsId, appleId, Map.of("title", "Banana"), DEV_ENVIRONMENT_ID);

            assertTrue(countUpdates() > 0);

            clearInvocations(jdbcTemplate);

            dataTableRowService.deleteRow(itemsId, appleId, DEV_ENVIRONMENT_ID);

            assertTrue(countUpdates() > 0);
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
