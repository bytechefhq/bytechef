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
import static org.assertj.core.api.Assertions.tuple;

import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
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
class CloneDataTableToolCallbackIntTest extends AbstractDataTableToolIntTest {

    private static final List<ColumnSpec> COLUMN_SPECS = List.of(new ColumnSpec("vendor", ColumnType.STRING));

    @Test
    void testCloningAssignsTheCopyToTheWorkspace() throws Exception {
        long sourceDataTableId = createTable("orders", COLUMN_SPECS);

        workspaceDataTableFacade.insertRow(sourceDataTableId, Map.of("vendor", "Acme"), ENVIRONMENT_ID);

        CloneDataTableToolCallback toolCallback = new CloneDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(cloneInput(sourceDataTableId), toolContext()));

        long copyDataTableId = resultNode.get("dataTableId")
            .asLong();

        assertThat(copyDataTableId).isNotEqualTo(sourceDataTableId);
        assertThat(resultNode.get("baseName")
            .asString()).isEqualTo("orders_test");
        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, ENVIRONMENT_ID))
            .extracting(DataTableInfo::id, DataTableInfo::name)
            .containsExactlyInAnyOrder(tuple(sourceDataTableId, "orders"), tuple(copyDataTableId, "orders_test"));
        assertThat(listRows(copyDataTableId))
            .extracting(DataTableRow::values)
            .containsExactly(Map.of("vendor", "Acme"));
        assertThat(resultNode.has("emptyFileColumns")).isFalse();
    }

    @Test
    void testCloningNamesTheFileColumnsThatAreEmptyInTheCopy() throws Exception {
        long sourceDataTableId = createTable(
            "orders",
            List.of(
                new ColumnSpec("vendor", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE),
                new ColumnSpec("receipt", ColumnType.FILE)));

        workspaceDataTableFacade.insertRow(sourceDataTableId, Map.of("vendor", "Acme"), ENVIRONMENT_ID);

        CloneDataTableToolCallback toolCallback = new CloneDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(cloneInput(sourceDataTableId), toolContext()));

        assertThat(resultNode.get("emptyFileColumns")).isEqualTo(jsonMapper.readTree("[\"photo\", \"receipt\"]"));

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.description()).contains("FILE", "empty in the copy", "emptyFileColumns");
    }

    @Test
    void testACollidingNameIsSurfacedVerbatim() throws Exception {
        long sourceDataTableId = createTable("orders", COLUMN_SPECS);

        createTable("orders_test", COLUMN_SPECS);

        CloneDataTableToolCallback toolCallback = new CloneDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(cloneInput(sourceDataTableId), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Data table 'orders_test' already exists in this workspace");
        assertThat(listTableNames()).containsExactlyInAnyOrder("orders", "orders_test");
    }

    @Test
    void testATableOutsideTheWorkspaceIsRefused() throws Exception {
        long sourceDataTableId = workspaceDataTableFacade.createTable(
            "orders", null, COLUMN_SPECS, OTHER_WORKSPACE_ID, ENVIRONMENT_ID);

        CloneDataTableToolCallback toolCallback = new CloneDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(cloneInput(sourceDataTableId), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).contains("not found in the current workspace");
        assertThat(listTableNames()).isEmpty();
        assertThat(workspaceDataTableFacade.listTables(OTHER_WORKSPACE_ID, ENVIRONMENT_ID))
            .extracting(DataTableInfo::name)
            .containsExactly("orders");
    }

    private static String cloneInput(long dataTableId) {
        return """
            {"dataTableId": "%d", "newBaseName": "orders_test"}""".formatted(dataTableId);
    }
}
