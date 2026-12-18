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
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.PROJECT_ID;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.WORKSPACE_ID;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.dataSyncDTO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.dto.DataSyncDeploymentDTO;
import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class RunDataSyncDeploymentToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final RunDataSyncDeploymentToolCallback toolCallback =
        new RunDataSyncDeploymentToolCallback(dataSyncFacade);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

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
    void testAnApiKeyCannotRunADeploymentOfAnotherEnvironment() {
        authenticate(Environment.DEVELOPMENT);
        mockDeployment(Environment.PRODUCTION);

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"projectDeploymentId\": 9}"))
            .contains("error", "Environment PRODUCTION is not the environment DEVELOPMENT");

        verify(dataSyncFacade, never()).runDataSyncDeployment(anyLong(), anyLong());
    }

    @Test
    void testAnApiKeyRunsADeploymentOfItsEnvironment() {
        authenticate(Environment.PRODUCTION);
        mockDeployment(Environment.PRODUCTION);

        when(dataSyncFacade.runDataSyncDeployment(DATA_SYNC_ID, 9L)).thenReturn(99L);

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"projectDeploymentId\": 9}")).contains("\"jobId\":99");
    }

    private void mockDeployment(Environment environment) {
        DataSyncDeploymentDTO dataSyncDeploymentDTO = new DataSyncDeploymentDTO(
            9L, "Orders", DATA_SYNC_ID, "Orders", PROJECT_ID, environment.ordinal(), true, 1, "workflow-1",
            TriggerType.MANUAL, null);

        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO());
        when(dataSyncFacade.getDataSyncDeployments(WORKSPACE_ID)).thenReturn(List.of(dataSyncDeploymentDTO));
    }

    private static void authenticate(Environment environment) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(environment, WORKSPACE_ID));
    }

    @Test
    void testCallRequiresBothIds() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42}")).contains("projectDeploymentId is required");
        assertThat(toolCallback.call("{\"projectDeploymentId\": 9}")).contains("dataSyncId is required");
    }
}
