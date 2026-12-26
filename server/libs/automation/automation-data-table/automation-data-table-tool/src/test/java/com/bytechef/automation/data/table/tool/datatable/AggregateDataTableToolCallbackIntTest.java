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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class AggregateDataTableToolCallbackIntTest extends AbstractDataTableToolIntTest {

    private static final List<ColumnSpec> COLUMN_SPECS = List.of(
        new ColumnSpec("amount", ColumnType.NUMBER), new ColumnSpec("code", ColumnType.STRING),
        new ColumnSpec("region", ColumnType.STRING), new ColumnSpec("revenue", ColumnType.NUMBER));

    @Test
    void testCallAggregatesSumAndCount() throws Exception {
        long dataTableId = createTable("orders", COLUMN_SPECS);

        insertRows(dataTableId, Map.of("amount", 100), Map.of("amount", 200), Map.of("amount", 50));

        JsonNode resultNode = aggregate(
            dataTableId, null, aggregation("amount", "sum"), aggregation("*", "count"));

        assertThat(resultNode.isArray()).isTrue();
        assertThat(resultNode).hasSize(1);

        JsonNode rowNode = resultNode.get(0);

        assertThat(rowNode.get("sum_amount")
            .asDouble()).isEqualTo(350.0);
        assertThat(rowNode.get("count_*")
            .asInt()).isEqualTo(3);
    }

    @Test
    void testCallReturnsGroupedResults() throws Exception {
        long dataTableId = createTable("sales", COLUMN_SPECS);

        insertRows(
            dataTableId, Map.of("region", "north", "revenue", 500), Map.of("region", "south", "revenue", 300),
            Map.of("region", "north", "revenue", 250));

        JsonNode resultNode = aggregate(dataTableId, "region", aggregation("revenue", "sum"));

        assertThat(resultNode.isArray()).isTrue();
        assertThat(resultNode).hasSize(2);

        Map<String, Double> sumsByRegion = new HashMap<>();

        for (JsonNode groupNode : resultNode) {
            JsonNode regionNode = groupNode.get("region");
            JsonNode sumNode = groupNode.get("sum_revenue");

            sumsByRegion.put(regionNode.asString(), sumNode.asDouble());
        }

        assertThat(sumsByRegion).containsEntry("north", 750.0)
            .containsEntry("south", 300.0);
    }

    @Test
    void testCallRefusesToGroupByAFileColumn() throws Exception {
        long dataTableId = createTable(
            "products", List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)));

        insertRows(dataTableId, Map.of("title", "Plum"));

        JsonNode resultNode = aggregate(dataTableId, "Photo", aggregation("*", "count"));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Column 'photo' holds files and cannot be grouped");
    }

    @Test
    void testCallCountsFilesAndSumsNone() throws Exception {
        long dataTableId = createTable(
            "products", List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)));

        insertRowWithFile(dataTableId, "photo");
        insertRows(dataTableId, Map.of("title", "Plum"));

        JsonNode resultNode = aggregate(
            dataTableId, null, aggregation("photo", "count"), aggregation("photo", "sum"));

        assertThat(resultNode).hasSize(1);

        JsonNode rowNode = resultNode.get(0);

        JsonNode countNode = rowNode.get("count_photo");
        JsonNode sumNode = rowNode.get("sum_photo");
        JsonNode skippedNode = rowNode.get("sum_photo_skippedNonNumeric");

        assertThat(countNode.asInt()).isEqualTo(1);
        assertThat(sumNode.isNull()).isTrue();
        assertThat(skippedNode.asInt()).isEqualTo(1);
    }

    @Test
    void testCallMatchesColumnsRegardlessOfCase() throws Exception {
        long dataTableId = createTable("sales", COLUMN_SPECS);

        insertRows(
            dataTableId, Map.of("region", "north", "revenue", 500), Map.of("region", "north", "revenue", 250));

        JsonNode resultNode = aggregate(
            dataTableId, "Region", aggregation("Revenue", "sum"), aggregation("Revenue", "count"));

        assertThat(resultNode).hasSize(1);

        JsonNode rowNode = resultNode.get(0);

        JsonNode regionNode = rowNode.get("Region");
        JsonNode sumNode = rowNode.get("sum_Revenue");
        JsonNode countNode = rowNode.get("count_Revenue");

        assertThat(regionNode.asString()).isEqualTo("north");
        assertThat(sumNode.asDouble()).isEqualTo(750.0);
        assertThat(countNode.asInt()).isEqualTo(2);
    }

    @Test
    void testCallKeepsLargeAndDecimalNumbersExact() {
        long dataTableId = createTable("sales", COLUMN_SPECS);

        insertRows(
            dataTableId, Map.of("amount", new BigDecimal("9007199254740993")),
            Map.of("amount", new BigDecimal("0.1")));

        String result = callAggregate(
            dataTableId, null, aggregation("amount", "sum"), aggregation("amount", "max"),
            aggregation("amount", "min"), aggregation("amount", "avg"));

        assertThat(result).contains(
            "\"sum_amount\":9007199254740993.1", "\"max_amount\":9007199254740993,", "\"min_amount\":0.1",
            "\"avg_amount\":4503599627370496.55");
    }

    @Test
    void testCallSkipsTextThatWouldExpandIntoAHugeNumber() {
        long dataTableId = createTable("sales", COLUMN_SPECS);

        insertRows(dataTableId, Map.of("code", "1e999999999"), Map.of("code", "1e-999999999"), Map.of("code", "7"));

        String result = callAggregate(dataTableId, null, aggregation("code", "sum"));

        assertThat(result).contains("\"sum_code\":7");
    }

    @Test
    void testCallNamesTheColumnsThatDoNotExist() throws Exception {
        long dataTableId = createTable("sales", COLUMN_SPECS);

        JsonNode resultNode = aggregate(
            dataTableId, "regoin", aggregation("revenu", "sum"), aggregation("Amount", "sum"),
            aggregation("*", "count"));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Unknown columns: regoin, revenu; available columns: amount, code, region, revenue");
    }

    @Test
    void testCallKeepsRowsWithoutAValueApartFromTextThatLooksLikeNull() throws Exception {
        long dataTableId = createTable("sales", COLUMN_SPECS);

        insertRows(
            dataTableId, Map.of("revenue", 1), Map.of("region", "(null)", "revenue", 2),
            Map.of("region", "null", "revenue", 4), Map.of("revenue", 8));

        JsonNode resultNode = aggregate(dataTableId, "region", aggregation("revenue", "sum"));

        Map<@Nullable String, Integer> sumsByRegion = new HashMap<>();

        for (JsonNode groupNode : resultNode) {
            JsonNode regionNode = groupNode.get("region");
            JsonNode sumNode = groupNode.get("sum_revenue");

            sumsByRegion.put(regionNode.isNull() ? null : regionNode.asString(), sumNode.asInt());
        }

        assertThat(sumsByRegion).hasSize(3)
            .containsEntry(null, 9)
            .containsEntry("(null)", 2)
            .containsEntry("null", 4);
    }

    @Test
    void testCallClampsRowLimitAtFiftyThousand() throws Exception {
        long dataTableId = createTable("bigdata", COLUMN_SPECS);

        insertGeneratedRows(dataTableId, AggregateDataTableToolCallback.MAX_ROW_LIMIT + 1);

        JsonNode resultNode = aggregate(dataTableId, null, aggregation("*", "count"));

        assertThat(resultNode.isArray()).isTrue();

        JsonNode rowNode = resultNode.get(0);

        assertThat(rowNode.get("count_*")
            .asInt()).isEqualTo(AggregateDataTableToolCallback.MAX_ROW_LIMIT);
        assertThat(rowNode.get("truncated")
            .asBoolean()).isTrue();
    }

    @Test
    void testCallEmitsTruncationWarningWhenAtMaxScan() throws Exception {
        long dataTableId = createTable("huge", COLUMN_SPECS);

        insertGeneratedRows(dataTableId, AggregateDataTableToolCallback.MAX_ROW_LIMIT);

        JsonNode resultNode = aggregate(dataTableId, null, aggregation("*", "count"));

        assertThat(resultNode.isArray()).isTrue();

        JsonNode rowNode = resultNode.get(0);

        assertThat(rowNode.has("truncated")).isTrue();
        assertThat(rowNode.get("truncated")
            .asBoolean()).isTrue();
        assertThat(rowNode.has("scannedRows")).isTrue();
        assertThat(rowNode.get("scannedRows")
            .asLong()).isEqualTo(AggregateDataTableToolCallback.MAX_ROW_LIMIT);
    }

    @Test
    void testCallEmitsNotTruncatedWhenUnderMaxScan() throws Exception {
        long dataTableId = createTable("small", COLUMN_SPECS);

        insertRows(dataTableId, Map.of("amount", 10), Map.of("amount", 20));

        JsonNode resultNode = aggregate(dataTableId, null, aggregation("*", "count"));

        assertThat(resultNode.isArray()).isTrue();

        JsonNode rowNode = resultNode.get(0);

        assertThat(rowNode.has("truncated")).isTrue();
        assertThat(rowNode.get("truncated")
            .asBoolean()).isFalse();
        assertThat(rowNode.has("scannedRows")).isTrue();
        assertThat(rowNode.get("scannedRows")
            .asLong()).isEqualTo(2L);
    }

    @Test
    void testCallReportsSkippedNonNumericCells() throws Exception {
        long dataTableId = createTable("orders", COLUMN_SPECS);

        insertRows(
            dataTableId, Map.of("code", "100"), Map.of("code", "not-a-number"), Map.of("code", "also-bad"),
            Map.of("code", "50"));

        JsonNode resultNode = aggregate(dataTableId, null, aggregation("code", "sum"));

        JsonNode rowNode = resultNode.get(0);

        assertThat(rowNode.get("sum_code")
            .asDouble()).isEqualTo(150.0);
        assertThat(rowNode.has("sum_code_skippedNonNumeric")).isTrue();
        assertThat(rowNode.get("sum_code_skippedNonNumeric")
            .asLong()).isEqualTo(2L);
    }

    @SafeVarargs
    private JsonNode aggregate(long dataTableId, @Nullable String groupBy, Map<String, String>... aggregations)
        throws Exception {

        return jsonMapper.readTree(callAggregate(dataTableId, groupBy, aggregations));
    }

    private static Map<String, String> aggregation(String column, String function) {
        return Map.of("column", column, "fn", function);
    }

    @SafeVarargs
    private String callAggregate(long dataTableId, @Nullable String groupBy, Map<String, String>... aggregations) {
        Map<String, Object> input = new HashMap<>();

        input.put("aggregations", List.of(aggregations));
        input.put("dataTableId", String.valueOf(dataTableId));

        if (groupBy != null) {
            input.put("groupBy", groupBy);
        }

        AggregateDataTableToolCallback toolCallback = new AggregateDataTableToolCallback(workspaceDataTableFacade);

        return toolCallback.call(jsonMapper.writeValueAsString(input), toolContext());
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private void insertGeneratedRows(long dataTableId, int rowCount) {
        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(ENVIRONMENT_ID, dataTableId);

        jdbcTemplate.update(
            "INSERT INTO \"" + physicalName + "\" (amount) SELECT 1 FROM generate_series(1, ?)", rowCount);
    }

    @SafeVarargs
    private void insertRows(long dataTableId, Map<String, Object>... rowValues) {
        for (Map<String, Object> values : rowValues) {
            workspaceDataTableFacade.insertRow(dataTableId, values, ENVIRONMENT_ID);
        }
    }
}
