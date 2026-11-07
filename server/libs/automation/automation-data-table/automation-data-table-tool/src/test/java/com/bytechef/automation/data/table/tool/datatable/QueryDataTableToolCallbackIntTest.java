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

import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class QueryDataTableToolCallbackIntTest extends AbstractDataTableToolIntTest {

    @Test
    void testReturnsRowIdWithValuesWithoutWhere() throws Exception {
        long dataTableId = createTable("contacts", List.of(new ColumnSpec("name", ColumnType.STRING)));

        DataTableRow aliceRow = workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("name", "Alice"), ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("name", "Bob"), ENVIRONMENT_ID);

        QueryDataTableToolCallback toolCallback = new QueryDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(queryInput(dataTableId), toolContext()));

        assertThat(resultNode.size()).isEqualTo(2);

        JsonNode firstRowNode = resultNode.get(0);

        assertThat(firstRowNode.get("rowId")
            .asLong()).isEqualTo(aliceRow.id());
        assertThat(firstRowNode.at("/values/name")
            .asString()).isEqualTo("Alice");
    }

    @Test
    void testReturnsRowIdWithValuesForWhereFilter() throws Exception {
        long dataTableId = createTable(
            "contacts",
            List.of(new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("status", ColumnType.STRING)));

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("name", "Alice", "status", "new"), ENVIRONMENT_ID);

        DataTableRow bobRow = workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("name", "Bob", "status", "qualified"), ENVIRONMENT_ID);

        QueryDataTableToolCallback toolCallback = new QueryDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(queryInput(dataTableId, "status = 'qualified'"), toolContext()));

        assertThat(resultNode.size()).isEqualTo(1);

        JsonNode rowNode = resultNode.get(0);

        assertThat(rowNode.get("rowId")
            .asLong()).isEqualTo(bobRow.id());
        assertThat(rowNode.at("/values/status")
            .asString()).isEqualTo("qualified");
    }

    @Test
    void testTellsTheModelWhichColumnsExistWhenTheFilterNamesAnUnknownOne() throws Exception {
        long dataTableId = createTable("contacts", List.of(new ColumnSpec("name", ColumnType.STRING)));

        QueryDataTableToolCallback toolCallback = new QueryDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(queryInput(dataTableId, "status = 'qualified'"), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Unknown column: status; available columns: id, external_id, name");
    }

    private static String queryInput(long dataTableId) {
        return """
            {"dataTableId": "%d"}""".formatted(dataTableId);
    }

    private static String queryInput(long dataTableId, String where) {
        return """
            {"dataTableId": "%d", "where": "%s"}""".formatted(dataTableId, where);
    }
}
