/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRIVATE_APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRIVATE_PROJECT;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.TENANT_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.TWO_WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_A;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.assertErrorType;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.newAppInstance;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.userId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.PortalAppDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.security.AppInstanceInvocationLogAccess;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceUsageService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.ee.platform.external.invocation.log.security.ViewableAppInstances;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppAuthorizationTestConfiguration.class, properties = "bytechef.edition=ee")
class AppProjectAccessIntTest {

    private static final long SHARED_APP_INSTANCE = 50L;

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @Autowired
    private AppDraftFacade appDraftFacade;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppConfirmedNeedsFacade appConfirmedNeedsFacade;

    @Autowired
    private AppInstanceFacade appInstanceFacade;

    @Autowired
    private AppPreviewFacade appPreviewFacade;

    @Autowired
    private AppInstanceInvocationLogAccess appInstanceInvocationLogAccess;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppInstanceUsageService appInstanceUsageService;

    @Autowired
    private AppPortalFacade appPortalFacade;

    @Autowired
    private AppService appService;

    @Autowired
    private AppSharingFacade appSharingFacade;

    @Autowired
    private AssetFileToolChangeGuard assetFileToolChangeGuard;

    @Autowired
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @Autowired
    private ConnectionService connectionService;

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
    private WorkspaceFacade workspaceFacade;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @Autowired
    private WorkspaceUserService workspaceUserService;

    @BeforeEach
    void beforeEach() {
        AppAuthorizationFixture.stubTenant(
            appInstanceService, appService, connectionService, projectRepository, projectService, userService,
            workspaceConnectionRepository, workspaceUserRepository);
        AppAuthorizationFixture.stubMembership(workspaceUserService);
        AppAuthorizationFixture.stubGrants(resourceGrantService);

        AppInstance sharedAppInstance = newAppInstance(SHARED_APP_INSTANCE, PRIVATE_APP, WORKSPACE_A, WORKSPACE_ADMIN);

        sharedAppInstance.setUrl("https://crm.example.com");

        App privateApp = appService.getApp(PRIVATE_APP);

        privateApp.setPortalDiscoverable(true);

        when(appInstanceService.fetchAppInstance(SHARED_APP_INSTANCE)).thenReturn(Optional.of(sharedAppInstance));
        when(appInstanceService.getAppInstance(SHARED_APP_INSTANCE)).thenReturn(sharedAppInstance);
        when(appInstanceService.getAppInstances(PRIVATE_APP)).thenReturn(List.of(sharedAppInstance));
        when(appInstanceService.getWorkspaceAppInstances(WORKSPACE_A, Environment.PRODUCTION))
            .thenReturn(List.of(sharedAppInstance));
        when(appService.getApps(WORKSPACE_A)).thenReturn(List.of(privateApp));
        when(appService.getProjectApps(PRIVATE_PROJECT)).thenReturn(List.of(privateApp));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testPrivateProjectHidesItsApps() {
        authenticate(TWO_WORKSPACE_ADMIN);

        List<ThrowingCallable> appCalls = List.of(
            () -> appFacade.getApp(PRIVATE_APP), () -> appFacade.getAppIcon(PRIVATE_APP),
            () -> appFacade.updateApp(PRIVATE_APP, "renamed", null, null, null),
            () -> appFacade.updateAppTags(PRIVATE_APP, List.of()), () -> appFacade.deleteApp(PRIVATE_APP),
            () -> byteChefAppSourceFacade.setDraft(PRIVATE_APP, 1L),
            () -> byteChefAppSourceFacade.getDraftDiff(PRIVATE_APP), () -> appDraftFacade.getDraft(PRIVATE_APP),
            () -> appDraftFacade.updateNeeds(PRIVATE_APP, AppNeeds.empty()),
            () -> appDraftFacade.accept(PRIVATE_APP, "hash", "hash", "hash"),
            () -> appDraftFacade.updateNeeds(PRIVATE_APP, AppNeeds.empty(), "hash"),
            () -> appDraftFacade.discardProposal(PRIVATE_APP, "hash"),
            () -> appDraftFacade.setCommit(PRIVATE_APP, "main", "a".repeat(40)),
            () -> appPreviewFacade.getPreview(PRIVATE_APP), () -> appPreviewFacade.rotateKey(PRIVATE_APP),
            () -> appPreviewFacade.setChoices(PRIVATE_APP, AppNeedChoices.empty(), null),
            () -> appPreviewFacade.updateUserAuth(PRIVATE_APP, AppUserAuthMode.NONE));

        for (ThrowingCallable appCall : appCalls) {
            assertErrorType(appCall, AppErrorType.APP_NOT_FOUND);
        }

        List<ThrowingCallable> appInstanceCalls = List.of(
            () -> appInstanceFacade.getAppInstance(SHARED_APP_INSTANCE),
            () -> appInstanceFacade.requireAppInstanceInEnvironment(SHARED_APP_INSTANCE, Environment.PRODUCTION),
            () -> appInstanceFacade.updateAppInstance(SHARED_APP_INSTANCE, null, null),
            () -> appInstanceFacade.enableAppInstance(SHARED_APP_INSTANCE, false),
            () -> appConfirmedNeedsFacade.getConfirmedNeeds(SHARED_APP_INSTANCE),
            () -> appConfirmedNeedsFacade.getMissingNeeds(SHARED_APP_INSTANCE, 1),
            () -> appConfirmedNeedsFacade.confirm(SHARED_APP_INSTANCE, 1, AppNeedChoices.empty()),
            () -> appConfirmedNeedsFacade.withdraw(SHARED_APP_INSTANCE, "table", "orders", "need-hash"),
            () -> appInstanceFacade.deleteAppInstance(SHARED_APP_INSTANCE),
            () -> appInstanceFacade.rotateSecretKey(SHARED_APP_INSTANCE),
            () -> appInstanceFacade.getBindings(SHARED_APP_INSTANCE),
            () -> appDeploymentFacade.getDeployments(SHARED_APP_INSTANCE, 10),
            () -> appSharingFacade.getAppInstanceGrants(WORKSPACE_A, SHARED_APP_INSTANCE),
            () -> appSharingFacade.grantAppInstanceAccess(WORKSPACE_A, SHARED_APP_INSTANCE, userId(VIEWER)),
            () -> appSharingFacade.setAppInstanceVisibility(
                WORKSPACE_A, SHARED_APP_INSTANCE, ResourceVisibility.PRIVATE));

        for (ThrowingCallable appInstanceCall : appInstanceCalls) {
            assertErrorType(appInstanceCall, AppErrorType.APP_INSTANCE_NOT_FOUND);
        }

        assertErrorType(() -> appFacade.getProjectApps(PRIVATE_PROJECT), AppErrorType.APP_PROJECT_NOT_FOUND);
        assertErrorType(() -> appFacade.getProjectApps(999L), AppErrorType.APP_PROJECT_NOT_FOUND);
        assertErrorType(
            () -> appFacade.createApp(PRIVATE_PROJECT, "crm", null, AppKind.STANDALONE, null, false),
            AppErrorType.APP_PROJECT_NOT_FOUND);
        assertThat(appFacade.getApps(WORKSPACE_A)).isEmpty();
        assertThat(getViewableAppInstances()).isEqualTo(ViewableAppInstances.only(Set.of()));

        verify(appInstanceService, never()).rotateSecretKey(anyLong());
        verify(appInstanceService, never()).updateVisibility(anyLong(), any());
        verify(appService, never()).create(any());
        verify(appService, never()).delete(anyLong());
    }

    @Test
    void testAssetFileToolsNameTheAppOnlyToThoseWhoCanSeeIt() {
        when(appService.fetchSourceAppId(5L)).thenReturn(Optional.of(PRIVATE_APP));

        authenticate(TWO_WORKSPACE_ADMIN);

        assertThat(assetFileToolChangeGuard.fetchRefusal(5L))
            .hasValue("Asset file 5 is the source of an app, and this tool never changes it.");

        authenticate(WORKSPACE_ADMIN);

        assertThat(assetFileToolChangeGuard.fetchRefusal(5L)
            .orElseThrow()).contains("saveAppSource over MCP, with appId " + PRIVATE_APP);
    }

    @Test
    void testPrivateProjectShowsItsAppsToThoseWhoCanSeeIt() {
        resourceGrantService.grant("Project", PRIVATE_PROJECT, userId(TWO_WORKSPACE_ADMIN));

        for (String login : List.of(WORKSPACE_ADMIN, TWO_WORKSPACE_ADMIN, TENANT_ADMIN)) {
            authenticate(login);

            assertThat(appFacade.getApp(PRIVATE_APP)
                .id()).isEqualTo(PRIVATE_APP);
            assertThat(appFacade.getApps(WORKSPACE_A)).extracting(AppDTO::id)
                .containsExactly(PRIVATE_APP);
            assertThat(appFacade.getProjectApps(PRIVATE_PROJECT)).extracting(AppDTO::id)
                .containsExactly(PRIVATE_APP);
            assertThat(appInstanceFacade.getAppInstance(SHARED_APP_INSTANCE)
                .id()).isEqualTo(SHARED_APP_INSTANCE);
        }

        authenticate(TWO_WORKSPACE_ADMIN);

        assertThat(getViewableAppInstances()).isEqualTo(ViewableAppInstances.only(Set.of(SHARED_APP_INSTANCE)));
    }

    @Test
    void testPortalUserWithoutProjectAccessKeepsTheApp() {
        User user = new User();

        user.setId(userId(VIEWER));
        user.setLogin(VIEWER);

        Workspace workspace = new Workspace();

        workspace.setId(WORKSPACE_A);
        workspace.setName("Workspace A");

        when(userService.getCurrentUser()).thenReturn(user);
        when(workspaceFacade.getUserWorkspaces(userId(VIEWER))).thenReturn(List.of(workspace));

        authenticate(VIEWER);

        assertThat(appPortalFacade.getPortalApps(Environment.PRODUCTION)).extracting(PortalAppDTO::id)
            .containsExactly(PRIVATE_APP);

        appPortalFacade.recordAppLaunch(SHARED_APP_INSTANCE);

        verify(appInstanceUsageService).recordLaunch(eq(userId(VIEWER)), eq(SHARED_APP_INSTANCE));

        assertErrorType(() -> appFacade.getApp(PRIVATE_APP), AppErrorType.APP_NOT_FOUND);
    }

    private ViewableAppInstances getViewableAppInstances() {
        return appInstanceInvocationLogAccess.getViewableAppInstances(WORKSPACE_A, Environment.PRODUCTION.ordinal());
    }
}
