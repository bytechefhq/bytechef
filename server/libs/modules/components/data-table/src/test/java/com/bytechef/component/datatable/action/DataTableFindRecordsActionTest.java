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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ArrayProperty;
import com.bytechef.component.definition.Property.ObjectProperty;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort.Direction;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class DataTableFindRecordsActionTest extends AbstractDataTableActionTest {

    private final ArgumentCaptor<DataTableRowConditions> conditionsArgumentCaptor = ArgumentCaptor.forClass(
        DataTableRowConditions.class);
    @SuppressWarnings("unchecked")
    private final ArgumentCaptor<List<DataTableRowSort>> sortArgumentCaptor = ArgumentCaptor.forClass(List.class);

    @Test
    void testFileColumnIsOfferedInConditionsButNotToSortBy() throws Exception {
        stubColumns(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));

        List<? extends Property> properties = createActionDefinition().getProperties();

        assertEquals(List.of("id", "title"), getOptionValues(getProperty(properties, "sortColumn")));

        ArrayProperty orConditionsProperty = (ArrayProperty) getProperty(properties, "conditions");

        ArrayProperty andConditionsProperty = (ArrayProperty) orConditionsProperty.getItems()
            .getFirst();

        ObjectProperty conditionProperty = (ObjectProperty) andConditionsProperty.getItems()
            .getFirst();

        assertEquals(
            List.of("id", "title", "photo"),
            getOptionValues(getProperty(conditionProperty.getProperties(), "column")));
    }

    @Test
    void testPerformEmitsFlatRows() throws Exception {
        when(dataTableRowService.findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyList(), anyLong()))
            .thenReturn(
                List.of(
                    new DataTableRow(1, Map.of("status", "BOT")), new DataTableRow(2, Map.of("status", "CLOSED"))));

        ModifiableActionDefinition actionDefinition = DataTableFindRecordsAction.of(
            dataTableService, dataTableRowService, dataTableWorkspaceResolver);

        assertEquals(
            List.of(Map.of("id", 1L, "status", "BOT"), Map.of("id", 2L, "status", "CLOSED")),
            perform(actionDefinition, Map.of("table", "conversations")));

        verify(dataTableRowService).findRows(
            eq(DATA_TABLE_ID), conditionsArgumentCaptor.capture(), sortArgumentCaptor.capture(), eq(100), eq(0),
            eq(List.of()),
            eq(1L));

        assertEquals(DataTableRowConditions.matchAll(), conditionsArgumentCaptor.getValue());
        assertEquals(List.of(), sortArgumentCaptor.getValue());
    }

    @Test
    void testFindRecordsPassesExpand() throws Exception {
        when(dataTableRowService.findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyList(), anyLong()))
            .thenReturn(
                List.of(
                    new DataTableRow(
                        1, Map.of("customer", new DataTableRow(5, "ext-5", Map.of("name", "Ada"))))));

        ModifiableActionDefinition actionDefinition = DataTableFindRecordsAction.of(
            dataTableService, dataTableRowService, dataTableWorkspaceResolver);

        Object result = perform(actionDefinition, Map.of("table", "conversations", "expand", List.of("customer")));

        verify(dataTableRowService).findRows(
            eq(DATA_TABLE_ID), any(), any(), eq(100), eq(0), eq(List.of("customer")), eq(1L));

        assertEquals(
            List.of(
                Map.of("id", 1L, "customer", Map.of("id", 5L, "externalId", "ext-5", "values", Map.of("name", "Ada")))),
            result);
    }

    @Test
    void testPerformPassesConditionsSortAndPagination() throws Exception {
        ModifiableActionDefinition actionDefinition = DataTableFindRecordsAction.of(
            dataTableService, dataTableRowService, dataTableWorkspaceResolver);

        perform(
            actionDefinition,
            Map.of(
                "table", "conversations",
                "conditions", List.of(
                    List.of(
                        Map.of("column", "status", "value", "BOT"),
                        Map.of("column", "title", "operation", "CONTAINS", "value", "help")),
                    List.of(
                        Map.of("column", "priority", "operation", "IN", "values", List.of("1", "2")),
                        Map.of("column", "score", "operation", "BETWEEN", "value", "1", "valueTo", "5"),
                        Map.of("column", "closedAt", "operation", "EMPTY"))),
                "sortColumn", "score",
                "sortDirection", "DESC",
                "limit", 10,
                "offset", 20));

        verify(dataTableRowService).findRows(
            eq(DATA_TABLE_ID), conditionsArgumentCaptor.capture(), sortArgumentCaptor.capture(), eq(10), eq(20),
            eq(List.of()),
            eq(1L));

        assertEquals(
            DataTableRowConditions.anyOf(
                List.of(
                    List.of(
                        new DataTableRowFilter("status", Operation.EQUALS, "BOT"),
                        new DataTableRowFilter("title", Operation.CONTAINS, "help")),
                    List.of(
                        new DataTableRowFilter("priority", Operation.IN, List.of("1", "2")),
                        new DataTableRowFilter("score", Operation.BETWEEN, Arrays.asList("1", "5")),
                        new DataTableRowFilter("closedAt", Operation.EMPTY, null)))),
            conditionsArgumentCaptor.getValue());
        assertEquals(List.of(new DataTableRowSort("score", Direction.DESC)), sortArgumentCaptor.getValue());
    }

    @Test
    void testPerformAcceptsSortDirectionInAnyCase() throws Exception {
        ModifiableActionDefinition actionDefinition = DataTableFindRecordsAction.of(
            dataTableService, dataTableRowService, dataTableWorkspaceResolver);

        perform(
            actionDefinition, Map.of("table", "conversations", "sortColumn", "score", "sortDirection", "desc"));

        verify(dataTableRowService).findRows(
            eq(DATA_TABLE_ID), conditionsArgumentCaptor.capture(), sortArgumentCaptor.capture(), eq(100), eq(0),
            eq(List.of()),
            eq(1L));

        assertEquals(List.of(new DataTableRowSort("score", Direction.DESC)), sortArgumentCaptor.getValue());
    }

    @Test
    void testPerformIgnoresSortDirectionWithoutSortColumn() throws Exception {
        ModifiableActionDefinition actionDefinition = DataTableFindRecordsAction.of(
            dataTableService, dataTableRowService, dataTableWorkspaceResolver);

        perform(actionDefinition, Map.of("table", "conversations", "sortDirection", "DECENDING"));

        verify(dataTableRowService).findRows(
            eq(DATA_TABLE_ID), conditionsArgumentCaptor.capture(), sortArgumentCaptor.capture(), eq(100), eq(0),
            eq(List.of()),
            eq(1L));

        assertEquals(List.of(), sortArgumentCaptor.getValue());
    }

    @Test
    void testPerformRejectsInvalidSortDirectionAndNegativePagination() {
        ModifiableActionDefinition actionDefinition = DataTableFindRecordsAction.of(
            dataTableService, dataTableRowService, dataTableWorkspaceResolver);

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class,
            () -> perform(
                actionDefinition,
                Map.of("table", "conversations", "sortColumn", "score", "sortDirection", "UP")));

        assertEquals(
            "Unknown Sort Direction 'UP'; expected one of ASC, DESC", illegalArgumentException.getMessage());
        assertEquals(
            illegalArgumentException.getMessage(),
            ExceptionUtils.getRootCause(illegalArgumentException)
                .getMessage());

        IllegalArgumentException negativeLimitException = assertThrows(
            IllegalArgumentException.class,
            () -> perform(actionDefinition, Map.of("table", "conversations", "limit", -1)));

        assertEquals("Limit and Offset must not be negative", negativeLimitException.getMessage());

        IllegalArgumentException negativeOffsetException = assertThrows(
            IllegalArgumentException.class,
            () -> perform(actionDefinition, Map.of("table", "conversations", "offset", -5)));

        assertEquals("Limit and Offset must not be negative", negativeOffsetException.getMessage());

        verifyNoInteractions(dataTableRowService);
    }

    @Override
    protected ModifiableActionDefinition createActionDefinition() {
        return DataTableFindRecordsAction.of(dataTableService, dataTableRowService, dataTableWorkspaceResolver);
    }

    @Override
    protected Map<String, Object> createInputParameters(String tableName) {
        return Map.of("table", tableName);
    }
}
