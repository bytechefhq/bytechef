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
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
public class CreateDataTableToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "createDataTable";

    private static final List<String> SUPPORTED_TYPE_NAMES = Arrays.stream(ColumnType.values())
        .filter(columnType -> columnType != ColumnType.LINK)
        .map(ColumnType::name)
        .toList();

    private static final String SUPPORTED_TYPES = String.join(", ", SUPPORTED_TYPE_NAMES);

    private static final String DESCRIPTION = """
        Create a new, EMPTY data table with an explicit column schema, for example as the storage target of a
        workflow. Supply baseName (snake_case identifier) and a columns array of {name, type}; supported
        types: %s. A FILE column holds one uploaded file per row, for example a photo; its cells start empty and
        no tool can put a file into them. NEVER insert placeholder rows to establish a schema. Use
        createDataTableFromCsv only when the user provides actual CSV data to import. Returns the created table's
        id, base name, and column schema."""
        .formatted(SUPPORTED_TYPES);

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "baseName": {"type": "string", "description": "Snake_case identifier for the new table"},
                    "description": {"type": "string", "description": "Optional human-readable description"},
                    "columns": {
                        "type": "array",
                        "description": "Column schema for the new table",
                        "items": {
                            "type": "object",
                            "properties": {
                                "name": {"type": "string", "description": "Snake_case column name"},
                                "type": {
                                    "type": "string",
                                    "enum": ["%s"],
                                    "description": "Column type"
                                }
                            },
                            "required": ["name", "type"]
                        },
                        "minItems": 1
                    }
                },
                "required": ["baseName", "columns"]
            }""".formatted(String.join("\", \"", SUPPORTED_TYPE_NAMES));

    private final WorkspaceDataTableFacade workspaceDataTableFacade;
    private final @Nullable ToolArtifactRecorder artifactRecorder;

    public CreateDataTableToolCallback(WorkspaceDataTableFacade workspaceDataTableFacade) {
        this(workspaceDataTableFacade, null);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateDataTableToolCallback(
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
            CreateDataTableInput input = JsonUtils.read(toolInput, CreateDataTableInput.class);

            String validationError = validate(input);

            if (validationError != null) {
                return ToolErrors.toolError(validationError);
            }

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return ToolErrors.toolError("Workspace context unavailable - open this chat from a workspace.");
            }

            Long environmentId = invocationContext.environmentId();

            if (environmentId == null) {
                return ToolErrors
                    .toolError("Environment context unavailable - open this chat with an environment selected.");
            }

            List<ColumnSpec> columnSpecs = toColumnSpecs(input.columns());

            String description = input.description() == null ? "" : input.description();

            long dataTableId = workspaceDataTableFacade.createTable(
                input.baseName(), description, columnSpecs, workspaceId, environmentId);

            DataTableArtifacts.record(
                artifactRecorder, invocationContext, ToolArtifactAction.CREATED, dataTableId, input.baseName(),
                environmentId);

            return JsonUtils.write(new CreateDataTableOutput(
                true,
                dataTableId,
                input.baseName(),
                columnSpecs.stream()
                    .map(spec -> new ColumnSchemaEntry(spec.name(), spec.type()
                        .name()))
                    .toList()));
        } catch (DataTableException | IllegalArgumentException exception) {
            return ToolValidationErrors.validationFailure(CreateDataTableToolCallback.class, TOOL_NAME, exception);
        } catch (JacksonException exception) {
            return ToolErrors.toolError("Invalid tool input: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(CreateDataTableToolCallback.class, TOOL_NAME, exception);
        }
    }

    private static List<ColumnSpec> toColumnSpecs(List<ColumnInput> columns) {
        List<ColumnSpec> columnSpecs = new ArrayList<>(columns.size());

        for (ColumnInput column : columns) {
            ColumnType columnType;

            try {
                columnType = ColumnType.valueOf(column.type()
                    .trim()
                    .toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                    "Unsupported column type '" + column.type() + "' for column '" + column.name()
                        + "'; supported types: " + SUPPORTED_TYPES);
            }

            String columnName = column.name();

            columnSpecs.add(new ColumnSpec(columnName.toLowerCase(Locale.ROOT), columnType));
        }

        return columnSpecs;
    }

    private static @Nullable String validate(CreateDataTableInput input) {
        if (StringUtils.isBlank(input.baseName())) {
            return "baseName is required";
        }

        List<ColumnInput> columns = input.columns();

        if (CollectionUtils.isEmpty(columns)) {
            return "columns is required and must contain at least one column";
        }

        for (ColumnInput column : columns) {
            if (StringUtils.isBlank(column.name())) {
                return "Every column needs a non-blank name";
            }

            if (StringUtils.isBlank(column.type())) {
                return "Column '" + column.name() + "' needs a type";
            }
        }

        return null;
    }

    public record CreateDataTableInput(String baseName, @Nullable String description, List<ColumnInput> columns) {

        public CreateDataTableInput {
            columns = columns == null ? null : List.copyOf(columns);
        }
    }

    public record ColumnInput(String name, String type) {
    }

    public record CreateDataTableOutput(
        boolean created, long dataTableId, String baseName, List<ColumnSchemaEntry> columns) {

        public CreateDataTableOutput {
            columns = columns == null ? null : List.copyOf(columns);
        }
    }

    public record ColumnSchemaEntry(String name, String type) {
    }
}
