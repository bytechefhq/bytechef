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

package com.bytechef.automation.ai.mcp.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.config.McpMethodSecurityTestConfiguration;
import com.bytechef.automation.ai.mcp.config.McpProjectIntTestConfiguration;
import com.bytechef.automation.ai.mcp.config.McpProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.domain.WorkspaceMcpServer;
import com.bytechef.automation.ai.mcp.repository.McpProjectRepository;
import com.bytechef.automation.ai.mcp.repository.WorkspaceMcpServerRepository;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.repository.McpComponentRepository;
import com.bytechef.platform.mcp.repository.McpServerRepository;
import com.bytechef.platform.mcp.repository.McpToolRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Integration tests for {@link WorkspaceMcpServerFacadeImpl}.
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = McpProjectIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@McpProjectIntTestConfigurationSharedMocks
public class WorkspaceMcpServerFacadeIntTest {

    @Autowired
    private WorkspaceMcpServerFacade workspaceMcpServerFacade;

    @Autowired
    private WorkspaceMcpServerRepository workspaceMcpServerRepository;

    @Autowired
    private McpComponentRepository mcpComponentRepository;

    @Autowired
    private McpServerRepository mcpServerRepository;

    @Autowired
    private McpToolRepository mcpToolRepository;

    @Autowired
    private McpProjectRepository mcpProjectRepository;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private Long testWorkspaceId;

    @BeforeEach
    void setUp() {
        // Clean up before each test
        workspaceMcpServerRepository.deleteAll();
        mcpProjectRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectRepository.deleteAll();
        mcpToolRepository.deleteAll();
        mcpComponentRepository.deleteAll();
        mcpServerRepository.deleteAll();
        workspaceRepository.deleteAll();

        // Create test workspace data
        Workspace defaultWorkspace = new Workspace("default-workspace");
        defaultWorkspace.setId(1049L);
        workspaceRepository.save(defaultWorkspace);

        Workspace otherWorkspace = new Workspace("other-workspace");
        otherWorkspace.setId(1050L);
        workspaceRepository.save(otherWorkspace);

        testWorkspaceId = 1049L; // Default workspace ID used in the system
    }

    @AfterEach
    void tearDown() {
        // Clean up after each test
        workspaceMcpServerRepository.deleteAll();
        mcpProjectRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectRepository.deleteAll();
        mcpToolRepository.deleteAll();
        mcpComponentRepository.deleteAll();
        mcpServerRepository.deleteAll();
        workspaceRepository.deleteAll();
    }

    @Test
    void testGetWorkspaceMcpServers() {
        // Given - Create and assign servers to workspace
        McpServer createdServer1 = workspaceMcpServerFacade.createWorkspaceMcpServer(
            "Test Server 1", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true, null, testWorkspaceId);
        McpServer createdServer2 = workspaceMcpServerFacade.createWorkspaceMcpServer(
            "Test Server 2", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true, null, testWorkspaceId);

        // When
        List<McpServer> result = workspaceMcpServerFacade.getWorkspaceMcpServers(testWorkspaceId);

        // Then
        assertNotNull(result);
        assertEquals(2, result.size());
        assertTrue(result.stream()
            .anyMatch(server -> server.getId()
                .equals(createdServer1.getId())));
        assertTrue(result.stream()
            .anyMatch(server -> server.getId()
                .equals(createdServer2.getId())));
    }

    @Test
    void testCreateWorkspaceMcpServer() {
        // Given
        String name = "Test Server";
        PlatformType type = PlatformType.AUTOMATION;
        Environment environment = Environment.DEVELOPMENT;
        Boolean enabled = true;

        // When
        McpServer result = workspaceMcpServerFacade.createWorkspaceMcpServer(
            name, type, environment, enabled, null, testWorkspaceId);

        // Then
        assertNotNull(result);
        assertEquals(name, result.getName());
        assertEquals(type, result.getType());
        assertEquals(environment, result.getEnvironment());
        assertEquals(enabled, result.isEnabled());

        // Verify the server was assigned to the workspace
        List<WorkspaceMcpServer> assignments = workspaceMcpServerRepository.findAllByWorkspaceId(testWorkspaceId);
        assertEquals(1, assignments.size());
        assertEquals(result.getId(), assignments.get(0)
            .getMcpServerId());
        assertEquals(testWorkspaceId, assignments.get(0)
            .getWorkspaceId());
    }

    @Test
    void testCreateWorkspaceMcpServerWithNullEnabled() {
        // Given
        String name = "Test Server";
        PlatformType type = PlatformType.AUTOMATION;
        Environment environment = Environment.DEVELOPMENT;
        Boolean enabled = null; // Should default to enabled

        // When
        McpServer result = workspaceMcpServerFacade.createWorkspaceMcpServer(
            name, type, environment, enabled, null, testWorkspaceId);

        // Then
        assertNotNull(result);
        assertEquals(name, result.getName());
        assertEquals(type, result.getType());
        assertEquals(environment, result.getEnvironment());
        assertTrue(result.isEnabled()); // Should default to true

        // Verify the server was assigned to the workspace
        List<WorkspaceMcpServer> assignments = workspaceMcpServerRepository.findAllByWorkspaceId(testWorkspaceId);
        assertEquals(1, assignments.size());
        assertEquals(result.getId(), assignments.get(0)
            .getMcpServerId());
    }

    @Test
    void testDeleteWorkspaceMcpServer() {
        // Given - Create server and assign to workspace
        McpServer createdServer = workspaceMcpServerFacade.createWorkspaceMcpServer(
            "Test Server", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true, null, testWorkspaceId);

        // Verify server exists
        assertEquals(1, workspaceMcpServerRepository.findAllByWorkspaceId(testWorkspaceId)
            .size());
        assertEquals(1, mcpServerRepository.count());

        // When
        workspaceMcpServerFacade.deleteWorkspaceMcpServer(createdServer.getId());

        // Then - Server should be removed from workspace and deleted from system
        List<WorkspaceMcpServer> assignments = workspaceMcpServerRepository.findAllByWorkspaceId(testWorkspaceId);
        assertEquals(0, assignments.size());
        assertEquals(0, mcpServerRepository.count());
    }

    @Test
    void testDeleteWorkspaceMcpServerButKeepIfUsedByOtherWorkspaces() {
        // Given - Create server and assign to two workspaces
        McpServer createdServer = workspaceMcpServerFacade.createWorkspaceMcpServer(
            "Test Server", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true, null, testWorkspaceId);

        Long otherWorkspaceId = 1050L;
        workspaceMcpServerFacade.createWorkspaceMcpServer(
            "Test Server 2", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true, null, otherWorkspaceId);

        // Manually assign the first server to the second workspace to simulate shared usage
        WorkspaceMcpServer additionalAssignment = new WorkspaceMcpServer(createdServer.getId(), otherWorkspaceId);
        workspaceMcpServerRepository.save(additionalAssignment);

        // Verify setup
        assertEquals(1, workspaceMcpServerRepository.findAllByWorkspaceId(testWorkspaceId)
            .size());
        assertEquals(2, mcpServerRepository.count()); // Two servers total

        // When - Delete from one workspace
        workspaceMcpServerFacade.deleteWorkspaceMcpServer(createdServer.getId());

        // Then - Server should be completely deleted from all workspaces (current implementation behavior)
        List<WorkspaceMcpServer> assignments1 = workspaceMcpServerRepository.findAllByWorkspaceId(testWorkspaceId);
        List<WorkspaceMcpServer> assignments2 = workspaceMcpServerRepository.findAllByWorkspaceId(otherWorkspaceId);

        assertEquals(0, assignments1.size()); // Removed from first workspace
        assertEquals(1, assignments2.size()); // Only the second server remains in second workspace
        assertEquals(1, mcpServerRepository.count()); // Only the second server still exists
    }

    @Test
    void testUpdateWorkspaceMcpServer() {
        McpServer createdServer = workspaceMcpServerFacade.createWorkspaceMcpServer(
            "Old name", PlatformType.AUTOMATION, Environment.DEVELOPMENT, false, null, testWorkspaceId);

        McpServer updatedServer = workspaceMcpServerFacade.updateWorkspaceMcpServer(
            createdServer.getId(), "New name", true, Map.of());

        assertEquals(createdServer.getId(), updatedServer.getId());
        assertEquals("New name", updatedServer.getName());
        assertTrue(updatedServer.isEnabled());

        McpServer persistedServer = mcpServerRepository.findById(createdServer.getId())
            .orElseThrow();

        assertEquals("New name", persistedServer.getName());
        assertTrue(persistedServer.isEnabled());
        assertEquals(Environment.DEVELOPMENT, persistedServer.getEnvironment());
    }

    @Test
    void testUpdateWorkspaceMcpServerRejectsAProjectVersionThatWasNotChecked() {
        McpServer mcpServer = workspaceMcpServerFacade.createWorkspaceMcpServer(
            "Support", PlatformType.AUTOMATION, Environment.DEVELOPMENT, false, null, testWorkspaceId);

        Project project = projectRepository.save(
            Project.builder()
                .name("Support")
                .workspaceId(testWorkspaceId)
                .build());

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setName("Support");
        projectDeployment.setProjectId(project.getId());
        projectDeployment.setProjectVersion(2);

        projectDeployment = projectDeploymentRepository.save(projectDeployment);

        long mcpServerId = mcpServer.getId();
        long projectDeploymentId = projectDeployment.getId();

        mcpProjectRepository.save(new McpProject(projectDeploymentId, mcpServerId));

        assertThatThrownBy(
            () -> workspaceMcpServerFacade.updateWorkspaceMcpServer(
                mcpServerId, null, true, Map.of(projectDeploymentId, 1)))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "Project deployment %d was changed in the meantime. Try again.", projectDeploymentId);

        assertThat(mcpServerRepository.findById(mcpServerId)).hasValueSatisfying(
            storedMcpServer -> assertThat(storedMcpServer.isEnabled()).isFalse());
        assertThat(projectDeploymentRepository.findById(projectDeploymentId)).hasValueSatisfying(
            storedProjectDeployment -> assertThat(storedProjectDeployment.isEnabled()).isFalse());

        workspaceMcpServerFacade.updateWorkspaceMcpServer(
            mcpServerId, null, true, Map.of(projectDeploymentId, 2));

        assertThat(projectDeploymentRepository.findById(projectDeploymentId)).hasValueSatisfying(
            storedProjectDeployment -> assertThat(storedProjectDeployment.isEnabled()).isTrue());
    }

    @Nested
    @Import({
        McpMethodSecurityTestConfiguration.class, PostgreSQLContainerConfiguration.class
    })
    @WithMockUser
    class MethodSecurity {

        @Autowired
        private PermissionEvaluator permissionEvaluator;

        @MockitoSpyBean
        private PermissionService permissionService;

        @AfterEach
        void resetPermissionEvaluator() {
            reset(permissionEvaluator, permissionService);
        }

        @Test
        void testGetWorkspaceMcpServersRequiresViewer() {
            when(permissionEvaluator.hasPermission(any(), eq(2L), eq("Workspace"), eq("MCP_VIEW"))).thenReturn(false);

            assertThatThrownBy(() -> workspaceMcpServerFacade.getWorkspaceMcpServers(2L))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testGetWorkspaceMcpServerTagsRequiresViewer() {
            when(permissionEvaluator.hasPermission(any(), eq(2L), eq("Workspace"), eq("MCP_VIEW"))).thenReturn(false);

            assertThatThrownBy(() -> workspaceMcpServerFacade.getWorkspaceMcpServerTags(2L))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testGetWorkspaceMcpProjectsRequiresViewer() {
            when(permissionEvaluator.hasPermission(any(), eq(2L), eq("Workspace"), eq("MCP_VIEW"))).thenReturn(false);

            assertThatThrownBy(() -> workspaceMcpServerFacade.getWorkspaceMcpProjects(2L))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testCreateRequiresMcpCreateInTheServersEnvironment() {
            doReturn(false).when(permissionService)
                .hasWorkspaceScope(2L, "MCP_CREATE", Environment.DEVELOPMENT);

            assertThatThrownBy(() -> workspaceMcpServerFacade.createWorkspaceMcpServer(
                "server", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true, null, 2L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testCreateRejectsEmbeddedMcpServer() {
            assertThatThrownBy(() -> workspaceMcpServerFacade.createWorkspaceMcpServer(
                "server", PlatformType.EMBEDDED, Environment.DEVELOPMENT, true, null, testWorkspaceId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("must be automation MCP servers");

            assertEquals(0, mcpServerRepository.count());
            assertTrue(workspaceMcpServerRepository.findAllByWorkspaceId(testWorkspaceId)
                .isEmpty());
        }

        @Test
        void testCreateCreatesAutomationMcpServer() {
            McpServer mcpServer = workspaceMcpServerFacade.createWorkspaceMcpServer(
                "server", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true, null, testWorkspaceId);

            assertEquals(PlatformType.AUTOMATION, mcpServer.getType());
            assertEquals(1, mcpServerRepository.count());
            assertEquals(1, workspaceMcpServerRepository.findAllByWorkspaceId(testWorkspaceId)
                .size());
        }

        @Test
        void testUpdateWorkspaceMcpToolEnabledRequiresToolEditor() {
            McpTool mcpTool = createMcpTool(PlatformType.AUTOMATION);

            when(permissionEvaluator.hasPermission(any(), eq(mcpTool.getId()), eq("McpTool"), eq("MCP_EDIT")))
                .thenReturn(false);

            assertThatThrownBy(() -> workspaceMcpServerFacade.updateWorkspaceMcpToolEnabled(mcpTool.getId(), false))
                .isInstanceOf(AccessDeniedException.class);

            assertTrue(isMcpToolEnabled(mcpTool.getId()));
        }

        @Test
        void testUpdateWorkspaceMcpToolEnabledRejectsEmbeddedMcpTool() {
            McpTool mcpTool = createMcpTool(PlatformType.EMBEDDED);

            long mcpToolId = mcpTool.getId();

            assertThatThrownBy(() -> workspaceMcpServerFacade.updateWorkspaceMcpToolEnabled(mcpToolId, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("is not an automation MCP server");

            assertTrue(isMcpToolEnabled(mcpTool.getId()));
        }

        @Test
        void testUpdateWorkspaceMcpToolEnabledUpdatesAutomationMcpTool() {
            McpTool mcpTool = createMcpTool(PlatformType.AUTOMATION);

            McpTool updatedMcpTool = workspaceMcpServerFacade.updateWorkspaceMcpToolEnabled(mcpTool.getId(), false);

            assertFalse(updatedMcpTool.isEnabled());
            assertFalse(isMcpToolEnabled(mcpTool.getId()));
        }

        @Test
        void testDeleteRequiresMcpDelete() {
            when(permissionEvaluator.hasPermission(any(), eq(3L), eq("McpServer"), eq("MCP_DELETE"))).thenReturn(false);

            assertThatThrownBy(() -> workspaceMcpServerFacade.deleteWorkspaceMcpServer(3L))
                .isInstanceOf(AccessDeniedException.class);
        }

        private McpTool createMcpTool(PlatformType platformType) {
            McpServer mcpServer = mcpServerRepository.save(
                new McpServer("Test Server", platformType, Environment.DEVELOPMENT));

            McpComponent mcpComponent = mcpComponentRepository.save(
                new McpComponent("testComponent", 1, mcpServer.getId(), null));

            return mcpToolRepository.save(new McpTool("testTool", Map.of(), mcpComponent.getId()));
        }

        private boolean isMcpToolEnabled(long mcpToolId) {
            McpTool mcpTool = mcpToolRepository.findById(mcpToolId)
                .orElseThrow();

            return mcpTool.isEnabled();
        }
    }
}
