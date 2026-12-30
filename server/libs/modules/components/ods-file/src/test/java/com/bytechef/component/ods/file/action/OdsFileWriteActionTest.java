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

package com.bytechef.component.ods.file.action;

import static org.skyscreamer.jsonassert.JSONAssert.assertEquals;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.ods.file.OdsFileComponentHandlerTest;
import com.bytechef.component.ods.file.constant.OdsFileConstants;
import com.github.miachm.sods.Range;
import com.github.miachm.sods.Sheet;
import com.github.miachm.sods.SpreadSheet;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.assertj.core.util.Files;
import org.json.JSONArray;
import org.json.JSONException;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/**
 * @author Ivica Cardic
 */
public class OdsFileWriteActionTest {

    @Disabled
    @Test
    public void testPerformWriteODS() throws JSONException, IOException {
        ActionContext context = Mockito.mock(ActionContext.class);
        Parameters parameters = Mockito.mock(Parameters.class);

        String jsonContent = Files.contentOf(getFile("sample.json"), StandardCharsets.UTF_8);

        Parameters inputParameters = getWriteParameters(new JSONArray(jsonContent).toList(), parameters);

        OdsFileWriteAction.perform(inputParameters, parameters, context);

        ArgumentCaptor<ByteArrayInputStream> inputStreamArgumentCaptor = ArgumentCaptor.forClass(
            ByteArrayInputStream.class);
        ArgumentCaptor<String> filenameArgumentCaptor = ArgumentCaptor.forClass(String.class);

        Mockito.verify(context)
            .file(
                file1 -> file1.storeContent(filenameArgumentCaptor.capture(), inputStreamArgumentCaptor.capture()));

        assertEquals(
            new JSONArray(jsonContent), new JSONArray(read(inputStreamArgumentCaptor.getValue())), true);
        Assertions.assertThat(filenameArgumentCaptor.getValue())
            .isEqualTo("file.ods");
    }

    @Test
    public void testPerformWithSameFields() throws IOException {
        List<List<Object>> cells = perform(
            createRow("name", "Ann", "age", 30, "active", true), createRow("name", "Bob", "age", 40, "active", false));

        Assertions.assertThat(cells)
            .containsExactly(
                List.of("name", "age", "active"), List.of("Ann", 30.0, true), List.of("Bob", 40.0, false));
    }

    @Test
    public void testPerformWithDifferentFields() throws IOException {
        List<List<Object>> cells = perform(
            createRow("name", "Ann", "city", "Oslo"), createRow("city", "Rome", "age", 30),
            createRow("age", 40, "name", "Cid"));

        Assertions.assertThat(cells)
            .containsExactly(
                List.of("name", "city", "age"), Arrays.asList("Ann", "Oslo", null), Arrays.asList(null, "Rome", 30.0),
                Arrays.asList("Cid", null, 40.0));
    }

    @Test
    public void testPerformWithNullValue() throws IOException {
        List<List<Object>> cells = perform(createRow("name", null, "age", 30), createRow("name", "Bob", "age", null));

        Assertions.assertThat(cells)
            .containsExactly(List.of("name", "age"), Arrays.asList(null, 30.0), Arrays.asList("Bob", null));
    }

    @Test
    public void testPerformWithEmptyFirstRow() throws IOException {
        List<List<Object>> cells = perform(createRow(), createRow("name", "Ann"));

        Assertions.assertThat(cells)
            .containsExactly(List.of("name"), Arrays.asList((Object) null), List.of("Ann"));
    }

    private static Map<String, ?> createRow(Object... namesAndValues) {
        Map<String, Object> row = new LinkedHashMap<>();

        for (int i = 0; i < namesAndValues.length; i += 2) {
            row.put((String) namesAndValues[i], namesAndValues[i + 1]);
        }

        return row;
    }

    private File getFile(String filename) {
        return new File(OdsFileComponentHandlerTest.class
            .getClassLoader()
            .getResource("dependencies/ods-file/" + filename)
            .getFile());
    }

    private Parameters getWriteParameters(List<?> items, Parameters inputParameters) {
        Mockito.when(inputParameters.getString(Mockito.eq(OdsFileConstants.FILENAME), Mockito.eq("file.ods")))
            .thenReturn("file.ods");
        Mockito.when(inputParameters.getList(
            Mockito.eq(OdsFileConstants.ROWS), Mockito.any(TypeReference.class), Mockito.eq(List.of())))
            .thenReturn(items);
        Mockito.when(inputParameters.getString(Mockito.eq(OdsFileConstants.SHEET_NAME), Mockito.eq("Sheet")))
            .thenReturn("Sheet");

        return inputParameters;
    }

    @SafeVarargs
    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    private static List<List<Object>> perform(Map<String, ?>... rows) throws IOException {
        ActionContext context = Mockito.mock(ActionContext.class);
        Context.File file = Mockito.mock(Context.File.class);
        Parameters parameters = Mockito.mock(Parameters.class);
        List<InputStream> inputStreams = new ArrayList<>();

        Mockito.when(context.file(Mockito.any()))
            .thenAnswer(invocation -> {
                Context.ContextFunction<Context.File, ?> function = invocation.getArgument(0);

                return function.apply(file);
            });
        Mockito.when(file.storeContent(Mockito.eq("rows.ods"), Mockito.any(InputStream.class)))
            .thenAnswer(invocation -> {
                inputStreams.add(invocation.getArgument(1));

                return null;
            });
        Mockito.when(parameters.getString(Mockito.eq(OdsFileConstants.FILENAME), Mockito.anyString()))
            .thenReturn("rows.ods");
        Mockito.when(parameters.getList(OdsFileConstants.ROWS, List.of()))
            .thenReturn((List) Arrays.asList(rows));
        Mockito.when(parameters.getString(OdsFileConstants.SHEET_NAME, "Sheet"))
            .thenReturn("People");

        OdsFileWriteAction.perform(parameters, parameters, context);

        return readCells(inputStreams.getFirst());
    }

    private static List<List<Object>> readCells(InputStream inputStream) throws IOException {
        SpreadSheet spreadSheet = new SpreadSheet(inputStream);

        Sheet sheet = spreadSheet.getSheet("People");

        Range range = sheet.getDataRange();

        List<List<Object>> cells = new ArrayList<>();

        for (Object[] values : range.getValues()) {
            cells.add(Arrays.asList(values));
        }

        return cells;
    }

    private static List<Map<String, ?>> read(InputStream inputStream) throws IOException {
        return OdsFileReadAction.read(
            inputStream,
            new OdsFileReadAction.ReadConfiguration(true, true, 0, Integer.MAX_VALUE, false, "Sheet"));
    }
}
