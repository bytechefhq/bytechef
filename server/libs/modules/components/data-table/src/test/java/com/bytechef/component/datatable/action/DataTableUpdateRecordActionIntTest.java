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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.platform.component.test.ComponentJobTestExecutor;
import com.bytechef.platform.component.test.annotation.ComponentIntTest;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableWorkspaceResolver;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @author Ivica Cardic
 */
@ComponentIntTest
class DataTableUpdateRecordActionIntTest {

    private static final long DATA_TABLE_ID = AbstractDataTableActionTest.DATA_TABLE_ID;
    private static final Base64.Encoder ENCODER = Base64.getEncoder();
    private static final long ENVIRONMENT_ID = AbstractDataTableActionTest.ENVIRONMENT_ID;
    private static final String TABLE_NAME = AbstractDataTableActionTest.TABLE_NAME;
    private static final long WORKSPACE_ID = AbstractDataTableActionTest.WORKSPACE_ID;

    @Autowired
    private ComponentJobTestExecutor componentJobTestExecutor;

    private final DataTableRowFacade dataTableRowFacade = mock(DataTableRowFacade.class);
    private final DataTableService dataTableService = mock(DataTableService.class);
    private final DataTableWorkspaceResolver dataTableWorkspaceResolver = mock(DataTableWorkspaceResolver.class);

    @Test
    @SuppressWarnings("unchecked")
    void testStoredWorkflowRemovesOrKeepsTheFile() {
        when(dataTableWorkspaceResolver.resolveByWorkflowId(AbstractDataTableActionTest.WORKFLOW_ID))
            .thenReturn(OptionalLong.of(WORKSPACE_ID));
        when(dataTableService.fetchDataTable(WORKSPACE_ID, TABLE_NAME))
            .thenReturn(Optional.of(new DataTable(DATA_TABLE_ID, TABLE_NAME)));
        when(dataTableService.fetchDataTableInfo(DATA_TABLE_ID, ENVIRONMENT_ID))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        DATA_TABLE_ID, TABLE_NAME, WORKSPACE_ID, null,
                        List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)),
                        Instant.EPOCH)));
        when(dataTableRowFacade.updateRow(anyLong(), anyLong(), anyMap(), anyLong()))
            .thenReturn(new DataTableRow(1, Map.of()));

        ModifiableActionDefinition actionDefinition = DataTableUpdateRecordAction.of(
            dataTableService, dataTableRowFacade, mock(DataTableRowService.class), dataTableWorkspaceResolver);

        Job job = componentJobTestExecutor.execute(
            ENCODER.encodeToString("data-table_v1_update_record".getBytes(StandardCharsets.UTF_8)),
            Map.of("removePhoto", "true"),
            Map.of("dataTable/v1/updateRecord", createTaskHandler(actionDefinition)));

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);

        ArgumentCaptor<Map<String, Object>> valuesArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(dataTableRowFacade, times(4)).updateRow(
            eq(DATA_TABLE_ID), anyLong(), valuesArgumentCaptor.capture(), eq(ENVIRONMENT_ID));

        Map<String, Object> clearedValues = new HashMap<>();

        clearedValues.put("title", "Plum");
        clearedValues.put("photo", null);

        assertThat(valuesArgumentCaptor.getAllValues()).containsExactly(
            clearedValues, Map.of("title", "Plum"), clearedValues, Map.of("title", "Plum"));
    }

    private static TaskHandler<?> createTaskHandler(ModifiableActionDefinition actionDefinition) {
        return (TaskExecution taskExecution) -> {
            try {
                return AbstractDataTableActionTest.perform(
                    actionDefinition, new HashMap<>(taskExecution.getParameters()));
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
        };
    }
}
