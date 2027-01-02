/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizer;
import com.bytechef.ee.automation.app.deployment.AppReleaseQueue;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppConnectionUsabilityImpl;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.oauth2.authorizationserver.service.OAuth2AuthorizationGrantService;
import com.bytechef.platform.oauth2.authorizationserver.service.RegisteredClientService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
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
    private AppAuditPublisher appAuditPublisher;

    @Mock
    private AppConnectionService appConnectionService;

    @Mock
    private AppDeploymentService appDeploymentService;

    @Mock
    private AppDeploymentSynchronizer appDeploymentSynchronizer;

    @Mock
    private AppInstanceService appInstanceService;

    @Mock
    private AppProjectAccess appProjectAccess;

    @Mock
    private AppService appService;

    @Mock
    private AppNeedFillings appNeedFillings;

    @Mock
    private AppReleaseQueue appReleaseQueue;

    @Mock
    private AppRemover appRemover;

    @Mock
    private AppVersionService appVersionService;

    @Mock
    private ObjectProvider<OAuth2AuthorizationGrantService> authorizationGrantServiceProvider;

    @Mock
    private ComponentDefinitionService componentDefinitionService;

    @Mock
    private ConnectionService connectionService;

    @Mock(answer = Answers.CALLS_REAL_METHODS)
    private EnvironmentService environmentService;

    @Mock
    private PermissionService permissionService;

    @Mock
    private ObjectProvider<RegisteredClientService> registeredClientServiceProvider;

    @Mock
    private ResourceVisibilityResolver resourceVisibilityResolver;

    private AppInstanceFacadeImpl appInstanceFacade;

    @BeforeEach
    void beforeEach() {
        appInstanceFacade = new AppInstanceFacadeImpl(
            appAuditPublisher, appConnectionService, new AppConnectionUsabilityImpl(permissionService),
            appDeploymentService, appDeploymentSynchronizer,
            new AppInstanceClients(authorizationGrantServiceProvider, registeredClientServiceProvider),
            appInstanceService, appNeedFillings, appProjectAccess, appReleaseQueue, appRemover, appService,
            appVersionService, componentDefinitionService, connectionService, environmentService,
            permissionService, resourceVisibilityResolver);

        lenient().when(registeredClientServiceProvider.getIfAvailable())
            .thenReturn(null);
    }

    @Test
    void testHostingTargetCannotChangeAfterCreate() {
        AppInstance vercelInstance = persistedInstance(AppHostingTarget.VERCEL);
        AppInstance byteChefInstance = persistedInstance(AppHostingTarget.BYTECHEF);

        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(vercelInstance, byteChefInstance);

        assertThatThrownBy(
            () -> appInstanceFacade.updateAppInstance(APP_INSTANCE_ID, AppHostingTarget.BYTECHEF, null))
                .isInstanceOf(ConfigurationException.class)
                .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED.getErrorKey());

        assertThatThrownBy(
            () -> appInstanceFacade.updateAppInstance(APP_INSTANCE_ID, AppHostingTarget.VERCEL, null))
                .isInstanceOf(ConfigurationException.class)
                .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED.getErrorKey());

        verify(appInstanceService, never()).update(anyLong(), any(), any());
    }

    @Test
    void testRotateSecretKeyRefusedForByteChef() {
        when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(persistedInstance(AppHostingTarget.BYTECHEF));

        assertNotAllowed(() -> appInstanceFacade.rotateSecretKey(APP_INSTANCE_ID));

        verify(appInstanceService, never()).rotateSecretKey(APP_INSTANCE_ID);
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
        appInstance.setProjectDeploymentId(90L);
        appInstance.setUserAuthMode(hostingTarget == AppHostingTarget.BYTECHEF
            ? AppUserAuthMode.REQUIRED : AppUserAuthMode.NONE);

        return appInstance;
    }
}
