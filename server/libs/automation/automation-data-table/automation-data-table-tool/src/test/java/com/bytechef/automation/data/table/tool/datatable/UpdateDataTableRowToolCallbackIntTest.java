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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class UpdateDataTableRowToolCallbackIntTest extends AbstractDataTableToolIntTest {

    @Test
    void testReturnsWhyTheRowWasRejected() throws Exception {
        long dataTableId = createTable("contacts", List.of(new ColumnSpec("age", ColumnType.INTEGER)));

        DataTableRow dataTableRow = workspaceDataTableFacade.insertRow(dataTableId, Map.of("age", 30), ENVIRONMENT_ID);

        UpdateDataTableRowToolCallback toolCallback = new UpdateDataTableRowToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "rowId": "%d", "values": {"age": "x"}}"""
                    .formatted(dataTableId, dataTableRow.id()),
                toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Value 'x' is not a valid integer for column 'age'");
        assertThat(listRows(dataTableId))
            .extracting(DataTableRow::values)
            .containsExactly(Map.of("age", 30));
    }

    @Test
    void testRemovesAFileWithNull() throws Exception {
        long dataTableId = createTable("products", List.of(new ColumnSpec("photo", ColumnType.FILE)));

        DataTableRow dataTableRow = insertRowWithFile(dataTableId, "photo");

        assertThat(dataTableRow.values()).extractingByKey("photo")
            .isNotNull();

        UpdateDataTableRowToolCallback toolCallback = new UpdateDataTableRowToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "rowId": "%d", "values": {"photo": null}}"""
                    .formatted(dataTableId, dataTableRow.id()),
                toolContext()));

        JsonNode updatedNode = resultNode.get("updated");

        assertThat(resultNode.has("error")).isFalse();
        assertThat(updatedNode.asBoolean()).isTrue();

        assertThat(listRows(dataTableId))
            .hasSize(1)
            .allSatisfy(row -> assertThat(row.values()).extractingByKey("photo")
                .isNull());

        verify(dataTableFileStorage, timeout(5_000).atLeastOnce()).deleteFile(anyString());

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.description()).contains("FILE column", "null removes the file");
    }
}
