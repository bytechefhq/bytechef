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

import static com.bytechef.component.csv.file.constant.CsvFileConstants.DELIMITER;
import static com.bytechef.component.csv.file.constant.CsvFileConstants.ENCLOSING_CHARACTER;
import static com.bytechef.component.csv.file.constant.CsvFileConstants.FILE_ENTRY;
import static com.bytechef.component.csv.file.constant.CsvFileConstants.HEADER_ROW;
import static com.bytechef.component.csv.file.constant.CsvFileConstants.READ_AS_STRING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.datastream.ExecutionContext;
import com.bytechef.component.definition.datastream.FieldDefinition;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class CsvFileItemReaderTest {

    private CsvFileItemReader csvFileItemReader;
    private Parameters inputParameters;
    private Parameters connectionParameters;
    private ClusterElementContext context;
    private FileEntry mockFileEntry;

    @BeforeEach
    void setUp() {
        csvFileItemReader = new CsvFileItemReader();
        inputParameters = mock(Parameters.class);
        connectionParameters = mock(Parameters.class);
        context = mock(ClusterElementContext.class);
        mockFileEntry = mock(FileEntry.class);

        when(inputParameters.getRequiredFileEntry(FILE_ENTRY)).thenReturn(mockFileEntry);
    }

    @Test
    void testGetFieldsWithHeaderRow() {
        String csvContent = "name,email,age\nJohn,john@example.com,30\nJane,jane@example.com,25";

        setupMocks(csvContent, true, ",", "\"");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("name");
        assertThat(fields.get(0)
            .label()).isEqualTo("name");
        assertThat(fields.get(0)
            .type()).isEqualTo(String.class);
        assertThat(fields.get(1)
            .name()).isEqualTo("email");
        assertThat(fields.get(2)
            .name()).isEqualTo("age");
    }

    @Test
    void testGetFieldsWithoutHeaderRow() {
        String csvContent = "John,john@example.com,30\nJane,jane@example.com,25";

        setupMocks(csvContent, false, ",", "\"");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).isEmpty();
    }

    @Test
    void testGetFieldsWithEmptyFile() {
        String csvContent = "";

        setupMocks(csvContent, true, ",", "\"");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).isEmpty();
    }

    @Test
    void testGetFieldsWithSemicolonDelimiter() {
        String csvContent = "first_name;last_name;email\nJohn;Doe;john@example.com";

        setupMocks(csvContent, true, ";", "\"");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("first_name");
        assertThat(fields.get(1)
            .name()).isEqualTo("last_name");
        assertThat(fields.get(2)
            .name()).isEqualTo("email");
    }

    @Test
    void testGetFieldsWithTabDelimiter() {
        String csvContent = "id\tname\tvalue\n1\tTest\t100";

        setupMocks(csvContent, true, "\t", "\"");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("id");
        assertThat(fields.get(1)
            .name()).isEqualTo("name");
        assertThat(fields.get(2)
            .name()).isEqualTo("value");
    }

    @Test
    void testGetFieldsWithQuotedHeaders() {
        String csvContent = "\"first name\",\"last name\",\"email address\"\nJohn,Doe,john@example.com";

        setupMocks(csvContent, true, ",", "\"");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("first name");
        assertThat(fields.get(1)
            .name()).isEqualTo("last name");
        assertThat(fields.get(2)
            .name()).isEqualTo("email address");
    }

    @Test
    void testGetFieldsWithEmptyHeaderGeneratesColumnNames() {
        String csvContent = "name,,email\nJohn,value,john@example.com";

        setupMocks(csvContent, true, ",", "\"");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("name");
        assertThat(fields.get(1)
            .name()).isEqualTo("column_2");
        assertThat(fields.get(2)
            .name()).isEqualTo("email");
    }

    @Test
    void testGetFieldsWithSingleQuoteEnclosingCharacter() {
        String csvContent = "'first_name','last_name','email'\nJohn,Doe,john@example.com";

        setupMocks(csvContent, true, ",", "'");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("first_name");
        assertThat(fields.get(1)
            .name()).isEqualTo("last_name");
        assertThat(fields.get(2)
            .name()).isEqualTo("email");
    }

    @Test
    void testGetFieldsWithPipeDelimiter() {
        String csvContent = "id|name|status\n1|Test|active";

        setupMocks(csvContent, true, "|", "\"");

        List<FieldDefinition> fields = csvFileItemReader.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("id");
        assertThat(fields.get(1)
            .name()).isEqualTo("name");
        assertThat(fields.get(2)
            .name()).isEqualTo("status");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "id,name\n1,John\n2,Jane", "id,name\n1,John\n2,Jane\n", "id,name\n1,John\n2,Jane\n\n",
        "id,name\r\n1,John\r\n2,Jane\r\n\r\n"
    })
    void testReadReturnsEveryRowWithHeaderRow(String csvContent) throws Exception {
        setupMocks(csvContent, true, ",", "\"");

        assertThat(readAll()).containsExactly(Map.of("id", "1", "name", "John"), Map.of("id", "2", "name", "Jane"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "1,John\n2,Jane", "1,John\n2,Jane\n", "1,John\n2,Jane\n\n"
    })
    void testReadReturnsEveryRowWithoutHeaderRow(String csvContent) throws Exception {
        setupMocks(csvContent, false, ",", "\"");

        assertThat(readAll()).containsExactly(
            Map.of("column_1", "1", "column_2", "John"), Map.of("column_1", "2", "column_2", "Jane"));
    }

    @Test
    void testReadReturnsTheOnlyRow() throws Exception {
        setupMocks("id,name\n1,John", true, ",", "\"");

        assertThat(readAll()).containsExactly(Map.of("id", "1", "name", "John"));
    }

    @Test
    void testReadReturnsNothingForAFileWithoutRows() throws Exception {
        setupMocks("id,name\n", true, ",", "\"");

        assertThat(readAll()).isEmpty();
    }

    @Test
    void testReadReturnsNothingForAnEmptyFileWithoutHeaderRow() throws Exception {
        setupMocks("", false, ",", "\"");

        assertThat(readAll()).isEmpty();
    }

    @Test
    void testReadReturnsNullAgainAfterTheLastRow() throws Exception {
        setupMocks("id,name\n1,John\n2,Jane", true, ",", "\"");

        csvFileItemReader.open(inputParameters, connectionParameters, context, mock(ExecutionContext.class));

        csvFileItemReader.read();
        csvFileItemReader.read();

        assertThat(csvFileItemReader.read()).isNull();
        assertThat(csvFileItemReader.read()).isNull();

        csvFileItemReader.close();
    }

    private List<Map<String, Object>> readAll() throws Exception {
        when(inputParameters.getBoolean(READ_AS_STRING, false)).thenReturn(true);

        List<Map<String, Object>> rows = new ArrayList<>();

        csvFileItemReader.open(inputParameters, connectionParameters, context, mock(ExecutionContext.class));

        try {
            Map<String, Object> row = csvFileItemReader.read();

            while (row != null) {
                rows.add(row);

                row = csvFileItemReader.read();
            }
        } finally {
            csvFileItemReader.close();
        }

        return rows;
    }

    private void setupMocks(String csvContent, boolean headerRow, String delimiter, String enclosingChar) {
        when(inputParameters.getBoolean(HEADER_ROW, true)).thenReturn(headerRow);
        when(inputParameters.getString(DELIMITER, ",")).thenReturn(delimiter);
        when(inputParameters.getString(ENCLOSING_CHARACTER, "")).thenReturn(enclosingChar);

        ByteArrayInputStream inputStream = new ByteArrayInputStream(csvContent.getBytes(StandardCharsets.UTF_8));

        when(context.file(any())).thenAnswer(invocation -> {
            Context.ContextFunction<Context.File, ?> function = invocation.getArgument(0);
            Context.File mockFile = mock(Context.File.class);

            when(mockFile.getInputStream(any(FileEntry.class))).thenReturn(inputStream);

            return function.apply(mockFile);
        });
    }
}
