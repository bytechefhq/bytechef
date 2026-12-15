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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.InitialProjectDeploymentWorkflow;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class PromoteWorkflowToolCallbackTest {

    private static final String ENABLE_INPUT =
        "{\"projectId\":42,\"projectVersion\":3,\"targetEnvironment\":\"PRODUCTION\",\"enable\":true}";

    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final PromoteWorkflowToolCallback callback = new PromoteWorkflowToolCallback(projectDeploymentFacade);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testAnApiKeyCannotPromoteToAnotherEnvironment() {
        authenticateApiKey(Environment.STAGING);
        stubWorkflows(InitialProjectDeploymentWorkflows.ready("Daily report"));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("Environment PRODUCTION is not the environment STAGING");

        verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testAnApiKeyPromotesToItsOwnEnvironment() {
        authenticateApiKey(Environment.PRODUCTION);
        stubWorkflows(InitialProjectDeploymentWorkflows.ready("Daily report"));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("\"projectDeploymentId\":99");
    }

    @Test
    void testPromotedDeploymentHasTheWorkflowsOfTheVersion() {
        InitialProjectDeploymentWorkflow readyWorkflow = InitialProjectDeploymentWorkflows.ready("Daily report");

        stubWorkflows(readyWorkflow);

        String result = callback.call(ENABLE_INPUT);

        ArgumentCaptor<ProjectDeploymentDTO> captor = ArgumentCaptor.forClass(ProjectDeploymentDTO.class);

        verify(projectDeploymentFacade).createProjectDeployment(captor.capture());
        verify(projectDeploymentFacade).enableProjectDeployment(99L, true);

        ProjectDeploymentDTO projectDeploymentDTO = captor.getValue();

        assertThat(projectDeploymentDTO.projectDeploymentWorkflows())
            .containsExactly(readyWorkflow.projectDeploymentWorkflow());
        assertThat(result)
            .contains("\"enabled\":true")
            .contains("\"workflow\":\"Daily report\"");
    }

    @Test
    void testDeploymentStaysDisabledWhenNoWorkflowIsReady() {
        stubWorkflows(InitialProjectDeploymentWorkflows.incomplete("Support agent", "slack connection of slack_1"));

        String result = callback.call(ENABLE_INPUT);

        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());

        assertThat(result)
            .contains("\"environment\":\"PRODUCTION\",\"enabled\":false")
            .contains("slack connection of slack_1");
    }

    @Test
    void testRejectsAVersionWithoutWorkflows() {
        stubWorkflows();

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("Project 42 has no workflows in version 3");
        verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    private static void authenticateApiKey(Environment environment) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(environment, 10L));
    }

    private void stubWorkflows(InitialProjectDeploymentWorkflow... initialProjectDeploymentWorkflows) {
        when(projectDeploymentFacade.getInitialProjectDeploymentWorkflows(42L, 3, Environment.PRODUCTION))
            .thenReturn(List.of(initialProjectDeploymentWorkflows));
        when(projectDeploymentFacade.createProjectDeployment(any(ProjectDeploymentDTO.class))).thenReturn(99L);
    }
}
