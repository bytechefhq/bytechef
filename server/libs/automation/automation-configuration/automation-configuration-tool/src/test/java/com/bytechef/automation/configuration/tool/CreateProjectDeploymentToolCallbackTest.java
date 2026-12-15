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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.InitialProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CreateProjectDeploymentToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testToolDefinitionExposesName() {
        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            mock(ProjectDeploymentFacade.class), mock(ProjectFacade.class));

        ToolDefinition definition = callback.getToolDefinition();

        assertThat(definition.name()).isEqualTo(CreateProjectDeploymentToolCallback.TOOL_NAME);
        assertThat(definition.description()).isNotBlank();
        assertThat(definition.inputSchema()).contains("projectId");
    }

    @Test
    void testCreateProjectDeploymentSuccess() throws Exception {
        ProjectDeploymentFacade facade = mock(ProjectDeploymentFacade.class);

        when(facade.createProjectDeployment(any(ProjectDeploymentDTO.class))).thenReturn(99L);

        InitialProjectDeploymentWorkflow readyWorkflow = InitialProjectDeploymentWorkflows.ready("Daily report");
        InitialProjectDeploymentWorkflow incompleteWorkflow = InitialProjectDeploymentWorkflows.incomplete(
            "Support agent", "slack connection of slack_1");

        when(facade.getInitialProjectDeploymentWorkflows(42L, 3, Environment.STAGING))
            .thenReturn(List.of(readyWorkflow, incompleteWorkflow));

        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            facade, mock(ProjectFacade.class));

        String result = callback.call(
            "{\"projectId\":\"42\",\"projectVersion\":3,\"environment\":\"STAGING\",\"name\":\"My deploy\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("projectDeploymentId")
            .asLong()).isEqualTo(99L);
        assertThat(node.get("projectId")
            .asLong()).isEqualTo(42L);
        assertThat(node.get("projectVersion")
            .asInt()).isEqualTo(3);
        assertThat(node.get("environment")
            .asText()).isEqualTo("STAGING");
        assertThat(node.get("enabled")
            .asBoolean()).isFalse();

        ArgumentCaptor<ProjectDeploymentDTO> captor = ArgumentCaptor.forClass(ProjectDeploymentDTO.class);

        verify(facade).createProjectDeployment(captor.capture());

        ProjectDeploymentDTO captured = captor.getValue();

        assertThat(captured.projectId()).isEqualTo(42L);
        assertThat(captured.projectVersion()).isEqualTo(3);
        assertThat(captured.environment()).isEqualTo(Environment.STAGING);
        assertThat(captured.name()).isEqualTo("My deploy");
        assertThat(captured.enabled()).isFalse();
        assertThat(captured.projectDeploymentWorkflows())
            .containsExactly(
                readyWorkflow.projectDeploymentWorkflow(), incompleteWorkflow.projectDeploymentWorkflow());
        assertThat(result)
            .contains("{\"workflow\":\"Daily report\",\"enabled\":true,\"missing\":[]}")
            .contains(
                "{\"workflow\":\"Support agent\",\"enabled\":false," +
                    "\"missing\":[\"slack connection of slack_1\"]}");
    }

    @Test
    void testRejectsAVersionWithoutWorkflows() {
        ProjectDeploymentFacade facade = mock(ProjectDeploymentFacade.class);

        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            facade, mock(ProjectFacade.class));

        String result = callback.call("{\"projectId\":1,\"projectVersion\":9,\"environment\":\"DEVELOPMENT\"}");

        assertThat(result).contains("Project 1 has no workflows in version 9");
        verify(facade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testRejectsMissingProjectId() throws Exception {
        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            mock(ProjectDeploymentFacade.class), mock(ProjectFacade.class));

        String result = callback.call("{\"projectVersion\":1,\"environment\":\"DEVELOPMENT\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("projectId");
    }

    @Test
    void testRejectsBadEnvironment() throws Exception {
        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            mock(ProjectDeploymentFacade.class), mock(ProjectFacade.class));

        String result = callback.call("{\"projectId\":\"1\",\"projectVersion\":1,\"environment\":\"WHATEVER\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("WHATEVER");
    }

    @Test
    void testSurfacesConfigurationExceptionAsToolError() throws Exception {
        ProjectDeploymentFacade facade = mock(ProjectDeploymentFacade.class);

        when(facade.getInitialProjectDeploymentWorkflows(anyLong(), anyInt(), any()))
            .thenReturn(List.of(InitialProjectDeploymentWorkflows.ready("Daily report")));
        when(facade.createProjectDeployment(any(ProjectDeploymentDTO.class)))
            .thenThrow(new ConfigurationException("Project id=1 is not published", new ErrorType() {

                @Override
                public Class<?> getErrorClass() {
                    return Object.class;
                }

                @Override
                public int getErrorKey() {
                    return 1;
                }
            }));

        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            facade, mock(ProjectFacade.class));

        String result = callback.call("{\"projectId\":\"1\",\"projectVersion\":1,\"environment\":\"DEVELOPMENT\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("not published");
    }

    @Nested
    class ApiKeyBoundTest {

        private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
        private final ProjectFacade projectFacade = mock(ProjectFacade.class);
        private final CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            projectDeploymentFacade, projectFacade);

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testProjectOfTheKeyWorkspaceInTheKeyEnvironmentIsDeployed() {
            authenticate(Environment.STAGING, 10L);

            when(projectFacade.getProject(42L)).thenReturn(project(10L));
            when(projectDeploymentFacade.getInitialProjectDeploymentWorkflows(42L, 3, Environment.STAGING))
                .thenReturn(List.of(InitialProjectDeploymentWorkflows.ready("Daily report")));
            when(projectDeploymentFacade.createProjectDeployment(any(ProjectDeploymentDTO.class))).thenReturn(99L);

            String result = callback.call("{\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"}");

            assertThat(result).contains("\"projectDeploymentId\":99");
        }

        @Test
        void testAnotherEnvironmentIsRejected() {
            authenticate(Environment.STAGING, 10L);

            String result = callback.call(
                "{\"projectId\":42,\"projectVersion\":3,\"environment\":\"PRODUCTION\"}");

            assertThat(result).contains("Environment PRODUCTION is not the environment STAGING");
            verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
        }

        @Test
        void testProjectOfAnotherWorkspaceIsRejected() {
            authenticate(Environment.STAGING, 10L);

            when(projectFacade.getProject(42L)).thenReturn(project(7L));

            String result = callback.call("{\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"}");

            assertThat(result).contains("not found in the workspace this API key belongs to");
            verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
        }

        private static void authenticate(Environment environment, long workspaceId) {
            SecurityContext securityContext = SecurityContextHolder.getContext();

            securityContext.setAuthentication(
                TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(environment, workspaceId));
        }

        private static ProjectDTO project(long workspaceId) {
            return ProjectDTO.builder()
                .id(42L)
                .name("Project")
                .workspaceId(workspaceId)
                .build();
        }
    }
}
