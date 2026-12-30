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

import static com.bytechef.automation.configuration.tool.DeleteProjectDeploymentToolCallbackTest.toolContext;
import static com.bytechef.automation.configuration.tool.DeleteProjectDeploymentToolCallbackTest.workspaceFacade;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.text.ParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ToggleProjectDeploymentToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testEnableCallsFacadeWithTrue() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment(true, false);

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":true}", toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("projectDeploymentId")
            .asLong()).isEqualTo(7L);
        assertThat(node.get("enabled")
            .asBoolean()).isTrue();
        assertThat(node.get("enabledWorkflowCount")
            .asInt()).isEqualTo(1);
        assertThat(node.get("disabledWorkflowCount")
            .asInt()).isEqualTo(1);

        verify(facade).enableProjectDeployment(7L, 1);
    }

    @Test
    void testRefusesToEnableADeploymentWithoutAnEnabledWorkflow() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment(false);

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":true}", toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).contains("Project deployment 7 has no enabled workflow");

        verify(facade, never()).enableProjectDeployment(anyLong(), anyBoolean());
        verify(facade, never()).enableProjectDeployment(anyLong(), anyInt());
    }

    @Test
    void testRefusesToEnableAVersionThatLoosensTheApprovalsOfAnAgent() {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment(true);

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);
        when(facade.fetchAgentApprovalLockReason(42L, Environment.PRODUCTION, 1)).thenReturn(Optional.of("Locked"));

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        assertThat(callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":true}", toolContext()))
            .isEqualTo("{\"error\":\"Locked\"}");

        verify(facade, never()).enableProjectDeployment(anyLong(), anyBoolean());
        verify(facade, never()).enableProjectDeployment(anyLong(), anyInt());

        assertThat(callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":false}", toolContext()))
            .doesNotContain("error");
    }

    @Test
    void testDisableCallsFacadeWithFalse() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment(true);

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":false}", toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("enabled")
            .asBoolean()).isFalse();

        verify(facade).enableProjectDeployment(7L, false);
    }

    @Test
    void testDisablesADeploymentWithoutAnEnabledWorkflow() {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment(false);

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":false}", toolContext());

        assertThat(result).contains("\"enabled\":false");

        verify(facade).enableProjectDeployment(7L, false);
    }

    @Test
    void testRefusesToEnableADeploymentWithoutWorkflows() {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment();

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":true}", toolContext());

        assertThat(result).contains("Project deployment 7 contains no workflows");

        verify(facade, never()).enableProjectDeployment(anyLong(), anyBoolean());
        verify(facade, never()).enableProjectDeployment(anyLong(), anyInt());
    }

    @Test
    void testSaysWhyTheDeploymentCouldNotBeEnabled() {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment(true);

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);

        doThrow(new ProviderException(401, "Bad credentials"))
            .when(facade)
            .enableProjectDeployment(7L, 1);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":true}", toolContext());

        assertThat(result).contains("Project deployment 7 could not be enabled: ", "Bad credentials");
    }

    @Test
    void testSaysThatTheDeploymentWasChangedAfterTheCheck() {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment(true);

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);

        doThrow(
            new ConfigurationException(
                "Project deployment 7 was changed in the meantime. Try again.",
                new IllegalStateException("row version 3"), ProjectDeploymentErrorType.DEPLOYMENT_CHANGED))
                    .when(facade)
                    .enableProjectDeployment(7L, 1);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        assertThat(callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":true}", toolContext()))
            .isEqualTo(
                "{\"error\":\"Project deployment 7 could not be enabled: " +
                    "Project deployment 7 was changed in the meantime. Try again.\"}");
    }

    @Test
    void testReportsWhyATriggerCouldNotBeEnabled() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO projectDeployment = projectDeployment(true);

        when(facade.getProjectDeployment(7L)).thenReturn(projectDeployment);

        doThrow(
            new ExecutionException(
                new RuntimeException(
                    "CronExpression '0 0 0 9 ? * MON-FRI' is invalid.", new ParseException("Unexpected token", 0)),
                Map.of("token", "value-1"),
                ProjectDeploymentErrorType.PROJECT_NOT_PUBLISHED))
                    .when(facade)
                    .enableProjectDeployment(7L, 1);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":true}", toolContext());

        assertThat(result).contains(
            "Project deployment 7 could not be enabled: ", "CronExpression '0 0 0 9 ? * MON-FRI' is invalid.")
            .doesNotContain("RuntimeException", "value-1");
    }

    @Test
    void testRefusesDeploymentOutsideTheCurrentWorkspace() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"8\",\"enabled\":true}", toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).contains("8", "not found in the current workspace");

        verify(facade, never()).enableProjectDeployment(anyLong(), anyBoolean());
        verify(facade, never()).enableProjectDeployment(anyLong(), anyInt());
    }

    @Test
    void testRefusesWithoutWorkspaceContext() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"enabled\":true}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).contains("Workspace context unavailable");

        verify(facade, never()).enableProjectDeployment(anyLong(), anyBoolean());
        verify(facade, never()).enableProjectDeployment(anyLong(), anyInt());
    }

    @Test
    void testRejectsMissingEnabled() throws Exception {
        ToggleProjectDeploymentToolCallback callback = new ToggleProjectDeploymentToolCallback(
            mock(ProjectDeploymentFacade.class));

        String result = callback.call("{\"projectDeploymentId\":\"7\"}", toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("enabled");
    }

    private static ProjectDeploymentDTO projectDeployment(Boolean... enabledWorkflows) {
        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflows = Arrays.stream(enabledWorkflows)
            .map(enabled -> new ProjectDeploymentWorkflowDTO(
                List.of(), null, null, Map.of(), enabled, null, null, null, null, null, null, null, null, 0,
                "workflow", "workflow"))
            .toList();

        return ProjectDeploymentDTO.builder()
            .id(7L)
            .environment(Environment.PRODUCTION)
            .projectId(42L)
            .projectVersion(1)
            .projectDeploymentWorkflows(projectDeploymentWorkflows)
            .build();
    }
}
