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

import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort.Direction;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
final class DataTableRowSearchCases {

    private static final long ENVIRONMENT_ID = 0;

    private final DataTableRowService dataTableRowService;
    private final long tableId;

    DataTableRowSearchCases(DataTableRowService dataTableRowService, long tableId) {
        this.dataTableRowService = dataTableRowService;
        this.tableId = tableId;
    }

    void verify() {
        for (String title : List.of(
            "o'neil", "\"quoted\"", "back\\slash", "100% cotton", "snake_case", "snakeXcase", "İstanbul", "Straße",
            "Ärzte", "smith")) {

            dataTableRowService.insertRow(tableId, Map.of("title", title), ENVIRONMENT_ID);
        }

        assertFound("'", "o'neil");
        assertFound("O'N", "o'neil");
        assertFound("' OR '1'='1");
        assertFound("'; DROP TABLE items; --");
        assertFound("\"", "\"quoted\"");
        assertFound("\\", "back\\slash");
        assertFound("\\s", "back\\slash");
        assertFound("\\\\");
        assertFound("%", "100% cotton");
        assertFound("\\%");
        assertFound("_", "snake_case");
        assertFound("e_c", "snake_case");
        assertFound("İst", "İstanbul");
        assertFound("İSTANBUL", "İstanbul");
        assertFound("ß", "Straße");
        assertFound("STRAß", "Straße");
        assertFound("STRASSE");
        assertFound("ärz", "Ärzte");
        assertFound("MIT", "smith");
        assertFound("%".repeat(200));
        assertFound("_\\".repeat(100));
    }

    private void assertFound(String search, String... expectedTitles) {
        List<DataTableRow> dataTableRows = dataTableRowService.findRows(
            tableId,
            DataTableRowConditions.of(
                List.of(new DataTableRowFilter("title", Operation.CONTAINS_IGNORE_CASE, search))),
            List.of(new DataTableRowSort("title", Direction.ASC)), 50, 0, ENVIRONMENT_ID);

        List<Object> titles = dataTableRows.stream()
            .map(DataTableRow::values)
            .map(values -> values.get("title"))
            .toList();

        assertEquals(List.of(expectedTitles), titles, search);
    }
}
