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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.automation.ai.mcp.config.McpIntTestWorkflows;
import com.bytechef.automation.ai.mcp.config.McpMethodSecurityTestConfiguration;
import com.bytechef.automation.ai.mcp.config.McpProjectIntTestConfiguration;
import com.bytechef.automation.ai.mcp.config.McpProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.domain.WorkspaceMcpServer;
import com.bytechef.automation.ai.mcp.repository.McpProjectRepository;
import com.bytechef.automation.ai.mcp.repository.McpProjectWorkflowRepository;
import com.bytechef.automation.ai.mcp.repository.WorkspaceMcpServerRepository;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.ownership.OwnerContributorMissingException;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectDeploymentWorkflowRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipServiceImpl;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.dto.WorkflowConfigurationDTO;
import com.bytechef.platform.configuration.dto.WorkflowConfigurationDTO.WorkflowConnectionDTO;
import com.bytechef.platform.configuration.dto.WorkflowToolParametersDTO;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.repository.McpServerRepository;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = McpProjectIntTestConfiguration.class, properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
@McpProjectIntTestConfigurationSharedMocks
class McpProjectFacadeIntTest {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private McpProjectFacade mcpProjectFacade;

    @Autowired
    private McpProjectRepository mcpProjectRepository;

    @Autowired
    private McpProjectWorkflowRepository mcpProjectWorkflowRepository;

    @Autowired
    private McpServerRepository mcpServerRepository;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectRepository projectRepository;

    @MockitoSpyBean
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowRepository projectDeploymentWorkflowRepository;

    @MockitoSpyBean
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private TriggerExecutionService triggerExecutionService;

    @Autowired
    private TriggerLifecycleFacade triggerLifecycleFacade;

    @Autowired
    private WorkspaceMcpServerRepository workspaceMcpServerRepository;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceConnectionService workspaceConnectionService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    private Project project;
    private ProjectDeployment projectDeployment;
    private McpServer mcpServer;
    private String workflowId1;
    private String workflowId2;
    private String workflowId3;
    private UUID workflowUuid1;

    @BeforeEach
    void beforeEach() {
        Category category = categoryRepository.save(new Category("test-category"));
        Workspace workspace = workspaceRepository.save(new Workspace("test-workspace"));

        mcpServer = saveMcpServer("test-server", Environment.DEVELOPMENT, workspace.getId());

        project = Project.builder()
            .categoryId(category.getId())
            .description("test-project")
            .name("test-project")
            .workspaceId(workspace.getId())
            .build();

        project.publish("v1");
        project.publish("v2");

        project = projectRepository.save(project);

        workflowId1 = McpIntTestWorkflows.createNewWorkflowCallWorkflow(workflowService);
        workflowId2 = McpIntTestWorkflows.createNewWorkflowCallWorkflow(workflowService);
        workflowId3 = McpIntTestWorkflows.createNewWorkflowCallWorkflow(workflowService);
        workflowUuid1 = UUID.randomUUID();

        projectWorkflowRepository.saveAll(
            List.of(
                new ProjectWorkflow(project.getId(), 1, workflowId1, workflowUuid1),
                new ProjectWorkflow(project.getId(), 1, workflowId2, UUID.randomUUID()),
                new ProjectWorkflow(project.getId(), 2, workflowId3, UUID.randomUUID())));

        projectDeployment = new ProjectDeployment();
        projectDeployment.setName("test-deployment");
        projectDeployment.setDescription("test deployment");
        projectDeployment.setEnabled(true);
        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setProjectId(project.getId());
        projectDeployment.setProjectVersion(1);
        projectDeployment.setUuid(UUID.randomUUID());

        projectDeployment = projectDeploymentRepository.save(projectDeployment);
    }

    @AfterEach
    void afterEach() {
        mcpProjectWorkflowRepository.deleteAll();
        mcpProjectRepository.deleteAll();
        workspaceMcpServerRepository.deleteAll();
        projectDeploymentWorkflowRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectWorkflowRepository.deleteAll();
        projectRepository.deleteAll();
        workspaceConnectionRepository.deleteAll();
        workspaceRepository.deleteAll();
        categoryRepository.deleteAll();
        mcpServerRepository.deleteAll();

        McpIntTestWorkflows.deleteWorkflows(workflowService, List.of(workflowId1, workflowId2, workflowId3));
    }

    @Test
    void testCreateMcpProject() {
        List<String> selectedWorkflowIds = List.of(workflowId1, workflowId2);

        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, selectedWorkflowIds);

        assertThat(mcpProject).isNotNull();
        assertThat(mcpProject.getId()).isNotNull();
        assertThat(mcpProject.getMcpServerId()).isEqualTo(mcpServer.getId());
        assertThat(mcpProject.getProjectDeploymentId()).isNotNull();
        assertThat(mcpProjectRepository.findById(mcpProject.getId())).isPresent();
    }

    @Test
    void testCreateMcpProjectNamesItsDeploymentAfterTheServerAndHidesIt() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        ProjectDeployment mcpProjectDeployment = projectDeploymentService.getProjectDeployment(
            mcpProject.getProjectDeploymentId());

        assertThat(mcpProjectDeployment.getName()).isEqualTo(mcpServer.getName());
        assertThat(projectDeploymentService.getProjectDeployments(null, null, null, null, null))
            .extracting(ProjectDeployment::getId)
            .containsExactly(projectDeployment.getId());
    }

    @Test
    void testStartupCheckFindsTheMcpServerRowsInTheOwnerTable() {
        mcpProjectFacade.createMcpProject(mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        ProjectOwnershipServiceImpl projectOwnershipService = new ProjectOwnershipServiceImpl(
            jdbcClient, List.of(), List.of());

        assertThatThrownBy(projectOwnershipService::afterSingletonsInstantiated)
            .isInstanceOfSatisfying(
                OwnerContributorMissingException.class,
                exception -> assertThat(exception.getProjectDeploymentOwners())
                    .contains(ProjectDeploymentOwner.MCP_SERVER));
    }

    @Test
    void testCreateMcpProjectRejectsWorkflowWithoutCallableTrigger() {
        String webhookWorkflowId = createProjectVersionWebhookWorkflow();
        long mcpServerId = mcpServer.getId();
        long projectId = project.getId();
        List<String> selectedWorkflowIds = List.of(workflowId1, webhookWorkflowId);

        try {
            assertThatThrownBy(() -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 1, selectedWorkflowIds))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(webhookWorkflowId)
                .hasMessageContaining("New Workflow Call");

            assertThat(mcpProjectRepository.count()).isZero();
        } finally {
            McpIntTestWorkflows.deleteWorkflows(workflowService, List.of(webhookWorkflowId));
        }
    }

    @Test
    void testUpdateMcpProjectRejectsAddedWorkflowWithoutCallableTrigger() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        String webhookWorkflowId = createProjectVersionWebhookWorkflow();
        long mcpProjectId = mcpProject.getId();
        List<String> selectedWorkflowIds = List.of(workflowId1, webhookWorkflowId);

        try {
            assertThatThrownBy(() -> mcpProjectFacade.updateMcpProject(mcpProjectId, selectedWorkflowIds))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(webhookWorkflowId)
                .hasMessageContaining("New Workflow Call");

            assertThat(mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProjectId)).hasSize(1);
        } finally {
            McpIntTestWorkflows.deleteWorkflows(workflowService, List.of(webhookWorkflowId));
        }
    }

    @Test
    void testCreateMcpProjectUsesMcpServerEnvironment() {
        McpServer productionMcpServer = saveMcpServer(
            "production-server", Environment.PRODUCTION, project.getWorkspaceId());

        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            productionMcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        ProjectDeployment mcpProjectDeployment = projectDeploymentRepository
            .findById(mcpProject.getProjectDeploymentId())
            .orElseThrow();

        assertThat(mcpProjectDeployment.getEnvironment()).isEqualTo(Environment.PRODUCTION);
    }

    @Test
    void testCreateMcpProjectEnablesTheProjectDeployment() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        ProjectDeployment mcpProjectDeployment = projectDeploymentRepository
            .findById(mcpProject.getProjectDeploymentId())
            .orElseThrow();

        assertThat(mcpProjectDeployment.isEnabled()).isTrue();
    }

    @Test
    void testCreateMcpProjectEmptyWorkflowList() {
        List<String> selectedWorkflowIds = List.of();

        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, selectedWorkflowIds);

        assertThat(mcpProject).isNotNull();
        assertThat(mcpProject.getId()).isNotNull();
        assertThat(mcpProject.getMcpServerId()).isEqualTo(mcpServer.getId());
        assertThat(mcpProject.getProjectDeploymentId()).isNotNull();
    }

    @Test
    void testCreateMcpProjectMultipleVersions() {
        McpProject mcpProject1 = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        McpProject mcpProject2 = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 2, List.of(workflowId3));

        assertThat(mcpProject1).isNotNull();
        assertThat(mcpProject2).isNotNull();
        assertThat(mcpProject1.getId()).isNotEqualTo(mcpProject2.getId());
        assertThat(mcpProject1.getMcpServerId()).isEqualTo(mcpServer.getId());
        assertThat(mcpProject2.getMcpServerId()).isEqualTo(mcpServer.getId());
        assertThat(mcpProject1.getProjectDeploymentId()).isNotEqualTo(mcpProject2.getProjectDeploymentId());
    }

    @Test
    void testUpdateMcpProjectAddWorkflow() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        McpProject updatedMcpProject = mcpProjectFacade.updateMcpProject(
            mcpProject.getId(), List.of(workflowId1, workflowId2));

        assertThat(updatedMcpProject).isNotNull();
        assertThat(updatedMcpProject.getId()).isEqualTo(mcpProject.getId());

        List<McpProjectWorkflow> mcpProjectWorkflows =
            mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId());

        assertThat(mcpProjectWorkflows).hasSize(2);
    }

    @Test
    void testUpdateMcpProjectRemoveWorkflow() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1, workflowId2));

        List<McpProjectWorkflow> mcpProjectWorkflowsBefore =
            mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId());

        assertThat(mcpProjectWorkflowsBefore).hasSize(2);

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), any(), any(), any(), eq(PlatformType.AUTOMATION), any(), eq(false), eq(0)))
                    .thenReturn(Page.empty());

        mcpProjectFacade.updateMcpProject(mcpProject.getId(), List.of(workflowId1));

        List<McpProjectWorkflow> mcpProjectWorkflowsAfter =
            mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId());

        assertThat(mcpProjectWorkflowsAfter).hasSize(1);

        verify(principalJobService).getJobIds(
            eq(Job.Status.STARTED), any(), any(), eq(List.of(mcpProject.getProjectDeploymentId())),
            eq(PlatformType.AUTOMATION), eq(List.of(workflowId2)), eq(false), eq(0));
    }

    @Test
    void testUpdateMcpProjectDisablesARemovedWorkflowBeforeDeletingIt() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        long projectDeploymentId = mcpProject.getProjectDeploymentId();

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), any(), any(), any(), eq(PlatformType.AUTOMATION), any(), eq(false), eq(0)))
                    .thenReturn(Page.empty());

        mcpProjectFacade.updateMcpProject(mcpProject.getId(), List.of());

        InOrder inOrder = inOrder(projectDeploymentFacade, projectDeploymentWorkflowService);

        inOrder.verify(projectDeploymentFacade)
            .enableProjectDeploymentWorkflow(projectDeploymentId, workflowId1, false);
        inOrder.verify(projectDeploymentWorkflowService)
            .delete(projectDeploymentWorkflow.getId());

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId)).isEmpty();
        assertThat(mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId())).isEmpty();
    }

    @Test
    void testUpdateMcpProjectUnchangedWorkflows() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1, workflowId2));

        List<McpProjectWorkflow> mcpProjectWorkflowsBefore =
            mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId());

        assertThat(mcpProjectWorkflowsBefore).hasSize(2);

        mcpProjectFacade.updateMcpProject(mcpProject.getId(), List.of(workflowId1, workflowId2));

        List<McpProjectWorkflow> mcpProjectWorkflowsAfter =
            mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId());

        assertThat(mcpProjectWorkflowsAfter).hasSize(2);
    }

    @Test
    void testCreateMcpProjectStoresToolParameters() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1, workflowId2), List.of(),
            List.of(new WorkflowToolParametersDTO(workflowId1, Map.of("toolName", "first_tool"))));

        Map<String, McpProjectWorkflow> mcpProjectWorkflowMap = getMcpProjectWorkflowsByWorkflowId(mcpProject);

        assertThat(mcpProjectWorkflowMap.get(workflowId1)
            .getParameters()).isEqualTo(Map.of("toolName", "first_tool"));
        assertThat(mcpProjectWorkflowMap.get(workflowId2)
            .getParameters()).isNullOrEmpty();
    }

    @Test
    void testUpdateMcpProjectStoresToolParametersForNewAndExistingWorkflows() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

        mcpProjectFacade.updateMcpProject(
            mcpProject.getId(), List.of(workflowId1, workflowId2), List.of(),
            List.of(
                new WorkflowToolParametersDTO(workflowId1, Map.of("toolName", "kept_tool")),
                new WorkflowToolParametersDTO(workflowId2, Map.of("toolName", "added_tool"))));

        Map<String, McpProjectWorkflow> mcpProjectWorkflowMap = getMcpProjectWorkflowsByWorkflowId(mcpProject);

        assertThat(mcpProjectWorkflowMap.get(workflowId1)
            .getParameters()).isEqualTo(Map.of("toolName", "kept_tool"));
        assertThat(mcpProjectWorkflowMap.get(workflowId2)
            .getParameters()).isEqualTo(Map.of("toolName", "added_tool"));
    }

    @Test
    void testUpdateMcpProjectLeavesParametersOfWorkflowsWithoutToolParameters() {
        McpProject mcpProject = mcpProjectFacade.createMcpProject(
            mcpServer.getId(), project.getId(), 1, List.of(workflowId1, workflowId2), List.of(),
            List.of(
                new WorkflowToolParametersDTO(workflowId1, Map.of("toolName", "first_tool")),
                new WorkflowToolParametersDTO(workflowId2, Map.of("toolName", "second_tool"))));

        mcpProjectFacade.updateMcpProject(
            mcpProject.getId(), List.of(workflowId1, workflowId2), List.of(),
            List.of(new WorkflowToolParametersDTO(workflowId2, Map.of("toolName", "renamed_tool"))));

        Map<String, McpProjectWorkflow> mcpProjectWorkflowMap = getMcpProjectWorkflowsByWorkflowId(mcpProject);

        assertThat(mcpProjectWorkflowMap.get(workflowId1)
            .getParameters()).isEqualTo(Map.of("toolName", "first_tool"));
        assertThat(mcpProjectWorkflowMap.get(workflowId2)
            .getParameters()).isEqualTo(Map.of("toolName", "renamed_tool"));
    }

    private Map<String, McpProjectWorkflow> getMcpProjectWorkflowsByWorkflowId(McpProject mcpProject) {
        Map<Long, String> workflowIdMap = new HashMap<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(mcpProject.getProjectDeploymentId())) {

            workflowIdMap.put(projectDeploymentWorkflow.getId(), projectDeploymentWorkflow.getWorkflowId());
        }

        Map<String, McpProjectWorkflow> mcpProjectWorkflowMap = new HashMap<>();

        for (McpProjectWorkflow mcpProjectWorkflow : mcpProjectWorkflowRepository
            .findAllByMcpProjectId(mcpProject.getId())) {

            mcpProjectWorkflowMap.put(
                workflowIdMap.get(mcpProjectWorkflow.getProjectDeploymentWorkflowId()), mcpProjectWorkflow);
        }

        return mcpProjectWorkflowMap;
    }

    @Test
    void testDeleteMcpProject() {
        McpProject mcpProject = new McpProject(projectDeployment.getId(), mcpServer.getId());

        mcpProject = mcpProjectRepository.save(mcpProject);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setProjectDeploymentId(projectDeployment.getId());
        projectDeploymentWorkflow.setWorkflowId(workflowId1);

        projectDeploymentWorkflow = projectDeploymentWorkflowRepository.save(projectDeploymentWorkflow);

        McpProjectWorkflow workflow1 = new McpProjectWorkflow(mcpProject.getId(), projectDeploymentWorkflow.getId());

        mcpProjectWorkflowRepository.save(workflow1);

        projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setProjectDeploymentId(projectDeployment.getId());
        projectDeploymentWorkflow.setWorkflowId(workflowId2);

        projectDeploymentWorkflow = projectDeploymentWorkflowRepository.save(projectDeploymentWorkflow);

        McpProjectWorkflow workflow2 = new McpProjectWorkflow(mcpProject.getId(), projectDeploymentWorkflow.getId());

        mcpProjectWorkflowRepository.save(workflow2);

        assertThat(mcpProjectRepository.findById(mcpProject.getId())).isPresent();

        List<McpProjectWorkflow> mcpProjectWorkflows =
            mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId());
        assertThat(mcpProjectWorkflows).hasSize(2);

        mcpProjectFacade.deleteMcpProject(mcpProject.getId());

        assertThat(mcpProjectRepository.findById(mcpProject.getId())).isNotPresent();

        List<McpProjectWorkflow> remainingWorkflows =
            mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId());
        assertThat(remainingWorkflows).isEmpty();
    }

    @Nested
    @Import({
        McpMethodSecurityTestConfiguration.class, PostgreSQLContainerConfiguration.class
    })
    @WithMockUser
    class MethodSecurity {

        @Autowired
        private PermissionEvaluator permissionEvaluator;

        @AfterEach
        void resetPermissionEvaluator() {
            reset(permissionEvaluator);
        }

        @Test
        void testCreateRequiresServerEditor() {
            when(permissionEvaluator.hasPermission(any(), eq(3L), eq("McpServer"), eq("MCP_EDIT"))).thenReturn(false);

            assertThatThrownBy(() -> mcpProjectFacade.createMcpProject(3L, 4L, 1, List.of()))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testCreateWithToolParametersRequiresServerEditor() {
            when(permissionEvaluator.hasPermission(any(), eq(3L), eq("McpServer"), eq("MCP_EDIT"))).thenReturn(false);

            assertThatThrownBy(() -> mcpProjectFacade.createMcpProject(3L, 4L, 1, List.of(), List.of(), List.of()))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testDeleteRequiresProjectEditor() {
            when(permissionEvaluator.hasPermission(any(), eq(5L), eq("McpProject"), eq("MCP_EDIT"))).thenReturn(false);

            assertThatThrownBy(() -> mcpProjectFacade.deleteMcpProject(5L))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testUpdateRequiresProjectEditor() {
            when(permissionEvaluator.hasPermission(any(), eq(5L), eq("McpProject"), eq("MCP_EDIT"))).thenReturn(false);

            assertThatThrownBy(() -> mcpProjectFacade.updateMcpProject(5L, List.of()))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testUpdateWithToolParametersRequiresProjectEditor() {
            when(permissionEvaluator.hasPermission(any(), eq(5L), eq("McpProject"), eq("MCP_EDIT"))).thenReturn(false);

            assertThatThrownBy(() -> mcpProjectFacade.updateMcpProject(5L, List.of(), List.of(), List.of()))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testCloneRequiresProjectEditorAndTargetServerEditor() {
            when(permissionEvaluator.hasPermission(any(), eq(5L), eq("McpProject"), eq("MCP_EDIT"))).thenReturn(false);

            assertThatThrownBy(() -> mcpProjectFacade.cloneMcpProject(5L, 6L, 1))
                .isInstanceOf(AccessDeniedException.class);

            reset(permissionEvaluator);

            when(permissionEvaluator.hasPermission(any(), eq(6L), eq("McpServer"), eq("MCP_EDIT"))).thenReturn(false);

            assertThatThrownBy(() -> mcpProjectFacade.cloneMcpProject(5L, 6L, 1))
                .isInstanceOf(AccessDeniedException.class);
        }
    }

    private String createProjectVersionWebhookWorkflow() {
        return createProjectWorkflow(
            """
                {
                    "label": "Webhook",
                    "triggers": [{"name": "trigger_1", "type": "webhook/v1/autoRespondWithHTTP200"}],
                    "tasks": []
                }
                """);
    }

    private String createProjectWorkflow(String definition) {
        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowRepository.save(new ProjectWorkflow(project.getId(), 1, workflow.getId(), UUID.randomUUID()));

        return workflow.getId();
    }

    private McpServer saveMcpServer(String name, Environment environment, Long workspaceId) {
        McpServer savedMcpServer = mcpServerRepository.save(
            new McpServer(name, PlatformType.AUTOMATION, environment));

        workspaceMcpServerRepository.save(new WorkspaceMcpServer(savedMcpServer.getId(), workspaceId));

        return savedMcpServer;
    }

    @Nested
    class WorkflowOwnership {

        @Test
        void testCreateMcpProjectRejectsAWorkflowOfAnotherProject() {
            Project otherProject = projectRepository.save(
                Project.builder()
                    .categoryId(project.getCategoryId())
                    .name("other-project")
                    .workspaceId(project.getWorkspaceId())
                    .build());

            projectWorkflowRepository.save(new ProjectWorkflow(otherProject.getId(), 1, "foreign", UUID.randomUUID()));

            long mcpProjectCount = mcpProjectRepository.count();
            long projectDeploymentCount = projectDeploymentRepository.count();
            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1, "foreign");

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 1, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("foreign");

            assertThat(mcpProjectRepository.count()).isEqualTo(mcpProjectCount);
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
            assertThat(projectDeploymentWorkflowRepository.count()).isZero();
        }

        @Test
        void testCreateMcpProjectRejectsAWorkflowOfAnotherProjectVersion() {
            long projectDeploymentCount = projectDeploymentRepository.count();
            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1);

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 2, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(workflowId1);

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
        }

        @Test
        void testUpdateMcpProjectRejectsAWorkflowOfAnotherProjectVersion() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 2, List.of(workflowId3));

            long projectDeploymentWorkflowCount = projectDeploymentWorkflowRepository.count();
            long mcpProjectId = mcpProject.getId();
            List<String> selectedWorkflowIds = List.of(workflowId3, workflowId1);

            assertThatThrownBy(() -> mcpProjectFacade.updateMcpProject(mcpProjectId, selectedWorkflowIds))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(workflowId1);

            assertThat(projectDeploymentWorkflowRepository.count()).isEqualTo(projectDeploymentWorkflowCount);
            assertThat(mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProject.getId())).hasSize(1);
        }
    }

    @Nested
    class ProjectVersionPublication {

        @Test
        void testCreateMcpProjectRejectsAnUnpublishedProject() {
            Project unpublishedProject = projectRepository.save(
                Project.builder()
                    .categoryId(project.getCategoryId())
                    .name("unpublished-project")
                    .workspaceId(project.getWorkspaceId())
                    .build());

            projectWorkflowRepository.save(
                new ProjectWorkflow(unpublishedProject.getId(), 1, "unpublished", UUID.randomUUID()));

            long projectDeploymentCount = projectDeploymentRepository.count();
            long mcpServerId = mcpServer.getId();
            long projectId = unpublishedProject.getId();
            List<String> selectedWorkflowIds = List.of("unpublished");

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 1, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Project " + projectId + " is not published");

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
            assertThat(projectDeploymentWorkflowRepository.count()).isZero();
        }

        @Test
        void testCreateMcpProjectRejectsTheDraftProjectVersion() {
            projectWorkflowRepository.save(new ProjectWorkflow(project.getId(), 3, "draft", UUID.randomUUID()));

            long projectDeploymentCount = projectDeploymentRepository.count();
            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of("draft");

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 3, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Version 3 of project " + projectId + " is not published");

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
            assertThat(projectDeploymentWorkflowRepository.count()).isZero();
        }

        @Test
        void testCreateMcpProjectRejectsAProjectVersionThatDoesNotExist() {
            long projectDeploymentCount = projectDeploymentRepository.count();
            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();

            assertThatThrownBy(() -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 9, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Version 9 of project " + projectId + " is not published");

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
        }

        @Test
        void testCreateMcpProjectAcceptsAPublishedProjectVersion() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 2, List.of(workflowId3));

            assertThat(mcpProjectRepository.findById(mcpProject.getId())).isPresent();
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                mcpProject.getProjectDeploymentId()))
                    .extracting(ProjectDeploymentWorkflow::getWorkflowId)
                    .containsExactly(workflowId3);
        }

        @Test
        void testCloneMcpProjectRejectsAnUnpublishedProject() {
            Project unpublishedProject = projectRepository.save(
                Project.builder()
                    .categoryId(project.getCategoryId())
                    .name("unpublished-project")
                    .workspaceId(project.getWorkspaceId())
                    .build());

            ProjectDeployment unpublishedProjectDeployment = new ProjectDeployment();

            unpublishedProjectDeployment.setEnvironment(Environment.DEVELOPMENT);
            unpublishedProjectDeployment.setName("unpublished-deployment");
            unpublishedProjectDeployment.setProjectId(unpublishedProject.getId());
            unpublishedProjectDeployment.setProjectVersion(1);
            unpublishedProjectDeployment.setUuid(UUID.randomUUID());

            unpublishedProjectDeployment = projectDeploymentRepository.save(unpublishedProjectDeployment);

            McpProject sourceMcpProject = mcpProjectRepository.save(
                new McpProject(unpublishedProjectDeployment.getId(), mcpServer.getId()));

            McpServer targetMcpServer = saveMcpServer(
                "target-server", Environment.DEVELOPMENT, project.getWorkspaceId());

            long projectDeploymentCount = projectDeploymentRepository.count();
            long sourceMcpProjectId = sourceMcpProject.getId();
            long targetMcpServerId = targetMcpServer.getId();

            assertThatThrownBy(() -> mcpProjectFacade.cloneMcpProject(sourceMcpProjectId, targetMcpServerId, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("is not published");

            assertThat(mcpProjectRepository.count()).isEqualTo(1);
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
        }
    }

    @Nested
    class ConnectionResolution {

        @Test
        void testCreateMcpProjectPersistsTheTestConfigurationConnectionOnTheSystemDeploymentWorkflow() {
            String draftWorkflowId = McpIntTestWorkflows.createNewWorkflowCallWorkflow(workflowService);

            try {
                projectWorkflowRepository.save(new ProjectWorkflow(project.getId(), 3, draftWorkflowId, workflowUuid1));

                stubRequiredSlackConnection();
                stubWorkflowTestConfiguration(draftWorkflowId, 77L);
                stubConnection(77L, "slack", Environment.DEVELOPMENT);

                McpProject mcpProject = mcpProjectFacade.createMcpProject(
                    mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

                assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                    mcpProject.getProjectDeploymentId()))
                        .singleElement()
                        .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.getConnections())
                            .singleElement()
                            .satisfies(connection -> {
                                assertThat(connection.getConnectionId()).isEqualTo(77L);
                                assertThat(connection.getWorkflowConnectionKey()).isEqualTo("slack");
                                assertThat(connection.getWorkflowNodeName()).isEqualTo("newWorkflowCall_1");
                            }));
            } finally {
                McpIntTestWorkflows.deleteWorkflows(workflowService, List.of(draftWorkflowId));
            }
        }

        @Test
        void testCreateMcpProjectCopiesTheTestConfigurationConnectionOfTheServerEnvironment() {
            String draftWorkflowId = McpIntTestWorkflows.createNewWorkflowCallWorkflow(workflowService);

            try {
                projectWorkflowRepository.save(new ProjectWorkflow(project.getId(), 3, draftWorkflowId, workflowUuid1));

                McpServer productionMcpServer = saveMcpServer(
                    "production-server", Environment.PRODUCTION, project.getWorkspaceId());

                stubRequiredSlackConnection();
                stubWorkflowTestConfiguration(draftWorkflowId, Environment.PRODUCTION, 77L);
                stubConnection(77L, "slack", Environment.PRODUCTION);

                McpProject mcpProject = mcpProjectFacade.createMcpProject(
                    productionMcpServer.getId(), project.getId(), 1, List.of(workflowId1));

                assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                    mcpProject.getProjectDeploymentId()))
                        .singleElement()
                        .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.getConnections())
                            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                            .containsExactly(77L));
            } finally {
                McpIntTestWorkflows.deleteWorkflows(workflowService, List.of(draftWorkflowId));
            }
        }

        @Test
        void testUpdateMcpProjectCopiesTheTestConfigurationConnectionOfTheDeploymentEnvironment() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            ProjectDeployment mcpProjectDeployment = projectDeploymentRepository
                .findById(mcpProject.getProjectDeploymentId())
                .orElseThrow();

            mcpProjectDeployment.setEnvironment(Environment.STAGING);

            projectDeploymentRepository.save(mcpProjectDeployment);

            stubRequiredSlackConnection();
            stubWorkflowTestConfiguration(workflowId2, Environment.STAGING, 78L);
            stubConnection(78L, "slack", Environment.STAGING);

            mcpProjectFacade.updateMcpProject(mcpProject.getId(), List.of(workflowId1, workflowId2));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                mcpProject.getProjectDeploymentId()))
                    .filteredOn(projectDeploymentWorkflow -> workflowId2.equals(
                        projectDeploymentWorkflow.getWorkflowId()))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.getConnections())
                        .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                        .containsExactly(78L));
        }

        @Test
        void testCreateMcpProjectRejectsAWorkflowWithoutItsRequiredConnection() {
            stubRequiredSlackConnection();

            long projectDeploymentCount = projectDeploymentRepository.count();
            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1);

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 1, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("requires a slack connection")
                    .hasMessageContaining(workflowId1)
                    .hasMessageContaining(Environment.DEVELOPMENT.name());

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
            assertThat(projectDeploymentWorkflowRepository.count()).isZero();
        }

        @Test
        void testCreateMcpProjectRejectsARequiredConnectionFromAnotherEnvironment() {
            stubRequiredSlackConnection();
            stubWorkflowTestConfiguration(workflowId1, 77L);
            stubConnection(77L, "slack", Environment.PRODUCTION);

            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1);

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 1, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("requires a slack connection");

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentWorkflowRepository.count()).isZero();
        }

        @Test
        void testCreateMcpProjectRejectsARequiredConnectionOfAnotherComponent() {
            stubRequiredSlackConnection();
            stubWorkflowTestConfiguration(workflowId1, 77L);
            stubConnection(77L, "github", Environment.DEVELOPMENT);

            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1);

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 1, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("requires a slack connection");

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentWorkflowRepository.count()).isZero();
        }

        @Test
        void testCreateMcpProjectAcceptsAWorkflowWithoutItsOptionalConnection() {
            doCallRealMethod().when(componentConnectionFacade)
                .getRequiredComponentConnections(any());
            when(componentConnectionFacade.getComponentConnections(any(), any(WorkflowTrigger.class)))
                .thenReturn(List.of(new ComponentConnection("slack", 1, "newWorkflowCall_1", "slack", false)));

            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                mcpProject.getProjectDeploymentId()))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.getConnections())
                        .isEmpty());
        }

        @Test
        void testUpdateMcpProjectPersistsTheTestConfigurationConnectionOfAnAddedWorkflow() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            stubRequiredSlackConnection();
            stubWorkflowTestConfiguration(workflowId2, 78L);
            stubConnection(78L, "slack", Environment.DEVELOPMENT);

            mcpProjectFacade.updateMcpProject(mcpProject.getId(), List.of(workflowId1, workflowId2));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                mcpProject.getProjectDeploymentId()))
                    .filteredOn(projectDeploymentWorkflow -> workflowId2.equals(
                        projectDeploymentWorkflow.getWorkflowId()))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.getConnections())
                        .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                        .containsExactly(78L));
        }

        @Test
        void testUpdateMcpProjectRejectsAnAddedWorkflowWithoutItsRequiredConnection() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            stubRequiredSlackConnection();

            long projectDeploymentWorkflowCount = projectDeploymentWorkflowRepository.count();
            long mcpProjectId = mcpProject.getId();
            List<String> selectedWorkflowIds = List.of(workflowId2);

            assertThatThrownBy(() -> mcpProjectFacade.updateMcpProject(mcpProjectId, selectedWorkflowIds))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("requires a slack connection");

            assertThat(projectDeploymentWorkflowRepository.count()).isEqualTo(projectDeploymentWorkflowCount);
            assertThat(mcpProjectWorkflowRepository.findAllByMcpProjectId(mcpProjectId)).hasSize(1);
        }

        @Test
        void testCloneMcpProjectResolvesTheConnectionsOfTheTargetServerEnvironment() {
            McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            McpServer productionMcpServer = saveMcpServer(
                "production-server", Environment.PRODUCTION, project.getWorkspaceId());

            stubRequiredSlackConnection();

            WorkflowTestConfiguration workflowTestConfiguration = new WorkflowTestConfiguration();

            workflowTestConfiguration.setConnections(
                List.of(new WorkflowTestConfigurationConnection(79L, "slack", "newWorkflowCall_1")));

            when(workflowTestConfigurationService.fetchWorkflowTestConfiguration(
                workflowId1, Environment.PRODUCTION.ordinal()))
                    .thenReturn(Optional.of(workflowTestConfiguration));

            stubConnection(79L, "slack", Environment.PRODUCTION);

            McpProject clonedMcpProject = mcpProjectFacade.cloneMcpProject(
                sourceMcpProject.getId(), productionMcpServer.getId(), 1);

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                clonedMcpProject.getProjectDeploymentId()))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.getConnections())
                        .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                        .containsExactly(79L));
        }

        @Test
        void testCreateMcpProjectLooksUpTheConnectionsWithThePublishedWorkflowId() {
            String agentWorkflowId = createProjectWorkflow("""
                {
                    "label": "Agent",
                    "triggers": [{"name": "newWorkflowCall_1", "type": "workflow/v1/newWorkflowCall"}],
                    "tasks": [{"name": "aiAgent_1", "type": "aiAgent/v1/chat"}]
                }
                """);

            doCallRealMethod().when(componentConnectionFacade)
                .getRequiredComponentConnections(any());
            when(componentConnectionFacade.getComponentConnections(eq(agentWorkflowId), any(WorkflowTrigger.class)))
                .thenReturn(List.of(new ComponentConnection("slack", 1, "newWorkflowCall_1", "slack", true)));
            when(componentConnectionFacade.getComponentConnections(eq(agentWorkflowId), any(WorkflowTask.class)))
                .thenReturn(List.of(new ComponentConnection("github", 1, "aiAgent_1", "github", true)));
            stubConnection(90L, "slack", Environment.DEVELOPMENT);
            stubConnection(91L, "github", Environment.DEVELOPMENT);

            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(agentWorkflowId),
                List.of(
                    new WorkflowConfigurationDTO(
                        agentWorkflowId,
                        List.of(
                            new WorkflowConnectionDTO(90L, "slack", "newWorkflowCall_1"),
                            new WorkflowConnectionDTO(91L, "github", "aiAgent_1")),
                        Map.of())));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                mcpProject.getProjectDeploymentId()))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> {
                        assertThat(projectDeploymentWorkflow.getWorkflowId()).isEqualTo(agentWorkflowId);
                        assertThat(projectDeploymentWorkflow.getConnections())
                            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                            .containsExactlyInAnyOrder(90L, 91L);
                    });
        }

        @Test
        void testCreateMcpProjectDeploysTheConfiguredConnectionAndInputs() {
            stubRequiredSlackConnection();
            stubConnection(90L, "slack", Environment.DEVELOPMENT);

            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1),
                List.of(slackWorkflowConfiguration(workflowId1, 90L, Map.of("channel", "general"))));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                mcpProject.getProjectDeploymentId()))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> {
                        assertThat(projectDeploymentWorkflow.getConnections())
                            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                            .containsExactly(90L);
                        assertThat(projectDeploymentWorkflow.getInputs()).isEqualTo(Map.of("channel", "general"));
                    });
        }

        @Test
        void testCreateMcpProjectRejectsAConfiguredConnectionFromAnotherEnvironment() {
            stubRequiredSlackConnection();
            stubConnection(90L, "slack", Environment.PRODUCTION);

            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1);
            List<WorkflowConfigurationDTO> workflowConfigurations = List.of(
                slackWorkflowConfiguration(workflowId1, 90L, Map.of()));

            assertThatThrownBy(() -> mcpProjectFacade.createMcpProject(
                mcpServerId, projectId, 1, selectedWorkflowIds, workflowConfigurations))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Connection 90 cannot be used");
        }

        @Test
        void testCreateMcpProjectRejectsAConfiguredConnectionOfAnotherWorkspace() {
            stubRequiredSlackConnection();
            stubForeignWorkspaceConnection(92L);

            assertThatThrownBy(() -> mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1),
                List.of(slackWorkflowConfiguration(workflowId1, 92L, Map.of()))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Connection 92 cannot be used");
        }

        @Test
        void testUpdateMcpProjectRejectsAKeptWorkflowConnectionOfAnotherWorkspace() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            stubRequiredSlackConnection();
            stubForeignWorkspaceConnection(93L);

            long mcpProjectId = mcpProject.getId();

            assertThatThrownBy(() -> mcpProjectFacade.updateMcpProject(
                mcpProjectId, List.of(workflowId1), List.of(slackWorkflowConfiguration(workflowId1, 93L, Map.of()))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Connection 93 cannot be used");
        }

        @Test
        void testUpdateMcpProjectKeepsAnUnchangedStoredConnectionOfAKeptWorkflow() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            stubRequiredSlackConnection();
            stubForeignWorkspaceConnection(95L);

            ProjectDeploymentWorkflow storedProjectDeploymentWorkflow =
                projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(mcpProject.getProjectDeploymentId())
                    .getFirst();

            storedProjectDeploymentWorkflow.setConnections(
                List.of(new ProjectDeploymentWorkflowConnection(95L, "slack", "newWorkflowCall_1")));

            projectDeploymentWorkflowRepository.save(storedProjectDeploymentWorkflow);

            mcpProjectFacade.updateMcpProject(
                mcpProject.getId(), List.of(workflowId1),
                List.of(slackWorkflowConfiguration(workflowId1, 95L, Map.of("channel", "general"))));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                mcpProject.getProjectDeploymentId()))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> {
                        assertThat(projectDeploymentWorkflow.getConnections())
                            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                            .containsExactly(95L);
                        assertThat(projectDeploymentWorkflow.getInputs()).isEqualTo(Map.of("channel", "general"));
                    });
        }

        @Test
        void testUpdateMcpProjectRejectsAKeptWorkflowConnectionFromAnotherEnvironment() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            stubRequiredSlackConnection();
            stubConnection(94L, "slack", Environment.PRODUCTION);

            long mcpProjectId = mcpProject.getId();

            assertThatThrownBy(() -> mcpProjectFacade.updateMcpProject(
                mcpProjectId, List.of(workflowId1), List.of(slackWorkflowConfiguration(workflowId1, 94L, Map.of()))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Connection 94 cannot be used");
        }

        @Test
        void testCreateMcpProjectRejectsAConfigurationWithoutTheRequiredConnection() {
            stubRequiredSlackConnection();

            long mcpServerId = mcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1);
            List<WorkflowConfigurationDTO> workflowConfigurations = List.of(
                new WorkflowConfigurationDTO(workflowId1, List.of(), Map.of()));

            assertThatThrownBy(() -> mcpProjectFacade.createMcpProject(
                mcpServerId, projectId, 1, selectedWorkflowIds, workflowConfigurations))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("requires a slack connection");
        }

        @Test
        void testUpdateMcpProjectAppliesTheConfigurationOfAKeptWorkflow() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            stubRequiredSlackConnection();
            stubConnection(91L, "slack", Environment.DEVELOPMENT);

            mcpProjectFacade.updateMcpProject(
                mcpProject.getId(), List.of(workflowId1),
                List.of(slackWorkflowConfiguration(workflowId1, 91L, Map.of("channel", "random"))));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                mcpProject.getProjectDeploymentId()))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> {
                        assertThat(projectDeploymentWorkflow.getConnections())
                            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                            .containsExactly(91L);
                        assertThat(projectDeploymentWorkflow.getInputs()).isEqualTo(Map.of("channel", "random"));
                    });
        }

        private WorkflowConfigurationDTO slackWorkflowConfiguration(
            String workflowId, long connectionId, Map<String, Object> inputs) {

            return new WorkflowConfigurationDTO(
                workflowId, List.of(new WorkflowConnectionDTO(connectionId, "slack", "newWorkflowCall_1")), inputs);
        }

        private void stubConnection(long connectionId, String componentName, Environment environment) {
            Connection connection = new Connection();

            connection.setComponentName(componentName);
            connection.setEnvironmentId(environment.ordinal());
            connection.setId(connectionId);

            when(connectionService.getConnection(connectionId)).thenReturn(connection);

            workspaceConnectionService.create(connectionId, project.getWorkspaceId());
        }

        private void stubForeignWorkspaceConnection(long connectionId) {
            Workspace foreignWorkspace = workspaceRepository.save(new Workspace("foreign-workspace"));

            Connection connection = new Connection();

            connection.setComponentName("slack");
            connection.setEnvironmentId(Environment.DEVELOPMENT.ordinal());
            connection.setId(connectionId);

            when(connectionService.getConnection(connectionId)).thenReturn(connection);

            workspaceConnectionService.create(connectionId, foreignWorkspace.getId());
        }

        private void stubRequiredSlackConnection() {
            doCallRealMethod().when(componentConnectionFacade)
                .getRequiredComponentConnections(any());
            when(componentConnectionFacade.getComponentConnections(any(), any(WorkflowTrigger.class)))
                .thenReturn(List.of(new ComponentConnection("slack", 1, "newWorkflowCall_1", "slack", true)));
        }

        private void stubWorkflowTestConfiguration(String testConfigurationWorkflowId, long connectionId) {
            stubWorkflowTestConfiguration(testConfigurationWorkflowId, Environment.DEVELOPMENT, connectionId);
        }

        private void stubWorkflowTestConfiguration(
            String testConfigurationWorkflowId, Environment environment, long connectionId) {

            WorkflowTestConfiguration workflowTestConfiguration = new WorkflowTestConfiguration();

            workflowTestConfiguration.setConnections(
                List.of(new WorkflowTestConfigurationConnection(connectionId, "slack", "newWorkflowCall_1")));

            when(workflowTestConfigurationService.fetchWorkflowTestConfiguration(
                testConfigurationWorkflowId, environment.ordinal()))
                    .thenReturn(Optional.of(workflowTestConfiguration));
        }
    }

    @Nested
    class WorkspaceIsolation {

        @Test
        void testCreateMcpProjectRejectsAProjectOfAnotherWorkspace() {
            Workspace otherWorkspace = workspaceRepository.save(new Workspace("other-workspace"));

            McpServer otherWorkspaceMcpServer = saveMcpServer(
                "other-workspace-server", Environment.DEVELOPMENT, otherWorkspace.getId());

            long projectDeploymentCount = projectDeploymentRepository.count();
            long mcpServerId = otherWorkspaceMcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1);

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 1, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("not in the same workspace");

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
            assertThat(projectDeploymentWorkflowRepository.count()).isZero();
            assertThat(mcpProjectWorkflowRepository.count()).isZero();
        }

        @Test
        void testCreateMcpProjectRejectsAnMcpServerWithoutWorkspace() {
            McpServer unassignedMcpServer = mcpServerRepository.save(
                new McpServer("unassigned-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT));

            long projectDeploymentCount = projectDeploymentRepository.count();
            long mcpServerId = unassignedMcpServer.getId();
            long projectId = project.getId();
            List<String> selectedWorkflowIds = List.of(workflowId1);

            assertThatThrownBy(
                () -> mcpProjectFacade.createMcpProject(mcpServerId, projectId, 1, selectedWorkflowIds))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("not in the same workspace");

            assertThat(mcpProjectRepository.count()).isZero();
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
        }

        @Test
        void testCreateMcpProjectAcceptsAnMcpServerOfTheProjectWorkspace() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            assertThat(mcpProjectRepository.findById(mcpProject.getId())).isPresent();
        }

        @Test
        void testCloneMcpProjectRejectsATargetMcpServerOfAnotherWorkspace() {
            McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            Workspace otherWorkspace = workspaceRepository.save(new Workspace("other-workspace"));

            McpServer otherWorkspaceMcpServer = saveMcpServer(
                "other-workspace-server", Environment.DEVELOPMENT, otherWorkspace.getId());

            long projectDeploymentCount = projectDeploymentRepository.count();
            long projectDeploymentWorkflowCount = projectDeploymentWorkflowRepository.count();
            long sourceMcpProjectId = sourceMcpProject.getId();
            long targetMcpServerId = otherWorkspaceMcpServer.getId();

            assertThatThrownBy(() -> mcpProjectFacade.cloneMcpProject(sourceMcpProjectId, targetMcpServerId, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not in the same workspace");

            assertThat(mcpProjectRepository.count()).isEqualTo(1);
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
            assertThat(projectDeploymentWorkflowRepository.count()).isEqualTo(projectDeploymentWorkflowCount);
        }

        @Test
        void testCloneMcpProjectRejectsASourceVersionThatWasNotChecked() {
            McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            McpServer targetMcpServer = saveMcpServer(
                "target-server", Environment.DEVELOPMENT, project.getWorkspaceId());

            long projectDeploymentCount = projectDeploymentRepository.count();
            long sourceMcpProjectId = sourceMcpProject.getId();
            long targetMcpServerId = targetMcpServer.getId();

            assertThatThrownBy(() -> mcpProjectFacade.cloneMcpProject(sourceMcpProjectId, targetMcpServerId, 2))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage(
                    "Project deployment %d was changed in the meantime. Try again.",
                    sourceMcpProject.getProjectDeploymentId());

            assertThat(mcpProjectRepository.count()).isEqualTo(1);
            assertThat(projectDeploymentRepository.count()).isEqualTo(projectDeploymentCount);
        }

        @Test
        void testCloneMcpProjectAcceptsATargetMcpServerOfTheProjectWorkspace() {
            McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            McpServer targetMcpServer = saveMcpServer(
                "target-server", Environment.DEVELOPMENT, project.getWorkspaceId());

            McpProject clonedMcpProject = mcpProjectFacade.cloneMcpProject(
                sourceMcpProject.getId(), targetMcpServer.getId(), 1);

            assertThat(clonedMcpProject.getMcpServerId()).isEqualTo(targetMcpServer.getId());
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                clonedMcpProject.getProjectDeploymentId()))
                    .extracting(ProjectDeploymentWorkflow::getWorkflowId)
                    .containsExactly(workflowId1);
        }
    }

    @Nested
    class SystemDeploymentCleanup {

        @Test
        void testDeleteMcpProjectDeletesTheJobsAndDisablesTheTriggersOfItsSystemDeployment() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            long projectDeploymentId = mcpProject.getProjectDeploymentId();

            when(principalJobService.getJobIds(projectDeploymentId, PlatformType.AUTOMATION))
                .thenReturn(List.of(42L, 43L));

            mcpProjectFacade.deleteMcpProject(mcpProject.getId());

            verifySystemDeploymentCleanedUp(projectDeploymentId);

            assertThat(mcpProjectRepository.findById(mcpProject.getId())).isEmpty();
        }

        @Test
        void testDeleteMcpProjectDeletesItsSystemDeploymentThroughTheDeploymentFacade() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            long projectDeploymentId = mcpProject.getProjectDeploymentId();

            mcpProjectFacade.deleteMcpProject(mcpProject.getId());

            verify(projectDeploymentFacade).deleteProjectDeployment(projectDeploymentId);

            assertThat(projectDeploymentRepository.findById(projectDeploymentId)).isEmpty();
            assertThat(mcpProjectRepository.findById(mcpProject.getId())).isEmpty();
        }

        @Test
        void testDeleteMcpServerDeletesTheJobsAndDisablesTheTriggersOfItsSystemDeployments() {
            McpProject mcpProject = mcpProjectFacade.createMcpProject(
                mcpServer.getId(), project.getId(), 1, List.of(workflowId1));

            long projectDeploymentId = mcpProject.getProjectDeploymentId();

            when(principalJobService.getJobIds(projectDeploymentId, PlatformType.AUTOMATION))
                .thenReturn(List.of(42L, 43L));

            workspaceMcpServerRepository.deleteAll();

            mcpServerRepository.deleteById(mcpServer.getId());

            verifySystemDeploymentCleanedUp(projectDeploymentId);

            assertThat(mcpProjectRepository.findById(mcpProject.getId())).isEmpty();
            assertThat(mcpServerRepository.findById(mcpServer.getId())).isEmpty();
        }

        private void verifySystemDeploymentCleanedUp(long projectDeploymentId) {
            verify(triggerLifecycleFacade).executeTriggerDisable(eq(workflowId1), any(), any(), any(), any());
            verify(triggerExecutionService).deleteJobTriggerExecution(42L);
            verify(triggerExecutionService).deleteJobTriggerExecution(43L);
            verify(principalJobService).deletePrincipalJobs(42L, PlatformType.AUTOMATION);
            verify(principalJobService).deletePrincipalJobs(43L, PlatformType.AUTOMATION);
            verify(jobFacade).deleteJob(42L);
            verify(jobFacade).deleteJob(43L);

            assertThat(mcpProjectWorkflowRepository.findAll()).isEmpty();
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
                .isEmpty();
            assertThat(projectDeploymentRepository.findById(projectDeploymentId)).isEmpty();
        }
    }
}
