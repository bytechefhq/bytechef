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

import static com.bytechef.component.csv.file.constant.CsvFileConstants.FILE_ENTRY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.datastream.ExecutionContext;
import com.bytechef.component.definition.datastream.FieldDefinition;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class CsvFileItemWriterTest {

    private CsvFileItemWriter csvFileItemWriter;
    private Parameters inputParameters;
    private Parameters connectionParameters;
    private ClusterElementContext context;
    private FileEntry mockFileEntry;

    @BeforeEach
    void setUp() {
        csvFileItemWriter = new CsvFileItemWriter();
        inputParameters = mock(Parameters.class);
        connectionParameters = mock(Parameters.class);
        context = mock(ClusterElementContext.class);
        mockFileEntry = mock(FileEntry.class);

        when(inputParameters.getRequiredFileEntry(FILE_ENTRY)).thenReturn(mockFileEntry);
    }

    @Test
    void testGetFieldsFromExistingCsvFile() {
        String csvContent = "name,email,age\nJohn,john@example.com,30\nJane,jane@example.com,25";

        setupMocks(csvContent, csvContent.length());

        List<FieldDefinition> fields = csvFileItemWriter.getFields(inputParameters, connectionParameters, context);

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
    void testGetFieldsFromEmptyFile() {
        String csvContent = "";

        setupMocks(csvContent, 0);

        List<FieldDefinition> fields = csvFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).isEmpty();
    }

    @Test
    void testGetFieldsFromFileWithOnlyHeaderRow() {
        String csvContent = "id,status,value";

        setupMocks(csvContent, csvContent.length());

        List<FieldDefinition> fields = csvFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("id");
        assertThat(fields.get(1)
            .name()).isEqualTo("status");
        assertThat(fields.get(2)
            .name()).isEqualTo("value");
    }

    @Test
    void testGetFieldsStripsWhitespace() {
        String csvContent = "  first_name  ,  last_name  ,  email  \nJohn,Doe,john@example.com";

        setupMocks(csvContent, csvContent.length());

        List<FieldDefinition> fields = csvFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(3);
        assertThat(fields.get(0)
            .name()).isEqualTo("first_name");
        assertThat(fields.get(1)
            .name()).isEqualTo("last_name");
        assertThat(fields.get(2)
            .name()).isEqualTo("email");
    }

    @Test
    void testGetFieldsFromFileWithOnlyBlankLines() {
        String csvContent = "\n  \n";

        setupMocks(csvContent, csvContent.length());

        List<FieldDefinition> fields = csvFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).isEmpty();
    }

    @Test
    void testGetFieldsWithSingleColumn() {
        String csvContent = "id\n1\n2\n3";

        setupMocks(csvContent, csvContent.length());

        List<FieldDefinition> fields = csvFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).hasSize(1);
        assertThat(fields.get(0)
            .name()).isEqualTo("id");
    }

    @Test
    void testGetFieldsReadsQuotedHeader() {
        String csvContent = "\uFEFF\"full name\", \"city, country\",age\r\nJohn,\"Zagreb, Croatia\",30\r\n";

        setupMocks(csvContent, csvContent.length());

        List<FieldDefinition> fields = csvFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).extracting(FieldDefinition::name)
            .containsExactly("full name", "city, country", "age");
    }

    @Test
    void testWriteRowsWithTheSameFields() throws Exception {
        ByteArrayOutputStream file = createFile("");

        write(
            file, createRow("id", 1, "full name", "Smith, \"Jo\"", "note", "a\nb", "active", true, "city", ""),
            createRow("id", 2, "full name", " Ann ", "note", "#c", "active", false, "city", "Šibenik"));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo(
            """
                id,"full name",note,active,city
                1,"Smith, ""Jo""\","a
                b",true,
                2," Ann ","#c",false,Šibenik
                """);
    }

    @Test
    void testWritePutsEveryValueUnderItsHeader() throws Exception {
        ByteArrayOutputStream file = createFile("");

        write(file, createRow("name", "John", "age", 30), createRow("age", 25, "name", "Jane"));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name,age\nJohn,30\nJane,25\n");
    }

    @Test
    void testWriteLeavesMissingAndNullValuesEmpty() throws Exception {
        ByteArrayOutputStream file = createFile("");

        write(
            file, createRow("name", "John", "age", 30, "city", "Split"), createRow("name", "Jane", "city", "Zagreb"),
            createRow("age", 26), createRow("name", null, "age", 27, "city", null));

        assertThat(file.toString(StandardCharsets.UTF_8))
            .isEqualTo("name,age,city\nJohn,30,Split\nJane,,Zagreb\n,26,\n,27,\n");
    }

    @Test
    void testWriteKeepsListValueInItsCell() throws Exception {
        ByteArrayOutputStream file = createFile("");

        write(
            file, createRow("name", "John", "tags", List.of("a", "b"), "age", 30),
            createRow("name", "Jane", "tags", List.of(), "age", 25));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name,tags,age\nJohn,a;b,30\nJane,,25\n");
    }

    @Test
    void testWriteFailsWhenTheHeaderHasNoColumnForAField() throws Exception {
        ByteArrayOutputStream file = createFile("");

        assertThatThrownBy(
            () -> write(file, createRow("name", "John", "age", 30), createRow("name", "Jane", "city", "Zagreb")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("[city]")
                .hasMessageContaining("[name, age]");

        csvFileItemWriter.close();

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name,age\nJohn,30\n");
    }

    @Test
    void testWriteSkipsRowsWithoutFields() throws Exception {
        ByteArrayOutputStream file = createFile("");

        write(file, createRow(), createRow("name", "John", "age", 30), createRow(), createRow("age", 25));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name,age\nJohn,30\n,25\n");
    }

    @Test
    void testWriteWithoutRowsLeavesTheFileUnchanged() throws Exception {
        ByteArrayOutputStream emptyFile = createFile("");

        write(emptyFile);

        assertThat(emptyFile.toString(StandardCharsets.UTF_8)).isEmpty();

        ByteArrayOutputStream file = createFile("name,age\n");

        write(file);

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name,age\n");
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "name,age,city\n", "name,age,city\nAnn,40,Split\n", "\uFEFF\"name\", age ,\"city\"\r\nAnn,40,Split\r\n"
        })
    void testWriteFollowsTheHeaderOfAnExistingFile(String csvContent) throws Exception {
        ByteArrayOutputStream file = createFile(csvContent);

        write(file, createRow("age", 30, "name", "John"), createRow("city", "Zagreb", "name", "Jane"));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo(csvContent + "John,30,\nJane,,Zagreb\n");
    }

    @Test
    void testWriteAgainFollowsTheHeaderOfTheFirstWrite() throws Exception {
        ByteArrayOutputStream file = createFile("");

        write(file, createRow("name", "John", "age", 30));
        write(file, createRow("age", 25, "name", "Jane"), createRow("age", 26));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name,age\nJohn,30\nJane,25\n,26\n");
    }

    @Test
    void testWriteFailsWhenTheHeaderOfAnExistingFileHasNoColumnForAField() {
        assertThatThrownBy(() -> write(createFile("name,age\n"), createRow("name", "Jane", "city", "Zagreb")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("[city]")
            .hasMessageContaining("[name, age]");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "name,age\n", "city;country\n"
    })
    void testWriteFailsWhenTheColumnsOfAnExistingFileDoNotFit(String csvContent) {
        ByteArrayOutputStream file = createFile(csvContent);

        assertThatThrownBy(() -> write(file, createRow("city", "Zagreb", "country", "HR", "zip", 10000)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("[city, country, zip]");

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo(csvContent);
    }

    @Test
    void testWriteFailsWhenTheHeaderDiffersFromTheFieldsOnlyInCase() {
        ByteArrayOutputStream file = createFile("Name,Age\n");

        assertThatThrownBy(() -> write(file, createRow("age", 30, "name", "John")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("[age, name]")
            .hasMessageContaining("[Name, Age]");

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("Name,Age\n");
    }

    @Test
    void testWriteFailsWhenTheFieldsHaveTheQuotesOfTheHeader() {
        ByteArrayOutputStream file = createFile("\"full name\",\"city\"\n");

        assertThatThrownBy(() -> write(file, createRow("\"city\"", "Zagreb", "\"full name\"", "John")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("[\"city\", \"full name\"]")
            .hasMessageContaining("[full name, city]");

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("\"full name\",\"city\"\n");
    }

    @Test
    void testWriteFailsWhenOneHeaderNameDiffersFromAFieldOnlyInCase() {
        assertThatThrownBy(() -> write(createFile("Name,Town\n"), createRow("city", "Zagreb", " name ", "John")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("[Name, Town]");
    }

    @Test
    void testWriteAppendsToAnExistingFileWithoutHeader() throws Exception {
        ByteArrayOutputStream file = createFile("Ann,40\n");

        write(file, createRow("name", "John", "age", 30), createRow("age", 25, "name", "Jane"), createRow("age", 26));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("Ann,40\nJohn,30\nJane,25\n,26\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "name,age", "name,age\nAnn,40", "name,age\r\nAnn,40", "name,age\nŽ,\"č\"", "\uFEFFname,age", "Ann,40"
    })
    void testWriteStartsANewLineWhenTheLastLineIsNotEnded(String csvContent) throws Exception {
        ByteArrayOutputStream file = createFile(csvContent);

        write(file, createRow("name", "John", "age", 30), createRow("age", 25, "name", "Jane"), createRow("age", 26));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo(csvContent + "\nJohn,30\nJane,25\n,26\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "name,age\n", "name,age\r\n", "name,age\r", "name,age\nAnn,40\r\n"
    })
    void testWriteAddsNoEmptyLineWhenTheLastLineIsEnded(String csvContent) throws Exception {
        ByteArrayOutputStream file = createFile(csvContent);

        write(file, createRow("name", "John", "age", 30));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo(csvContent + "John,30\n");
    }

    @Test
    void testWriteStartsWithTheHeaderWhenTheFileHasOnlyAByteOrderMark() throws Exception {
        ByteArrayOutputStream file = createFile("\uFEFF");

        write(file, createRow("name", "John", "age", 30));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("\uFEFFname,age\nJohn,30\n");
    }

    @Test
    void testWriteLeavesAFileWithoutLastLineBreakUnchangedWhenNothingIsWritten() throws Exception {
        ByteArrayOutputStream file = createFile("name,age");

        write(file);
        write(file, createRow());

        assertThatThrownBy(() -> write(file, createRow("name", "Jane", "city", "Zagreb")))
            .isInstanceOf(IllegalArgumentException.class);

        csvFileItemWriter.close();

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name,age");
    }

    @Test
    void testGetFieldsSkipsBlankFirstLines() {
        String csvContent = "\n  \nname,age\nAnn,40\n";

        setupMocks(csvContent, csvContent.length());

        List<FieldDefinition> fields = csvFileItemWriter.getFields(inputParameters, connectionParameters, context);

        assertThat(fields).extracting(FieldDefinition::name)
            .containsExactly("name", "age");
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "\nname,age\nAnn,40\n", "\r\n\r\nname,age\r\nAnn,40\r\n", "  \nname,age\nAnn,40\n",
            "\uFEFF\nname,age\nAnn,40\n"
        })
    void testWriteFollowsTheHeaderAfterBlankFirstLines(String csvContent) throws Exception {
        ByteArrayOutputStream file = createFile(csvContent);

        write(file, createRow("age", 25, "name", "Jane"), createRow("age", 31));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo(csvContent + "Jane,25\n,31\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\n", "\n\n\n", "\r\n\r\n", "  \n \n"
    })
    void testWriteStartsWithTheHeaderWhenTheFileHasOnlyBlankLines(String csvContent) throws Exception {
        ByteArrayOutputStream file = createFile(csvContent);

        write(file, createRow("name", "Jane", "age", 25));

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo(csvContent + "name,age\nJane,25\n");
    }

    @Test
    void testCloseReportsThatTheFileIsNotSaved() {
        AtomicInteger closeCount = new AtomicInteger();
        ByteArrayOutputStream file = new ByteArrayOutputStream() {

            @Override
            public void close() throws IOException {
                closeCount.incrementAndGet();

                throw new IOException("Upload rejected");
            }
        };

        assertThatThrownBy(() -> write(file, createRow("name", "John"))).hasRootCauseMessage("Upload rejected");

        csvFileItemWriter.close();

        assertThat(closeCount).hasValue(1);
        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name\nJohn\n");
    }

    @Test
    void testCloseAfterAnErrorAddsNothingToTheFile() {
        ByteArrayOutputStream file = createFile("name,age\n");

        assertThatThrownBy(() -> write(file, createRow("name", "John"), createRow("name", Map.of("first", "Jane"))))
            .hasMessageContaining("nested Objects");

        csvFileItemWriter.close();

        assertThat(file.toString(StandardCharsets.UTF_8)).isEqualTo("name,age\nJohn,\n");
    }

    private static ByteArrayOutputStream createFile(String csvContent) {
        ByteArrayOutputStream file = new ByteArrayOutputStream();

        try {
            file.write(csvContent.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }

        return file;
    }

    private static Map<String, Object> createRow(Object... namesAndValues) {
        Map<String, Object> row = new LinkedHashMap<>();

        for (int i = 0; i < namesAndValues.length; i += 2) {
            row.put((String) namesAndValues[i], namesAndValues[i + 1]);
        }

        return row;
    }

    @SafeVarargs
    private void write(ByteArrayOutputStream file, Map<String, Object>... rows) throws Exception {
        doAnswer(invocation -> {
            Context.ContextFunction<Context.File, ?> function = invocation.getArgument(0);
            Context.File mockFile = mock(Context.File.class);

            when(mockFile.getInputStream(any(FileEntry.class))).thenReturn(
                new ByteArrayInputStream(file.toByteArray()));
            when(mockFile.getOutputStream(any(FileEntry.class))).thenAnswer(outputStreamInvocation -> {
                file.reset();

                return file;
            });
            when(mockFile.getOutputStream(any(FileEntry.class), eq(true))).thenReturn(file);
            when(mockFile.getContentLength(any(FileEntry.class))).thenReturn((file.size() + 2) / 3 * 4L);

            return function.apply(mockFile);
        }).when(context)
            .file(any());

        csvFileItemWriter.open(inputParameters, connectionParameters, context, mock(ExecutionContext.class));

        List<Map<String, Object>> rowList = Arrays.asList(rows);

        for (int i = 0; i < rowList.size(); i += 2) {
            csvFileItemWriter.write(rowList.subList(i, Math.min(i + 2, rowList.size())));
        }

        csvFileItemWriter.close();
    }

    private void setupMocks(String csvContent, long contentLength) {
        ByteArrayInputStream inputStream = new ByteArrayInputStream(csvContent.getBytes(StandardCharsets.UTF_8));

        when(context.file(any())).thenAnswer(invocation -> {
            Context.ContextFunction<Context.File, ?> function = invocation.getArgument(0);
            Context.File mockFile = mock(Context.File.class);

            when(mockFile.getInputStream(any(FileEntry.class))).thenReturn(inputStream);
            when(mockFile.getContentLength(any(FileEntry.class))).thenReturn(contentLength);

            return function.apply(mockFile);
        });
    }
}
