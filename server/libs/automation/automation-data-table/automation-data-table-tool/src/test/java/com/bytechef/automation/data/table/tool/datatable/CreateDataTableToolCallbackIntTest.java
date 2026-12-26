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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class CreateDataTableToolCallbackIntTest extends AbstractDataTableToolIntTest {

    @Test
    void testCreatesEmptyTableWithExplicitSchemaAndReturnsCreatedId() throws Exception {
        CreateDataTableToolCallback toolCallback = new CreateDataTableToolCallback(workspaceDataTableFacade);

        String input = """
            {
                "baseName": "invoices",
                "description": "Captured invoice emails",
                "columns": [
                    {"name": "vendor", "type": "STRING"},
                    {"name": "amount", "type": "NUMBER"},
                    {"name": "invoice_date", "type": "DATE"},
                    {"name": "paid", "type": "BOOLEAN"}
                ]
            }""";

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(input, toolContext()));

        assertThat(resultNode.get("created")
            .asBoolean()).isTrue();
        assertThat(resultNode.get("baseName")
            .asString()).isEqualTo("invoices");

        long dataTableId = resultNode.get("dataTableId")
            .asLong();

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.name()).isEqualTo("invoices");
        assertThat(dataTableInfo.description()).isEqualTo("Captured invoice emails");
        assertThat(dataTableInfo.columns()).containsExactly(
            new ColumnSpec("vendor", ColumnType.STRING),
            new ColumnSpec("amount", ColumnType.NUMBER),
            new ColumnSpec("invoice_date", ColumnType.DATE),
            new ColumnSpec("paid", ColumnType.BOOLEAN));
        assertThat(listTableNames()).containsExactly("invoices");
        assertThat(listRows(dataTableId)).isEmpty();
    }

    @Test
    void testReturnsTheColumnNamesAsTheyAreStored() throws Exception {
        CreateDataTableToolCallback toolCallback = new CreateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"baseName": "contacts", "columns": [{"name": "firstName", "type": "STRING"}]}""",
                toolContext()));

        JsonNode nameNode = resultNode.at("/columns/0/name");

        assertThat(nameNode.asString()).isEqualTo("firstname");

        long dataTableId = resultNode.get("dataTableId")
            .asLong();

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactly(new ColumnSpec("firstname", ColumnType.STRING));
    }

    @Test
    void testMixedCaseBaseNameKeepsCreatedIdAndRecordsArtifact() throws Exception {
        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        CreateDataTableToolCallback toolCallback =
            new CreateDataTableToolCallback(workspaceDataTableFacade, artifactRecorder);

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(WORKSPACE_ID)
            .environmentId(ENVIRONMENT_ID)
            .userId(5L)
            .conversationId("thread-1")
            .build();

        String input = """
            {
                "baseName": "Orders",
                "columns": [{"name": "vendor", "type": "STRING"}]
            }""";

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(input, new ToolContext(invocationContext.toToolContext())));

        long dataTableId = resultNode.get("dataTableId")
            .asLong();

        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, ENVIRONMENT_ID))
            .extracting(DataTableInfo::id, DataTableInfo::name)
            .containsExactly(tuple(dataTableId, "orders"));

        verify(artifactRecorder).record(
            "thread-1", 5L, DataTableArtifacts.ARTIFACT_TYPE, ToolArtifactAction.CREATED, String.valueOf(dataTableId),
            "Orders", Map.of("environmentId", ENVIRONMENT_ID));
    }

    @Test
    void testCreatesATableWithAFileColumn() throws Exception {
        CreateDataTableToolCallback toolCallback = new CreateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"baseName": "products", "columns": [{"name": "photo", "type": "FILE"}]}""",
                toolContext()));

        JsonNode dataTableIdNode = resultNode.get("dataTableId");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableIdNode.asLong(), ENVIRONMENT_ID);

        assertThat(dataTableInfo.columns()).containsExactly(new ColumnSpec("photo", ColumnType.FILE));
    }
}
