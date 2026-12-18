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
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class UpdateDataSyncToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final UpdateDataSyncToolCallback toolCallback = new UpdateDataSyncToolCallback(dataSyncFacade);

    @Test
    void testCallKeepsAnOmittedField() {
        when(dataSyncFacade.updateDataSync(DATA_SYNC_ID, "Orders", null)).thenReturn(dataSyncDTO());

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"title\": \"Orders\"}")).contains("\"id\":42");
    }

    @Test
    void testCallChangesOnlyTheDescription() {
        when(dataSyncFacade.updateDataSync(DATA_SYNC_ID, null, "Nightly")).thenReturn(dataSyncDTO());

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"description\": \"Nightly\"}")).contains("\"id\":42");
    }

    @Test
    void testCallRequiresAChange() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42}")).contains("title or description is required");

        verifyNoInteractions(dataSyncFacade);
    }
}
