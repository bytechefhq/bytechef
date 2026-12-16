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
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Locale;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class RenameDataTableColumnToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "renameDataTableColumn";

    private static final String DESCRIPTION = """
        Rename a column of an existing data table. Supply the dataTableId (from listDataTables), the current
        columnName, and the newColumnName. Column names are stored in lower case. Values in the column are kept.
        The dataTableId must belong to the current workspace.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "dataTableId": {"type": "string", "description": "Data table id obtained from listDataTables"},
                    "columnName": {"type": "string", "description": "Current name of the column to rename"},
                    "newColumnName": {"type": "string", "description": "New name for the column"}
                },
                "required": ["dataTableId", "columnName", "newColumnName"]
            }""";

    private final WorkspaceDataTableFacade workspaceDataTableFacade;
    private final @Nullable ToolArtifactRecorder artifactRecorder;

    public RenameDataTableColumnToolCallback(WorkspaceDataTableFacade workspaceDataTableFacade) {
        this(workspaceDataTableFacade, null);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public RenameDataTableColumnToolCallback(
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
            RenameDataTableColumnInput input = JsonUtils.read(toolInput, RenameDataTableColumnInput.class);

            if (StringUtils.isBlank(input.dataTableId())) {
                return toolError("dataTableId is required");
            }

            if (StringUtils.isBlank(input.columnName())) {
                return toolError("columnName is required");
            }

            if (StringUtils.isBlank(input.newColumnName())) {
                return toolError("newColumnName is required");
            }

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return toolError("Workspace context unavailable - open this chat from a workspace.");
            }

            long dataTableId;

            try {
                dataTableId = Long.parseLong(input.dataTableId());
            } catch (NumberFormatException exception) {
                return toolError("Invalid dataTableId - must be a numeric id obtained from listDataTables");
            }

            Long environmentId = invocationContext.environmentId();

            if (environmentId == null) {
                return toolError("Environment context unavailable - open this chat with an environment selected.");
            }

            DataTableInfo tableInfo = DataTableQuerySupport.resolveTableInWorkspace(
                workspaceDataTableFacade, dataTableId, workspaceId, environmentId);

            if (tableInfo == null) {
                return toolError("Data table " + input.dataTableId() + " not found in the current workspace.");
            }

            String inputColumnName = input.columnName();

            String columnName = inputColumnName.toLowerCase(Locale.ROOT);

            String inputNewColumnName = input.newColumnName();

            String newColumnName = inputNewColumnName.toLowerCase(Locale.ROOT);

            workspaceDataTableFacade.renameColumn(dataTableId, columnName, newColumnName, environmentId);

            DataTableArtifacts.record(
                artifactRecorder, invocationContext, ToolArtifactAction.UPDATED, dataTableId, tableInfo.name(),
                environmentId);

            return JsonUtils.write(new RenameDataTableColumnOutput(true, columnName, newColumnName));
        } catch (DataTableException | IllegalArgumentException exception) {
            return ToolValidationErrors.validationFailure(
                RenameDataTableColumnToolCallback.class, TOOL_NAME, exception);
        } catch (JacksonException exception) {
            return toolError("Invalid tool input: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(RenameDataTableColumnToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record RenameDataTableColumnInput(String dataTableId, String columnName, String newColumnName) {
    }

    public record RenameDataTableColumnOutput(boolean renamed, String columnName, String newColumnName) {
    }
}
