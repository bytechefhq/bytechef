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

package com.bytechef.cli.core.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Renders command results either as pretty-printed JSON or as an aligned text table.
 *
 * @author Ivica Cardic
 */
public class OutputRenderer {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
        .registerModule(new JavaTimeModule())
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        .enable(SerializationFeature.INDENT_OUTPUT);

    private final PrintStream printStream;

    public OutputRenderer(OutputStream outputStream) {
        this.printStream = new PrintStream(outputStream, true, StandardCharsets.UTF_8);
    }

    /**
     * Renders {@code value} as JSON, or as a table when {@code output} is {@code "table"}. Table rendering works on any
     * list-shaped result (a JSON array, or a paged object with a {@code content} array); anything else falls back to
     * JSON.
     */
    public void render(Object value, String output) {
        if ("table".equalsIgnoreCase(output)) {
            renderTableFromValue(value);
        } else {
            renderJson(value);
        }
    }

    public void renderJson(Object value) {
        try {
            printStream.println(OBJECT_MAPPER.writeValueAsString(value));
        } catch (Exception exception) {
            throw new RuntimeException("Failed to render JSON: " + exception.getMessage(), exception);
        }
    }

    private void renderTableFromValue(Object value) {
        JsonNode node = OBJECT_MAPPER.valueToTree(value);

        JsonNode rowsNode = null;
        JsonNode contentNode = node.get("content");

        if (node.isArray()) {
            rowsNode = node;
        } else if (contentNode != null && contentNode.isArray()) {
            rowsNode = contentNode;
        }

        if (rowsNode == null) {
            renderJson(value);

            return;
        }

        if (rowsNode.isEmpty()) {
            message("(no results)");

            return;
        }

        Set<String> columns = new LinkedHashSet<>();

        for (JsonNode row : rowsNode) {
            if (row.isObject()) {
                Iterator<String> fieldNames = row.fieldNames();

                while (fieldNames.hasNext()) {
                    String field = fieldNames.next();
                    JsonNode fieldNode = row.get(field);

                    if (fieldNode.isValueNode()) {
                        columns.add(field);
                    }
                }
            }
        }

        if (columns.isEmpty()) {
            renderScalarTable(rowsNode);

            return;
        }

        List<String> headers = new ArrayList<>();

        for (String column : columns) {
            headers.add(column.toUpperCase(Locale.ROOT));
        }

        List<List<String>> tableRows = new ArrayList<>();

        for (JsonNode row : rowsNode) {
            List<String> cells = new ArrayList<>();

            for (String column : columns) {
                JsonNode cell = row.get(column);

                cells.add(cell == null || cell.isNull() ? "" : cell.asText());
            }

            tableRows.add(cells);
        }

        renderTable(headers, tableRows);
    }

    private void renderScalarTable(JsonNode rowsNode) {
        List<List<String>> tableRows = new ArrayList<>();

        for (JsonNode row : rowsNode) {
            tableRows.add(List.of(row.isNull() ? "" : row.asText()));
        }

        renderTable(List.of("VALUE"), tableRows);
    }

    public void renderTable(List<String> headers, List<List<String>> rows) {
        int[] widths = new int[headers.size()];

        for (int columnIndex = 0; columnIndex < headers.size(); columnIndex++) {
            String header = headers.get(columnIndex);

            widths[columnIndex] = header.length();
        }

        for (List<String> row : rows) {
            for (int columnIndex = 0; columnIndex < row.size(); columnIndex++) {
                String cell = row.get(columnIndex);

                widths[columnIndex] = Math.max(widths[columnIndex], cell.length());
            }
        }

        printStream.println(formatRow(headers, widths));

        for (List<String> row : rows) {
            printStream.println(formatRow(row, widths));
        }
    }

    public void message(String text) {
        printStream.println(text);
    }

    private static String formatRow(List<String> cells, int[] widths) {
        StringBuilder stringBuilder = new StringBuilder();

        for (int columnIndex = 0; columnIndex < cells.size(); columnIndex++) {
            if (columnIndex > 0) {
                stringBuilder.append("  ");
            }

            stringBuilder.append(String.format("%-" + widths[columnIndex] + "s", cells.get(columnIndex)));
        }

        return stringBuilder.toString();
    }
}
