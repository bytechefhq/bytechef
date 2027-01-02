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

import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class AddDataTableColumnToolCallbackIntTest extends AbstractDataTableToolIntTest {

    @Test
    void testAddsAndReturnsTheColumnNameAsItIsStored() throws Exception {
        long dataTableId = createTable("contacts", List.of(new ColumnSpec("age", ColumnType.INTEGER)));

        AddDataTableColumnToolCallback toolCallback = new AddDataTableColumnToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "columnName": "firstName", "columnType": "STRING"}"""
                    .formatted(dataTableId),
                toolContext()));

        JsonNode columnNameNode = resultNode.get("columnName");

        assertThat(columnNameNode.asString()).isEqualTo("firstname");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactly(
            new ColumnSpec("age", ColumnType.INTEGER), new ColumnSpec("firstname", ColumnType.STRING));
    }

    @Test
    void testAddsAFileColumn() {
        long dataTableId = createTable("products", List.of(new ColumnSpec("title", ColumnType.STRING)));

        AddDataTableColumnToolCallback toolCallback = new AddDataTableColumnToolCallback(workspaceDataTableFacade);

        toolCallback.call(
            """
                {"dataTableId": "%d", "columnName": "photo", "columnType": "FILE"}"""
                .formatted(dataTableId),
            toolContext());

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));
    }

    @Test
    void testExplainsFileColumnsAndNamesTheSameTypesEverywhere() {
        AddDataTableColumnToolCallback toolCallback = new AddDataTableColumnToolCallback(workspaceDataTableFacade);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        String columnTypes = "STRING, NUMBER, INTEGER, DATE, DATE_TIME, BOOLEAN, FILE";

        assertThat(toolDefinition.description()).contains(
            columnTypes, "A FILE column holds one uploaded file per row",
            "A LINK column cannot be added here; the user adds it on the data table page.");
        assertThat(toolDefinition.inputSchema()).contains(columnTypes)
            .doesNotContain("LINK");
    }
}
