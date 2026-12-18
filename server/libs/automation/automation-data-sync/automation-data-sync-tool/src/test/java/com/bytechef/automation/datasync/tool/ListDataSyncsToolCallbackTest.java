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
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ListDataSyncsToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final ListDataSyncsToolCallback toolCallback = new ListDataSyncsToolCallback(dataSyncFacade);

    @Test
    void testCallListsTheDataSyncsOfTheWorkspace() {
        when(dataSyncFacade.getDataSyncs(WORKSPACE_ID)).thenReturn(List.of(dataSyncDTO()));

        String result = toolCallback.call("{}", toolContext());

        assertThat(result).contains(
            "\"id\":42", "\"title\":\"Orders\"", "\"projectId\":7", "\"triggerType\":\"MANUAL\"",
            "\"lastPublishedVersion\":3");
    }

    @Test
    void testCallWithoutAWorkspaceIsRefused() {
        assertThat(toolCallback.call("{}")).contains("error", "Workspace context unavailable");

        verifyNoInteractions(dataSyncFacade);
    }
}
