/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.promotion.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.ai.mcp.promotion.config.McpServerPromotionIntTestConfiguration;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.service.McpComponentRoleService;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionCandidate;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService.ResourceScopeCheck;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.repository.ConnectionRepository;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.facade.McpServerFacade;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = McpServerPromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class McpServerPromotionContributorIntTest {

    private static final RequiredRoleDTO ADMIN_ROLE = RequiredRoleDTO.of(WorkspaceRole.ADMIN);
    private static final String COMPONENT_NAME = "slack";
    private static final String EMPTY_DESTRUCTIVE_CHANGES_HASH =
        "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
    private static final int CONNECTION_VERSION = 1;
    private static final String CONNECTION_NAME = "slack-account";
    private static final RequiredRoleDTO EDITOR_ROLE = RequiredRoleDTO.of(WorkspaceRole.EDITOR);
    private static final String MISSING_ROLES_WARNING =
        "Component slack has no roles in Staging yet; an admin must choose who can use its tools";
    private static final String WORKFLOW_CONNECTION_KEY = "slack";
    private static final String WORKFLOW_NODE_NAME = "slack_1";

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ConnectionRepository connectionRepository;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private McpComponentRoleService mcpComponentRoleService;

    @Autowired
    private McpComponentService mcpComponentService;

    @Autowired
    private McpProjectFacade mcpProjectFacade;

    @Autowired
    private McpProjectWorkflowService mcpProjectWorkflowService;

    @Autowired
    private McpServerFacade mcpServerFacade;

    @Autowired
    private EnvironmentPromotionContributor mcpServerPromotionContributor;

    @Autowired
    private McpServerService mcpServerService;

    @Autowired
    private McpToolService mcpToolService;

    @MockitoSpyBean
    private RecordingPermissionService permissionService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @Autowired
    private WorkspaceMcpServerFacade workspaceMcpServerFacade;

    @Autowired
    private WorkspaceMcpServerService workspaceMcpServerService;

    private long developmentConnectionId;
    private long projectId;
    private long stagingConnectionId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        permissionService.reset();

        reset(componentConnectionFacade, principalJobService, workspaceConnectionFacade);

        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());

        when(componentConnectionFacade.getComponentConnection(anyString(), anyString(), anyString()))
            .thenReturn(
                new ComponentConnection(
                    COMPONENT_NAME, CONNECTION_VERSION, WORKFLOW_NODE_NAME, WORKFLOW_CONNECTION_KEY, true));

        when(workspaceConnectionFacade.getConnections(anyLong(), anyString(), any(), any(), any()))
            .thenAnswer(invocation -> {
                String componentName = invocation.getArgument(1);
                Integer connectionVersion = invocation.getArgument(2);
                Long environmentId = invocation.getArgument(3);

                List<ConnectionDTO> connectionDTOs = new ArrayList<>();

                for (Connection connection : connectionRepository.findAll()) {
                    if (!Objects.equals(connection.getComponentName(), componentName)) {
                        continue;
                    }

                    if (connectionVersion != null && connection.getConnectionVersion() != connectionVersion) {
                        continue;
                    }

                    if (environmentId != null && connection.getEnvironmentId() != environmentId) {
                        continue;
                    }

                    connectionDTOs.add(new ConnectionDTO(true, Map.of(), null, connection, Map.of(), List.of()));
                }

                return connectionDTOs;
            });

        workspaceId = createWorkspace("test-workspace");
        projectId = createPublishedProject("Test Project", 1);

        developmentConnectionId = createConnection(Environment.DEVELOPMENT);
        stagingConnectionId = createConnection(Environment.STAGING);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute(
            "TRUNCATE TABLE category, connection, mcp_server, project, project_deployment, " +
                "project_workflow, tag, workflow, workspace CASCADE");
    }

    @Test
    void testMcpServerPromotionCopiesParametersAndSyncsOnRePromotion() {
        McpServer sourceMcpServer = workspaceMcpServerFacade.createWorkspaceMcpServer(
            "billing-mcp", PlatformType.AUTOMATION, Environment.DEVELOPMENT, false, true, true, workspaceId, null);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.updateMcpServerTags(sourceMcpServerId, List.of(new Tag("source-tag")));

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        long sourceProjectDeploymentId =
            Objects.requireNonNull(sourceMcpProject.getProjectDeploymentId(), "projectDeploymentId");

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        long sourceMcpProjectWorkflowId = singleMcpProjectWorkflowId(sourceMcpProject.getId());

        mcpProjectWorkflowService.updateParameters(
            sourceMcpProjectWorkflowId, Map.of("toolName", "createInvoice", "toolDescription", "Creates an invoice"));

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(firstResult.created()).isTrue();
        assertThat(firstResult.unresolvedConnectionIds()).isEmpty();

        McpServer targetMcpServer = mcpServerService.getMcpServer(firstResult.targetId());

        assertThat(targetMcpServer)
            .extracting(
                McpServer::getUuid, McpServer::getEnvironment, McpServer::isEnabled, McpServer::getName,
                McpServer::isAuthenticationRequired, McpServer::isEnforceToolAuthorization)
            .containsExactly(sourceMcpServer.getUuid(), Environment.STAGING, false, "billing-mcp", true, true);
        assertThat(targetMcpServer.getSecretKey()).isNotEqualTo(sourceMcpServer.getSecretKey());
        assertThat(mcpServerTagNames(firstResult.targetId())).containsExactly("source-tag");
        assertThat(workspaceMcpServerService.fetchMcpServerWorkspaceId(firstResult.targetId()))
            .contains(workspaceId);
        assertThat(firstResult.targetUrl()).endsWith("/api/automation/" + targetMcpServer.getSecretKey() + "/mcp");

        List<McpComponent> targetMcpComponents = mcpComponentService.getMcpServerMcpComponents(
            firstResult.targetId());

        assertThat(targetMcpComponents).hasSize(1);

        McpComponent targetMcpComponent = targetMcpComponents.getFirst();

        assertThat(targetMcpComponent.getConnectionId()).isEqualTo(stagingConnectionId);

        long targetMcpProjectId = singleMcpProjectId(firstResult.targetId());
        long targetMcpProjectWorkflowId = singleMcpProjectWorkflowId(targetMcpProjectId);

        assertThat(mcpProjectWorkflowParameters(targetMcpProjectWorkflowId))
            .containsEntry("toolName", "createInvoice")
            .containsEntry("toolDescription", "Creates an invoice");

        long stableProjectDeploymentWorkflowId = mcpProjectWorkflowDeploymentWorkflowId(targetMcpProjectWorkflowId);
        ProjectDeployment targetProjectDeployment = projectDeploymentOfWorkflow(stableProjectDeploymentWorkflowId);

        assertThat(targetProjectDeployment)
            .extracting(ProjectDeployment::getEnvironment, ProjectDeployment::getProjectVersion)
            .containsExactly(Environment.STAGING, 1);
        assertThat(projectDeploymentWorkflowIds(Objects.requireNonNull(targetProjectDeployment.getId(), "id")))
            .containsExactly(projectWorkflowId(1));

        projectFacade.publishProject(projectId, "v2", false);
        changeProjectVersion(sourceProjectDeploymentId, 2);
        mcpProjectWorkflowService.updateParameters(
            sourceMcpProjectWorkflowId,
            Map.of("toolName", "createInvoice", "toolDescription", "Creates a new invoice"));

        mcpServerService.update(firstResult.targetId(), targetMcpServer.getName(), true);

        EnvironmentPromotionResult secondResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(secondResult.created()).isFalse();
        assertThat(secondResult.targetId()).isEqualTo(firstResult.targetId());

        McpServer rePromotedMcpServer = mcpServerService.getMcpServer(firstResult.targetId());

        assertThat(rePromotedMcpServer.isEnabled()).isTrue();

        long rePromotedMcpProjectWorkflowId = singleMcpProjectWorkflowId(singleMcpProjectId(firstResult.targetId()));

        assertThat(mcpProjectWorkflowParameters(rePromotedMcpProjectWorkflowId))
            .containsEntry("toolDescription", "Creates a new invoice");
        assertThat(mcpProjectWorkflowDeploymentWorkflowId(rePromotedMcpProjectWorkflowId))
            .isEqualTo(stableProjectDeploymentWorkflowId);

        ProjectDeployment stableProjectDeployment = projectDeploymentOfWorkflow(stableProjectDeploymentWorkflowId);

        assertThat(stableProjectDeployment.getProjectVersion()).isEqualTo(2);
    }

    @Test
    void testMcpServerPromotionReturnsTheTargetUrlToAnMcpEditorWhoIsNotATenantAdmin() {
        McpServer sourceMcpServer = createMcpServer("creator-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        permissionService.reset();
        permissionService.setTenantAdmin(false);

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        McpServer targetMcpServer = mcpServerService.getMcpServer(result.targetId());

        assertThat(result.created()).isTrue();
        assertThat(result.targetUrl()).endsWith("/api/automation/" + targetMcpServer.getSecretKey() + "/mcp");
        assertThat(permissionService.getResourceScopeChecks())
            .contains(
                new ResourceScopeCheck(workspaceId, "Workspace", "MCP_CREATE"),
                new ResourceScopeCheck(result.targetId(), "McpServer", "MCP_EDIT"));

        assertThat(targetMcpServer.getUuid()).isEqualTo(sourceMcpServer.getUuid());
        assertThat(targetMcpServer.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(singleMcpProjectId(result.targetId())).isPositive();
    }

    @Test
    void testMcpServerPromotionReturnsTheTargetUrlToATenantAdmin() {
        McpServer sourceMcpServer = createMcpServer("admin-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        McpServer targetMcpServer = mcpServerService.getMcpServer(result.targetId());

        assertThat(result.targetUrl()).endsWith("/api/automation/" + targetMcpServer.getSecretKey() + "/mcp");
    }

    @Test
    void testPreviewDeletesEqualPromoteDeletes() {
        long twoWorkflowProjectId = createPublishedProject("Two Workflow Project", 2);
        long extraProjectId = createPublishedProject("Extra Project", 1);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(twoWorkflowProjectId, 1);

        ProjectWorkflow keptProjectWorkflow = projectWorkflows.get(0);
        ProjectWorkflow extraProjectWorkflow = projectWorkflows.get(1);

        McpServer sourceMcpServer = createMcpServer("deletes-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(
            sourceMcpServerId, twoWorkflowProjectId, 1, List.of(keptProjectWorkflow.getWorkflowId()));
        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();
        long keptTargetMcpProjectId = singleMcpProjectId(targetId);

        mcpProjectFacade.updateMcpProject(
            keptTargetMcpProjectId,
            List.of(keptProjectWorkflow.getWorkflowId(), extraProjectWorkflow.getWorkflowId()));

        McpProject extraTargetMcpProject = mcpProjectFacade.createMcpProject(
            targetId, extraProjectId, 1, List.of(projectWorkflowId(extraProjectId, 1)));

        ProjectDeployment extraTargetProjectDeployment = projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(extraTargetMcpProject.getProjectDeploymentId(), "projectDeploymentId"));

        mcpServerFacade.create(
            new McpComponent("github", 1, targetId, null), List.of(new McpTool("createIssue", Map.of())));

        long keptTargetMcpComponentId = mcpComponentId(targetId, COMPONENT_NAME);

        mcpServerFacade.createMcpTool(new McpTool("extraTool", Map.of(), keptTargetMcpComponentId));

        long keptTargetMcpProjectWorkflowIdBeforePromotion =
            mcpProjectWorkflowIdOfWorkflow(keptTargetMcpProjectId, keptProjectWorkflow.getWorkflowId());

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        ProjectDeployment keptTargetMcpProjectDeployment = mcpProjectDeployment(keptTargetMcpProjectId);

        String extraWorkflowKey =
            keptTargetMcpProjectDeployment.getUuid() + ":" + extraProjectWorkflow.getUuidAsString();

        assertThat(destructiveChangeLines(preview)).containsExactlyInAnyOrder(
            "MCP_PROJECT||" + extraProjectId + ":" + extraTargetProjectDeployment.getUuid(),
            "MCP_COMPONENT||github@1",
            "MCP_TOOL|slack@1|extraTool",
            "DEPLOYMENT_WORKFLOW|Two Workflow Project|" + extraWorkflowKey,
            "EXPOSED_WORKFLOW|Two Workflow Project|" + extraWorkflowKey);

        mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            preview.destructiveChangesHash());

        assertThat(mcpProjectIds(targetId)).containsExactly(keptTargetMcpProjectId);
        assertThat(mcpComponentNames(targetId)).containsExactly(COMPONENT_NAME);
        assertThat(mcpToolNames(keptTargetMcpComponentId)).containsExactly("sendMessage");

        long keptTargetMcpProjectWorkflowId = singleMcpProjectWorkflowId(keptTargetMcpProjectId);

        assertThat(keptTargetMcpProjectWorkflowId).isEqualTo(keptTargetMcpProjectWorkflowIdBeforePromotion);

        long keptTargetProjectDeploymentWorkflowId =
            mcpProjectWorkflowDeploymentWorkflowId(keptTargetMcpProjectWorkflowId);
        ProjectDeployment keptTargetProjectDeployment =
            projectDeploymentOfWorkflow(keptTargetProjectDeploymentWorkflowId);

        assertThat(
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(
                Objects.requireNonNull(keptTargetProjectDeployment.getId(), "id")))
                    .hasSize(1);

        EnvironmentPromotionPreview secondPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(destructiveChangeLines(secondPreview)).isEmpty();
        assertThat(secondPreview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testComponentVersionChangeIsDeleteAndCreate() {
        McpServer sourceMcpServer = createMcpServer("version-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpComponent sourceMcpComponent = mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, 1, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        mcpServerFacade.deleteMcpComponent(Objects.requireNonNull(sourceMcpComponent.getId(), "id"));
        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, 2, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(changeLines(preview)).containsExactlyInAnyOrder(
            "DELETE|MCP_COMPONENT||slack@1",
            "CREATE|MCP_COMPONENT||slack@2",
            "CREATE|MCP_TOOL|slack@2|sendMessage");
        assertThat(destructiveChangeLines(preview)).containsExactly("MCP_COMPONENT||slack@1");
    }

    @Test
    void testRepeatedComponentCopiesKeepTheirConnectionsOnRePromotion() {
        long firstDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "slack-first");
        long secondDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "slack-second");
        long firstStagingConnectionId = createConnection(Environment.STAGING, "slack-first");
        long secondStagingConnectionId = createConnection(Environment.STAGING, "slack-second");

        McpServer sourceMcpServer = createMcpServer("repeated-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, firstDevelopmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));
        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, secondDevelopmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionPreview freshPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(changeLines(freshPreview)).containsExactlyInAnyOrder(
            "CREATE|MCP_COMPONENT||slack@1",
            "CREATE|MCP_TOOL|slack@1|sendMessage",
            "CREATE|MCP_COMPONENT||slack@1#2",
            "CREATE|MCP_TOOL|slack@1#2|sendMessage");

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(mcpComponentConnectionIds(result.targetId()))
            .containsExactlyInAnyOrder(firstStagingConnectionId, secondStagingConnectionId);

        EnvironmentPromotionPreview unchangedPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(changesOfType(unchangedPreview, "MCP_COMPONENT")).isEmpty();
        assertThat(changesOfType(unchangedPreview, "MCP_TOOL")).isEmpty();

        EnvironmentPromotionResult rePromotionResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            unchangedPreview.destructiveChangesHash());

        assertThat(rePromotionResult.targetId()).isEqualTo(result.targetId());
        assertThat(mcpComponentConnectionIds(result.targetId()))
            .containsExactlyInAnyOrder(firstStagingConnectionId, secondStagingConnectionId);
    }

    @Test
    void testDeletedComponentDoesNotListItsTools() {
        McpServer sourceMcpServer = createMcpServer("component-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        mcpServerFacade.create(
            new McpComponent("github", 1, result.targetId(), null),
            List.of(new McpTool("createIssue", Map.of()), new McpTool("closeIssue", Map.of())));

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(changeLines(preview)).containsExactly("DELETE|MCP_COMPONENT||github@1");
    }

    @Test
    void testDuplicateProjectsAreSeparateChanges() {
        McpServer sourceMcpServer = createMcpServer("duplicate-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        McpProject secondSourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        EnvironmentPromotionPreview freshPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(freshPreview.warnings())
            .contains(
                "The source MCP server exposes project " + projectId +
                    " more than once; entries are matched in ascending id order");

        List<PromotionChange> createdProjectChanges = changesOfType(freshPreview, "MCP_PROJECT");

        assertThat(createdProjectChanges).hasSize(2);
        assertThat(createdProjectChanges).extracting(PromotionChange::kind)
            .containsOnly(Kind.CREATE);
        assertThat(createdProjectChanges).extracting(PromotionChange::key)
            .doesNotHaveDuplicates()
            .allMatch(key -> key.startsWith(projectId + ":"));

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        List<Long> targetMcpProjectIds = mcpProjectIds(result.targetId());

        assertThat(targetMcpProjectIds).hasSize(2);

        EnvironmentPromotionPreview unchangedPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(changesOfType(unchangedPreview, "MCP_PROJECT")).isEmpty();

        mcpProjectFacade.deleteMcpProject(Objects.requireNonNull(secondSourceMcpProject.getId(), "id"));

        long secondTargetMcpProjectId = targetMcpProjectIds.get(1);

        ProjectDeployment secondTargetProjectDeployment = mcpProjectDeployment(secondTargetMcpProjectId);

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(destructiveChangeLines(preview))
            .containsExactly("MCP_PROJECT||" + projectId + ":" + secondTargetProjectDeployment.getUuid());

        mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            preview.destructiveChangesHash());

        assertThat(mcpProjectIds(result.targetId())).containsExactly(targetMcpProjectIds.get(0));
    }

    @Test
    void testDuplicateProjectsKeyTheirWorkflowChangesByDeployment() {
        long twoWorkflowProjectId = createPublishedProject("Two Workflow Project", 2);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(twoWorkflowProjectId, 1);

        ProjectWorkflow keptProjectWorkflow = projectWorkflows.get(0);
        ProjectWorkflow extraProjectWorkflow = projectWorkflows.get(1);

        List<String> keptWorkflowIds = List.of(keptProjectWorkflow.getWorkflowId());
        List<String> bothWorkflowIds =
            List.of(keptProjectWorkflow.getWorkflowId(), extraProjectWorkflow.getWorkflowId());

        McpServer sourceMcpServer = createMcpServer("duplicate-workflows-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(sourceMcpServerId, twoWorkflowProjectId, 1, keptWorkflowIds);
        mcpProjectFacade.createMcpProject(sourceMcpServerId, twoWorkflowProjectId, 1, keptWorkflowIds);

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        List<Long> targetMcpProjectIds = mcpProjectIds(result.targetId());

        long copyAMcpProjectId = targetMcpProjectIds.get(0);
        long copyBMcpProjectId = targetMcpProjectIds.get(1);

        ProjectDeployment copyAProjectDeployment = mcpProjectDeployment(copyAMcpProjectId);
        ProjectDeployment copyBProjectDeployment = mcpProjectDeployment(copyBMcpProjectId);

        mcpProjectFacade.updateMcpProject(copyBMcpProjectId, bothWorkflowIds);

        EnvironmentPromotionPreview copyBPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        List<PromotionChange> copyBExposedWorkflowChanges = changesOfType(copyBPreview, "EXPOSED_WORKFLOW");

        assertThat(copyBExposedWorkflowChanges).hasSize(1);

        PromotionChange copyBExposedWorkflowChange = copyBExposedWorkflowChanges.getFirst();

        assertThat(copyBExposedWorkflowChange.kind()).isEqualTo(Kind.DELETE);
        assertThat(copyBExposedWorkflowChange.destructive()).isTrue();
        assertThat(copyBExposedWorkflowChange.key())
            .isEqualTo(copyBProjectDeployment.getUuid() + ":" + extraProjectWorkflow.getUuidAsString());

        mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            copyBPreview.destructiveChangesHash());

        mcpProjectFacade.updateMcpProject(copyAMcpProjectId, bothWorkflowIds);

        EnvironmentPromotionPreview copyAPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        List<PromotionChange> copyAExposedWorkflowChanges = changesOfType(copyAPreview, "EXPOSED_WORKFLOW");

        assertThat(copyAExposedWorkflowChanges).hasSize(1);

        PromotionChange copyAExposedWorkflowChange = copyAExposedWorkflowChanges.getFirst();

        assertThat(copyAExposedWorkflowChange.key())
            .isEqualTo(copyAProjectDeployment.getUuid() + ":" + extraProjectWorkflow.getUuidAsString());
        assertThat(copyAPreview.destructiveChangesHash()).isNotEqualTo(copyBPreview.destructiveChangesHash());
    }

    @Test
    void testUnchangedServerHasNoChanges() {
        McpServer sourceMcpServer = createMcpServer("unchanged-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        mcpProjectWorkflowService.updateParameters(
            singleMcpProjectWorkflowId(sourceMcpProject.getId()), Map.of("toolName", "createInvoice"));
        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of("channel", "general"))));

        EnvironmentPromotionPreview freshPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(freshPreview.changes()).extracting(PromotionChange::kind)
            .containsOnly(Kind.CREATE);
        assertThat(changeLines(freshPreview)).contains(
            "CREATE|MCP_COMPONENT||slack@1", "CREATE|MCP_TOOL|slack@1|sendMessage");

        mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.changes()).isEmpty();
        assertThat(preview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testPromoteWithStaleHashWritesNothing() {
        McpServer sourceMcpServer = createMcpServer("stale-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        long sourceMcpProjectWorkflowId = singleMcpProjectWorkflowId(sourceMcpProject.getId());

        mcpProjectWorkflowService.updateParameters(sourceMcpProjectWorkflowId, Map.of("toolName", "createInvoice"));
        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = result.targetId();

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        long targetMcpComponentId = mcpComponentId(targetId, COMPONENT_NAME);

        mcpServerFacade.createMcpTool(new McpTool("extraTool", Map.of(), targetMcpComponentId));
        mcpServerFacade.create(
            new McpComponent("github", 1, targetId, null), List.of(new McpTool("createIssue", Map.of())));

        long extraProjectId = createPublishedProject("Extra Project", 1);

        mcpProjectFacade.createMcpProject(targetId, extraProjectId, 1, List.of(projectWorkflowId(extraProjectId, 1)));
        mcpProjectWorkflowService.updateParameters(sourceMcpProjectWorkflowId, Map.of("toolName", "renamedTool"));

        List<Long> targetMcpProjectIdsBeforePromotion = mcpProjectIds(targetId);

        assertThatThrownBy(
            () -> mcpServerPromotionContributor.promote(
                sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
                preview.destructiveChangesHash()))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey());

        assertThat(mcpToolNames(targetMcpComponentId)).containsExactlyInAnyOrder("sendMessage", "extraTool");
        assertThat(mcpComponentNames(targetId)).containsExactlyInAnyOrder(COMPONENT_NAME, "github");
        assertThat(mcpProjectIds(targetId)).containsExactlyElementsOf(targetMcpProjectIdsBeforePromotion);

        long targetMcpProjectWorkflowId =
            singleMcpProjectWorkflowId(targetMcpProjectIdsBeforePromotion.getFirst());

        assertThat(mcpProjectWorkflowParameters(targetMcpProjectWorkflowId))
            .containsEntry("toolName", "createInvoice");
    }

    @Test
    void testUniqueConstraintsMigrated() {
        List<String> constraintNames = jdbcTemplate.queryForList(
            "SELECT constraint_name FROM information_schema.table_constraints WHERE constraint_type = 'UNIQUE'",
            String.class);

        assertThat(constraintNames)
            .doesNotContain("uk_api_collection_name", "uk_mcp_server_name")
            .contains(
                "uk_mcp_server_name_environment", "uk_mcp_server_uuid_environment",
                "uk_project_deployment_uuid_environment");

        createMcpServer("shared-name", Environment.DEVELOPMENT);
        createMcpServer("shared-name", Environment.STAGING);

        assertThatThrownBy(() -> createMcpServer("shared-name", Environment.STAGING))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testGetResourceTypeIsMcpServer() {
        assertThat(mcpServerPromotionContributor.getResourceType()).isEqualTo("MCP_SERVER");
    }

    @Test
    void testMcpServerPreviewRefusesWrongSourceEnvironment() {
        McpServer sourceMcpServer = createMcpServer("wrong-environment-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        assertThatThrownBy(
            () -> mcpServerPromotionContributor.preview(sourceMcpServerId, Environment.STAGING, Environment.PRODUCTION))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(EnvironmentPromotionErrorType.SOURCE_ENVIRONMENT_MISMATCH.getErrorKey());
    }

    @Test
    void testPreviewOnFreshTargetReportsCreate() {
        long componentOnlyConnectionId = createConnection(Environment.DEVELOPMENT, "slack-api");

        McpServer sourceMcpServer = createMcpServer("fresh-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        bindConnection(
            Objects.requireNonNull(sourceMcpProject.getProjectDeploymentId(), "projectDeploymentId"),
            developmentConnectionId);

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, componentOnlyConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.resourceType()).isEqualTo("MCP_SERVER");
        assertThat(preview.sourceEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(preview.existingTargetId()).isNull();
        assertThat(preview.existingTargetName()).isNull();
        assertThat(changesOfType(preview, "MCP_PROJECT"))
            .extracting(PromotionChange::kind, PromotionChange::name, PromotionChange::detail)
            .containsExactly(tuple(Kind.CREATE, "Test Project", "v1"));
        assertThat(preview.warnings())
            .contains("A new server URL and secret key will be generated for the promoted server.");

        PromotionConnectionCandidate stagingCandidate =
            new PromotionConnectionCandidate(stagingConnectionId, CONNECTION_NAME);

        assertThat(preview.connections())
            .containsExactly(
                new PromotionConnectionMapping(
                    developmentConnectionId, CONNECTION_NAME, COMPONENT_NAME, CONNECTION_VERSION, stagingConnectionId,
                    List.of(), List.of("Test Workflow 1 › " + WORKFLOW_NODE_NAME), List.of(stagingCandidate)),
                new PromotionConnectionMapping(
                    componentOnlyConnectionId, "slack-api", COMPONENT_NAME, CONNECTION_VERSION, null, List.of(),
                    List.of(),
                    List.of(stagingCandidate)));
    }

    @Test
    void testPreviewAndPromoteRejectSameUuidServerInAnotherWorkspace() {
        McpServer sourceMcpServer = createMcpServer("lineage-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        long otherWorkspaceId = createWorkspace("other-workspace");

        McpServer otherWorkspaceMcpServer = workspaceMcpServerFacade.createWorkspaceMcpServer(
            "elsewhere-mcp", PlatformType.AUTOMATION, Environment.STAGING, false, false, false, otherWorkspaceId,
            sourceMcpServer.getUuid());

        assertThatThrownBy(() -> mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(EnvironmentPromotionErrorType.TARGET_LINEAGE_CONFLICT.getErrorKey());

        assertThatThrownBy(() -> mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(EnvironmentPromotionErrorType.TARGET_LINEAGE_CONFLICT.getErrorKey());

        McpServer unchangedMcpServer =
            mcpServerService.getMcpServer(Objects.requireNonNull(otherWorkspaceMcpServer.getId(), "id"));

        assertThat(unchangedMcpServer.getName()).isEqualTo("elsewhere-mcp");
        assertThat(mcpServerService.fetchMcpServer(sourceLineageUuid(sourceMcpServer), Environment.STAGING))
            .map(McpServer::getId)
            .contains(otherWorkspaceMcpServer.getId());
    }

    @Test
    void testPreviewOnExistingTargetReportsTheTargetProjectVersion() {
        McpServer sourceMcpServer = createMcpServer("existing-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        long sourceProjectDeploymentId =
            Objects.requireNonNull(sourceMcpProject.getProjectDeploymentId(), "projectDeploymentId");

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        mcpServerFacade.updateMcpServer(result.targetId(), "Target-owned name", null, null, null);

        projectFacade.publishProject(projectId, "v2", false);
        changeProjectVersion(sourceProjectDeploymentId, 2);

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.existingTargetId()).isEqualTo(result.targetId());
        assertThat(preview.existingTargetName()).isEqualTo("Target-owned name");
        assertThat(changesOfType(preview, "MCP_PROJECT"))
            .extracting(PromotionChange::kind, PromotionChange::name, PromotionChange::detail)
            .containsExactly(tuple(Kind.UPDATE, "Test Project", "v1 → v2"));
        assertThat(preview.connections())
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .containsExactly(stagingConnectionId);
    }

    @Test
    void testPromoteCreatesComponentsWithTheSuggestedConnectionAndCarriesToolEnabledFromTheSource() {
        McpServer sourceMcpServer = createMcpServer("tools-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpComponent sourceMcpComponent = mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of()), new McpTool("listChannels", Map.of())));

        disableMcpTool(Objects.requireNonNull(sourceMcpComponent.getId(), "id"), "sendMessage");

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        List<McpComponent> targetMcpComponents = mcpComponentService.getMcpServerMcpComponents(result.targetId());

        assertThat(targetMcpComponents).singleElement()
            .satisfies(targetMcpComponent -> {
                assertThat(targetMcpComponent.getComponentName()).isEqualTo(COMPONENT_NAME);
                assertThat(targetMcpComponent.getMcpServerId()).isEqualTo(result.targetId());
                assertThat(targetMcpComponent.getConnectionId()).isEqualTo(stagingConnectionId);
            });

        long targetMcpComponentId = mcpComponentId(result.targetId(), COMPONENT_NAME);

        assertThat(mcpToolEnabledByName(targetMcpComponentId))
            .containsExactlyInAnyOrderEntriesOf(Map.of("sendMessage", false, "listChannels", true));
        assertThat(result.unresolvedConnectionIds()).isEmpty();
    }

    @Test
    void testPromoteReportsAComponentConnectionThatResolvesToNothing() {
        long componentOnlyConnectionId = createConnection(Environment.DEVELOPMENT, "slack-api");

        McpServer sourceMcpServer = createMcpServer("unresolved-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, componentOnlyConnectionId),
            List.of());

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.unresolvedConnectionIds()).containsExactly(componentOnlyConnectionId);
        assertThat(result.warnings())
            .containsExactly("Component slack needs a connection in the target and was saved without one");
        assertThat(preview.warnings())
            .contains("Component slack will be saved without a connection unless one is chosen");
        assertThat(mcpComponentConnectionIds(result.targetId())).containsExactly((Long) null);
    }

    @Test
    void testPromoteAcceptsAConnectionMappingForAComponentOnlyConnection() {
        long componentOnlyConnectionId = createConnection(Environment.DEVELOPMENT, "slack-api");
        long mappedStagingConnectionId = createConnection(Environment.STAGING, "slack-api-staging");

        McpServer sourceMcpServer = createMcpServer("mapped-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, componentOnlyConnectionId),
            List.of());

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(componentOnlyConnectionId, mappedStagingConnectionId), null);

        assertThat(result.unresolvedConnectionIds()).isEmpty();
        assertThat(mcpComponentConnectionIds(result.targetId())).containsExactly(mappedStagingConnectionId);
    }

    @Test
    void testPromoteRejectsConnectionMappingForConnectionTheSourceDoesNotUse() {
        long unusedDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "unused-slack");

        McpServer sourceMcpServer = createMcpServer("unused-mapping-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        bindConnection(
            Objects.requireNonNull(sourceMcpProject.getProjectDeploymentId(), "projectDeploymentId"),
            developmentConnectionId);

        assertThatThrownBy(
            () -> mcpServerPromotionContributor.promote(
                sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING,
                Map.of(unusedDevelopmentConnectionId, stagingConnectionId), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID.getErrorKey());

        assertThat(mcpServerService.fetchMcpServer(sourceLineageUuid(sourceMcpServer), Environment.STAGING))
            .isEmpty();
    }

    @Test
    void testPromoteUpdateLeavesTheTargetServerRowAndItsTagsAlone() {
        McpServer sourceMcpServer = createMcpServer("row-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.updateMcpServerTags(sourceMcpServerId, List.of(new Tag("source-tag")));
        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();
        long targetProjectDeploymentId = mcpProjectDeploymentId(singleMcpProjectId(targetId));

        mcpServerFacade.updateMcpServer(targetId, "Target-owned name", null, null, null);
        mcpServerFacade.updateMcpServerTags(targetId, List.of(new Tag("target-tag")));
        mcpServerFacade.updateMcpServer(sourceMcpServerId, null, null, null, true);
        mcpServerFacade.updateMcpServerToolAuthorization(sourceMcpServerId, true);

        EnvironmentPromotionResult secondResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(secondResult.created()).isFalse();
        assertThat(secondResult.targetId()).isEqualTo(targetId);

        McpServer targetMcpServer = mcpServerService.getMcpServer(targetId);

        assertThat(targetMcpServer.getName()).isEqualTo("Target-owned name");
        assertThat(targetMcpServer.isAuthenticationRequired()).isFalse();
        assertThat(targetMcpServer.isEnforceToolAuthorization()).isFalse();
        assertThat(mcpServerTagNames(targetId)).containsExactly("target-tag");
        assertThat(mcpServerService.getMcpServers(PlatformType.AUTOMATION)).hasSize(2);
        assertThat(mcpProjectDeploymentId(singleMcpProjectId(targetId))).isEqualTo(targetProjectDeploymentId);
    }

    @Test
    void testPromoteUpdateCreatesAMappingRowForAWorkflowTheTargetDoesNotExposeYet() {
        long twoWorkflowProjectId = createPublishedProject("Two Workflow Project", 2);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(twoWorkflowProjectId, 1);

        ProjectWorkflow keptProjectWorkflow = projectWorkflows.get(0);
        ProjectWorkflow addedProjectWorkflow = projectWorkflows.get(1);

        McpServer sourceMcpServer = createMcpServer("added-workflow-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, twoWorkflowProjectId, 1, List.of(keptProjectWorkflow.getWorkflowId()));

        long sourceMcpProjectId = Objects.requireNonNull(sourceMcpProject.getId(), "id");

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetMcpProjectId = singleMcpProjectId(result.targetId());
        long keptTargetMcpProjectWorkflowId =
            mcpProjectWorkflowIdOfWorkflow(targetMcpProjectId, keptProjectWorkflow.getWorkflowId());

        mcpProjectFacade.updateMcpProject(
            sourceMcpProjectId, List.of(keptProjectWorkflow.getWorkflowId(), addedProjectWorkflow.getWorkflowId()));
        mcpProjectWorkflowService.updateParameters(
            mcpProjectWorkflowIdOfWorkflow(sourceMcpProjectId, addedProjectWorkflow.getWorkflowId()),
            Map.of("toolName", "addedTool"));

        mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(singleMcpProjectId(result.targetId())).isEqualTo(targetMcpProjectId);
        assertThat(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(targetMcpProjectId)).hasSize(2);
        assertThat(mcpProjectWorkflowIdOfWorkflow(targetMcpProjectId, keptProjectWorkflow.getWorkflowId()))
            .isEqualTo(keptTargetMcpProjectWorkflowId);
        assertThat(
            mcpProjectWorkflowParameters(
                mcpProjectWorkflowIdOfWorkflow(targetMcpProjectId, addedProjectWorkflow.getWorkflowId())))
                    .containsEntry("toolName", "addedTool");
    }

    @Test
    void testPreviewValidatesEveryProject() {
        McpServer sourceMcpServer = createMcpServer("draft-preview-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        moveToDraftVersion(Objects.requireNonNull(sourceMcpProject.getProjectDeploymentId(), "projectDeploymentId"));

        assertThatThrownBy(
            () -> mcpServerPromotionContributor.preview(sourceMcpServerId, Environment.DEVELOPMENT,
                Environment.STAGING))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(ProjectDeploymentErrorType.INVALID_PROJECT_VERSION.getErrorKey());
    }

    @Test
    void testPromoteOmitsTheTargetUrlWhenTheCallerMayNotReadTheSecretKey() {
        McpServer sourceMcpServer = createMcpServer("hidden-key-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();

        assertThat(firstResult.targetUrl()).isNotNull();

        doReturn(false).when(permissionService)
            .hasResourceScope(targetId, "McpServer", "MCP_EDIT");

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.targetId()).isEqualTo(targetId);
        assertThat(result.created()).isFalse();
        assertThat(result.targetUrl()).isNull();
    }

    @Test
    void testPromoteUpdateCreatesATargetProjectForASourceProjectTheTargetIsMissing() {
        McpServer sourceMcpServer = createMcpServer("missing-project-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(mcpProjectIds(firstResult.targetId())).isEmpty();

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.created()).isFalse();
        assertThat(result.targetId()).isEqualTo(firstResult.targetId());

        long targetProjectDeploymentId = mcpProjectDeploymentId(singleMcpProjectId(result.targetId()));

        ProjectDeployment targetProjectDeployment =
            projectDeploymentService.getProjectDeployment(targetProjectDeploymentId);

        assertThat(targetProjectDeployment.getProjectId()).isEqualTo(projectId);
        assertThat(targetProjectDeployment.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(targetProjectDeployment.getProjectVersion()).isEqualTo(1);
        assertThat(projectDeploymentWorkflowIds(targetProjectDeploymentId)).containsExactly(projectWorkflowId(1));
    }

    @Test
    void testPromoteCollectsTheWarningsOfEveryProject() {
        McpServer sourceMcpServer = createMcpServer("missing-connection-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");
        long otherProjectId = createPublishedProject("Other Project", 1);

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));
        mcpProjectFacade.createMcpProject(
            sourceMcpServerId, otherProjectId, 1, List.of(projectWorkflowId(otherProjectId, 1)));

        requireWorkflowConnection();

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        String previewWarning = "Workflow Test Workflow 1 will be added disabled unless it gets a connection for " +
            COMPONENT_NAME;

        assertThat(preview.warnings()).filteredOn(previewWarning::equals)
            .hasSize(2);

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        String warning = "Workflow Test Workflow 1 needs a connection for " + COMPONENT_NAME +
            " in the target and was added disabled";

        assertThat(result.warnings()).containsExactly(warning, warning);
    }

    @Test
    void testPromoteCreatesTheTargetProjectWithTheMappedConnection() {
        McpServer sourceMcpServer = createMcpServer("mapped-connection-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        bindConnection(mcpProjectDeploymentId(singleMcpProjectId(sourceMcpServerId)), developmentConnectionId);

        long mappedStagingConnectionId = createConnection(Environment.STAGING, "mapped-slack");

        requireWorkflowConnection();

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(developmentConnectionId, mappedStagingConnectionId), null);

        assertThat(result.warnings()).isEmpty();

        long targetMcpProjectId = singleMcpProjectId(result.targetId());

        assertThat(
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(mcpProjectDeploymentId(targetMcpProjectId)))
                .singleElement()
                .satisfies(projectDeploymentWorkflow -> {
                    assertThat(projectDeploymentWorkflow.isEnabled()).isTrue();
                    assertThat(projectDeploymentWorkflow.getConnections())
                        .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                        .containsExactly(mappedStagingConnectionId);
                });
        assertThat(singleMcpProjectWorkflowId(targetMcpProjectId)).isPositive();
    }

    @Test
    void testPromoteUpdateKeepsTheTargetComponentConnectionAndItsToolEnabledFlags() {
        long otherStagingConnectionId = createConnection(Environment.STAGING, "slack-other");

        McpServer sourceMcpServer = createMcpServer("kept-component-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();
        long targetMcpComponentId = mcpComponentId(targetId, COMPONENT_NAME);

        changeMcpComponentConnection(targetMcpComponentId, otherStagingConnectionId);
        disableMcpTool(targetMcpComponentId, "sendMessage");

        mcpServerFacade.create(
            new McpComponent("github", 1, targetId, null), List.of(new McpTool("createIssue", Map.of())));

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            preview.destructiveChangesHash());

        assertThat(connectionIdsByMcpComponentId(targetId))
            .containsExactlyEntriesOf(Map.of(targetMcpComponentId, otherStagingConnectionId));
        assertThat(mcpToolEnabledByName(targetMcpComponentId)).containsExactlyEntriesOf(Map.of("sendMessage", false));
    }

    @Test
    void testPreviewWarnsWhenAnotherLineageHoldsTheTargetName() {
        McpServer sourceMcpServer = createMcpServer("taken-mcp", Environment.DEVELOPMENT);

        createMcpServer("taken-mcp", Environment.STAGING);

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            Objects.requireNonNull(sourceMcpServer.getId(), "id"), Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.warnings())
            .contains(
                "An MCP server named \"taken-mcp\" already exists in Staging; rename one of them before promoting.");
    }

    @Test
    void testPromoteRejectsCreatingACounterpartWhoseNameAnotherLineageAlreadyHolds() {
        McpServer sourceMcpServer = createMcpServer("taken-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        createMcpServer("taken-mcp", Environment.STAGING);

        assertThatThrownBy(
            () -> mcpServerPromotionContributor.promote(
                sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT.getErrorKey());

        assertThat(mcpServerService.fetchMcpServer(sourceLineageUuid(sourceMcpServer), Environment.STAGING))
            .isEmpty();
        assertThat(mcpServerService.getMcpServers(PlatformType.AUTOMATION)).hasSize(2);
    }

    @Test
    void testPromoteDoesNotCheckTheNameWhenUpdatingAnExistingCounterpart() {
        McpServer sourceMcpServer = createMcpServer("renamed-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        mcpServerFacade.updateMcpServer(firstResult.targetId(), "Target-owned name", null, null, null);

        createMcpServer("renamed-mcp", Environment.STAGING);

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.created()).isFalse();
        assertThat(result.targetId()).isEqualTo(firstResult.targetId());
    }

    @Test
    void testPromoteRejectsPromotionIntoTheSameEnvironment() {
        McpServer sourceMcpServer = createMcpServer("same-environment-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        assertThatThrownBy(
            () -> mcpServerPromotionContributor.promote(
                sourceMcpServerId, Environment.DEVELOPMENT, Environment.DEVELOPMENT, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());

        assertThat(mcpServerService.getMcpServers(PlatformType.AUTOMATION)).hasSize(1);
    }

    @Test
    void testPromoteValidatesEveryProjectBeforeWritingAnything() {
        McpServer sourceMcpServer = createMcpServer("draft-promote-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        McpProject sourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        moveToDraftVersion(Objects.requireNonNull(sourceMcpProject.getProjectDeploymentId(), "projectDeploymentId"));

        assertThatThrownBy(
            () -> mcpServerPromotionContributor.promote(
                sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(ProjectDeploymentErrorType.INVALID_PROJECT_VERSION.getErrorKey());

        assertThat(mcpServerService.fetchMcpServer(sourceLineageUuid(sourceMcpServer), Environment.STAGING))
            .isEmpty();
    }

    private void changeMcpComponentConnection(long mcpComponentId, long connectionId) {
        McpComponent currentMcpComponent = mcpComponentService.getMcpComponent(mcpComponentId);

        McpComponent changedMcpComponent = new McpComponent(
            currentMcpComponent.getComponentName(), currentMcpComponent.getComponentVersion(),
            currentMcpComponent.getMcpServerId(), connectionId, currentMcpComponent.getVersion());

        changedMcpComponent.setId(mcpComponentId);

        mcpServerFacade.update(changedMcpComponent, null, mcpToolService.getMcpComponentMcpTools(mcpComponentId));
    }

    private void disableMcpTool(long mcpComponentId, String toolName) {
        for (McpTool mcpTool : mcpToolService.getMcpComponentMcpTools(mcpComponentId)) {
            if (Objects.equals(mcpTool.getName(), toolName)) {
                mcpToolService.updateEnabled(Objects.requireNonNull(mcpTool.getId(), "id"), false);
            }
        }
    }

    private long mcpProjectDeploymentId(long mcpProjectId) {
        ProjectDeployment projectDeployment = mcpProjectDeployment(mcpProjectId);

        return Objects.requireNonNull(projectDeployment.getId(), "id");
    }

    private long mcpProjectWorkflowIdOfWorkflow(long mcpProjectId, String workflowId) {
        for (McpProjectWorkflow mcpProjectWorkflow : mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(
            mcpProjectId)) {

            ProjectDeploymentWorkflow projectDeploymentWorkflow =
                projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                    Objects.requireNonNull(
                        mcpProjectWorkflow.getProjectDeploymentWorkflowId(), "projectDeploymentWorkflowId"));

            if (Objects.equals(projectDeploymentWorkflow.getWorkflowId(), workflowId)) {
                return Objects.requireNonNull(mcpProjectWorkflow.getId(), "id");
            }
        }

        throw new AssertionError("No mapping for workflow " + workflowId + " on MCP project " + mcpProjectId);
    }

    private List<String> mcpServerTagNames(long mcpServerId) {
        McpServer mcpServer = mcpServerService.getMcpServer(mcpServerId);

        Map<McpServer, List<Tag>> tagsByMcpServer = mcpServerFacade.getMcpServerTags(List.of(mcpServer));

        List<String> tagNames = new ArrayList<>();

        for (Tag tag : tagsByMcpServer.getOrDefault(mcpServer, List.of())) {
            tagNames.add(tag.getName());
        }

        return tagNames;
    }

    private Map<String, Boolean> mcpToolEnabledByName(long mcpComponentId) {
        Map<String, Boolean> enabledByName = new HashMap<>();

        for (McpTool mcpTool : mcpToolService.getMcpComponentMcpTools(mcpComponentId)) {
            enabledByName.put(mcpTool.getName(), mcpTool.isEnabled());
        }

        return enabledByName;
    }

    private void moveToDraftVersion(long projectDeploymentId) {
        Project project = projectService.getProject(projectId);

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?", project.getLastProjectVersion(),
            projectDeploymentId);
    }

    private List<String> projectDeploymentWorkflowIds(long projectDeploymentId) {
        List<String> workflowIds = new ArrayList<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            workflowIds.add(projectDeploymentWorkflow.getWorkflowId());
        }

        return workflowIds;
    }

    private static UUID sourceLineageUuid(McpServer sourceMcpServer) {
        return Objects.requireNonNull(sourceMcpServer.getUuid(), "uuid");
    }

    private static List<String> changeLines(EnvironmentPromotionPreview preview) {
        List<String> changeLines = new ArrayList<>();

        for (PromotionChange change : preview.changes()) {
            changeLines.add(change.kind() + "|" + changeLine(change));
        }

        return changeLines;
    }

    private static String changeLine(PromotionChange change) {
        String parentName = change.parentName();

        return change.assetType() + "|" + (parentName == null ? "" : parentName) + "|" + change.key();
    }

    private static List<PromotionChange> changesOfType(EnvironmentPromotionPreview preview, String assetType) {
        List<PromotionChange> changes = new ArrayList<>();

        for (PromotionChange change : preview.changes()) {
            if (Objects.equals(change.assetType(), assetType)) {
                changes.add(change);
            }
        }

        return changes;
    }

    private static List<String> destructiveChangeLines(EnvironmentPromotionPreview preview) {
        List<String> destructiveChangeLines = new ArrayList<>();

        for (PromotionChange change : preview.changes()) {
            if (change.destructive()) {
                destructiveChangeLines.add(changeLine(change));
            }
        }

        return destructiveChangeLines;
    }

    private long mcpComponentId(long mcpServerId, String componentName) {
        for (McpComponent mcpComponent : mcpComponentService.getMcpServerMcpComponents(mcpServerId)) {
            if (Objects.equals(mcpComponent.getComponentName(), componentName)) {
                return Objects.requireNonNull(mcpComponent.getId(), "id");
            }
        }

        throw new AssertionError("No MCP component " + componentName + " on server " + mcpServerId);
    }

    @Test
    void testANewComponentCopiesTheRolesWithTheMemberScopeInTheTarget() {
        long sourceMcpServerId = createMcpServerWithRoles("role-copy-mcp");

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);
        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(requiredRoles(mcpComponentId(result.targetId(), COMPONENT_NAME))).containsExactly(EDITOR_ROLE);
        assertThat(result.warnings()).isEmpty();
        assertThat(preview.warnings()).doesNotContain(MISSING_ROLES_WARNING);

        verify(permissionService, atLeastOnce()).hasWorkspaceScope(
            workspaceId, "WORKSPACE_MEMBER_MANAGE", Environment.STAGING);
    }

    @Test
    void testANewComponentHasNoRolesWithoutTheMemberScopeInTheTarget() {
        long sourceMcpServerId = createMcpServerWithRoles("role-warning-mcp");

        denyMemberScope();

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);
        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(requiredRoles(mcpComponentId(result.targetId(), COMPONENT_NAME))).isEmpty();
        assertThat(result.warnings()).containsExactly(MISSING_ROLES_WARNING);
        assertThat(preview.warnings()).contains(MISSING_ROLES_WARNING);
    }

    @Test
    void testAComponentWithoutRolesGivesNoRoleWarning() {
        McpServer sourceMcpServer = createMcpServer("no-roles-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of());

        denyMemberScope();

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);
        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(preview.warnings()).doesNotContain(MISSING_ROLES_WARNING);
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void testAComponentThatKeepsItsConnectionKeepsItsOwnRoles() {
        long sourceMcpServerId = createMcpServerWithRoles("role-kept-mcp");

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetMcpComponentId = mcpComponentId(firstResult.targetId(), COMPONENT_NAME);

        mcpComponentRoleService.updateRequiredRoles(targetMcpComponentId, List.of(ADMIN_ROLE));

        denyMemberScope();

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);
        EnvironmentPromotionResult secondResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            preview.destructiveChangesHash());

        assertThat(requiredRoles(targetMcpComponentId)).containsExactly(ADMIN_ROLE);
        assertThat(preview.warnings()).doesNotContain(MISSING_ROLES_WARNING);
        assertThat(secondResult.warnings()).isEmpty();
    }

    @Test
    void testAComponentWithADifferentConnectionReportsItsReplacedRoles() {
        long sourceMcpServerId = createMcpServerWithRoles("role-replaced-mcp");

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetMcpComponentId = mcpComponentId(firstResult.targetId(), COMPONENT_NAME);

        mcpComponentRoleService.updateRequiredRoles(targetMcpComponentId, List.of(ADMIN_ROLE));

        long otherStagingConnectionId = createConnection(Environment.STAGING, "slack-other");

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);
        EnvironmentPromotionResult secondResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(developmentConnectionId, otherStagingConnectionId), preview.destructiveChangesHash());

        assertThat(requiredRoles(targetMcpComponentId)).containsExactly(EDITOR_ROLE);
        assertThat(secondResult.warnings()).containsExactly(
            "Component %s gets a different connection in Staging, so its roles there are replaced with the promoted ones"
                .formatted(COMPONENT_NAME));
    }

    @Test
    void testComponentsThatSwapConnectionsKeepNeitherOldRoles() {
        long firstDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "slack-first");
        long secondDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "slack-second");
        long firstStagingConnectionId = createConnection(Environment.STAGING, "slack-first");
        long secondStagingConnectionId = createConnection(Environment.STAGING, "slack-second");

        McpServer sourceMcpServer = createMcpServer("role-swap-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        for (long connectionId : List.of(firstDevelopmentConnectionId, secondDevelopmentConnectionId)) {
            mcpServerFacade.create(
                new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, connectionId),
                List.of(new McpTool("sendMessage", Map.of())));
        }

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        Set<Long> targetMcpComponentIds = connectionIdsByMcpComponentId(firstResult.targetId()).keySet();

        for (long targetMcpComponentId : targetMcpComponentIds) {
            mcpComponentRoleService.updateRequiredRoles(targetMcpComponentId, List.of(ADMIN_ROLE));
        }

        denyMemberScope();

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);
        EnvironmentPromotionResult secondResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(
                firstDevelopmentConnectionId, secondStagingConnectionId,
                secondDevelopmentConnectionId, firstStagingConnectionId),
            preview.destructiveChangesHash());

        assertThat(targetMcpComponentIds).hasSize(2)
            .allSatisfy(targetMcpComponentId -> assertThat(requiredRoles(targetMcpComponentId)).isEmpty());
        assertThat(secondResult.warnings()).containsExactly(MISSING_ROLES_WARNING, MISSING_ROLES_WARNING);
    }

    @Test
    void testRePromotionSwapsTheRequestedConnectionsOfRepeatedComponentCopies() {
        long firstDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "slack-first");
        long secondDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "slack-second");
        long firstStagingConnectionId = createConnection(Environment.STAGING, "slack-first");
        long secondStagingConnectionId = createConnection(Environment.STAGING, "slack-second");

        McpServer sourceMcpServer = createMcpServer("swapped-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, firstDevelopmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));
        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, secondDevelopmentConnectionId),
            List.of(new McpTool("sendMessage", Map.of())));

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        Map<Long, Long> connectionIdsByMcpComponentId = connectionIdsByMcpComponentId(result.targetId());

        EnvironmentPromotionPreview swapPreview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(
                firstDevelopmentConnectionId, secondStagingConnectionId,
                secondDevelopmentConnectionId, firstStagingConnectionId),
            swapPreview.destructiveChangesHash());

        Map<Long, Long> swappedConnectionIdsByMcpComponentId = connectionIdsByMcpComponentId(result.targetId());

        assertThat(swappedConnectionIdsByMcpComponentId.keySet())
            .containsExactlyInAnyOrderElementsOf(connectionIdsByMcpComponentId.keySet());

        for (Map.Entry<Long, Long> entry : connectionIdsByMcpComponentId.entrySet()) {
            long expectedConnectionId = entry.getValue() == firstStagingConnectionId
                ? secondStagingConnectionId : firstStagingConnectionId;

            assertThat(swappedConnectionIdsByMcpComponentId).containsEntry(entry.getKey(), expectedConnectionId);
        }
    }

    @Test
    void testPromoteUpdateGivesANewProjectAndANewComponentTheConnectionTheTargetServerAlreadyUses() {
        long targetOwnConnectionId = createConnection(Environment.STAGING, "staging-slack");
        long otherProjectId = createPublishedProject("Other Project", 1);

        McpServer sourceMcpServer = createMcpServer("reused-connection-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        bindConnection(mcpProjectDeploymentId(singleMcpProjectId(sourceMcpServerId)), developmentConnectionId);

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(developmentConnectionId, targetOwnConnectionId), null);

        McpProject otherSourceMcpProject = mcpProjectFacade.createMcpProject(
            sourceMcpServerId, otherProjectId, 1, List.of(projectWorkflowId(otherProjectId, 1)));

        bindConnection(
            Objects.requireNonNull(otherSourceMcpProject.getProjectDeploymentId(), "projectDeploymentId"),
            developmentConnectionId);

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of());

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.connections())
            .singleElement()
            .satisfies(connectionMapping -> {
                assertThat(connectionMapping.suggestedTargetConnectionId()).isEqualTo(targetOwnConnectionId);
                assertThat(connectionMapping.existingTargetConnectionIds()).containsExactly(targetOwnConnectionId);
            });

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            preview.destructiveChangesHash());

        assertThat(result.targetId()).isEqualTo(firstResult.targetId());
        assertThat(result.unresolvedConnectionIds()).isEmpty();
        assertThat(result.warnings()).isEmpty();
        assertThat(targetWorkflowConnectionIds(result.targetId()))
            .containsExactly(targetOwnConnectionId, targetOwnConnectionId);
        assertThat(mcpComponentConnectionIds(result.targetId())).containsExactly(targetOwnConnectionId);
    }

    @Test
    void testPromoteUpdateLeavesANewComponentUnsetWhenTheTargetServerUsesSeveralConnections() {
        long firstStagingConnectionId = createConnection(Environment.STAGING, "slack-first");
        long secondStagingConnectionId = createConnection(Environment.STAGING, "slack-second");
        long otherProjectId = createPublishedProject("Other Project", 1);

        McpServer sourceMcpServer = createMcpServer("several-connections-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));
        mcpProjectFacade.createMcpProject(
            sourceMcpServerId, otherProjectId, 1, List.of(projectWorkflowId(otherProjectId, 1)));

        for (long sourceMcpProjectId : mcpProjectIds(sourceMcpServerId)) {
            bindConnection(mcpProjectDeploymentId(sourceMcpProjectId), developmentConnectionId);
        }

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        List<Long> targetMcpProjectIds = mcpProjectIds(firstResult.targetId());

        bindConnection(mcpProjectDeploymentId(targetMcpProjectIds.get(0)), firstStagingConnectionId);
        bindConnection(mcpProjectDeploymentId(targetMcpProjectIds.get(1)), secondStagingConnectionId);

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of());

        EnvironmentPromotionPreview preview = mcpServerPromotionContributor.preview(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.connections())
            .singleElement()
            .satisfies(connectionMapping -> {
                assertThat(connectionMapping.suggestedTargetConnectionId()).isNull();
                assertThat(connectionMapping.existingTargetConnectionIds())
                    .containsExactly(firstStagingConnectionId, secondStagingConnectionId);
            });
        assertThat(preview.warnings())
            .containsExactly("Component slack will be saved without a connection unless one is chosen");

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            preview.destructiveChangesHash());

        assertThat(result.warnings())
            .containsExactly("Component slack needs a connection in the target and was saved without one");
        assertThat(result.unresolvedConnectionIds()).containsExactly(developmentConnectionId);
        assertThat(targetWorkflowConnectionIds(result.targetId()))
            .containsExactly(firstStagingConnectionId, secondStagingConnectionId);
        assertThat(mcpComponentConnectionIds(result.targetId())).containsExactly((Long) null);
    }

    @Test
    void testPromoteUpdateDoesNotGiveANewComponentTheConnectionItsSiblingHolds() {
        long otherDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "unmatched-slack");
        long sharedStagingConnectionId = createConnection(Environment.STAGING, "staging-slack");

        McpServer sourceMcpServer = createMcpServer("sibling-mcp", Environment.DEVELOPMENT);

        long sourceMcpServerId = Objects.requireNonNull(sourceMcpServer.getId(), "id");

        mcpProjectFacade.createMcpProject(sourceMcpServerId, projectId, 1, List.of(projectWorkflowId(1)));

        bindConnection(mcpProjectDeploymentId(singleMcpProjectId(sourceMcpServerId)), otherDevelopmentConnectionId);

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, developmentConnectionId),
            List.of());

        EnvironmentPromotionResult firstResult = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(
                developmentConnectionId, sharedStagingConnectionId,
                otherDevelopmentConnectionId, sharedStagingConnectionId),
            null);

        mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, sourceMcpServerId, otherDevelopmentConnectionId),
            List.of());

        EnvironmentPromotionResult result = mcpServerPromotionContributor.promote(
            sourceMcpServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.targetId()).isEqualTo(firstResult.targetId());
        assertThat(result.unresolvedConnectionIds()).containsExactly(otherDevelopmentConnectionId);
        assertThat(result.warnings())
            .containsExactly("Component slack needs a connection in the target and was saved without one");
        assertThat(mcpComponentConnectionIds(result.targetId()))
            .containsExactlyInAnyOrder(sharedStagingConnectionId, null);
    }

    private List<Long> targetWorkflowConnectionIds(long targetMcpServerId) {
        List<Long> connectionIds = new ArrayList<>();

        for (long targetMcpProjectId : mcpProjectIds(targetMcpServerId)) {
            List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
                projectDeploymentWorkflowService.getProjectDeploymentWorkflows(
                    mcpProjectDeploymentId(targetMcpProjectId));

            for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
                for (ProjectDeploymentWorkflowConnection connection : projectDeploymentWorkflow.getConnections()) {
                    connectionIds.add(connection.getConnectionId());
                }
            }
        }

        return connectionIds;
    }

    private Map<Long, Long> connectionIdsByMcpComponentId(long mcpServerId) {
        Map<Long, Long> connectionIdsByMcpComponentId = new HashMap<>();

        for (McpComponent mcpComponent : mcpComponentService.getMcpServerMcpComponents(mcpServerId)) {
            connectionIdsByMcpComponentId.put(mcpComponent.getId(), mcpComponent.getConnectionId());
        }

        return connectionIdsByMcpComponentId;
    }

    private List<Long> mcpComponentConnectionIds(long mcpServerId) {
        List<Long> connectionIds = new ArrayList<>();

        for (McpComponent mcpComponent : mcpComponentService.getMcpServerMcpComponents(mcpServerId)) {
            connectionIds.add(mcpComponent.getConnectionId());
        }

        return connectionIds;
    }

    private List<String> mcpComponentNames(long mcpServerId) {
        List<String> componentNames = new ArrayList<>();

        for (McpComponent mcpComponent : mcpComponentService.getMcpServerMcpComponents(mcpServerId)) {
            componentNames.add(mcpComponent.getComponentName());
        }

        return componentNames;
    }

    private ProjectDeployment mcpProjectDeployment(long mcpProjectId) {
        Long projectDeploymentId = jdbcTemplate.queryForObject(
            "SELECT project_deployment_id FROM mcp_project WHERE id = ?", Long.class, mcpProjectId);

        return projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(projectDeploymentId, "projectDeploymentId"));
    }

    private List<Long> mcpProjectIds(long mcpServerId) {
        return jdbcTemplate.queryForList(
            "SELECT id FROM mcp_project WHERE mcp_server_id = ? ORDER BY id", Long.class, mcpServerId);
    }

    private List<String> mcpToolNames(long mcpComponentId) {
        List<String> toolNames = new ArrayList<>();

        for (McpTool mcpTool : mcpToolService.getMcpComponentMcpTools(mcpComponentId)) {
            toolNames.add(mcpTool.getName());
        }

        return toolNames;
    }

    private void requireWorkflowConnection() {
        doCallRealMethod().when(componentConnectionFacade)
            .getComponentConnections(any(Workflow.class));
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenReturn(
                List.of(
                    new ComponentConnection(
                        COMPONENT_NAME, CONNECTION_VERSION, WORKFLOW_NODE_NAME, WORKFLOW_CONNECTION_KEY, true)));
    }

    private void bindConnection(long projectDeploymentId, long connectionId) {
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(projectDeploymentId);

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
            projectDeploymentWorkflow.setConnections(
                List.of(
                    new ProjectDeploymentWorkflowConnection(
                        connectionId, WORKFLOW_CONNECTION_KEY, WORKFLOW_NODE_NAME)));

            projectDeploymentWorkflowService.update(projectDeploymentWorkflow);
        }
    }

    private void changeProjectVersion(long projectDeploymentId, int projectVersion) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);
        Map<String, String> workflowIdsByUuid = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            workflowIdsByUuid.put(projectWorkflow.getUuidAsString(), projectWorkflow.getWorkflowId());
        }

        Map<String, String> uuidsByWorkflowId = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(
            projectId, projectDeployment.getProjectVersion())) {

            uuidsByWorkflowId.put(projectWorkflow.getWorkflowId(), projectWorkflow.getUuidAsString());
        }

        List<ProjectDeploymentWorkflow> updatedProjectDeploymentWorkflows = new ArrayList<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            ProjectDeploymentWorkflow updatedProjectDeploymentWorkflow = new ProjectDeploymentWorkflow();

            updatedProjectDeploymentWorkflow.setConnections(projectDeploymentWorkflow.getConnections());
            updatedProjectDeploymentWorkflow.setEnabled(projectDeploymentWorkflow.isEnabled());
            updatedProjectDeploymentWorkflow.setInputs(projectDeploymentWorkflow.getInputs());
            updatedProjectDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);
            updatedProjectDeploymentWorkflow.setWorkflowId(
                workflowIdsByUuid.get(uuidsByWorkflowId.get(projectDeploymentWorkflow.getWorkflowId())));

            updatedProjectDeploymentWorkflows.add(updatedProjectDeploymentWorkflow);
        }

        projectDeployment.setProjectVersion(projectVersion);

        projectDeploymentFacade.updateProjectDeployment(
            projectDeployment, updatedProjectDeploymentWorkflows, List.of());
    }

    private long createConnection(Environment environment) {
        return createConnection(environment, CONNECTION_NAME);
    }

    private long createConnection(Environment environment, String name) {
        Connection connection = connectionService.create(
            AuthorizationType.BASIC_AUTH, COMPONENT_NAME, CONNECTION_VERSION, environment.ordinal(), name,
            Map.of("username", "user"), PlatformType.AUTOMATION);

        return Objects.requireNonNull(connection.getId(), "id");
    }

    private long createMcpServerWithRoles(String name) {
        McpServer mcpServer = createMcpServer(name, Environment.DEVELOPMENT);

        long mcpServerId = Objects.requireNonNull(mcpServer.getId(), "id");

        McpComponent mcpComponent = mcpServerFacade.create(
            new McpComponent(COMPONENT_NAME, CONNECTION_VERSION, mcpServerId, developmentConnectionId), List.of());

        mcpComponentRoleService.updateRequiredRoles(
            Objects.requireNonNull(mcpComponent.getId(), "id"), List.of(EDITOR_ROLE));

        return mcpServerId;
    }

    private void denyMemberScope() {
        doReturn(false).when(permissionService)
            .hasWorkspaceScope(workspaceId, "WORKSPACE_MEMBER_MANAGE", Environment.STAGING);
    }

    private List<RequiredRoleDTO> requiredRoles(long mcpComponentId) {
        Map<Long, List<RequiredRoleDTO>> requiredRoles = mcpComponentRoleService.getRequiredRoles(
            List.of(mcpComponentId));

        return requiredRoles.getOrDefault(mcpComponentId, List.of());
    }

    private McpServer createMcpServer(String name, Environment environment) {
        return workspaceMcpServerFacade.createWorkspaceMcpServer(
            name, PlatformType.AUTOMATION, environment, false, false, false, workspaceId, null);
    }

    private long createPublishedProject(String name, int workflowCount) {
        Project project = projectService.create(
            Project.builder()
                .description("test project")
                .name(name)
                .workspaceId(workspaceId)
                .build());

        long createdProjectId = Objects.requireNonNull(project.getId(), "id");

        for (int index = 1; index <= workflowCount; index++) {
            projectWorkflowFacade.addWorkflow(
                createdProjectId,
                "{\"label\": \"Test Workflow " + index + "\", \"description\": \"Test\", \"triggers\": " +
                    "[{\"name\": \"trigger_1\", \"type\": \"workflow/v1/newWorkflowCall\"}], \"tasks\": []}");
        }

        projectFacade.publishProject(createdProjectId, "v1", false);

        return createdProjectId;
    }

    private long createWorkspace(String name) {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES (?, 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class, name);

        return Objects.requireNonNull(createdWorkspaceId, "id");
    }

    private long mcpProjectWorkflowDeploymentWorkflowId(long mcpProjectWorkflowId) {
        McpProjectWorkflow mcpProjectWorkflow = mcpProjectWorkflowService.fetchMcpProjectWorkflow(mcpProjectWorkflowId)
            .orElseThrow();

        return Objects.requireNonNull(
            mcpProjectWorkflow.getProjectDeploymentWorkflowId(), "projectDeploymentWorkflowId");
    }

    private ProjectDeployment projectDeploymentOfWorkflow(long projectDeploymentWorkflowId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentWorkflowId);

        return projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(projectDeploymentWorkflow.getProjectDeploymentId(), "projectDeploymentId"));
    }

    private Map<String, Object> mcpProjectWorkflowParameters(long mcpProjectWorkflowId) {
        McpProjectWorkflow mcpProjectWorkflow = mcpProjectWorkflowService.fetchMcpProjectWorkflow(mcpProjectWorkflowId)
            .orElseThrow();

        return new HashMap<>(mcpProjectWorkflow.getParameters());
    }

    private String projectWorkflowId(int projectVersion) {
        return projectWorkflowId(projectId, projectVersion);
    }

    private String projectWorkflowId(long workflowProjectId, int projectVersion) {
        List<ProjectWorkflow> projectWorkflows =
            projectWorkflowService.getProjectWorkflows(workflowProjectId, projectVersion);

        ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

        return projectWorkflow.getWorkflowId();
    }

    private long singleMcpProjectId(long mcpServerId) {
        Long mcpProjectId = jdbcTemplate.queryForObject(
            "SELECT id FROM mcp_project WHERE mcp_server_id = ?", Long.class, mcpServerId);

        return Objects.requireNonNull(mcpProjectId, "id");
    }

    private long singleMcpProjectWorkflowId(Long mcpProjectId) {
        List<McpProjectWorkflow> mcpProjectWorkflows =
            mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(mcpProjectId);

        assertThat(mcpProjectWorkflows).hasSize(1);

        McpProjectWorkflow mcpProjectWorkflow = mcpProjectWorkflows.getFirst();

        return Objects.requireNonNull(mcpProjectWorkflow.getId(), "id");
    }
}
