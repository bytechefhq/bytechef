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
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.exception.ConfigurationException;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DeleteDataSyncToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final DeleteDataSyncToolCallback toolCallback = new DeleteDataSyncToolCallback(dataSyncFacade);

    @Test
    void testCallDeletesTheDataSync() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42}")).contains("\"deleted\":true");

        verify(dataSyncFacade).deleteDataSync(DATA_SYNC_ID);
    }

    @Test
    void testCallReportsAnEnabledDeployment() {
        doThrow(
            new ConfigurationException(
                "Data Sync 42 cannot be deleted while it is enabled in a deployment",
                DataSyncErrorType.DATA_SYNC_HAS_DEPLOYMENTS))
                    .when(dataSyncFacade)
                    .deleteDataSync(DATA_SYNC_ID);

        assertThat(toolCallback.call("{\"dataSyncId\": 42}"))
            .contains("error", "enabled in a deployment")
            .doesNotContain("\"deleted\"");
    }
}
