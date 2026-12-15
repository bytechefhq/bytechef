/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizer;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppConnectionUsabilityImpl;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppInstanceVisibilityPolicy;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionHook;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.oauth2.authorizationserver.service.OAuth2AuthorizationGrantService;
import com.bytechef.platform.oauth2.authorizationserver.service.RegisteredClientService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AppInstanceFacadeByteChefTest {

    private static final long APP_ID = 1L;
    private static final long APP_INSTANCE_ID = 11L;
    private static final long WORKSPACE_ID = 7L;

    @Mock
    private AppApiCollectionService appApiCollectionService;

    @Mock
    private AppDataTableService appDataTableService;

    @Mock
    private AppAuditPublisher appAuditPublisher;

    @Mock
    private AppConnectionService appConnectionService;

    @Mock
    private AppDeploymentService appDeploymentService;

    @Mock
    private AppDeploymentSynchronizer appDeploymentSynchronizer;

    @Mock
    private ObjectProvider<AppInstancePromotionHook> appInstancePromotionHookProvider;

    @Mock
    private AppInstancePromotionService appInstancePromotionService;

    @Mock
    private AppInstanceService appInstanceService;

    @Mock
    private AppService appService;

    @Mock
    private AppVersionService appVersionService;

    @Mock
    private AppWorkflowService appWorkflowService;

    @Mock
    private ObjectProvider<OAuth2AuthorizationGrantService> authorizationGrantServiceProvider;

    @Mock
    private ComponentDefinitionService componentDefinitionService;

    @Mock
    private ConnectionService connectionService;

    @Mock
    private PermissionService permissionService;

    @Mock
    private ObjectProvider<RegisteredClientService> registeredClientServiceProvider;

    @Mock
    private ResourceGrantService resourceGrantService;

    @Mock
    private ResourceVisibilityResolver resourceVisibilityResolver;

    @Mock
    private UserService userService;

    private AppInstanceFacadeImpl appInstanceFacade;

    @BeforeEach
    void beforeEach() {
        appInstanceFacade = new AppInstanceFacadeImpl(
            appApiCollectionService, appAuditPublisher, appConnectionService,
            new AppConnectionUsabilityImpl(appConnectionService, permissionService), appDataTableService,
            new AppInstanceClients(authorizationGrantServiceProvider, registeredClientServiceProvider),
            appDeploymentService, appDeploymentSynchronizer, appInstancePromotionService, appInstanceService,
            new AppInstanceViewability(permissionService, resourceVisibilityResolver), appService, appVersionService,
            appWorkflowService, componentDefinitionService, connectionService, permissionService,
            resourceGrantService, new ResourceVisibilityPolicyRegistry(List.of(new AppInstanceVisibilityPolicy())),
            resourceVisibilityResolver, userService, appInstancePromotionHookProvider);

        lenient().when(registeredClientServiceProvider.getIfAvailable())
            .thenReturn(null);
    }

    @Test
    void testCreateByteChefInstanceHasNoSecretKey() {
        User user = new User();

        user.setId(42L);

        when(userService.getCurrentUser()).thenReturn(user);
        when(appInstanceService.create(any())).thenAnswer(invocation -> {
            AppInstance appInstance = invocation.getArgument(0);

            appInstance.setId(12L);

            return new AppInstanceService.CreatedAppInstance(appInstance, null);
        });
        when(appService.getApp(APP_ID)).thenReturn(persistedApp());

        AppSecretKeyDTO result = appInstanceFacade.createAppInstance(
            APP_ID, WORKSPACE_ID, Environment.PRODUCTION, "Production", AppHostingTarget.BYTECHEF,
            ResourceVisibility.PRIVATE, null);

        ArgumentCaptor<AppInstance> appInstanceCaptor = ArgumentCaptor.forClass(AppInstance.class);

        verify(appInstanceService).create(appInstanceCaptor.capture());

        AppInstance createdAppInstance = appInstanceCaptor.getValue();

        assertThat(createdAppInstance.getSecretKeyHash()).isNull();
        assertThat(createdAppInstance.getSecretKeyHint()).isNull();
        AppInstanceDTO appInstanceDTO = result.appInstance();

        assertThat(result.secretKey()).isNull();
        assertThat(appInstanceDTO.secretKeyHint()).isNull();
    }

    @Test
    void testHostingTargetCannotChangeAfterCreate() {
        AppInstance vercelInstance = persistedInstance(AppHostingTarget.VERCEL);
        AppInstance byteChefInstance = persistedInstance(AppHostingTarget.BYTECHEF);

        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(vercelInstance, byteChefInstance);

        assertThatThrownBy(
            () -> appInstanceFacade.updateAppInstance(APP_INSTANCE_ID, null, AppHostingTarget.BYTECHEF, null))
                .isInstanceOf(ConfigurationException.class)
                .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED.getErrorKey());

        assertThatThrownBy(
            () -> appInstanceFacade.updateAppInstance(APP_INSTANCE_ID, null, AppHostingTarget.VERCEL, null))
                .isInstanceOf(ConfigurationException.class)
                .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED.getErrorKey());

        verify(appInstanceService, never()).update(
            anyLong(), any(), any(), any());
    }

    @Test
    void testRotateSecretKeyRefusedForByteChef() {
        when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(persistedInstance(AppHostingTarget.BYTECHEF));

        assertNotAllowed(() -> appInstanceFacade.rotateSecretKey(APP_INSTANCE_ID));

        verify(appInstanceService, never()).rotateSecretKey(APP_INSTANCE_ID);
    }

    @Test
    void testConnectionBindingRefusedForByteChef() {
        when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(persistedInstance(AppHostingTarget.BYTECHEF));

        assertNotAllowed(
            () -> appInstanceFacade.bindConnection(
                APP_INSTANCE_ID, "crm", 5L, List.of(), List.of(), false, List.of()));

        verifyNoInteractions(appConnectionService);
    }

    @Test
    void testDeploymentSettingsRefusedForByteChef() {
        when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(persistedInstance(AppHostingTarget.BYTECHEF));

        assertNotAllowed(() -> appInstanceFacade.updateAppInstanceDeploymentSettings(APP_INSTANCE_ID, 5L, Map.of()));

        verify(appInstanceService, never()).updateDeploymentSettings(
            anyLong(), any(), any());
    }

    @Test
    void testUserAuthModeIsAlwaysRequired() {
        User user = new User();

        user.setId(42L);

        when(userService.getCurrentUser()).thenReturn(user);
        when(appInstanceService.create(any())).thenAnswer(invocation -> {
            AppInstance appInstance = invocation.getArgument(0);

            appInstance.setId(12L);

            return new AppInstanceService.CreatedAppInstance(appInstance, null);
        });

        when(appService.getApp(APP_ID)).thenReturn(persistedApp());

        appInstanceFacade.createAppInstance(
            APP_ID, WORKSPACE_ID, Environment.PRODUCTION, "Production", AppHostingTarget.BYTECHEF,
            ResourceVisibility.PRIVATE, AppUserAuthMode.NONE);

        ArgumentCaptor<AppInstance> appInstanceCaptor = ArgumentCaptor.forClass(AppInstance.class);

        verify(appInstanceService).create(appInstanceCaptor.capture());

        AppInstance createdAppInstance = appInstanceCaptor.getValue();

        assertThat(createdAppInstance.getUserAuthMode()).isEqualTo(AppUserAuthMode.REQUIRED);
    }

    @Test
    void testUserAuthModeCannotBeLoweredForByteChef() {
        when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(persistedInstance(AppHostingTarget.BYTECHEF));

        assertNotAllowed(() -> appInstanceFacade.updateAppInstanceUserAuth(APP_INSTANCE_ID, AppUserAuthMode.NONE));

        verify(appInstanceService, never()).updateUserAuth(
            anyLong(), any(), any());
    }

    private static void assertNotAllowed(ThrowingCallable callable) {
        assertThatThrownBy(callable)
            .isInstanceOf(ConfigurationException.class)
            .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
            .isEqualTo(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED.getErrorKey());
    }

    private static App persistedApp() {
        App app = new App();

        app.setId(APP_ID);
        app.setUuid("uuid");
        app.setName("crm");
        app.setWorkspaceId(WORKSPACE_ID);
        app.setOwnerUserId(9L);
        app.setStatus(AppStatus.DRAFT);
        app.setCreatedBy("admin");
        app.setCreatedDate(Instant.EPOCH);

        return app;
    }

    private static AppInstance persistedInstance(AppHostingTarget hostingTarget) {
        AppInstance appInstance = new AppInstance();

        appInstance.setId(APP_INSTANCE_ID);
        appInstance.setAppId(APP_ID);
        appInstance.setUuid("instance-uuid");
        appInstance.setName("Production");
        appInstance.setWorkspaceId(WORKSPACE_ID);
        appInstance.setOwnerUserId(9L);
        appInstance.setEnvironment(Environment.PRODUCTION);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setUserAuthMode(hostingTarget == AppHostingTarget.BYTECHEF
            ? AppUserAuthMode.REQUIRED : AppUserAuthMode.NONE);

        return appInstance;
    }
}
