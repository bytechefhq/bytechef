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
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class DeleteDataTableColumnToolCallbackIntTest extends AbstractDataTableToolIntTest {

    private static final List<ColumnSpec> COLUMN_SPECS = List.of(
        new ColumnSpec("email", ColumnType.STRING), new ColumnSpec("age", ColumnType.INTEGER));

    @Test
    void testDeletesTheColumnAndItsValues() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("email", "ada@example.com", "age", 36), ENVIRONMENT_ID);

        DeleteDataTableColumnToolCallback toolCallback = new DeleteDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(deleteInput(dataTableId, "Age"), toolContext()));

        assertThat(resultNode.get("deleted")
            .asBoolean()).isTrue();
        assertThat(resultNode.get("columnName")
            .asString()).isEqualTo("age");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactly(new ColumnSpec("email", ColumnType.STRING));
        assertThat(listRows(dataTableId))
            .singleElement()
            .satisfies(dataTableRow -> assertThat(dataTableRow.values())
                .containsEntry("email", "ada@example.com")
                .doesNotContainKey("age"));
    }

    @Test
    void testRefusesDataTableOwnedByAnotherWorkspace() throws Exception {
        long dataTableId = workspaceDataTableFacade.createTable(
            "contacts", null, COLUMN_SPECS, OTHER_WORKSPACE_ID, ENVIRONMENT_ID);

        DeleteDataTableColumnToolCallback toolCallback = new DeleteDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(deleteInput(dataTableId, "age"), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Data table " + dataTableId + " not found in the current workspace.");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactlyElementsOf(COLUMN_SPECS);
    }

    @Test
    void testSurfacesAMissingColumn() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        DeleteDataTableColumnToolCallback toolCallback = new DeleteDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(deleteInput(dataTableId, "phone"), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Column 'phone' not found on table 'contacts'");
    }

    @Test
    void testRequiresTheColumnName() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        DeleteDataTableColumnToolCallback toolCallback = new DeleteDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d"}""".formatted(dataTableId),
                toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("columnName is required");
    }

    @Test
    void testRequiresTheWorkspaceContext() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        DeleteDataTableColumnToolCallback toolCallback = new DeleteDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(deleteInput(dataTableId, "age"), null));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Workspace context unavailable - open this chat from a workspace.");
    }

    @Test
    void testRequiresTheEnvironmentContext() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        DeleteDataTableColumnToolCallback toolCallback = new DeleteDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(deleteInput(dataTableId, "age"), workspaceOnlyToolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Environment context unavailable - open this chat with an environment selected.");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactlyElementsOf(COLUMN_SPECS);
    }

    private static String deleteInput(long dataTableId, String columnName) {
        return """
            {"dataTableId": "%d", "columnName": "%s"}""".formatted(dataTableId, columnName);
    }
}
