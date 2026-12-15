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
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.dataSyncDTO;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.source;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class UpdateDataSyncElementToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final UpdateDataSyncElementToolCallback toolCallback =
        new UpdateDataSyncElementToolCallback(dataSyncFacade);

    @Test
    void testCallKeepsTheConnectionWhenOnlyTheParametersAreGiven() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source()));

        assertThat(
            toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"SOURCE\", \"parameters\": {\"table\": \"items\"}}"))
                .contains("\"updated\":true", "\"connectionId\":5");

        verify(dataSyncFacade).updateDataSyncElement(11L, Map.of("table", "items"), 5L);
    }

    @Test
    void testCallKeepsTheParametersWhenOnlyTheConnectionIsGiven() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source()));

        toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"SOURCE\", \"connectionId\": 6}");

        verify(dataSyncFacade).updateDataSyncElement(11L, Map.of("table", "orders"), 6L);
    }

    @Test
    void testCallReportsAMissingElement() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source()));

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"DESTINATION\", \"connectionId\": 6}"))
            .contains("has no DESTINATION", "setDataSyncElement");

        verify(dataSyncFacade, never()).updateDataSyncElement(anyLong(), any(), any());
    }

    @Test
    void testCallRequiresAChange() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"SOURCE\"}"))
            .contains("parameters or connectionId is required");

        verifyNoInteractions(dataSyncFacade);
    }
}
