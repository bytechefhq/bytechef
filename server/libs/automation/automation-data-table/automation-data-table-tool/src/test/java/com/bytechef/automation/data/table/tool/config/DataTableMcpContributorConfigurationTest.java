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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DataTableMcpContributorConfigurationTest {

    private final DataTableMcpContributorConfiguration configuration = new DataTableMcpContributorConfiguration();
    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @Test
    void testContributesTheFlatDataTableToolsExceptTheViewerOwnedQueryDataTable() {
        McpServerToolCallbackContributor contributor = configuration.dataTableFlatCrudMcpContributor(
            presentDataTableFactory(), workspaceFacade);

        assertThat(contributor.getToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder(
                "listDataTables", "aggregateDataTable", "addDataTableRow", "updateDataTableRow",
                "deleteDataTableRow", "addDataTableColumn", "renameDataTableColumn", "deleteDataTableColumn",
                "updateDataTable", "createDataTable", "createDataTableFromCsv", "cloneDataTable", "dropDataTable");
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

    @Test
    void testViewerContributesTheReadToolWorkspaceScoped() {
        List<ToolCallback> toolCallbacks = viewerContributor().getToolCallbacks();

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactly("queryDataTable");
        assertThat(toolCallbacks)
            .allSatisfy(toolCallback -> {
                assertThat(toolCallback).isInstanceOf(WorkspaceScopedFlatToolCallback.class);
                assertThat(toolCallback.getToolDefinition()
                    .inputSchema()).contains("\"workspaceId\"", "\"environment\"");
            });
    }

    @Test
    void testViewerContributesNoToolsWhenTheFacadeIsAbsent() {
        McpServerToolCallbackContributor contributor = configuration.dataTableViewerMcpContributor(
            provider(new StaticListableBeanFactory(), WorkspaceDataTableFacade.class),
            provider(new StaticListableBeanFactory(Map.of("workspaceFacade", workspaceFacade)), WorkspaceFacade.class));

        assertThat(contributor.getToolCallbacks()).isEmpty();
        assertThat(contributor.getMcpAppUiDescriptors()).containsOnlyKeys("queryDataTable");
    }

    @Test
    void testQueryDataTableReadsRowsOfATableInTheRequestedWorkspace() {
        when(workspaceDataTableFacade.listTables(42L, 0L)).thenReturn(
            List.of(new DataTableInfo(7L, "leads", null, null, List.of(), Instant.EPOCH)));
        when(workspaceDataTableFacade.listRows(7L, 50, 0, 0L)).thenReturn(
            List.of(new DataTableRow(1L, Map.of("name", "Ada"))));

        String result = findToolCallback("queryDataTable").call(
            "{\"workspaceId\":42,\"environment\":\"DEVELOPMENT\",\"dataTableId\":\"7\"}");

        assertThat(result).isEqualTo("[{\"rowId\":1,\"values\":{\"name\":\"Ada\"}}]");
    }

    @Test
    void testQueryDataTableRefusesAWorkspaceTheCallerCannotAccess() {
        String result = findToolCallback("queryDataTable").call("{\"workspaceId\":99,\"dataTableId\":\"7\"}");

        assertThat(result).contains("not accessible");

        verify(workspaceDataTableFacade, never()).listTables(anyLong(), anyLong());
    }

    @Test
    void testContributesTheDataTableViewerDescriptor() {
        assertThat(viewerContributor().getMcpAppUiDescriptors()
            .get("queryDataTable")
            .resourceUri()).isEqualTo(DataTableMcpContributorConfiguration.DATA_TABLE_VIEWER_URI);
    }

    @Test
    void testDataTableShaperWrapsRows() {
        Map<String, Object> structuredContent = viewerContributor().getMcpAppUiDescriptors()
            .get("queryDataTable")
            .structuredContentShaper()
            .apply("[{\"col\":\"v1\"},{\"col\":\"v2\"}]");

        assertThat(structuredContent).containsKey("rows");
        assertThat((List<?>) structuredContent.get("rows")).hasSize(2);
    }

    @Test
    void testDataTableShaperReturnsNullForAnErrorResult() {
        Map<String, Object> structuredContent = viewerContributor().getMcpAppUiDescriptors()
            .get("queryDataTable")
            .structuredContentShaper()
            .apply("{\"error\":\"Data table 7 not found\"}");

        assertThat(structuredContent).isNull();
    }

    private McpServerToolCallbackContributor viewerContributor() {
        when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(42L, "Workspace 42")));

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of("workspaceDataTableFacade", workspaceDataTableFacade, "workspaceFacade", workspaceFacade));

        return configuration.dataTableViewerMcpContributor(
            provider(beanFactory, WorkspaceDataTableFacade.class), provider(beanFactory, WorkspaceFacade.class));
    }

    private ToolCallback findToolCallback(String name) {
        return viewerContributor().getToolCallbacks()
            .stream()
            .filter(toolCallback -> name.equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();
    }

    private static <T> ObjectProvider<T> provider(StaticListableBeanFactory beanFactory, Class<T> type) {
        return beanFactory.getBeanProvider(type);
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
