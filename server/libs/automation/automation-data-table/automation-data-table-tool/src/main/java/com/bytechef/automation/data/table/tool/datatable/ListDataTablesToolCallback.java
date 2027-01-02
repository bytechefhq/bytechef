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

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.fasterxml.jackson.annotation.JsonInclude;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class ListDataTablesToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "listDataTables";

    private static final String DESCRIPTION = """
        List all data tables in the current workspace. Returns a JSON array of table summaries
        including id, name, and columns (each column has name and type, a LINK column
        also the table it links to as linksTo). A FILE column holds one uploaded file per row;
        its value in a row is {id, name, size, type, isPicture}, or null when the cell is empty.
        Use the returned id values when calling queryDataTable. Call this first when the user
        asks about their data tables.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {}
        }""";

    private final WorkspaceDataTableFacade workspaceDataTableFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ListDataTablesToolCallback(WorkspaceDataTableFacade workspaceDataTableFacade) {
        this.workspaceDataTableFacade = workspaceDataTableFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            AgentToolInvocationContext invocationContext =
                AgentToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return toolError(
                    "Workspace context unavailable - open this chat from a workspace.");
            }

            long environmentId = invocationContext.resolveEnvironmentOrDefault();

            List<DataTableInfo> dataTableInfos = workspaceDataTableFacade.listTables(workspaceId, environmentId);

            Map<Long, String> tableNames = dataTableInfos.stream()
                .collect(Collectors.toMap(DataTableInfo::id, DataTableInfo::name));

            List<DataTableSummary> summaries = dataTableInfos.stream()
                .map(info -> {
                    List<ColumnSummary> columnSummaries = info.columns()
                        .stream()
                        .map(columnSpec -> new ColumnSummary(
                            columnSpec.name(), columnSpec.type(), getLinkedTable(columnSpec.link(), tableNames)))
                        .toList();

                    return new DataTableSummary(info.id(), info.name(), columnSummaries);
                })
                .toList();

            return JsonUtils.write(summaries);
        } catch (JacksonException exception) {
            return toolError("Serialization error: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(ListDataTablesToolCallback.class, TOOL_NAME, exception);
        }
    }

    private static @Nullable LinkedTable getLinkedTable(@Nullable LinkSpec link, Map<Long, String> tableNames) {
        if (link == null) {
            return null;
        }

        String tableName = tableNames.get(link.targetDataTableId());

        return tableName == null ? null : new LinkedTable(link.targetDataTableId(), tableName);
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record ColumnSummary(
        String name, ColumnType type, @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable LinkedTable linksTo) {
    }

    public record LinkedTable(long id, String name) {
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record DataTableSummary(Long id, String name, List<ColumnSummary> columns) {
    }
}
