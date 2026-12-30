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

package com.bytechef.component.xlsx.file.action;

import static com.bytechef.component.xlsx.file.constant.XlsxFileConstants.FILENAME;
import static com.bytechef.component.xlsx.file.constant.XlsxFileConstants.ROWS;
import static com.bytechef.component.xlsx.file.constant.XlsxFileConstants.SHEET_NAME;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.xlsx.file.XlsxFileComponentHandlerTest;
import com.bytechef.component.xlsx.file.action.XlsxFileReadAction.ReadConfiguration;
import com.bytechef.component.xlsx.file.constant.XlsxFileConstants;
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
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.assertj.core.api.AbstractStringAssert;
import org.assertj.core.api.Assertions;
import org.assertj.core.util.Files;
import org.json.JSONArray;
import org.json.JSONException;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.skyscreamer.jsonassert.JSONAssert;

/**
 * @author Ivica Cardic
 */
public class XlsxFileWriteActionTest {

    @Disabled
    @Test
    public void testPerformWriteXLSX() throws IOException, JSONException {
        ActionContext context = Mockito.mock(ActionContext.class);
        String jsonContent = Files.contentOf(getFile("sample.json"), StandardCharsets.UTF_8);
        Parameters parameters = Mockito.mock(Parameters.class);

        Parameters inputParameters = getWriteParameters(new JSONArray(jsonContent).toList(), parameters);

        XlsxFileWriteAction.perform(inputParameters, inputParameters, context);

        ArgumentCaptor<ByteArrayInputStream> inputStreamArgumentCaptor = ArgumentCaptor.forClass(
            ByteArrayInputStream.class);
        ArgumentCaptor<String> filenameArgumentCaptor = ArgumentCaptor.forClass(String.class);

        Mockito.verify(context)
            .file(
                file1 -> file1.storeContent(filenameArgumentCaptor.capture(), inputStreamArgumentCaptor.capture()));

        JSONAssert.assertEquals(
            new JSONArray(jsonContent), new JSONArray(read(inputStreamArgumentCaptor.getValue(), context)), true);
        getEqualTo(filenameArgumentCaptor);
    }

    private static AbstractStringAssert<?> getEqualTo(ArgumentCaptor<String> filenameArgumentCaptor) {
        return Assertions.assertThat(filenameArgumentCaptor.getValue())
            .isEqualTo("file.xlsx");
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
        return new File(XlsxFileComponentHandlerTest.class
            .getClassLoader()
            .getResource("dependencies/xlsx-file/" + filename)
            .getFile());
    }

    private <T> Parameters getWriteParameters(List<T> items, Parameters parameters) {
        Mockito.when(parameters.getString(Mockito.eq(FILENAME), Mockito.anyString()))
            .thenReturn("file.xlsx");
        Mockito.when(
            parameters.getList(Mockito.eq(ROWS), Mockito.<TypeReference<T>>any(), Mockito.eq(List.of())))
            .thenReturn(items);
        Mockito.when(parameters.getString(Mockito.eq(SHEET_NAME), Mockito.eq("Sheet")))
            .thenReturn("Sheet");

        return parameters;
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
        Mockito.when(file.storeContent(Mockito.eq("rows.xlsx"), Mockito.any(InputStream.class)))
            .thenAnswer(invocation -> {
                inputStreams.add(invocation.getArgument(1));

                return null;
            });
        Mockito.when(parameters.getString(Mockito.eq(FILENAME), Mockito.anyString()))
            .thenReturn("rows.xlsx");
        Mockito.when(parameters.getList(ROWS, List.of()))
            .thenReturn((List) Arrays.asList(rows));
        Mockito.when(parameters.getString(SHEET_NAME, "Sheet"))
            .thenReturn("People");

        XlsxFileWriteAction.perform(parameters, parameters, context);

        return readCells(inputStreams.getFirst());
    }

    private static List<List<Object>> readCells(InputStream inputStream) throws IOException {
        List<List<Object>> cells = new ArrayList<>();

        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheet("People");

            Row headerRow = sheet.getRow(0);

            for (int i = 0; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                List<Object> values = new ArrayList<>();

                for (int j = 0; j < headerRow.getLastCellNum(); j++) {
                    values.add(readCell(row.getCell(j, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK)));
                }

                Assertions.assertThat((int) row.getLastCellNum())
                    .isEqualTo(headerRow.getLastCellNum());

                cells.add(values);
            }
        }

        return cells;
    }

    private static Object readCell(Cell cell) {
        return switch (cell.getCellType()) {
            case BLANK -> null;
            case BOOLEAN -> cell.getBooleanCellValue();
            case NUMERIC -> cell.getNumericCellValue();
            default -> cell.getStringCellValue();
        };
    }

    private static List<Map<String, ?>> read(InputStream inputStream, Context context) throws IOException {
        return XlsxFileReadAction.read(
            XlsxFileConstants.FileFormat.XLSX, inputStream,
            new ReadConfiguration(true, true, 0, Integer.MAX_VALUE, false, "Sheet"), context);
    }
}
