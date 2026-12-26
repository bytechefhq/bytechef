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
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class AggregateDataTableToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(AggregateDataTableToolCallback.class);

    private static final String ALL_COLUMNS = "*";
    private static final String COUNT_FUNCTION = "count";
    private static final int MAX_NUMBER_SCALE = 400;
    static final int MAX_ROW_LIMIT = 50_000;
    private static final String TOOL_NAME = "aggregateDataTable";
    private static final Set<String> VALID_AGGREGATION_FUNCTIONS = Set.of("sum", "avg", "count", "min", "max");

    private static final String DESCRIPTION = """
        Perform group-by + aggregation queries over a data table. Fetches up to 50,000 rows and
        performs sum/avg/count/min/max aggregation in-memory. Use this for analytical questions
        that require totals, averages, distributions, or groupings.

        - groupBy (optional): column name to group results by. Omit for a single-row overall result.
          A FILE column cannot be grouped.
        - aggregations: list of {column, fn} objects where fn is one of: sum, avg, count, min, max.
          For count-all, set column to "*".

        Returns a JSON array where each element is one group row with the group key (if groupBy was
        provided) and the aggregated values. Rows without a value in the groupBy column form one group
        whose key is null. A "truncated" field is included if the row count hit the
        50,000 limit.

        Obtain dataTableId from listDataTables first.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "dataTableId": {
                        "type": "string",
                        "description": "Data table id obtained from listDataTables"
                    },
                    "groupBy": {
                        "type": "string",
                        "description": "Optional column name to group results by. Omit for a single overall aggregate row."
                    },
                    "aggregations": {
                        "type": "array",
                        "description": "List of aggregations to compute.",
                        "items": {
                            "type": "object",
                            "properties": {
                                "column": {
                                    "type": "string",
                                    "description": "Column name to aggregate. Use \\"*\\" for count-all."
                                },
                                "fn": {
                                    "type": "string",
                                    "enum": ["sum", "avg", "count", "min", "max"],
                                    "description": "Aggregation function."
                                }
                            },
                            "required": ["column", "fn"]
                        },
                        "minItems": 1
                    }
                },
                "required": ["dataTableId", "aggregations"]
            }""";

    private final WorkspaceDataTableFacade workspaceDataTableFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AggregateDataTableToolCallback(WorkspaceDataTableFacade workspaceDataTableFacade) {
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
            AggregateDataTableInput input = JsonUtils.read(toolInput, AggregateDataTableInput.class);

            String dataTableIdString = input.dataTableId();

            if (StringUtils.isBlank(dataTableIdString)) {
                return toolError("dataTableId is required");
            }

            List<AggregationSpec> aggregations = input.aggregations();

            if (CollectionUtils.isEmpty(aggregations)) {
                return toolError("aggregations is required and must contain at least one entry");
            }

            for (AggregationSpec aggregationSpec : aggregations) {
                if (!VALID_AGGREGATION_FUNCTIONS.contains(aggregationSpec.fn())) {
                    return toolError(
                        "Unknown aggregation function: '" + aggregationSpec.fn()
                            + "'. Valid values: sum, avg, count, min, max");
                }

                String aggregationColumn = aggregationSpec.column();

                if (StringUtils.isBlank(aggregationColumn)) {
                    return toolError("aggregation column must not be blank (use \"*\" for count-all)");
                }

                if (ALL_COLUMNS.equals(aggregationColumn) && !COUNT_FUNCTION.equals(aggregationSpec.fn())) {
                    return toolError("Column \"*\" is only supported by the count function");
                }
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

            long environmentId = invocationContext.resolveEnvironmentOrDefault();

            DataTableInfo dataTableInfo = DataTableQuerySupport.resolveTableInWorkspace(
                workspaceDataTableFacade, dataTableId, workspaceId, environmentId);

            if (dataTableInfo == null) {
                return toolError("Data table not found: " + dataTableIdString);
            }

            String groupBy = input.groupBy();

            String unknownColumnsError = getUnknownColumnsError(dataTableInfo, groupBy, aggregations);

            if (unknownColumnsError != null) {
                return toolError(unknownColumnsError);
            }

            String fileGroupError = getFileGroupError(dataTableInfo, groupBy);

            if (fileGroupError != null) {
                return toolError(fileGroupError);
            }

            List<DataTableRow> rows =
                workspaceDataTableFacade.listRows(dataTableId, MAX_ROW_LIMIT, 0, environmentId);

            boolean truncated = rows.size() >= MAX_ROW_LIMIT;
            long scannedRows = rows.size();

            List<Map<String, Object>> rowValues = rows.stream()
                .map(DataTableRow::values)
                .toList();

            List<Map<String, Object>> results = computeAggregations(rowValues, groupBy, aggregations);

            for (Map<String, Object> resultRow : results) {
                resultRow.put("scannedRows", scannedRows);

                if (truncated) {
                    resultRow.put("truncated", true);
                } else {
                    resultRow.put("truncated", false);
                }
            }

            return JsonUtils.write(results);
        } catch (JacksonException exception) {
            return toolError("Invalid tool input: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(AggregateDataTableToolCallback.class, TOOL_NAME, exception);
        }
    }

    private static @Nullable String getFileGroupError(DataTableInfo dataTableInfo, @Nullable String groupBy) {
        List<ColumnSpec> columnSpecs = dataTableInfo.columns();

        return columnSpecs.stream()
            .filter(columnSpec -> columnSpec.type() == ColumnType.FILE)
            .map(ColumnSpec::name)
            .filter(columnName -> columnName.equalsIgnoreCase(groupBy))
            .map("Column '%s' holds files and cannot be grouped"::formatted)
            .findFirst()
            .orElse(null);
    }

    private static @Nullable String getUnknownColumnsError(
        DataTableInfo dataTableInfo, @Nullable String groupBy, List<AggregationSpec> aggregations) {

        Set<String> requestedColumnNames = new LinkedHashSet<>();

        if (StringUtils.isNotBlank(groupBy)) {
            requestedColumnNames.add(groupBy);
        }

        for (AggregationSpec aggregationSpec : aggregations) {
            requestedColumnNames.add(aggregationSpec.column());
        }

        requestedColumnNames.remove(ALL_COLUMNS);

        List<ColumnSpec> columnSpecs = dataTableInfo.columns();

        List<String> columnNames = columnSpecs.stream()
            .map(ColumnSpec::name)
            .toList();

        requestedColumnNames.removeIf(
            requestedColumnName -> columnNames.stream()
                .anyMatch(requestedColumnName::equalsIgnoreCase));

        if (requestedColumnNames.isEmpty()) {
            return null;
        }

        return "Unknown columns: %s; available columns: %s".formatted(
            String.join(", ", requestedColumnNames), String.join(", ", columnNames));
    }

    private List<Map<String, Object>> computeAggregations(
        List<Map<String, Object>> rows,
        @Nullable String groupBy,
        List<AggregationSpec> aggregations) {

        if (StringUtils.isBlank(groupBy)) {
            Map<String, Object> singleResult = new LinkedHashMap<>();

            for (AggregationSpec aggregationSpec : aggregations) {
                String outputKey = aggregationSpec.fn() + "_" + aggregationSpec.column();
                long[] skipCounter = {
                    0L
                };

                singleResult.put(outputKey, computeAgg(rows, aggregationSpec, skipCounter));

                if (skipCounter[0] > 0L) {
                    singleResult.put(outputKey + "_skippedNonNumeric", skipCounter[0]);
                }
            }

            List<Map<String, Object>> singleRowList = new ArrayList<>();

            singleRowList.add(singleResult);

            return singleRowList;
        }

        Map<String, List<Map<String, Object>>> groups = new LinkedHashMap<>();

        for (Map<String, Object> row : rows) {
            String groupKey = toGroupKey(DataTableQuerySupport.getColumnValue(row, groupBy));

            groups.computeIfAbsent(groupKey, key -> new ArrayList<>())
                .add(row);
        }

        List<Map<String, Object>> results = new ArrayList<>();

        for (Map.Entry<String, List<Map<String, Object>>> entry : groups.entrySet()) {
            Map<String, Object> resultRow = new LinkedHashMap<>();

            resultRow.put(groupBy, entry.getKey());

            for (AggregationSpec aggregationSpec : aggregations) {
                String outputKey = aggregationSpec.fn() + "_" + aggregationSpec.column();
                long[] skipCounter = {
                    0L
                };

                resultRow.put(outputKey, computeAgg(entry.getValue(), aggregationSpec, skipCounter));

                if (skipCounter[0] > 0L) {
                    resultRow.put(outputKey + "_skippedNonNumeric", skipCounter[0]);
                }
            }

            results.add(resultRow);
        }

        return results;
    }

    private @Nullable Object
        computeAgg(List<Map<String, Object>> rows, AggregationSpec aggregationSpec, long[] skipCounter) {
        String columnName = aggregationSpec.column();
        String function = aggregationSpec.fn();

        if (COUNT_FUNCTION.equals(function)) {
            if (ALL_COLUMNS.equals(columnName)) {
                return rows.size();
            }

            return rows.stream()
                .filter(row -> DataTableQuerySupport.getColumnValue(row, columnName) != null)
                .count();
        }

        List<BigDecimal> numericValues = rows.stream()
            .map(row -> toBigDecimal(DataTableQuerySupport.getColumnValue(row, columnName), skipCounter))
            .filter(Objects::nonNull)
            .toList();

        if (numericValues.isEmpty()) {
            return null;
        }

        BigDecimal result = switch (function) {
            case "sum" -> sum(numericValues);
            case "avg" -> sum(numericValues).divide(BigDecimal.valueOf(numericValues.size()), MathContext.DECIMAL128);
            case "min" -> Collections.min(numericValues);
            case "max" -> Collections.max(numericValues);
            default -> null;
        };

        return result == null ? null : stripTrailingZeros(result);
    }

    private static BigDecimal sum(List<BigDecimal> values) {
        return values.stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal stripTrailingZeros(BigDecimal value) {
        BigDecimal strippedValue = value.stripTrailingZeros();

        return strippedValue.scale() < 0 ? strippedValue.setScale(0) : strippedValue;
    }

    private static @Nullable String toGroupKey(@Nullable Object value) {
        if (value == null) {
            return null;
        }

        if (value instanceof BigDecimal bigDecimal) {
            BigDecimal strippedValue = stripTrailingZeros(bigDecimal);

            return strippedValue.toPlainString();
        }

        return value.toString();
    }

    private static @Nullable BigDecimal toBigDecimal(@Nullable Object value, long[] skipCounter) {
        if (value == null) {
            return null;
        }

        if (value instanceof BigDecimal bigDecimal) {
            return bigDecimal;
        }

        BigDecimal number = parseNumber(value.toString());

        if (number == null) {
            skipCounter[0]++;

            if (log.isDebugEnabled()) {
                log.debug("Skipping non-numeric cell value in aggregation: {}", value);
            }
        }

        return number;
    }

    private static @Nullable BigDecimal parseNumber(String text) {
        try {
            BigDecimal number = new BigDecimal(text.trim());

            return Math.abs((long) number.scale()) > MAX_NUMBER_SCALE ? null : number;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record AggregateDataTableInput(
        String dataTableId,
        @Nullable String groupBy,
        List<AggregationSpec> aggregations) {
    }

    public record AggregationSpec(String column, String fn) {
    }
}
