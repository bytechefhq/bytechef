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

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.data.table.tool.DataTableTools;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import java.util.List;
import java.util.Set;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class DataTableAgentToolCallbackContributorConfiguration {

    private static final Set<String> PINNED_TOOL_NAMES = Set.of(
        "addDataTableColumn", "addDataTableRow", "aggregateDataTable", "cloneDataTable", "createDataTable",
        "createDataTableFromCsv", "listDataTables", "queryDataTable", "renameDataTableColumn", "updateDataTable",
        "updateDataTableRow");

    @Bean
    public AgentToolCallbackContributor dataTableAgentToolCallbackContributor(
        ObjectProvider<DataTableToolCallbacksFactory> dataTableToolCallbacksFactoryProvider,
        ObjectProvider<DataTableTools> dataTableToolsProvider) {

        return scope -> switch (scope) {
            case AI_HUB -> flatToolCallbacks(dataTableToolCallbacksFactoryProvider, true);
            case AI_HUB_ASK -> flatToolCallbacks(dataTableToolCallbacksFactoryProvider, false);
            case WORKFLOW_BUILDER -> workflowBuilderToolCallbacks(dataTableToolsProvider);
            default -> List.of();
        };
    }

    private static List<ContributedToolCallback> flatToolCallbacks(
        ObjectProvider<DataTableToolCallbacksFactory> dataTableToolCallbacksFactoryProvider, boolean writable) {

        DataTableToolCallbacksFactory dataTableToolCallbacksFactory =
            dataTableToolCallbacksFactoryProvider.getIfAvailable();

        if (dataTableToolCallbacksFactory == null) {
            return List.of();
        }

        return ContributedToolCallback.of(
            writable
                ? dataTableToolCallbacksFactory.writeToolCallbacks()
                : dataTableToolCallbacksFactory.readToolCallbacks(),
            PINNED_TOOL_NAMES, Set.of());
    }

    private static List<ContributedToolCallback> workflowBuilderToolCallbacks(
        ObjectProvider<DataTableTools> dataTableToolsProvider) {

        DataTableTools dataTableTools = dataTableToolsProvider.getIfAvailable();

        if (dataTableTools == null) {
            return List.of();
        }

        return ContributedToolCallback.of(List.of(ToolCallbacks.from(dataTableTools)));
    }
}
