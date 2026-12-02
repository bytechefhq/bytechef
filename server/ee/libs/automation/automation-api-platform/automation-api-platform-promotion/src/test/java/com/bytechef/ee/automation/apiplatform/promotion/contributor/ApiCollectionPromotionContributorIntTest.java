/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.promotion.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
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
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint.HttpMethod;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionEndpointDTO;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.apiplatform.promotion.config.ApiCollectionPromotionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.promotion.exception.ProjectDeploymentPromotionErrorType;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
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
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ApiCollectionPromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class ApiCollectionPromotionContributorIntTest {

    private static final String EMPTY_DESTRUCTIVE_CHANGES_HASH =
        "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
    private static final String COMPONENT_NAME = "slack";
    private static final int CONNECTION_VERSION = 1;
    private static final String CONNECTION_NAME = "slack-account";
    private static final String WORKFLOW_CONNECTION_KEY = "slack";
    private static final String WORKFLOW_NODE_NAME = "slack_1";

    @Autowired
    private ApiCollectionEndpointService apiCollectionEndpointService;

    @Autowired
    private ApiCollectionFacade apiCollectionFacade;

    @Autowired
    private EnvironmentPromotionContributor apiCollectionPromotionContributor;

    @Autowired
    private ApiCollectionService apiCollectionService;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ConnectionRepository connectionRepository;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RecordingPermissionService permissionService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private EnvironmentPromotionContributor projectDeploymentPromotionContributor;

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
    private TagService tagService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    private volatile long developmentConnectionId;
    private volatile long projectId;
    private volatile long stagingConnectionId;
    private String workflowUuid;
    private volatile long workspaceId;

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

        workspaceId = createWorkspace();
        projectId = createPublishedProject();
        workflowUuid = projectWorkflowUuid(1);

        developmentConnectionId = createConnection(Environment.DEVELOPMENT);
        stagingConnectionId = createConnection(Environment.STAGING);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute(
            "TRUNCATE TABLE api_collection, category, connection, project, project_deployment, project_workflow, " +
                "tag, workflow, workspace CASCADE");
    }

    @Test
    void testApiCollectionFirstPromotionCreatesCounterpartAndRePromotionSyncsInPlace() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/x");
        bindConnection(sourceApiCollection.projectDeploymentId(), developmentConnectionId);

        EnvironmentPromotionResult firstResult = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(firstResult.created()).isTrue();
        assertThat(firstResult.unresolvedConnectionIds()).isEmpty();

        ApiCollection targetApiCollection = apiCollectionService.getApiCollection(firstResult.targetId());

        assertThat(targetApiCollection.getUuidAsString()).isEqualTo(sourceApiCollection.uuid());

        ProjectDeployment targetProjectDeployment = projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(targetApiCollection.getProjectDeploymentId(), "projectDeploymentId"));

        assertThat(targetProjectDeployment.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(targetProjectDeployment.isEnabled()).isFalse();
        assertThat(targetProjectDeployment.getProjectVersion()).isEqualTo(1);

        List<ApiCollectionEndpoint> targetEndpoints = apiCollectionEndpointService.getApiEndpoints(
            firstResult.targetId());

        assertThat(targetEndpoints).hasSize(1);

        ApiCollectionEndpoint targetGetEndpoint = targetEndpoints.getFirst();

        assertThat(targetGetEndpoint.getPath()).isEqualTo("/x");

        List<ProjectDeploymentWorkflow> targetProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(targetProjectDeployment.getId());

        assertThat(targetProjectDeploymentWorkflows).hasSize(1);

        ProjectDeploymentWorkflow targetProjectDeploymentWorkflow = targetProjectDeploymentWorkflows.getFirst();
        Long stableProjectDeploymentWorkflowId = targetProjectDeploymentWorkflow.getId();

        assertThat(targetGetEndpoint.getProjectDeploymentWorkflowId()).isEqualTo(stableProjectDeploymentWorkflowId);
        assertThat(connectionIds(targetProjectDeploymentWorkflow)).containsExactly(stagingConnectionId);

        projectFacade.publishProject(projectId, "v2", false);
        changeProjectVersion(sourceApiCollection.projectDeploymentId(), 2);
        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.POST, "/y");

        EnvironmentPromotionResult secondResult = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(secondResult.created()).isFalse();
        assertThat(secondResult.targetId()).isEqualTo(firstResult.targetId());

        ProjectDeployment rePromotedProjectDeployment = projectDeploymentService.getProjectDeployment(
            Objects.requireNonNull(targetApiCollection.getProjectDeploymentId(), "projectDeploymentId"));

        assertThat(rePromotedProjectDeployment.getProjectVersion()).isEqualTo(2);

        List<ProjectDeploymentWorkflow> rePromotedProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(rePromotedProjectDeployment.getId());

        assertThat(rePromotedProjectDeploymentWorkflows).hasSize(1);

        ProjectDeploymentWorkflow rePromotedProjectDeploymentWorkflow =
            rePromotedProjectDeploymentWorkflows.getFirst();

        assertThat(rePromotedProjectDeploymentWorkflow.getId()).isEqualTo(stableProjectDeploymentWorkflowId);
        assertThat(rePromotedProjectDeploymentWorkflow.getWorkflowId())
            .isNotEqualTo(targetProjectDeploymentWorkflow.getWorkflowId());
        assertThat(connectionIds(rePromotedProjectDeploymentWorkflow)).containsExactly(stagingConnectionId);

        List<ApiCollectionEndpoint> rePromotedEndpoints = apiCollectionEndpointService.getApiEndpoints(
            firstResult.targetId());

        assertThat(rePromotedEndpoints).hasSize(2);

        for (ApiCollectionEndpoint rePromotedEndpoint : rePromotedEndpoints) {
            assertThat(rePromotedEndpoint.getProjectDeploymentWorkflowId())
                .isEqualTo(stableProjectDeploymentWorkflowId);
        }

        assertThat(rePromotedEndpoints.stream()
            .map(ApiCollectionEndpoint::getPath)
            .toList()).containsExactlyInAnyOrder("/x", "/y");
        assertThat(rePromotedEndpoints)
            .extracting(ApiCollectionEndpoint::getId)
            .contains(targetGetEndpoint.getId());

        ApiCollectionDTO rePromotedApiCollection = apiCollectionFacade.getApiCollection(firstResult.targetId());

        assertThat(rePromotedApiCollection.endpoints())
            .extracting(ApiCollectionEndpointDTO::workflowUuid)
            .containsOnly(workflowUuid);
    }

    @Test
    void testGetResourceTypeIsApiCollection() {
        assertThat(apiCollectionPromotionContributor.getResourceType()).isEqualTo("API_COLLECTION");
        assertThat(apiCollectionPromotionContributor.getPlatformType()).isEqualTo(PlatformType.AUTOMATION);
    }

    @Test
    void testApiCollectionPreviewRefusesWrongSourceEnvironment() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        assertThatThrownBy(
            () -> apiCollectionPromotionContributor.preview(
                sourceApiCollectionId, Environment.STAGING, Environment.PRODUCTION))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SOURCE_ENVIRONMENT_MISMATCH.getErrorKey());
    }

    @Test
    void testPreviewOnFreshTargetReportsCreate() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");
        bindConnection(sourceApiCollection.projectDeploymentId(), developmentConnectionId);

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.resourceType()).isEqualTo("API_COLLECTION");
        assertThat(preview.sourceId()).isEqualTo(sourceApiCollectionId);
        assertThat(preview.sourceEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(preview.targetEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(preview.existingTargetId()).isNull();
        assertThat(preview.existingTargetName()).isNull();
        assertThat(preview.connections())
            .containsExactly(
                new PromotionConnectionMapping(
                    developmentConnectionId, CONNECTION_NAME, COMPONENT_NAME, CONNECTION_VERSION, stagingConnectionId,
                    List.of(), List.of("Test Workflow › " + WORKFLOW_NODE_NAME),
                    List.of(new PromotionConnectionCandidate(stagingConnectionId, CONNECTION_NAME))));
        assertThat(preview.warnings())
            .containsExactly("The promoted collection is created disabled; enable it after reviewing its connections.");
    }

    @Test
    void testPreviewOnExistingTargetWarnsAboutContextPathAndCollectionVersionChanges() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing-v1", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");
        bindConnection(sourceApiCollection.projectDeploymentId(), developmentConnectionId);

        EnvironmentPromotionResult result = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        ApiCollection targetApiCollection = apiCollectionService.getApiCollection(result.targetId());
        long otherStagingConnectionId = createConnection(Environment.STAGING, "slack-other-account");

        bindConnection(
            Objects.requireNonNull(targetApiCollection.getProjectDeploymentId(), "projectDeploymentId"),
            otherStagingConnectionId);

        changeContextPathAndCollectionVersion(sourceApiCollectionId, "billing-v2", 2);
        projectFacade.publishProject(projectId, "v2", false);
        changeProjectVersion(sourceApiCollection.projectDeploymentId(), 2);

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.existingTargetId()).isEqualTo(result.targetId());
        assertThat(preview.existingTargetName()).isEqualTo("billing");
        assertThat(preview.changes())
            .filteredOn(change -> Objects.equals(change.assetType(), "API_COLLECTION"))
            .extracting(PromotionChange::kind, PromotionChange::detail)
            .containsExactly(tuple(PromotionChange.Kind.UPDATE, "v1 → v2"));
        assertThat(preview.warnings())
            .containsExactly(
                "Context path will change from 'billing-v1' to 'billing-v2'",
                "Collection version will change from v1 to v2");
        assertThat(preview.connections())
            .singleElement()
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .isEqualTo(otherStagingConnectionId);
    }

    @Test
    void testPreviewToTheSourceEnvironmentIsRejected() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        assertThatThrownBy(
            () -> apiCollectionPromotionContributor.preview(
                sourceApiCollectionId, Environment.DEVELOPMENT, Environment.DEVELOPMENT))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());
    }

    @Test
    void testPromoteToTheSourceEnvironmentIsRejected() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");

        assertThatThrownBy(
            () -> apiCollectionPromotionContributor.promote(
                sourceApiCollectionId, Environment.DEVELOPMENT, Environment.DEVELOPMENT, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());

        assertThat(apiCollectionCount()).isEqualTo(1);
        assertThat(endpointKeys(sourceApiCollectionId)).containsExactly("GET /orders");
    }

    @Test
    void testPromoteCreatesTargetApiCollectionAndItsEndpoints() {
        long unmatchedDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "unmatched-account");

        ApiCollectionDTO sourceApiCollection = createApiCollection(
            "billing", "billing-v2", 2, Environment.DEVELOPMENT, List.of(new Tag("source-tag")));

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders", "getOrders");
        bindConnection(sourceApiCollection.projectDeploymentId(), unmatchedDevelopmentConnectionId);

        EnvironmentPromotionResult result = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.created()).isTrue();
        assertThat(result.targetId()).isNotEqualTo(sourceApiCollectionId);
        assertThat(result.unresolvedConnectionIds()).containsExactly(unmatchedDevelopmentConnectionId);

        ApiCollectionDTO targetApiCollection = apiCollectionFacade.getApiCollection(result.targetId());

        assertThat(targetApiCollection.uuid()).isEqualTo(sourceApiCollection.uuid());
        assertThat(targetApiCollection.environment()).isEqualTo(Environment.STAGING);
        assertThat(targetApiCollection.name()).isEqualTo("billing");
        assertThat(targetApiCollection.description()).isEqualTo(sourceApiCollection.description());
        assertThat(targetApiCollection.contextPath()).isEqualTo("billing-v2");
        assertThat(targetApiCollection.collectionVersion()).isEqualTo(2);
        assertThat(targetApiCollection.projectId()).isEqualTo(projectId);
        assertThat(targetApiCollection.projectVersion()).isEqualTo(1);
        assertThat(targetApiCollection.enabled()).isFalse();
        assertThat(targetApiCollection.tags())
            .extracting(Tag::getId)
            .containsExactlyElementsOf(
                sourceApiCollection.tags()
                    .stream()
                    .map(Tag::getId)
                    .toList());
        assertThat(targetApiCollection.endpoints())
            .singleElement()
            .satisfies(targetEndpoint -> {
                assertThat(targetEndpoint.apiCollectionId()).isEqualTo(result.targetId());
                assertThat(targetEndpoint.httpMethod()).isEqualTo(HttpMethod.GET);
                assertThat(targetEndpoint.path()).isEqualTo("/orders");
                assertThat(targetEndpoint.name()).isEqualTo("getOrders");
                assertThat(targetEndpoint.workflowUuid()).isEqualTo(workflowUuid);
            });
        assertThat(endpointKeys(sourceApiCollectionId)).containsExactly("GET /orders");
    }

    @Test
    void testPromoteUpdatesExistingTargetAndReconcilesEndpointsByHttpMethodAndPath() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing-v1", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders", "getOrders");
        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.DELETE, "/orders", "deleteOrder");

        EnvironmentPromotionResult firstResult = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();
        ApiCollectionEndpoint targetGetEndpoint = findEndpoint(targetId, HttpMethod.GET, "/orders");

        Tag targetTag = tagService.create(new Tag("target-tag"));

        long targetTagId = Objects.requireNonNull(targetTag.getId(), "id");

        ApiCollection targetApiCollection = apiCollectionService.getApiCollection(targetId);

        targetApiCollection.setName("target billing");
        targetApiCollection.setDescription("Target-owned description");
        targetApiCollection.setTagIds(List.of(targetTagId));

        apiCollectionService.update(targetApiCollection);

        changeContextPathAndCollectionVersion(sourceApiCollectionId, "billing-v2", 2);

        ApiCollectionEndpoint sourceGetEndpoint = findEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");

        apiCollectionFacade.updateApiCollectionEndpoint(
            new ApiCollectionEndpointDTO(
                sourceApiCollectionId, null, null, false, HttpMethod.GET, sourceGetEndpoint.getId(), null, null,
                "listOrders", "/orders",
                Objects.requireNonNull(sourceGetEndpoint.getProjectDeploymentWorkflowId(), "id"),
                sourceGetEndpoint.getVersion(), workflowUuid));

        ApiCollectionEndpoint sourceDeleteEndpoint = findEndpoint(
            sourceApiCollectionId, HttpMethod.DELETE, "/orders");

        apiCollectionEndpointService.delete(Objects.requireNonNull(sourceDeleteEndpoint.getId(), "id"));

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.POST, "/invoices", "createInvoice");

        EnvironmentPromotionResult result = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result).isEqualTo(new EnvironmentPromotionResult(targetId, false, null, List.of(), List.of()));

        ApiCollection updatedApiCollection = apiCollectionService.getApiCollection(targetId);

        assertThat(updatedApiCollection.getContextPath()).isEqualTo("billing-v2");
        assertThat(updatedApiCollection.getCollectionVersion()).isEqualTo(2);
        assertThat(updatedApiCollection.getName()).isEqualTo("target billing");
        assertThat(updatedApiCollection.getDescription()).isEqualTo("Target-owned description");
        assertThat(updatedApiCollection.getTagIds()).containsExactly(targetTagId);

        assertThat(endpointKeys(targetId)).containsExactlyInAnyOrder("GET /orders", "POST /invoices");

        ApiCollectionEndpoint updatedGetEndpoint = findEndpoint(targetId, HttpMethod.GET, "/orders");

        assertThat(updatedGetEndpoint.getId()).isEqualTo(targetGetEndpoint.getId());
        assertThat(updatedGetEndpoint.getName()).isEqualTo("listOrders");
        assertThat(updatedGetEndpoint.getProjectDeploymentWorkflowId())
            .isEqualTo(targetGetEndpoint.getProjectDeploymentWorkflowId());

        ApiCollectionEndpoint createdPostEndpoint = findEndpoint(targetId, HttpMethod.POST, "/invoices");

        assertThat(createdPostEndpoint.getName()).isEqualTo("createInvoice");

        ApiCollectionDTO updatedApiCollectionDTO = apiCollectionFacade.getApiCollection(targetId);

        assertThat(updatedApiCollectionDTO.endpoints())
            .extracting(ApiCollectionEndpointDTO::workflowUuid)
            .containsOnly(workflowUuid);
    }

    @Test
    void testPromoteValidatesPromotableBeforeAnyWrite() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        changeProjectVersion(sourceApiCollection.projectDeploymentId(), 2);

        assertThatThrownBy(
            () -> apiCollectionPromotionContributor.promote(
                sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(ProjectDeploymentErrorType.INVALID_PROJECT_VERSION.getErrorKey());

        assertThat(fetchTarget(sourceApiCollection, Environment.STAGING)).isEmpty();
        assertThat(apiCollectionCount()).isEqualTo(1);
        assertThat(projectDeploymentCount(Environment.STAGING)).isZero();
    }

    @Test
    void testPromoteLocksTheLineageBeforeLookingUpTheTarget() throws Exception {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");

        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        ExecutorService executorService = Executors.newSingleThreadExecutor();
        AtomicReference<Future<EnvironmentPromotionResult>> concurrentPromotion = new AtomicReference<>();

        try {
            EnvironmentPromotionResult lockingResult = transactionTemplate.execute(status -> {
                EnvironmentPromotionResult lockHolderResult = apiCollectionPromotionContributor.promote(
                    sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

                concurrentPromotion.set(
                    executorService.submit(() -> promoteAs(authentication, sourceApiCollectionId)));

                awaitBlockedOnLock(concurrentPromotion.get());

                return lockHolderResult;
            });

            Future<EnvironmentPromotionResult> concurrentPromotionFuture = concurrentPromotion.get();

            EnvironmentPromotionResult concurrentResult = concurrentPromotionFuture.get(60, TimeUnit.SECONDS);

            EnvironmentPromotionResult lockHolderResult = Objects.requireNonNull(lockingResult, "lockingResult");

            assertThat(lockHolderResult.created()).isTrue();
            assertThat(concurrentResult.created()).isFalse();
            assertThat(concurrentResult.targetId()).isEqualTo(lockHolderResult.targetId());
            assertThat(apiCollectionCount()).isEqualTo(2);
        } finally {
            executorService.shutdownNow();
        }
    }

    @Test
    void testPreviewWarnsWhenTargetNameIsTaken() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        createApiCollection("billing", "billing-staging", 1, Environment.STAGING, List.of());

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            Objects.requireNonNull(sourceApiCollection.id(), "id"), Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.warnings())
            .contains(
                "An API collection named \"billing\" already exists in Staging; rename one of them before promoting.");
    }

    @Test
    void testPromoteRejectsTargetNameConflictBeforeCreating() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");

        ApiCollectionDTO conflictingApiCollection = createApiCollection(
            "billing", "billing-staging", 1, Environment.STAGING, List.of());

        assertThatThrownBy(
            () -> apiCollectionPromotionContributor.promote(
                sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT.getErrorKey());

        assertThat(fetchTarget(sourceApiCollection, Environment.STAGING)).isEmpty();
        assertThat(apiCollectionCount()).isEqualTo(2);
        assertThat(endpointKeys(Objects.requireNonNull(conflictingApiCollection.id(), "id"))).isEmpty();
    }

    @Test
    void testPromoteRejectsConnectionMappingForConnectionTheSourceDoesNotUse() {
        long unusedDevelopmentConnectionId = createConnection(Environment.DEVELOPMENT, "unused-account");

        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");
        bindConnection(sourceApiCollection.projectDeploymentId(), developmentConnectionId);

        assertThatThrownBy(
            () -> apiCollectionPromotionContributor.promote(
                sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING,
                Map.of(unusedDevelopmentConnectionId, stagingConnectionId), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID.getErrorKey());

        assertThat(fetchTarget(sourceApiCollection, Environment.STAGING)).isEmpty();
        assertThat(apiCollectionCount()).isEqualTo(1);
    }

    @Test
    void testPromotePassesRequestedMappingsForSourceConnectionsThrough() {
        long requestedStagingConnectionId = createConnection(Environment.STAGING, "slack-requested-account");

        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");
        bindConnection(sourceApiCollection.projectDeploymentId(), developmentConnectionId);

        EnvironmentPromotionResult result = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING,
            Map.of(developmentConnectionId, requestedStagingConnectionId), null);

        assertThat(result.created()).isTrue();
        assertThat(result.unresolvedConnectionIds()).isEmpty();

        ApiCollection targetApiCollection = apiCollectionService.getApiCollection(result.targetId());

        List<ProjectDeploymentWorkflow> targetProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(
                Objects.requireNonNull(targetApiCollection.getProjectDeploymentId(), "projectDeploymentId"));

        assertThat(targetProjectDeploymentWorkflows)
            .singleElement()
            .extracting(ApiCollectionPromotionContributorIntTest::connectionIds)
            .isEqualTo(List.of(requestedStagingConnectionId));
    }

    @Test
    void testPromoteReportsAWorkflowLeftWithoutItsRequiredConnection() {
        long unmatchedConnectionId = createConnection(Environment.DEVELOPMENT, "unmatched-account");

        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/orders");
        bindConnection(sourceApiCollection.projectDeploymentId(), unmatchedConnectionId);

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(sourceApiCollection.projectDeploymentId())) {

            projectDeploymentWorkflowService.updateEnabled(projectDeploymentWorkflow.getId(), true);
        }

        doCallRealMethod().when(componentConnectionFacade)
            .getComponentConnections(any(Workflow.class));
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenReturn(
                List.of(
                    new ComponentConnection(
                        COMPONENT_NAME, CONNECTION_VERSION, WORKFLOW_NODE_NAME, WORKFLOW_CONNECTION_KEY, true)));

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.warnings())
            .anySatisfy(
                warning -> assertThat(warning).endsWith(
                    "will be added disabled unless it gets a connection for " + COMPONENT_NAME));

        EnvironmentPromotionResult result = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        assertThat(result.unresolvedConnectionIds()).containsExactly(unmatchedConnectionId);
        assertThat(result.warnings())
            .singleElement()
            .satisfies(
                warning -> assertThat(warning).endsWith(
                    "needs a connection for " + COMPONENT_NAME + " in the target and was added disabled"));
    }

    private int apiCollectionCount() {
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM api_collection", Integer.class);

        return Objects.requireNonNull(count, "count");
    }

    private void awaitBlockedOnLock(Future<EnvironmentPromotionResult> concurrentPromotionFuture) {
        await()
            .atMost(Duration.ofSeconds(30))
            .pollInterval(Duration.ofMillis(20))
            .until(() -> isWaitingOnLock(concurrentPromotionFuture));
    }

    private boolean isWaitingOnLock(Future<EnvironmentPromotionResult> concurrentPromotionFuture) {
        Integer waitingLockCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class);

        if (waitingLockCount != null && waitingLockCount > 0) {
            return true;
        }

        if (concurrentPromotionFuture.isDone()) {
            throw new IllegalStateException("The concurrent promotion finished without waiting on the lineage lock");
        }

        return false;
    }

    private void changeContextPathAndCollectionVersion(
        long apiCollectionId, String contextPath, int collectionVersion) {

        ApiCollection apiCollection = apiCollectionService.getApiCollection(apiCollectionId);

        apiCollection.setContextPath(contextPath);
        apiCollection.setCollectionVersion(collectionVersion);

        apiCollectionService.update(apiCollection);
    }

    private Optional<ApiCollection> fetchTarget(ApiCollectionDTO sourceApiCollection, Environment environment) {
        return apiCollectionService.fetchApiCollection(
            UUID.fromString(Objects.requireNonNull(sourceApiCollection.uuid(), "uuid")), environment);
    }

    private ApiCollectionEndpoint findEndpoint(long apiCollectionId, HttpMethod httpMethod, String path) {
        List<ApiCollectionEndpoint> apiCollectionEndpoints = apiCollectionEndpointService.getApiEndpoints(
            apiCollectionId);

        return apiCollectionEndpoints.stream()
            .filter(endpoint -> endpoint.getHttpMethod() == httpMethod && Objects.equals(endpoint.getPath(), path))
            .findFirst()
            .orElseThrow();
    }

    private EnvironmentPromotionResult promoteAs(Authentication authentication, long sourceApiCollectionId) {
        SecurityContext concurrentSecurityContext = SecurityContextHolder.createEmptyContext();

        concurrentSecurityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(concurrentSecurityContext);

        try {
            return apiCollectionPromotionContributor.promote(
                sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private int projectDeploymentCount(Environment environment) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM project_deployment WHERE environment = ?", Integer.class, environment.ordinal());

        return Objects.requireNonNull(count, "count");
    }

    @Test
    void testPromotionAuthorizerBeanReferenceResolvesAndGates() {
        separateApiCollectionIdsFromProjectIds();

        ApiCollectionDTO apiCollection = createApiCollection("guarded", "guarded", 1);

        long apiCollectionId = Objects.requireNonNull(apiCollection.id(), "id");

        assertThat(apiCollectionId).isNotEqualTo(projectId);

        permissionService.reset();

        apiCollectionPromotionContributor.preview(apiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(permissionService.getResourceScopeChecks())
            .contains(new ResourceScopeCheck(projectId, "Project", "API_PLATFORM_CREATE"));

        permissionService.setGranted(false);

        assertThatThrownBy(
            () -> apiCollectionPromotionContributor.preview(
                apiCollectionId, Environment.DEVELOPMENT, Environment.STAGING))
                    .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testApiCollectionBackingProjectDeploymentIsNotPromotableAsAProjectDeployment() {
        ApiCollectionDTO apiCollection = createApiCollection("synthetic", "synthetic", 1);

        long backingProjectDeploymentId = apiCollection.projectDeploymentId();

        assertThatThrownBy(
            () -> projectDeploymentPromotionContributor.promote(
                backingProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(ProjectDeploymentPromotionErrorType.SYNTHETIC_DEPLOYMENT_NOT_PROMOTABLE.getErrorKey());
    }

    @Test
    void testPreviewDeletesEqualPromoteDeletes() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/x");

        EnvironmentPromotionResult firstResult = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();

        createApiCollectionEndpoint(targetId, HttpMethod.DELETE, "/extra");

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.changes()).containsExactly(
            new PromotionChange(
                PromotionChange.Kind.DELETE, "ENDPOINT", "DELETE /extra", "billing", "endpoint/extra",
                "DELETE /extra", true));
        assertThat(preview.destructiveChangesHash()).isNotEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);

        apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            preview.destructiveChangesHash());

        assertThat(endpointKeys(targetId)).containsExactly("GET /x");
    }

    @Test
    void testRenamedEndpointIsUpdate() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/x");

        apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        List<ApiCollectionEndpoint> sourceEndpoints = apiCollectionEndpointService.getApiEndpoints(
            sourceApiCollectionId);

        ApiCollectionEndpoint sourceEndpoint = sourceEndpoints.getFirst();

        apiCollectionFacade.updateApiCollectionEndpoint(
            new ApiCollectionEndpointDTO(
                sourceApiCollectionId, null, null, false, HttpMethod.GET, sourceEndpoint.getId(), null, null,
                "renamed", "/x", Objects.requireNonNull(sourceEndpoint.getProjectDeploymentWorkflowId(), "id"),
                sourceEndpoint.getVersion(), workflowUuid));

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.changes()).containsExactly(
            new PromotionChange(
                PromotionChange.Kind.UPDATE, "ENDPOINT", "GET /x", "billing", "renamed", "GET /x", false));
        assertThat(preview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testNewTargetYieldsOnlyCreates() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/x");

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.changes()).isNotEmpty();
        assertThat(preview.changes()).allMatch(change -> change.kind() == PromotionChange.Kind.CREATE);
        assertThat(preview.changes()).contains(
            new PromotionChange(
                PromotionChange.Kind.CREATE, "API_COLLECTION", sourceApiCollection.uuid(), null, "billing", null,
                false));
        assertThat(preview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testUnchangedCollectionHasNoChanges() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/x");

        apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.changes()).isEmpty();
        assertThat(preview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testRePromotionKeepsTheTargetCollectionTags() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("invoices", "invoices", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/x");

        EnvironmentPromotionResult result = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        Tag tag = tagService.create(new Tag("staging-only"));

        long tagId = Objects.requireNonNull(tag.getId(), "id");

        apiCollectionService.update(result.targetId(), List.of(tagId));

        apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        ApiCollection targetApiCollection = apiCollectionService.getApiCollection(result.targetId());

        assertThat(targetApiCollection.getTagIds()).containsExactly(tagId);
    }

    @Test
    void testCollectionOnOtherProjectVersionIsUpdate() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/x");

        apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        projectFacade.publishProject(projectId, "v2", false);
        changeProjectVersion(sourceApiCollection.projectDeploymentId(), 2);

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(preview.changes())
            .filteredOn(change -> Objects.equals(change.assetType(), "API_COLLECTION"))
            .containsExactly(
                new PromotionChange(
                    PromotionChange.Kind.UPDATE, "API_COLLECTION", sourceApiCollection.uuid(), null, "billing",
                    "v1 → v2", false));
        assertThat(preview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testPromoteWithStaleHashWritesNothing() {
        ApiCollectionDTO sourceApiCollection = createApiCollection("billing", "billing", 1);

        long sourceApiCollectionId = Objects.requireNonNull(sourceApiCollection.id(), "id");

        createApiCollectionEndpoint(sourceApiCollectionId, HttpMethod.GET, "/x");

        EnvironmentPromotionResult firstResult = apiCollectionPromotionContributor.promote(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);

        long targetId = firstResult.targetId();

        EnvironmentPromotionPreview preview = apiCollectionPromotionContributor.preview(
            sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING);

        createApiCollectionEndpoint(targetId, HttpMethod.DELETE, "/extra");

        assertThatThrownBy(
            () -> apiCollectionPromotionContributor.promote(
                sourceApiCollectionId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
                preview.destructiveChangesHash()))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey());

        assertThat(endpointKeys(targetId)).containsExactlyInAnyOrder("GET /x", "DELETE /extra");
    }

    private List<String> endpointKeys(long apiCollectionId) {
        List<String> keys = new ArrayList<>();

        for (ApiCollectionEndpoint endpoint : apiCollectionEndpointService.getApiEndpoints(apiCollectionId)) {
            keys.add(endpoint.getHttpMethod() + " " + endpoint.getPath());
        }

        return keys;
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

    private static List<Long> connectionIds(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        List<Long> connectionIds = new ArrayList<>();

        for (ProjectDeploymentWorkflowConnection connection : projectDeploymentWorkflow.getConnections()) {
            connectionIds.add(connection.getConnectionId());
        }

        return connectionIds;
    }

    private ApiCollectionDTO createApiCollection(String name, String contextPath, int projectVersion) {
        return createApiCollection(name, contextPath, 1, Environment.DEVELOPMENT, projectVersion, List.of());
    }

    private ApiCollectionDTO createApiCollection(
        String name, String contextPath, int collectionVersion, Environment environment, List<Tag> tags) {

        return createApiCollection(name, contextPath, collectionVersion, environment, 1, tags);
    }

    private ApiCollectionDTO createApiCollection(
        String name, String contextPath, int collectionVersion, Environment environment, int projectVersion,
        List<Tag> tags) {

        return apiCollectionFacade.createApiCollection(
            new ApiCollectionDTO(
                collectionVersion, contextPath, null, null, "description", false, List.of(), environment, null, null,
                null, name, null, projectId, null, 0, projectVersion, tags, 0, null));
    }

    private void createApiCollectionEndpoint(long apiCollectionId, HttpMethod httpMethod, String path) {
        createApiCollectionEndpoint(apiCollectionId, httpMethod, path, "endpoint" + path);
    }

    private void createApiCollectionEndpoint(long apiCollectionId, HttpMethod httpMethod, String path, String name) {
        apiCollectionFacade.createApiCollectionEndpoint(
            new ApiCollectionEndpointDTO(
                apiCollectionId, null, null, false, httpMethod, null, null, null, name, path, 0, 0, workflowUuid));
    }

    private long createConnection(Environment environment) {
        return createConnection(environment, CONNECTION_NAME);
    }

    private long createConnection(Environment environment, String connectionName) {
        Connection connection = connectionService.create(
            AuthorizationType.BASIC_AUTH, COMPONENT_NAME, CONNECTION_VERSION, environment.ordinal(), connectionName,
            Map.of("username", "user"), PlatformType.AUTOMATION);

        return Objects.requireNonNull(connection.getId(), "id");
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
                "\"trigger_1\", \"type\": \"apiPlatform/v1/newApiRequest\", \"parameters\": " +
                "{\"request\": {}}}], \"tasks\": [{\"name\": \"responseToAPIRequest_1\", \"type\": " +
                "\"apiPlatform/v1/responseToAPIRequest\", \"parameters\": {\"response\": {}}}]}");

        projectFacade.publishProject(createdProjectId, "v1", false);

        return createdProjectId;
    }

    private void separateApiCollectionIdsFromProjectIds() {
        jdbcTemplate.queryForObject(
            "SELECT setval(pg_get_serial_sequence('api_collection', 'id'), ?)", Long.class, projectId + 1000);
    }

    private long createWorkspace() {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(createdWorkspaceId, "id");
    }

    private String projectWorkflowUuid(int projectVersion) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(projectId, projectVersion);

        ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

        return projectWorkflow.getUuidAsString();
    }
}
