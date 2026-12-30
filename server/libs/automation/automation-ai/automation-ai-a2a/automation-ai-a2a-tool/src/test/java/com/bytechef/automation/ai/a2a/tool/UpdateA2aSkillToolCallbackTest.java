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
import com.bytechef.automation.ai.a2a.domain.A2aProjectWorkflow;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aProjectWorkflowFacade;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class UpdateA2aSkillToolCallbackTest {

    @Test
    void testRefusesToRunAVersionThatLoosensTheApprovalsOfAnAgent() {
        A2aProjectWorkflowFacade a2aProjectWorkflowFacade = mock(A2aProjectWorkflowFacade.class);
        A2aServerToolSupport a2aServerToolSupport = mock(A2aServerToolSupport.class);
        ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);

        A2aServer a2aServer = new A2aServer("Support", "Support agents", Environment.PRODUCTION);

        when(a2aServerToolSupport.resolveWorkspaceId(null)).thenReturn(1L);
        when(a2aServerToolSupport.getWorkspaceA2aServer(1L, 10L)).thenReturn(a2aServer);
        when(projectDeploymentFacade.getProjectDeployment(50L))
            .thenReturn(
                ProjectDeploymentDTO.builder()
                    .id(50L)
                    .projectId(42L)
                    .projectVersion(3)
                    .build());
        when(projectDeploymentFacade.fetchAgentApprovalLockReason(42L, Environment.PRODUCTION, 3))
            .thenReturn(Optional.of("Locked"));

        A2aProject a2aProject = new A2aProject(50L, 10L, 42L);

        A2aProjectWorkflow a2aProjectWorkflow = new A2aProjectWorkflow(5L, 70L);

        when(a2aServerToolSupport.getWorkspaceA2aProjectWorkflow(1L, 10L, 8L)).thenReturn(a2aProjectWorkflow);
        when(a2aServerToolSupport.getWorkspaceA2aProject(1L, 10L, 5L)).thenReturn(a2aProject);

        UpdateA2aSkillToolCallback toolCallback = new UpdateA2aSkillToolCallback(
            a2aProjectWorkflowFacade, a2aServerToolSupport, projectDeploymentFacade);

        String result = toolCallback.call("{\"a2aServerId\":10,\"a2aProjectWorkflowId\":8,\"enabled\":true}");

        assertThat(result).isEqualTo("{\"error\":\"Locked\"}");

        verifyNoInteractions(a2aProjectWorkflowFacade);
    }

    @Test
    void testEnablesTheSkillInTheVersionItChecked() {
        A2aProjectWorkflowFacade a2aProjectWorkflowFacade = mock(A2aProjectWorkflowFacade.class);
        A2aServerToolSupport a2aServerToolSupport = mock(A2aServerToolSupport.class);
        ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);

        A2aServer a2aServer = new A2aServer("Support", "Support agents", Environment.PRODUCTION);

        when(a2aServerToolSupport.resolveWorkspaceId(null)).thenReturn(1L);
        when(a2aServerToolSupport.getWorkspaceA2aServer(1L, 10L)).thenReturn(a2aServer);
        when(projectDeploymentFacade.getProjectDeployment(50L))
            .thenReturn(
                ProjectDeploymentDTO.builder()
                    .id(50L)
                    .projectId(42L)
                    .projectVersion(3)
                    .build());
        when(a2aProjectWorkflowFacade.updateA2aProjectWorkflowEnabled(8L, true, 3))
            .thenThrow(
                new ConfigurationException(
                    "Project deployment 50 was changed in the meantime. Try again.",
                    ProjectDeploymentErrorType.DEPLOYMENT_CHANGED));

        A2aProject a2aProject = new A2aProject(50L, 10L, 42L);

        A2aProjectWorkflow a2aProjectWorkflow = new A2aProjectWorkflow(5L, 70L);

        when(a2aServerToolSupport.getWorkspaceA2aProjectWorkflow(1L, 10L, 8L)).thenReturn(a2aProjectWorkflow);
        when(a2aServerToolSupport.getWorkspaceA2aProject(1L, 10L, 5L)).thenReturn(a2aProject);

        UpdateA2aSkillToolCallback toolCallback = new UpdateA2aSkillToolCallback(
            a2aProjectWorkflowFacade, a2aServerToolSupport, projectDeploymentFacade);

        String result = toolCallback.call("{\"a2aServerId\":10,\"a2aProjectWorkflowId\":8,\"enabled\":true}");

        assertThat(result).isEqualTo(
            "{\"error\":\"Project deployment 50 was changed in the meantime. Try again.\"}");
    }
}
