/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.CONNECTION_A;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.DEVELOPMENT_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.FOREIGN_APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRIVATE_APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRODUCTION_VIEWER;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Runs the {@code @PreAuthorize} guards on {@link AppInstanceFacadeImpl} through real Spring method security, the
 * production expression root and permission evaluator, the EE {@code PermissionServiceImpl} and the production
 * AppInstance, App and Connection resolvers (see {@link AppAuthorizationTestConfiguration}). An instance is authorized
 * against its own workspace and environment, so {@link AppAuthorizationFixture#FOREIGN_APP_INSTANCE}, which lives in
 * workspace B, is managed by B's admins and not by the admins of its app's workspace A.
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
class AppInstanceFacadeAuthorizationIntTest {

    @Autowired
    private AppConnectionService appConnectionService;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppInstanceFacade appInstanceFacade;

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
    class SwitchOnAndOff {

        @Test
        void testAnEditorMaySwitchAnAppOffAndAViewerMayNot() {
            when(appInstanceService.updateEnabled(APP_INSTANCE, false))
                .thenReturn(newAppInstance(APP_INSTANCE, APP, WORKSPACE_A, WORKSPACE_ADMIN));

            authenticate(VIEWER);

            assertThatThrownBy(() -> appInstanceFacade.enableAppInstance(APP_INSTANCE, false))
                .isInstanceOf(AccessDeniedException.class);

            verify(appInstanceService, never()).updateEnabled(anyLong(), anyBoolean());

            authenticate(EDITOR);

            appInstanceFacade.enableAppInstance(APP_INSTANCE, false);

            verify(appInstanceService).updateEnabled(APP_INSTANCE, false);
        }

        @Test
        void testAppDeployIsCheckedInTheEnvironmentOfTheDeployment() {
            authenticate(PRODUCTION_VIEWER);

            assertThatThrownBy(() -> appInstanceFacade.enableAppInstance(APP_INSTANCE, false))
                .isInstanceOf(AccessDeniedException.class);

            verify(appInstanceService, never()).updateEnabled(anyLong(), anyBoolean());
        }

        @Test
        void testAdminOfAnotherWorkspaceIsRefused() {
            authenticate(OUTSIDER);

            assertErrorType(
                () -> appInstanceFacade.enableAppInstance(APP_INSTANCE, false), AppErrorType.APP_INSTANCE_NOT_FOUND);

            verify(appInstanceService, never()).updateEnabled(anyLong(), anyBoolean());
        }
    }

    @Nested
    class AppInstanceView {

        @Test
        void testViewerCanGetAppInstanceAndBindings() {
            authenticate(VIEWER);

            assertThat(appInstanceFacade.getAppInstance(APP_INSTANCE)
                .id()).isEqualTo(APP_INSTANCE);
            assertThat(appInstanceFacade.getBindings(APP_INSTANCE)).isEmpty();

            verify(appConnectionService).getBindings(APP_INSTANCE);
        }

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetBindings() {
            authenticate(OUTSIDER);

            assertErrorType(
                () -> appInstanceFacade.getBindings(APP_INSTANCE), AppErrorType.APP_INSTANCE_NOT_FOUND);

            verify(appConnectionService, never()).getBindings(anyLong());
        }

        @Test
        void testViewerIsDeniedAColleaguesPrivateInstance() {
            authenticate(VIEWER);

            assertErrorType(
                () -> appInstanceFacade.getAppInstance(PRIVATE_APP_INSTANCE), AppErrorType.APP_INSTANCE_NOT_FOUND);
        }

        @Test
        void testUnknownInstanceIsDenied() {
            authenticate(WORKSPACE_ADMIN);

            assertErrorType(() -> appInstanceFacade.getAppInstance(999L), AppErrorType.APP_INSTANCE_NOT_FOUND);
        }

        @Test
        void testPrivateInstanceOfAWorkspaceAppIsNotReturnedToAColleague() {
            AppInstance privateAppInstance = newAppInstance(33L, APP, WORKSPACE_A, WORKSPACE_ADMIN);

            privateAppInstance.setName("Croatia");
            privateAppInstance.setVisibility(ResourceVisibility.PRIVATE);

            stubInstancesOfApp(privateAppInstance);

            authenticate(VIEWER);

            assertThat(instanceIds(appFacade.getApp(APP))).containsExactly(APP_INSTANCE);
            assertThat(appFacade.getApps(WORKSPACE_A)).singleElement()
                .satisfies(appDTO -> assertThat(instanceIds(appDTO)).containsExactly(APP_INSTANCE));

            authenticate(WORKSPACE_ADMIN);

            assertThat(instanceIds(appFacade.getApp(APP))).containsExactly(APP_INSTANCE, 33L);
            assertThat(appFacade.getApps(WORKSPACE_A)).singleElement()
                .satisfies(appDTO -> assertThat(instanceIds(appDTO)).containsExactly(APP_INSTANCE, 33L));
        }

        @Test
        void testInstanceOfAnEnvironmentWithoutAppViewIsNotReturned() {
            AppInstance developmentAppInstance = newAppInstance(34L, APP, WORKSPACE_A, WORKSPACE_ADMIN);

            developmentAppInstance.setName("Development");
            developmentAppInstance.setEnvironment(Environment.DEVELOPMENT);

            stubInstancesOfApp(developmentAppInstance);

            authenticate(DEVELOPMENT_ADMIN);

            assertThat(instanceIds(appFacade.getApp(APP))).containsExactly(34L);
            assertThat(appFacade.getApps(WORKSPACE_A)).singleElement()
                .satisfies(appDTO -> assertThat(instanceIds(appDTO)).containsExactly(34L));

            authenticate(VIEWER);

            assertThat(instanceIds(appFacade.getApp(APP))).containsExactly(APP_INSTANCE, 34L);
        }

        private void stubInstancesOfApp(AppInstance additionalAppInstance) {
            List<AppInstance> appInstances = List.of(
                appInstanceService.getAppInstance(APP_INSTANCE), additionalAppInstance);

            when(appInstanceService.getAppInstances(APP)).thenReturn(appInstances);
            when(appInstanceService.getAppInstancesByAppIds(List.of(APP))).thenReturn(appInstances);
            App app = appService.getApp(APP);

            when(appService.getApps(WORKSPACE_A)).thenReturn(List.of(app));
        }

        private static List<Long> instanceIds(AppDTO appDTO) {
            return appDTO.instances()
                .stream()
                .map(AppInstanceDTO::id)
                .toList();
        }
    }

    @Nested
    class AppInstanceManage {

        @Test
        void testViewerIsDeniedRotateSecretKey() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appInstanceFacade.rotateSecretKey(APP_INSTANCE))
                .isInstanceOf(AccessDeniedException.class);

            verify(appInstanceService, never()).rotateSecretKey(anyLong());
        }

        @Test
        void testEditorIsDeniedRotateSecretKey() {
            authenticate(EDITOR);

            assertThatThrownBy(() -> appInstanceFacade.rotateSecretKey(APP_INSTANCE))
                .isInstanceOf(AccessDeniedException.class);

            verify(appInstanceService, never()).rotateSecretKey(anyLong());
        }

        @Test
        void testWorkspaceAdminCanRotateSecretKey() {
            authenticate(WORKSPACE_ADMIN);

            when(appInstanceService.rotateSecretKey(APP_INSTANCE))
                .thenReturn(new AppInstanceService.RotatedKey(
                    newAppInstance(APP_INSTANCE, APP, WORKSPACE_A, WORKSPACE_ADMIN), "new-key"));

            assertThat(appInstanceFacade.rotateSecretKey(APP_INSTANCE)
                .secretKey()).isEqualTo("new-key");
        }

        @Test
        void testAdminInDevelopmentButViewerInProductionIsDeniedRotateSecretKeyOnAProductionInstance() {
            authenticate(PRODUCTION_VIEWER);

            assertThatThrownBy(() -> appInstanceFacade.rotateSecretKey(APP_INSTANCE))
                .isInstanceOf(AccessDeniedException.class);

            verify(appInstanceService, never()).rotateSecretKey(anyLong());
        }

        @Test
        void testViewerIsDeniedDeleteAppInstance() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appInstanceFacade.deleteAppInstance(APP_INSTANCE))
                .isInstanceOf(AccessDeniedException.class);

            verify(appInstanceService, never()).delete(anyLong());
        }

        @Test
        void testWorkspaceAdminCanDeleteAppInstance() {
            AppInstance dormantAppInstance = newAppInstance(APP_INSTANCE, APP, WORKSPACE_A, WORKSPACE_ADMIN);

            dormantAppInstance.setInVersion(false);

            when(appInstanceService.getAppInstance(APP_INSTANCE)).thenReturn(dormantAppInstance);

            authenticate(WORKSPACE_ADMIN);

            appInstanceFacade.deleteAppInstance(APP_INSTANCE);

            verify(appInstanceService).delete(APP_INSTANCE);
        }

        @Test
        void testViewerAndEditorAreDeniedUpdateAppInstanceUserAuth() {
            for (String login : List.of(VIEWER, EDITOR)) {
                authenticate(login);

                assertThatThrownBy(
                    () -> appInstanceFacade.updateAppInstanceUserAuth(APP_INSTANCE, AppUserAuthMode.REQUIRED))
                        .isInstanceOf(AccessDeniedException.class);
            }

            verify(appInstanceService, never()).updateUserAuth(anyLong(), any(), any());
        }

        @Test
        void testViewerAndEditorAreDeniedUpdateAppInstanceConfiguration() {
            for (String login : List.of(VIEWER, EDITOR)) {
                authenticate(login);

                assertThatThrownBy(
                    () -> appInstanceFacade.updateAppInstanceConfiguration(APP_INSTANCE, Map.of("country", "HR")))
                        .isInstanceOf(AccessDeniedException.class);
            }

            verify(appInstanceService, never()).updateConfiguration(anyLong(), any());
        }

        @Test
        void testWorkspaceAdminPassesTheGuardOfUpdateAppInstanceConfiguration() {
            authenticate(WORKSPACE_ADMIN);

            assertThatThrownBy(() -> appInstanceFacade.updateAppInstanceConfiguration(APP_INSTANCE, List.of("a")))
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_INSTANCE_CONFIGURATION_INVALID.getErrorKey()));
        }

        @Test
        void testViewerIsDeniedGetBindableConnections() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appInstanceFacade.getBindableConnections(APP_INSTANCE, null))
                .isInstanceOf(AccessDeniedException.class);

            verify(appConnectionService, never()).getBindableConnections(any());
        }

        @Test
        void testInstanceOfAnotherWorkspaceIsManagedOnlyWithItsOwnRole() {
            authenticate(WORKSPACE_ADMIN);

            assertThatThrownBy(() -> appInstanceFacade.rotateSecretKey(FOREIGN_APP_INSTANCE))
                .isInstanceOf(AccessDeniedException.class);

            verify(appInstanceService, never()).rotateSecretKey(anyLong());

            authenticate(EDITOR);

            assertErrorType(
                () -> appInstanceFacade.rotateSecretKey(FOREIGN_APP_INSTANCE), AppErrorType.APP_INSTANCE_NOT_FOUND);
        }
    }

    @Nested
    @ExtendWith(ObjectMapperSetupExtension.class)
    class DeploymentConnection {

        @Test
        void testAppManagerWithConnectionEditWhoDoesNotOwnTheConnectionIsRefused() {
            authenticate(TWO_WORKSPACE_ADMIN);

            assertThatThrownBy(() -> updateDeploymentSettings(CONNECTION_A))
                .isInstanceOf(AccessDeniedException.class);

            verify(appConnectionService, never()).isBindable(any(), anyLong());
            verify(appInstanceService, never()).updateDeploymentSettings(anyLong(), any(), any());
        }

        @Test
        void testConnectionCreatorWhoLeftTheWorkspaceIsRefusedAsANonOwner() {
            when(workspaceUserRepository.existsByUserIdAndWorkspaceId(userId(WORKSPACE_ADMIN), WORKSPACE_A))
                .thenReturn(false);

            authenticate(WORKSPACE_ADMIN);

            assertThatThrownBy(() -> updateDeploymentSettings(CONNECTION_A))
                .isInstanceOf(AccessDeniedException.class);

            verify(appConnectionService, never()).isBindable(any(), anyLong());
            verify(appInstanceService, never()).updateDeploymentSettings(anyLong(), any(), any());
        }

        @Test
        void testConnectionOwnerPassesTheGuard() {
            authenticate(WORKSPACE_ADMIN);

            assertGuardPassed(() -> updateDeploymentSettings(CONNECTION_A));
        }

        @Test
        void testTenantAdminPassesTheGuard() {
            authenticate(TENANT_ADMIN);

            assertGuardPassed(() -> updateDeploymentSettings(CONNECTION_A));
        }

        @Test
        void testAppManagerWhoDoesNotOwnTheConnectionCanClearIt() {
            authenticate(TWO_WORKSPACE_ADMIN);

            AppInstance clearedAppInstance = newAppInstance(APP_INSTANCE, APP, WORKSPACE_A, WORKSPACE_ADMIN);

            when(appInstanceService.updateDeploymentSettings(eq(APP_INSTANCE), eq(null), any()))
                .thenReturn(clearedAppInstance);

            AppInstanceDTO appInstanceDTO = appInstanceFacade.updateAppInstanceDeploymentSettings(
                APP_INSTANCE, null, null);

            assertThat(appInstanceDTO.id()).isEqualTo(APP_INSTANCE);
        }

        private void assertGuardPassed(ThrowingCallable callable) {
            assertThatThrownBy(callable)
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_CONNECTION_NOT_BINDABLE.getErrorKey()));
        }

        private AppInstanceDTO updateDeploymentSettings(long connectionId) {
            return appInstanceFacade.updateAppInstanceDeploymentSettings(
                APP_INSTANCE, connectionId, Map.of("deployUrl", "https://example.com/deploy"));
        }
    }
}
