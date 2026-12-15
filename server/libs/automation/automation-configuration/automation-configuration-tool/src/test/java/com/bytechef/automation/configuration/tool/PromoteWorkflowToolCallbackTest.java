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

import static com.bytechef.automation.configuration.tool.DeleteProjectDeploymentToolCallbackTest.WORKSPACE_ID;
import static com.bytechef.automation.configuration.tool.DeleteProjectDeploymentToolCallbackTest.stubProjectWorkspace;
import static com.bytechef.automation.configuration.tool.DeleteProjectDeploymentToolCallbackTest.toolContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
    private final ProjectFacade projectFacade = mock(ProjectFacade.class);
    private final PromoteWorkflowToolCallback callback = new PromoteWorkflowToolCallback(
        projectDeploymentFacade, projectFacade);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testAnApiKeyCannotPromoteToAnotherEnvironment() {
        authenticateApiKey(Environment.STAGING);
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("Environment PRODUCTION is not the environment STAGING");

        verify(projectDeploymentFacade, never()).deployProject(42L, 3, Environment.PRODUCTION, null, null);
    }

    @Test
    void testAnApiKeyPromotesToItsOwnEnvironment() {
        authenticateApiKey(Environment.PRODUCTION);
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("\"projectDeploymentId\":99");
    }

    @Test
    void testEnablesADeploymentWithAReadyWorkflow() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = callback.call(ENABLE_INPUT);

        verify(projectDeploymentFacade).enableProjectDeployment(99L, true);

        assertThat(result).isEqualTo(
            "{\"projectDeploymentId\":99,\"projectId\":42,\"projectVersion\":3,\"environment\":\"PRODUCTION\"," +
                "\"enabled\":true,\"workflows\":[" +
                "{\"workflow\":\"Daily report\",\"enabled\":true,\"missing\":[]}]}");
    }

    @Test
    void testDeploymentStaysDisabledWhenNoWorkflowIsReady() {
        stubDeployProject(DeployedWorkflow.of("Support agent", List.of("slack connection of slack_1")));

        String result = callback.call(ENABLE_INPUT);

        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());

        assertThat(result)
            .contains("\"environment\":\"PRODUCTION\",\"enabled\":false")
            .contains("slack connection of slack_1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", ",\"enable\":false"
    })
    void testDeploymentStaysDisabledWhenEnablingWasNotAskedFor(String enable) {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = callback.call(
            "{\"projectId\":42,\"projectVersion\":3,\"targetEnvironment\":\"PRODUCTION\"" + enable + "}");

        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());

        assertThat(result).contains("\"environment\":\"PRODUCTION\",\"enabled\":false");
    }

    @Test
    void testReportsTheCreatedDeploymentWhenEnablingFails() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        doThrow(new IllegalArgumentException("Webhook rejected by GitHub"))
            .when(projectDeploymentFacade)
            .enableProjectDeployment(99L, true);

        String result = callback.call(ENABLE_INPUT);

        assertThat(result)
            .contains("\"projectDeploymentId\":99")
            .contains("\"environment\":\"PRODUCTION\",\"enabled\":false")
            .contains("\"enableError\":\"Webhook rejected by GitHub\"");
    }

    @Test
    void testReportsTheMessageOfAProviderWhenEnablingFails() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        doThrow(new ProviderException(401, "Bad credentials"))
            .when(projectDeploymentFacade)
            .enableProjectDeployment(99L, true);

        String result = callback.call(ENABLE_INPUT);

        assertThat(result)
            .contains("\"projectDeploymentId\":99")
            .contains("\"enabled\":false,\"enableError\":\"Bad credentials\"");
    }

    @Test
    void testReportsTheCauseOfATriggerThatCouldNotBeEnabled() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        doThrow(
            new ExecutionException(
                new ProviderException(422, "Webhook limit reached"), ProjectDeploymentErrorType.PROJECT_NOT_PUBLISHED))
                    .when(projectDeploymentFacade)
                    .enableProjectDeployment(99L, true);

        String result = callback.call(ENABLE_INPUT);

        assertThat(result)
            .contains("\"projectDeploymentId\":99")
            .contains("\"enabled\":false,\"enableError\":\"Webhook limit reached\"");
    }

    @Test
    void testRefusesAProjectOfAnotherWorkspace() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));
        stubProjectWorkspace(projectFacade, 42L, WORKSPACE_ID + 1);

        String result = callback.call(ENABLE_INPUT, toolContext());

        assertThat(result).isEqualTo("{\"error\":\"Project 42 not found in the current workspace\"}");

        verify(projectDeploymentFacade, never()).deployProject(42L, 3, Environment.PRODUCTION, null, null);
    }

    @Test
    void testPromotesAProjectOfTheCurrentWorkspace() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));
        stubProjectWorkspace(projectFacade, 42L, WORKSPACE_ID);

        String result = callback.call(ENABLE_INPUT, toolContext());

        assertThat(result).contains("\"projectDeploymentId\":99");
    }

    @Test
    void testSurfacesAFailureToDeploy() {
        when(projectDeploymentFacade.deployProject(42L, 3, Environment.PRODUCTION, null, null))
            .thenThrow(new IllegalArgumentException("Project 42 has no workflows in version 3"));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).isEqualTo("{\"error\":\"Project 42 has no workflows in version 3\"}");
    }

    private static void authenticateApiKey(Environment environment) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(environment, 10L));
    }

    private void stubDeployProject(DeployedWorkflow deployedWorkflow) {
        when(projectDeploymentFacade.deployProject(42L, 3, Environment.PRODUCTION, null, null))
            .thenReturn(new DeployedProject(99L, List.of(deployedWorkflow)));
    }
}
