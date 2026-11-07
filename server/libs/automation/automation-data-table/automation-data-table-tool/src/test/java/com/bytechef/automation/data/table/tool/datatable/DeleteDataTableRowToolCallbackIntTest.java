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
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class DeleteDataTableRowToolCallbackIntTest extends AbstractDataTableToolIntTest {

    @Test
    void testReturnsWhyTheRowCannotBeDeleted() throws Exception {
        long contactsDataTableId = createTable("contacts", List.of(new ColumnSpec("name", ColumnType.STRING)));
        long ordersDataTableId = createTable(
            "orders",
            List.of(
                new ColumnSpec(
                    "contact", ColumnType.LINK, new LinkSpec(contactsDataTableId, LinkDeleteRule.BLOCK, "name"))));

        DataTableRow contactRow = workspaceDataTableFacade.insertRow(
            contactsDataTableId, Map.of("name", "Alice"), ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(ordersDataTableId, Map.of("contact", contactRow.id()), ENVIRONMENT_ID);

        DeleteDataTableRowToolCallback toolCallback = new DeleteDataTableRowToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "%d", "rowId": "%d"}""".formatted(contactsDataTableId, contactRow.id()),
                toolContext()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Row " + contactRow.id() + " is linked from 1 row in orders.contact; no row was deleted");
        assertThat(listRows(contactsDataTableId))
            .extracting(DataTableRow::id)
            .containsExactly(contactRow.id());
    }
}
