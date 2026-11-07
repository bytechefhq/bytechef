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

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class DataTableMcpContributorConfiguration {

    private static final Set<String> VIEWER_TOOL_NAMES = Set.of("queryDataTable");

    @Bean
    McpServerToolCallbackContributor dataTableFlatCrudMcpContributor(
        ObjectProvider<DataTableToolCallbacksFactory> dataTableToolCallbacksFactoryProvider,
        WorkspaceFacade workspaceFacade) {

        return () -> {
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
        };
    }
}
