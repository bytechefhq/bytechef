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
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class AddDataTableRowToolCallbackIntTest extends AbstractDataTableToolIntTest {

    @Test
    void testReturnsWhyTheRowWasRejected() throws Exception {
        long dataTableId = createTable("contacts", List.of(new ColumnSpec("age", ColumnType.INTEGER)));

        AddDataTableRowToolCallback toolCallback = new AddDataTableRowToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "values": {"age": "x"}}""".formatted(dataTableId),
                toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Value 'x' is not a valid integer for column 'age'");
        assertThat(listRows(dataTableId)).isEmpty();
    }

    @Test
    void testSaysThatFilesCannotBeSet() throws Exception {
        long dataTableId = createTable("products", List.of(new ColumnSpec("photo", ColumnType.FILE)));

        AddDataTableRowToolCallback toolCallback = new AddDataTableRowToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "values": {"photo": 5}}""".formatted(dataTableId),
                toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo(
            "Column 'photo' accepts only an uploaded file, the file it already has, or nothing");
        assertThat(listRows(dataTableId)).isEmpty();

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.description()).contains("FILE column cannot be set");
    }
}
