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

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import com.bytechef.automation.data.table.tool.datatable.QueryDataTableToolCallback;
import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class DataTableMcpContributorConfiguration {

    static final String DATA_TABLE_VIEWER_URI = "ui://bytechef/data-table-viewer";

    private static final String QUERY_DATA_TABLE_TOOL_NAME = "queryDataTable";

    private static final Set<String> VIEWER_TOOL_NAMES = Set.of(QUERY_DATA_TABLE_TOOL_NAME);

    @Bean
    McpServerToolCallbackContributor dataTableFlatCrudMcpContributor(
        ObjectProvider<DataTableToolCallbacksFactory> dataTableToolCallbacksFactoryProvider,
        WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.DATA_TABLES;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                DataTableToolCallbacksFactory dataTableToolCallbacksFactory =
                    dataTableToolCallbacksFactoryProvider.getIfAvailable();

                if (dataTableToolCallbacksFactory == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : dataTableToolCallbacksFactory.writeToolCallbacks()) {
                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    if (VIEWER_TOOL_NAMES.contains(toolDefinition.name())) {
                        continue;
                    }

                    toolCallbacks.add(new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade));
                }

                return toolCallbacks;
            }
        };
    }

    @Bean
    @ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
    McpServerToolCallbackContributor dataTableViewerMcpContributor(
        ObjectProvider<WorkspaceDataTableFacade> workspaceDataTableFacadeProvider,
        ObjectProvider<WorkspaceFacade> workspaceFacadeProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.DATA_TABLES;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                WorkspaceDataTableFacade workspaceDataTableFacade = workspaceDataTableFacadeProvider.getIfAvailable();
                WorkspaceFacade workspaceFacade = workspaceFacadeProvider.getIfAvailable();

                if (workspaceDataTableFacade == null || workspaceFacade == null) {
                    return List.of();
                }

                return List.of(
                    new WorkspaceScopedFlatToolCallback(
                        new QueryDataTableToolCallback(workspaceDataTableFacade), workspaceFacade));
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    QUERY_DATA_TABLE_TOOL_NAME,
                    new McpAppUiDescriptor(
                        DATA_TABLE_VIEWER_URI, "ByteChef Data Table Viewer",
                        "Read-only data table rendered while data tables are queried via MCP tools",
                        "queryDataTable shows the rows of a data table by its dataTableId (it takes a workspaceId and an environment; listDataTables finds the id)",
                        DataTableMcpContributorConfiguration::shapeDataTable));
            }
        };
    }

    private static @Nullable Map<String, Object> shapeDataTable(String resultText) {
        Object result = JsonUtils.read(resultText);

        if (!(result instanceof List<?> rows)) {
            return null;
        }

        return Map.of("rows", rows);
    }
}
