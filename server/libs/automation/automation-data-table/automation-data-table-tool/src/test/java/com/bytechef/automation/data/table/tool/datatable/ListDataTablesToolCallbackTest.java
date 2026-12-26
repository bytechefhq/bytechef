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
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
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
class ListDataTablesToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();
    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);

    @Test
    void testToolDefinitionExposesListDataTablesName() {
        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("listDataTables");
        assertThat(toolDefinition.description()).isNotBlank();
    }

    @Test
    void testCallReturnsErrorWhenWorkspaceIdMissing() throws Exception {
        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call("{}"));

        assertThat(resultNode.has("error")).isTrue();

        verifyNoInteractions(workspaceDataTableFacade);
    }

    @Test
    void testCallNamesTheTableOfALinkColumn() throws Exception {
        when(workspaceDataTableFacade.listTables(1L, 0L)).thenReturn(
            List.of(
                newDataTableInfo(5L, "customers", new ColumnSpec("name", ColumnType.STRING)),
                newDataTableInfo(
                    6L, "orders", new ColumnSpec("item", ColumnType.STRING), newLinkColumnSpec("customer", 5L),
                    newLinkColumnSpec("supplier", 7L))));

        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call("{}", newToolContext()));

        JsonNode columnNodes = resultNode.get(1)
            .get("columns");

        assertThat(columnNodes.get(0)).isEqualTo(jsonMapper.readTree("{\"name\":\"item\",\"type\":\"STRING\"}"));
        assertThat(columnNodes.get(1)).isEqualTo(
            jsonMapper.readTree(
                "{\"name\":\"customer\",\"type\":\"LINK\",\"linksTo\":{\"id\":5,\"name\":\"customers\"}}"));
        assertThat(columnNodes.get(2)).isEqualTo(
            jsonMapper.readTree("{\"name\":\"supplier\",\"type\":\"LINK\"}"));
        assertThat(toolCallback.getToolDefinition()
            .description()).contains("linksTo");
    }

    @Test
    void testExplainsTheValueOfAFileColumn() throws Exception {
        when(workspaceDataTableFacade.listTables(1L, 0L)).thenReturn(
            List.of(newDataTableInfo(5L, "products", new ColumnSpec("photo", ColumnType.FILE))));

        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call("{}", newToolContext()));

        assertThat(resultNode.at("/0/columns/0")).isEqualTo(
            jsonMapper.readTree("{\"name\":\"photo\",\"type\":\"FILE\"}"));

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.description()).contains("FILE", "{id, name, size, type, isPicture}", "null");
    }

    private static DataTableInfo newDataTableInfo(long id, String name, ColumnSpec... columnSpecs) {
        return new DataTableInfo(id, name, 1L, null, List.of(columnSpecs), Instant.EPOCH);
    }

    private static ColumnSpec newLinkColumnSpec(String name, long targetDataTableId) {
        return new ColumnSpec(name, ColumnType.LINK, new LinkSpec(targetDataTableId, LinkDeleteRule.BLOCK, null));
    }

    private static ToolContext newToolContext() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(1L)
            .environmentId(0L)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }
}
