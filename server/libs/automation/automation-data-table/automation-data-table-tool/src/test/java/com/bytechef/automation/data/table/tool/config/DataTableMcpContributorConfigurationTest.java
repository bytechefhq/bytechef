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

package com.bytechef.automation.data.table.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DataTableMcpContributorConfigurationTest {

    private final DataTableMcpContributorConfiguration configuration = new DataTableMcpContributorConfiguration();
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @Test
    void testContributesTheFlatDataTableToolsWhenFactoryPresent() {
        McpServerToolCallbackContributor contributor = configuration.dataTableFlatCrudMcpContributor(
            presentDataTableFactory(), workspaceFacade);

        assertThat(contributor.getToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder(
                "listDataTables", "queryDataTable", "aggregateDataTable", "addDataTableRow", "updateDataTableRow",
                "deleteDataTableRow", "addDataTableColumn", "createDataTable", "createDataTableFromCsv",
                "cloneDataTable", "dropDataTable");
    }

    @Test
    void testDataTableContributorSkipsWhenFactoryAbsent() {
        McpServerToolCallbackContributor contributor = configuration.dataTableFlatCrudMcpContributor(
            absentDataTableFactory(), workspaceFacade);

        assertThat(contributor.getToolCallbacks()).isEmpty();
    }

    @Test
    void testEveryDataTableToolAcceptsWorkspaceId() {
        McpServerToolCallbackContributor contributor = configuration.dataTableFlatCrudMcpContributor(
            presentDataTableFactory(), workspaceFacade);

        assertThat(contributor.getToolCallbacks())
            .allSatisfy(toolCallback -> assertThat(toolCallback.getToolDefinition()
                .inputSchema()).contains("workspaceId"));
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DataTableToolCallbacksFactory> presentDataTableFactory() {
        ObjectProvider<DataTableToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(
            new DataTableToolCallbacksFactory(mock(WorkspaceDataTableFacade.class)));

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DataTableToolCallbacksFactory> absentDataTableFactory() {
        return mock(ObjectProvider.class);
    }
}
