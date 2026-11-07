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
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class ListDataTablesToolCallbackIntTest extends AbstractDataTableToolIntTest {

    @Test
    void testCallReturnsDataTableListFromWorkspace() throws Exception {
        long dataTableId = createTable(
            "contacts",
            List.of(new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("age", ColumnType.INTEGER)));

        workspaceDataTableFacade.createTable(
            "orders", null, List.of(new ColumnSpec("total", ColumnType.NUMBER)), OTHER_WORKSPACE_ID,
            ENVIRONMENT_ID);

        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        JsonNode arrayNode = jsonMapper.readTree(toolCallback.call("{}", toolContext()));

        assertThat(arrayNode.isArray()).isTrue();
        assertThat(arrayNode).hasSize(1);

        JsonNode dataTableNode = arrayNode.get(0);

        assertThat(dataTableNode.get("id")
            .asLong()).isEqualTo(dataTableId);
        assertThat(dataTableNode.get("name")
            .asString()).isEqualTo("contacts");

        JsonNode columnsNode = dataTableNode.get("columns");

        assertThat(columnsNode.isArray()).isTrue();
        assertThat(columnsNode).hasSize(2);

        JsonNode firstColumnNode = columnsNode.get(0);

        assertThat(firstColumnNode.get("name")
            .asString()).isEqualTo("name");
        assertThat(firstColumnNode.get("type")
            .asString()).isEqualTo("STRING");
    }

    @Test
    void testCallReturnsEmptyArrayWhenNoDataTables() throws Exception {
        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        JsonNode arrayNode = jsonMapper.readTree(toolCallback.call("{}", toolContext()));

        assertThat(arrayNode.isArray()).isTrue();
        assertThat(arrayNode).isEmpty();
    }

    @Test
    void testCallListsTheTablesOfTheRequestedEnvironment() throws Exception {
        createTable("orders", List.of(new ColumnSpec("vendor", ColumnType.STRING)));

        long stagingDataTableId = workspaceDataTableFacade.createTable(
            "staging_orders", null, List.of(new ColumnSpec("total", ColumnType.NUMBER)), WORKSPACE_ID,
            OTHER_ENVIRONMENT_ID);

        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        JsonNode arrayNode = jsonMapper.readTree(
            toolCallback.call("{}", toolContext(WORKSPACE_ID, OTHER_ENVIRONMENT_ID)));

        assertThat(arrayNode).hasSize(1);

        JsonNode dataTableNode = arrayNode.get(0);

        assertThat(dataTableNode.get("id")
            .asLong()).isEqualTo(stagingDataTableId);
        assertThat(dataTableNode.get("name")
            .asString()).isEqualTo("staging_orders");
        assertThat(dataTableNode.at("/columns/0/type")
            .asString()).isEqualTo("NUMBER");
    }
}
