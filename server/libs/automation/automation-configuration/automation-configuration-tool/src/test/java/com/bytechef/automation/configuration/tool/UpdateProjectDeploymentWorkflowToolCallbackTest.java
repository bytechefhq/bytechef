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

import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO.ConnectionSettings;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO.InputSettings;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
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

        ProjectDeploymentDTO projectDeploymentDTO = captureUpdate();

        assertThat(projectDeploymentDTO.id()).isEqualTo(7L);
        assertThat(projectDeploymentDTO.projectVersion()).isEqualTo(3);
        assertThat(projectDeploymentDTO.version()).isEqualTo(5);
        assertThat(projectDeploymentDTO.projectDeploymentWorkflows()).singleElement()
            .satisfies(projectDeploymentWorkflowDTO -> {
                assertThat(projectDeploymentWorkflowDTO.enabled()).isTrue();
                assertThat(projectDeploymentWorkflowDTO.connections()).containsExactlyInAnyOrder(
                    new ProjectDeploymentWorkflowConnection(11L, "source_1", "dataStream_1"),
                    new ProjectDeploymentWorkflowConnection(12L, "destination_1", "dataStream_1"));
            });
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

        verify(projectDeploymentFacade, never()).updateProjectDeployment(any(ProjectDeploymentDTO.class));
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

        verify(projectDeploymentFacade, never()).updateProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testSavesConnectionsOfADisabledWorkflowOneByOne() {
        call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "connections": [
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "source_1", "connectionId": 11}
                ]}""");

        ProjectDeploymentDTO projectDeploymentDTO = captureUpdate();

        assertThat(projectDeploymentDTO.projectDeploymentWorkflows()).singleElement()
            .satisfies(projectDeploymentWorkflowDTO -> {
                assertThat(projectDeploymentWorkflowDTO.enabled()).isFalse();
                assertThat(projectDeploymentWorkflowDTO.connections()).hasSize(1);
            });
    }

    @Test
    void testKeepsWhatIsNotPassedAndTheOtherWorkflows() {
        ProjectDeploymentWorkflowDTO otherWorkflowDTO = workflow(22L, "workflow-2", List.of(), Map.of(), true);

        mockDeployment(
            List.of(
                workflow(
                    21L, "workflow-1",
                    List.of(
                        new ProjectDeploymentWorkflowConnection(11L, "source_1", "dataStream_1"),
                        new ProjectDeploymentWorkflowConnection(12L, "destination_1", "dataStream_1")),
                    Map.of("region", "eu", "limit", 10), true),
                otherWorkflowDTO));

        call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "inputs": {"limit": 20}, "connections": [
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "source_1", "connectionId": 13}
                ]}""");

        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflowDTOs = captureUpdate().projectDeploymentWorkflows();

        assertThat(projectDeploymentWorkflowDTOs).hasSize(2)
            .contains(otherWorkflowDTO);
        assertThat(projectDeploymentWorkflowDTOs)
            .filteredOn(projectDeploymentWorkflowDTO -> "workflow-1".equals(projectDeploymentWorkflowDTO.workflowId()))
            .singleElement()
            .satisfies(projectDeploymentWorkflowDTO -> {
                assertThat(projectDeploymentWorkflowDTO.id()).isEqualTo(21L);
                assertThat(projectDeploymentWorkflowDTO.enabled()).isTrue();
                assertThat(projectDeploymentWorkflowDTO.inputs()).isEqualTo(Map.of("region", "eu", "limit", 20));
                assertThat(projectDeploymentWorkflowDTO.connections()).containsExactlyInAnyOrder(
                    new ProjectDeploymentWorkflowConnection(13L, "source_1", "dataStream_1"),
                    new ProjectDeploymentWorkflowConnection(12L, "destination_1", "dataStream_1"));
            });
    }

    @Test
    void testRefusesAConnectionTheWorkflowDoesNotUse() {
        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "connections": [
                    {"workflowNodeName": "slack_1", "workflowConnectionKey": "slack", "connectionId": 11}
                ]}""");

        assertThat(result).contains("error", "slack_1", "getProjectDeployment");

        verify(projectDeploymentFacade, never()).updateProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testRefusesAWorkflowTheDeploymentDoesNotContain() {
        String result = call("{\"projectDeploymentId\": 7, \"workflowId\": \"workflow-9\", \"enabled\": true}");

        assertThat(result).contains("error", "workflow-9");

        verify(projectDeploymentFacade, never()).updateProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testRefusesAnEmptyChange() {
        String result = call("{\"projectDeploymentId\": 7, \"workflowId\": \"workflow-1\"}");

        assertThat(result).contains("error", "connections", "inputs", "enabled");

        verify(projectDeploymentFacade, never()).updateProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testRefusesADeploymentOfAnotherWorkspace() {
        String result = call("{\"projectDeploymentId\": 8, \"workflowId\": \"workflow-1\", \"enabled\": true}");

        assertThat(result).contains("8", "not found in the current workspace");

        verify(projectDeploymentFacade, never()).updateProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testExplainsADeniedChange() {
        doThrow(new AccessDeniedException("Connection 11 cannot be used by workflow workflow-1 in environment 0"))
            .when(projectDeploymentFacade)
            .updateProjectDeployment(any(ProjectDeploymentDTO.class));

        String result = call(
            """
                {"projectDeploymentId": 7, "workflowId": "workflow-1", "connections": [
                    {"workflowNodeName": "dataStream_1", "workflowConnectionKey": "source_1", "connectionId": 11}
                ]}""");

        assertThat(result).contains("error", "permission", "connection");
    }

    @Test
    void testGetProjectDeploymentListsWhatEachWorkflowNeeds() {
        GetProjectDeploymentToolCallback getProjectDeploymentToolCallback = new GetProjectDeploymentToolCallback(
            projectDeploymentFacade);

        String result = getProjectDeploymentToolCallback.call("{\"projectDeploymentId\": 7}", toolContext());

        assertThat(result).contains(
            "\"projectDeploymentId\":7", "\"environment\":\"STAGING\"", "\"workflowId\":\"workflow-1\"",
            "\"workflowConnectionKey\":\"destination_1\"", "\"componentName\":\"postgresql\"",
            "\"name\":\"region\"");
    }

    @Test
    void testGetProjectDeploymentRefusesADeploymentOfAnotherWorkspace() {
        GetProjectDeploymentToolCallback getProjectDeploymentToolCallback = new GetProjectDeploymentToolCallback(
            projectDeploymentFacade);

        String result = getProjectDeploymentToolCallback.call("{\"projectDeploymentId\": 8}", toolContext());

        assertThat(result).contains("not found in the current workspace");
    }

    private String call(String toolInput) {
        return toolCallback.call(toolInput, toolContext());
    }

    private ProjectDeploymentDTO captureUpdate() {
        ArgumentCaptor<ProjectDeploymentDTO> argumentCaptor = ArgumentCaptor.forClass(ProjectDeploymentDTO.class);

        verify(projectDeploymentFacade).updateProjectDeployment(argumentCaptor.capture());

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
                    List.of(new InputSettings("region", "Region", "string", false, false)))));
    }

    private static ProjectDeploymentWorkflowDTO workflow(
        long id, String workflowId, List<ProjectDeploymentWorkflowConnection> connections, Map<String, ?> inputs,
        boolean enabled) {

        return new ProjectDeploymentWorkflowDTO(
            connections, null, null, inputs, enabled, id, null, null, null, null, null, 7L, null, 2, workflowId,
            workflowId + "-uuid");
    }
}
