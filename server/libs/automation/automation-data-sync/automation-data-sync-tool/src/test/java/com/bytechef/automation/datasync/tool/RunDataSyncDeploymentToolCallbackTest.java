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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.exception.ConfigurationException;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class RunDataSyncDeploymentToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final RunDataSyncDeploymentToolCallback toolCallback =
        new RunDataSyncDeploymentToolCallback(dataSyncFacade);

    @Test
    void testCallReturnsTheJobId() {
        when(dataSyncFacade.runDataSyncDeployment(DATA_SYNC_ID, 9L)).thenReturn(99L);

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"projectDeploymentId\": 9}")).contains("\"jobId\":99");
    }

    @Test
    void testCallReportsADisabledDeployment() {
        when(dataSyncFacade.runDataSyncDeployment(DATA_SYNC_ID, 9L)).thenThrow(
            new ConfigurationException("Deployment 9 is disabled", DataSyncErrorType.DEPLOYMENT_DISABLED));

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"projectDeploymentId\": 9}"))
            .contains("Deployment 9 is disabled");
    }

    @Test
    void testCallRequiresBothIds() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42}")).contains("projectDeploymentId is required");
        assertThat(toolCallback.call("{\"projectDeploymentId\": 9}")).contains("dataSyncId is required");
    }
}
