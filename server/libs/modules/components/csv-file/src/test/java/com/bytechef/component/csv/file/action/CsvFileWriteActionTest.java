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

package com.bytechef.component.csv.file.action;

import static com.bytechef.component.csv.file.constant.CsvFileConstants.FILENAME;
import static com.bytechef.component.csv.file.constant.CsvFileConstants.ROWS;
import static org.skyscreamer.jsonassert.JSONAssert.assertEquals;

import com.bytechef.component.csv.file.CsvFileComponentHandlerTest;
import com.bytechef.component.csv.file.util.ReadConfiguration;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.assertj.core.util.Files;
import org.json.JSONArray;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/**
 * @author Ivica Cardic
 */
class CsvFileWriteActionTest {

    private static final ActionContext context = Mockito.mock(ActionContext.class);

    @Disabled
    @Test
    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    void testPerformWriteCSV() throws IOException {
        String jsonContent = Files.contentOf(getFile("expected_output.json"), StandardCharsets.UTF_8);

        Parameters parameters = Mockito.mock(Parameters.class);

        CsvFileWriteAction.perform(
            getWriteParameters((List) new JSONArray(jsonContent).toList(), parameters), parameters, context);

        ArgumentCaptor<ByteArrayInputStream> inputStreamArgumentCaptor = ArgumentCaptor.forClass(
            ByteArrayInputStream.class);
        ArgumentCaptor<String> filenameArgumentCaptor = ArgumentCaptor.forClass(String.class);

        Mockito.verify(context)
            .file(
                file -> file.storeContent(filenameArgumentCaptor.capture(), inputStreamArgumentCaptor.capture()));

        assertEquals(new JSONArray(jsonContent), new JSONArray(
            read(inputStreamArgumentCaptor.getValue(), context)), true);
        Assertions.assertThat(filenameArgumentCaptor.getValue())
            .isEqualTo("file.csv");
    }

    @Test
    void testPerformWithSameFields() throws IOException {
        String content = perform(
            createRow("full name", "Ann, Lee", "age", 30, "active", true),
            createRow("full name", "Bob \"B\"", "age", 2.5, "active", false));

        Assertions.assertThat(content)
            .isEqualTo("\"full name\",age,active\n\"Ann, Lee\",30,true\n\"Bob \"\"B\"\"\",2.5,false\n");
    }

    @Test
    void testPerformWithDifferentFields() throws IOException {
        String content = perform(
            createRow("name", "Ann", "city", "Oslo"), createRow("city", "Rome", "age", 30),
            createRow("age", 40, "name", "Cid"));

        Assertions.assertThat(content)
            .isEqualTo("name,city,age\nAnn,Oslo,\n,Rome,30\nCid,,40\n");
    }

    @Test
    void testPerformWithDifferentFieldOrder() throws IOException {
        String content = perform(createRow("name", "Ann", "age", 30), createRow("age", 40, "name", "Bob"));

        Assertions.assertThat(content)
            .isEqualTo("name,age\nAnn,30\nBob,40\n");
    }

    @Test
    void testPerformWithNullValue() throws IOException {
        String content = perform(createRow("name", null, "age", 30), createRow("name", "Bob", "age", null));

        Assertions.assertThat(content)
            .isEqualTo("name,age\n,30\nBob,\n");
    }

    @Test
    void testPerformWithListValue() throws IOException {
        String content = perform(createRow("tags", List.of("a", "b"), "age", 30));

        Assertions.assertThat(content)
            .isEqualTo("tags,age\na;b,30\n");
    }

    @Test
    void testPerformWithEmptyFirstRow() throws IOException {
        String content = perform(createRow(), createRow("name", "Ann"));

        Assertions.assertThat(content)
            .isEqualTo("name\nAnn\n");
    }

    @Test
    void testPerformWithoutRows() throws IOException {
        Assertions.assertThat(perform())
            .isEmpty();
        Assertions.assertThat(perform(createRow()))
            .isEmpty();
    }

    private static Map<String, ?> createRow(Object... namesAndValues) {
        Map<String, Object> row = new LinkedHashMap<>();

        for (int i = 0; i < namesAndValues.length; i += 2) {
            row.put((String) namesAndValues[i], namesAndValues[i + 1]);
        }

        return row;
    }

    private File getFile(String fileName) {
        return new File(CsvFileComponentHandlerTest.class
            .getClassLoader()
            .getResource("dependencies/csv-file/" + fileName)
            .getFile());
    }

    private Parameters getWriteParameters(List<Map<?, ?>> items, Parameters parameters) {
        Mockito.when(
            parameters.getList(Mockito.eq(ROWS), Mockito.any(TypeReference.class),
                Mockito.eq(List.of())))
            .thenReturn(items);

        return parameters;
    }

    @SafeVarargs
    @SuppressWarnings("unchecked")
    private static String perform(Map<String, ?>... rows) throws IOException {
        ActionContext actionContext = Mockito.mock(ActionContext.class);
        Context.File file = Mockito.mock(Context.File.class);
        Parameters parameters = Mockito.mock(Parameters.class);
        StringBuilder content = new StringBuilder();

        Mockito.when(actionContext.file(Mockito.any()))
            .thenAnswer(invocation -> {
                Context.ContextFunction<Context.File, ?> function = invocation.getArgument(0);

                return function.apply(file);
            });
        Mockito.when(file.storeContent(Mockito.eq("rows.csv"), Mockito.any(InputStream.class)))
            .thenAnswer(invocation -> {
                InputStream inputStream = invocation.getArgument(1);

                content.append(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));

                return null;
            });
        Mockito.when(parameters.getList(Mockito.eq(ROWS), Mockito.any(TypeReference.class), Mockito.eq(List.of())))
            .thenReturn(Arrays.asList(rows));
        Mockito.when(parameters.getString(FILENAME, "file.csv"))
            .thenReturn("rows.csv");

        CsvFileWriteAction.perform(parameters, parameters, actionContext);

        Mockito.verify(file)
            .storeContent(Mockito.eq("rows.csv"), Mockito.any(InputStream.class));

        return content.toString();
    }

    private List<Map<String, String>> read(InputStream inputStream, Context context) throws IOException {
        return CsvFileReadAction.read(
            inputStream, new ReadConfiguration(",", null, true, true, 0, Integer.MAX_VALUE, false), context);
    }
}
