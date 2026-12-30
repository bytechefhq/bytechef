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

package com.bytechef.component.csv.file.datastream;

import static com.bytechef.component.csv.file.constant.CsvFileConstants.CSV_MAPPER;
import static com.bytechef.component.csv.file.constant.CsvFileConstants.FILE_ENTRY;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.datastream.ExecutionContext;
import com.bytechef.component.definition.datastream.FieldDefinition;
import com.bytechef.component.definition.datastream.ItemWriter;
import com.fasterxml.jackson.databind.MappingIterator;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SequenceWriter;
import com.fasterxml.jackson.dataformat.csv.CsvParser;
import com.fasterxml.jackson.dataformat.csv.CsvSchema;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @author Ivica Cardic
 */
public class CsvFileItemWriter implements ItemWriter {

    public static final ModifiableClusterElementDefinition<CsvFileItemWriter> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<CsvFileItemWriter>clusterElement("writer")
            .title("Write CSV file rows")
            .description("Writes a list of rows to a CSV file.")
            .type(DESTINATION)
            .object(CsvFileItemWriter.class)
            .properties(
                fileEntry(FILE_ENTRY)
                    .label("File Entry")
                    .description("The object property which contains a reference to the csv file to append to.")
                    .required(true));

    private static final int BUFFER_SIZE = 8192;
    private static final char BYTE_ORDER_MARK = '\uFEFF';

    private BufferedWriter bufferedWriter;
    private CsvSchema csvSchema;
    private List<String> headerNames;
    private boolean lineBreakMissing;
    private SequenceWriter sequenceWriter;

    @Override
    @SuppressWarnings("PMD.EmptyCatchBlock")
    public void close() {
        if (bufferedWriter != null) {
            try {
                bufferedWriter.close();
            } catch (Exception e) {
                // Ignore
            }
        }

        if (sequenceWriter != null) {
            try {
                sequenceWriter.close();
            } catch (Exception e) {
                // Ignore
            }
        }
    }

    @Override
    public void open(
        Parameters inputParameters, Parameters connectionParameters, Context context,
        ExecutionContext executionContext) {

        FileEntry fileEntry = inputParameters.getRequiredFileEntry(FILE_ENTRY);

        csvSchema = null;
        headerNames = getHeaderNames(fileEntry, context);
        lineBreakMissing = isLineBreakMissing(fileEntry, context);
        sequenceWriter = null;

        bufferedWriter = new BufferedWriter(
            new OutputStreamWriter(
                context.file(file -> file.getOutputStream(fileEntry, true)),
                StandardCharsets.UTF_8));
    }

    @Override
    public void write(List<? extends Map<String, Object>> items) throws Exception {
        for (Map<String, ?> row : items) {
            if (row.isEmpty()) {
                continue;
            }

            if (csvSchema == null) {
                csvSchema = getCsvSchema(row.keySet());
            }

            checkFieldNames(row.keySet());

            if (sequenceWriter == null) {
                if (lineBreakMissing) {
                    bufferedWriter.write("\n");
                }

                ObjectWriter writer = CSV_MAPPER.writer(csvSchema);

                sequenceWriter = writer.writeValues(bufferedWriter);
            }

            sequenceWriter.write(row);
        }
    }

    @Override
    public List<FieldDefinition> getFields(
        Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context) {

        FileEntry fileEntry = inputParameters.getRequiredFileEntry(FILE_ENTRY);

        List<String> headerNames = getHeaderNames(fileEntry, context);

        return headerNames.stream()
            .map(headerName -> new FieldDefinition(headerName, headerName, String.class))
            .toList();
    }

    private void checkFieldNames(Set<String> fieldNames) {
        List<String> unknownFieldNames = fieldNames.stream()
            .filter(fieldName -> csvSchema.column(fieldName) == null)
            .toList();

        if (!unknownFieldNames.isEmpty()) {
            throw new IllegalArgumentException(
                ("The CSV file has no column for the fields %s of a row, its columns are %s. Map the fields to these " +
                    "columns, or write to a file whose header has a column for every field.")
                        .formatted(unknownFieldNames, csvSchema.getColumnNames()));
        }
    }

    private CsvSchema getCsvSchema(Set<String> fieldNames) {
        CsvSchema.Builder builder = CsvSchema.builder();

        if (headerNames.isEmpty()) {
            builder.addColumns(fieldNames, CsvSchema.ColumnType.STRING);
            builder.setUseHeader(true);
        } else if (fieldNames.size() == headerNames.size() && !hasSimilarName(fieldNames)) {
            builder.addColumns(fieldNames, CsvSchema.ColumnType.STRING);
        } else {
            builder.addColumns(headerNames, CsvSchema.ColumnType.STRING);
        }

        return builder.build();
    }

    private static List<String> getHeaderNames(FileEntry fileEntry, Context context) {
        ObjectReader objectReader = CSV_MAPPER.readerFor(String[].class);

        objectReader = objectReader.withFeatures(
            CsvParser.Feature.SKIP_EMPTY_LINES, CsvParser.Feature.TRIM_SPACES, CsvParser.Feature.WRAP_AS_ARRAY);

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(
                context.file(file -> file.getInputStream(fileEntry)),
                StandardCharsets.UTF_8))) {

            skipByteOrderMark(reader);

            try (MappingIterator<String[]> iterator = objectReader.readValues(reader)) {
                if (!iterator.hasNext()) {
                    return List.of();
                }

                String[] names = iterator.next();

                if (names.length == 1 && names[0].isBlank()) {
                    return List.of();
                }

                return List.of(names);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to read CSV headers", e);
        }
    }

    private boolean hasSimilarName(Set<String> fieldNames) {
        Set<String> simplifiedHeaderNames = headerNames.stream()
            .map(CsvFileItemWriter::simplifyName)
            .collect(Collectors.toSet());

        return fieldNames.stream()
            .map(CsvFileItemWriter::simplifyName)
            .anyMatch(simplifiedHeaderNames::contains);
    }

    private static boolean isLineBreakMissing(FileEntry fileEntry, Context context) {
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(
                context.file(file -> file.getInputStream(fileEntry)),
                StandardCharsets.UTF_8))) {

            skipByteOrderMark(reader);

            char[] buffer = new char[BUFFER_SIZE];
            char lastCharacter = '\n';
            int length = reader.read(buffer);

            while (length != -1) {
                lastCharacter = buffer[length - 1];
                length = reader.read(buffer);
            }

            return lastCharacter != '\n' && lastCharacter != '\r';
        } catch (IOException e) {
            throw new RuntimeException("Failed to read the end of the CSV file", e);
        }
    }

    private static String simplifyName(String name) {
        String simplifiedName = name.strip();

        if (simplifiedName.length() > 1 && simplifiedName.startsWith("\"") && simplifiedName.endsWith("\"")) {
            simplifiedName = simplifiedName.substring(1, simplifiedName.length() - 1);
        }

        return simplifiedName.toLowerCase(Locale.ROOT);
    }

    private static void skipByteOrderMark(BufferedReader reader) throws IOException {
        reader.mark(1);

        if (reader.read() != BYTE_ORDER_MARK) {
            reader.reset();
        }
    }
}
