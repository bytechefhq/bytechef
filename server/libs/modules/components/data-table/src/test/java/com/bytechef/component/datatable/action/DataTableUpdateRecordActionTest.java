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

package com.bytechef.component.datatable.action;

import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ValueProperty;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class DataTableUpdateRecordActionTest extends AbstractDataTableActionTest {

    @SuppressWarnings("unchecked")
    private final ArgumentCaptor<Map<String, Object>> valuesArgumentCaptor = ArgumentCaptor.forClass(Map.class);

    @Test
    void testPerformEmitsFlatRow() throws Exception {
        when(dataTableRowFacade.updateRow(anyLong(), anyLong(), anyMap(), anyLong()))
            .thenReturn(new DataTableRow(7, Map.of("status", "BOT")));

        ModifiableActionDefinition actionDefinition = DataTableUpdateRecordAction.of(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);

        assertEquals(
            Map.of("id", 7L, "status", "BOT"),
            perform(
                actionDefinition,
                Map.of("table", "conversations", "id", 7, "values", Map.of("status", "BOT"))));
    }

    @Test
    void testFileColumnIsAFieldThatRemovesTheFile() throws Exception {
        stubColumns(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));

        List<? extends ValueProperty<?>> properties = getDynamicProperties(createActionDefinition(), "values");

        assertThat(properties).extracting(Property::getName)
            .containsExactly("title", "photo");
        assertThat(getProperty(properties, "photo")).isEqualTo(
            bool("photo").label("Remove the file from photo"));
    }

    @Test
    void testFieldsOfATableWithoutFileColumns() throws Exception {
        stubColumns(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("done", ColumnType.BOOLEAN));

        List<ValueProperty<?>> properties = List.copyOf(getDynamicProperties(createActionDefinition(), "values"));

        assertEquals(List.of(string("title"), bool("done")), properties);
    }

    @Test
    void testPerformRemovesOrKeepsTheFile() throws Exception {
        stubColumns(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("done", ColumnType.BOOLEAN),
            new ColumnSpec("photo", ColumnType.FILE));

        Map<String, Object> clearedValues = new HashMap<>();

        clearedValues.put("photo", null);

        assertEquals(clearedValues, performUpdate(Map.of("photo", true)));
        assertEquals(clearedValues, performUpdate(Map.of("photo", "true")));

        Map<String, Object> keptValues = Map.of("title", "Plum", "done", true);

        assertEquals(keptValues, performUpdate(Map.of("title", "Plum", "done", true, "photo", false)));
        assertEquals(keptValues, performUpdate(Map.of("title", "Plum", "done", true, "photo", "false")));
        assertEquals(keptValues, performUpdate(Map.of("title", "Plum", "done", true, "photo", "")));
        assertEquals(keptValues, performUpdate(keptValues));

        Map<String, Object> valuesWithNull = new HashMap<>(keptValues);

        valuesWithNull.put("photo", null);

        assertEquals(keptValues, performUpdate(valuesWithNull));
    }

    @Test
    void testPerformMatchesFileColumnsInAnyCase() throws Exception {
        stubColumns(new ColumnSpec("photo", ColumnType.FILE));

        assertEquals(Map.of(), performUpdate(Map.of("Photo", false)));
    }

    @Test
    void testPerformAcceptsTheFileOfTheRow() throws Exception {
        stubColumns(new ColumnSpec("photo", ColumnType.FILE));
        stubRow(Map.of("photo", Map.of("id", 5L, "name", "photo.jpg")));

        List<Object> fileValues = List.of(
            Map.of("id", 5L, "name", "photo.jpg"), Map.of("id", 5), Map.of("id", "5"), 5L, 5, 5.0, "5");

        for (Object fileValue : fileValues) {
            Map<String, Object> values = Map.of("Photo", fileValue);

            assertEquals(values, performUpdate(values));
        }
    }

    @Test
    void testPerformRefusesAnyOtherValueOfAFileColumn() {
        stubColumns(new ColumnSpec("photo", ColumnType.FILE));

        List<Object> refusedValues = List.of(
            "yes", "remove", 6, "6", Map.of("id", 6L), Map.of(), List.of(5L), "https://example.com/cat.png");

        for (Map<String, Object> rowValues : List.of(
            Map.<String, Object>of("photo", Map.of("id", 5L, "name", "photo.jpg")), Map.<String, Object>of())) {

            stubRow(rowValues);

            for (Object refusedValue : refusedValues) {
                assertThatThrownBy(() -> performUpdate(Map.of("photo", refusedValue)))
                    .as("%s", refusedValue)
                    .isInstanceOfSatisfying(
                        DataTableException.class,
                        dataTableException -> assertThat(dataTableException.getErrorType())
                            .isEqualTo(DataTableErrorType.ROW_VALUE_INVALID))
                    .hasMessage("Column 'photo' holds files. Use true to remove the file, or false to keep it");
            }
        }

        verifyNoInteractions(dataTableRowFacade);
    }

    @Test
    void testPerformLeavesAMissingRowToTheRowService() throws Exception {
        stubColumns(new ColumnSpec("photo", ColumnType.FILE));

        Map<String, Object> values = Map.of("photo", 5L);

        assertEquals(values, performUpdate(values));
    }

    private Map<String, Object> performUpdate(Map<String, Object> values) throws Exception {
        clearInvocations(dataTableRowFacade);

        when(dataTableRowFacade.updateRow(anyLong(), anyLong(), anyMap(), anyLong()))
            .thenReturn(new DataTableRow(7, Map.of()));

        perform(createActionDefinition(), Map.of("table", TABLE_NAME, "id", 7, "values", values));

        verify(dataTableRowFacade).updateRow(
            eq(DATA_TABLE_ID), eq(7L), valuesArgumentCaptor.capture(), eq(ENVIRONMENT_ID));

        return valuesArgumentCaptor.getValue();
    }

    private void stubRow(Map<String, Object> values) {
        when(dataTableRowService.getRow(DATA_TABLE_ID, 7, ENVIRONMENT_ID)).thenReturn(new DataTableRow(7, values));
    }

    @Override
    protected ModifiableActionDefinition createActionDefinition() {
        return DataTableUpdateRecordAction.of(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);
    }

    @Override
    protected Map<String, Object> createInputParameters(String tableName) {
        return Map.of("table", tableName, "id", 7, "values", Map.of("status", "BOT"));
    }
}
