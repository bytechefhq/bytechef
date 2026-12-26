/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.assertErrorType;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.listener.ProjectDeleteEventListener;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.ownership.ProjectOwnerContributor;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppCategoryDTO;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppService.SourceAcceptance;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@SpringBootTest(
    classes = AppFacadeIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class AppFacadeIntTest {

    private static final String CONNECTED_USER_PROJECT = "connected-user-project";
    private static final Instant PAST = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppFileStorage appFileStorage;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @TestBean
    private ProjectOwnerContributor embeddedConnectedUserProjectOwnerContributor;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    @Qualifier("laterProjectDeleteEventListener")
    private ProjectDeleteEventListener laterProjectDeleteEventListener;

    @MockitoBean
    private PermissionService permissionService;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserService userService;

    private long projectId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        User user = new User();

        user.setId(1L);

        when(userService.getCurrentUser()).thenReturn(user);
        when(permissionService.getMyWorkspaceScopes(anyLong())).thenReturn(Set.of("APP_VIEW"));
        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);
        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), anyString(), any())).thenReturn(true);
        when(permissionService.hasWorkspaceScope(anyLong(), anyString(), any())).thenReturn(true);
        when(permissionService.hasWorkspaceScopeInEveryEnvironment(anyLong(), anyString())).thenReturn(true);

        workspaceId = createWorkspace();
        projectId = createProject("Billing");
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute("TRUNCATE TABLE app, project, workspace CASCADE");

        reset(appFileStorage, laterProjectDeleteEventListener);
    }

    @Test
    void testCreateAppInProject() {
        AppDTO createdApp = appFacade.createApp(
            projectId, "crm", "Customers", AppKind.STANDALONE, new AppCategoryDTO(null, "Sales"), true);

        assertThat(appFacade.getProjectApps(projectId)).singleElement()
            .satisfies(app -> {
                assertThat(app.id()).isEqualTo(createdApp.id());
                assertThat(app.uuid()).isNotBlank();
                assertThat(app.name()).isEqualTo("crm");
                assertThat(app.description()).isEqualTo("Customers");
                assertThat(app.kind()).isEqualTo(AppKind.STANDALONE);
                assertThat(app.projectId()).isEqualTo(projectId);
                assertThat(app.workspaceId()).isEqualTo(workspaceId);
                assertThat(app.categoryId()).isNotNull();
                assertThat(app.portalDiscoverable()).isTrue();
                assertThat(app.instances()).isEmpty();
            });
        assertThat(appFacade.getApps(workspaceId)).extracting(AppDTO::id)
            .containsExactly(createdApp.id());
        assertThat(createdApp.workspaceId()).isEqualTo(workspaceId);
    }

    @Test
    void testSameNameInTwoProjects() {
        long otherProjectId = createProject("Support");

        createApp(projectId, "crm");
        createApp(otherProjectId, "crm");

        assertThat(appFacade.getProjectApps(projectId)).hasSize(1);
        assertThat(appFacade.getProjectApps(otherProjectId)).hasSize(1);
        assertThat(appFacade.getApps(workspaceId)).extracting(AppDTO::projectId)
            .containsExactlyInAnyOrder(projectId, otherProjectId);
    }

    @Test
    void testSameNameInOneProjectIsRefused() {
        createApp(projectId, "crm");

        assertErrorType(
            () -> createApp(projectId, "crm"), AppErrorType.APP_NAME_ALREADY_EXISTS);

        assertThat(appFacade.getProjectApps(projectId)).hasSize(1);
    }

    @Test
    void testCreateAppInFeatureOwnedProjectIsRefused() {
        long connectedUserProjectId = createProject(CONNECTED_USER_PROJECT);

        assertErrorType(
            () -> createApp(connectedUserProjectId, "crm"), AppErrorType.APP_PROJECT_NOT_SUPPORTED);

        assertThat(appService.getAllProjectApps(connectedUserProjectId)).isEmpty();
    }

    @Test
    void testDeleteProjectDeletesItsApps() {
        long otherProjectId = createProject("Support");

        long appId = createApp(projectId, "crm");
        long removedAppId = createApp(projectId, "old");
        long otherAppId = createApp(otherProjectId, "crm");

        FileEntry sourceFile = new FileEntry("app.jsx", "base64:///app_sources/app.jsx");
        FileEntry removedSourceFile = new FileEntry("old.jsx", "base64:///app_sources/old.jsx");

        createAppVersion(appId, sourceFile);
        insertAppInstance(appId);
        createAppVersion(removedAppId, removedSourceFile);

        appFacade.deleteApp(removedAppId);

        projectFacade.deleteProject(projectId);

        assertThat(projectService.fetchProject(projectId)).isEmpty();
        assertThat(appService.getAllProjectApps(projectId)).isEmpty();
        assertThat(appInstanceService.getAppInstances(appId)).isEmpty();
        assertThat(appService.fetchApp(otherAppId)).isPresent();

        verify(appFileStorage).deleteSource(sourceFile);
        verify(appFileStorage).deleteSource(removedSourceFile);
    }

    @Test
    void testFailedProjectDeletionKeepsTheAppWithItsFiles() {
        long appId = createApp(projectId, "crm");

        FileEntry icon = new FileEntry("icon.png", "base64:///app_icons/icon.png");

        appService.updateIcon(appId, icon);

        FileEntry acceptedSourceFile = new FileEntry("accepted.jsx", "base64:///app_sources/accepted.jsx");

        appService.acceptSource(
            appId, acceptedSourceFile, "a".repeat(64), "b".repeat(64), SourceAcceptance.REVIEWED);

        createAppVersion(appId, new FileEntry("app.jsx", "base64:///app_sources/app.jsx"));
        insertAppInstance(appId);

        doAnswer(invocation -> {
            assertThat(appService.getAllProjectApps(projectId)).isEmpty();

            throw new IllegalStateException("later step");
        }).when(laterProjectDeleteEventListener)
            .onBeforeDeleteProject(projectId);

        assertThatThrownBy(() -> projectFacade.deleteProject(projectId)).isInstanceOf(IllegalStateException.class)
            .hasMessage("later step");

        verify(appFileStorage, never()).deleteIcon(any());
        verify(appFileStorage, never()).deleteSource(any());

        AppDTO app = appFacade.getApp(appId);

        assertThat(app.hasIcon()).isTrue();
        assertThat(app.name()).isEqualTo("crm");
        assertThat(appInstanceService.getAppInstances(appId)).hasSize(2);
        assertThat(appVersionService.hasAppVersions(appId)).isTrue();

        doNothing().when(laterProjectDeleteEventListener)
            .onBeforeDeleteProject(projectId);

        projectFacade.deleteProject(projectId);

        verify(appFileStorage).deleteIcon(icon);
        verify(appFileStorage).deleteSource(acceptedSourceFile);
    }

    @Test
    void testRemovedAppLeavesTheListAndFreesItsName() {
        long removedAppId = createApp(projectId, "crm");

        createAppVersion(removedAppId, null);
        insertAppInstance(removedAppId);

        appFacade.deleteApp(removedAppId);

        assertThat(appFacade.getProjectApps(projectId)).isEmpty();
        assertThat(appFacade.getApps(workspaceId)).isEmpty();
        assertThat(appInstanceService.getAppInstances(removedAppId)).hasSize(2);

        App removedApp = appService.getApp(removedAppId);

        assertThat(removedApp.isInDraft()).isFalse();

        assertErrorType(() -> appFacade.getApp(removedAppId), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> appFacade.getAppIcon(removedAppId), AppErrorType.APP_NOT_FOUND);

        AppDTO suspendedApp = appFacade.updateAppStatus(removedAppId, AppStatus.SUSPENDED);

        assertThat(suspendedApp.status()).isEqualTo(AppStatus.SUSPENDED);

        long successorAppId = createApp(projectId, "crm");

        assertThat(appFacade.getProjectApps(projectId)).extracting(AppDTO::id)
            .containsExactly(successorAppId);
    }

    @Test
    void testDeletingAnAppWithoutVersionsDeletesItWithItsPreview() {
        long appId = createApp(projectId, "crm");

        assertThat(appInstanceService.fetchPreview(appId)).isPresent();

        appFacade.deleteApp(appId);

        assertThat(appService.fetchApp(appId)).isEmpty();
        assertThat(appInstanceService.getAppInstances(appId)).isEmpty();
    }

    @Test
    void testDeletingAnAppThatADeploymentStillHasOnlyRemovesIt() {
        long appId = createApp(projectId, "crm");

        insertAppInstance(appId);

        appFacade.deleteApp(appId);

        App removedApp = appService.getApp(appId);

        assertThat(removedApp.isInDraft()).isFalse();
        assertThat(appInstanceService.getAppInstances(appId)).hasSize(2);
    }

    @Test
    void testAddRenameRemoveMoveTheProjectDate() {
        ageProject();

        long appId = createApp(projectId, "crm");

        App createdApp = appService.getApp(appId);

        assertThat(getProjectLastModifiedDate()).isEqualTo(createdApp.getCreatedDate())
            .isAfter(PAST);

        ageProject();

        appFacade.updateApp(appId, "customers", "Renamed", new AppCategoryDTO(null, "Sales"), true);

        App renamedApp = appService.getApp(appId);

        assertThat(getProjectLastModifiedDate()).isEqualTo(renamedApp.getLastModifiedDate())
            .isAfter(PAST);

        ageProject();

        appFacade.deleteApp(appId);

        assertThat(getProjectLastModifiedDate()).isAfter(PAST);
    }

    @Test
    void testEditKeepsTheProjectDate() {
        long appId = createApp(projectId, "crm");

        ageProject();

        appFacade.updateApp(appId, null, "Changed", new AppCategoryDTO(null, "Sales"), true);
        appFacade.updateApp(appId, "crm", null, null, null);

        assertThat(getProjectLastModifiedDate()).isEqualTo(PAST);
    }

    private void ageProject() {
        projectService.updateLastModified(projectId, "admin@localhost.com", PAST);

        assertThat(getProjectLastModifiedDate()).isEqualTo(PAST);
    }

    private long createApp(long appProjectId, String name) {
        AppDTO app = appFacade.createApp(appProjectId, name, null, AppKind.STANDALONE, null, false);

        return app.id();
    }

    private void insertAppInstance(long appId) {
        App app = appService.getApp(appId);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setName("Production");
        projectDeployment.setProjectId(app.getProjectId());
        projectDeployment.setProjectVersion(1);

        ProjectDeployment createdProjectDeployment = projectDeploymentService.create(projectDeployment);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setHostingTarget(AppHostingTarget.VERCEL);
        appInstance.setOwnerUserId(1L);
        appInstance.setProjectDeploymentId(createdProjectDeployment.getId());

        appInstanceService.create(appInstance);
    }

    private void createAppVersion(long appId, FileEntry sourceFile) {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setNeeds(AppNeeds.empty());
        appVersion.setProjectVersion(1);

        if (sourceFile != null) {
            appVersion.setRuntimeMajorVersion(1);
            appVersion.setSourceFile(sourceFile);
            appVersion.setSourceHash("hash");
        }

        appVersionService.create(appVersion);
    }

    private long createProject(String name) {
        Project project = new Project();

        project.setName(name);
        project.setWorkspaceId(workspaceId);

        Project createdProject = projectService.create(project);

        return Objects.requireNonNull(createdProject.getId());
    }

    private long createWorkspace() {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(createdWorkspaceId);
    }

    private Instant getProjectLastModifiedDate() {
        Project project = projectService.getProject(projectId);

        return project.getLastModifiedDate();
    }

    static ProjectOwnerContributor embeddedConnectedUserProjectOwnerContributor() {
        return ProjectOwnerContributor.of(
            ProjectOwner.EMBEDDED_CONNECTED_USER_PROJECT,
            "%1$s IN (SELECT owned.id FROM project owned WHERE owned.name = '" + CONNECTED_USER_PROJECT + "')");
    }
}
