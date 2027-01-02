/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.a2a.promotion.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aProjectWorkflow;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.ai.a2a.service.A2aProjectService;
import com.bytechef.automation.ai.a2a.service.A2aProjectWorkflowService;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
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
import com.bytechef.ee.automation.ai.a2a.promotion.config.A2aServerPromotionIntTestConfiguration;
import com.bytechef.ee.automation.ai.a2a.promotion.config.A2aServerPromotionPermissionServiceStub;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionCandidate;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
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
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = A2aServerPromotionIntTestConfiguration.class,
    properties = {
        "bytechef.public-url=" + A2aServerPromotionContributorIntTest.PUBLIC_URL, "bytechef.webhook-url=/webhooks/{id}"
    })
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class A2aServerPromotionContributorIntTest {

    private static final String COMPONENT_NAME = "slack";
    private static final int CONNECTION_VERSION = 1;
    private static final String EMPTY_DESTRUCTIVE_CHANGES_HASH =
        "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
    private static final String CONNECTION_NAME = "slack-account";
    static final String PUBLIC_URL = "https://app.bytechef.test";
    private static final String WORKFLOW_CONNECTION_KEY = "slack";
    private static final String WORKFLOW_NODE_NAME = "slack_1";

    @Autowired
    private A2aProjectFacade a2aProjectFacade;

    @Autowired
    private A2aProjectService a2aProjectService;

    @Autowired
    private A2aProjectWorkflowService a2aProjectWorkflowService;

    @Autowired
    private EnvironmentPromotionContributor a2aServerPromotionContributor;

    @Autowired
    private A2aServerService a2aServerService;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ConnectionRepository connectionRepository;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private A2aServerPromotionPermissionServiceStub permissionService;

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
            .thenAnswer(invocation -> {
                String workflowNodeName = invocation.getArgument(1);
                String workflowConnectionKey = invocation.getArgument(2);

                return new ComponentConnection(
                    workflowConnectionKey, CONNECTION_VERSION, workflowNodeName, workflowConnectionKey, true);
            });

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

        workspaceId = createWorkspace();
        projectId = createPublishedProject();

        developmentConnectionId = createConnection(Environment.DEVELOPMENT);
        stagingConnectionId = createConnection(Environment.STAGING);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute(
            "TRUNCATE TABLE a2a_server, category, connection, project, project_deployment, project_workflow, " +
                "tag, workflow, workspace CASCADE");
    }

    @Test
    void testA2aServerPromotionCreatesTargetInTargetEnvironmentAndSyncsOnRePromotion() {
        A2aServer newA2aServer = new A2aServer("billing-a2a", "Billing agent", Environment.DEVELOPMENT);

        newA2aServer.setAuthenticationRequired(false);
        newA2aServer.setWorkspaceId(workspaceId);

        A2aServer sourceA2aServer = a2aServerService.create(newA2aServer);

        long sourceA2aServerId = Objects.requireNonNull(sourceA2aServer.getId(), "id");

        A2aProject sourceA2aProject = a2aProjectFacade.createA2aProject(
            sourceA2aServerId, projectId, 1, List.of(projectWorkflowId(1)));

        long sourceProjectDeploymentId =
            Objects.requireNonNull(sourceA2aProject.getProjectDeploymentId(), "projectDeploymentId");

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        A2aProjectWorkflow sourceA2aProjectWorkflow = singleA2aProjectWorkflow(sourceA2aProject.getId());

        long sourceA2aProjectWorkflowId = Objects.requireNonNull(sourceA2aProjectWorkflow.getId(), "id");

        a2aProjectWorkflowService.updateParameters(
            sourceA2aProjectWorkflowId,
            Map.of(
                "skillName", "invoice", "skillDescription", "Creates an invoice", "skillTags", List.of("billing")));

        EnvironmentPromotionResult firstResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(firstResult.created()).isTrue();
        assertThat(firstResult.unresolvedConnectionIds()).isEmpty();

        A2aServer targetA2aServer = a2aServerService.getA2aServer(firstResult.targetId());

        assertThat(targetA2aServer)
            .extracting(
                A2aServer::getName, A2aServer::getDescription, A2aServer::isAuthenticationRequired,
                A2aServer::getUuid, A2aServer::getEnvironment, A2aServer::getWorkspaceId, A2aServer::isEnabled)
            .containsExactly(
                "billing-a2a", "Billing agent", false, sourceA2aServer.getUuid(), Environment.STAGING, workspaceId,
                false);
        assertThat(targetA2aServer.getSecretKey()).isNotEqualTo(sourceA2aServer.getSecretKey());
        assertThat(firstResult.targetUrl())
            .isEqualTo(targetUrl(targetA2aServer));

        A2aProjectWorkflow targetA2aProjectWorkflow =
            singleA2aProjectWorkflow(singleA2aProjectId(firstResult.targetId()));

        assertThat(a2aProjectWorkflowParameters(targetA2aProjectWorkflow))
            .containsEntry("skillName", "invoice")
            .containsEntry("skillDescription", "Creates an invoice")
            .containsEntry("skillTags", List.of("billing"));

        long stableProjectDeploymentWorkflowId = Objects.requireNonNull(
            targetA2aProjectWorkflow.getProjectDeploymentWorkflowId(), "projectDeploymentWorkflowId");

        ProjectDeploymentWorkflow targetProjectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(stableProjectDeploymentWorkflowId);
        ProjectDeployment targetProjectDeployment = projectDeploymentOfWorkflow(stableProjectDeploymentWorkflowId);

        assertThat(targetProjectDeployment)
            .extracting(ProjectDeployment::getEnvironment, ProjectDeployment::getProjectId,
                ProjectDeployment::getProjectVersion)
            .containsExactly(Environment.STAGING, projectId, 1);
        assertThat(targetProjectDeploymentWorkflow.getWorkflowId()).isEqualTo(projectWorkflowId(1));
        assertThat(connectionIds(targetProjectDeploymentWorkflow)).containsExactly(stagingConnectionId);

        projectFacade.publishProject(projectId, "v2", false);
        changeProjectVersion(sourceProjectDeploymentId, 2);
        a2aProjectWorkflowService.updateParameters(
            sourceA2aProjectWorkflowId, Map.of("skillName", "invoice", "skillDescription", "Creates a new invoice"));

        A2aServer changedSourceA2aServer = a2aServerService.getA2aServer(sourceA2aServerId);

        changedSourceA2aServer.setDescription("Changed billing agent");
        changedSourceA2aServer.setAuthenticationRequired(true);

        a2aServerService.update(changedSourceA2aServer);

        targetA2aServer.setName("staging-billing-a2a");
        targetA2aServer.setEnabled(true);

        a2aServerService.update(targetA2aServer);

        EnvironmentPromotionResult secondResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(secondResult.created()).isFalse();
        assertThat(secondResult.targetId()).isEqualTo(firstResult.targetId());
        assertThat(secondResult.targetUrl())
            .isEqualTo(targetUrl(targetA2aServer));

        A2aServer rePromotedA2aServer = a2aServerService.getA2aServer(firstResult.targetId());

        assertThat(rePromotedA2aServer)
            .extracting(
                A2aServer::getName, A2aServer::getDescription, A2aServer::isAuthenticationRequired,
                A2aServer::isEnabled, A2aServer::getSecretKey)
            .containsExactly("staging-billing-a2a", "Billing agent", false, true, targetA2aServer.getSecretKey());
        assertThat(a2aServerService.fetchA2aServer(sourceA2aServer.getUuid(), Environment.STAGING))
            .map(A2aServer::getId)
            .contains(firstResult.targetId());

        A2aProjectWorkflow rePromotedA2aProjectWorkflow =
            singleA2aProjectWorkflow(singleA2aProjectId(firstResult.targetId()));

        assertThat(a2aProjectWorkflowParameters(rePromotedA2aProjectWorkflow))
            .containsEntry("skillDescription", "Creates a new invoice");
        assertThat(rePromotedA2aProjectWorkflow.getProjectDeploymentWorkflowId())
            .isEqualTo(stableProjectDeploymentWorkflowId);

        ProjectDeployment stableProjectDeployment = projectDeploymentOfWorkflow(stableProjectDeploymentWorkflowId);

        assertThat(stableProjectDeployment.getProjectVersion()).isEqualTo(2);
    }

    @Test
    void testA2aServerPromotionIsDeniedWithoutWorkspaceA2aCreate() {
        A2aServer sourceA2aServer = createA2aServer("guarded-a2a", null);

        long sourceA2aServerId = Objects.requireNonNull(sourceA2aServer.getId(), "id");

        permissionService.reset();
        permissionService.setGranted(false);

        try {
            assertThatThrownBy(
                () -> a2aServerPromotionContributor.promote(
                    sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null))
                        .isInstanceOf(AccessDeniedException.class);
        } finally {
            permissionService.reset();
        }

        assertThat(a2aServerService.fetchA2aServer(sourceA2aServer.getUuid(), Environment.STAGING)).isEmpty();
    }

    @Test
    @WithMockUser(username = "user@localhost.com", authorities = AuthorityConstants.USER)
    void testA2aServerPromotionReturnsTheTargetUrlToAnA2aEditorWhoIsNotATenantAdmin() {
        A2aServer sourceA2aServer = createA2aServer("creator-a2a", null);

        long sourceA2aServerId = Objects.requireNonNull(sourceA2aServer.getId(), "id");

        permissionService.reset();
        permissionService.setTenantAdmin(false);

        EnvironmentPromotionResult result;

        try {
            result = a2aServerPromotionContributor.promote(
                sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);
        } finally {
            permissionService.setTenantAdmin(true);
        }

        A2aServer targetA2aServer = a2aServerService.getA2aServer(result.targetId());

        assertThat(result.created()).isTrue();
        assertThat(result.targetUrl())
            .isEqualTo(targetUrl(targetA2aServer));
        assertThat(permissionService.getResourceScopeChecks())
            .contains(
                new ResourceScopeCheck(workspaceId, "Workspace", "A2A_CREATE"),
                new ResourceScopeCheck(result.targetId(), "A2aServer", "A2A_EDIT"));
    }

    @Test
    void testPreviewDeletesEqualPromoteDeletes() {
        long twoWorkflowProjectId = createPublishedProject("Two Workflow Project", 2);
        long extraProjectId = createPublishedProject("Extra Project", 1);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(twoWorkflowProjectId, 1);

        ProjectWorkflow keptProjectWorkflow = projectWorkflows.get(0);
        ProjectWorkflow extraProjectWorkflow = projectWorkflows.get(1);

        A2aServer sourceA2aServer = createA2aServer("deletes-a2a", null);

        long sourceA2aServerId = Objects.requireNonNull(sourceA2aServer.getId(), "id");

        a2aProjectFacade.createA2aProject(
            sourceA2aServerId, twoWorkflowProjectId, 1, List.of(keptProjectWorkflow.getWorkflowId()));

        EnvironmentPromotionResult firstResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();
        long keptTargetA2aProjectId = singleA2aProjectId(targetId);

        a2aProjectFacade.updateA2aProject(
            keptTargetA2aProjectId,
            List.of(keptProjectWorkflow.getWorkflowId(), extraProjectWorkflow.getWorkflowId()));

        A2aProject extraTargetA2aProject = a2aProjectFacade.createA2aProject(
            targetId, extraProjectId, 1, List.of(projectWorkflowId(extraProjectId, 1)));

        ProjectDeployment extraTargetProjectDeployment = projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(extraTargetA2aProject.getProjectDeploymentId(), "projectDeploymentId"));

        EnvironmentPromotionPreview preview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        ProjectDeployment keptTargetProjectDeployment = a2aProjectDeployment(keptTargetA2aProjectId);

        String extraWorkflowKey =
            keptTargetProjectDeployment.getUuid() + ":" + extraProjectWorkflow.getUuidAsString();

        assertThat(destructiveChangeLines(preview)).containsExactlyInAnyOrder(
            "A2A_PROJECT||" + extraProjectId + ":" + extraTargetProjectDeployment.getUuid(),
            "DEPLOYMENT_WORKFLOW|Two Workflow Project|" + extraWorkflowKey,
            "EXPOSED_WORKFLOW|Two Workflow Project|" + extraWorkflowKey);

        a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            preview.destructiveChangesHash());

        assertThat(singleA2aProjectId(targetId)).isEqualTo(keptTargetA2aProjectId);

        ProjectDeployment promotedTargetProjectDeployment = a2aProjectDeployment(keptTargetA2aProjectId);

        List<ProjectDeploymentWorkflow> promotedTargetProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(
                Objects.requireNonNull(promotedTargetProjectDeployment.getId(), "id"));

        assertThat(promotedTargetProjectDeploymentWorkflows)
            .extracting(ProjectDeploymentWorkflow::getWorkflowId)
            .containsExactly(keptProjectWorkflow.getWorkflowId());

        ProjectDeploymentWorkflow keptTargetProjectDeploymentWorkflow =
            promotedTargetProjectDeploymentWorkflows.getFirst();

        A2aProjectWorkflow keptTargetA2aProjectWorkflow = singleA2aProjectWorkflow(keptTargetA2aProjectId);

        assertThat(keptTargetA2aProjectWorkflow.getProjectDeploymentWorkflowId())
            .isEqualTo(keptTargetProjectDeploymentWorkflow.getId());
        assertThat(projectDeploymentCount(extraTargetProjectDeployment.getId())).isZero();

        EnvironmentPromotionPreview secondPreview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(destructiveChangeLines(secondPreview)).isEmpty();
        assertThat(secondPreview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testUnchangedServerHasNoChanges() {
        A2aServer sourceA2aServer = createA2aServer("unchanged-a2a", null);

        long sourceA2aServerId = Objects.requireNonNull(sourceA2aServer.getId(), "id");

        a2aProjectFacade.createA2aProject(sourceA2aServerId, projectId, 1, List.of(projectWorkflowId(1)));

        EnvironmentPromotionPreview freshPreview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(freshPreview.changes()).extracting(PromotionChange::kind)
            .containsOnly(Kind.CREATE);
        assertThat(changesOfType(freshPreview, "A2A_PROJECT")).hasSize(1);

        a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        EnvironmentPromotionPreview preview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.changes()).isEmpty();
        assertThat(preview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testPromoteWithStaleHashWritesNothing() {
        long extraProjectId = createPublishedProject("Extra Project", 1);

        A2aServer sourceA2aServer = createA2aServer("stale-a2a", null);

        long sourceA2aServerId = Objects.requireNonNull(sourceA2aServer.getId(), "id");

        A2aProject sourceA2aProject = a2aProjectFacade.createA2aProject(
            sourceA2aServerId, projectId, 1, List.of(projectWorkflowId(1)));

        A2aProjectWorkflow sourceA2aProjectWorkflow = singleA2aProjectWorkflow(sourceA2aProject.getId());

        long sourceA2aProjectWorkflowId = Objects.requireNonNull(sourceA2aProjectWorkflow.getId(), "id");

        a2aProjectWorkflowService.updateParameters(sourceA2aProjectWorkflowId, Map.of("skillName", "invoice"));

        EnvironmentPromotionResult result = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = result.targetId();

        EnvironmentPromotionPreview preview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        a2aProjectFacade.createA2aProject(targetId, extraProjectId, 1, List.of(projectWorkflowId(extraProjectId, 1)));
        a2aProjectWorkflowService.updateParameters(sourceA2aProjectWorkflowId, Map.of("skillName", "renamed"));

        assertThatThrownBy(
            () -> a2aServerPromotionContributor.promote(
                sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
                preview.destructiveChangesHash()))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey());

        assertThat(a2aProjectCount(targetId)).isEqualTo(2);

        A2aProjectWorkflow targetA2aProjectWorkflow = singleA2aProjectWorkflow(
            projectA2aProjectId(targetId, projectId));

        assertThat(a2aProjectWorkflowParameters(targetA2aProjectWorkflow)).containsEntry("skillName", "invoice");
    }

    @Test
    void testUuidEnvironmentUniqueConstraintMigrated() {
        List<String> constraintNames = jdbcTemplate.queryForList(
            "SELECT constraint_name FROM information_schema.table_constraints WHERE constraint_type = 'UNIQUE'",
            String.class);

        assertThat(constraintNames).contains("uk_a2a_server_uuid_environment");
    }

    @Test
    void testGetResourceTypeIsA2aServer() {
        assertThat(a2aServerPromotionContributor.getResourceType()).isEqualTo("A2A_SERVER");
        assertThat(a2aServerPromotionContributor.getPlatformType()).isEqualTo(PlatformType.AUTOMATION);
    }

    @Test
    void testA2aServerPreviewRefusesWrongSourceEnvironment() {
        long sourceA2aServerId = createA2aServerWithProject("wrong-environment-a2a");

        assertThatThrownBy(
            () -> a2aServerPromotionContributor.preview(sourceA2aServerId, Environment.STAGING, Environment.PRODUCTION))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(EnvironmentPromotionErrorType.SOURCE_ENVIRONMENT_MISMATCH.getErrorKey());
    }

    @Test
    void testPreviewOnFreshTargetReportsCreate() {
        long sourceA2aServerId = createA2aServerWithProject("fresh-a2a");

        bindConnection(sourceProjectDeploymentId(sourceA2aServerId), developmentConnectionId);

        EnvironmentPromotionPreview preview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.resourceType()).isEqualTo("A2A_SERVER");
        assertThat(preview.sourceEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(preview.targetEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(preview.existingTargetId()).isNull();
        assertThat(preview.existingTargetName()).isNull();
        assertThat(changesOfType(preview, "A2A_PROJECT"))
            .extracting(PromotionChange::kind, PromotionChange::name, PromotionChange::detail)
            .containsExactly(tuple(Kind.CREATE, "Test Project", "v1"));
        assertThat(preview.warnings())
            .contains(
                "The promoted server is created disabled; enable it after reviewing its connections.",
                "A new server URL and secret key will be generated for the promoted server.");
        assertThat(preview.connections())
            .singleElement()
            .satisfies(connectionMapping -> {
                assertThat(connectionMapping.sourceConnectionId()).isEqualTo(developmentConnectionId);
                assertThat(connectionMapping.sourceConnectionName()).isEqualTo(CONNECTION_NAME);
                assertThat(connectionMapping.componentName()).isEqualTo(COMPONENT_NAME);
                assertThat(connectionMapping.connectionVersion()).isEqualTo(CONNECTION_VERSION);
                assertThat(connectionMapping.suggestedTargetConnectionId()).isEqualTo(stagingConnectionId);
                assertThat(connectionMapping.usedBy()).singleElement()
                    .asString()
                    .contains(WORKFLOW_NODE_NAME);
                assertThat(connectionMapping.targetCandidates())
                    .containsExactly(new PromotionConnectionCandidate(stagingConnectionId, CONNECTION_NAME));
            });
        assertThat(a2aServerCount()).isEqualTo(1);
    }

    @Test
    void testPreviewOnExistingTargetReportsTheTargetProjectVersion() {
        long sourceA2aServerId = createA2aServerWithProject("existing-a2a");
        long sourceProjectDeploymentId = sourceProjectDeploymentId(sourceA2aServerId);

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        EnvironmentPromotionResult result = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        A2aServer targetA2aServer = a2aServerService.getA2aServer(result.targetId());

        targetA2aServer.setName("Target-owned name");

        a2aServerService.update(targetA2aServer);

        long otherStagingConnectionId = createConnection(Environment.STAGING, "other-slack-account");

        ProjectDeployment targetProjectDeployment = a2aProjectDeployment(singleA2aProjectId(result.targetId()));

        bindConnection(Objects.requireNonNull(targetProjectDeployment.getId(), "id"), otherStagingConnectionId);

        projectFacade.publishProject(projectId, "v2", false);
        changeProjectVersion(sourceProjectDeploymentId, 2);

        EnvironmentPromotionPreview preview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.existingTargetId()).isEqualTo(result.targetId());
        assertThat(preview.existingTargetName()).isEqualTo("Target-owned name");
        assertThat(changesOfType(preview, "A2A_PROJECT"))
            .extracting(PromotionChange::kind, PromotionChange::name, PromotionChange::detail)
            .containsExactly(tuple(Kind.UPDATE, "Test Project", "v1 → v2"));
        assertThat(preview.warnings()).isEmpty();
        assertThat(preview.connections())
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .containsExactly(otherStagingConnectionId);
    }

    @Test
    void testA2aServerCannotExposeOneProjectTwice() {
        long a2aServerId = createA2aServerWithProject("duplicate-a2a");
        List<String> workflowIds = List.of(projectWorkflowId(1));

        assertThatThrownBy(() -> a2aProjectFacade.createA2aProject(a2aServerId, projectId, 1, workflowIds))
            .isInstanceOf(IllegalArgumentException.class);

        ProjectDeployment secondProjectDeployment = new ProjectDeployment();

        secondProjectDeployment.setEnvironment(Environment.DEVELOPMENT);
        secondProjectDeployment.setName("duplicate-a2a");
        secondProjectDeployment.setProjectId(projectId);
        secondProjectDeployment.setProjectVersion(1);

        ProjectDeployment createdProjectDeployment = projectDeploymentService.create(secondProjectDeployment);

        long secondProjectDeploymentId = Objects.requireNonNull(createdProjectDeployment.getId(), "id");

        assertThatThrownBy(() -> a2aProjectService.create(secondProjectDeploymentId, a2aServerId, projectId))
            .hasStackTraceContaining("uk_a2a_project_a2a_server_id_project_id");

        assertThat(a2aProjectCount(a2aServerId)).isEqualTo(1);
    }

    @Test
    void testPreviewRejectsPromotionIntoTheSameEnvironment() {
        long sourceA2aServerId = createA2aServerWithProject("same-environment-preview-a2a");

        assertThatThrownBy(
            () -> a2aServerPromotionContributor.preview(
                sourceA2aServerId, Environment.DEVELOPMENT, Environment.DEVELOPMENT))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());
    }

    @Test
    void testPromoteRejectsConnectionMappingForConnectionTheSourceDoesNotUse() {
        long sourceA2aServerId = createA2aServerWithProject("unused-connection-a2a");

        bindConnection(sourceProjectDeploymentId(sourceA2aServerId), developmentConnectionId);

        long unusedDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "unused-slack-account");

        assertThatThrownBy(
            () -> a2aServerPromotionContributor.promote(
                sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING,
                Map.of(unusedDevelopmentConnectionId, stagingConnectionId), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID.getErrorKey());

        assertThat(a2aServerCount()).isEqualTo(1);
        assertThat(projectDeploymentCount(Environment.STAGING)).isZero();
    }

    @Test
    void testPromoteOmitsTheTargetUrlWhenThePromoterMayNotReadTheTargetSecretKey() {
        long sourceA2aServerId = createA2aServerWithProject("secret-key-a2a");

        EnvironmentPromotionResult firstResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        A2aServer targetA2aServer = a2aServerService.getA2aServer(firstResult.targetId());

        permissionService.deny(firstResult.targetId(), "A2aServer", "A2A_EDIT");

        EnvironmentPromotionResult secondResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(firstResult.targetUrl()).isEqualTo(targetUrl(targetA2aServer));
        assertThat(secondResult.created()).isFalse();
        assertThat(secondResult.targetId()).isEqualTo(firstResult.targetId());
        assertThat(secondResult.targetUrl()).isNull();
    }

    @Test
    void testPromoteUpdateCreatesAMappingRowForAWorkflowTheTargetDoesNotExposeYet() {
        long twoWorkflowProjectId = createPublishedProject("Two Workflow Project", 2);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(twoWorkflowProjectId, 1);

        ProjectWorkflow firstProjectWorkflow = projectWorkflows.get(0);
        ProjectWorkflow secondProjectWorkflow = projectWorkflows.get(1);

        String firstWorkflowId = firstProjectWorkflow.getWorkflowId();
        String secondWorkflowId = secondProjectWorkflow.getWorkflowId();

        A2aServer sourceA2aServer = createA2aServer("new-mapping-a2a", null);

        long sourceA2aServerId = Objects.requireNonNull(sourceA2aServer.getId(), "id");

        A2aProject sourceA2aProject = a2aProjectFacade.createA2aProject(
            sourceA2aServerId, twoWorkflowProjectId, 1, List.of(firstWorkflowId));

        long sourceA2aProjectId = Objects.requireNonNull(sourceA2aProject.getId(), "id");

        EnvironmentPromotionResult firstResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetA2aProjectId = singleA2aProjectId(firstResult.targetId());

        assertThat(a2aProjectWorkflowService.getA2aProjectA2aProjectWorkflows(targetA2aProjectId)).hasSize(1);

        a2aProjectFacade.updateA2aProject(sourceA2aProjectId, List.of(firstWorkflowId, secondWorkflowId));

        A2aProjectWorkflow secondSourceA2aProjectWorkflow =
            a2aProjectWorkflowOfWorkflow(sourceA2aProjectId, secondWorkflowId);

        a2aProjectWorkflowService.updateParameters(
            Objects.requireNonNull(secondSourceA2aProjectWorkflow.getId(), "id"),
            Map.of("skillName", "getOrders", "skillDescription", "Fetch orders", "skillTags", List.of("orders")));

        a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(singleA2aProjectId(firstResult.targetId())).isEqualTo(targetA2aProjectId);
        assertThat(a2aProjectWorkflowService.getA2aProjectA2aProjectWorkflows(targetA2aProjectId)).hasSize(2);

        A2aProjectWorkflow secondTargetA2aProjectWorkflow =
            a2aProjectWorkflowOfWorkflow(targetA2aProjectId, secondWorkflowId);

        assertThat(a2aProjectWorkflowParameters(secondTargetA2aProjectWorkflow))
            .containsEntry("skillName", "getOrders")
            .containsEntry("skillDescription", "Fetch orders")
            .containsEntry("skillTags", List.of("orders"));
    }

    @Test
    void testPromoteUpdateDeletesATargetProjectTheSourceNoLongerExposes() {
        A2aServer sourceA2aServer = createA2aServer("removed-project-a2a", null);

        long sourceA2aServerId = Objects.requireNonNull(sourceA2aServer.getId(), "id");

        A2aProject sourceA2aProject = a2aProjectFacade.createA2aProject(
            sourceA2aServerId, projectId, 1, List.of(projectWorkflowId(1)));

        EnvironmentPromotionResult firstResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        ProjectDeployment targetProjectDeployment = a2aProjectDeployment(singleA2aProjectId(firstResult.targetId()));

        long targetProjectDeploymentId = Objects.requireNonNull(targetProjectDeployment.getId(), "id");

        a2aProjectFacade.deleteA2aProject(Objects.requireNonNull(sourceA2aProject.getId(), "id"));

        assertThat(a2aProjectCount(sourceA2aServerId)).isZero();

        EnvironmentPromotionResult secondResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(secondResult.created()).isFalse();
        assertThat(secondResult.targetId()).isEqualTo(firstResult.targetId());
        assertThat(a2aProjectCount(firstResult.targetId())).isZero();
        assertThat(projectDeploymentCount(targetProjectDeploymentId)).isZero();
    }

    @Test
    void testPromoteUpdateCreatesATargetProjectForASourceProjectTheTargetIsMissing() {
        long secondProjectId = createPublishedProject("Second Project", 1);

        long sourceA2aServerId = createA2aServerWithProject("missing-project-a2a");

        EnvironmentPromotionResult firstResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();
        long firstTargetA2aProjectId = singleA2aProjectId(targetId);

        a2aProjectFacade.createA2aProject(
            sourceA2aServerId, secondProjectId, 1, List.of(projectWorkflowId(secondProjectId, 1)));

        EnvironmentPromotionResult secondResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(secondResult.created()).isFalse();
        assertThat(a2aProjectCount(targetId)).isEqualTo(2);
        assertThat(projectA2aProjectId(targetId, projectId)).isEqualTo(firstTargetA2aProjectId);

        long secondTargetA2aProjectId = projectA2aProjectId(targetId, secondProjectId);

        ProjectDeployment secondTargetProjectDeployment = a2aProjectDeployment(secondTargetA2aProjectId);

        assertThat(secondTargetProjectDeployment.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(secondTargetProjectDeployment.getProjectVersion()).isEqualTo(1);

        A2aProjectWorkflow secondTargetA2aProjectWorkflow = singleA2aProjectWorkflow(secondTargetA2aProjectId);

        ProjectDeploymentWorkflow secondTargetProjectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                Objects.requireNonNull(
                    secondTargetA2aProjectWorkflow.getProjectDeploymentWorkflowId(), "projectDeploymentWorkflowId"));

        assertThat(secondTargetProjectDeploymentWorkflow.getWorkflowId())
            .isEqualTo(projectWorkflowId(secondProjectId, 1));
    }

    @Test
    void testPromoteReportsUnresolvedConnectionsWithoutFailingThePromotion() {
        long sourceA2aServerId = createA2aServerWithProject("unresolved-a2a");

        long githubConnectionId = createConnection("github", Environment.DEVELOPMENT, "github-account");

        bindConnection(sourceProjectDeploymentId(sourceA2aServerId), githubConnectionId, "github", "github_1");

        doCallRealMethod().when(componentConnectionFacade)
            .getComponentConnections(any(Workflow.class));
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(), any(WorkflowTrigger.class)))
            .thenReturn(List.of(new ComponentConnection("github", CONNECTION_VERSION, "github_1", "github", true)));

        EnvironmentPromotionPreview preview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.warnings())
            .contains("Workflow Test Workflow will be added disabled unless it gets a connection for github");

        EnvironmentPromotionResult result = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.unresolvedConnectionIds()).containsExactly(githubConnectionId);
        assertThat(result.created()).isTrue();

        A2aProjectWorkflow targetA2aProjectWorkflow = singleA2aProjectWorkflow(singleA2aProjectId(result.targetId()));

        ProjectDeploymentWorkflow targetProjectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                Objects.requireNonNull(
                    targetA2aProjectWorkflow.getProjectDeploymentWorkflowId(), "projectDeploymentWorkflowId"));

        assertThat(targetProjectDeploymentWorkflow.getConnections()).isEmpty();
        assertThat(targetProjectDeploymentWorkflow.isEnabled()).isFalse();
        assertThat(result.warnings())
            .containsExactly(
                "Workflow Test Workflow needs a connection for github in the target and was added disabled");
    }

    @Test
    void testPromoteUpdateGivesANewProjectTheConnectionTheTargetServerAlreadyUses() {
        long targetOwnConnectionId = createConnection(Environment.STAGING, "staging-slack");
        long secondProjectId = createPublishedProject("Second Project", 1);
        long sourceA2aServerId = createA2aServerWithProject("reused-connection-a2a");

        bindConnection(sourceProjectDeploymentId(sourceA2aServerId), developmentConnectionId);

        EnvironmentPromotionResult firstResult = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(developmentConnectionId, targetOwnConnectionId), null);

        A2aProject secondSourceA2aProject = a2aProjectFacade.createA2aProject(
            sourceA2aServerId, secondProjectId, 1, List.of(projectWorkflowId(secondProjectId, 1)));

        ProjectDeployment secondSourceProjectDeployment = a2aProjectDeployment(
            Objects.requireNonNull(secondSourceA2aProject.getId(), "id"));

        bindConnection(
            Objects.requireNonNull(secondSourceProjectDeployment.getId(), "id"), developmentConnectionId);

        EnvironmentPromotionPreview preview = a2aServerPromotionContributor.preview(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.connections())
            .singleElement()
            .satisfies(
                connectionMapping -> assertThat(connectionMapping.suggestedTargetConnectionId())
                    .isEqualTo(targetOwnConnectionId));

        EnvironmentPromotionResult result = a2aServerPromotionContributor.promote(
            sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.targetId()).isEqualTo(firstResult.targetId());
        assertThat(result.unresolvedConnectionIds()).isEmpty();

        ProjectDeployment secondTargetProjectDeployment = a2aProjectDeployment(
            projectA2aProjectId(result.targetId(), secondProjectId));

        assertThat(
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(
                Objects.requireNonNull(secondTargetProjectDeployment.getId(), "id")))
                    .singleElement()
                    .extracting(A2aServerPromotionContributorIntTest::connectionIds)
                    .isEqualTo(List.of(targetOwnConnectionId));
    }

    @Test
    void testPromoteValidatesEveryProjectBeforeWritingAnything() {
        long sourceA2aServerId = createA2aServerWithProject("draft-a2a");

        moveToDraftVersion(sourceProjectDeploymentId(sourceA2aServerId));

        assertThatThrownBy(
            () -> a2aServerPromotionContributor.promote(
                sourceA2aServerId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(ProjectDeploymentErrorType.INVALID_PROJECT_VERSION.getErrorKey());

        assertThat(a2aServerCount()).isEqualTo(1);
        assertThat(projectDeploymentCount(Environment.STAGING)).isZero();
    }

    @Test
    void testPromoteRejectsPromotionIntoTheSameEnvironment() {
        long sourceA2aServerId = createA2aServerWithProject("same-environment-promote-a2a");

        assertThatThrownBy(
            () -> a2aServerPromotionContributor.promote(
                sourceA2aServerId, Environment.DEVELOPMENT, Environment.DEVELOPMENT, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());

        assertThat(a2aServerCount()).isEqualTo(1);
        assertThat(a2aProjectCount(sourceA2aServerId)).isEqualTo(1);
        assertThat(projectDeploymentCount(Environment.DEVELOPMENT)).isEqualTo(1);
    }

    private A2aProjectWorkflow a2aProjectWorkflowOfWorkflow(long a2aProjectId, String workflowId) {
        for (A2aProjectWorkflow a2aProjectWorkflow : a2aProjectWorkflowService
            .getA2aProjectA2aProjectWorkflows(a2aProjectId)) {

            ProjectDeploymentWorkflow projectDeploymentWorkflow =
                projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                    Objects.requireNonNull(
                        a2aProjectWorkflow.getProjectDeploymentWorkflowId(), "projectDeploymentWorkflowId"));

            String deployedWorkflowId = projectDeploymentWorkflow.getWorkflowId();

            if (Objects.equals(workflowUuid(deployedWorkflowId), workflowUuid(workflowId))) {
                return a2aProjectWorkflow;
            }
        }

        throw new IllegalStateException(
            "Workflow id=%s is not exposed by A2A project id=%s".formatted(workflowId, a2aProjectId));
    }

    private static String targetUrl(A2aServer targetA2aServer) {
        return PUBLIC_URL + "/api/automation/a2a/" + targetA2aServer.getSecretKey() + "/.well-known/agent-card.json";
    }

    private int a2aServerCount() {
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM a2a_server", Integer.class);

        return Objects.requireNonNull(count, "count");
    }

    private void bindConnection(
        long projectDeploymentId, long connectionId, String workflowConnectionKey, String workflowNodeName) {

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            projectDeploymentWorkflow.setConnections(
                List.of(
                    new ProjectDeploymentWorkflowConnection(connectionId, workflowConnectionKey, workflowNodeName)));

            projectDeploymentWorkflowService.update(projectDeploymentWorkflow);
        }
    }

    private long createA2aServerWithProject(String name) {
        A2aServer a2aServer = createA2aServer(name, null);

        long a2aServerId = Objects.requireNonNull(a2aServer.getId(), "id");

        a2aProjectFacade.createA2aProject(a2aServerId, projectId, 1, List.of(projectWorkflowId(1)));

        return a2aServerId;
    }

    private long createConnection(Environment environment, String connectionName) {
        return createConnection(COMPONENT_NAME, environment, connectionName);
    }

    private long createConnection(String componentName, Environment environment, String connectionName) {
        Connection connection = connectionService.create(
            AuthorizationType.BASIC_AUTH, componentName, CONNECTION_VERSION, environment.ordinal(), connectionName,
            Map.of("username", "user"), PlatformType.AUTOMATION);

        return Objects.requireNonNull(connection.getId(), "id");
    }

    private void moveToDraftVersion(long projectDeploymentId) {
        Project project = projectService.getProject(projectId);

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?", project.getLastProjectVersion(),
            projectDeploymentId);
    }

    private int projectDeploymentCount(Environment environment) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM project_deployment WHERE environment = ?", Integer.class, environment.ordinal());

        return Objects.requireNonNull(count, "count");
    }

    private int projectDeploymentCount(Long projectDeploymentId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM project_deployment WHERE id = ?", Integer.class, projectDeploymentId);

        return Objects.requireNonNull(count, "count");
    }

    private long sourceProjectDeploymentId(long sourceA2aServerId) {
        ProjectDeployment projectDeployment = a2aProjectDeployment(singleA2aProjectId(sourceA2aServerId));

        return Objects.requireNonNull(projectDeployment.getId(), "id");
    }

    private String workflowUuid(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        return projectWorkflow.getUuidAsString();
    }

    private void bindConnection(long projectDeploymentId, long connectionId) {
        bindConnection(projectDeploymentId, connectionId, WORKFLOW_CONNECTION_KEY, WORKFLOW_NODE_NAME);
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

    private static List<Long> connectionIds(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        List<Long> connectionIds = new ArrayList<>();

        for (ProjectDeploymentWorkflowConnection connection : projectDeploymentWorkflow.getConnections()) {
            connectionIds.add(connection.getConnectionId());
        }

        return connectionIds;
    }

    private long createConnection(Environment environment) {
        return createConnection(environment, CONNECTION_NAME);
    }

    private A2aServer createA2aServer(String name, @Nullable String description) {
        A2aServer a2aServer = new A2aServer(name, description, Environment.DEVELOPMENT);

        a2aServer.setWorkspaceId(workspaceId);

        return a2aServerService.create(a2aServer);
    }

    private long createPublishedProject() {
        Project project = projectService.create(
            Project.builder()
                .description("test project")
                .name("Test Project")
                .workspaceId(workspaceId)
                .build());

        long createdProjectId = Objects.requireNonNull(project.getId(), "id");

        projectWorkflowFacade.addWorkflow(
            createdProjectId,
            "{\"label\": \"Test Workflow\", \"description\": \"Test\", \"triggers\": [{\"name\": " +
                "\"trigger_1\", \"type\": \"workflow/v1/newWorkflowCall\"}], \"tasks\": []}");

        projectFacade.publishProject(createdProjectId, "v1", false);

        return createdProjectId;
    }

    private ProjectDeployment a2aProjectDeployment(long a2aProjectId) {
        Long projectDeploymentId = jdbcTemplate.queryForObject(
            "SELECT project_deployment_id FROM a2a_project WHERE id = ?", Long.class, a2aProjectId);

        return projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(projectDeploymentId, "projectDeploymentId"));
    }

    private int a2aProjectCount(long a2aServerId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM a2a_project WHERE a2a_server_id = ?", Integer.class, a2aServerId);

        return Objects.requireNonNull(count, "count");
    }

    private long projectA2aProjectId(long a2aServerId, long sourceProjectId) {
        Long a2aProjectId = jdbcTemplate.queryForObject(
            "SELECT a.id FROM a2a_project a JOIN project_deployment d ON d.id = a.project_deployment_id " +
                "WHERE a.a2a_server_id = ? AND d.project_id = ?",
            Long.class, a2aServerId, sourceProjectId);

        return Objects.requireNonNull(a2aProjectId, "id");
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

    private String projectWorkflowId(long workflowProjectId, int projectVersion) {
        List<ProjectWorkflow> projectWorkflows =
            projectWorkflowService.getProjectWorkflows(workflowProjectId, projectVersion);

        ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

        return projectWorkflow.getWorkflowId();
    }

    private long createWorkspace() {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(createdWorkspaceId, "id");
    }

    private ProjectDeployment projectDeploymentOfWorkflow(long projectDeploymentWorkflowId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentWorkflowId);

        return projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(projectDeploymentWorkflow.getProjectDeploymentId(), "projectDeploymentId"));
    }

    private String projectWorkflowId(int projectVersion) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(projectId, projectVersion);

        ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

        return projectWorkflow.getWorkflowId();
    }

    private static Map<String, Object> a2aProjectWorkflowParameters(A2aProjectWorkflow a2aProjectWorkflow) {
        return new HashMap<>(a2aProjectWorkflow.getParameters());
    }

    private long singleA2aProjectId(long a2aServerId) {
        Long a2aProjectId = jdbcTemplate.queryForObject(
            "SELECT id FROM a2a_project WHERE a2a_server_id = ?", Long.class, a2aServerId);

        return Objects.requireNonNull(a2aProjectId, "id");
    }

    private A2aProjectWorkflow singleA2aProjectWorkflow(Long a2aProjectId) {
        List<A2aProjectWorkflow> a2aProjectWorkflows =
            a2aProjectWorkflowService.getA2aProjectA2aProjectWorkflows(a2aProjectId);

        assertThat(a2aProjectWorkflows).hasSize(1);

        return a2aProjectWorkflows.getFirst();
    }
}
