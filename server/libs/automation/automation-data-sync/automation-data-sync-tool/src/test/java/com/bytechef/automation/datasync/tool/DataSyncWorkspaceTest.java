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

package com.bytechef.automation.datasync.tool;

import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.DATA_SYNC_ID;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.WORKSPACE_ID;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.dataSyncDTO;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.toolContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.scheduler.TriggerScheduler;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
class DataSyncWorkspaceTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);

    @Test
    void testNineToolsTakeADataSyncId() {
        assertThat(dataSyncIdToolNames()).hasSize(9);
    }

    @ParameterizedTest
    @MethodSource("dataSyncIdToolNames")
    void testAChatCannotUseADataSyncOfAnotherWorkspace(String toolName) {
        DataSyncDTO dataSyncDTO = dataSyncDTO();

        DataSync dataSync = dataSyncDTO.dataSync();

        dataSync.setWorkspaceId(WORKSPACE_ID + 1);

        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO);

        assertThat(toolCallback(toolName).call("{\"dataSyncId\": 42}", toolContext()))
            .contains("error", "Data Sync 42 was not found in this workspace");

        verify(dataSyncFacade).getDataSync(DATA_SYNC_ID);
        verifyNoMoreInteractions(dataSyncFacade);
    }

    @Test
    void testAChatUsesADataSyncOfItsOwnWorkspace() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO());

        assertThat(toolCallback("deleteDataSync").call("{\"dataSyncId\": 42}", toolContext()))
            .doesNotContain("error");

        verify(dataSyncFacade).deleteDataSync(DATA_SYNC_ID);
    }

    private ToolCallback toolCallback(String toolName) {
        return toolCallbacks(dataSyncFacade).stream()
            .filter(toolCallback -> {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                return toolName.equals(toolDefinition.name());
            })
            .findFirst()
            .orElseThrow();
    }

    private static List<String> dataSyncIdToolNames() {
        return toolCallbacks(mock(DataSyncFacade.class)).stream()
            .map(ToolCallback::getToolDefinition)
            .filter(toolDefinition -> toolDefinition.inputSchema()
                .contains("\"dataSyncId\""))
            .map(ToolDefinition::name)
            .toList();
    }

    private static List<ToolCallback> toolCallbacks(DataSyncFacade dataSyncFacade) {
        DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory = new DataSyncToolCallbacksFactory(
            mock(ClusterElementDefinitionService.class), mock(ComponentDefinitionService.class), dataSyncFacade,
            mock(TriggerScheduler.class));

        return dataSyncToolCallbacksFactory.writeToolCallbacks();
    }
}
