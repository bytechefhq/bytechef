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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.AddedWorkflow;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RollbackProjectDeploymentToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testRollbackReportsTheVersions() throws Exception {
        ProjectDeploymentFacade facade = deploymentFacade();

        JsonNode node = changeVersion(facade, 2);

        assertThat(node.get("projectDeploymentId")
            .asLong()).isEqualTo(7L);
        assertThat(node.get("projectVersion")
            .asInt()).isEqualTo(2);
        assertThat(node.get("previousProjectVersion")
            .asInt()).isEqualTo(3);
        assertThat(node.get("addedWorkflows")
            .isEmpty()).isTrue();

        verify(facade).changeProjectDeploymentVersion(7L, 2);
        verify(facade, never()).enableProjectDeploymentWorkflow(anyLong(), anyString(), anyBoolean());
    }

    @Test
    void testSwitchesOnOnlyTheNewWorkflowsThatMissNothing() throws Exception {
        ProjectDeploymentFacade facade = deploymentFacade();

        when(facade.changeProjectDeploymentVersion(7L, 4)).thenReturn(
            List.of(
                new AddedWorkflow("ready", "Ready", List.of()),
                new AddedWorkflow("unfinished", "Unfinished", List.of("slack connection of slack_1"))));

        JsonNode addedWorkflows = changeVersion(facade, 4).get("addedWorkflows");

        assertThat(addedWorkflows).isEqualTo(
            jsonMapper.readTree("""
                [
                    {"workflowId": "ready", "workflow": "Ready", "enabled": true, "missing": []},
                    {
                        "workflowId": "unfinished", "workflow": "Unfinished", "enabled": false,
                        "missing": ["slack connection of slack_1"]
                    }
                ]"""));

        verify(facade).enableProjectDeploymentWorkflow(7L, "ready", true);
        verify(facade, never()).enableProjectDeploymentWorkflow(7L, "unfinished", true);
    }

    @Test
    void testKeepsTheNewVersionWhenANewWorkflowCannotBeSwitchedOn() throws Exception {
        ProjectDeploymentFacade facade = deploymentFacade();

        when(facade.changeProjectDeploymentVersion(7L, 4)).thenReturn(
            List.of(
                new AddedWorkflow("rejected", "Rejected", List.of()), new AddedWorkflow("ready", "Ready", List.of())));
        doThrow(new ProviderException("Webhook limit reached"))
            .when(facade)
            .enableProjectDeploymentWorkflow(7L, "rejected", true);

        JsonNode node = changeVersion(facade, 4);

        assertThat(node.get("projectVersion")
            .asInt()).isEqualTo(4);

        JsonNode rejectedWorkflow = node.get("addedWorkflows")
            .get(0);

        assertThat(rejectedWorkflow.get("enabled")
            .asBoolean()).isFalse();
        assertThat(rejectedWorkflow.get("enableError")
            .asText()).isEqualTo("Webhook limit reached");

        verify(facade).enableProjectDeploymentWorkflow(7L, "ready", true);
    }

    @Test
    void testRefusesAVersionThatLoosensTheApprovalsOfAnAgent() {
        ProjectDeploymentFacade facade = deploymentFacade();

        when(facade.fetchAgentApprovalLockReason(42L, 7L, 2)).thenReturn(Optional.of("Locked"));

        JsonNode node = changeVersion(facade, 2);

        assertThat(node.toString()).isEqualTo("{\"error\":\"Locked\"}");

        verify(facade, never()).changeProjectDeploymentVersion(anyLong(), anyInt());
    }

    private static ProjectDeploymentFacade deploymentFacade() {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        when(facade.getProjectDeployment(7L)).thenReturn(
            ProjectDeploymentDTO.builder()
                .id(7L)
                .projectId(42L)
                .projectVersion(3)
                .environment(Environment.PRODUCTION)
                .enabled(true)
                .build());

        return facade;
    }

    private JsonNode changeVersion(ProjectDeploymentFacade facade, int projectVersion) {
        RollbackProjectDeploymentToolCallback callback = new RollbackProjectDeploymentToolCallback(facade);

        return jsonMapper.readTree(
            callback.call(
                "{\"projectDeploymentId\":\"7\",\"projectVersion\":%d}".formatted(projectVersion), toolContext()));
    }

    @Test
    void testRejectsRollbackToCurrentVersion() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        ProjectDeploymentDTO existing = ProjectDeploymentDTO.builder()
            .id(7L)
            .projectId(42L)
            .projectVersion(3)
            .environment(Environment.PRODUCTION)
            .enabled(true)
            .build();

        when(facade.getProjectDeployment(7L)).thenReturn(existing);

        RollbackProjectDeploymentToolCallback callback =
            new RollbackProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"projectVersion\":3}", toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("already on projectVersion=3");

        verify(facade, never()).changeProjectDeploymentVersion(anyLong(), anyInt());
    }

    @Test
    void testRejectsMissingId() throws Exception {
        RollbackProjectDeploymentToolCallback callback = new RollbackProjectDeploymentToolCallback(
            mock(ProjectDeploymentFacade.class));

        String result = callback.call("{\"projectVersion\":2}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("projectDeploymentId");
    }

    @Test
    void testRefusesDeploymentOutsideTheCurrentWorkspace() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        RollbackProjectDeploymentToolCallback callback =
            new RollbackProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"8\",\"projectVersion\":2}", toolContext());

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).contains("8", "not found in the current workspace");

        verify(facade, never()).getProjectDeployment(anyLong());
        verify(facade, never()).changeProjectDeploymentVersion(anyLong(), anyInt());
    }

    @Test
    void testRefusesWithoutWorkspaceContext() throws Exception {
        ProjectDeploymentFacade facade = workspaceFacade(7L);

        RollbackProjectDeploymentToolCallback callback =
            new RollbackProjectDeploymentToolCallback(facade);

        String result = callback.call("{\"projectDeploymentId\":\"7\",\"projectVersion\":2}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).contains("Workspace context unavailable");

        verify(facade, never()).getProjectDeployment(anyLong());
        verify(facade, never()).changeProjectDeploymentVersion(anyLong(), anyInt());
    }
}
