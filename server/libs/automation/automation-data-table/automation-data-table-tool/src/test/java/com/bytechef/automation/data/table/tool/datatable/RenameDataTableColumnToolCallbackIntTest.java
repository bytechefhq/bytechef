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
class RenameDataTableColumnToolCallbackIntTest extends AbstractDataTableToolIntTest {

    private static final List<ColumnSpec> COLUMN_SPECS = List.of(
        new ColumnSpec("email", ColumnType.STRING), new ColumnSpec("age", ColumnType.INTEGER));

    @Test
    void testRenamesTheColumnAndKeepsItsValues() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("email", "ada@example.com", "age", 36), ENVIRONMENT_ID);

        RenameDataTableColumnToolCallback toolCallback = new RenameDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(renameInput(dataTableId, "Email", "mailAddress"), toolContext()));

        JsonNode newColumnNameNode = resultNode.get("newColumnName");

        assertThat(newColumnNameNode.asString()).isEqualTo("mailaddress");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactly(
            new ColumnSpec("mailaddress", ColumnType.STRING), new ColumnSpec("age", ColumnType.INTEGER));
        assertThat(listRows(dataTableId))
            .singleElement()
            .satisfies(dataTableRow -> assertThat(dataTableRow.values())
                .containsEntry("mailaddress", "ada@example.com"));
    }

    @Test
    void testRefusesDataTableOwnedByAnotherWorkspace() throws Exception {
        long dataTableId = workspaceDataTableFacade.createTable(
            "contacts", null, COLUMN_SPECS, OTHER_WORKSPACE_ID, ENVIRONMENT_ID);

        RenameDataTableColumnToolCallback toolCallback = new RenameDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(renameInput(dataTableId, "email", "mail"), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Data table " + dataTableId + " not found in the current workspace.");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactlyElementsOf(COLUMN_SPECS);
    }

    @Test
    void testSurfacesAMissingColumn() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        RenameDataTableColumnToolCallback toolCallback = new RenameDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(renameInput(dataTableId, "phone", "mobile"), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Column 'phone' not found on table 'contacts'");
    }

    @Test
    void testRequiresTheNewColumnName() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        RenameDataTableColumnToolCallback toolCallback = new RenameDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "columnName": "email"}""".formatted(dataTableId),
                toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("newColumnName is required");
    }

    @Test
    void testRequiresTheWorkspaceContext() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        RenameDataTableColumnToolCallback toolCallback = new RenameDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(renameInput(dataTableId, "email", "mail"), null));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Workspace context unavailable - open this chat from a workspace.");
    }

    @Test
    void testRequiresTheEnvironmentContext() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        RenameDataTableColumnToolCallback toolCallback = new RenameDataTableColumnToolCallback(
            workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(renameInput(dataTableId, "email", "mail"), workspaceOnlyToolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Environment context unavailable - open this chat with an environment selected.");
    }

    private static String renameInput(long dataTableId, String columnName, String newColumnName) {
        return """
            {"dataTableId": "%d", "columnName": "%s", "newColumnName": "%s"}"""
            .formatted(dataTableId, columnName, newColumnName);
    }
}
