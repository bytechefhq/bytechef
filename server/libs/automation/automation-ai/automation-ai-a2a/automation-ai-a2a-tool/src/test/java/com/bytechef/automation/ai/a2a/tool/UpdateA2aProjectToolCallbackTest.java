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

import com.bytechef.automation.ai.a2a.domain.A2aProject;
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
class UpdateA2aProjectToolCallbackTest {

    @Test
    void testRefusesToRunAVersionThatLoosensTheApprovalsOfAnAgent() {
        A2aProjectFacade a2aProjectFacade = mock(A2aProjectFacade.class);
        A2aServerToolSupport a2aServerToolSupport = mock(A2aServerToolSupport.class);
        ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);

        A2aServer a2aServer = new A2aServer("Support", "Support agents", Environment.PRODUCTION);

        when(a2aServerToolSupport.resolveWorkspaceId(null)).thenReturn(1L);
        when(a2aServerToolSupport.getWorkspaceA2aServer(1L, 10L)).thenReturn(a2aServer);
        when(projectDeploymentFacade.fetchAgentApprovalLockReason(50L, Environment.PRODUCTION))
            .thenReturn(Optional.of("Locked"));

        A2aProject a2aProject = new A2aProject(50L, 10L, 42L);

        when(a2aServerToolSupport.getWorkspaceA2aProject(1L, 10L, 5L)).thenReturn(a2aProject);

        UpdateA2aProjectToolCallback toolCallback = new UpdateA2aProjectToolCallback(
            a2aProjectFacade, a2aServerToolSupport, projectDeploymentFacade);

        String result = toolCallback.call(
            "{\"a2aServerId\":10,\"a2aProjectId\":5,\"workflowIds\":[\"workflow-a\"]}");

        assertThat(result).isEqualTo("{\"error\":\"Locked\"}");

        verifyNoInteractions(a2aProjectFacade);
    }
}
