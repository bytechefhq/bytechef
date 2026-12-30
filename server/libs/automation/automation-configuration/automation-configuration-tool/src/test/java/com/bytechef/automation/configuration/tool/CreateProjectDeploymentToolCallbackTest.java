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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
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
    void testCreateProjectDeploymentSuccess() {
        ProjectDeploymentFacade facade = mock(ProjectDeploymentFacade.class);

        when(facade.deployProject(42L, 3, Environment.STAGING, "My deploy", "About it"))
            .thenReturn(
                new DeployedProject(
                    99L,
                    List.of(
                        DeployedWorkflow.of("Daily report", List.of()),
                        DeployedWorkflow.of("Support agent", List.of("slack connection of slack_1")))));

        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            facade, mock(ProjectFacade.class));

        String result = callback.call(
            "{\"projectId\":\"42\",\"projectVersion\":3,\"environment\":\"STAGING\",\"name\":\"My deploy\"," +
                "\"description\":\"About it\"}");

        assertThat(result).isEqualTo(
            "{\"projectDeploymentId\":99,\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"," +
                "\"enabled\":false,\"workflows\":[" +
                "{\"workflow\":\"Daily report\",\"enabled\":true,\"missing\":[]}," +
                "{\"workflow\":\"Support agent\",\"enabled\":false," +
                "\"missing\":[\"slack connection of slack_1\"]}]}");
    }

    @Test
    void testRefusesAVersionThatLoosensTheApprovalsOfAnAgent() {
        ProjectDeploymentFacade facade = mock(ProjectDeploymentFacade.class);

        when(facade.fetchAgentApprovalLockReason(42L, Environment.STAGING, 3))
            .thenReturn(Optional.of("Locked"));

        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(
            facade, mock(ProjectFacade.class));

        String result = callback.call("{\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"}");

        assertThat(result).isEqualTo("{\"error\":\"Locked\"}");

        verify(facade, never()).deployProject(anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void testRefusesAProjectOfAnotherWorkspace() {
        ProjectDeploymentFacade facade = mock(ProjectDeploymentFacade.class);
        ProjectFacade projectFacade = mock(ProjectFacade.class);

        stubProjectWorkspace(projectFacade, 42L, WORKSPACE_ID + 1);

        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(facade, projectFacade);

        String result = callback.call(
            "{\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"}", toolContext());

        assertThat(result).isEqualTo("{\"error\":\"Project 42 not found in the current workspace\"}");

        verify(facade, never()).deployProject(anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void testRefusesAProjectTheUserCannotSee() {
        ProjectDeploymentFacade facade = mock(ProjectDeploymentFacade.class);
        ProjectFacade projectFacade = mock(ProjectFacade.class);

        when(projectFacade.getProject(42L)).thenThrow(new AccessDeniedException("Access Denied"));

        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(facade, projectFacade);

        String result = callback.call(
            "{\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"}", toolContext());

        assertThat(result).isEqualTo("{\"error\":\"Project 42 not found in the current workspace\"}");

        verify(facade, never()).deployProject(anyLong(), anyInt(), any(), any(), any());
    }

    @Test
    void testDeploysAProjectOfTheCurrentWorkspace() {
        ProjectDeploymentFacade facade = mock(ProjectDeploymentFacade.class);
        ProjectFacade projectFacade = mock(ProjectFacade.class);

        stubProjectWorkspace(projectFacade, 42L, WORKSPACE_ID);

        when(facade.deployProject(42L, 3, Environment.STAGING, null, null))
            .thenReturn(new DeployedProject(99L, List.of()));

        CreateProjectDeploymentToolCallback callback = new CreateProjectDeploymentToolCallback(facade, projectFacade);

        String result = callback.call(
            "{\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"}", toolContext());

        assertThat(result).contains("\"projectDeploymentId\":99");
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

        when(facade.deployProject(anyLong(), anyInt(), any(), any(), any()))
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
            when(projectDeploymentFacade.deployProject(42L, 3, Environment.STAGING, null, null))
                .thenReturn(new DeployedProject(99L, List.of(DeployedWorkflow.of("Daily report", List.of()))));

            String result = callback.call("{\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"}");

            assertThat(result).contains("\"projectDeploymentId\":99");
        }

        @Test
        void testAnotherEnvironmentIsRejected() {
            authenticate(Environment.STAGING, 10L);

            String result = callback.call(
                "{\"projectId\":42,\"projectVersion\":3,\"environment\":\"PRODUCTION\"}");

            assertThat(result).contains("Environment PRODUCTION is not the environment STAGING");
            verify(projectDeploymentFacade, never()).deployProject(anyLong(), anyInt(), any(), any(), any());
        }

        @Test
        void testProjectOfAnotherWorkspaceIsRejected() {
            authenticate(Environment.STAGING, 10L);

            when(projectFacade.getProject(42L)).thenReturn(project(7L));

            String result = callback.call("{\"projectId\":42,\"projectVersion\":3,\"environment\":\"STAGING\"}");

            assertThat(result).contains("not found in the workspace this API key belongs to");
            verify(projectDeploymentFacade, never()).deployProject(anyLong(), anyInt(), any(), any(), any());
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
