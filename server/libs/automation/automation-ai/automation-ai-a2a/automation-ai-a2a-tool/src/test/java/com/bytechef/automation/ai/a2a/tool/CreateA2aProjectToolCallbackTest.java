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

package com.bytechef.automation.ai.a2a.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CreateA2aProjectToolCallbackTest {

    @Test
    void testRefusesAVersionThatLoosensTheApprovalsOfAnAgent() {
        A2aProjectFacade a2aProjectFacade = mock(A2aProjectFacade.class);
        A2aServerToolSupport a2aServerToolSupport = mock(A2aServerToolSupport.class);
        ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);

        A2aServer a2aServer = new A2aServer("Support", "Support agents", Environment.STAGING);

        when(a2aServerToolSupport.resolveWorkspaceId(null)).thenReturn(1L);
        when(a2aServerToolSupport.getWorkspaceA2aServer(1L, 10L)).thenReturn(a2aServer);
        when(projectDeploymentFacade.fetchAgentApprovalLockReason(42L, Environment.STAGING, 3))
            .thenReturn(Optional.of("Locked"));

        CreateA2aProjectToolCallback toolCallback = new CreateA2aProjectToolCallback(
            a2aProjectFacade, a2aServerToolSupport, projectDeploymentFacade);

        String result = toolCallback.call(
            "{\"a2aServerId\":10,\"projectId\":42,\"projectVersion\":3,\"workflowIds\":[\"workflow-a\"]}");

        assertThat(result).isEqualTo("{\"error\":\"Locked\"}");

        verifyNoInteractions(a2aProjectFacade);
    }
}
