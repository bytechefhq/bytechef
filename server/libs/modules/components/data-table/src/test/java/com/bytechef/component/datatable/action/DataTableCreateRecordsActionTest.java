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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ArrayProperty;
import com.bytechef.component.definition.Property.ObjectProperty;
import com.bytechef.component.definition.Property.ValueProperty;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DataTableCreateRecordsActionTest extends AbstractDataTableActionTest {

    @Test
    void testDefinitionDescribesTheRecordsShape() {
        ModifiableActionDefinition actionDefinition = DataTableCreateRecordsAction.of(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);

        List<? extends Property> properties = actionDefinition.getProperties();

        Property recordsProperty = properties.stream()
            .filter(property -> "records".equals(property.getName()))
            .findFirst()
            .orElseThrow();

        Optional<String> description = recordsProperty.getDescription();

        assertTrue(description.isPresent());

        String descriptionText = description.get();

        assertTrue(descriptionText.contains("{\"values\": ["), descriptionText);
    }

    @Test
    void testFieldsLeaveOutFileColumns() throws Exception {
        stubColumns(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));

        ArrayProperty recordsProperty = (ArrayProperty) getProperty(
            getDynamicProperties(createActionDefinition(), "records"), "values");

        List<? extends ValueProperty<?>> items = recordsProperty.getItems();

        ObjectProperty recordProperty = (ObjectProperty) items.getFirst();

        assertThat(recordProperty.getProperties()).extracting(Property::getName)
            .containsExactly("title");
    }

    @Test
    void testPerformInsertsEveryRecordInOneStepAndEmitsFlatRows() throws Exception {
        List<Map<String, Object>> records = List.of(Map.of("status", "BOT"), Map.of("status", "HUMAN"));

        when(dataTableRowFacade.insertRows(DATA_TABLE_ID, records, 1L))
            .thenReturn(
                List.of(new DataTableRow(1, Map.of("status", "BOT")), new DataTableRow(2, Map.of("status", "HUMAN"))));

        ModifiableActionDefinition actionDefinition = DataTableCreateRecordsAction.of(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);

        assertEquals(
            List.of(Map.of("id", 1L, "status", "BOT"), Map.of("id", 2L, "status", "HUMAN")),
            perform(actionDefinition, Map.of("table", "conversations", "records", Map.of("values", records))));

        verify(dataTableRowFacade, times(1)).insertRows(DATA_TABLE_ID, records, 1L);
        verify(dataTableRowFacade, never()).insertRow(anyLong(), any(), anyLong());
    }

    @Test
    void testPerformRejectsARecordThatIsNotAnObject() {
        ModifiableActionDefinition actionDefinition = DataTableCreateRecordsAction.of(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> perform(
                actionDefinition,
                Map.of(
                    "table", "conversations", "records",
                    Map.of("values", List.of(Map.of("status", "BOT"), "status=HUMAN")))));

        assertEquals(
            "Record 2 must be an object of column values; no record was inserted",
            illegalArgumentException.getMessage());

        verify(dataTableRowFacade, never()).insertRows(anyLong(), anyList(), anyLong());
    }

    @Test
    void testPerformRejectsRecordsThatAreNotAList() {
        ModifiableActionDefinition actionDefinition = DataTableCreateRecordsAction.of(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> perform(
                actionDefinition,
                Map.of("table", "conversations", "records", Map.of("values", "[{\"status\": \"BOT\"}]"))));

        assertEquals(
            "Records must be a list of records; no record was inserted", illegalArgumentException.getMessage());

        verify(dataTableRowFacade, never()).insertRows(anyLong(), anyList(), anyLong());
    }

    @Test
    void testPerformRejectsMissingRecords() {
        ModifiableActionDefinition actionDefinition = DataTableCreateRecordsAction.of(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> perform(actionDefinition, Map.of("table", "conversations", "records", Map.of())));

        assertEquals(
            "Records must be a list of records; no record was inserted", illegalArgumentException.getMessage());

        verify(dataTableRowFacade, never()).insertRows(anyLong(), anyList(), anyLong());
    }

    @Override
    protected ModifiableActionDefinition createActionDefinition() {
        return DataTableCreateRecordsAction.of(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);
    }

    @Override
    protected Map<String, Object> createInputParameters(String tableName) {
        return Map.of("table", tableName, "records", Map.of("values", List.of(Map.of("status", "BOT"))));
    }
}
