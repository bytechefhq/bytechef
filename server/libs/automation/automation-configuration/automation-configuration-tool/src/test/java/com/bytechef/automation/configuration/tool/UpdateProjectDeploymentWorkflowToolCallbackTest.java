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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO.ConnectionSettings;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO.InputSettings;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class UpdateProjectDeploymentWorkflowToolCallbackTest {

    private final ProjectDeploymentFacade projectDeploymentFacade = workspaceFacade(7L);
    private final UpdateProjectDeploymentWorkflowToolCallback toolCallback =
        new UpdateProjectDeploymentWorkflowToolCallback(projectDeploymentFacade);

    @BeforeEach
    void beforeEach() {
        mockDeployment(List.of());
    }

    @Test
    void testAddsTheMissingWorkflowWithItsConnectionsAndEnablesIt() {
        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "enabled": true, "connections": [
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "source_1", "connectionId": 11},
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "destination_1", "connectionId": 12}
                ]}""");

        assertThat(result).doesNotContain("\"error\"")
            .contains("\"workflowId\":\"workflow-1\"");

        ProjectDeploymentWorkflow projectDeploymentWorkflow = captureSave();

        assertThat(projectDeploymentWorkflow.getId()).isNull();
        assertThat(projectDeploymentWorkflow.getProjectDeploymentId()).isEqualTo(7L);
        assertThat(projectDeploymentWorkflow.getWorkflowId()).isEqualTo("workflow-1");
        assertThat(projectDeploymentWorkflow.isEnabled()).isTrue();
        assertThat(projectDeploymentWorkflow.getConnections()).containsExactlyInAnyOrder(
            new ProjectDeploymentWorkflowConnection(11L, "source_1", "dataStream_1"),
            new ProjectDeploymentWorkflowConnection(12L, "destination_1", "dataStream_1"));

        verify(projectDeploymentFacade, never()).updateProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testRefusesToEnableAWorkflowOfAVersionThatLoosensTheApprovalsOfAnAgent() {
        when(projectDeploymentFacade.fetchAgentApprovalLockReason(7L, Environment.STAGING))
            .thenReturn(Optional.of("Locked"));

        assertThat(call("{\"projectDeploymentId\": 7, \"workflowId\": \"workflow-1\", \"enabled\": true}"))
            .isEqualTo("{\"error\":\"Locked\"}");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testRefusesToEnableAWorkflowWithoutARequiredConnection() {
        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "enabled": true, "connections": [
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "source_1", "connectionId": 11}
                ]}""");

        assertThat(result).contains("error", "dataStream_1", "destination_1", "postgresql")
            .doesNotContain("source_1");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testRefusesToEnableAWorkflowWithoutARequiredInput() {
        when(projectDeploymentFacade.getProjectDeploymentWorkflowSettings(7L)).thenReturn(
            List.of(
                new ProjectDeploymentWorkflowSettingsDTO(
                    "workflow-1", "Contacts", false, List.of(),
                    List.of(new InputSettings("region", "Region", "string", true, false)))));

        String result = call("{\"projectDeploymentId\": 7, \"workflowId\": \"workflow-1\", \"enabled\": true}");

        assertThat(result).contains("error", "region");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testSavesConnectionsOfADisabledWorkflowOneByOne() {
        call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "connections": [
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "source_1", "connectionId": 11}
                ]}""");

        ProjectDeploymentWorkflow projectDeploymentWorkflow = captureSave();

        assertThat(projectDeploymentWorkflow.isEnabled()).isFalse();
        assertThat(projectDeploymentWorkflow.getConnections()).hasSize(1);
    }

    @Test
    void testKeepsWhatIsNotPassed() {
        mockDeployment(List.of(configuredWorkflow()));

        call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "inputs": {"limit": 20}, "connections": [
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "source_1", "connectionId": 13}
                ]}""");

        ProjectDeploymentWorkflow projectDeploymentWorkflow = captureSave();

        assertThat(projectDeploymentWorkflow.getId()).isEqualTo(21L);
        assertThat(projectDeploymentWorkflow.getVersion()).isEqualTo(2);
        assertThat(projectDeploymentWorkflow.isEnabled()).isTrue();
        assertThat(projectDeploymentWorkflow.getInputs()).isEqualTo(Map.of("region", "eu", "limit", 20));
        assertThat(projectDeploymentWorkflow.getConnections()).containsExactlyInAnyOrder(
            new ProjectDeploymentWorkflowConnection(13L, "source_1", "dataStream_1"),
            new ProjectDeploymentWorkflowConnection(12L, "destination_1", "dataStream_1"));
    }

    @Test
    void testSwitchesAWorkflowOffAndKeepsItsConnectionsAndInputs() {
        mockDeployment(List.of(configuredWorkflow()));

        String result = call("{\"projectDeploymentId\": 7, \"workflowId\": \"workflow-1\", \"enabled\": false}");

        assertThat(result).doesNotContain("\"error\"");

        ProjectDeploymentWorkflow projectDeploymentWorkflow = captureSave();

        assertThat(projectDeploymentWorkflow.isEnabled()).isFalse();
        assertThat(projectDeploymentWorkflow.getInputs()).isEqualTo(Map.of("region", "eu", "limit", 10));
        assertThat(projectDeploymentWorkflow.getConnections()).hasSize(2);
    }

    @Test
    void testRefusesAnInputTheWorkflowDoesNotHave() {
        String result = call(
            "{\"projectDeploymentId\": 7, \"workflowId\": \"workflow-1\", \"inputs\": {\"regoin\": \"eu\"}}");

        assertThat(result).contains("error", "regoin", "getProjectDeployment");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testRefusesToEnableAWorkflowWithABlankRequiredInput() {
        when(projectDeploymentFacade.getProjectDeploymentWorkflowSettings(7L)).thenReturn(
            List.of(
                new ProjectDeploymentWorkflowSettingsDTO(
                    "workflow-1", "Contacts", false, List.of(),
                    List.of(new InputSettings("region", "Region", "string", true, false)))));

        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "enabled": true, "inputs": {"region": " "}}""");

        assertThat(result).contains("error", "region");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testRefusesAConnectionTheWorkflowDoesNotUse() {
        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "connections": [
                    {"workflowNodeName": "slack_1", "workflowConnectionKey": "slack", "connectionId": 11}
                ]}""");

        assertThat(result).contains("error", "slack_1", "getProjectDeployment");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testRefusesAWorkflowTheDeploymentDoesNotContain() {
        String result = call("{\"projectDeploymentId\": 7, \"workflowId\": \"workflow-9\", \"enabled\": true}");

        assertThat(result).contains("error", "workflow-9");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testRefusesAnEmptyChange() {
        String result = call("{\"projectDeploymentId\": 7, \"workflowId\": \"workflow-1\"}");

        assertThat(result).contains("error", "connections", "inputs", "enabled");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testRefusesADeploymentOfAnotherWorkspace() {
        String result = call("{\"projectDeploymentId\": 8, \"workflowId\": \"workflow-1\", \"enabled\": true}");

        assertThat(result).contains("8", "not found in the current workspace");

        verify(projectDeploymentFacade, never()).saveProjectDeploymentWorkflow(any());
    }

    @Test
    void testExplainsADeniedChange() {
        doThrow(new AccessDeniedException("Connection 11 cannot be used by workflow workflow-1 in environment 0"))
            .when(projectDeploymentFacade)
            .saveProjectDeploymentWorkflow(any());

        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "connections": [
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "source_1", "connectionId": 11}
                ]}""");

        assertThat(result).contains("error", "permission", "connection");
    }

    @Test
    void testGetProjectDeploymentListsWhatEachWorkflowNeeds() {
        when(projectDeploymentFacade.getProjectDeploymentWorkflowSettings(7L)).thenReturn(
            List.of(
                new ProjectDeploymentWorkflowSettingsDTO(
                    "workflow-1", "Contacts", true,
                    List.of(new ConnectionSettings("dataStream_1", "source_1", "mysql", 1, true, 11L)),
                    List.of(new InputSettings("region", "Region", "string", false, true)))));

        GetProjectDeploymentToolCallback getProjectDeploymentToolCallback = new GetProjectDeploymentToolCallback(
            projectDeploymentFacade);

        String result = getProjectDeploymentToolCallback.call("{\"projectDeploymentId\": 7}", toolContext());

        Map<String, Object> resultMap = JsonUtils.readMap(result, Object.class);

        assertThat(resultMap).containsEntry("projectDeploymentId", 7)
            .containsEntry("environment", "STAGING")
            .containsEntry(
                "workflows",
                List.of(
                    Map.of(
                        "workflowId", "workflow-1", "label", "Contacts", "enabled", true,
                        "connections",
                        List.of(
                            Map.of(
                                "workflowNodeName", "dataStream_1", "workflowConnectionKey", "source_1",
                                "componentName", "mysql", "componentVersion", 1, "required", true, "connectionId",
                                11)),
                        "inputs",
                        List.of(
                            Map.of(
                                "name", "region", "label", "Region", "type", "string", "required", false, "valueSet",
                                true)))));
    }

    @Test
    void testGetProjectDeploymentRefusesADeploymentOfAnotherWorkspace() {
        GetProjectDeploymentToolCallback getProjectDeploymentToolCallback = new GetProjectDeploymentToolCallback(
            projectDeploymentFacade);

        String result = getProjectDeploymentToolCallback.call("{\"projectDeploymentId\": 8}", toolContext());

        assertThat(result).contains("not found in the current workspace");
    }

    @Test
    void testExplainsWhyTheTriggerCouldNotBeEnabled() {
        doThrow(
            new ExecutionException(
                new ProviderException(401, "Bad credentials"), ProjectDeploymentErrorType.PROJECT_NOT_PUBLISHED))
                    .when(projectDeploymentFacade)
                    .saveProjectDeploymentWorkflow(any());

        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "inputs": {"limit": 5}}""");

        assertThat(result)
            .contains("Workflow workflow-1 of project deployment 7 could not be changed: Bad credentials");
    }

    @Test
    void testHidesTheMessageOfAnUnexpectedFailure() {
        doThrow(new IllegalStateException("password=value-1")).when(projectDeploymentFacade)
            .saveProjectDeploymentWorkflow(any());

        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "inputs": {"limit": 5}}""");

        assertThat(result).contains("could not be changed: IllegalStateException")
            .doesNotContain("value-1");
    }

    private String call(String toolInput) {
        return toolCallback.call(toolInput, toolContext());
    }

    private ProjectDeploymentWorkflow captureSave() {
        ArgumentCaptor<ProjectDeploymentWorkflow> argumentCaptor = ArgumentCaptor.forClass(
            ProjectDeploymentWorkflow.class);

        verify(projectDeploymentFacade).saveProjectDeploymentWorkflow(argumentCaptor.capture());

        return argumentCaptor.getValue();
    }

    private void mockDeployment(List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflowDTOs) {
        when(projectDeploymentFacade.getProjectDeployment(7L)).thenReturn(
            ProjectDeploymentDTO.builder()
                .id(7L)
                .projectId(1L)
                .projectVersion(3)
                .environment(Environment.STAGING)
                .projectDeploymentWorkflows(projectDeploymentWorkflowDTOs)
                .version(5)
                .build());
        when(projectDeploymentFacade.getProjectDeploymentWorkflowSettings(7L)).thenReturn(
            List.of(
                new ProjectDeploymentWorkflowSettingsDTO(
                    "workflow-1", "Contacts", false,
                    List.of(
                        new ConnectionSettings("dataStream_1", "source_1", "mysql", 1, true, null),
                        new ConnectionSettings("dataStream_1", "destination_1", "postgresql", 1, true, null)),
                    List.of(
                        new InputSettings("region", "Region", "string", false, false),
                        new InputSettings("limit", "Limit", "integer", false, false)))));
    }

    private static ProjectDeploymentWorkflowDTO configuredWorkflow() {
        return new ProjectDeploymentWorkflowDTO(
            List.of(
                new ProjectDeploymentWorkflowConnection(11L, "source_1", "dataStream_1"),
                new ProjectDeploymentWorkflowConnection(12L, "destination_1", "dataStream_1")),
            null, null, Map.of("region", "eu", "limit", 10), true, 21L, null, null, null, null, null, 7L, null, 2,
            "workflow-1", "workflow-1-uuid");
    }
}
