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
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class UpdateDataTableRowToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "updateDataTableRow";

    private static final String DESCRIPTION = """
        Update an existing row in a data table. Supply the dataTableId (from listDataTables), the
        rowId of the row to update, and a values object with the columns to change (only provided
        columns are updated). In a FILE column null removes the file, which cannot be undone;
        a file cannot be set. The row is updated immediately. The dataTableId must belong to the
        current workspace.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "dataTableId": {"type": "string", "description": "Data table id obtained from listDataTables"},
                    "rowId": {"type": "string", "description": "The stable row id to update"},
                    "values": {"type": "object", "description": "Column name to value mapping (only provided columns are updated)",
                               "additionalProperties": true}
                },
                "required": ["dataTableId", "rowId", "values"]
            }""";

    private final WorkspaceDataTableFacade workspaceDataTableFacade;
    private final @Nullable ToolArtifactRecorder artifactRecorder;

    public UpdateDataTableRowToolCallback(WorkspaceDataTableFacade workspaceDataTableFacade) {
        this(workspaceDataTableFacade, null);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateDataTableRowToolCallback(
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
            UpdateDataTableRowInput input = JsonUtils.read(toolInput, UpdateDataTableRowInput.class);

            String dataTableIdString = input.dataTableId();

            if (StringUtils.isBlank(dataTableIdString)) {
                return toolError("dataTableId is required");
            }

            String rowIdString = input.rowId();

            if (StringUtils.isBlank(rowIdString)) {
                return toolError("rowId is required");
            }

            Map<String, Object> values = input.values();

            if (MapUtils.isEmpty(values)) {
                return toolError("values must not be empty");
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
                dataTableId = Long.parseLong(dataTableIdString);
            } catch (NumberFormatException exception) {
                return toolError("Invalid dataTableId - must be a numeric id obtained from listDataTables");
            }

            long rowId;

            try {
                rowId = Long.parseLong(rowIdString);
            } catch (NumberFormatException exception) {
                return toolError("Invalid rowId - must be a numeric id");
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
                    "Data table " + dataTableIdString + " not found in the current workspace.");
            }

            DataTableRow updated = workspaceDataTableFacade.updateRow(dataTableId, rowId, values, environmentId);

            DataTableArtifacts.record(
                artifactRecorder, invocationContext, ToolArtifactAction.UPDATED, dataTableId, tableInfo.name(),
                environmentId);

            return JsonUtils.write(new UpdateDataTableRowOutput(true, updated.id()));
        } catch (DataTableException | IllegalArgumentException exception) {
            return ToolValidationErrors.validationFailure(UpdateDataTableRowToolCallback.class, TOOL_NAME, exception);
        } catch (JacksonException exception) {
            return toolError("Invalid tool input: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(UpdateDataTableRowToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record UpdateDataTableRowInput(
        String dataTableId, String rowId, @Nullable Map<String, Object> values) {
    }

    public record UpdateDataTableRowOutput(boolean updated, long rowId) {
    }
}
