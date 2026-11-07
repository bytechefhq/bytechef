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
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class DropDataTableToolCallbackIntTest extends AbstractDataTableToolIntTest {

    private static final List<ColumnSpec> COLUMN_SPECS = List.of(new ColumnSpec("name", ColumnType.STRING));

    @Test
    void testDropsDataTableOwnedByTheWorkspace() throws Exception {
        long dataTableId = createTable("contacts", COLUMN_SPECS);

        DropDataTableToolCallback toolCallback = new DropDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(dropInput(dataTableId), toolContext()));

        assertThat(resultNode.get("deleted")
            .asBoolean()).isTrue();
        assertThat(resultNode.get("id")
            .asLong()).isEqualTo(dataTableId);
        assertThat(listTableNames()).isEmpty();
    }

    @Test
    void testRefusesDataTableOwnedByAnotherWorkspace() throws Exception {
        long dataTableId = workspaceDataTableFacade.createTable(
            "contacts", null, COLUMN_SPECS, OTHER_WORKSPACE_ID, ENVIRONMENT_ID);

        DropDataTableToolCallback toolCallback = new DropDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(dropInput(dataTableId), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Data table not found: " + dataTableId);
        assertThat(workspaceDataTableFacade.listTables(OTHER_WORKSPACE_ID, ENVIRONMENT_ID))
            .extracting(DataTableInfo::id)
            .containsExactly(dataTableId);
    }

    @Test
    void testSurfacesWhyTheFacadeRefusedToDropTheTable() throws Exception {
        long contactsDataTableId = createTable("contacts", COLUMN_SPECS);

        createTable(
            "orders",
            List.of(
                new ColumnSpec(
                    "contact", ColumnType.LINK, new LinkSpec(contactsDataTableId, LinkDeleteRule.BLOCK, "name"))));

        DropDataTableToolCallback toolCallback = new DropDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(dropInput(contactsDataTableId), toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Data table is still linked from orders.contact; remove those link columns first");
        assertThat(listTableNames()).containsExactlyInAnyOrder("contacts", "orders");
    }

    private static String dropInput(long dataTableId) {
        return """
            {"id": %d}""".formatted(dataTableId);
    }
}
