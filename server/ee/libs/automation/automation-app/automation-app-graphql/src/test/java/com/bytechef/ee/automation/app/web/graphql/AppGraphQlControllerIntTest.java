/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PROJECT;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_A;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.newApp;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.newAppInstance;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.stubTenant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppNeedFillings;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AppGraphQlTestConfiguration.class, properties = "bytechef.edition=ee")
class AppGraphQlControllerIntTest {

    private static final List<Object> NOT_FOUND_ERROR_KEYS = List.of(
        AppErrorType.APP_NOT_FOUND.getErrorKey(), AppErrorType.APP_INSTANCE_NOT_FOUND.getErrorKey(),
        AppErrorType.APP_PROJECT_NOT_FOUND.getErrorKey());

    private static final long PROJECT_DEPLOYMENT = 1L;

    private static final String DEPLOYMENT_FIELDS =
        "currentDeployment { id current appVersion { projectVersion } } deployments(limit: 1) { id current }";

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppNeedFillings appNeedFillings;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ExecutionGraphQlServiceTester graphQlTester;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ResourceGrantService resourceGrantService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @BeforeEach
    void beforeEach() {
        stubTenant(
            appInstanceService, appService, connectionService, projectRepository, projectService, userService,
            workspaceConnectionRepository, workspaceUserRepository);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setId(PROJECT_DEPLOYMENT);
        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setProjectId(PROJECT);
        projectDeployment.setProjectVersion(1);

        Project project = projectService.getProject(PROJECT);

        when(projectDeploymentService.fetchProjectDeployment(PROJECT_DEPLOYMENT))
            .thenReturn(Optional.of(projectDeployment));
        when(projectDeploymentService.getProjectDeployment(PROJECT_DEPLOYMENT)).thenReturn(projectDeployment);
        when(projectDeploymentRepository.findById(PROJECT_DEPLOYMENT)).thenReturn(Optional.of(projectDeployment));
        when(projectRepository.findByProjectDeploymentId(PROJECT_DEPLOYMENT)).thenReturn(Optional.of(project));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testProjectAppsListsTheAppsOfTheProject() {
        App app = appService.getApp(APP);

        when(appService.getProjectApps(PROJECT)).thenReturn(List.of(app));

        execute(VIEWER, "query { projectApps(projectId: \"40\") { id name kind } }")
            .path("projectApps[*].id")
            .entityList(Long.class)
            .containsExactly(APP);

        assertNotFound(OUTSIDER, "query { projectApps(projectId: \"40\") { id } }");
    }

    @Test
    void testProjectAppsLoadsInAFixedNumberOfCallsWhateverTheNumberOfApps() {
        authenticate(VIEWER);

        int oneAppCalls = countProjectAppsCalls(1);
        int threeAppsCalls = countProjectAppsCalls(3);

        assertThat(threeAppsCalls).isEqualTo(oneAppCalls);
    }

    @Test
    void testAppShowsOneApp() {
        execute(VIEWER, "query { app(id: \"10\") { id name } }")
            .path("app.name")
            .entity(String.class)
            .isEqualTo("app-10");

        assertNotFound(OUTSIDER, "query { app(id: \"10\") { id } }");
    }

    @Test
    void testAppDraftNeedsAppManage() {
        assertAllowed(WORKSPACE_ADMIN, "query { appDraft(appId: \"10\") { appId } }");
        assertRefused(EDITOR, "query { appDraft(appId: \"10\") { appId } }");
    }

    @Test
    void testAppVersionsListsTheVersionsOfTheApp() {
        when(appVersionService.getAppVersions(APP)).thenReturn(List.of(newAppVersion(71L, 2), newAppVersion(70L, 1)));

        execute(VIEWER, "query { appVersions(appId: \"10\") { id projectVersion gitCommitSha } }")
            .path("appVersions[*].projectVersion")
            .entityList(Integer.class)
            .containsExactly(2, 1);

        assertNotFound(OUTSIDER, "query { appVersions(appId: \"10\") { id } }");
    }

    @Test
    void testAppVersionsNamesTheWorkflowsAVersionNeeds() {
        UUID projectUuid = UUID.fromString("5f1c0c3e-58a4-4b57-9f0e-1d6f0f9f3b11");

        AppVersion appVersion = newAppVersion(71L, 2);

        appVersion.setNeeds(
            new AppNeeds(
                Map.of("approve", new WorkflowNeed(projectUuid, "approve-workflow", null, null)), Map.of(), Map.of(),
                Map.of()));

        when(appVersionService.getAppVersions(APP)).thenReturn(List.of(appVersion));

        execute(VIEWER, "query { appVersions(appId: \"10\") { neededWorkflows { projectUuid workflowUuid } } }")
            .path("appVersions[0].neededWorkflows[0].projectUuid")
            .entity(String.class)
            .isEqualTo(projectUuid.toString())
            .path("appVersions[0].neededWorkflows[0].workflowUuid")
            .entity(String.class)
            .isEqualTo("approve-workflow");
    }

    @Test
    void testAppVersionsNamesTheTablesAVersionNeedsToWhoeverMaySeeTheVersion() {
        AppVersion appVersion = newAppVersion(71L, 2);

        appVersion.setNeeds(
            new AppNeeds(
                Map.of(),
                Map.of(
                    "requests",
                    new TableNeed(
                        "requests", Map.of("owner_id", ColumnType.STRING), Set.of(AppDataTableOperation.READ),
                        "owner_id", List.of(), Map.of())),
                Map.of(), Map.of()));

        when(appVersionService.getAppVersions(APP)).thenReturn(List.of(appVersion));

        String document = "query { appVersions(appId: \"10\") { neededTables { key ownerColumn callerIdColumns } } }";

        execute(VIEWER, document)
            .path("appVersions[0].neededTables[0].key")
            .entity(String.class)
            .isEqualTo("requests")
            .path("appVersions[0].neededTables[0].ownerColumn")
            .entity(String.class)
            .isEqualTo("owner_id")
            .path("appVersions[0].neededTables[0].callerIdColumns")
            .entityList(String.class)
            .hasSize(0);

        assertNotFound(OUTSIDER, document);
    }

    @Test
    void testProjectDeploymentAppsListsTheAppsOfTheDeployment() {
        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        when(appInstanceService.getProjectDeploymentAppInstances(PROJECT_DEPLOYMENT)).thenReturn(List.of(appInstance));

        execute(VIEWER, "query { projectDeploymentApps(projectDeploymentId: \"1\") { id enabled app { id } } }")
            .path("projectDeploymentApps[*].id")
            .entityList(Long.class)
            .containsExactly(APP_INSTANCE);

        assertNotFound(OUTSIDER, "query { projectDeploymentApps(projectDeploymentId: \"1\") { id } }");
    }

    @Test
    void testProjectDeploymentAppsLoadsInAFixedNumberOfCallsWhateverTheNumberOfApps() {
        authenticate(VIEWER);

        int oneAppCalls = countProjectDeploymentAppsCalls(1);
        int threeAppsCalls = countProjectDeploymentAppsCalls(3);

        assertThat(threeAppsCalls).isEqualTo(oneAppCalls);
    }

    @Test
    void testAppMissingNeedsListsWhatTheVersionStillNeeds() {
        AppVersion appVersion = newAppVersion(70L, 1);

        appVersion.setNeeds(new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of()));

        when(appVersionService.fetchAppVersion(APP, 1)).thenReturn(Optional.of(appVersion));
        when(appNeedFillings.getMissingNeedDTOs(any(), any())).thenReturn(
            List.of(
                new MissingNeedDTO(
                    "connection", "chat", "need-hash", Map.of("componentName", "slack"), "connection chat",
                    null)));

        String document =
            "query { appMissingNeeds(appInstanceId: \"30\", projectVersion: 1) { kind key needHash need label } }";

        GraphQlTester.Response response = execute(VIEWER, document);

        response.path("appMissingNeeds[0].kind")
            .entity(String.class)
            .isEqualTo("CONNECTION");
        response.path("appMissingNeeds[0].label")
            .entity(String.class)
            .isEqualTo("connection chat");
        response.path("appMissingNeeds[0].need.componentName")
            .entity(String.class)
            .isEqualTo("slack");
        response.path("appMissingNeeds[0].needHash")
            .entity(String.class)
            .isEqualTo("need-hash");

        assertNotFound(OUTSIDER, document);
    }

    @Test
    void testAppMissingNeedsNamesTheLinkColumnThatPointsElsewhere() {
        AppVersion appVersion = newAppVersion(70L, 1);

        when(appVersionService.fetchAppVersion(APP, 1)).thenReturn(Optional.of(appVersion));
        when(appNeedFillings.getMissingNeedDTOs(any(), any())).thenReturn(
            List.of(
                new MissingNeedDTO(
                    "table", "orders", "need-hash", Map.of("tableName", "orders"), "table orders", "customer")));

        execute(VIEWER, "query { appMissingNeeds(appInstanceId: \"30\", projectVersion: 1) { linkColumn } }")
            .path("appMissingNeeds[0].linkColumn")
            .entity(String.class)
            .isEqualTo("customer");
    }

    @Test
    void testAppDraftShowsTheLinksOfATableNeed() {
        App app = appService.getApp(APP);

        app.setNeeds(
            new AppNeeds(
                Map.of(),
                Map.of(
                    "orders",
                    new TableNeed(
                        "orders", Map.of("customer", ColumnType.LINK), Set.of(AppDataTableOperation.READ), null,
                        List.of(), Map.of(),
                        Map.of(
                            "customer",
                            new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")))),
                Map.of(), Map.of()));

        GraphQlTester.Response response = execute(
            WORKSPACE_ADMIN,
            "query { appDraft(appId: \"10\") { needs { tables { links { column tableName columns { name type } " +
                "labelColumn } } } } }");

        response.path("appDraft.needs.tables[0].links[0].column")
            .entity(String.class)
            .isEqualTo("customer");
        response.path("appDraft.needs.tables[0].links[0].tableName")
            .entity(String.class)
            .isEqualTo("customers");
        response.path("appDraft.needs.tables[0].links[0].columns[0].name")
            .entity(String.class)
            .isEqualTo("name");
        response.path("appDraft.needs.tables[0].links[0].labelColumn")
            .entity(String.class)
            .isEqualTo("name");
    }

    @Test
    void testUpdateAppNeedsAcceptsLinks() {
        String document =
            """
                mutation {
                    updateAppNeeds(appId: "10", needs: {workflows: [], connections: [], apiCollections: [], agents: [], tables: [{
                        key: "orders", tableName: "orders", columns: [{name: "customer", type: LINK}], operations: [READ],
                        writableColumns: [], serverSetValues: [], links: [{
                            column: "customer", tableName: "customers", columns: [{name: "name", type: STRING}],
                            labelColumn: "name"
                        }]
                    }]}) {
                        appId
                    }
                }
                """;

        App app = appService.getApp(APP);

        app.setKind(AppKind.BYTECHEF);

        ArgumentCaptor<AppNeeds> needsCaptor = ArgumentCaptor.forClass(AppNeeds.class);

        when(appService.updateNeeds(eq(APP), needsCaptor.capture())).thenReturn(app);
        when(appService.acceptNeeds(APP)).thenReturn(app);

        execute(WORKSPACE_ADMIN, document)
            .errors()
            .verify();

        AppNeeds needs = needsCaptor.getValue();

        TableNeed tableNeed = needs.tables()
            .get("orders");

        assertThat(tableNeed.links())
            .containsExactly(
                Map.entry("customer", new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")));
    }

    @Test
    void testProjectAppPublishReviewNeedsProjectPublish() {
        when(appService.getProjectApps(PROJECT)).thenReturn(List.of());

        execute(WORKSPACE_ADMIN, "query { projectAppPublishReview(projectId: \"40\") { appId state contentKey } }")
            .path("projectAppPublishReview")
            .entityList(Object.class)
            .hasSize(0);

        assertRefused(
            VIEWER, "query { projectAppPublishReview(projectId: \"40\") { appId } }");
    }

    @Test
    void testAppsLeavingDraftCountNeedsWorkflowEdit() {
        String document = "query { appsLeavingDraftCount(projectId: \"40\", projectVersion: 1) }";

        when(appService.getProjectApps(PROJECT)).thenReturn(List.of());

        execute(EDITOR, document).path("appsLeavingDraftCount")
            .entity(Integer.class)
            .isEqualTo(0);

        assertRefused(VIEWER, document);
        assertRefused(OUTSIDER, document);
    }

    @Test
    void testAppReleasesListsTheReleasesWithTheirCommit() {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setId(90L);
        appDeployment.setAppInstanceId(APP_INSTANCE);
        appDeployment.setAppVersionId(70L);
        appDeployment.setCreatedBy(WORKSPACE_ADMIN);
        appDeployment.setCreatedDate(Instant.parse("2026-01-01T00:00:00Z"));
        appDeployment.setGitCommitSha("abc123");
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(AppDeploymentStatus.FAILED);

        when(appDeploymentService.getAppDeployments(APP_INSTANCE, 50)).thenReturn(List.of(appDeployment));
        when(appVersionService.getAppVersionsByIds(any())).thenReturn(List.of(newAppVersion(70L, 1)));

        execute(VIEWER, "query { appReleases(appInstanceId: \"30\") { id status gitCommitSha } }")
            .path("appReleases[0].gitCommitSha")
            .entity(String.class)
            .isEqualTo("abc123");

        assertNotFound(OUTSIDER, "query { appReleases(appInstanceId: \"30\") { id } }");
    }

    @Test
    void testAppPreviewNeedsAppManage() {
        assertAllowed(WORKSPACE_ADMIN, "query { appPreview(appId: \"10\") { missingNeeds } }");
        assertRefused(EDITOR, "query { appPreview(appId: \"10\") { missingNeeds } }");
    }

    @Test
    void testAppConfirmedNeedsListsTheConfirmedNeeds() {
        assertAllowed(VIEWER, "query { appConfirmedNeeds(appInstanceId: \"30\") { appInstanceId } }");
        assertNotFound(OUTSIDER, "query { appConfirmedNeeds(appInstanceId: \"30\") { appInstanceId } }");
    }

    @Test
    void testCreateAppNeedsAppManage() {
        String document = """
            mutation { createApp(projectId: "40", input: {name: "Orders", kind: STANDALONE}) { id } }
            """;

        assertRefused(EDITOR, document);

        verify(appService, never()).create(any());

        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testUpdateAppNeedsAppManage() {
        String document = "mutation { updateApp(id: \"10\", input: {description: \"Orders\"}) { id } }";

        assertRefused(EDITOR, document);
        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testDeleteAppNeedsAppManage() {
        assertRefused(EDITOR, "mutation { deleteApp(id: \"10\") }");
        assertAllowed(WORKSPACE_ADMIN, "mutation { deleteApp(id: \"10\") }");
    }

    @Test
    void testUpdateAppNeedsNeedsAppManage() {
        String document = """
            mutation {
                updateAppNeeds(appId: "10", needs: {
                    workflows: [], tables: [], connections: [], apiCollections: [], agents: []}) {
                    appId
                }
            }
            """;

        assertRefused(EDITOR, document);
        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testAcceptAppDraftNeedsAppManage() {
        String document = "mutation { acceptAppDraft(appId: \"10\", needsSha256: \"abc\") { appId } }";

        assertRefused(EDITOR, document);
        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testSetAppCommitNeedsAppDeploy() {
        String document = """
            mutation { setAppCommit(appId: "10", gitRef: "main", gitCommitSha: "abc123") { gitCommitSha } }
            """;

        assertRefused(VIEWER, document);
        assertAllowed(EDITOR, document);
    }

    @Test
    void testConfirmAppNeedsNeedsAppManage() {
        String document = """
            mutation {
                confirmAppNeeds(
                    appInstanceId: "30", projectVersion: 1,
                    choices: {tables: [{key: "orders", id: "5"}], connections: [], projectDeployments: [],
                        apiCollections: []}) {
                    appInstanceId
                }
            }
            """;

        assertRefused(EDITOR, document);
        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testWithdrawAppNeedNeedsAppManage() {
        String document = """
            mutation {
                withdrawAppNeed(appInstanceId: "30", kind: TABLE, key: "orders", needHash: "need-hash") {
                    appInstanceId
                }
            }
            """;

        assertRefused(EDITOR, document);
        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testUpdateAppInstanceNeedsAppManage() {
        String document =
            "mutation { updateAppInstance(id: \"30\", input: {url: \"https://crm.example.com\"}) { id } }";

        assertRefused(EDITOR, document);
        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testEnableAppInstanceNeedsAppDeploy() {
        String document = "mutation { enableAppInstance(id: \"30\", enable: false) { id } }";

        assertRefused(VIEWER, document);

        verify(appInstanceService, never()).updateEnabled(anyLong(), anyBoolean());

        assertAllowed(EDITOR, document);
    }

    @Test
    void testRotateAppInstanceSecretKeyNeedsAppManage() {
        String document = "mutation { rotateAppInstanceSecretKey(id: \"30\") { secretKey } }";

        assertRefused(EDITOR, document);

        verify(appInstanceService, never()).rotateSecretKey(anyLong());

        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testRetryAppReleaseNeedsAppDeploy() {
        String document = "mutation { retryAppRelease(appInstanceId: \"30\") { id } }";

        assertRefused(VIEWER, document);
        assertAllowed(EDITOR, document);
    }

    @Test
    void testCancelAppReleaseNeedsAppDeploy() {
        String document = "mutation { cancelAppRelease(appInstanceId: \"30\", appReleaseId: \"90\") { id } }";

        assertRefused(VIEWER, document);
        assertAllowed(EDITOR, document);
    }

    @Test
    void testSetAppPreviewChoicesNeedsAppManage() {
        String document = """
            mutation {
                setAppPreviewChoices(
                    appId: "10",
                    choices: {tables: [], connections: [], projectDeployments: [], apiCollections: []}) {
                    missingNeeds
                }
            }
            """;

        assertRefused(EDITOR, document);
        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testRotateAppPreviewKeyNeedsAppManage() {
        assertRefused(EDITOR, "mutation { rotateAppPreviewKey(appId: \"10\") { secretKey } }");
        assertAllowed(WORKSPACE_ADMIN, "mutation { rotateAppPreviewKey(appId: \"10\") { secretKey } }");
    }

    @Test
    void testUpdateAppPreviewUserAuthNeedsAppManage() {
        String document = "mutation { updateAppPreviewUserAuth(appId: \"10\", userAuthMode: NONE) { missingNeeds } }";

        assertRefused(EDITOR, document);
        assertAllowed(WORKSPACE_ADMIN, document);
    }

    @Test
    void testDeleteDormantAppNeedsAppManage() {
        assertRefused(EDITOR, "mutation { deleteDormantApp(appInstanceId: \"30\") }");
        assertAllowed(WORKSPACE_ADMIN, "mutation { deleteDormantApp(appInstanceId: \"30\") }");
    }

    @Test
    void testTheOperationsOfTheOldModelAreGone() {
        authenticate(WORKSPACE_ADMIN);

        Stream.of(
            "mutation { bindAppConnection(appInstanceId: \"30\", input: {bindingKey: \"crm\", connectionId: \"20\", " +
                "actionNames: [], toolNames: [], proxyEnabled: false, proxyAllowedMethods: []}) { id } }",
            "mutation { unbindAppConnection(appInstanceId: \"30\", bindingKey: \"crm\") }",
            "mutation { unbindAppDataTable(appInstanceId: \"30\", key: \"orders\") }",
            "mutation { unbindAppWorkflow(appInstanceId: \"30\", workflowKey: \"orders\") }",
            "mutation { unbindAppApiCollection(appInstanceId: \"30\", apiCollectionId: \"5\") }",
            "mutation { deleteAppInstance(id: \"30\") }",
            "mutation { cancelAppDeployment(appInstanceId: \"30\", appDeploymentId: \"90\") { id } }",
            "mutation { setAppDraftCommit(appId: \"10\", gitCommitSha: \"abc\") { gitCommitSha } }",
            "query { appDeployments(appInstanceId: \"30\") { id } }",
            "query { appInstances(appId: \"10\") { id } }")
            .forEach(document -> graphQlTester.document(document)
                .execute()
                .errors()
                .satisfy(errors -> assertThat(errors).extracting(ResponseError::getErrorType)
                    .as(document)
                    .contains(graphql.ErrorType.ValidationError)));
    }

    private void assertAllowed(String login, String document) {
        execute(login, document)
            .errors()
            .satisfy(errors -> {
                assertThat(errors).extracting(ResponseError::getErrorType)
                    .as(document)
                    .doesNotContain(ErrorType.FORBIDDEN, ErrorType.UNAUTHORIZED);
                assertThat(errors).extracting(AppGraphQlControllerIntTest::getErrorKey)
                    .as(document)
                    .doesNotContainAnyElementsOf(NOT_FOUND_ERROR_KEYS);
            });
    }

    private void assertNotFound(String login, String document) {
        execute(login, document)
            .errors()
            .satisfy(errors -> assertThat(errors).extracting(AppGraphQlControllerIntTest::getErrorKey)
                .as(document)
                .singleElement()
                .isIn(NOT_FOUND_ERROR_KEYS));
    }

    private void assertRefused(String login, String document) {
        execute(login, document)
            .errors()
            .satisfy(errors -> assertThat(errors).extracting(ResponseError::getErrorType)
                .as(document)
                .containsExactly(ErrorType.FORBIDDEN));
    }

    private int countCalls() {
        return Stream.of(
            appDeploymentService, appInstanceService, appService, appVersionService, projectDeploymentService,
            projectService, resourceGrantService)
            .mapToInt(mock -> mockingDetails(mock).getInvocations()
                .size())
            .sum();
    }

    private int countProjectAppsCalls(int appCount) {
        List<App> apps = Stream.iterate(APP, appId -> appId + 100)
            .limit(appCount)
            .map(appId -> newApp(appId))
            .toList();

        List<AppInstance> appInstances = apps.stream()
            .map(app -> newDeployedAppInstance(app.getId() + 1000, app.getId()))
            .toList();

        when(appService.getProjectApps(PROJECT)).thenReturn(apps);
        when(appInstanceService.getAppInstancesByAppIds(any())).thenReturn(appInstances);

        stubDeployments(apps, appInstances);

        clearInvocations(
            appDeploymentService, appInstanceService, appService, appVersionService, projectDeploymentService,
            projectService, resourceGrantService);

        graphQlTester
            .document(
                "query { projectApps(projectId: \"40\") { id name instances { id name " + DEPLOYMENT_FIELDS + " } } }")
            .execute()
            .path("projectApps")
            .entityList(Object.class)
            .hasSize(appCount);

        return countCalls();
    }

    private int countProjectDeploymentAppsCalls(int appCount) {
        List<App> apps = Stream.iterate(APP, appId -> appId + 100)
            .limit(appCount)
            .map(appId -> newApp(appId))
            .toList();

        List<AppInstance> appInstances = apps.stream()
            .map(app -> newDeployedAppInstance(app.getId() + 1000, app.getId()))
            .toList();

        when(appInstanceService.getProjectDeploymentAppInstances(PROJECT_DEPLOYMENT)).thenReturn(appInstances);

        stubDeployments(apps, appInstances);

        clearInvocations(
            appDeploymentService, appInstanceService, appService, appVersionService, projectDeploymentService,
            projectService, resourceGrantService);

        graphQlTester
            .document(
                "query { projectDeploymentApps(projectDeploymentId: \"1\") { id name enabled app { id name } " +
                    DEPLOYMENT_FIELDS + " } }")
            .execute()
            .path("projectDeploymentApps")
            .entityList(Object.class)
            .hasSize(appCount);

        return countCalls();
    }

    private static @Nullable Object getErrorKey(ResponseError responseError) {
        Map<String, Object> extensions = responseError.getExtensions();

        return extensions.get("errorKey");
    }

    private GraphQlTester.Response execute(String login, String document) {
        authenticate(login);

        return graphQlTester.document(document)
            .execute();
    }

    private static AppDeployment newAppDeployment(long id, long appInstanceId) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setId(id);
        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(70L);
        appDeployment.setCreatedBy(WORKSPACE_ADMIN);
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        return appDeployment;
    }

    private static AppInstance newDeployedAppInstance(long id, long appId) {
        AppInstance appInstance = newAppInstance(id, appId, WORKSPACE_A, WORKSPACE_ADMIN);

        appInstance.setCurrentAppDeploymentId(id + 5000);

        return appInstance;
    }

    private void stubDeployments(List<App> apps, List<AppInstance> appInstances) {
        doAnswer(invocation -> {
            Collection<Long> appIds = invocation.getArgument(0);

            return apps.stream()
                .filter(app -> appIds.contains(app.getId()))
                .toList();
        }).when(appService)
            .getAppsByIds(any());
        doAnswer(invocation -> {
            Collection<Long> appInstanceIds = invocation.getArgument(0);

            return appInstances.stream()
                .filter(appInstance -> appInstanceIds.contains(appInstance.getId()))
                .toList();
        }).when(appInstanceService)
            .getAppInstancesByIds(any());
        doAnswer(invocation -> {
            Collection<Long> appDeploymentIds = invocation.getArgument(0);

            return appInstances.stream()
                .filter(appInstance -> appDeploymentIds.contains(appInstance.getCurrentAppDeploymentId()))
                .map(appInstance -> newAppDeployment(
                    Objects.requireNonNull(appInstance.getCurrentAppDeploymentId()), appInstance.getId()))
                .toList();
        }).when(appDeploymentService)
            .getAppDeployments(anyCollection());
        doAnswer(invocation -> {
            Collection<Long> appInstanceIds = invocation.getArgument(0);

            return appInstances.stream()
                .filter(appInstance -> appInstanceIds.contains(appInstance.getId()))
                .map(appInstance -> newAppDeployment(
                    Objects.requireNonNull(appInstance.getCurrentAppDeploymentId()), appInstance.getId()))
                .toList();
        }).when(appDeploymentService)
            .getLatestAppDeployments(anyCollection(), anyInt());
        when(appVersionService.getAppVersionsByIds(any())).thenReturn(List.of(newAppVersion(70L, 1)));
    }

    private static AppVersion newAppVersion(long id, int projectVersion) {
        AppVersion appVersion = new AppVersion();

        appVersion.setId(id);
        appVersion.setAppId(APP);
        appVersion.setCreatedBy(WORKSPACE_ADMIN);
        appVersion.setCreatedDate(Instant.parse("2026-01-01T00:00:00Z"));
        appVersion.setGitCommitSha("abc123");
        appVersion.setNeeds(new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of()));
        appVersion.setProjectVersion(projectVersion);

        return appVersion;
    }
}
