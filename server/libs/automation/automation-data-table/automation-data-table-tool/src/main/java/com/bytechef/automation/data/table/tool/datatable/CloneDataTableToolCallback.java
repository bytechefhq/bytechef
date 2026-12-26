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
import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.tool.ToolValidationErrors;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.fasterxml.jackson.annotation.JsonInclude;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
public class CloneDataTableToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "cloneDataTable";

    private static final String DESCRIPTION = """
        Duplicate a data table (column schema + rows) under a new base name in the same environment. Pass the
        source table's dataTableId (from listDataTables) and a newBaseName for the copy. It cannot copy to
        another environment. Files are not copied: the cells of FILE columns are empty in the copy. Returns
        {dataTableId, baseName} for the new table, and emptyFileColumns with the names of its FILE columns when
        it has any; tell the user about them.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "dataTableId": {"type": "string", "description": "Source data table id from listDataTables. Never invent ids."},
                    "newBaseName": {"type": "string", "description": "Snake_case identifier for the clone (must not collide with an existing table in the same environment)"}
                },
                "required": ["dataTableId", "newBaseName"]
            }""";

    private final WorkspaceDataTableFacade workspaceDataTableFacade;
    private final @Nullable ToolArtifactRecorder artifactRecorder;

    public CloneDataTableToolCallback(WorkspaceDataTableFacade workspaceDataTableFacade) {
        this(workspaceDataTableFacade, null);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CloneDataTableToolCallback(
        WorkspaceDataTableFacade workspaceDataTableFacade, @Nullable ToolArtifactRecorder artifactRecorder) {

        this.workspaceDataTableFacade = workspaceDataTableFacade;
        this.artifactRecorder = artifactRecorder;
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
            CloneDataTableInput input = JsonUtils.read(toolInput, CloneDataTableInput.class);

            if (StringUtils.isBlank(input.dataTableId())) {
                return toolError("dataTableId is required");
            }

            if (StringUtils.isBlank(input.newBaseName())) {
                return toolError("newBaseName is required");
            }

            AgentToolInvocationContext invocationContext =
                AgentToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return toolError(
                    "Workspace context unavailable - open this chat from a workspace.");
            }

            long dataTableId;

            try {
                dataTableId = Long.parseLong(input.dataTableId());
            } catch (NumberFormatException exception) {
                return toolError("Invalid dataTableId — must be a numeric id obtained from listDataTables");
            }

            Long environmentId = invocationContext.environmentId();

            if (environmentId == null) {
                return toolError(
                    "Environment context unavailable - open this chat with an environment selected.");
            }

            DataTableInfo tableInfo = DataTableQuerySupport.resolveTableInWorkspace(workspaceDataTableFacade,
                dataTableId, workspaceId, environmentId);

            if (tableInfo == null) {
                return toolError(
                    "Data table " + input.dataTableId() + " not found in the current workspace.");
            }

            long newId;

            try {
                newId = workspaceDataTableFacade.duplicateTable(dataTableId, input.newBaseName(), environmentId);
            } catch (DataTableException | IllegalArgumentException exception) {
                return ToolValidationErrors.validationFailure(CloneDataTableToolCallback.class, TOOL_NAME, exception);
            }

            DataTableArtifacts.record(
                artifactRecorder, invocationContext, ToolArtifactAction.CREATED, newId, input.newBaseName(),
                environmentId);

            return JsonUtils.write(
                new CloneDataTableOutput(newId, input.newBaseName(), getFileColumnNames(tableInfo)));
        } catch (JacksonException exception) {
            return toolError("Invalid tool input: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(CloneDataTableToolCallback.class, TOOL_NAME, exception);
        }
    }

    private static List<String> getFileColumnNames(DataTableInfo dataTableInfo) {
        List<ColumnSpec> columnSpecs = dataTableInfo.columns();

        return columnSpecs.stream()
            .filter(columnSpec -> columnSpec.type() == ColumnType.FILE)
            .map(ColumnSpec::name)
            .toList();
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record CloneDataTableInput(String dataTableId, String newBaseName) {
    }

    public record CloneDataTableOutput(
        long dataTableId, String baseName,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> emptyFileColumns) {

        public CloneDataTableOutput {
            emptyFileColumns = List.copyOf(emptyFileColumns);
        }
    }
}
