/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.reach;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.reach.AppReach.ApiCollectionReach;
import com.bytechef.ee.automation.app.reach.AppReach.ConnectionReach;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.ee.automation.app.reach.AppReach.WorkflowReach;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppReachResolverIntTest {

    private static final String CONTACTS = "contacts";
    private static final AppDataTableOperation CREATE = AppDataTableOperation.CREATE;
    private static final AppDataTableOperation DELETE = AppDataTableOperation.DELETE;
    private static final String CRM = "crm";
    private static final String HELPER = "helper";
    private static final String ORDERS = "orders";
    private static final String OTHER_WORKFLOW_UUID = "0b9f0b0e-5f1e-4d0a-8c52-2c3a0a8d8b12";
    private static final AppDataTableOperation READ = AppDataTableOperation.READ;
    private static final String TENANT_ID = "public";
    private static final AppDataTableOperation UPDATE = AppDataTableOperation.UPDATE;
    private static final long WORKSPACE_ID = 1L;
    private static final String WORKFLOW_UUID = "0b9f0b0e-5f1e-4d0a-8c52-2c3a0a8d8b11";

    @Autowired
    private AppAgentService appAgentService;

    @Autowired
    private AppApiCollectionService appApiCollectionService;

    @Autowired
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @Autowired
    private AppConnectionService appConnectionService;

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppReachResolver appReachResolver;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private AppWorkflowService appWorkflowService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectOwnershipService projectOwnershipService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    private final List<Long> connectionIds = new ArrayList<>();

    private AppTestFixture appTestFixture;
    private long projectId;

    @BeforeEach
    void beforeEach() {
        appTestFixture = new AppTestFixture(appInstanceService, appService, appVersionService, jdbcTemplate);

        projectId = appTestFixture.createPublishedProject(WORKSPACE_ID);
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        appTestFixture.deleteProjectDeployments();

        jdbcTemplate.update("DELETE FROM project WHERE id = ?", projectId);

        for (long connectionId : connectionIds) {
            jdbcTemplate.update("DELETE FROM connection WHERE id = ?", connectionId);
        }

        connectionIds.clear();

        Mockito.reset(
            projectDeploymentService, projectDeploymentWorkflowService, projectOwnershipService, projectService,
            projectWorkflowService);
    }

    @Test
    void testAppRunByByteChefReachesTheDeploymentVersion() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(ordersNeed(READ)));

        publish(appId, 2, needs(ordersNeed(READ, CREATE)));

        AppInstance appInstance = insertAppInstance(appId, 2, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        confirmTable(appInstance, ordersNeed(READ, CREATE), 7L);

        assertThat(getTable(appInstance).need()).isEqualTo(ordersNeed(READ, CREATE));
    }

    @Test
    void testAReachCarriesTheLinkedTablesOfItsRow() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(linkedOrdersNeed("name")));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        appDataTableService.confirm(
            appInstance.getId(), ORDERS, linkedOrdersNeed("name", "city"), 7L, Map.of("customer", 10L));

        assertThat(getTable(appInstance).linkedDataTableIds()).isEqualTo(Map.of("customer", 10L));

        appDataTableService.confirm(
            appInstance.getId(), ORDERS, linkedOrdersNeed("name", "phone"), 7L, Map.of("customer", 20L));

        assertThat(getTables(appInstance)).isEmpty();

        appDataTableService.confirm(
            appInstance.getId(), ORDERS, linkedOrdersNeed("name"), 7L, Map.of("customer", 20L));

        assertThat(getTable(appInstance).linkedDataTableIds()).isEqualTo(Map.of("customer", 20L));
    }

    @Test
    void testStandaloneAppWithoutHostReachesTheDeploymentVersionEvenWhenAnotherIsOnline() {
        long appId = appTestFixture.createApp(projectId, AppKind.STANDALONE, needs(ordersNeed(READ)));

        publish(appId, 2, needs(ordersNeed(READ, CREATE)));

        AppInstance appInstance = insertAppInstance(appId, 2, Environment.PRODUCTION, AppHostingTarget.VERCEL);

        confirmTable(appInstance, ordersNeed(READ), 7L);
        confirmTable(appInstance, ordersNeed(READ, CREATE), 7L);

        putOnline(appInstance, getAppVersion(appId, 1));

        assertThat(getTable(appInstance).need()).isEqualTo(ordersNeed(READ, CREATE));
    }

    @Test
    void testStandaloneAppWithHostReachesTheDeploymentVersionWhenNothingWasEverOnline() {
        long appId = appTestFixture.createApp(projectId, AppKind.STANDALONE, needs(ordersNeed(READ)));

        publish(appId, 2, needs(ordersNeed(READ, CREATE)));

        AppInstance appInstance = createHostedAppInstance(appId, 2);

        confirmTable(appInstance, ordersNeed(READ), 7L);
        confirmTable(appInstance, ordersNeed(READ, CREATE), 7L);

        assertThat(getTable(appInstance).need()).isEqualTo(ordersNeed(READ, CREATE));
    }

    @Test
    void testStandaloneAppWithHostReachesTheOnlineVersion() {
        long appId = appTestFixture.createApp(projectId, AppKind.STANDALONE, needs(ordersNeed(READ, CREATE)));

        publish(appId, 2, needs(ordersNeed(READ)));

        AppInstance appInstance = createHostedAppInstance(appId, 2);

        confirmTable(appInstance, ordersNeed(READ, CREATE), 7L);

        putOnline(appInstance, getAppVersion(appId, 1));

        assertThat(getTable(appInstance).need()).isEqualTo(ordersNeed(READ, CREATE));
    }

    @Test
    void testRunningReleaseAddsTheReleasedVersionAndAQueuedOneDoesNot() {
        long appId = appTestFixture.createApp(projectId, AppKind.STANDALONE, needs(ordersNeed(READ, DELETE)));

        AppVersion releasedAppVersion = publish(appId, 2, needs(ordersNeed(READ, CREATE)));

        AppInstance appInstance = createHostedAppInstance(appId, 2);

        confirmTable(appInstance, ordersNeed(READ, DELETE), 7L);
        confirmTable(appInstance, ordersNeed(READ, CREATE), 7L);

        putOnline(appInstance, getAppVersion(appId, 1));

        AppDeployment release = createRelease(appInstance, releasedAppVersion, AppDeploymentStatus.QUEUED);

        assertThat(getTables(appInstance)).extracting(TableReach::need)
            .containsExactly(ordersNeed(READ, DELETE));

        appDeploymentService.updateStatus(release.getId(), AppDeploymentStatus.BUILDING, null, null);

        assertThat(getTables(appInstance)).extracting(TableReach::need)
            .containsExactly(ordersNeed(READ, DELETE), ordersNeed(READ, CREATE));

        appDeploymentService.updateStatus(release.getId(), AppDeploymentStatus.READY, null, null);
        appInstanceService.updateCurrentAppDeployment(appInstance.getId(), release.getId());

        assertThat(getTables(appInstance)).extracting(TableReach::need)
            .containsExactly(ordersNeed(READ, CREATE));
    }

    @Test
    void testPreviewReachesTheAcceptedNeedsWithItsChoices() {
        long appId = appTestFixture.createApp(projectId, AppKind.STANDALONE, needs(ordersNeed(READ)));

        AppInstance preview = createPreview(appId);

        confirmTable(preview, ordersNeed(READ), 7L);

        appService.updateNeeds(appId, needs(ordersNeed(READ, CREATE, DELETE)));

        confirmTable(preview, ordersNeed(READ, CREATE, DELETE), 8L);

        assertThat(getTables(preview)).extracting(TableReach::need, TableReach::dataTableId)
            .containsExactly(tuple(ordersNeed(READ), 7L));
    }

    @Test
    void testPreviewOfAnAppThatWasNeverPublishedReachesItsChosenTable() {
        long appId = createUnpublishedApp(AppKind.BYTECHEF, needs(ordersNeed(READ)));

        AppInstance preview = createPreview(appId);

        confirmTable(preview, ordersNeed(READ), 7L);

        assertThat(appVersionService.hasAppVersions(appId)).isFalse();
        assertThat(getTable(preview).dataTableId()).isEqualTo(7L);
    }

    @Test
    void testPreviewWorkflowOfTheSameProjectRunsInTheRememberedDevelopmentDeployment() {
        WorkflowNeed workflowNeed = new WorkflowNeed(getProjectUuid(), WORKFLOW_UUID, null, null);

        long appId = createUnpublishedApp(
            AppKind.BYTECHEF, new AppNeeds(Map.of("refund", workflowNeed), Map.of(), Map.of(), Map.of()));

        AppInstance preview = createPreview(appId);

        appWorkflowService.confirm(preview.getId(), "refund", workflowNeed, null);

        assertThat(getWorkflow(preview).projectDeploymentId()).isNull();

        long projectDeploymentId = AppTestFixture.insertProjectDeployment(
            jdbcTemplate, projectId, Environment.DEVELOPMENT, "Development", 1);

        appInstanceService.updateWorkflowProjectDeploymentId(preview.getId(), projectDeploymentId);

        assertThat(getWorkflow(preview).projectDeploymentId()).isEqualTo(projectDeploymentId);
    }

    @Test
    void testPreviewOfASuspendedAppIsDisabled() {
        long appId = createUnpublishedApp(AppKind.STANDALONE, needs(ordersNeed(READ)));

        AppInstance preview = createPreview(appId);

        TenantContext.runWithTenantId(TENANT_ID, () -> appService.updateStatus(appId, AppStatus.SUSPENDED));

        assertDisabled(preview);
    }

    @Test
    void testPreviewOfAnAppRemovedFromTheDraftIsDisabled() {
        long appId = createUnpublishedApp(AppKind.STANDALONE, needs(ordersNeed(READ)));

        AppInstance preview = createPreview(appId);

        appService.removeFromDraft(appId);

        assertDisabled(preview);
    }

    @Test
    void testSwitchedOffAppIsDisabled() {
        AppInstance appInstance = createConfirmedByteChefAppInstance();

        appInstanceService.updateEnabled(appInstance.getId(), false);

        assertDisabled(appInstance);
    }

    @Test
    void testSwitchedOffDeploymentIsDisabled() {
        AppInstance appInstance = createConfirmedByteChefAppInstance();

        jdbcTemplate.update(
            "UPDATE project_deployment SET enabled = false WHERE id = ?", appInstance.getProjectDeploymentId());

        assertDisabled(appInstance);
    }

    @Test
    void testVersionWithoutTheAppIsDisabled() {
        AppInstance appInstance = createConfirmedByteChefAppInstance();

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = 9 WHERE id = ?", appInstance.getProjectDeploymentId());

        assertDisabled(appInstance);
    }

    @Test
    void testSuspendedAppIsDisabled() {
        AppInstance appInstance = createConfirmedByteChefAppInstance();

        TenantContext.runWithTenantId(
            TENANT_ID, () -> appService.updateStatus(appInstance.getAppId(), AppStatus.SUSPENDED));

        assertDisabled(appInstance);
    }

    @Test
    void testWiderConfirmationGivesOnlyWhatTheVersionNames() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(ordersNeed(READ)));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        confirmTable(appInstance, ordersNeed(READ, CREATE, UPDATE, DELETE), 7L);

        TableReach tableReach = getTable(appInstance);

        assertThat(tableReach.need()).isEqualTo(ordersNeed(READ));
        assertThat(tableReach.dataTableId()).isEqualTo(7L);
        assertThat(tableReach.allows(AppDataTableOperation.DELETE)).isFalse();
    }

    @Test
    void testNeedWithoutConfirmationGivesNothing() {
        ConnectionNeed crmNeed =
            new ConnectionNeed("salesforce", 1, List.of("createRecord"), List.of(), false, List.of());

        long appId = appTestFixture.createApp(
            projectId, AppKind.STANDALONE,
            new AppNeeds(Map.of(), Map.of(ORDERS, ordersNeed(READ)), Map.of("crm", crmNeed), Map.of()));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.VERCEL);

        confirmTable(appInstance, ordersNeed(READ), 7L);

        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        assertThat(appReach.findConnection("crm")).isEmpty();
        assertThat(appReach.findTable(ORDERS)).isPresent();
    }

    @Test
    void testConfirmingAComingVersionKeepsTheOnlineVersionOnItsOwnTable() {
        TableNeed onlineNeed = ordersNeed(READ);
        TableNeed comingNeed = new TableNeed(
            "orders_v2", Map.of("title", ColumnType.STRING, "total", ColumnType.NUMBER),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null, List.of("title", "total"),
            Map.of());

        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(onlineNeed));

        publish(appId, 2, needs(comingNeed));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        confirmTable(appInstance, onlineNeed, 7L);
        confirmTable(appInstance, comingNeed, 8L);

        TableReach onlineTableReach = getTable(appInstance);

        assertThat(onlineTableReach.dataTableId()).isEqualTo(7L);
        assertThat(onlineTableReach.need()).isEqualTo(onlineNeed);

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = 2 WHERE id = ?", appInstance.getProjectDeploymentId());

        TableReach comingTableReach = getTable(appInstance);

        assertThat(comingTableReach.dataTableId()).isEqualTo(8L);
        assertThat(comingTableReach.need()).isEqualTo(comingNeed);
    }

    @Test
    void testComingWiderNeedOnAnotherTableUnderTheSameNameLeavesTheOnlineVersionOnItsTable() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(ordersNeed(READ)));

        publish(appId, 2, needs(ordersNeed(READ, CREATE)));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        confirmTable(appInstance, ordersNeed(READ), 7L);
        confirmTable(appInstance, ordersNeed(READ, CREATE), 8L);

        assertThat(getTables(appInstance)).extracting(TableReach::need, TableReach::dataTableId)
            .containsExactly(tuple(ordersNeed(READ), 7L));

        moveDeployment(appInstance, 2);

        assertThat(getTables(appInstance)).extracting(TableReach::need, TableReach::dataTableId)
            .containsExactly(tuple(ordersNeed(READ, CREATE), 8L));
    }

    @Test
    void testNarrowedVersionKeepsItsTableWhenAWiderComingVersionIsConfirmedOnAnotherTable() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(ordersNeed(READ, CREATE)));

        publish(appId, 2, needs(ordersNeed(READ)));
        publish(appId, 3, needs(ordersNeed(READ, CREATE, DELETE)));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        confirmTable(appInstance, ordersNeed(READ, CREATE), 7L);

        moveDeployment(appInstance, 2);

        assertThat(getTable(appInstance).dataTableId()).isEqualTo(7L);

        confirmTable(appInstance, ordersNeed(READ), 7L);
        confirmTable(appInstance, ordersNeed(READ, CREATE, DELETE), 8L);

        assertThat(getTables(appInstance)).extracting(TableReach::need, TableReach::dataTableId)
            .containsExactly(tuple(ordersNeed(READ), 7L));

        moveDeployment(appInstance, 3);

        assertThat(getTables(appInstance)).extracting(TableReach::need, TableReach::dataTableId)
            .containsExactly(tuple(ordersNeed(READ, CREATE, DELETE), 8L));
    }

    @Test
    void testNarrowedVersionKeepsItsConnectionWhenAWiderComingVersionIsConfirmedOnAnotherConnection() {
        long appId = appTestFixture.createApp(
            projectId, AppKind.STANDALONE, crmNeeds("createRecord", "updateRecord"));

        publish(appId, 2, crmNeeds("createRecord"));
        publish(appId, 3, crmNeeds("createRecord", "deleteRecord", "updateRecord"));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.VERCEL);

        long onlineConnectionId = insertConnection();
        long comingConnectionId = insertConnection();

        appConnectionService.confirm(
            appInstance.getId(), CRM, crmNeed("createRecord", "updateRecord"), onlineConnectionId);

        moveDeployment(appInstance, 2);

        appConnectionService.confirm(appInstance.getId(), CRM, crmNeed("createRecord"), onlineConnectionId);
        appConnectionService.confirm(
            appInstance.getId(), CRM, crmNeed("createRecord", "deleteRecord", "updateRecord"), comingConnectionId);

        assertThat(getConnection(appInstance)).extracting(ConnectionReach::need, ConnectionReach::connectionId)
            .containsExactly(crmNeed("createRecord"), onlineConnectionId);

        moveDeployment(appInstance, 3);

        assertThat(getConnection(appInstance)).extracting(ConnectionReach::need, ConnectionReach::connectionId)
            .containsExactly(crmNeed("createRecord", "deleteRecord", "updateRecord"), comingConnectionId);
    }

    @Test
    void testWiderRowsThatDisagreeGiveNoTable() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(ordersNeed(READ)));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        confirmTable(appInstance, ordersNeed(READ, CREATE), 7L);
        confirmTable(appInstance, ordersNeed(READ, DELETE), 8L);

        assertThat(getTables(appInstance)).isEmpty();

        confirmTable(appInstance, ordersNeed(READ, DELETE), 7L);

        assertThat(getTables(appInstance)).extracting(TableReach::dataTableId)
            .containsExactly(7L);
    }

    @Test
    void testSameProjectWorkflowRunsInTheDeploymentOfTheApp() {
        WorkflowNeed workflowNeed = new WorkflowNeed(getProjectUuid(), WORKFLOW_UUID, null, null);

        long appId = appTestFixture.createApp(
            projectId, AppKind.BYTECHEF, new AppNeeds(Map.of("refund", workflowNeed), Map.of(), Map.of(), Map.of()));

        publish(appId, 2, new AppNeeds(Map.of("refund", workflowNeed), Map.of(), Map.of(), Map.of()));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        appWorkflowService.confirm(appInstance.getId(), "refund", workflowNeed, null);

        assertThat(getWorkflow(appInstance).projectDeploymentId()).isEqualTo(appInstance.getProjectDeploymentId());

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = 2 WHERE id = ?", appInstance.getProjectDeploymentId());

        assertThat(getWorkflow(appInstance).projectDeploymentId()).isEqualTo(appInstance.getProjectDeploymentId());
    }

    @Test
    void testAgentOfTheProjectRunsInTheDeploymentOfTheApp() {
        AgentNeed agentNeed = newAgentNeed(getProjectUuid(), WORKFLOW_UUID);

        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, agentNeeds(agentNeed));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        long appAgentId = appAgentService.confirm(appInstance.getId(), HELPER, agentNeed, null)
            .getId();

        assertThat(getAgents(appInstance)).containsExactly(
            new AgentReach(appAgentId, HELPER, agentNeed, appInstance.getProjectDeploymentId()));
    }

    @Test
    void testAgentOfTheProjectRunsInTheRememberedDeploymentOfThePreview() {
        AgentNeed agentNeed = newAgentNeed(getProjectUuid(), WORKFLOW_UUID);

        long appId = createUnpublishedApp(AppKind.STANDALONE, agentNeeds(agentNeed));

        AppInstance preview = createPreview(appId);

        appAgentService.confirm(preview.getId(), HELPER, agentNeed, null);

        assertThat(getAgents(preview)).extracting(AgentReach::projectDeploymentId)
            .containsExactly((Long) null);

        long projectDeploymentId = AppTestFixture.insertProjectDeployment(
            jdbcTemplate, projectId, Environment.DEVELOPMENT, "Development", 1);

        appInstanceService.updateWorkflowProjectDeploymentId(preview.getId(), projectDeploymentId);

        assertThat(getAgents(preview)).extracting(AgentReach::projectDeploymentId)
            .containsExactly(projectDeploymentId);
    }

    @Test
    void testAgentOfAnotherProjectRunsInTheConfirmedDeployment() {
        AgentNeed agentNeed = newAgentNeed(UUID.randomUUID(), WORKFLOW_UUID);

        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, agentNeeds(agentNeed));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        appAgentService.confirm(appInstance.getId(), HELPER, agentNeed, 44L);

        assertThat(getAgents(appInstance)).extracting(AgentReach::projectDeploymentId)
            .containsExactly(44L);
    }

    @Test
    void testUnconfirmedAgentIsNotInTheReach() {
        AgentNeed agentNeed = newAgentNeed(getProjectUuid(), WORKFLOW_UUID);

        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, agentNeeds(agentNeed));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        appAgentService.confirm(
            appInstance.getId(), HELPER, newAgentNeed(getProjectUuid(), OTHER_WORKFLOW_UUID), null);
        appAgentService.confirm(appInstance.getId(), "other", agentNeed, null);

        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        assertThat(appReach.getAgents()).isEmpty();
        assertThat(appReach.getAgents(HELPER)).isEmpty();
        assertThat(appReach.findAgent(HELPER)).isEmpty();
    }

    @Test
    void testAgentIsNotInTheWorkflowsOfTheReach() {
        AgentNeed agentNeed = newAgentNeed(getProjectUuid(), WORKFLOW_UUID);

        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, agentNeeds(agentNeed));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        appAgentService.confirm(appInstance.getId(), HELPER, agentNeed, null);

        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        assertThat(appReach.findAgent(HELPER)).isPresent();
        assertThat(appReach.getWorkflows()).isEmpty();
    }

    @Test
    void testRunningReleaseReachesTheAgentsOfBothVersions() {
        AgentNeed agentNeed = newAgentNeed(getProjectUuid(), WORKFLOW_UUID);
        AgentNeed otherAgentNeed = newAgentNeed(getProjectUuid(), OTHER_WORKFLOW_UUID);

        long appId = appTestFixture.createApp(projectId, AppKind.STANDALONE, agentNeeds(agentNeed));

        AppVersion releasedAppVersion = publish(appId, 2, agentNeeds(otherAgentNeed));

        AppInstance appInstance = createHostedAppInstance(appId, 2);

        appAgentService.confirm(appInstance.getId(), HELPER, agentNeed, null);
        appAgentService.confirm(appInstance.getId(), HELPER, otherAgentNeed, null);

        putOnline(appInstance, getAppVersion(appId, 1));

        assertThat(getAgents(appInstance)).extracting(AgentReach::need)
            .containsExactly(agentNeed);

        createRelease(appInstance, releasedAppVersion, AppDeploymentStatus.BUILDING);

        assertThat(getAgents(appInstance)).extracting(AgentReach::need)
            .containsExactly(agentNeed, otherAgentNeed);
    }

    @Test
    void testSameKeyInTwoDeploymentsReachesTwoTables() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(ordersNeed(READ)));

        AppInstance firstAppInstance = insertAppInstance(
            appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);
        AppInstance secondAppInstance = insertAppInstance(
            appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        confirmTable(firstAppInstance, ordersNeed(READ), 7L);
        confirmTable(secondAppInstance, ordersNeed(READ), 8L);

        assertThat(getTable(firstAppInstance).dataTableId()).isEqualTo(7L);
        assertThat(getTable(secondAppInstance).dataTableId()).isEqualTo(8L);
    }

    @Test
    void testUnconfirmedAndWithdrawnApiCollectionIsNotReached() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, contactsNeeds("getContact"));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        assertThat(getApiCollections(appInstance)).isEmpty();

        appApiCollectionService.confirm(appInstance.getId(), CONTACTS, contactsNeed("getContact"), 7L);

        assertThat(getApiCollections(appInstance))
            .extracting(ApiCollectionReach::need, ApiCollectionReach::apiCollectionId)
            .containsExactly(tuple(contactsNeed("getContact"), 7L));

        appApiCollectionService.withdraw(
            appInstance.getId(), CONTACTS, AppNeedRules.hash(contactsNeed("getContact")));

        assertThat(getApiCollections(appInstance)).isEmpty();
    }

    @Test
    void testComingVersionsEndpointsAreReachedOnlyOnceItIsDeployed() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, contactsNeeds("getContact"));

        publish(appId, 2, contactsNeeds("createContact", "getContact"));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        appApiCollectionService.confirm(appInstance.getId(), CONTACTS, contactsNeed("getContact"), 7L);
        appApiCollectionService.confirm(
            appInstance.getId(), CONTACTS, contactsNeed("createContact", "getContact"), 8L);

        assertThat(getApiCollections(appInstance))
            .extracting(ApiCollectionReach::need, ApiCollectionReach::apiCollectionId)
            .containsExactly(tuple(contactsNeed("getContact"), 7L));

        moveDeployment(appInstance, 2);

        assertThat(getApiCollections(appInstance))
            .extracting(ApiCollectionReach::need, ApiCollectionReach::apiCollectionId)
            .containsExactly(tuple(contactsNeed("createContact", "getContact"), 8L));
    }

    @Test
    void testTwoDeploymentsReachTheirOwnApiCollections() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, contactsNeeds("getContact"));

        AppInstance firstAppInstance = insertAppInstance(
            appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);
        AppInstance secondAppInstance = insertAppInstance(
            appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        appApiCollectionService.confirm(firstAppInstance.getId(), CONTACTS, contactsNeed("getContact"), 7L);
        appApiCollectionService.confirm(secondAppInstance.getId(), CONTACTS, contactsNeed("getContact"), 8L);

        assertThat(getApiCollections(firstAppInstance)).extracting(ApiCollectionReach::apiCollectionId)
            .containsExactly(7L);
        assertThat(getApiCollections(secondAppInstance)).extracting(ApiCollectionReach::apiCollectionId)
            .containsExactly(8L);
    }

    @Test
    void testSwitchedOffWorkflowIsUnavailableByName() {
        WorkflowReach workflowReach = mockSameProjectWorkflow(true, false);

        assertWorkflowUnavailable(workflowReach, "Workflow 'refund' is unavailable");
    }

    @Test
    void testGoneWorkflowIsUnavailableByName() {
        WorkflowReach workflowReach = mockSameProjectWorkflow(true, true);

        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(5L, WORKFLOW_UUID)).thenReturn(Optional.empty());

        assertWorkflowUnavailable(workflowReach, "Workflow 'refund' is unavailable");
    }

    @Test
    void testWorkflowOfASwitchedOffDeploymentSaysSo() {
        WorkflowReach workflowReach = mockSameProjectWorkflow(false, true);

        assertWorkflowUnavailable(workflowReach, "Workflow 'refund' is unavailable: its deployment is switched off");
    }

    @Test
    void testPreviewWorkflowWithoutADevelopmentDeploymentSaysSo() {
        WorkflowReach workflowReach = new WorkflowReach(
            1L, "refund", new WorkflowNeed(UUID.randomUUID(), WORKFLOW_UUID, null, null), null);

        assertWorkflowUnavailable(
            workflowReach, "Workflow 'refund' is unavailable: no Development deployment of the project is chosen");
    }

    private void assertDisabled(AppInstance appInstance) {
        assertThatThrownBy(() -> appReachResolver.getReach(getAppInstance(appInstance)))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.APP_DISABLED.getErrorKey());
    }

    private void assertWorkflowUnavailable(WorkflowReach workflowReach, String message) {
        assertThatThrownBy(
            () -> appCallableWorkflowResolver.getCallableWorkflow(WORKSPACE_ID, Environment.PRODUCTION, workflowReach))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageStartingWith(message)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AppErrorType.APP_WORKFLOW_UNAVAILABLE.getErrorKey());
    }

    private void confirmTable(AppInstance appInstance, TableNeed need, long dataTableId) {
        appDataTableService.confirm(appInstance.getId(), ORDERS, need, dataTableId, Map.of());
    }

    private AppInstance insertAppInstance(
        long appId, int projectVersion, Environment environment, AppHostingTarget hostingTarget) {

        long projectDeploymentId = AppTestFixture.insertProjectDeployment(
            jdbcTemplate, projectId, environment, "Deployment " + UUID.randomUUID(), projectVersion);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnabled(true);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setOwnerUserId(AppTestFixture.USER_ID);
        appInstance.setProjectDeploymentId(projectDeploymentId);
        appInstance.setUserAuthMode(AppUserAuthMode.NONE);
        appInstance.setVisibility(ResourceVisibility.WORKSPACE);

        return appInstanceService.create(appInstance);
    }

    private AppInstance createConfirmedByteChefAppInstance() {
        long appId = appTestFixture.createApp(projectId, AppKind.BYTECHEF, needs(ordersNeed(READ)));

        AppInstance appInstance = insertAppInstance(appId, 1, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        confirmTable(appInstance, ordersNeed(READ), 7L);

        assertThat(getTable(appInstance).dataTableId()).isEqualTo(7L);

        return appInstance;
    }

    private AppInstance createHostedAppInstance(long appId, int projectVersion) {
        AppInstance appInstance = insertAppInstance(
            appId, projectVersion, Environment.PRODUCTION, AppHostingTarget.VERCEL);

        jdbcTemplate.update(
            "UPDATE app_instance SET deployment_connection_id = 99 WHERE id = ?", appInstance.getId());

        return appInstance;
    }

    private long createUnpublishedApp(AppKind kind, AppNeeds needs) {
        App app = new App();

        app.setKind(kind);
        app.setName("unpublished-" + UUID.randomUUID());
        app.setOwnerUserId(AppTestFixture.USER_ID);
        app.setProjectId(projectId);

        long appId = Objects.requireNonNull(appService.create(app)
            .getId());

        appService.updateNeeds(appId, needs);
        appService.acceptNeeds(appId);

        return appId;
    }

    private AppInstance createPreview(long appId) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnabled(true);
        appInstance.setHostingTarget(AppHostingTarget.SELF_HOSTED);
        appInstance.setOwnerUserId(AppTestFixture.USER_ID);
        appInstance.setUserAuthMode(AppUserAuthMode.NONE);
        appInstance.setVisibility(ResourceVisibility.WORKSPACE);

        return appInstanceService.create(appInstance);
    }

    private AppDeployment createRelease(AppInstance appInstance, AppVersion appVersion, AppDeploymentStatus status) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstance.getId());
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(status);

        return appDeploymentService.create(appDeployment);
    }

    private AppInstance getAppInstance(AppInstance appInstance) {
        return appInstanceService.getAppInstance(appInstance.getId());
    }

    private AppVersion getAppVersion(long appId, int projectVersion) {
        return appVersionService.fetchAppVersion(appId, projectVersion)
            .orElseThrow();
    }

    private UUID getProjectUuid() {
        String uuid = jdbcTemplate.queryForObject("SELECT uuid FROM project WHERE id = ?", String.class, projectId);

        return UUID.fromString(Objects.requireNonNull(uuid));
    }

    private TableReach getTable(AppInstance appInstance) {
        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        return appReach.findTable(ORDERS)
            .orElseThrow();
    }

    private List<TableReach> getTables(AppInstance appInstance) {
        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        return appReach.getTables(ORDERS);
    }

    private WorkflowReach getWorkflow(AppInstance appInstance) {
        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        return appReach.findWorkflow("refund")
            .orElseThrow();
    }

    private WorkflowReach mockSameProjectWorkflow(boolean deploymentEnabled, boolean workflowEnabled) {
        UUID projectUuid = UUID.randomUUID();

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setId(5L);
        projectDeployment.setEnabled(deploymentEnabled);
        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setProjectId(3L);

        Project project = new Project();

        project.setId(3L);
        project.setUuid(String.valueOf(projectUuid));
        project.setWorkspaceId(WORKSPACE_ID);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setEnabled(workflowEnabled);
        projectDeploymentWorkflow.setWorkflowId("wf-1");

        when(projectDeploymentService.fetchProjectDeployment(5L)).thenReturn(Optional.of(projectDeployment));
        when(projectService.fetchProject(3L)).thenReturn(Optional.of(project));
        when(projectOwnershipService.getOwnedProjectDeploymentIds(anyList(), any())).thenReturn(Set.of());
        when(projectOwnershipService.getOwnedProjectIds(anyList(), any())).thenReturn(Set.of());
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(5L, WORKFLOW_UUID)).thenReturn(Optional.of("wf-1"));
        when(projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(5L, "wf-1"))
            .thenReturn(Optional.of(projectDeploymentWorkflow));

        return new WorkflowReach(1L, "refund", new WorkflowNeed(projectUuid, WORKFLOW_UUID, null, null), 5L);
    }

    private static AppNeeds agentNeeds(AgentNeed agentNeed) {
        return new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(HELPER, agentNeed));
    }

    private List<AgentReach> getAgents(AppInstance appInstance) {
        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        return appReach.getAgents(HELPER);
    }

    private static AgentNeed newAgentNeed(UUID projectUuid, String workflowUuid) {
        return new AgentNeed(projectUuid, workflowUuid, "Order helper");
    }

    private static ApiCollectionNeed contactsNeed(String... endpointNames) {
        return new ApiCollectionNeed("contacts", List.of(endpointNames));
    }

    private static AppNeeds contactsNeeds(String... endpointNames) {
        return new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(CONTACTS, contactsNeed(endpointNames)));
    }

    private static AppNeeds crmNeeds(String... actionNames) {
        return new AppNeeds(Map.of(), Map.of(), Map.of(CRM, crmNeed(actionNames)), Map.of());
    }

    private static ConnectionNeed crmNeed(String... actionNames) {
        return new ConnectionNeed("salesforce", 1, List.of(actionNames), List.of(), false, List.of());
    }

    private List<ApiCollectionReach> getApiCollections(AppInstance appInstance) {
        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        return appReach.getApiCollections();
    }

    private ConnectionReach getConnection(AppInstance appInstance) {
        AppReach appReach = appReachResolver.getReach(getAppInstance(appInstance));

        List<ConnectionReach> connectionReaches = appReach.getConnections(CRM);

        assertThat(connectionReaches).hasSize(1);

        return connectionReaches.getFirst();
    }

    private long insertConnection() {
        Long id = jdbcTemplate.queryForObject(
            """
                INSERT INTO connection (
                    name, component_name, environment, connection_version, parameters, credential_status, type,
                    created_date, created_by, last_modified_date, last_modified_by, version
                ) VALUES ('crm connection', 'salesforce', 2, 1, '{}', 0, 0, now(), 'test', now(), 'test', 0)
                RETURNING id
                """,
            Long.class);

        long connectionId = Objects.requireNonNull(id);

        connectionIds.add(connectionId);

        return connectionId;
    }

    private void moveDeployment(AppInstance appInstance, int projectVersion) {
        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?", projectVersion,
            appInstance.getProjectDeploymentId());
    }

    private static AppNeeds needs(TableNeed tableNeed) {
        return new AppNeeds(Map.of(), Map.of(ORDERS, tableNeed), Map.of(), Map.of());
    }

    private static TableNeed linkedOrdersNeed(String... linkedColumnNames) {
        Map<String, ColumnType> linkedColumns = new HashMap<>();

        for (String linkedColumnName : linkedColumnNames) {
            linkedColumns.put(linkedColumnName, ColumnType.STRING);
        }

        return new TableNeed(
            ORDERS, Map.of("customer", ColumnType.LINK), Set.of(READ), null, List.of(), Map.of(),
            Map.of("customer", new LinkNeed("customers", linkedColumns, "name")));
    }

    private static TableNeed ordersNeed(AppDataTableOperation... operations) {
        return new TableNeed(
            ORDERS, Map.of("title", ColumnType.STRING), Set.of(operations), null, List.of("title"), Map.of());
    }

    private AppVersion publish(long appId, int projectVersion, AppNeeds needs) {
        return appTestFixture.publish(appId, needs, projectVersion);
    }

    private void putOnline(AppInstance appInstance, AppVersion appVersion) {
        AppDeployment appDeployment = createRelease(appInstance, appVersion, AppDeploymentStatus.READY);

        appInstanceService.updateCurrentAppDeployment(appInstance.getId(), appDeployment.getId());
    }

}
