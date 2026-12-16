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
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class UpdateDataTableToolCallbackIntTest extends AbstractDataTableToolIntTest {

    private static final List<ColumnSpec> COLUMN_SPECS = List.of(new ColumnSpec("email", ColumnType.STRING));

    @Test
    void testRenamesTheTableAndKeepsItsDescription() throws Exception {
        long dataTableId = workspaceDataTableFacade.createTable(
            "contacts", "Customer contacts", COLUMN_SPECS, WORKSPACE_ID, ENVIRONMENT_ID);

        UpdateDataTableToolCallback toolCallback = new UpdateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "name": "Customers"}""".formatted(dataTableId),
                toolContext()));

        assertThat(resultNode.get("name")
            .asString()).isEqualTo("customers");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.name()).isEqualTo("customers");
        assertThat(dataTableInfo.description()).isEqualTo("Customer contacts");
    }

    @Test
    void testUpdatesTheDescriptionAndKeepsTheName() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        UpdateDataTableToolCallback toolCallback = new UpdateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "description": "Newsletter subscribers"}""".formatted(dataTableId),
                toolContext()));

        assertThat(resultNode.get("description")
            .asString()).isEqualTo("Newsletter subscribers");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.name()).isEqualTo("contacts");
        assertThat(dataTableInfo.description()).isEqualTo("Newsletter subscribers");
    }

    @Test
    void testRefusesDataTableOwnedByAnotherWorkspace() throws Exception {
        long dataTableId = workspaceDataTableFacade.createTable(
            "contacts", null, COLUMN_SPECS, OTHER_WORKSPACE_ID, ENVIRONMENT_ID);

        UpdateDataTableToolCallback toolCallback = new UpdateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "name": "customers"}""".formatted(dataTableId),
                toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Data table " + dataTableId + " not found in the current workspace.");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.name()).isEqualTo("contacts");
    }

    @Test
    void testRequiresANameOrADescription() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        UpdateDataTableToolCallback toolCallback = new UpdateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d"}""".formatted(dataTableId),
                toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Supply at least one of name or description");
    }

    @Test
    void testRequiresTheWorkspaceContext() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        UpdateDataTableToolCallback toolCallback = new UpdateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "name": "customers"}""".formatted(dataTableId),
                null));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Workspace context unavailable - open this chat from a workspace.");
    }

    @Test
    void testRequiresTheEnvironmentContext() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        UpdateDataTableToolCallback toolCallback = new UpdateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "name": "customers"}""".formatted(dataTableId),
                workspaceOnlyToolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Environment context unavailable - open this chat with an environment selected.");
        assertThat(listTableNames()).containsExactly("contacts");
    }
}
