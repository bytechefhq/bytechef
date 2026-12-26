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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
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
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Unit;
import com.bytechef.platform.data.table.execution.exception.DataTableUnknownTimeZoneException;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.awaitility.Awaitility;
import org.h2.util.DateTimeUtils;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Named;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
class DataTableRowSummaryCases {

    private static final long ENVIRONMENT_ID = 0;
    private static final Measure ROWS = new Measure("rows", Function.COUNT, null);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final ZoneId ZAGREB = ZoneId.of("Europe/Zagreb");

    private final long customersId;
    private final JdbcTemplate jdbcTemplate;

    DataTableRowSummaryCases(JdbcTemplate jdbcTemplate, long customersId) {
        this.jdbcTemplate = jdbcTemplate;
        this.customersId = customersId;
    }

    static List<Named<SummaryCase>> all() {
        return List.of(
            Named.of("the time zone of the JVM is not UTC", DataTableRowSummaryCases::verifyTimeZoneProbe),
            Named.of("dates by unit", DataTableRowSummaryCases::verifyMainDateGroups),
            Named.of("text groups", DataTableRowSummaryCases::verifyMainTextGroups),
            Named.of("all functions without groups", DataTableRowSummaryCases::verifyMainWithoutGroups),
            Named.of("every unit", DataTableRowSummaryCases::verifyEveryUnit),
            Named.of("a date without a unit", DataTableRowSummaryCases::verifyDatesWithoutUnit),
            Named.of("Asia/Kathmandu", DataTableRowSummaryCases::verifyKathmandu),
            Named.of("a clock change", DataTableRowSummaryCases::verifyClockChange),
            Named.of("zones with a fixed offset", DataTableRowSummaryCases::verifyFixedOffsets),
            Named.of("zones named like an abbreviation", DataTableRowSummaryCases::verifyAbbreviatedZones),
            Named.of("a zone under its older name", DataTableRowSummaryCases::verifyOlderZoneName),
            Named.of("the years 202 and 12026", DataTableRowSummaryCases::verifyDistantYears),
            Named.of("rounded averages", DataTableRowSummaryCases::verifyAverages),
            Named.of("averages with 15 digits", DataTableRowSummaryCases::verifyLargeAverage),
            Named.of("a count alone", DataTableRowSummaryCases::verifyCountAlone),
            Named.of("no matching rows", DataTableRowSummaryCases::verifyNoMatchingRows),
            Named.of("a group without amounts", DataTableRowSummaryCases::verifyGroupWithoutAmounts),
            Named.of("conditions with two groups", DataTableRowSummaryCases::verifyConditions),
            Named.of("ties by the keys", DataTableRowSummaryCases::verifyOrderOfTies),
            Named.of("averages without a value last", DataTableRowSummaryCases::verifyOrderOfEmptyAverages),
            Named.of("sorts by a key", DataTableRowSummaryCases::verifyOrderByKey),
            Named.of("the limit of text groups", DataTableRowSummaryCases::verifyLimitOfTextGroups),
            Named.of("the limit of date groups", DataTableRowSummaryCases::verifyLimitOfDateGroups),
            Named.of("a cut inside a value", DataTableRowSummaryCases::verifyCutInsideValue),
            Named.of("a cut inside a month", DataTableRowSummaryCases::verifyCutInsideMonth),
            Named.of("a cut that drops nothing", DataTableRowSummaryCases::verifyCutThatDropsNothing),
            Named.of("refused columns", DataTableRowSummaryCases::verifyRefusedColumns),
            Named.of("measure names that differ in a dotless i", DataTableRowSummaryCases::verifySortOfSimilarNames),
            Named.of("a hostile measure name", DataTableRowSummaryCases::verifyHostileMeasureName),
            Named.of("a link", DataTableRowSummaryCases::verifyLink),
            Named.of("sorts by a link", DataTableRowSummaryCases::verifyOrderByLink),
            Named.of("a link after a month", DataTableRowSummaryCases::verifyLinkAfterMonth),
            Named.of("two links to the same table", DataTableRowSummaryCases::verifyTwoLinksToTheSameTable),
            Named.of("the limit between equal labels", DataTableRowSummaryCases::verifyLimitBetweenEqualLabels),
            Named.of("a cut inside a link", DataTableRowSummaryCases::verifyCutInsideLink),
            Named.of("conditions with a link", DataTableRowSummaryCases::verifyConditionsWithLink),
            Named.of("a link after a month in a time zone", DataTableRowSummaryCases::verifyLinkAfterMonthInTimeZone),
            Named.of("refused links", DataTableRowSummaryCases::verifyRefusedLinks));
    }

    static JdbcTemplate createJdbcTemplateWithUnknownTimeZones(DataSource dataSource) {
        return new JdbcTemplate(dataSource) {

            @Override
            @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
            public <T> @Nullable T execute(String sql, PreparedStatementCallback<T> preparedStatementCallback) {
                return super.execute(
                    sql.replace("AT TIME ZONE ?", "AT TIME ZONE ('Nowhere/' || ?)"), preparedStatementCallback);
            }
        };
    }

    static void verifyUnknownTimeZone(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-12-01T10:00:00", "day", "2026-12-01"));

        Table table = new Table(dataTableRowService, tableId);

        DataTableUnknownTimeZoneException dataTableUnknownTimeZoneException = assertThrows(
            DataTableUnknownTimeZoneException.class,
            () -> table.summarize(ZAGREB, List.of(new GroupColumn("at", null)), ROWS));

        assertInstanceOf(DataAccessException.class, dataTableUnknownTimeZoneException.getCause());

        assertGroups(table.summarize(ZAGREB, List.of(new GroupColumn("day", null)), ROWS), "2026-12-01: 1");
    }

    static List<ColumnSpec> customerColumnSpecs() {
        return List.of(
            new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("status", ColumnType.STRING),
            new ColumnSpec("quantity", ColumnType.INTEGER), new ColumnSpec("k0", ColumnType.STRING),
            new ColumnSpec("l1", ColumnType.STRING));
    }

    static List<ColumnSpec> columnSpecs(long customersId) {
        return List.of(
            new ColumnSpec("at", ColumnType.DATE_TIME), new ColumnSpec("day", ColumnType.DATE),
            new ColumnSpec("amount", ColumnType.NUMBER), new ColumnSpec("pieces", ColumnType.NUMBER),
            new ColumnSpec("status", ColumnType.STRING), new ColumnSpec("quantity", ColumnType.INTEGER),
            new ColumnSpec("active", ColumnType.BOOLEAN),
            new ColumnSpec("customer", ColumnType.LINK, new LinkSpec(customersId, LinkDeleteRule.BLOCK, null)),
            new ColumnSpec("seller", ColumnType.LINK, new LinkSpec(customersId, LinkDeleteRule.BLOCK, null)));
    }

    static void setDefaultTimeZone(TimeZone timeZone, DataSource dataSource) throws SQLException {
        if (!dataSource.isWrapperFor(HikariDataSource.class)) {
            TimeZone.setDefault(timeZone);

            DateTimeUtils.resetCalendar();

            return;
        }

        HikariDataSource hikariDataSource = dataSource.unwrap(HikariDataSource.class);

        HikariPoolMXBean hikariPoolMXBean = hikariDataSource.getHikariPoolMXBean();

        try {
            Awaitility.await("the pool opens no more connections with the previous time zone")
                .atMost(Duration.ofSeconds(30))
                .pollInterval(Duration.ofMillis(5))
                .until(() -> hikariPoolMXBean.getTotalConnections() >= hikariDataSource.getMinimumIdle());
        } finally {
            TimeZone.setDefault(timeZone);

            DateTimeUtils.resetCalendar();

            hikariPoolMXBean.softEvictConnections();
        }
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private void verifyTimeZoneProbe(DataTableRowService dataTableRowService, long tableId) {
        LocalDate localDate = jdbcTemplate.queryForObject(
            "SELECT CAST(TIMESTAMP WITH TIME ZONE '2026-12-01 02:00:00+00' AS DATE)", LocalDate.class);

        assertEquals(LocalDate.of(2026, 11, 30), localDate);
    }

    private void verifyMainDateGroups(DataTableRowService dataTableRowService, long tableId) {
        insertMainRows(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarize(ZAGREB, List.of(new GroupColumn("at", Unit.MONTH)), ROWS),
            "2026-10-01: 2", "2026-12-01: 1", "2027-01-01: 1", "null: 1");
        assertGroups(
            table.summarize(ZAGREB, List.of(new GroupColumn("at", Unit.WEEK)), ROWS),
            "2026-10-19: 2", "2026-11-30: 1", "2026-12-28: 1", "null: 1");
        assertGroups(
            table.summarize(UTC, List.of(new GroupColumn("at", Unit.MONTH)), ROWS),
            "2026-10-01: 2", "2026-11-01: 1", "2026-12-01: 1", "null: 1");
        assertGroups(
            table.summarize(ZAGREB, List.of(new GroupColumn("day", Unit.WEEK)), ROWS),
            "2026-11-30: 1", "2026-12-07: 2", "2026-12-28: 1", "null: 1");
    }

    private void verifyMainTextGroups(DataTableRowService dataTableRowService, long tableId) {
        insertMainRows(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("status", null));

        assertGroups(table.summarize(ZAGREB, groupColumns, ROWS), "done: 1", "open: 2", "null: 2");
        assertGroups(
            table.summarize(ZAGREB, groupColumns, new Measure("total", Function.SUM, "amount")),
            "done: 0.1", "open: 1.5", "null: 2");
        assertGroups(
            table.summarize(ZAGREB, groupColumns, new Measure("total", Function.SUM, "pieces")),
            "done: 9007199254740993", "open: 1", "null: 4");
        assertGroups(
            table.summarize(ZAGREB, groupColumns, new Measure("mean", Function.AVERAGE, "pieces")),
            "done: 9007199254740990", "open: 1", "null: 2");
    }

    private void verifyMainWithoutGroups(DataTableRowService dataTableRowService, long tableId) {
        insertMainRows(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);

        DataTableRowGroups dataTableRowGroups = table.summarize(
            ZAGREB, List.of(), ROWS, new Measure("total", Function.SUM, "amount"),
            new Measure("mean", Function.AVERAGE, "amount"), new Measure("first", Function.MINIMUM, "day"),
            new Measure("last", Function.MAXIMUM, "at"));

        Map<String, @Nullable Object> values = getOnlyValues(dataTableRowGroups);

        assertEquals("5", format(values.get("rows")));
        assertEquals("3.6", format(values.get("total")));
        assertEquals("1.2", format(values.get("mean")));
        assertEquals(java.sql.Date.valueOf("2026-12-06"), values.get("first"));
        assertEquals(Timestamp.from(Instant.parse("2026-12-31T23:30:00Z")), values.get("last"));
        assertFalse(dataTableRowGroups.truncated());
    }

    private void verifyEveryUnit(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-08-22T22:30:00", "day", "2026-08-23"));

        Table table = new Table(dataTableRowService, tableId);

        Map<Unit, String> expectedDates = Map.of(
            Unit.DAY, "2026-08-23", Unit.WEEK, "2026-08-17", Unit.MONTH, "2026-08-01", Unit.QUARTER, "2026-07-01",
            Unit.YEAR, "2026-01-01");

        for (Unit unit : Unit.values()) {
            for (String column : List.of("at", "day")) {
                assertGroups(
                    table.summarize(ZAGREB, List.of(new GroupColumn(column, unit)), ROWS),
                    expectedDates.get(unit) + ": 1");
            }
        }
    }

    private void verifyDatesWithoutUnit(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-08-22T22:30:00", "day", "2026-08-23"));
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-08-23T10:00:00", "day", "2026-08-24"));

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(table.summarize(ZAGREB, List.of(new GroupColumn("at", null)), ROWS), "2026-08-23: 2");
        assertGroups(
            table.summarize(ZAGREB, List.of(new GroupColumn("day", null)), ROWS), "2026-08-23: 1", "2026-08-24: 1");
    }

    private void verifyKathmandu(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-12-01T18:14:00"));
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-12-01T18:15:00"));

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarize(ZoneId.of("Asia/Kathmandu"), List.of(new GroupColumn("at", Unit.DAY)), ROWS),
            "2026-12-01: 1", "2026-12-02: 1");
    }

    private void verifyClockChange(DataTableRowService dataTableRowService, long tableId) {
        for (String at : List.of(
            "2026-03-28T22:59:00", "2026-03-28T23:00:00", "2026-03-29T00:59:00", "2026-03-29T01:00:00",
            "2026-03-29T21:59:00", "2026-03-29T22:00:00")) {

            insertRow(dataTableRowService, tableId, Map.of("at", at));
        }

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarize(ZAGREB, List.of(new GroupColumn("at", Unit.DAY)), ROWS),
            "2026-03-28: 1", "2026-03-29: 4", "2026-03-30: 1");
        assertGroups(
            table.summarize(ZAGREB, List.of(new GroupColumn("at", Unit.WEEK)), ROWS),
            "2026-03-23: 5", "2026-03-30: 1");
    }

    private void verifyFixedOffsets(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-12-01T01:30:00"));
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-12-01T22:30:00"));

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("at", Unit.DAY));

        for (String zone : List.of("+02:00", "UTC+02:00", "GMT+2", "Etc/GMT-2")) {
            assertGroups(
                table.summarize(ZoneId.of(zone), groupColumns, ROWS), "2026-12-01: 1", "2026-12-02: 1");
        }

        assertGroups(
            table.summarize(ZoneId.of("-02:00"), groupColumns, ROWS), "2026-11-30: 1", "2026-12-01: 1");
        assertGroups(table.summarize(ZoneId.of("Z"), groupColumns, ROWS), "2026-12-01: 2");
    }

    private void verifyAbbreviatedZones(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("at", "2006-03-21T04:30:00"));
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-07-15T21:30:00"));
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-07-15T22:30:00"));
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-07-15T23:30:00"));

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("at", Unit.DAY));

        for (String zone : List.of("CET", "MET")) {
            assertGroups(
                table.summarize(ZoneId.of(zone), groupColumns, ROWS), "2006-03-21: 1", "2026-07-15: 1",
                "2026-07-16: 2");
        }

        assertGroups(
            table.summarize(ZoneId.of("EET"), groupColumns, ROWS), "2006-03-21: 1", "2026-07-16: 3");
        assertGroups(
            table.summarize(ZoneId.of("WET"), groupColumns, ROWS), "2006-03-21: 1", "2026-07-15: 2", "2026-07-16: 1");

        for (String zone : List.of("EST5EDT", "CST6CDT", "MST7MDT", "PST8PDT")) {
            assertGroups(
                table.summarize(ZoneId.of(zone), groupColumns, ROWS), "2006-03-20: 1", "2026-07-15: 3");
        }
    }

    private void verifyOlderZoneName(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-12-01T18:15:00"));
        insertRow(dataTableRowService, tableId, Map.of("at", "2026-12-01T18:45:00"));

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarize(ZoneId.of("Asia/Calcutta"), List.of(new GroupColumn("at", Unit.DAY)), ROWS),
            "2026-12-01: 1", "2026-12-02: 1");
    }

    private void verifyDistantYears(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("at", "0202-06-15T12:00:00", "day", "0202-06-15"));
        insertRow(dataTableRowService, tableId, Map.of("at", "+12026-06-15T12:00:00", "day", "+12026-06-15"));

        Table table = new Table(dataTableRowService, tableId);

        for (String column : List.of("at", "day")) {
            assertKeys(
                table.summarize(ZAGREB, List.of(new GroupColumn(column, Unit.MONTH)), ROWS), column,
                LocalDate.of(202, 6, 1), LocalDate.of(12026, 6, 1));
            assertKeys(
                table.summarize(ZAGREB, List.of(new GroupColumn(column, Unit.YEAR)), ROWS), column,
                LocalDate.of(202, 1, 1), LocalDate.of(12026, 1, 1));
        }
    }

    private void verifyAverages(DataTableRowService dataTableRowService, long tableId) {
        for (int value : List.of(1, 2, 2)) {
            insertRow(dataTableRowService, tableId, Map.of("quantity", value, "pieces", value));
        }

        Table table = new Table(dataTableRowService, tableId);

        for (String column : List.of("quantity", "pieces")) {
            DataTableRowGroups dataTableRowGroups = table.summarize(
                UTC, List.of(), new Measure("mean", Function.AVERAGE, column),
                new Measure("total", Function.SUM, column));

            Map<String, @Nullable Object> values = getOnlyValues(dataTableRowGroups);

            assertInstanceOf(BigDecimal.class, values.get("mean"));
            assertEquals("1.666666667", format(values.get("mean")));
            assertEquals("5", format(values.get("total")));
        }
    }

    private void verifyLargeAverage(DataTableRowService dataTableRowService, long tableId) {
        for (int value : List.of(10000000, 10000001, 10000001)) {
            insertRow(dataTableRowService, tableId, Map.of("quantity", value, "pieces", value));
        }

        Table table = new Table(dataTableRowService, tableId);

        for (String column : List.of("quantity", "pieces")) {
            assertGroups(
                table.summarize(UTC, List.of(), new Measure("mean", Function.AVERAGE, column)), ": 10000000.6666667");
        }
    }

    private void verifyCountAlone(DataTableRowService dataTableRowService, long tableId) {
        insertMainRows(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(table.summarize(UTC, List.of(), ROWS), ": 5");
        assertGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC, List.of(),
                List.of(new DataTableRowSort("rows", Direction.DESC)),
                1, ROWS),
            ": 5");
    }

    private void verifyNoMatchingRows(DataTableRowService dataTableRowService, long tableId) {
        insertMainRows(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);
        DataTableRowConditions conditions = DataTableRowConditions.of(
            List.of(new DataTableRowFilter("status", Operation.EQUALS, "missing")));
        Measure[] measures = {
            ROWS, new Measure("total", Function.SUM, "amount"), new Measure("mean", Function.AVERAGE, "amount"),
            new Measure("first", Function.MINIMUM, "day"), new Measure("last", Function.MAXIMUM, "at")
        };

        assertGroups(
            table.summarize(conditions, ZAGREB, List.of(), List.of(), 100, measures), ": 0 | 0 | null | null | null");
        assertGroups(
            table.summarize(
                conditions, ZAGREB, List.of(new GroupColumn("status", null)), List.of(), 100, measures));
    }

    private void verifyGroupWithoutAmounts(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("status", "a"));
        insertRow(dataTableRowService, tableId, Map.of("status", "b", "amount", 2));

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarize(
                UTC, List.of(new GroupColumn("status", null)), new Measure("total", Function.SUM, "amount"),
                new Measure("mean", Function.AVERAGE, "amount")),
            "a: 0 | null", "b: 2 | 2");
    }

    private void verifyConditions(DataTableRowService dataTableRowService, long tableId) {
        insertMainRows(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);
        DataTableRowConditions conditions = DataTableRowConditions.anyOf(
            List.of(
                List.of(new DataTableRowFilter("status", Operation.EQUALS, "open")),
                List.of(new DataTableRowFilter("amount", Operation.GREATER, 1))));

        assertGroups(table.summarize(conditions, ZAGREB, List.of(), List.of(), 100, ROWS), ": 3");
        assertGroups(
            table.summarize(
                conditions, ZAGREB, List.of(new GroupColumn("at", Unit.MONTH), new GroupColumn("status", null)),
                List.of(), 100, ROWS),
            "2026-10-01 | open: 1", "2026-12-01 | open: 1", "2027-01-01 | null: 1");
    }

    private void verifyOrderOfTies(DataTableRowService dataTableRowService, long tableId) {
        insertStatusRow(dataTableRowService, tableId, null, 1);
        insertStatusRow(dataTableRowService, tableId, "b", 1);
        insertStatusRow(dataTableRowService, tableId, "a", null);
        insertStatusRow(dataTableRowService, tableId, "a", 3);
        insertStatusRow(dataTableRowService, tableId, "a", 2);
        insertStatusRow(dataTableRowService, tableId, "c", 1);
        insertStatusRow(dataTableRowService, tableId, "c", 1);

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarizeStatuses(List.of(new DataTableRowSort("rows", Direction.DESC)), 100),
            "c | 1: 2", "a | 2: 1", "a | 3: 1", "a | null: 1", "b | 1: 1", "null | 1: 1");
    }

    private void verifyOrderOfEmptyAverages(DataTableRowService dataTableRowService, long tableId) {
        insertStatusRow(dataTableRowService, tableId, "a", 1);
        insertStatusRow(dataTableRowService, tableId, "b", null);
        insertStatusRow(dataTableRowService, tableId, "c", 3);

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("status", null));
        Measure measure = new Measure("mean", Function.AVERAGE, "quantity");

        assertGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC, groupColumns,
                List.of(new DataTableRowSort("mean", Direction.ASC)), 100, measure),
            "a: 1", "c: 3", "b: null");
        assertGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC, groupColumns,
                List.of(new DataTableRowSort("mean", Direction.DESC)), 100, measure),
            "c: 3", "a: 1", "b: null");
    }

    private void verifyOrderByKey(DataTableRowService dataTableRowService, long tableId) {
        insertStatusRow(dataTableRowService, tableId, "a", 1);
        insertStatusRow(dataTableRowService, tableId, "a", 2);
        insertStatusRow(dataTableRowService, tableId, null, 1);
        insertStatusRow(dataTableRowService, tableId, "b", 1);

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarizeStatuses(List.of(new DataTableRowSort("STATUS", Direction.DESC)), 100),
            "b | 1: 1", "a | 1: 1", "a | 2: 1", "null | 1: 1");
        assertGroups(
            table.summarizeStatuses(
                List.of(
                    new DataTableRowSort("quantity", Direction.DESC), new DataTableRowSort("status", Direction.DESC)),
                100),
            "a | 2: 1", "b | 1: 1", "a | 1: 1", "null | 1: 1");
    }

    private void verifyLimitOfTextGroups(DataTableRowService dataTableRowService, long tableId) {
        for (String status : List.of("d", "b", "c", "a")) {
            insertStatusRow(dataTableRowService, tableId, status, 1);
        }

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("status", null));

        assertTruncatedGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 3, ROWS),
            "a: 1", "b: 1", "c: 1");
        assertGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 4, ROWS),
            "a: 1", "b: 1", "c: 1", "d: 1");
    }

    private void verifyLimitOfDateGroups(DataTableRowService dataTableRowService, long tableId) {
        for (String day : List.of("2026-03-05", "2026-01-05", "2026-02-05")) {
            insertRow(dataTableRowService, tableId, Map.of("day", day));
        }

        insertRow(dataTableRowService, tableId, Map.of("status", "a"));

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("day", Unit.MONTH));

        assertTruncatedGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 3, ROWS),
            "2026-02-01: 1", "2026-03-01: 1", "null: 1");
        assertGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 4, ROWS),
            "2026-01-01: 1", "2026-02-01: 1", "2026-03-01: 1", "null: 1");
        assertTruncatedGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC, groupColumns,
                List.of(new DataTableRowSort("day", Direction.ASC)), 3, ROWS),
            "2026-01-01: 1", "2026-02-01: 1", "2026-03-01: 1");
    }

    private void verifyCutInsideValue(DataTableRowService dataTableRowService, long tableId) {
        for (String status : List.of("a", "b")) {
            insertStatusRow(dataTableRowService, tableId, status, 1);
            insertStatusRow(dataTableRowService, tableId, status, 2);
        }

        insertStatusRow(dataTableRowService, tableId, null, 1);
        insertStatusRow(dataTableRowService, tableId, null, 2);

        Table table = new Table(dataTableRowService, tableId);

        assertTruncatedGroups(table.summarizeStatuses(List.of(), 3), "a | 1: 1", "a | 2: 1");
        assertTruncatedGroups(
            table.summarizeStatuses(List.of(new DataTableRowSort("status", Direction.DESC)), 3), "b | 1: 1",
            "b | 2: 1");
        assertTruncatedGroups(
            table.summarizeStatuses(List.of(), 5), "a | 1: 1", "a | 2: 1", "b | 1: 1", "b | 2: 1");
    }

    private void verifyCutInsideMonth(DataTableRowService dataTableRowService, long tableId) {
        insertRow(dataTableRowService, tableId, Map.of("day", "2026-01-05", "status", "a"));
        insertRow(dataTableRowService, tableId, Map.of("day", "2026-01-06", "status", "b"));
        insertRow(dataTableRowService, tableId, Map.of("day", "2026-02-05", "status", "a"));
        insertRow(dataTableRowService, tableId, Map.of("status", "a"));

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("day", Unit.MONTH), new GroupColumn("status", null));

        assertTruncatedGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 3, ROWS),
            "2026-02-01 | a: 1", "null | a: 1");
        assertGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 4, ROWS),
            "2026-01-01 | a: 1", "2026-01-01 | b: 1", "2026-02-01 | a: 1", "null | a: 1");
    }

    private void verifyCutThatDropsNothing(DataTableRowService dataTableRowService, long tableId) {
        insertStatusRow(dataTableRowService, tableId, "a", 1);
        insertStatusRow(dataTableRowService, tableId, "a", 2);
        insertStatusRow(dataTableRowService, tableId, "a", 3);
        insertStatusRow(dataTableRowService, tableId, "b", 1);
        insertStatusRow(dataTableRowService, tableId, "b", 1);
        insertStatusRow(dataTableRowService, tableId, "b", 2);

        Table table = new Table(dataTableRowService, tableId);

        assertTruncatedGroups(table.summarizeStatuses(List.of(), 2), "a | 1: 1", "a | 2: 1");
        assertTruncatedGroups(table.summarizeStatuses(List.of(), 3), "a | 1: 1", "a | 2: 1", "a | 3: 1");
        assertTruncatedGroups(
            table.summarizeStatuses(List.of(new DataTableRowSort("rows", Direction.DESC)), 2), "b | 1: 2",
            "a | 1: 1");
    }

    private void verifyRefusedColumns(DataTableRowService dataTableRowService, long tableId) {
        Table table = new Table(dataTableRowService, tableId);

        assertRefused(table, List.of(), new Measure("total", Function.SUM, "status"), "status", "NUMBER, INTEGER");
        assertRefused(table, List.of(), new Measure("mean", Function.AVERAGE, "day"), "day", "NUMBER, INTEGER");
        assertRefused(
            table, List.of(), new Measure("last", Function.MAXIMUM, "active"), "active",
            "NUMBER, INTEGER, DATE, DATE_TIME");
        assertRefused(
            table, List.of(), new Measure("first", Function.MINIMUM, "status"), "status",
            "NUMBER, INTEGER, DATE, DATE_TIME");
        assertRefused(
            table, List.of(), new Measure("last", Function.MAXIMUM, "customer"), "customer",
            "NUMBER, INTEGER, DATE, DATE_TIME");
        assertRefused(table, List.of(new GroupColumn("status", Unit.DAY)), ROWS, "status", "DATE, DATE_TIME");
        assertRefused(table, List.of(new GroupColumn("missing", null)), ROWS, "missing", "status");
        assertRefused(table, List.of(), new Measure("total", Function.SUM, "missing"), "missing", "status");
    }

    private void verifySortOfSimilarNames(DataTableRowService dataTableRowService, long tableId) {
        insertStatusRow(dataTableRowService, tableId, "a", 5);
        insertStatusRow(dataTableRowService, tableId, "b", 1);
        insertStatusRow(dataTableRowService, tableId, "b", 1);

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC, List.of(new GroupColumn("status", null)),
                List.of(new DataTableRowSort("I", Direction.DESC)), 100, new Measure("\u0131", Function.COUNT, null),
                new Measure("I", Function.SUM, "quantity")),
            "a: 1 | 5", "b: 2 | 2");
    }

    private void verifyHostileMeasureName(DataTableRowService dataTableRowService, long tableId) {
        insertStatusRow(dataTableRowService, tableId, "a", 1);
        insertStatusRow(dataTableRowService, tableId, "b", 2);

        String name = "x\" FROM t; --";
        Table table = new Table(dataTableRowService, tableId);

        DataTableRowGroups dataTableRowGroups = table.summarize(
            DataTableRowConditions.matchAll(), UTC, List.of(new GroupColumn("status", null)),
            List.of(new DataTableRowSort(name, Direction.DESC)), 100, new Measure(name, Function.SUM, "quantity"));

        assertGroups(dataTableRowGroups, "b: 2", "a: 1");

        for (DataTableRowGroups.Group group : dataTableRowGroups.groups()) {
            Map<String, @Nullable Object> values = group.values();

            assertTrue(values.containsKey(name));
        }
    }

    private void verifyLink(DataTableRowService dataTableRowService, long tableId) {
        insertRequests(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("customer", null, "name"));

        assertGroups(
            table.summarize(UTC, groupColumns, ROWS, new Measure("total", Function.SUM, "quantity")), "4#4: 1 | 3",
            "5#5: 1 | 7", "adams#2: 1 | 5", "smith#1: 2 | 3", "smith#3: 1 | 4", "null: 1 | 6");
        assertGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC, groupColumns,
                List.of(new DataTableRowSort("rows", Direction.DESC)), 100, ROWS),
            "smith#1: 2", "4#4: 1", "5#5: 1", "adams#2: 1", "smith#3: 1", "null: 1");
        assertGroups(
            table.summarize(UTC, List.of(new GroupColumn("CUSTOMER", null, "NAME")), ROWS), "4#4: 1", "5#5: 1",
            "adams#2: 1", "smith#1: 2", "smith#3: 1", "null: 1");
    }

    private void verifyOrderByLink(DataTableRowService dataTableRowService, long tableId) {
        insertRequests(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);
        DataTableRowSort customerSort = new DataTableRowSort("customer", Direction.DESC);

        assertGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC, List.of(new GroupColumn("customer", null, "name")),
                List.of(customerSort), 100, ROWS),
            "smith#1: 2", "smith#3: 1", "adams#2: 1", "5#5: 1", "4#4: 1", "null: 1");
        assertGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC,
                List.of(new GroupColumn("customer", null, "name"), new GroupColumn("quantity", null)),
                List.of(customerSort, new DataTableRowSort("quantity", Direction.DESC)), 100, ROWS),
            "smith#1 | 2: 1", "smith#1 | 1: 1", "smith#3 | 4: 1", "adams#2 | 5: 1", "5#5 | 7: 1", "4#4 | 3: 1",
            "null | 6: 1");
    }

    private void verifyLinkAfterMonth(DataTableRowService dataTableRowService, long tableId) {
        insertCustomers(dataTableRowService);

        insertRow(dataTableRowService, tableId, Map.of("day", "2026-01-05", "customer", 1));
        insertRow(dataTableRowService, tableId, Map.of("day", "2026-02-05", "customer", 3));
        insertRow(dataTableRowService, tableId, Map.of("day", "2026-02-06", "customer", 1));
        insertRow(dataTableRowService, tableId, Map.of("day", "2026-02-07", "customer", 2));
        insertRow(dataTableRowService, tableId, Map.of("day", "2026-02-08"));
        insertRow(dataTableRowService, tableId, Map.of("customer", 2));

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(
            new GroupColumn("day", Unit.MONTH), new GroupColumn("customer", null, "name"));

        assertGroups(
            table.summarize(UTC, groupColumns, ROWS), "2026-01-01 | smith#1: 1", "2026-02-01 | adams#2: 1",
            "2026-02-01 | smith#1: 1", "2026-02-01 | smith#3: 1", "2026-02-01 | null: 1", "null | adams#2: 1");
        assertTruncatedGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 5, ROWS),
            "2026-02-01 | adams#2: 1", "2026-02-01 | smith#1: 1", "2026-02-01 | smith#3: 1", "2026-02-01 | null: 1",
            "null | adams#2: 1");
    }

    private void verifyTwoLinksToTheSameTable(DataTableRowService dataTableRowService, long tableId) {
        insertCustomers(dataTableRowService);

        insertRow(dataTableRowService, tableId, Map.of("customer", 1, "seller", 2));
        insertRow(dataTableRowService, tableId, Map.of("customer", 1, "seller", 3));
        insertRow(dataTableRowService, tableId, Map.of("customer", 2, "seller", 1));
        insertRow(dataTableRowService, tableId, Map.of("customer", 3));

        Table table = new Table(dataTableRowService, tableId);

        assertGroups(
            table.summarize(
                UTC, List.of(new GroupColumn("customer", null, "name"), new GroupColumn("seller", null, "status")),
                ROWS),
            "adams#2 | gold#1: 1", "smith#1 | open#3: 1", "smith#1 | silver#2: 1", "smith#3 | null: 1");
    }

    private void verifyLimitBetweenEqualLabels(DataTableRowService dataTableRowService, long tableId) {
        insertRequests(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("customer", null, "name"));

        assertTruncatedGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 4, ROWS), "4#4: 1",
            "5#5: 1", "adams#2: 1", "smith#1: 2");
    }

    private void verifyCutInsideLink(DataTableRowService dataTableRowService, long tableId) {
        insertCustomers(dataTableRowService);

        for (int customerId : List.of(3, 1)) {
            for (String status : List.of("b", "a")) {
                insertRow(dataTableRowService, tableId, Map.of("customer", customerId, "status", status));
            }
        }

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(
            new GroupColumn("customer", null, "name"), new GroupColumn("status", null));

        assertTruncatedGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 3, ROWS),
            "smith#1 | a: 1", "smith#1 | b: 1");
        assertTruncatedGroups(
            table.summarize(
                DataTableRowConditions.matchAll(), UTC, groupColumns,
                List.of(
                    new DataTableRowSort("customer", Direction.DESC), new DataTableRowSort("status", Direction.DESC)),
                3, ROWS),
            "smith#1 | b: 1", "smith#1 | a: 1");
        assertTruncatedGroups(
            table.summarize(DataTableRowConditions.matchAll(), UTC, groupColumns, List.of(), 1, ROWS),
            "smith#1 | a: 1");
    }

    private void verifyConditionsWithLink(DataTableRowService dataTableRowService, long tableId) {
        insertRequests(dataTableRowService, tableId);

        Table table = new Table(dataTableRowService, tableId);
        List<GroupColumn> groupColumns = List.of(new GroupColumn("customer", null, "name"));

        assertGroups(
            table.summarize(
                DataTableRowConditions.of(List.of(new DataTableRowFilter("status", Operation.EQUALS, "open"))), UTC,
                groupColumns, List.of(), 100, ROWS),
            "adams#2: 1", "smith#1: 1");
        assertGroups(
            table.summarize(
                DataTableRowConditions.of(List.of(new DataTableRowFilter("status", Operation.EQUALS, "gold"))), UTC,
                groupColumns, List.of(), 100, ROWS));
        assertGroups(
            table.summarize(
                DataTableRowConditions.of(List.of(new DataTableRowFilter("customer", Operation.EQUALS, 3))), UTC,
                groupColumns, List.of(), 100, ROWS),
            "smith#3: 1");
    }

    private void verifyLinkAfterMonthInTimeZone(DataTableRowService dataTableRowService, long tableId) {
        insertCustomer(dataTableRowService, 1, Map.of("name", "smith", "k0", "b", "l1", "a"));
        insertCustomer(dataTableRowService, 2, Map.of("name", "adams", "k0", "a", "l1", "b"));

        insertRow(
            dataTableRowService, tableId, Map.of("at", "2026-11-30T23:30:00", "customer", 1, "status", "open"));
        insertRow(
            dataTableRowService, tableId, Map.of("at", "2026-11-30T22:30:00", "customer", 2, "status", "open"));
        insertRow(
            dataTableRowService, tableId, Map.of("at", "2026-12-10T10:00:00", "customer", 2, "status", "open"));
        insertRow(
            dataTableRowService, tableId, Map.of("at", "2026-12-11T10:00:00", "customer", 1, "status", "done"));
        insertRow(
            dataTableRowService, tableId, Map.of("at", "2026-12-12T10:00:00", "customer", 1, "status", "open"));

        Table table = new Table(dataTableRowService, tableId);
        DataTableRowConditions conditions = DataTableRowConditions.of(
            List.of(new DataTableRowFilter("status", Operation.EQUALS, "open")));
        List<GroupColumn> groupColumns = List.of(
            new GroupColumn("at", Unit.MONTH), new GroupColumn("customer", null, "name"));

        assertGroups(
            table.summarize(conditions, ZAGREB, groupColumns, List.of(), 100, ROWS), "2026-11-01 | adams#2: 1",
            "2026-12-01 | adams#2: 1", "2026-12-01 | smith#1: 2");
        assertTruncatedGroups(
            table.summarize(conditions, ZAGREB, groupColumns, List.of(), 2, ROWS), "2026-12-01 | adams#2: 1",
            "2026-12-01 | smith#1: 2");
    }

    private void verifyRefusedLinks(DataTableRowService dataTableRowService, long tableId) {
        Table table = new Table(dataTableRowService, tableId);

        assertRefused(table, List.of(new GroupColumn("customer", null)), ROWS, "customer", "label");
        assertRefused(table, List.of(new GroupColumn("status", null, "name")), ROWS, "status", "LINK");
        assertRefused(table, List.of(new GroupColumn("customer", null, "quantity")), ROWS, "quantity", "STRING");
        assertRefused(table, List.of(new GroupColumn("customer", null, "missing")), ROWS, "missing", "Unknown column");
        assertRefused(
            table, List.of(new GroupColumn("customer", null, "name\" FROM t; --")), ROWS, "name\" FROM t; --",
            "Unknown column");
        assertRefused(table, List.of(new GroupColumn("customer", Unit.DAY, "name")), ROWS, "customer",
            "DATE, DATE_TIME");

        for (Function function : List.of(Function.AVERAGE, Function.MAXIMUM, Function.MINIMUM, Function.SUM)) {
            assertRefused(table, List.of(), new Measure("value", function, "customer"), "customer", "NUMBER, INTEGER");
        }
    }

    private void insertCustomers(DataTableRowService dataTableRowService) {
        insertCustomer(dataTableRowService, 1, Map.of("name", "smith", "status", "gold"));
        insertCustomer(dataTableRowService, 2, Map.of("name", "adams", "status", "silver"));
        insertCustomer(dataTableRowService, 3, Map.of("name", "smith", "status", "open"));
        insertCustomer(dataTableRowService, 4, Map.of("name", ""));
        insertCustomer(dataTableRowService, 5, Map.of());
    }

    private void insertCustomer(
        DataTableRowService dataTableRowService, long expectedCustomerId, Map<String, Object> values) {

        DataTableRow dataTableRow = insertRow(dataTableRowService, customersId, values);
        Map<String, Object> storedValues = dataTableRow.values();

        assertEquals(expectedCustomerId, dataTableRow.id());
        assertEquals(values.get("name"), storedValues.get("name"));
    }

    private void insertRequests(DataTableRowService dataTableRowService, long tableId) {
        insertCustomers(dataTableRowService);

        insertRow(dataTableRowService, tableId, Map.of("customer", 1, "quantity", 1, "status", "open"));
        insertRow(dataTableRowService, tableId, Map.of("customer", 1, "quantity", 2));
        insertRow(dataTableRowService, tableId, Map.of("customer", 4, "quantity", 3));
        insertRow(dataTableRowService, tableId, Map.of("customer", 3, "quantity", 4));
        insertRow(dataTableRowService, tableId, Map.of("customer", 2, "quantity", 5, "status", "open"));
        insertRow(dataTableRowService, tableId, Map.of("quantity", 6));
        insertRow(dataTableRowService, tableId, Map.of("customer", 5, "quantity", 7));
    }

    private void insertMainRows(DataTableRowService dataTableRowService, long tableId) {
        insertRow(
            dataTableRowService, tableId,
            Map.of("at", "2026-11-30T23:30:00", "day", "2026-12-06", "amount", "1.5", "pieces", 1, "status", "open"));

        DataTableRow emptyTextRow = insertRow(
            dataTableRowService, tableId,
            Map.of("at", "2026-12-31T23:30:00", "day", "2026-12-07", "amount", 2, "pieces", 2));

        insertRow(dataTableRowService, tableId, Map.of("at", "2026-10-25T00:30:00", "pieces", 2));
        insertRow(
            dataTableRowService, tableId,
            Map.of("day", "2027-01-01", "amount", "0.1", "pieces", "9007199254740993", "status", "done"));
        insertRow(
            dataTableRowService, tableId, Map.of("at", "2026-10-25T01:30:00", "day", "2026-12-07", "status", "open"));

        int updatedRowCount = jdbcTemplate.update(
            "UPDATE \"" + DataTablePhysicalNameUtils.getPhysicalName(ENVIRONMENT_ID, tableId)
                + "\" SET \"status\" = '' WHERE \"id\" = ?",
            emptyTextRow.id());

        assertEquals(1, updatedRowCount);
    }

    private static DataTableRow insertRow(
        DataTableRowService dataTableRowService, long tableId, Map<String, Object> values) {

        return dataTableRowService.insertRow(tableId, values, ENVIRONMENT_ID);
    }

    private static void insertStatusRow(
        DataTableRowService dataTableRowService, long tableId, @Nullable String status, @Nullable Integer quantity) {

        Map<String, Object> values = new HashMap<>();

        values.put("status", status);
        values.put("quantity", quantity);

        insertRow(dataTableRowService, tableId, values);
    }

    private static void assertGroups(DataTableRowGroups dataTableRowGroups, String... expectedGroups) {
        assertEquals(List.of(expectedGroups), format(dataTableRowGroups));
        assertFalse(dataTableRowGroups.truncated());
    }

    private static void assertTruncatedGroups(DataTableRowGroups dataTableRowGroups, String... expectedGroups) {
        assertEquals(List.of(expectedGroups), format(dataTableRowGroups));
        assertTrue(dataTableRowGroups.truncated());
    }

    private static void assertKeys(DataTableRowGroups dataTableRowGroups, String column, Object... expectedKeys) {
        List<Object> keys = dataTableRowGroups.groups()
            .stream()
            .map(DataTableRowGroups.Group::keys)
            .map(groupKeys -> Objects.requireNonNull(groupKeys.get(column)))
            .toList();

        assertEquals(List.of(expectedKeys), keys);
    }

    private static void assertRefused(
        Table table, List<GroupColumn> groupColumns, Measure measure, String expectedColumn, String expectedFit) {

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class, () -> table.summarize(UTC, groupColumns, measure));

        String message = illegalArgumentException.getMessage();

        assertTrue(message.contains(expectedColumn), message);
        assertTrue(message.contains(expectedFit), message);
    }

    private static Map<String, @Nullable Object> getOnlyValues(DataTableRowGroups dataTableRowGroups) {
        List<DataTableRowGroups.Group> groups = dataTableRowGroups.groups();

        assertEquals(1, groups.size());

        DataTableRowGroups.Group group = groups.getFirst();

        assertEquals(Map.of(), group.keys());

        return group.values();
    }

    private static List<String> format(DataTableRowGroups dataTableRowGroups) {
        return dataTableRowGroups.groups()
            .stream()
            .map(group -> format(group.keys()) + ": " + format(group.values()))
            .toList();
    }

    private static String format(Map<String, @Nullable Object> entries) {
        Collection<@Nullable Object> values = entries.values();

        return values.stream()
            .map(DataTableRowSummaryCases::format)
            .collect(Collectors.joining(" | "));
    }

    private static String format(@Nullable Object value) {
        return switch (value) {
            case null -> "null";
            case Number number -> {
                BigDecimal decimal = new BigDecimal(String.valueOf(number));

                BigDecimal strippedDecimal = decimal.stripTrailingZeros();

                yield strippedDecimal.toPlainString();
            }
            case String text -> text;
            case LocalDate localDate -> String.valueOf(localDate);
            case DataTableRowGroups.LinkKey linkKey -> linkKey.label() + "#" + linkKey.id();
            default -> throw new AssertionError("Unexpected value of " + value.getClass() + ": " + value);
        };
    }

    @FunctionalInterface
    interface SummaryCase {

        void verify(DataTableRowSummaryCases dataTableRowSummaryCases, DataTableRowService service, long tableId);
    }

    private record Table(DataTableRowService dataTableRowService, long tableId) {

        private DataTableRowGroups summarize(ZoneId timeZone, List<GroupColumn> groupColumns, Measure... measures) {
            return summarize(DataTableRowConditions.matchAll(), timeZone, groupColumns, List.of(), 100, measures);
        }

        private DataTableRowGroups summarize(
            DataTableRowConditions conditions, ZoneId timeZone, List<GroupColumn> groupColumns,
            List<DataTableRowSort> sorts, int limit, Measure... measures) {

            return dataTableRowService.summarizeRows(
                tableId, conditions, new DataTableRowSummary(groupColumns, List.of(measures), sorts, limit, timeZone),
                TIMEOUT, ENVIRONMENT_ID);
        }

        private DataTableRowGroups summarizeStatuses(List<DataTableRowSort> sorts, int limit) {
            return summarize(
                DataTableRowConditions.matchAll(), UTC,
                List.of(new GroupColumn("status", null), new GroupColumn("quantity", null)), sorts, limit, ROWS);
        }
    }
}
