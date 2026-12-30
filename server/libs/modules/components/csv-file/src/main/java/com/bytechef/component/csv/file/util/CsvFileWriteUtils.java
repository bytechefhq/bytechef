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

package com.bytechef.component.csv.file.util;

import static com.bytechef.component.csv.file.constant.CsvFileConstants.CSV_MAPPER;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.fasterxml.jackson.databind.MappingIterator;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SequenceWriter;
import com.fasterxml.jackson.dataformat.csv.CsvParser;
import com.fasterxml.jackson.dataformat.csv.CsvSchema;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @author Ivica Cardic
 */
public class CsvFileWriteUtils {

    private static final int BUFFER_SIZE = 8192;
    private static final char BYTE_ORDER_MARK = '\uFEFF';

    public static void checkFieldNames(Set<String> fieldNames, CsvSchema csvSchema) {
        List<String> unknownFieldNames = fieldNames.stream()
            .filter(fieldName -> csvSchema.column(fieldName) == null)
            .toList();

        if (!unknownFieldNames.isEmpty()) {
            throw new IllegalArgumentException(
                ("The CSV file has no column for the fields %s. The columns read from its first line are %s. The fields "
                    +
                    "of the rows must have the same names as these columns. A file without a header line needs as " +
                    "many fields as it has columns.")
                        .formatted(unknownFieldNames, csvSchema.getColumnNames()));
        }
    }

    public static CsvSchema getCsvSchema(Set<String> fieldNames, List<String> headerNames) {
        CsvSchema.Builder builder = CsvSchema.builder();

        if (headerNames.isEmpty()) {
            builder.addColumns(fieldNames, CsvSchema.ColumnType.STRING);
            builder.setUseHeader(true);
        } else if (fieldNames.size() == headerNames.size() && !hasSimilarName(fieldNames, headerNames)) {
            builder.addColumns(fieldNames, CsvSchema.ColumnType.STRING);
        } else {
            builder.addColumns(headerNames, CsvSchema.ColumnType.STRING);
        }

        return builder.build();
    }

    public static Set<String> getFieldNames(List<Map<String, ?>> rows) {
        Set<String> fieldNames = new LinkedHashSet<>();

        for (Map<String, ?> row : rows) {
            fieldNames.addAll(row.keySet());
        }

        return fieldNames;
    }

    public static List<String> getHeaderNames(FileEntry fileEntry, Context context) {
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

    public static boolean isLineBreakMissing(FileEntry fileEntry, Context context) {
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

    public static byte[] write(List<Map<String, ?>> rows, CsvSchema csvSchema) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        ObjectWriter objectWriter = CSV_MAPPER.writer(csvSchema);

        try (Writer writer = new OutputStreamWriter(byteArrayOutputStream, StandardCharsets.UTF_8);
            SequenceWriter sequenceWriter = objectWriter.writeValues(writer)) {

            for (Map<String, ?> row : rows) {
                sequenceWriter.write(row);
            }
        }

        return byteArrayOutputStream.toByteArray();
    }

    private static boolean hasSimilarName(Set<String> fieldNames, List<String> headerNames) {
        Set<String> simplifiedHeaderNames = headerNames.stream()
            .map(CsvFileWriteUtils::simplifyName)
            .collect(Collectors.toSet());

        return fieldNames.stream()
            .map(CsvFileWriteUtils::simplifyName)
            .anyMatch(simplifiedHeaderNames::contains);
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
