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

import com.bytechef.component.csv.file.util.CsvFileWriteUtils;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.datastream.ExecutionContext;
import com.bytechef.component.definition.datastream.FieldDefinition;
import com.bytechef.component.definition.datastream.ItemWriter;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SequenceWriter;
import com.fasterxml.jackson.dataformat.csv.CsvSchema;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    private BufferedWriter bufferedWriter;
    private CsvSchema csvSchema;
    private List<String> headerNames;
    private boolean lineBreakMissing;
    private SequenceWriter sequenceWriter;

    @Override
    public void close() {
        if (bufferedWriter == null) {
            return;
        }

        BufferedWriter openBufferedWriter = bufferedWriter;

        bufferedWriter = null;
        sequenceWriter = null;

        try {
            openBufferedWriter.close();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to save the CSV file", e);
        }
    }

    @Override
    public void open(
        Parameters inputParameters, Parameters connectionParameters, Context context,
        ExecutionContext executionContext) {

        FileEntry fileEntry = inputParameters.getRequiredFileEntry(FILE_ENTRY);

        csvSchema = null;
        headerNames = CsvFileWriteUtils.getHeaderNames(fileEntry, context);
        lineBreakMissing = CsvFileWriteUtils.isLineBreakMissing(fileEntry, context);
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
                csvSchema = CsvFileWriteUtils.getCsvSchema(row.keySet(), headerNames);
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

        List<String> headerNames = CsvFileWriteUtils.getHeaderNames(fileEntry, context);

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
}
