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

package com.bytechef.automation.data.table.tool.datatable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.automation.data.table.tool.datatable.DataTableQuerySupport.DataTableNotFoundException;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DataTableQuerySupportIntTest extends AbstractDataTableToolIntTest {

    private static final List<ColumnSpec> COLUMN_SPECS = List.of(
        new ColumnSpec("amount", ColumnType.NUMBER), new ColumnSpec("name", ColumnType.STRING),
        new ColumnSpec("status", ColumnType.STRING));

    @Test
    void testResolveBaseNameReturnsBaseNameOwnedByWorkspace() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        assertThat(
            DataTableQuerySupport.resolveBaseName(workspaceDataTableFacade, dataTableId, WORKSPACE_ID, ENVIRONMENT_ID))
                .isEqualTo("contacts");
    }

    @Test
    void testResolveBaseNameThrowsWhenTableBelongsToAnotherWorkspace() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "orders", null, COLUMN_SPECS, OTHER_WORKSPACE_ID, ENVIRONMENT_ID);

        assertThatExceptionOfType(DataTableNotFoundException.class)
            .isThrownBy(
                () -> DataTableQuerySupport.resolveBaseName(
                    workspaceDataTableFacade, dataTableId, WORKSPACE_ID, ENVIRONMENT_ID));
    }

    @Test
    void testResolveBaseNameThrowsWhenAbsent() {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        workspaceDataTableFacade.dropTable(dataTableId, ENVIRONMENT_ID);

        assertThatExceptionOfType(DataTableNotFoundException.class)
            .isThrownBy(
                () -> DataTableQuerySupport.resolveBaseName(
                    workspaceDataTableFacade, dataTableId, WORKSPACE_ID, ENVIRONMENT_ID));
    }

    @Test
    void testQueryRowsReturnsAllRowsWithoutWhere() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        DataTableRow aliceRow = workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("name", "Alice"), ENVIRONMENT_ID);
        DataTableRow bobRow = workspaceDataTableFacade.insertRow(dataTableId, Map.of("name", "Bob"), ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = DataTableQuerySupport.queryRows(
            workspaceDataTableFacade, dataTableId, null, 50, ENVIRONMENT_ID);

        assertThat(dataTableRows).extracting(DataTableRow::id)
            .containsExactly(aliceRow.id(), bobRow.id());
    }

    @Test
    void testQueryRowsFiltersWithATypedCondition() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        DataTableRow matchingRow = workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("amount", new BigDecimal("12.5")), ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("amount", new BigDecimal("7")), ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = DataTableQuerySupport.queryRows(
            workspaceDataTableFacade, dataTableId, "Amount = '12.5'", 50, ENVIRONMENT_ID);

        assertThat(dataTableRows).extracting(DataTableRow::id)
            .containsExactly(matchingRow.id());
    }

    @Test
    void testQueryRowsLooksForEmptyCellsWhenTheValueIsEmpty() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        Map<String, Object> values = new HashMap<>();

        values.put("name", "Alice");
        values.put("status", null);

        DataTableRow emptyStatusRow = workspaceDataTableFacade.insertRow(dataTableId, values, ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("name", "Bob", "status", "paid"), ENVIRONMENT_ID);

        List<DataTableRow> dataTableRows = DataTableQuerySupport.queryRows(
            workspaceDataTableFacade, dataTableId, "status = ''", 50, ENVIRONMENT_ID);

        assertThat(dataTableRows).extracting(DataTableRow::id)
            .containsExactly(emptyStatusRow.id());
    }
}
