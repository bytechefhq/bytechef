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

package com.bytechef.component.json.file.datastream;

import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.json.file.constant.JsonFileConstants.FILE_ENTRY;
import static com.bytechef.component.json.file.constant.JsonFileConstants.FILE_TYPE;
import static com.bytechef.component.json.file.constant.JsonFileConstants.PATH;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.datastream.ExecutionContext;
import com.bytechef.component.definition.datastream.FieldDefinition;
import com.bytechef.component.definition.datastream.ItemWriter;
import com.bytechef.component.json.file.constant.FileType;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * @author Ivica Cardic
 */
public class JsonFileItemWriter implements ItemWriter {

    public static final ModifiableClusterElementDefinition<JsonFileItemWriter> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<JsonFileItemWriter>clusterElement("writer")
            .title("Write JSON file rows")
            .description("Writes a list of rows to a JSON file.")
            .type(DESTINATION)
            .object(JsonFileItemWriter.class)
            .properties(
                string(FILE_TYPE)
                    .label("File Type")
                    .description("The file type to choose.")
                    .options(
                        option("JSON", FileType.JSON.name()),
                        option("JSON Line", FileType.JSONL.name()))
                    .defaultValue(FileType.JSON.name())
                    .required(true),
                fileEntry(FILE_ENTRY)
                    .label("File Entry")
                    .description("The object property which contains a reference to the JSON file to write to.")
                    .required(true),
                string(PATH)
                    .label("Path")
                    .description(
                        "The path where the array should be placed e.g 'data'. Leave blank to use the top level.")
                    .required(false));

    private static final int BUFFER_SIZE = 8192;
    private static final char BYTE_ORDER_MARK = '\uFEFF';

    private BufferedWriter bufferedWriter;
    private Context context;
    private FileType fileType;
    private boolean firstItemWritten;
    private boolean lineBreakMissing;
    private String path;

    @Override
    public void close() {
        if (bufferedWriter == null) {
            return;
        }

        try (BufferedWriter openBufferedWriter = bufferedWriter) {
            bufferedWriter = null;

            if (fileType == FileType.JSON) {
                openBufferedWriter.write(path == null || path.isEmpty() ? "]" : "]}");
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to save the JSON file", exception);
        }
    }

    @Override
    public void open(
        Parameters inputParameters, Parameters connectionParameters, Context context,
        ExecutionContext executionContext) {

        this.context = context;
        this.fileType = getFileType(inputParameters);
        this.path = inputParameters.getString(PATH);

        FileEntry fileEntry = inputParameters.getRequiredFileEntry(FILE_ENTRY);

        boolean append = fileType == FileType.JSONL;

        this.firstItemWritten = false;
        this.lineBreakMissing = append && isLineBreakMissing(fileEntry, context);

        this.bufferedWriter = new BufferedWriter(
            new OutputStreamWriter(
                context.file(file -> file.getOutputStream(fileEntry, append)), StandardCharsets.UTF_8));

        if (fileType == FileType.JSON) {
            try {
                bufferedWriter.write(path == null || path.isEmpty() ? "[" : "{\"" + path + "\":[");
            } catch (IOException exception) {
                throw new UncheckedIOException("Failed to write to the JSON file", exception);
            }
        }
    }

    @Override
    public void write(List<? extends Map<String, Object>> items) throws IOException {
        if (items == null || items.isEmpty()) {
            return;
        }

        if (lineBreakMissing) {
            bufferedWriter.write("\n");

            lineBreakMissing = false;
        }

        for (Map<String, ?> item : items) {
            String jsonItem = context.json(json -> json.write(item));

            if (fileType == FileType.JSONL) {
                bufferedWriter.write(jsonItem);
                bufferedWriter.newLine();
            } else {
                if (firstItemWritten) {
                    bufferedWriter.write(",");
                }

                bufferedWriter.write(jsonItem);

                firstItemWritten = true;
            }
        }

        bufferedWriter.flush();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<FieldDefinition> getFields(
        Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context) {

        FileEntry fileEntry = inputParameters.getRequiredFileEntry(FILE_ENTRY);

        if (context.file(file -> file.getContentLength(fileEntry)) == 0) {
            return List.of();
        }

        FileType fileType = getFileType(inputParameters);
        Map<String, Object> firstItem = null;

        try (InputStream inputStream = context.file(file -> file.getInputStream(fileEntry))) {
            if (fileType == FileType.JSONL) {
                try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {

                    String firstLine = reader.readLine();

                    if (firstLine != null && !firstLine.isEmpty()) {
                        firstItem = (Map<String, Object>) context.json(json -> json.read(firstLine));
                    }
                }
            } else {
                String path = inputParameters.getString(PATH);

                if (path == null || path.isEmpty()) {
                    try (Stream<Map<String, ?>> stream = context.json(json -> json.stream(inputStream))) {
                        firstItem = (Map<String, Object>) stream.findFirst()
                            .orElse(null);
                    }
                } else {
                    List<Map<String, ?>> items =
                        (List<Map<String, ?>>) context.json(json -> json.read(inputStream, path));

                    if (items != null && !items.isEmpty()) {
                        firstItem = (Map<String, Object>) items.getFirst();
                    }
                }
            }
        } catch (IOException exception) {
            throw new RuntimeException("Failed to read JSON file for field discovery", exception);
        }

        if (firstItem == null) {
            return List.of();
        }

        Map<String, Object> itemToFlatten = firstItem;

        Map<String, Object> flattenedItem = context.nested(nested -> nested.flatten(itemToFlatten));

        return flattenedItem.entrySet()
            .stream()
            .map(entry -> {
                Object value = entry.getValue();

                return new FieldDefinition(
                    entry.getKey(), entry.getKey(), value != null ? value.getClass() : String.class);
            })
            .toList();
    }

    private FileType getFileType(Parameters inputParameters) {
        String fileType = inputParameters.getString(FILE_TYPE, FileType.JSON.name());

        return FileType.valueOf(fileType.toUpperCase());
    }

    private static boolean isLineBreakMissing(FileEntry fileEntry, Context context) {
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(
                context.file(file -> file.getInputStream(fileEntry)), StandardCharsets.UTF_8))) {

            skipByteOrderMark(reader);

            char[] buffer = new char[BUFFER_SIZE];
            char lastCharacter = '\n';
            int length = reader.read(buffer);

            while (length != -1) {
                lastCharacter = buffer[length - 1];
                length = reader.read(buffer);
            }

            return lastCharacter != '\n' && lastCharacter != '\r';
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to read the end of the JSON file", exception);
        }
    }

    private static void skipByteOrderMark(BufferedReader reader) throws IOException {
        reader.mark(1);

        if (reader.read() != BYTE_ORDER_MARK) {
            reader.reset();
        }
    }
}
