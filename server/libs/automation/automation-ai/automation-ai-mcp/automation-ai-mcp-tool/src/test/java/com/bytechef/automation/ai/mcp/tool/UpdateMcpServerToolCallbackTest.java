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

package com.bytechef.automation.ai.mcp.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class UpdateMcpServerToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testSurfacesTheIncompleteMappingMessageWhenEnablementIsRejected() throws Exception {
        WorkspaceMcpServerFacade facade = mock(WorkspaceMcpServerFacade.class);

        when(facade.updateWorkspaceMcpServer(eq(7L), isNull(), eq(true), eq(Map.of())))
            .thenThrow(
                new ConfigurationException(
                    "MCP server has an incomplete tool mapping for: orders",
                    ProjectWorkflowErrorType.UPDATE_WORKFLOW));

        UpdateMcpServerToolCallback callback = new UpdateMcpServerToolCallback(
            mock(McpProjectFacade.class), mock(ProjectDeploymentFacade.class), facade);

        String result = callback.call("{\"mcpServerId\":\"7\",\"enabled\":true}", null);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).isEqualTo("MCP server has an incomplete tool mapping for: orders");
    }

    @Test
    void testReportsAMissingServerByItsIdWithoutTheExceptionText() throws Exception {
        WorkspaceMcpServerFacade facade = mock(WorkspaceMcpServerFacade.class);

        when(facade.updateWorkspaceMcpServer(eq(7L), isNull(), eq(true), eq(Map.of())))
            .thenThrow(new NoSuchElementException("row 7 missing in schema bytechef_000001"));

        UpdateMcpServerToolCallback callback = new UpdateMcpServerToolCallback(
            mock(McpProjectFacade.class), mock(ProjectDeploymentFacade.class), facade);

        String result = callback.call("{\"mcpServerId\":\"7\",\"enabled\":true}", null);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).isEqualTo("MCP server 7 not found. Check the id with listMcpServers.");
        assertThat(result).doesNotContain("bytechef_000001");
    }

    @Test
    void testEnablesServerLeavingNameUnchanged() throws Exception {
        WorkspaceMcpServerFacade facade = mock(WorkspaceMcpServerFacade.class);
        McpServer updated = mock(McpServer.class);

        when(updated.getId()).thenReturn(7L);
        when(updated.getName()).thenReturn("Existing name");
        when(updated.isEnabled()).thenReturn(true);
        when(facade.updateWorkspaceMcpServer(eq(7L), isNull(), eq(true), eq(Map.of()))).thenReturn(updated);

        UpdateMcpServerToolCallback callback = new UpdateMcpServerToolCallback(
            mock(McpProjectFacade.class), mock(ProjectDeploymentFacade.class), facade);

        String result = callback.call("{\"mcpServerId\":\"7\",\"enabled\":true}", null);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("mcpServerId")
            .asLong()).isEqualTo(7L);
        assertThat(node.get("enabled")
            .asBoolean()).isTrue();

        verify(facade).updateWorkspaceMcpServer(eq(7L), isNull(), eq(true), eq(Map.of()));
    }

    @Test
    void testRejectsWhenNoFieldSupplied() throws Exception {
        UpdateMcpServerToolCallback callback = new UpdateMcpServerToolCallback(
            mock(McpProjectFacade.class), mock(ProjectDeploymentFacade.class), mock(WorkspaceMcpServerFacade.class));

        String result = callback.call("{\"mcpServerId\":\"7\"}", null);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("at least one of name or enabled");
    }

    @Test
    void testRejectsNonNumericId() throws Exception {
        UpdateMcpServerToolCallback callback = new UpdateMcpServerToolCallback(
            mock(McpProjectFacade.class), mock(ProjectDeploymentFacade.class), mock(WorkspaceMcpServerFacade.class));

        String result = callback.call("{\"mcpServerId\":\"abc\",\"enabled\":true}", null);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("numeric id");
    }

    @Test
    void testRefusesToEnableAServerWhoseProjectLoosensTheApprovalsOfAnAgent() {
        McpProjectFacade mcpProjectFacade = mock(McpProjectFacade.class);
        ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
        WorkspaceMcpServerFacade workspaceMcpServerFacade = mock(WorkspaceMcpServerFacade.class);

        McpServer mcpServer = new McpServer("Support", PlatformType.AUTOMATION, Environment.PRODUCTION);

        mcpServer.setId(7L);

        when(mcpProjectFacade.getMcpServerMcpProjects(7L)).thenReturn(List.of(new McpProject(50L, 7L)));
        when(projectDeploymentFacade.fetchAgentApprovalLockReason(42L, Environment.PRODUCTION, 3))
            .thenReturn(Optional.of("Locked"));
        when(projectDeploymentFacade.getProjectDeployment(50L)).thenReturn(projectDeployment(50L));
        when(workspaceMcpServerFacade.getWorkspaceMcpServer(7L)).thenReturn(mcpServer);
        when(workspaceMcpServerFacade.updateWorkspaceMcpServer(7L, null, false, Map.of())).thenReturn(mcpServer);

        UpdateMcpServerToolCallback callback = new UpdateMcpServerToolCallback(
            mcpProjectFacade, projectDeploymentFacade, workspaceMcpServerFacade);

        assertThat(callback.call("{\"mcpServerId\":\"7\",\"enabled\":true}"))
            .isEqualTo("{\"error\":\"Locked\"}");

        verify(workspaceMcpServerFacade, never()).updateWorkspaceMcpServer(any(), any(), eq(true), any());

        assertThat(callback.call("{\"mcpServerId\":\"7\",\"enabled\":false}")).doesNotContain("error");
    }

    @Test
    void testEnablesOnlyTheProjectVersionsItChecked() {
        McpProjectFacade mcpProjectFacade = mock(McpProjectFacade.class);
        ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
        WorkspaceMcpServerFacade workspaceMcpServerFacade = mock(WorkspaceMcpServerFacade.class);

        when(mcpProjectFacade.getMcpServerMcpProjects(7L))
            .thenReturn(List.of(new McpProject(50L, 7L), new McpProject(51L, 7L)));
        when(projectDeploymentFacade.getProjectDeployment(50L)).thenReturn(projectDeployment(50L));
        when(projectDeploymentFacade.getProjectDeployment(51L)).thenReturn(projectDeployment(51L));
        when(workspaceMcpServerFacade.getWorkspaceMcpServer(7L))
            .thenReturn(new McpServer("Support", PlatformType.AUTOMATION, Environment.PRODUCTION));
        when(workspaceMcpServerFacade.updateWorkspaceMcpServer(7L, null, true, Map.of(50L, 3, 51L, 3)))
            .thenThrow(
                new ConfigurationException(
                    "Project deployment 51 was changed in the meantime. Try again.",
                    ProjectDeploymentErrorType.DEPLOYMENT_CHANGED));

        UpdateMcpServerToolCallback callback = new UpdateMcpServerToolCallback(
            mcpProjectFacade, projectDeploymentFacade, workspaceMcpServerFacade);

        assertThat(callback.call("{\"mcpServerId\":\"7\",\"enabled\":true}"))
            .isEqualTo("{\"error\":\"Project deployment 51 was changed in the meantime. Try again.\"}");
    }

    private static ProjectDeploymentDTO projectDeployment(long id) {
        return ProjectDeploymentDTO.builder()
            .id(id)
            .projectId(42L)
            .projectVersion(3)
            .build();
    }
}
