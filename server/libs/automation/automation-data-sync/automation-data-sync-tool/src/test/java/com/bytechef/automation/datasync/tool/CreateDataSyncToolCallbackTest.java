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

import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.WORKSPACE_ID;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.dataSyncDTO;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.toolContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class CreateDataSyncToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final CreateDataSyncToolCallback toolCallback = new CreateDataSyncToolCallback(dataSyncFacade);

    @Test
    void testCallCreatesTheDataSyncInTheWorkspace() {
        when(dataSyncFacade.createDataSync("Orders", "nightly", WORKSPACE_ID, 7L)).thenReturn(dataSyncDTO());

        String result = toolCallback.call(
            "{\"title\": \"Orders\", \"description\": \"nightly\", \"projectId\": 7}", toolContext());

        assertThat(result).contains("\"id\":42", "\"projectId\":7");
    }

    @Test
    void testCallWithoutAProjectLetsTheFacadeCreateOne() {
        when(dataSyncFacade.createDataSync("Orders", null, WORKSPACE_ID, null)).thenReturn(dataSyncDTO());

        assertThat(toolCallback.call("{\"title\": \"Orders\"}", toolContext())).contains("\"id\":42");
    }

    @Test
    void testCallRefusesABlankTitleAndAMissingWorkspace() {
        assertThat(toolCallback.call("{\"title\": \" \"}", toolContext())).contains("title is required");
        assertThat(toolCallback.call("{\"title\": \"Orders\"}")).contains("Workspace context unavailable");

        verifyNoInteractions(dataSyncFacade);
    }
}
