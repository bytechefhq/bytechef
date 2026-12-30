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

import static com.bytechef.component.json.file.constant.JsonFileConstants.FILE_ENTRY;
import static com.bytechef.component.json.file.constant.JsonFileConstants.FILE_TYPE;
import static com.bytechef.component.json.file.constant.JsonFileConstants.PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.datastream.FieldDefinition;
import com.bytechef.component.json.file.constant.FileType;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class JsonFileItemWriterTest {

    private JsonFileItemWriter jsonFileItemWriter;
    private Parameters inputParameters;
    private Parameters connectionParameters;
    private ClusterElementContext context;
    private FileEntry mockFileEntry;

    @BeforeEach
    void setUp() {
        jsonFileItemWriter = new JsonFileItemWriter();
        inputParameters = mock(Parameters.class);
        connectionParameters = mock(Parameters.class);
        context = mock(ClusterElementContext.class);
        mockFileEntry = mock(FileEntry.class);

        when(inputParameters.getRequiredFileEntry(FILE_ENTRY)).thenReturn(mockFileEntry);
    }

    @Test
    void testGetFieldsFromExistingJsonFile() {
        String jsonContent = "[{\"id\":1,\"name\":\"Test\",\"status\":\"active\"}]";

        setupMocks(jsonContent, FileType.JSON.name(), null, jsonContent.length());

        List<FieldDefinition> fields = jsonFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.stream()
            .map(FieldDefinition::name)
            .toList())
                .containsExactlyInAnyOrder("id", "name", "status");
    }

    @Test
    void testGetFieldsFromEmptyFile() {
        String jsonContent = "";

        setupMocks(jsonContent, FileType.JSON.name(), null, 0);

        List<FieldDefinition> fields = jsonFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).isEmpty();
    }

    @Test
    void testGetFieldsFromJsonlFile() {
        String jsonlContent = "{\"field1\":\"value1\",\"field2\":100}\n{\"field1\":\"value2\",\"field2\":200}";

        setupMocks(jsonlContent, FileType.JSONL.name(), null, jsonlContent.length());

        List<FieldDefinition> fields = jsonFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(2);
        assertThat(fields.stream()
            .map(FieldDefinition::name)
            .toList())
                .containsExactlyInAnyOrder("field1", "field2");
    }

    @Test
    void testGetFieldsFromNestedJsonFile() {
        String jsonContent = "[{\"user\":{\"firstName\":\"John\",\"lastName\":\"Doe\"},\"active\":true}]";

        setupMocks(jsonContent, FileType.JSON.name(), null, jsonContent.length());

        List<FieldDefinition> fields = jsonFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.stream()
            .map(FieldDefinition::name)
            .toList())
                .containsExactlyInAnyOrder("user.firstName", "user.lastName", "active");
    }

    @Test
    void testGetFieldsWithPath() {
        String jsonContent = "{\"records\":[{\"col1\":\"a\",\"col2\":\"b\"}]}";

        setupMocks(jsonContent, FileType.JSON.name(), "records", jsonContent.length());

        List<FieldDefinition> fields = jsonFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(2);
        assertThat(fields.stream()
            .map(FieldDefinition::name)
            .toList())
                .containsExactlyInAnyOrder("col1", "col2");
    }

    @Test
    void testGetFieldsInfersCorrectTypes() {
        String jsonContent = "[{\"text\":\"hello\",\"number\":42,\"flag\":false,\"decimal\":3.14}]";

        setupMocks(jsonContent, FileType.JSON.name(), null, jsonContent.length());

        List<FieldDefinition> fields = jsonFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(4);

        FieldDefinition textField = fields.stream()
            .filter(field -> "text".equals(field.name()))
            .findFirst()
            .orElseThrow();
        assertThat(textField.type()).isEqualTo(String.class);

        FieldDefinition numberField = fields.stream()
            .filter(field -> "number".equals(field.name()))
            .findFirst()
            .orElseThrow();
        assertThat(numberField.type()).isEqualTo(Integer.class);

        FieldDefinition flagField = fields.stream()
            .filter(field -> "flag".equals(field.name()))
            .findFirst()
            .orElseThrow();
        assertThat(flagField.type()).isEqualTo(Boolean.class);

        FieldDefinition decimalField = fields.stream()
            .filter(field -> "decimal".equals(field.name()))
            .findFirst()
            .orElseThrow();
        assertThat(decimalField.type()).isEqualTo(Double.class);
    }

    @Test
    void testGetFieldsFromEmptyJsonArray() {
        String jsonContent = "[]";

        setupMocks(jsonContent, FileType.JSON.name(), null, jsonContent.length());

        List<FieldDefinition> fields = jsonFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).isEmpty();
    }

    @Test
    void testWriteJsonReplacesExistingFileContent() throws Exception {
        ByteArrayOutputStream existingContentOutputStream = new ByteArrayOutputStream();

        existingContentOutputStream.write("[]\n".getBytes(StandardCharsets.UTF_8));

        setupWriteMocks(FileType.JSON.name(), existingContentOutputStream);

        jsonFileItemWriter.open(inputParameters, connectionParameters, context, null);
        jsonFileItemWriter.write(List.of(Map.of("id", 1), Map.of("id", 2)));
        jsonFileItemWriter.close();

        String content = writtenContent(existingContentOutputStream);

        assertThat(parseJsonArray(content))
            .as("file content was: %s", content)
            .containsExactly(Map.of("id", 1), Map.of("id", 2));
    }

    @Test
    void testWriteJsonlAppendsToExistingFileContent() throws Exception {
        ByteArrayOutputStream existingContentOutputStream = new ByteArrayOutputStream();

        existingContentOutputStream.write("{\"id\":0}\n".getBytes(StandardCharsets.UTF_8));

        setupWriteMocks(FileType.JSONL.name(), existingContentOutputStream);

        jsonFileItemWriter.open(inputParameters, connectionParameters, context, null);
        jsonFileItemWriter.write(List.of(Map.of("id", 1)));
        jsonFileItemWriter.close();

        assertThat(writtenContent(existingContentOutputStream)).isEqualTo("{\"id\":0}\n{\"id\":1}\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"id\":0}", "\uFEFF{\"id\":0}", "{\"id\":0}\r\n{\"id\":0}", "{\"name\":\"\u017d\"}"
    })
    void testWriteJsonlStartsANewLineWhenTheLastLineIsNotEnded(String content) throws Exception {
        assertThat(writeJsonl(content)).isEqualTo(content + "\n{\"id\":1}\n{\"id\":2}\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "{\"id\":0}\n", "{\"id\":0}\r\n", "\n", "\uFEFF", "\uFEFF{\"id\":0}\n"
    })
    void testWriteJsonlAddsNoEmptyLineWhenTheLastLineIsEnded(String content) throws Exception {
        assertThat(writeJsonl(content)).isEqualTo(content + "{\"id\":1}\n{\"id\":2}\n");
    }

    @Test
    void testWriteJsonlWithoutItemsLeavesTheFileUnchanged() throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        outputStream.write("{\"id\":0}".getBytes(StandardCharsets.UTF_8));

        setupWriteMocks(FileType.JSONL.name(), outputStream);

        jsonFileItemWriter.open(inputParameters, connectionParameters, context, null);
        jsonFileItemWriter.write(List.of());
        jsonFileItemWriter.close();

        assertThat(writtenContent(outputStream)).isEqualTo("{\"id\":0}");
    }

    @ParameterizedTest
    @EnumSource(FileType.class)
    void testCloseReportsThatTheFileIsNotSaved(FileType fileType) throws Exception {
        AtomicInteger closeCount = new AtomicInteger();
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream() {

            @Override
            public void close() throws IOException {
                closeCount.incrementAndGet();

                throw new IOException("Upload rejected");
            }
        };

        setupWriteMocks(fileType.name(), outputStream);

        jsonFileItemWriter.open(inputParameters, connectionParameters, context, null);
        jsonFileItemWriter.write(List.of(Map.of("id", 1)));

        assertThatThrownBy(() -> jsonFileItemWriter.close()).hasRootCauseMessage("Upload rejected");

        jsonFileItemWriter.close();

        assertThat(closeCount).hasValue(1);
    }

    @ParameterizedTest
    @EnumSource(FileType.class)
    void testWriteReportsThatItemsAreNotWritten(FileType fileType) {
        AtomicInteger closeCount = new AtomicInteger();
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream() {

            @Override
            public void close() {
                closeCount.incrementAndGet();
            }

            @Override
            public void flush() throws IOException {
                throw new IOException("No space left on device");
            }
        };

        setupWriteMocks(fileType.name(), outputStream);

        jsonFileItemWriter.open(inputParameters, connectionParameters, context, null);

        assertThatThrownBy(() -> jsonFileItemWriter.write(List.of(Map.of("id", 1))))
            .hasMessage("No space left on device");
        assertThatThrownBy(() -> jsonFileItemWriter.close()).hasRootCauseMessage("No space left on device");

        assertThat(closeCount).hasValue(1);
    }

    private String writeJsonl(String content) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        outputStream.write(content.getBytes(StandardCharsets.UTF_8));

        setupWriteMocks(FileType.JSONL.name(), outputStream);

        jsonFileItemWriter.open(inputParameters, connectionParameters, context, null);
        jsonFileItemWriter.write(List.of(Map.of("id", 1)));
        jsonFileItemWriter.write(List.of(Map.of("id", 2)));
        jsonFileItemWriter.close();

        return writtenContent(outputStream);
    }

    @SuppressWarnings("unchecked")
    private void setupWriteMocks(String fileType, ByteArrayOutputStream appendingOutputStream) {
        Context.File file = mock(Context.File.class);
        Context.Json json = mock(Context.Json.class);

        when(inputParameters.getString(FILE_TYPE, FileType.JSON.name())).thenReturn(fileType);
        when(inputParameters.getString(PATH)).thenReturn(null);
        when(file.getInputStream(any(FileEntry.class))).thenAnswer(
            invocation -> new ByteArrayInputStream(appendingOutputStream.toByteArray()));
        when(file.getOutputStream(any(FileEntry.class))).thenAnswer(invocation -> {
            appendingOutputStream.reset();

            return appendingOutputStream;
        });
        when(file.getOutputStream(any(FileEntry.class), eq(true))).thenReturn(appendingOutputStream);
        when(file.getOutputStream(any(FileEntry.class), eq(false))).thenAnswer(invocation -> {
            appendingOutputStream.reset();

            return appendingOutputStream;
        });
        when(json.write(any())).thenAnswer(
            invocation -> JsonMapper.builder()
                .build()
                .writeValueAsString(invocation.getArgument(0)));
        when(context.file(any())).thenAnswer(
            invocation -> ((Context.ContextFunction<Context.File, ?>) invocation.getArgument(0)).apply(file));
        when(context.json(any())).thenAnswer(
            invocation -> ((Context.ContextFunction<Context.Json, ?>) invocation.getArgument(0)).apply(json));
    }

    private String writtenContent(ByteArrayOutputStream outputStream) {
        return outputStream.toString(StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    private void setupMocks(String jsonContent, String fileType, String path, long contentLength) {
        when(inputParameters.getString(FILE_TYPE, FileType.JSON.name())).thenReturn(fileType);
        when(inputParameters.getString(PATH)).thenReturn(path);

        when(context.file(any())).thenAnswer(invocation -> {
            Context.ContextFunction<Context.File, ?> function = invocation.getArgument(0);
            Context.File mockFile = mock(Context.File.class);

            when(mockFile.getInputStream(any(FileEntry.class)))
                .thenReturn(new ByteArrayInputStream(jsonContent.getBytes(StandardCharsets.UTF_8)));
            when(mockFile.getContentLength(any(FileEntry.class))).thenReturn(contentLength);

            return function.apply(mockFile);
        });

        when(context.json(any())).thenAnswer(invocation -> {
            Context.ContextFunction<Context.Json, ?> function = invocation.getArgument(0);
            Context.Json mockJson = mock(Context.Json.class);

            when(mockJson.read(any(String.class))).thenAnswer(readInvocation -> {
                String content = readInvocation.getArgument(0);

                return parseJson(content);
            });

            when(mockJson.read(any(InputStream.class), any(String.class))).thenAnswer(readInvocation -> {
                String pathArg = readInvocation.getArgument(1);
                Map<String, Object> parsed = (Map<String, Object>) parseJson(jsonContent);

                return parsed.get(pathArg);
            });

            when(mockJson.stream(any(InputStream.class))).thenAnswer(streamInvocation -> {
                List<Map<String, ?>> items = (List<Map<String, ?>>) parseJson(jsonContent);

                return items != null ? items.stream() : Stream.empty();
            });

            return function.apply(mockJson);
        });

        when(context.nested(any())).thenAnswer(invocation -> {
            Context.ContextFunction<ClusterElementContext.Nested, ?> function = invocation.getArgument(0);
            ClusterElementContext.Nested mockNested = mock(ClusterElementContext.Nested.class);

            when(mockNested.flatten(any())).thenAnswer(flattenInvocation -> {
                Map<String, Object> map = flattenInvocation.getArgument(0);

                return flattenMap(map);
            });

            return function.apply(mockNested);
        });
    }

    private Map<String, Object> flattenMap(Map<String, Object> map) {
        Map<String, Object> result = new java.util.HashMap<>();

        flattenMapRecursive(map, "", result);

        return result;
    }

    @SuppressWarnings("unchecked")
    private void flattenMapRecursive(Map<String, Object> map, String prefix, Map<String, Object> result) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            Object value = entry.getValue();

            if (value instanceof Map) {
                flattenMapRecursive((Map<String, Object>) value, key, result);
            } else {
                result.put(key, value);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Object parseJson(String content) {
        if (content == null || content.isEmpty()) {
            return null;
        }

        content = content.trim();

        if (content.startsWith("[")) {
            return parseJsonArray(content);
        } else if (content.startsWith("{")) {
            return parseJsonObject(content);
        }

        return null;
    }

    private List<Map<String, Object>> parseJsonArray(String content) {
        try {
            return JsonMapper.builder()
                .build()
                .readValue(
                    content, new tools.jackson.core.type.TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception exception) {
            return List.of();
        }
    }

    private Map<String, Object> parseJsonObject(String content) {
        try {
            return JsonMapper.builder()
                .build()
                .readValue(
                    content, new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
        } catch (Exception exception) {
            return Map.of();
        }
    }
}
