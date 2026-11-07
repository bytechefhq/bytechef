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

import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class CreateDataTableFromCsvToolCallbackIntTest extends AbstractDataTableToolIntTest {

    @Test
    void testInfersIntegerNumberDateBooleanAndStringColumns() throws Exception {
        String csv = """
            id,name,age,score,active,joined
            1,Alice,30,9.5,true,2026-01-15
            2,Bob,28,7.2,false,2026-02-01
            3,Carol,35,8.1,yes,2025-12-20""";

        JsonNode resultNode = importCsv("contacts", csv);

        assertThat(resultNode.get("created")
            .asBoolean()).isTrue();
        assertThat(resultNode.get("rowCount")
            .asInt()).isEqualTo(3);

        DataTableInfo dataTableInfo = getTable("contacts");

        List<ColumnSpec> columnSpecs = dataTableInfo.columns();

        Map<String, ColumnType> columnTypesByName = columnSpecs.stream()
            .collect(Collectors.toMap(ColumnSpec::name, ColumnSpec::type));

        assertThat(columnTypesByName)
            .containsEntry("source_id", ColumnType.INTEGER)
            .containsEntry("name", ColumnType.STRING)
            .containsEntry("age", ColumnType.INTEGER)
            .containsEntry("score", ColumnType.NUMBER)
            .containsEntry("active", ColumnType.BOOLEAN)
            .containsEntry("joined", ColumnType.DATE);
        assertThat(dataTableInfo.description()).isEmpty();
        assertThat(listRows(dataTableInfo.id())).hasSize(3);
    }

    @Test
    void testRenamesHeadersThatCannotBeColumnNamesInTheSchemaTheRowsAndTheResult() throws Exception {
        JsonNode resultNode = importCsv("orders", "id,Order No.,Phone\n1,A-1,385911234567");

        DataTableInfo dataTableInfo = getTable("orders");

        assertThat(dataTableInfo.columns()).containsExactly(
            new ColumnSpec("source_id", ColumnType.INTEGER), new ColumnSpec("order_no", ColumnType.STRING),
            new ColumnSpec("phone", ColumnType.NUMBER));

        List<DataTableRow> dataTableRows = listRows(dataTableInfo.id());

        assertThat(dataTableRows).hasSize(1);

        DataTableRow dataTableRow = dataTableRows.getFirst();

        assertThat(normalize(dataTableRow.values())).isEqualTo(
            Map.of("source_id", 1, "order_no", "A-1", "phone", new BigDecimal("385911234567")));

        JsonNode columnNode = resultNode.at("/columns/1");

        assertThat(columnNode.get("name")
            .asString()).isEqualTo("order_no");
        assertThat(columnNode.get("header")
            .asString()).isEqualTo("Order No.");
    }

    @Test
    void testEmptyCellsDoNotForceColumnToString() throws Exception {
        String csv = """
            id,score
            1,9.5
            2,
            3,8.1""";

        importCsv("scores", csv);

        DataTableInfo dataTableInfo = getTable("scores");

        assertThat(dataTableInfo.columns()).contains(new ColumnSpec("score", ColumnType.NUMBER));
    }

    @Test
    void testQuotedCommasAndEmbeddedNewlinesParseCorrectly() throws Exception {
        importCsv("contacts", "name,note\n\"Doe, John\",\"says \"\"hi\"\"\"\n\"Smith, Jane\",\"line1\nline2\"");

        DataTableInfo dataTableInfo = getTable("contacts");

        assertThat(listRows(dataTableInfo.id()))
            .extracting(DataTableRow::values)
            .containsExactly(
                Map.of("name", "Doe, John", "note", "says \"hi\""),
                Map.of("name", "Smith, Jane", "note", "line1\nline2"));
    }

    @Test
    void testCoercesValuesByInferredType() throws Exception {
        importCsv("typed", "id,name,score,joined\n1,Alice,9.5,2026-01-15");

        DataTableInfo dataTableInfo = getTable("typed");

        List<DataTableRow> dataTableRows = listRows(dataTableInfo.id());

        DataTableRow dataTableRow = dataTableRows.getFirst();

        Map<String, @Nullable Object> values = normalize(dataTableRow.values());

        assertThat(values.get("source_id")).isEqualTo(1);
        assertThat(values.get("name")).isEqualTo("Alice");
        assertThat(values.get("score")).isEqualTo(new BigDecimal("9.5"));
        assertThat(values.get("joined")).isEqualTo(LocalDate.parse("2026-01-15"));
    }

    @Test
    void testKeepsNumbersExactlyAsTheyAreInTheCsv() throws Exception {
        assertThat(importSingleColumn("amount", "9007199254740993", "12.50", "-.5"))
            .isEqualTo(
                new ImportedColumn(
                    ColumnType.NUMBER,
                    Arrays.asList(new BigDecimal("9007199254740993"), new BigDecimal("12.5"), new BigDecimal("-.5"))));
    }

    @Test
    void testKeepsValuesWithLeadingZerosAsText() throws Exception {
        assertThat(importSingleColumn("zip", "10000", "00123"))
            .isEqualTo(new ImportedColumn(ColumnType.STRING, Arrays.asList("10000", "00123")));
    }

    @Test
    void testKeepsValuesANumberColumnCannotStoreAsText() throws Exception {
        String tooLong = "1".repeat(30);

        assertThat(importSingleColumn("code", "1", tooLong))
            .isEqualTo(new ImportedColumn(ColumnType.STRING, Arrays.asList("1", tooLong)));

        for (String value : List.of("0.1234567891", "NaN", "+38591", "1e2147483647", "1e-999999999")) {
            assertThat(importSingleColumn("code", "1", value))
                .isEqualTo(new ImportedColumn(ColumnType.STRING, Arrays.asList("1", value)));
        }
    }

    @Test
    void testAcceptsNumbersWithUpToNineSignificantDecimals() throws Exception {
        assertThat(importSingleColumn("rate", "0.123456789", "1.50000000000"))
            .isEqualTo(
                new ImportedColumn(
                    ColumnType.NUMBER, Arrays.asList(new BigDecimal("0.123456789"), new BigDecimal("1.5"))));
    }

    @Test
    void testKeepsTimesFinerThanMicrosecondsAsText() throws Exception {
        assertThat(importSingleColumn("at", "2026-01-15T10:00:00.123456"))
            .isEqualTo(
                new ImportedColumn(
                    ColumnType.DATE_TIME, Arrays.asList(LocalDateTime.parse("2026-01-15T10:00:00.123456"))));
        assertThat(importSingleColumn("at", "2026-01-15T10:00:00.123456789"))
            .isEqualTo(new ImportedColumn(ColumnType.STRING, Arrays.asList("2026-01-15T10:00:00.123456789")));
    }

    @Test
    void testInfersTheTypeFromEveryRow() throws Exception {
        List<String> cells = new ArrayList<>(Collections.nCopies(150, "1"));

        cells.add("n/a");

        ImportedColumn importedColumn = importSingleColumn("quantity", cells.toArray(String[]::new));

        assertThat(importedColumn.type()).isEqualTo(ColumnType.STRING);
        assertThat(importedColumn.values()).isEqualTo(cells);
    }

    @Test
    void testKeepsALastRowWithAnEmptyQuotedCell() throws Exception {
        assertThat(importSingleColumn("name", "Alice", "\"\""))
            .isEqualTo(new ImportedColumn(ColumnType.STRING, Arrays.asList("Alice", null)));
    }

    @Test
    void testIgnoresALineBreakAtTheEnd() throws Exception {
        assertThat(importSingleColumn("name", "Alice", "Bob\r\n"))
            .isEqualTo(new ImportedColumn(ColumnType.STRING, Arrays.asList("Alice", "Bob")));
    }

    @Test
    void testDropsTheCreatedTableWhenRowInsertFails() throws Exception {
        setMaxSizeBytes(1);

        JsonNode resultNode = importCsv("Orders", "id,name\n1,Alice");

        assertThat(resultNode.get("error")
            .asString()).contains("was dropped");
        assertThat(listTableNames()).isEmpty();
    }

    private DataTableInfo getTable(String name) {
        List<DataTableInfo> dataTableInfos = workspaceDataTableFacade.listTables(WORKSPACE_ID, ENVIRONMENT_ID);

        return dataTableInfos.stream()
            .filter(dataTableInfo -> name.equals(dataTableInfo.name()))
            .findFirst()
            .orElseThrow();
    }

    private JsonNode importCsv(String baseName, String csv) throws Exception {
        CreateDataTableFromCsvToolCallback toolCallback =
            new CreateDataTableFromCsvToolCallback(workspaceDataTableFacade);

        String input = jsonMapper.writeValueAsString(Map.of("baseName", baseName, "csvContent", csv));

        return jsonMapper.readTree(toolCallback.call(input, toolContext()));
    }

    private ImportedColumn importSingleColumn(String header, String... cells) throws Exception {
        List<DataTableInfo> existingDataTableInfos = workspaceDataTableFacade.listTables(WORKSPACE_ID, ENVIRONMENT_ID);

        for (DataTableInfo existingDataTableInfo : existingDataTableInfos) {
            workspaceDataTableFacade.dropTable(existingDataTableInfo.id(), ENVIRONMENT_ID);
        }

        importCsv("imported", header + "\n" + String.join("\n", cells));

        DataTableInfo dataTableInfo = getTable("imported");

        List<ColumnSpec> columnSpecs = dataTableInfo.columns();

        ColumnSpec columnSpec = columnSpecs.getFirst();

        List<@Nullable Object> values = new ArrayList<>();

        for (DataTableRow dataTableRow : listRows(dataTableInfo.id())) {
            Map<String, @Nullable Object> rowValues = normalize(dataTableRow.values());

            values.add(rowValues.get(columnSpec.name()));
        }

        return new ImportedColumn(columnSpec.type(), values);
    }

    private static Map<String, @Nullable Object> normalize(Map<String, Object> values) {
        Map<String, @Nullable Object> normalizedValues = new HashMap<>();

        for (Map.Entry<String, Object> entry : values.entrySet()) {
            normalizedValues.put(entry.getKey(), normalize(entry.getValue()));
        }

        return normalizedValues;
    }

    private static @Nullable Object normalize(@Nullable Object value) {
        if (value instanceof BigDecimal bigDecimal) {
            return bigDecimal.stripTrailingZeros();
        }

        if (value instanceof Timestamp timestamp) {
            return LocalDateTime.ofInstant(timestamp.toInstant(), ZoneOffset.UTC);
        }

        if (value instanceof Date date) {
            return date.toLocalDate();
        }

        return value;
    }

    private record ImportedColumn(ColumnType type, List<?> values) {
    }
}
