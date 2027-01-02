/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.contributor;

import static com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture.projectDeploymentWorkflow;
import static com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture.workflowDefinition;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture;
import com.bytechef.ee.automation.configuration.promotion.config.TestProjectDeploymentPromotionExtension;
import com.bytechef.ee.automation.configuration.promotion.config.TestProjectDeploymentPromotionExtension.Call;
import com.bytechef.ee.automation.configuration.promotion.exception.ProjectDeploymentPromotionErrorType;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.contributor.ProjectDeploymentPromotionExtension.Preview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionCandidate;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.dto.PromotionLinkCandidate;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectDeploymentPromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class ProjectDeploymentPromotionContributorIntTest {

    private static final String AGENT_LABEL = "Support Agent";
    private static final String CREATED_DISABLED_WARNING =
        "The promoted deployment is created disabled; enable it after reviewing its connections.";
    private static final String DEPLOYMENT_DESCRIPTION = "Billing deployment";
    private static final String DEPLOYMENT_NAME = "billing-deployment";
    private static final String EMPTY_DESTRUCTIVE_CHANGES_HASH =
        "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
    private static final String EXTRA_WORKFLOW_LABEL = "Extra Workflow";
    private static final String PROJECT_NAME = "Test Project";
    private static final String WORKFLOW_LABEL = "Test Workflow";

    @Autowired
    private ProjectDeploymentPromotionIntTestFixture fixture;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private KnowledgeBaseService knowledgeBaseService;

    @Autowired
    private EnvironmentPromotionContributor projectDeploymentPromotionContributor;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private TestProjectDeploymentPromotionExtension testProjectDeploymentPromotionExtension;

    @Autowired
    private WorkspaceDataTableFacade workspaceDataTableFacade;

    private long developmentConnectionId;
    private long projectId;
    private long stagingConnectionId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        workspaceId = fixture.setUp();

        reset(knowledgeBaseService, workspaceDataTableFacade);

        testProjectDeploymentPromotionExtension.reset();

        projectId = fixture.createProject(workspaceId, PROJECT_NAME);

        fixture.addWorkflow(projectId, WORKFLOW_LABEL);
        fixture.publish(projectId, "v1");

        developmentConnectionId = fixture.createConnection(Environment.DEVELOPMENT);
        stagingConnectionId = fixture.createConnection(Environment.STAGING);
    }

    @AfterEach
    void afterEach() {
        fixture.tearDown();
    }

    @Test
    void testGetResourceTypeIsProjectDeployment() {
        assertThat(projectDeploymentPromotionContributor.getResourceType()).isEqualTo("PROJECT_DEPLOYMENT");
    }

    @Test
    void testProjectDeploymentPromotionCreatesDisabledCounterpartAndPreservesTargetOnRePromotion() {
        ProjectDeployment sourceProjectDeployment = createProjectDeployment(DEPLOYMENT_NAME);

        long sourceProjectDeploymentId = getId(sourceProjectDeployment);

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        EnvironmentPromotionResult firstResult = promote(sourceProjectDeploymentId, Map.of());

        assertThat(firstResult.created()).isTrue();
        assertThat(firstResult.unresolvedConnectionIds()).isEmpty();

        ProjectDeployment targetProjectDeployment =
            projectDeploymentService.getProjectDeployment(firstResult.targetId());

        assertThat(targetProjectDeployment.getUuid()).isEqualTo(sourceProjectDeployment.getUuid());
        assertThat(targetProjectDeployment.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(targetProjectDeployment.getName()).isEqualTo(DEPLOYMENT_NAME);
        assertThat(targetProjectDeployment.getDescription()).isEqualTo(DEPLOYMENT_DESCRIPTION);
        assertThat(targetProjectDeployment.getProjectId()).isEqualTo(projectId);
        assertThat(targetProjectDeployment.isEnabled()).isFalse();
        assertThat(targetProjectDeployment.getProjectVersion()).isEqualTo(1);

        List<ProjectDeploymentWorkflow> targetProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(firstResult.targetId());

        assertThat(targetProjectDeploymentWorkflows).hasSize(1);

        ProjectDeploymentWorkflow targetProjectDeploymentWorkflow = targetProjectDeploymentWorkflows.getFirst();

        Long stableProjectDeploymentWorkflowId = targetProjectDeploymentWorkflow.getId();

        assertThat(connectionIds(targetProjectDeploymentWorkflow)).containsExactly(stagingConnectionId);

        targetProjectDeployment.setDescription("staging-owned-description");
        targetProjectDeployment.setEnabled(true);
        targetProjectDeployment.setName("staging-billing-deployment");

        projectDeploymentService.update(targetProjectDeployment);

        fixture.publish(projectId, "v2");
        changeProjectVersion(sourceProjectDeploymentId, 2);

        EnvironmentPromotionResult secondResult = promote(sourceProjectDeploymentId, Map.of());

        assertThat(secondResult.created()).isFalse();
        assertThat(secondResult.targetId()).isEqualTo(firstResult.targetId());
        assertThat(secondResult.unresolvedConnectionIds()).isEmpty();

        ProjectDeployment rePromotedProjectDeployment =
            projectDeploymentService.getProjectDeployment(firstResult.targetId());

        assertThat(rePromotedProjectDeployment.getProjectVersion()).isEqualTo(2);
        assertThat(rePromotedProjectDeployment.isEnabled()).isTrue();
        assertThat(rePromotedProjectDeployment.getName()).isEqualTo("staging-billing-deployment");
        assertThat(rePromotedProjectDeployment.getDescription()).isEqualTo("staging-owned-description");

        List<ProjectDeploymentWorkflow> rePromotedProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(firstResult.targetId());

        assertThat(rePromotedProjectDeploymentWorkflows).hasSize(1);

        ProjectDeploymentWorkflow rePromotedProjectDeploymentWorkflow = rePromotedProjectDeploymentWorkflows.getFirst();

        assertThat(rePromotedProjectDeploymentWorkflow.getId()).isEqualTo(stableProjectDeploymentWorkflowId);
        assertThat(connectionIds(rePromotedProjectDeploymentWorkflow)).containsExactly(stagingConnectionId);
    }

    @Test
    void testPromoteRejectsSyntheticApiCollectionDeployment() {
        assertSyntheticSourceRejected(ProjectDeploymentOwner.API_COLLECTION);
    }

    @Test
    void testPromoteRejectsSyntheticMcpServerDeployment() {
        assertSyntheticSourceRejected(ProjectDeploymentOwner.MCP_SERVER);
    }

    @Test
    void testPromoteRejectsSyntheticA2aServerDeployment() {
        assertSyntheticSourceRejected(ProjectDeploymentOwner.A2A_SERVER);
    }

    @Test
    void testProjectDeploymentPreviewRefusesWrongSourceEnvironment() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        assertThatThrownBy(
            () -> projectDeploymentPromotionContributor.preview(
                sourceProjectDeploymentId, Environment.STAGING, Environment.PRODUCTION))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SOURCE_ENVIRONMENT_MISMATCH.getErrorKey());
    }

    @Test
    void testPreviewToTheSourceEnvironmentIsRejected() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        assertThatThrownBy(
            () -> projectDeploymentPromotionContributor.preview(
                sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.DEVELOPMENT))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());
    }

    @Test
    void testPromoteToTheSourceEnvironmentIsRejected() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        assertThatThrownBy(
            () -> projectDeploymentPromotionContributor.promote(
                sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.DEVELOPMENT, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());

        assertThat(deploymentCount(Environment.DEVELOPMENT)).isEqualTo(1);
    }

    @Test
    void testPreviewOnFreshTargetReportsCreate() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.resourceType()).isEqualTo("PROJECT_DEPLOYMENT");
        assertThat(preview.sourceEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(preview.existingTargetId()).isNull();
        assertThat(preview.existingTargetName()).isNull();
        assertThat(preview.changes())
            .extracting(PromotionChange::kind, PromotionChange::assetType, PromotionChange::name)
            .containsExactly(tuple(PromotionChange.Kind.CREATE, "DEPLOYMENT_WORKFLOW", WORKFLOW_LABEL));
        assertThat(preview.warnings()).containsExactly(CREATED_DISABLED_WARNING);
    }

    @Test
    void testPreviewOffersTheTargetCandidatesOfEachSourceConnection() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        fixture.createConnection(Environment.PRODUCTION);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.connections())
            .singleElement()
            .satisfies(connectionMapping -> {
                assertThat(connectionMapping.sourceConnectionId()).isEqualTo(developmentConnectionId);
                assertThat(connectionMapping.suggestedTargetConnectionId()).isEqualTo(stagingConnectionId);
                assertThat(connectionMapping.targetCandidates())
                    .containsExactly(new PromotionConnectionCandidate(stagingConnectionId, "slack-account"));
            });
    }

    @Test
    void testPreviewOfTargetOnOtherProjectVersionHasProjectDeploymentUpdate() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        EnvironmentPromotionResult firstResult = promote(sourceProjectDeploymentId, Map.of());

        long otherStagingConnectionId =
            fixture.createConnection(
                ProjectDeploymentPromotionIntTestFixture.COMPONENT_NAME,
                ProjectDeploymentPromotionIntTestFixture.CONNECTION_VERSION, Environment.STAGING, "other-slack");

        bindConnection(firstResult.targetId(), otherStagingConnectionId);

        fixture.publish(projectId, "v2");
        changeProjectVersion(sourceProjectDeploymentId, 2);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        ProjectDeployment targetProjectDeployment =
            projectDeploymentService.getProjectDeployment(firstResult.targetId());
        Project project = projectService.getProject(projectId);

        assertThat(preview.existingTargetId()).isEqualTo(firstResult.targetId());
        assertThat(preview.existingTargetName()).isEqualTo(DEPLOYMENT_NAME);
        assertThat(preview.changes())
            .filteredOn(change -> Objects.equals(change.assetType(), "PROJECT_DEPLOYMENT"))
            .containsExactly(
                new PromotionChange(
                    PromotionChange.Kind.UPDATE, "PROJECT_DEPLOYMENT",
                    String.valueOf(targetProjectDeployment.getUuid()), null, project.getName(), "v1 → v2", false));
        assertThat(preview.connections())
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .containsExactly(otherStagingConnectionId);
        assertThat(preview.warnings()).isEmpty();
        assertThat(preview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testDependenciesWarnAboutDataTableMissingInBothEnvironments() {
        long sourceProjectDeploymentId = createDataTableProjectDeployment("orders", "customers");

        stubTargetDataTables("customers");

        assertThat(unresolvedWarnings(sourceProjectDeploymentId))
            .containsExactly(
                "Data table \"orders\" does not exist in Staging; promote it before enabling this deployment.");
        assertThat(preview(sourceProjectDeploymentId).warnings()).containsExactly(CREATED_DISABLED_WARNING);
    }

    @Test
    void testPreviewDoesNotWarnWhenDataTableExists() {
        long sourceProjectDeploymentId = createDataTableProjectDeployment("orders");

        stubTargetDataTables("orders");

        assertThat(preview(sourceProjectDeploymentId).warnings()).containsExactly(CREATED_DISABLED_WARNING);
    }

    @Test
    void testPreviewMatchesDataTableNamesIgnoringCase() {
        long sourceProjectDeploymentId = createDataTableProjectDeployment("Orders");

        stubTargetDataTables("orders");

        assertThat(preview(sourceProjectDeploymentId).warnings()).containsExactly(CREATED_DISABLED_WARNING);
    }

    @Test
    void testPromoteCopiesAnAgentAndMapsItsConnections() {
        long sourceProjectDeploymentId = createAgentProjectDeployment();

        EnvironmentPromotionResult result = promote(sourceProjectDeploymentId, Map.of());

        assertThat(result.unresolvedConnectionIds()).isEmpty();
        assertThat(deploymentWorkflowUuids(result.targetId()))
            .isEqualTo(deploymentWorkflowUuids(sourceProjectDeploymentId));

        List<ProjectDeploymentWorkflow> targetProjectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(result.targetId());

        assertThat(targetProjectDeploymentWorkflows).hasSize(1);

        ProjectDeploymentWorkflow targetProjectDeploymentWorkflow = targetProjectDeploymentWorkflows.getFirst();

        assertThat(targetProjectDeploymentWorkflow.isEnabled()).isTrue();
        assertThat(targetProjectDeploymentWorkflow.getConnections())
            .containsExactly(new ProjectDeploymentWorkflowConnection(stagingConnectionId, "slack", "aiAgent_1"));
    }

    @Test
    void testDependenciesWarnAboutResourcesOfAnAgentMissingInBothEnvironments() {
        long sourceProjectDeploymentId = createAgentProjectDeployment();

        stubKnowledgeBase(workspaceId, Environment.DEVELOPMENT);

        assertThat(unresolvedWarnings(sourceProjectDeploymentId))
            .containsExactly(
                "Data table \"orders\" does not exist in Staging; promote it before enabling this deployment.",
                "Knowledge base \"Handbook\" does not exist in Staging; promote it before enabling this deployment.");
    }

    @Test
    void testPreviewDoesNotWarnWhenTheResourcesOfAnAgentExist() {
        long sourceProjectDeploymentId = createAgentProjectDeployment();

        stubTargetDataTables("orders");

        KnowledgeBase knowledgeBase = stubKnowledgeBase(workspaceId, Environment.DEVELOPMENT);

        when(knowledgeBaseService.fetchKnowledgeBase(workspaceId, "Handbook", Environment.STAGING.ordinal()))
            .thenReturn(Optional.of(knowledgeBase));

        assertThat(preview(sourceProjectDeploymentId).warnings()).containsExactly(CREATED_DISABLED_WARNING);
        assertThat(unresolvedWarnings(sourceProjectDeploymentId)).isEmpty();
    }

    @Test
    void testPreviewDoesNotNameAKnowledgeBaseOfAnotherWorkspace() {
        long sourceProjectDeploymentId = createAgentProjectDeployment();

        stubTargetDataTables("orders");
        stubKnowledgeBase(workspaceId + 1, Environment.DEVELOPMENT);

        assertThat(preview(sourceProjectDeploymentId).warnings()).containsExactly(CREATED_DISABLED_WARNING);
    }

    @Test
    void testDependenciesListDataTablesAndKnowledgeBasesUsedByWorkflows() {
        long sourceProjectDeploymentId = createAgentProjectDeployment();

        stubDataTables(Environment.DEVELOPMENT, 11L, "orders");

        KnowledgeBase knowledgeBase = stubKnowledgeBase(workspaceId, Environment.DEVELOPMENT);

        when(knowledgeBaseService.fetchKnowledgeBase(workspaceId, "Handbook", Environment.DEVELOPMENT.ordinal()))
            .thenReturn(Optional.of(knowledgeBase));

        assertThat(dependencies(sourceProjectDeploymentId))
            .containsExactly(
                new PromotionDependency(
                    "DATA_TABLE", 11L, "orders",
                    "Data table \"orders\" does not exist in Staging; promote it before enabling this deployment."),
                new PromotionDependency(
                    "KNOWLEDGE_BASE", 7L, "Handbook",
                    "Knowledge base \"Handbook\" does not exist in Staging; promote it before enabling this "
                        + "deployment."));
    }

    @Test
    void testDependenciesExistingInTargetHaveNoMissingWarning() {
        long sourceProjectDeploymentId = createDataTableProjectDeployment("orders");

        stubDataTables(Environment.DEVELOPMENT, 11L, "orders");
        stubTargetDataTables("orders");

        assertThat(dependencies(sourceProjectDeploymentId))
            .containsExactly(new PromotionDependency("DATA_TABLE", 11L, "orders", null));
    }

    @Test
    void testDependenciesIgnoreDataTableMissingInSource() {
        long sourceProjectDeploymentId = createDataTableProjectDeployment("ghost");

        assertThat(dependencies(sourceProjectDeploymentId)).isEmpty();
        assertThat(unresolvedWarnings(sourceProjectDeploymentId))
            .contains("Data table \"ghost\" does not exist in Staging; promote it before enabling this deployment.");
    }

    @Test
    void testDependenciesAreDeduplicated() {
        long sourceProjectDeploymentId = createDataTableProjectDeployment("orders", "ORDERS");

        stubDataTables(Environment.DEVELOPMENT, 11L, "orders");

        assertThat(dependencies(sourceProjectDeploymentId)).hasSize(1);
    }

    @Test
    void testDependenciesIncludeTheDataTablesOfAnExtensionOnce() {
        long sourceProjectDeploymentId = createDataTableProjectDeployment("orders");

        stubDataTables(Environment.DEVELOPMENT, 11L, "orders", "reports");

        testProjectDeploymentPromotionExtension.setDataTableNames(List.of("ORDERS", "reports"));

        assertThat(dependencies(sourceProjectDeploymentId))
            .extracting(PromotionDependency::name)
            .containsExactly("orders", "reports");
    }

    @Test
    void testDependenciesIgnoreKnowledgeBaseOfAnotherWorkspace() {
        long sourceProjectDeploymentId = createAgentProjectDeployment();

        KnowledgeBase knowledgeBase = stubKnowledgeBase(workspaceId + 1, Environment.DEVELOPMENT);

        when(knowledgeBaseService.fetchKnowledgeBase(
            workspaceId + 1, "Handbook", Environment.DEVELOPMENT.ordinal()))
                .thenReturn(Optional.of(knowledgeBase));

        assertThat(dependencies(sourceProjectDeploymentId))
            .extracting(PromotionDependency::resourceType)
            .doesNotContain("KNOWLEDGE_BASE");
    }

    @Test
    void testDependenciesResolveKnowledgeBaseOfAnotherEnvironmentByName() {
        long sourceProjectDeploymentId = createAgentProjectDeployment();

        stubKnowledgeBase(workspaceId, Environment.STAGING);

        KnowledgeBase developmentKnowledgeBase = new KnowledgeBase();

        developmentKnowledgeBase.setEnvironment(Environment.DEVELOPMENT);
        developmentKnowledgeBase.setId(70L);
        developmentKnowledgeBase.setName("Handbook");
        developmentKnowledgeBase.setWorkspaceId(workspaceId);

        when(knowledgeBaseService.fetchKnowledgeBase(workspaceId, "Handbook", Environment.DEVELOPMENT.ordinal()))
            .thenReturn(Optional.of(developmentKnowledgeBase));

        assertThat(dependencies(sourceProjectDeploymentId))
            .extracting(PromotionDependency::resourceType, PromotionDependency::sourceId)
            .containsExactly(tuple("KNOWLEDGE_BASE", 70L));
    }

    @Test
    void testDependenciesDoNotWarnAboutDependenciesTheyResolve() {
        long sourceProjectDeploymentId = createDataTableProjectDeployment("orders");

        stubDataTables(Environment.DEVELOPMENT, 11L, "orders");

        assertThat(unresolvedWarnings(sourceProjectDeploymentId))
            .noneMatch(warning -> warning.startsWith("Data table \"orders\""));
    }

    @Test
    void testPreviewDeletesEqualPromoteDeletes() {
        long sourceProjectDeploymentId = createProjectDeploymentWithExtraProjectWorkflow(DEPLOYMENT_NAME);

        EnvironmentPromotionResult firstResult = promote(sourceProjectDeploymentId, Map.of());

        long targetProjectDeploymentId = firstResult.targetId();

        addExtraWorkflowToTarget(targetProjectDeploymentId);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        Set<String> previewDeleteKeys = new HashSet<>();

        for (PromotionChange change : preview.changes()) {
            if (change.kind() == PromotionChange.Kind.DELETE) {
                assertThat(change.destructive()).isTrue();
                assertThat(change.assetType()).isEqualTo("DEPLOYMENT_WORKFLOW");
                assertThat(change.name()).isEqualTo(EXTRA_WORKFLOW_LABEL);

                previewDeleteKeys.add(change.key());
            }
        }

        Set<String> uuidsBeforePromote = deploymentWorkflowUuids(targetProjectDeploymentId);

        promote(sourceProjectDeploymentId, Map.of());

        Set<String> removedUuids = new HashSet<>(uuidsBeforePromote);

        removedUuids.removeAll(deploymentWorkflowUuids(targetProjectDeploymentId));

        assertThat(previewDeleteKeys)
            .hasSize(1)
            .isEqualTo(removedUuids);
        assertThat(preview.destructiveChangesHash()).isNotEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testPreviewOfUnchangedTargetHasNoChanges() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        promote(sourceProjectDeploymentId, Map.of());

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.changes()).isEmpty();
        assertThat(preview.destructiveChangesHash()).isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testPromoteWithStaleHashWritesNothing() {
        long sourceProjectDeploymentId = createProjectDeploymentWithExtraProjectWorkflow(DEPLOYMENT_NAME);

        EnvironmentPromotionResult firstResult = promote(sourceProjectDeploymentId, Map.of());

        long targetProjectDeploymentId = firstResult.targetId();

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        addExtraWorkflowToTarget(targetProjectDeploymentId);

        Map<Long, Boolean> enabledFlagsBeforePromote = enabledFlagsById(targetProjectDeploymentId);

        assertThatThrownBy(
            () -> projectDeploymentPromotionContributor.promote(
                sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
                preview.destructiveChangesHash()))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey());

        assertThat(enabledFlagsById(targetProjectDeploymentId)).isEqualTo(enabledFlagsBeforePromote);
        assertThat(enabledFlagsBeforePromote).hasSize(2);
    }

    @Test
    void testPromoteWithNullHashPromotes() {
        long sourceProjectDeploymentId = createProjectDeploymentWithExtraProjectWorkflow(DEPLOYMENT_NAME);

        EnvironmentPromotionResult firstResult = promote(sourceProjectDeploymentId, Map.of());

        long targetProjectDeploymentId = firstResult.targetId();

        addExtraWorkflowToTarget(targetProjectDeploymentId);

        EnvironmentPromotionResult secondResult = promote(sourceProjectDeploymentId, Map.of());

        assertThat(secondResult.targetId()).isEqualTo(targetProjectDeploymentId);
        assertThat(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(targetProjectDeploymentId))
            .hasSize(1);
    }

    @Test
    void testPreviewRunsValidatePromotable() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        moveToDraftVersion(sourceProjectDeploymentId);

        assertThatThrownBy(() -> preview(sourceProjectDeploymentId))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(ProjectDeploymentErrorType.INVALID_PROJECT_VERSION.getErrorKey());
    }

    @Test
    void testPromoteValidatesPromotableBeforeAnyWrite() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        moveToDraftVersion(sourceProjectDeploymentId);

        assertThatThrownBy(() -> promote(sourceProjectDeploymentId, Map.of()))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(ProjectDeploymentErrorType.INVALID_PROJECT_VERSION.getErrorKey());

        assertThat(deploymentCount(Environment.STAGING)).isZero();
    }

    @Test
    void testPromoteCreatesTargetWhenOnlyItsNameMatchesAnotherDeployment() {
        ProjectDeployment sourceProjectDeployment = createProjectDeployment(DEPLOYMENT_NAME);

        long unrelatedProjectDeploymentId = getId(
            fixture.createProjectDeployment(projectId, 1, Environment.STAGING, DEPLOYMENT_NAME, List.of()));

        assertThat(preview(getId(sourceProjectDeployment)).existingTargetId()).isNull();

        EnvironmentPromotionResult result = promote(getId(sourceProjectDeployment), Map.of());

        assertThat(result.created()).isTrue();
        assertThat(result.targetId()).isNotEqualTo(unrelatedProjectDeploymentId);
        assertThat(deploymentCount(Environment.STAGING)).isEqualTo(2);
        assertThat(projectDeploymentService.getProjectDeployment(result.targetId())
            .getUuid()).isEqualTo(sourceProjectDeployment.getUuid());
    }

    @Test
    void testLinkCandidatesListTheDeploymentWithTheSameNameInTheTargetEnvironment() {
        ProjectDeployment sourceProjectDeployment = createProjectDeployment(DEPLOYMENT_NAME);

        long sameNameProjectDeploymentId = getId(
            fixture.createProjectDeployment(projectId, 1, Environment.STAGING, DEPLOYMENT_NAME, List.of()));

        fixture.createProjectDeployment(projectId, 1, Environment.STAGING, "other-deployment", List.of());
        fixture.createProjectDeployment(projectId, 1, Environment.PRODUCTION, DEPLOYMENT_NAME, List.of());

        assertThat(linkCandidates(getId(sourceProjectDeployment)))
            .containsExactly(new PromotionLinkCandidate(sameNameProjectDeploymentId, DEPLOYMENT_NAME));
    }

    @Test
    void testLinkMakesTheNextPromotionUpdateTheLinkedDeployment() {
        ProjectDeployment sourceProjectDeployment = createProjectDeployment(DEPLOYMENT_NAME);
        long sourceProjectDeploymentId = getId(sourceProjectDeployment);

        long targetProjectDeploymentId = getId(
            fixture.createProjectDeployment(projectId, 1, Environment.STAGING, DEPLOYMENT_NAME, List.of()));

        projectDeploymentPromotionContributor.link(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, targetProjectDeploymentId);

        assertThat(projectDeploymentService.getProjectDeployment(targetProjectDeploymentId)
            .getUuid()).isEqualTo(sourceProjectDeployment.getUuid());
        assertThat(preview(sourceProjectDeploymentId).existingTargetId()).isEqualTo(targetProjectDeploymentId);
        assertThat(linkCandidates(sourceProjectDeploymentId)).isEmpty();

        EnvironmentPromotionResult result = promote(sourceProjectDeploymentId, Map.of());

        assertThat(result.created()).isFalse();
        assertThat(result.targetId()).isEqualTo(targetProjectDeploymentId);
        assertThat(deploymentCount(Environment.STAGING)).isEqualTo(1);
    }

    @Test
    void testLinkRejectsADeploymentOfAnotherProject() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));
        long otherProjectId = fixture.createProject(workspaceId, "Other Project");

        fixture.addWorkflow(otherProjectId, WORKFLOW_LABEL);
        fixture.publish(otherProjectId, "v1");

        long otherProjectDeploymentId = getId(
            fixture.createProjectDeployment(otherProjectId, 1, Environment.STAGING, DEPLOYMENT_NAME, List.of()));

        assertThatThrownBy(
            () -> projectDeploymentPromotionContributor.link(
                sourceProjectDeploymentId, Environment.DEVELOPMENT, otherProjectDeploymentId))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.LINK_TARGET_INVALID.getErrorKey());
    }

    @Test
    void testLinkRejectsASourceThatIsAlreadyLinkedInTheTargetEnvironment() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        promote(sourceProjectDeploymentId, Map.of());

        long otherProjectDeploymentId = getId(
            fixture.createProjectDeployment(projectId, 1, Environment.STAGING, DEPLOYMENT_NAME, List.of()));

        assertThatThrownBy(
            () -> projectDeploymentPromotionContributor.link(
                sourceProjectDeploymentId, Environment.DEVELOPMENT, otherProjectDeploymentId))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.LINK_TARGET_INVALID.getErrorKey());
    }

    @Test
    void testPromoteRejectsConnectionMappingForConnectionTheSourceDoesNotUse() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        bindConnection(sourceProjectDeploymentId, developmentConnectionId);

        long unusedDevelopmentConnectionId =
            fixture.createConnection(
                ProjectDeploymentPromotionIntTestFixture.COMPONENT_NAME,
                ProjectDeploymentPromotionIntTestFixture.CONNECTION_VERSION, Environment.DEVELOPMENT, "unused-slack");

        assertThatThrownBy(
            () -> promote(sourceProjectDeploymentId, Map.of(unusedDevelopmentConnectionId, stagingConnectionId)))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID.getErrorKey());

        assertThat(deploymentCount(Environment.STAGING)).isZero();
    }

    @Test
    void testPromoteReportsUnresolvedConnectionsWithoutFailing() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        long githubConnectionId =
            fixture.createConnection("github", 1, Environment.DEVELOPMENT, "github-account");

        bindConnection(sourceProjectDeploymentId, githubConnectionId, "github", "github_1");

        EnvironmentPromotionResult result = promote(sourceProjectDeploymentId, Map.of());

        assertThat(result.unresolvedConnectionIds()).containsExactly(githubConnectionId);
        assertThat(result.created()).isTrue();
        assertThat(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(result.targetId()))
            .singleElement()
            .satisfies(
                projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.getConnections()).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testRePromotionDropsATargetConnectionOfAnotherComponent(boolean sameNameConnectionExists) {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        bindConnection(sourceProjectDeploymentId, developmentConnectionId, "source_1", "dataStream_1");

        EnvironmentPromotionResult firstResult = promote(sourceProjectDeploymentId, Map.of());

        assertThat(firstResult.unresolvedConnectionIds()).isEmpty();

        long githubConnectionId =
            fixture.createConnection("github", 1, Environment.DEVELOPMENT, "github-account");

        fixture.createConnection("github", 1, Environment.STAGING, "other-github");

        List<Long> expectedConnectionIds = sameNameConnectionExists
            ? List.of(fixture.createConnection("github", 1, Environment.STAGING, "github-account")) : List.of();

        bindConnection(sourceProjectDeploymentId, githubConnectionId, "source_1", "dataStream_1");

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.connections())
            .singleElement()
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .isEqualTo(sameNameConnectionExists ? expectedConnectionIds.getFirst() : null);

        EnvironmentPromotionResult secondResult = promote(sourceProjectDeploymentId, Map.of());

        assertThat(secondResult.targetId()).isEqualTo(firstResult.targetId());
        assertThat(secondResult.unresolvedConnectionIds())
            .isEqualTo(sameNameConnectionExists ? List.of() : List.of(githubConnectionId));
        assertThat(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(secondResult.targetId()))
            .singleElement()
            .satisfies(
                projectDeploymentWorkflow -> assertThat(connectionIds(projectDeploymentWorkflow))
                    .isEqualTo(expectedConnectionIds));
    }

    @Test
    void testRePromotionReportsAndKeepsTwoTargetConnectionsOfOneSourceConnection() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        bindConnections(sourceProjectDeploymentId, developmentConnectionId, developmentConnectionId);

        EnvironmentPromotionResult firstResult = promote(sourceProjectDeploymentId, Map.of());

        long otherStagingConnectionId = fixture.createConnection("slack", 1, Environment.STAGING, "other-slack");

        bindConnections(firstResult.targetId(), otherStagingConnectionId, stagingConnectionId);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.connections())
            .singleElement()
            .satisfies(
                connectionMapping -> assertThat(connectionMapping.existingTargetConnectionIds())
                    .containsExactlyInAnyOrder(otherStagingConnectionId, stagingConnectionId));

        promote(sourceProjectDeploymentId, Map.of());

        assertThat(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(firstResult.targetId()))
            .singleElement()
            .satisfies(
                projectDeploymentWorkflow -> assertThat(connectionIds(projectDeploymentWorkflow))
                    .containsExactlyInAnyOrder(otherStagingConnectionId, stagingConnectionId));
    }

    @Test
    void testPromoteReturnsTheWarningsOfTheSync() {
        fixture.addWorkflowDefinition(
            projectId,
            workflowDefinition(
                EXTRA_WORKFLOW_LABEL,
                "[{\"name\": \"accountId\", \"label\": \"Account\", \"type\": \"string\", \"required\": true}]",
                "[]"));
        fixture.publish(projectId, "v2");

        ProjectDeployment source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, DEPLOYMENT_NAME,
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 2, EXTRA_WORKFLOW_LABEL), true, Map.of("accountId", "dev-1"),
                    List.of())));

        EnvironmentPromotionResult result = promote(getId(source), Map.of());

        assertThat(result.warnings())
            .containsExactly("Workflow Extra Workflow needs input values in the target and was added disabled");
    }

    @Test
    void testExtensionsThatAddNothingKeepThePreviewAndTheHashOfAProjectWithoutApps() {
        long sourceProjectDeploymentId = createProjectDeploymentWithExtraProjectWorkflow(DEPLOYMENT_NAME);

        EnvironmentPromotionPreview freshTargetPreview = preview(sourceProjectDeploymentId);

        assertThat(freshTargetPreview.changes())
            .extracting(PromotionChange::kind, PromotionChange::assetType)
            .containsOnly(tuple(PromotionChange.Kind.CREATE, "DEPLOYMENT_WORKFLOW"));
        assertThat(freshTargetPreview.warnings()).containsExactly(CREATED_DISABLED_WARNING);
        assertThat(freshTargetPreview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(freshTargetPreview.changes()))
            .isEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);

        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, Map.of()).targetId();

        addExtraWorkflowToTarget(targetProjectDeploymentId);

        EnvironmentPromotionPreview existingTargetPreview = preview(sourceProjectDeploymentId);

        assertThat(existingTargetPreview.changes())
            .filteredOn(PromotionChange::destructive)
            .isNotEmpty();
        assertThat(existingTargetPreview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(existingTargetPreview.changes()))
            .isNotEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
        assertThat(testProjectDeploymentPromotionExtension.getCalls())
            .filteredOn(call -> "preview".equals(call.method()))
            .extracting(Call::sourceProjectDeploymentId, Call::targetEnvironment, Call::targetProjectDeploymentId,
                Call::projectVersion)
            .containsExactly(
                tuple(sourceProjectDeploymentId, Environment.STAGING, null, 2),
                tuple(sourceProjectDeploymentId, Environment.STAGING, null, 2),
                tuple(sourceProjectDeploymentId, Environment.STAGING, targetProjectDeploymentId, 2));
    }

    @Test
    void testPreviewAddsTheChangesWarningsAndFingerprintsOfAnExtension() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));
        PromotionChange appChange = new PromotionChange(
            PromotionChange.Kind.CREATE, "App", "app-uuid", PROJECT_NAME, "Chat", "Starts switched off", false);

        testProjectDeploymentPromotionExtension.setPreview(
            new Preview(List.of(appChange), List.of("App \"Chat\" needs setup"), List.of("App|app-uuid|off")));

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.changes()).last()
            .isEqualTo(appChange);
        assertThat(preview.warnings()).containsExactly(CREATED_DISABLED_WARNING, "App \"Chat\" needs setup");
        assertThat(preview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(preview.changes(), List.of("App|app-uuid|off")))
            .isNotEqualTo(EMPTY_DESTRUCTIVE_CHANGES_HASH);
    }

    @Test
    void testPromoteRefusesATargetWhoseExtensionFingerprintsChangedSinceThePreview() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        testProjectDeploymentPromotionExtension.setPreview(
            new Preview(List.of(), List.of(), List.of("App|app-uuid|off")));

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        testProjectDeploymentPromotionExtension.setPreview(
            new Preview(List.of(), List.of(), List.of("App|app-uuid|on")));

        assertThatThrownBy(
            () -> projectDeploymentPromotionContributor.promote(
                sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
                preview.destructiveChangesHash()))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey());

        assertThat(deploymentCount(Environment.STAGING)).isZero();
    }

    @Test
    void testPromoteRunsTheValidateOfAnExtensionBeforeTheFirstWrite() {
        long sourceProjectDeploymentId = getId(createProjectDeployment(DEPLOYMENT_NAME));

        testProjectDeploymentPromotionExtension.setValidateRefusal("refused");

        assertThatThrownBy(() -> promote(sourceProjectDeploymentId, Map.of()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("refused");

        assertThat(deploymentCount(Environment.STAGING)).isZero();
        assertThat(testProjectDeploymentPromotionExtension.getCalls())
            .filteredOn(call -> "validate".equals(call.method()))
            .extracting(Call::sourceProjectDeploymentId, Call::targetEnvironment, Call::targetProjectDeploymentId,
                Call::projectVersion)
            .containsExactly(tuple(sourceProjectDeploymentId, Environment.STAGING, null, 1));

        testProjectDeploymentPromotionExtension.setValidateRefusal(null);

        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, Map.of()).targetId();

        promote(sourceProjectDeploymentId, Map.of());

        assertThat(testProjectDeploymentPromotionExtension.getCalls())
            .filteredOn(call -> "validate".equals(call.method()))
            .extracting(Call::targetProjectDeploymentId)
            .containsExactly(null, null, targetProjectDeploymentId);
    }

    private void addExtraWorkflowToTarget(long targetProjectDeploymentId) {
        ProjectDeployment targetProjectDeployment =
            projectDeploymentService.getProjectDeployment(targetProjectDeploymentId);

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = new ArrayList<>();

        for (ProjectDeploymentWorkflow existingProjectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(targetProjectDeploymentId)) {

            ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflow(
                existingProjectDeploymentWorkflow.getWorkflowId(), existingProjectDeploymentWorkflow.isEnabled(),
                existingProjectDeploymentWorkflow.getInputs(), existingProjectDeploymentWorkflow.getConnections());

            projectDeploymentWorkflow.setProjectDeploymentId(targetProjectDeploymentId);

            projectDeploymentWorkflows.add(projectDeploymentWorkflow);
        }

        ProjectDeploymentWorkflow extraProjectDeploymentWorkflow = projectDeploymentWorkflow(
            fixture.workflowId(projectId, targetProjectDeployment.getProjectVersion(), EXTRA_WORKFLOW_LABEL), false,
            Map.of(), List.of());

        extraProjectDeploymentWorkflow.setProjectDeploymentId(targetProjectDeploymentId);

        projectDeploymentWorkflows.add(extraProjectDeploymentWorkflow);

        projectDeploymentFacade.updateProjectDeployment(targetProjectDeployment, projectDeploymentWorkflows, List.of());

        assertThat(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(targetProjectDeploymentId))
            .hasSize(2);
    }

    private void assertSyntheticSourceRejected(ProjectDeploymentOwner projectDeploymentOwner) {
        long syntheticProjectDeploymentId = getId(createProjectDeployment("synthetic-deployment"));

        fixture.markOwned(projectDeploymentOwner, syntheticProjectDeploymentId);

        assertThatThrownBy(() -> promote(syntheticProjectDeploymentId, Map.of()))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(ProjectDeploymentPromotionErrorType.SYNTHETIC_DEPLOYMENT_NOT_PROMOTABLE.getErrorKey());

        assertThat(deploymentCount(Environment.STAGING)).isZero();
    }

    private void bindConnection(long projectDeploymentId, long connectionId) {
        bindConnection(
            projectDeploymentId, connectionId, ProjectDeploymentPromotionIntTestFixture.WORKFLOW_CONNECTION_KEY,
            ProjectDeploymentPromotionIntTestFixture.WORKFLOW_NODE_NAME);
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

    private void bindConnections(long projectDeploymentId, long firstConnectionId, long secondConnectionId) {
        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            projectDeploymentWorkflow.setConnections(
                List.of(
                    new ProjectDeploymentWorkflowConnection(firstConnectionId, "slack", "slack_1"),
                    new ProjectDeploymentWorkflowConnection(secondConnectionId, "slack", "slack_2")));

            projectDeploymentWorkflowService.update(projectDeploymentWorkflow);
        }
    }

    private void changeProjectVersion(long projectDeploymentId, int projectVersion) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);
        Map<String, String> workflowIdsByUuid = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            workflowIdsByUuid.put(projectWorkflow.getUuidAsString(), projectWorkflow.getWorkflowId());
        }

        List<ProjectDeploymentWorkflow> updatedProjectDeploymentWorkflows = new ArrayList<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            ProjectDeploymentWorkflow updatedProjectDeploymentWorkflow = projectDeploymentWorkflow(
                workflowIdsByUuid.get(fixture.workflowUuid(projectDeploymentWorkflow.getWorkflowId())),
                projectDeploymentWorkflow.isEnabled(), projectDeploymentWorkflow.getInputs(),
                projectDeploymentWorkflow.getConnections());

            updatedProjectDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);

            updatedProjectDeploymentWorkflows.add(updatedProjectDeploymentWorkflow);
        }

        projectDeployment.setProjectVersion(projectVersion);

        projectDeploymentFacade.updateProjectDeployment(
            projectDeployment, updatedProjectDeploymentWorkflows, List.of());
    }

    private long createAgentProjectDeployment() {
        long agentProjectId = fixture.createProject(workspaceId, "Agent Project");

        fixture.addAgentWorkflow(
            agentProjectId,
            workflowDefinition(
                AGENT_LABEL, "[]",
                """
                    [{
                        "name": "aiAgent_1",
                        "type": "aiAgent/v1/chat",
                        "parameters": {},
                        "clusterElements": {
                            "tools": [
                                {"name": "slack", "type": "slack/v1/sendMessage", "parameters": {}},
                                {
                                    "name": "aiAgentUtils_1",
                                    "type": "aiAgentUtils/v1/approvalToolGate",
                                    "parameters": {},
                                    "clusterElements": {
                                        "tools": [{
                                            "name": "dataTable_1",
                                            "type": "dataTable/v1/createRecords",
                                            "parameters": {"table": "orders"}
                                        }]
                                    }
                                }
                            ],
                            "rag": [{
                                "name": "questionAnswerRag_1",
                                "type": "questionAnswerRag/v1/rag",
                                "parameters": {},
                                "clusterElements": {
                                    "vectorStore": {
                                        "name": "knowledgeBase_1",
                                        "type": "knowledgeBase/v1/vectorStore",
                                        "parameters": {"knowledgeBaseId": 7}
                                    }
                                }
                            }]
                        }
                    }]
                    """));
        fixture.publish(agentProjectId, "v1");

        ProjectDeployment projectDeployment = fixture.createProjectDeployment(
            agentProjectId, 1, Environment.DEVELOPMENT, "agent-deployment",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(agentProjectId, 1, AGENT_LABEL), true, Map.of(),
                    List.of(
                        new ProjectDeploymentWorkflowConnection(developmentConnectionId, "slack", "aiAgent_1")))));

        return getId(projectDeployment);
    }

    private long createDataTableProjectDeployment(String... tableNames) {
        long dataTableProjectId = fixture.createProject(workspaceId, "Data Table Project");

        List<String> tasks = new ArrayList<>();

        for (int index = 0; index < tableNames.length; index++) {
            tasks.add(
                "{\"name\": \"findRecords_%s\", \"type\": \"dataTable/v1/findRecords\", \"parameters\": {\"table\": \"%s\"}}"
                    .formatted(index + 1, tableNames[index]));
        }

        fixture.addWorkflowDefinition(
            dataTableProjectId, workflowDefinition("Data Table Workflow", "[]", "[" + String.join(", ", tasks) + "]"));
        fixture.publish(dataTableProjectId, "v1");

        ProjectDeployment projectDeployment = fixture.createProjectDeployment(
            dataTableProjectId, 1, Environment.DEVELOPMENT, "data-table-deployment",
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(dataTableProjectId, 1, "Data Table Workflow"), false, Map.of(), List.of())));

        return getId(projectDeployment);
    }

    private ProjectDeployment createProjectDeployment(String name) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setDescription(DEPLOYMENT_DESCRIPTION);
        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setName(name);
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(1);

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            projectDeployment,
            List.of(projectDeploymentWorkflow(fixture.workflowId(projectId, 1, WORKFLOW_LABEL), false, Map.of(),
                List.of())),
            List.of());

        return projectDeploymentService.getProjectDeployment(projectDeploymentId);
    }

    private long createProjectDeploymentWithExtraProjectWorkflow(String name) {
        fixture.addWorkflow(projectId, EXTRA_WORKFLOW_LABEL);
        fixture.publish(projectId, "v2");

        ProjectDeployment projectDeployment = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, name,
            List.of(projectDeploymentWorkflow(fixture.workflowId(projectId, 2, WORKFLOW_LABEL), false, Map.of(),
                List.of())));

        return getId(projectDeployment);
    }

    private long deploymentCount(Environment environment) {
        return projectDeploymentService.getProjectDeployments(projectId)
            .stream()
            .filter(projectDeployment -> projectDeployment.getEnvironment() == environment)
            .count();
    }

    private Set<String> deploymentWorkflowUuids(long projectDeploymentId) {
        Set<String> uuids = new HashSet<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            uuids.add(fixture.workflowUuid(projectDeploymentWorkflow.getWorkflowId()));
        }

        return uuids;
    }

    private Map<Long, Boolean> enabledFlagsById(long projectDeploymentId) {
        Map<Long, Boolean> enabledFlagsById = new HashMap<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            enabledFlagsById.put(projectDeploymentWorkflow.getId(), projectDeploymentWorkflow.isEnabled());
        }

        return enabledFlagsById;
    }

    private void moveToDraftVersion(long projectDeploymentId) {
        Project project = projectService.getProject(projectId);

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?", project.getLastProjectVersion(),
            projectDeploymentId);
    }

    private EnvironmentPromotionPreview preview(long sourceProjectDeploymentId) {
        return projectDeploymentPromotionContributor.preview(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING);
    }

    private List<PromotionDependency> dependencies(long sourceProjectDeploymentId) {
        PromotionDependencies promotionDependencies = projectDeploymentPromotionContributor.dependencies(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING);

        return promotionDependencies.dependencies();
    }

    private List<String> unresolvedWarnings(long sourceProjectDeploymentId) {
        PromotionDependencies promotionDependencies = projectDeploymentPromotionContributor.dependencies(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING);

        return promotionDependencies.unresolvedWarnings();
    }

    private List<PromotionLinkCandidate> linkCandidates(long sourceProjectDeploymentId) {
        return projectDeploymentPromotionContributor.linkCandidates(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING);
    }

    private EnvironmentPromotionResult promote(long sourceProjectDeploymentId, Map<Long, Long> connectionMappings) {
        return projectDeploymentPromotionContributor.promote(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING, connectionMappings, null);
    }

    private KnowledgeBase stubKnowledgeBase(long knowledgeBaseWorkspaceId, Environment environment) {
        KnowledgeBase knowledgeBase = new KnowledgeBase();

        knowledgeBase.setEnvironment(environment);
        knowledgeBase.setId(7L);
        knowledgeBase.setName("Handbook");
        knowledgeBase.setWorkspaceId(knowledgeBaseWorkspaceId);

        when(knowledgeBaseService.getKnowledgeBases(List.of(7L))).thenReturn(List.of(knowledgeBase));

        return knowledgeBase;
    }

    private void stubDataTables(Environment environment, long firstId, String... tableNames) {
        List<DataTableInfo> dataTableInfos = new ArrayList<>();

        for (int index = 0; index < tableNames.length; index++) {
            dataTableInfos.add(
                new DataTableInfo(firstId + index, tableNames[index], workspaceId, null, List.of(), Instant.EPOCH));
        }

        when(workspaceDataTableFacade.listTables(workspaceId, environment.ordinal()))
            .thenReturn(dataTableInfos);
    }

    private void stubTargetDataTables(String... tableNames) {
        List<DataTableInfo> dataTableInfos = new ArrayList<>();

        for (int index = 0; index < tableNames.length; index++) {
            dataTableInfos.add(
                new DataTableInfo((long) index + 1, tableNames[index], workspaceId, null, List.of(), Instant.EPOCH));
        }

        when(workspaceDataTableFacade.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(dataTableInfos);
    }

    private static List<Long> connectionIds(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        List<Long> connectionIds = new ArrayList<>();

        for (ProjectDeploymentWorkflowConnection connection : projectDeploymentWorkflow.getConnections()) {
            connectionIds.add(connection.getConnectionId());
        }

        return connectionIds;
    }

    private static long getId(ProjectDeployment projectDeployment) {
        return Objects.requireNonNull(projectDeployment.getId(), "id");
    }
}
