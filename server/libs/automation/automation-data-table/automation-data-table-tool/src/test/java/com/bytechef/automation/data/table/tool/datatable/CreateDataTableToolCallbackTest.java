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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CreateDataTableToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();
    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);

    private static ToolContext toolContextWithWorkspace() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(1L)
            .environmentId(0L)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }

    @Test
    void testUnsupportedColumnTypeReturnsToolErrorWithoutCreatingTable() throws Exception {
        CreateDataTableToolCallback toolCallback = new CreateDataTableToolCallback(workspaceDataTableFacade);

        String input = """
            {
                "baseName": "invoices",
                "columns": [{"name": "amount", "type": "DECIMAL"}]
            }""";

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(input, toolContextWithWorkspace()));

        assertThat(resultNode.get("error")
            .asString()).contains("Unsupported column type 'DECIMAL'");

        verifyNoInteractions(workspaceDataTableFacade);
    }

    @Test
    void testMissingWorkspaceContextReturnsToolError() throws Exception {
        CreateDataTableToolCallback toolCallback = new CreateDataTableToolCallback(workspaceDataTableFacade);

        String input = """
            {
                "baseName": "invoices",
                "columns": [{"name": "vendor", "type": "STRING"}]
            }""";

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call(input));

        assertThat(resultNode.get("error")
            .asString()).contains("Workspace context unavailable");

        verifyNoInteractions(workspaceDataTableFacade);
    }

    @Test
    void testMissingColumnsReturnsValidationError() throws Exception {
        CreateDataTableToolCallback toolCallback = new CreateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call("{\"baseName\": \"invoices\"}", toolContextWithWorkspace()));

        assertThat(resultNode.get("error")
            .asString()).contains("columns is required");

        verifyNoInteractions(workspaceDataTableFacade);
    }

    @Test
    void testNamesTheTypesOfANewTableAndExplainsFileColumns() throws Exception {
        CreateDataTableToolCallback toolCallback = new CreateDataTableToolCallback(workspaceDataTableFacade);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        String columnTypes = "STRING, NUMBER, INTEGER, DATE, DATE_TIME, BOOLEAN, FILE";

        assertThat(toolDefinition.description()).contains(columnTypes, "A FILE column holds one uploaded file per row");

        JsonNode inputSchemaNode = jsonMapper.readTree(toolDefinition.inputSchema());

        assertThat(inputSchemaNode.at("/properties/columns/items/properties/type/enum")).isEqualTo(
            jsonMapper.readTree(
                "[\"STRING\", \"NUMBER\", \"INTEGER\", \"DATE\", \"DATE_TIME\", \"BOOLEAN\", \"FILE\"]"));

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"baseName": "products", "columns": [{"name": "photo", "type": "PICTURE"}]}""",
                toolContextWithWorkspace()));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).endsWith("supported types: " + columnTypes);
    }
}
