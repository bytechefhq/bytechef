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

package com.bytechef.automation.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.tool.DeploymentToolCallbacksFactory;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DeploymentMcpContributorConfigurationTest {

    private final DeploymentMcpContributorConfiguration configuration =
        new DeploymentMcpContributorConfiguration();
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void contributesTheFlatDeploymentToolsWhenFactoryPresent() {
        DeploymentToolCallbacksFactory deploymentToolCallbacksFactory = new DeploymentToolCallbacksFactory(
            mock(ProjectDeploymentFacade.class), mock(ProjectFacade.class));

        McpServerToolCallbackContributor contributor = configuration.deploymentFlatCrudMcpContributor(
            presentFactory(deploymentToolCallbacksFactory), workspaceFacade);

        assertThat(contributor.getToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder(
                "listProjectDeployments", "createProjectDeployment", "updateProjectDeployment",
                "deleteProjectDeployment", "rollbackProjectDeployment", "toggleProjectDeployment", "promoteWorkflow",
                "getProjectDeployment", "updateProjectDeploymentWorkflow");
    }

    @Test
    void deploymentContributorSkipsWhenFactoryAbsent() {
        McpServerToolCallbackContributor contributor = configuration.deploymentFlatCrudMcpContributor(
            absentFactory(), workspaceFacade);

        assertThat(contributor.getToolCallbacks()).isEmpty();
    }

    @Test
    void toolsThatCheckTheWorkspaceOfADeploymentAcceptWorkspaceId() {
        DeploymentToolCallbacksFactory deploymentToolCallbacksFactory = new DeploymentToolCallbacksFactory(
            mock(ProjectDeploymentFacade.class), mock(ProjectFacade.class));

        McpServerToolCallbackContributor contributor = configuration.deploymentFlatCrudMcpContributor(
            presentFactory(deploymentToolCallbacksFactory), workspaceFacade);

        assertThat(contributor.getToolCallbacks())
            .map(ToolCallback::getToolDefinition)
            .filteredOn(toolDefinition -> toolDefinition.inputSchema()
                .contains("workspaceId"))
            .extracting(ToolDefinition::name)
            .containsExactlyInAnyOrder(
                "listProjectDeployments", "getProjectDeployment", "updateProjectDeployment",
                "deleteProjectDeployment", "rollbackProjectDeployment", "toggleProjectDeployment",
                "updateProjectDeploymentWorkflow");
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "getProjectDeployment", "updateProjectDeployment", "deleteProjectDeployment", "rollbackProjectDeployment",
            "toggleProjectDeployment", "updateProjectDeploymentWorkflow"
        })
    void toolsThatTakeADeploymentIdRefuseADeploymentOfAnotherEnvironment(String toolName) {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacade(Environment.PRODUCTION);

        String result = getToolCallback(projectDeploymentFacade, toolName).call(
            "{\"workspaceId\": 42, \"environment\": \"DEVELOPMENT\", \"projectDeploymentId\": 7}");

        assertThat(result).contains("error", "PRODUCTION", "DEVELOPMENT");

        verify(projectDeploymentFacade, never()).deleteProjectDeployment(anyLong());
        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());
        verify(projectDeploymentFacade, never()).getProjectDeployment(anyLong());
    }

    @Test
    void toolsThatTakeADeploymentIdAcceptItsOwnEnvironment() {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacade(Environment.PRODUCTION);

        String result = getToolCallback(projectDeploymentFacade, "toggleProjectDeployment").call(
            """
                {"workspaceId": 42, "environment": "PRODUCTION", "projectDeploymentId": "7", "enabled": false}""");

        assertThat(result).doesNotContain("\"error\"");

        verify(projectDeploymentFacade).enableProjectDeployment(7L, false);
    }

    @Test
    void anApiKeyOfAnotherEnvironmentCannotChangeADeployment() {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacade(Environment.PRODUCTION);
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.DEVELOPMENT, 42L));

        String result = getToolCallback(projectDeploymentFacade, "deleteProjectDeployment").call(
            "{\"projectDeploymentId\": 7}");

        assertThat(result).contains("error", "PRODUCTION", "DEVELOPMENT");

        verify(projectDeploymentFacade, never()).deleteProjectDeployment(anyLong());
    }

    @Test
    void anApiKeyWhoseRoleCoversOnlyItsEnvironmentCanChangeADeployment() {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacade(Environment.PRODUCTION);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.PRODUCTION, 42L));

        String result = getToolCallback(projectDeploymentFacade, "toggleProjectDeployment").call(
            "{\"projectDeploymentId\": \"7\", \"enabled\": false}");

        assertThat(result).doesNotContain("\"error\"");

        verify(projectDeploymentFacade).enableProjectDeployment(7L, false);
        verify(projectDeploymentFacade, never()).getWorkspaceProjectDeployments(42L, null, null, null, false);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "getProjectDeployment", "updateProjectDeployment", "deleteProjectDeployment", "rollbackProjectDeployment",
            "toggleProjectDeployment", "updateProjectDeploymentWorkflow"
        })
    void anApiKeyIsToldThatADeploymentBelongsToAnotherEnvironment(String toolName) {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacade(Environment.DEVELOPMENT);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.PRODUCTION, 42L));

        String result = getToolCallback(projectDeploymentFacade, toolName).call("{\"projectDeploymentId\": 7}");

        assertThat(result).contains(
            "This project deployment belongs to the DEVELOPMENT environment, not to PRODUCTION.");

        verify(projectDeploymentFacade, never()).getWorkspaceProjectDeployments(42L, null, null, null, false);
        verify(projectDeploymentFacade, never()).getProjectDeployment(anyLong());
    }

    @Test
    void anApiKeyIsToldThatAnUnknownDeploymentIsNotInTheWorkspace() {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacade(Environment.PRODUCTION);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.PRODUCTION, 42L));

        String result = getToolCallback(projectDeploymentFacade, "deleteProjectDeployment").call(
            "{\"projectDeploymentId\": 8}");

        assertThat(result).contains("Project deployment 8 not found in the current workspace");

        verify(projectDeploymentFacade, never()).deleteProjectDeployment(anyLong());
    }

    @Test
    void aCallWithoutAnEnvironmentAsksForIt() {
        ProjectDeploymentFacade projectDeploymentFacade = projectDeploymentFacade(Environment.PRODUCTION);

        String result = getToolCallback(projectDeploymentFacade, "toggleProjectDeployment").call(
            "{\"workspaceId\": 42, \"projectDeploymentId\": 7, \"enabled\": false}");

        assertThat(result).contains("environment is required");

        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());
    }

    private ToolCallback getToolCallback(ProjectDeploymentFacade projectDeploymentFacade, String toolName) {
        Workspace workspace = new Workspace("test");

        workspace.setId(42L);

        when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(workspace));

        DeploymentToolCallbacksFactory deploymentToolCallbacksFactory = new DeploymentToolCallbacksFactory(
            projectDeploymentFacade, mock(ProjectFacade.class));

        McpServerToolCallbackContributor contributor = configuration.deploymentFlatCrudMcpContributor(
            presentFactory(deploymentToolCallbacksFactory), workspaceFacade);

        return contributor.getToolCallbacks()
            .stream()
            .filter(toolCallback -> {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                return toolName.equals(toolDefinition.name());
            })
            .findFirst()
            .orElseThrow();
    }

    private static ProjectDeploymentFacade projectDeploymentFacade(Environment environment) {
        ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);

        ProjectDeploymentDTO projectDeploymentDTO = ProjectDeploymentDTO.builder()
            .id(7L)
            .environment(environment)
            .projectId(5L)
            .projectVersion(3)
            .projectDeploymentWorkflows(List.of())
            .build();

        when(projectDeploymentFacade.getWorkspaceProjectDeployments(42L, null, null, null, false)).thenReturn(
            List.of(projectDeploymentDTO));
        when(
            projectDeploymentFacade.getWorkspaceProjectDeployments(
                42L, (long) environment.ordinal(), null, null, false)).thenReturn(List.of(projectDeploymentDTO));
        when(projectDeploymentFacade.fetchProjectDeploymentEnvironment(42L, 7L)).thenReturn(Optional.of(environment));
        when(projectDeploymentFacade.getProjectDeployment(7L)).thenReturn(projectDeploymentDTO);

        return projectDeploymentFacade;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DeploymentToolCallbacksFactory> presentFactory(
        DeploymentToolCallbacksFactory deploymentToolCallbacksFactory) {

        ObjectProvider<DeploymentToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(deploymentToolCallbacksFactory);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DeploymentToolCallbacksFactory> absentFactory() {
        return mock(ObjectProvider.class);
    }
}
