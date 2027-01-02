/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.DEVELOPMENT_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRIVATE_APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRODUCTION_ONLY_VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRODUCTION_VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PROJECT;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.TENANT_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_A;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.assertErrorType;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticateAnonymously;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.newApp;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.user.service.UserService;
import java.io.ByteArrayInputStream;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Runs the {@code @PreAuthorize} guards on {@link AppFacadeImpl} through real Spring method security, the production
 * expression root and permission evaluator, the EE {@code PermissionServiceImpl} and the production App and Connection
 * resolvers (see {@link AppAuthorizationTestConfiguration}). Only who is calling and which workspace rows exist are
 * stubbed ({@link AppAuthorizationFixture}).
 *
 * <p>
 * Every denial is paired with an allowance on the same guard, so no assertion here can pass because the context denies
 * everything; and every refused mutation also checks that the facade body never ran.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppAuthorizationTestConfiguration.class, properties = "bytechef.edition=ee")
class AppFacadeAuthorizationIntTest {

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppFileStorage appFileStorage;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @BeforeEach
    void beforeEach() {
        AppAuthorizationFixture.stubTenant(
            appInstanceService, appService, connectionService, projectRepository, projectService, userService,
            workspaceConnectionRepository, workspaceUserRepository);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    class AppView {

        @Test
        void testViewerCanGetAppCategories() {
            authenticate(VIEWER);

            assertThat(appFacade.getAppCategories(WORKSPACE_A)).isEmpty();

            verify(appService).getApps(WORKSPACE_A);
        }

        @Test
        void testOutsiderIsDeniedGetAppCategories() {
            authenticate(OUTSIDER);

            assertThatThrownBy(() -> appFacade.getAppCategories(WORKSPACE_A))
                .isInstanceOf(AccessDeniedException.class);

            verify(appService, never()).getApps(anyLong());
        }

        @Test
        void testViewerCanGetApp() {
            authenticate(VIEWER);

            assertThat(appFacade.getApp(APP)
                .id()).isEqualTo(APP);
        }

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetApp() {
            authenticate(OUTSIDER);

            assertErrorType(() -> appFacade.getApp(APP), AppErrorType.APP_NOT_FOUND);

            verify(appService, never()).getApp(anyLong());
        }

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetApps() {
            authenticate(OUTSIDER);

            assertThatThrownBy(() -> appFacade.getApps(WORKSPACE_A))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testViewerCanGetProjectApps() {
            authenticate(VIEWER);

            when(appService.getProjectApps(PROJECT)).thenReturn(List.of(newApp(APP)));

            assertThat(appFacade.getProjectApps(PROJECT)).extracting(AppDTO::id)
                .containsExactly(APP);
        }

        @Test
        void testViewerCanGetApps() {
            authenticate(VIEWER);

            assertThat(appFacade.getApps(WORKSPACE_A)).isEmpty();

            verify(appService).getApps(WORKSPACE_A);
            verify(appInstanceService, never()).getAppInstancesByAppIds(any());
        }

        @Test
        void testViewerIsDeniedAColleaguesPrivateApp() {
            authenticate(VIEWER);

            assertErrorType(() -> appFacade.getApp(PRIVATE_APP), AppErrorType.APP_NOT_FOUND);
        }

        @Test
        void testCreatorCanGetTheirPrivateApp() {
            authenticate(WORKSPACE_ADMIN);

            assertThat(appFacade.getApp(PRIVATE_APP)
                .id()).isEqualTo(PRIVATE_APP);
        }

        @Test
        void testUnknownAppIsDenied() {
            authenticate(WORKSPACE_ADMIN);

            assertErrorType(() -> appFacade.getApp(999L), AppErrorType.APP_NOT_FOUND);
        }
    }

    @Nested
    class AppManage {

        @Test
        void testViewerIsDeniedDeleteApp() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appFacade.deleteApp(APP)).isInstanceOf(AccessDeniedException.class);

            verify(appService, never()).delete(anyLong());
        }

        @Test
        void testWorkspaceAdminCanDeleteApp() {
            authenticate(WORKSPACE_ADMIN);

            appFacade.deleteApp(APP);

            verify(appService).removeFromDraft(APP);
        }

        @Test
        void testTenantAdminWithoutMembershipCanDeleteApp() {
            authenticate(TENANT_ADMIN);

            appFacade.deleteApp(APP);

            verify(appService).removeFromDraft(APP);
        }

        @Test
        void testViewerIsDeniedUpdateAppStatus() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appFacade.updateAppStatus(APP, AppStatus.SUSPENDED))
                .isInstanceOf(AccessDeniedException.class);

            verify(appService, never()).updateStatus(anyLong(), any());
        }

        @Test
        void testAdminInDevelopmentRemovesAnAppWhateverItsRoleInProduction() {
            authenticate(PRODUCTION_VIEWER);

            appFacade.deleteApp(APP);

            verify(appService).removeFromDraft(APP);
            verify(appService, never()).delete(anyLong());
        }

        @Test
        void testAdminInDevelopmentButViewerInProductionIsDeniedUpdateAppStatus() {
            authenticate(PRODUCTION_VIEWER);

            assertThatThrownBy(() -> appFacade.updateAppStatus(APP, AppStatus.SUSPENDED))
                .isInstanceOf(AccessDeniedException.class);

            verify(appService, never()).updateStatus(anyLong(), any());

            authenticate(WORKSPACE_ADMIN);

            when(appService.updateStatus(APP, AppStatus.SUSPENDED))
                .thenReturn(newApp(APP));

            appFacade.updateAppStatus(APP, AppStatus.SUSPENDED);

            verify(appService).updateStatus(APP, AppStatus.SUSPENDED);
        }

        @Test
        void testWorkspaceAdminCanUpdateAppStatus() {
            authenticate(WORKSPACE_ADMIN);

            App app = newApp(APP);

            app.setStatus(AppStatus.SUSPENDED);

            when(appService.updateStatus(APP, AppStatus.SUSPENDED)).thenReturn(app);

            assertThat(appFacade.updateAppStatus(APP, AppStatus.SUSPENDED)
                .status()).isEqualTo(AppStatus.SUSPENDED);
        }

        @Test
        void testViewerIsDeniedUpdateApp() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appFacade.updateApp(APP, "renamed", null, null, true))
                .isInstanceOf(AccessDeniedException.class);

            verify(appService, never()).update(anyLong(), any(), any());
        }

        @ParameterizedTest
        @ValueSource(strings = {
            VIEWER, EDITOR, PRODUCTION_ONLY_VIEWER
        })
        void testChangesNeedAppManageInDevelopment(String login) {
            authenticate(login);

            for (ThrowingCallable change : getChanges()) {
                assertThatThrownBy(change).isInstanceOf(AccessDeniedException.class);
            }

            verify(appService, never()).create(any());
            verify(appService, never()).delete(anyLong());
            verify(appService, never()).updateIcon(anyLong(), any());
            verify(appService, never()).update(anyLong(), any(), any());
            verify(appService, never()).updateTags(anyLong(), any());
        }

        @ParameterizedTest
        @ValueSource(strings = {
            DEVELOPMENT_ADMIN, PRODUCTION_VIEWER, TENANT_ADMIN, WORKSPACE_ADMIN
        })
        void testAppManageInDevelopmentAloneMayChangeTheApp(String login) throws Throwable {
            authenticate(login);

            when(appInstanceService.getAppInstances(APP)).thenReturn(List.of());
            when(appService.create(any())).thenReturn(newApp(APP));
            when(appService.update(APP, "renamed", null)).thenReturn(newApp(APP));
            when(appService.updateTags(anyLong(), any())).thenReturn(newApp(APP));

            for (ThrowingCallable change : getChanges()) {
                change.call();
            }

            verify(appService).create(any());
            verify(appService).delete(APP);
            verify(appService).update(APP, "renamed", null);
        }

        private List<ThrowingCallable> getChanges() {
            return List.of(
                () -> appFacade.createApp(PROJECT, "crm", null, AppKind.STANDALONE, null, true),
                () -> appFacade.updateApp(APP, "renamed", null, null, null),
                () -> appFacade.updateAppTags(APP, List.of()), () -> appFacade.deleteAppIcon(APP),
                () -> appFacade.deleteApp(APP));
        }

        @Test
        void testOutsiderCannotCreateAnAppInAProjectOfAnotherWorkspace() {
            authenticate(OUTSIDER);

            assertErrorType(
                () -> appFacade.createApp(PROJECT, "crm", null, AppKind.STANDALONE, null, true),
                AppErrorType.APP_PROJECT_NOT_FOUND);

            verify(appService, never()).create(any());
        }

        @Test
        void testOutsiderIsDeniedUpdateApp() {
            authenticate(OUTSIDER);

            assertErrorType(
                () -> appFacade.updateApp(APP, "renamed", null, null, true), AppErrorType.APP_NOT_FOUND);

            verify(appService, never()).update(anyLong(), any(), any());
        }

        @Test
        void testWorkspaceAdminCanPublishAnAppToThePortal() {
            authenticate(WORKSPACE_ADMIN);

            App app = newApp(APP);

            when(appService.update(APP, null, null)).thenReturn(app);
            when(appService.updatePortalDiscoverable(APP, true)).thenReturn(app);

            appFacade.updateApp(APP, null, null, null, true);

            verify(appService).updatePortalDiscoverable(APP, true);
        }

        @Test
        void testWorkspaceAdminCanGetAppCategories() {
            authenticate(WORKSPACE_ADMIN);

            assertThat(appFacade.getAppCategories(WORKSPACE_A)).isEmpty();

            verify(appService).getApps(WORKSPACE_A);
        }
    }

    @Nested
    class AppIcon {

        private static final byte[] PNG = {
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A
        };

        @Test
        void testViewerIsDeniedUpdateAppIcon() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appFacade.updateAppIcon(APP, new ByteArrayInputStream(PNG)))
                .isInstanceOf(AccessDeniedException.class);

            verify(appFileStorage, never()).storeIcon(any(), any());
            verify(appService, never()).updateIcon(anyLong(), any());
        }

        @Test
        void testOutsiderIsDeniedUpdateAppIcon() {
            authenticate(OUTSIDER);

            assertErrorType(
                () -> appFacade.updateAppIcon(APP, new ByteArrayInputStream(PNG)), AppErrorType.APP_NOT_FOUND);

            verify(appFileStorage, never()).storeIcon(any(), any());
        }

        @Test
        void testWorkspaceAdminCanUpdateAppIcon() {
            authenticate(WORKSPACE_ADMIN);

            FileEntry icon = new FileEntry("icon.png", "base64:///app_icons/icon.png");

            when(appFileStorage.storeIcon("icon.png", PNG)).thenReturn(icon);

            appFacade.updateAppIcon(APP, new ByteArrayInputStream(PNG));

            verify(appService).updateIcon(APP, icon);
        }

        @Test
        void testViewerIsDeniedDeleteAppIcon() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appFacade.deleteAppIcon(APP)).isInstanceOf(AccessDeniedException.class);

            verify(appService, never()).getApp(anyLong());
        }

        @Test
        void testWorkspaceAdminCanDeleteAppIcon() {
            authenticate(WORKSPACE_ADMIN);

            appFacade.deleteAppIcon(APP);

            verify(appService).getApp(APP);
        }

        @Test
        void testViewerCanGetAppIcon() {
            authenticate(VIEWER);

            assertThat(appFacade.getAppIcon(APP)).isEmpty();

            verify(appService).getApp(APP);
        }

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetAppIcon() {
            authenticate(OUTSIDER);

            assertErrorType(() -> appFacade.getAppIcon(APP), AppErrorType.APP_NOT_FOUND);

            verify(appService, never()).getApp(anyLong());
        }

        @Test
        void testViewerIsDeniedTheIconOfAColleaguesPrivateApp() {
            authenticate(VIEWER);

            assertErrorType(() -> appFacade.getAppIcon(PRIVATE_APP), AppErrorType.APP_NOT_FOUND);

            verify(appService, never()).getApp(anyLong());
        }
    }

    @Nested
    class ConnectionView {

        @Test
        void testViewerCanGetConnections() {
            authenticate(VIEWER);

            assertThat(appFacade.getConnections(WORKSPACE_A, Environment.PRODUCTION, null)).isEmpty();
        }

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetConnections() {
            authenticate(OUTSIDER);

            assertThatThrownBy(() -> appFacade.getConnections(WORKSPACE_A, Environment.PRODUCTION, null))
                .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    class Authenticated {

        @Test
        void testAnonymousIsDeniedGetComponentOperations() {
            authenticateAnonymously();

            assertThatThrownBy(() -> appFacade.getComponentOperations("slack", 1))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testAnyAuthenticatedUserCanGetComponentOperations() {
            authenticate(OUTSIDER);

            assertThat(appFacade.getComponentOperations("slack", 1)
                .actionNames()).isEmpty();
        }
    }
}
