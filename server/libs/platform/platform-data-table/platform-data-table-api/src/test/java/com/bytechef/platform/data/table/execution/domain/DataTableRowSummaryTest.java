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

package com.bytechef.platform.data.table.execution.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.platform.data.table.execution.domain.DataTableRowSort.Direction;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Unit;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DataTableRowSummaryTest {

    private static final Measure ROWS = new Measure("rows", Function.COUNT, null);
    private static final GroupColumn STATUS = new GroupColumn("status", null);

    @Test
    void testKeepsValidValues() {
        List<Measure> measures = createMeasures(5);
        List<GroupColumn> expectedGroupColumns = List.of(STATUS, new GroupColumn("due", Unit.MONTH));
        List<GroupColumn> groupColumns = new ArrayList<>(expectedGroupColumns);
        List<DataTableRowSort> sorts = List.of(
            new DataTableRowSort("STATUS", Direction.DESC), new DataTableRowSort("Measure 1", Direction.ASC));

        DataTableRowSummary dataTableRowSummary = new DataTableRowSummary(
            groupColumns, measures, sorts, 500, ZoneId.of("Europe/Zagreb"));

        groupColumns.clear();

        assertEquals(expectedGroupColumns, dataTableRowSummary.groupColumns());
        assertEquals(measures, dataTableRowSummary.measures());
        assertEquals(sorts, dataTableRowSummary.sorts());
        assertEquals(500, dataTableRowSummary.limit());
    }

    @Test
    void testGroupColumnTakesALabelColumnThatIsNotBlank() {
        GroupColumn groupColumn = new GroupColumn("customer", null, "name");

        assertEquals("name", groupColumn.labelColumn());
        assertNull(STATUS.labelColumn());
        assertMessageContains("customer", () -> new GroupColumn("customer", null, " "));
    }

    @Test
    void testRejectsMoreThanTwoGroupColumns() {
        assertRejected(
            "3", List.of(STATUS, new GroupColumn("city", null), new GroupColumn("due", null)), List.of(ROWS),
            List.of(), 100);
    }

    @Test
    void testRejectsNoMeasuresAndMoreThanFive() {
        assertRejected("0", List.of(), List.of(), List.of(), 100);
        assertRejected("6", List.of(), createMeasures(6), List.of(), 100);
    }

    @Test
    void testRejectsLimitsOutOfRange() {
        assertRejected("0", List.of(), List.of(ROWS), List.of(), 0);
        assertRejected("501", List.of(), List.of(ROWS), List.of(), 501);
    }

    @Test
    void testRejectsBlankAndTooLongMeasureNames() {
        String longestName = "a".repeat(100);

        Measure measure = new Measure(longestName, Function.COUNT, null);

        assertEquals(longestName, measure.name());
        assertMessageContains("COUNT", () -> new Measure(" ", Function.COUNT, null));
        assertMessageContains("a".repeat(101), () -> new Measure("a".repeat(101), Function.COUNT, null));
    }

    @Test
    void testRejectsNamesUsedTwice() {
        assertRejected(
            "ROWS", List.of(), List.of(ROWS, new Measure("ROWS", Function.SUM, "amount")), List.of(), 100);
        assertRejected(
            "Status", List.of(STATUS, new GroupColumn("Status", null)), List.of(ROWS), List.of(), 100);
        assertRejected(
            "STATUS", List.of(STATUS), List.of(new Measure("STATUS", Function.COUNT, null)), List.of(), 100);
    }

    @Test
    void testRejectsSortsByUnknownNamesAndTwiceByTheSame() {
        assertRejected(
            "amount", List.of(STATUS), List.of(ROWS), List.of(new DataTableRowSort("amount", Direction.ASC)), 100);
        assertRejected(
            "Rows", List.of(STATUS), List.of(ROWS),
            List.of(new DataTableRowSort("rows", Direction.ASC), new DataTableRowSort("Rows", Direction.DESC)), 100);
    }

    @Test
    void testRejectsCountWithAColumnAndOtherFunctionsWithoutOne() {
        assertMessageContains("rows", () -> new Measure("rows", Function.COUNT, "amount"));

        for (Function function : Function.values()) {
            if (function != Function.COUNT) {
                assertMessageContains("total", () -> new Measure("total", function, null));
                assertMessageContains("total", () -> new Measure("total", function, " "));
            }
        }
    }

    private static void assertMessageContains(String expectedMessagePart, Runnable runnable) {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class, runnable::run);

        String message = illegalArgumentException.getMessage();

        assertTrue(message.contains(expectedMessagePart), message);
    }

    private static void assertRejected(
        String expectedMessagePart, List<GroupColumn> groupColumns, List<Measure> measures,
        List<DataTableRowSort> sorts, int limit) {

        assertMessageContains(
            expectedMessagePart,
            () -> new DataTableRowSummary(groupColumns, measures, sorts, limit, ZoneOffset.UTC));
    }

    private static List<Measure> createMeasures(int count) {
        return IntStream.rangeClosed(1, count)
            .mapToObj(index -> new Measure("measure " + index, Function.COUNT, null))
            .toList();
    }
}
