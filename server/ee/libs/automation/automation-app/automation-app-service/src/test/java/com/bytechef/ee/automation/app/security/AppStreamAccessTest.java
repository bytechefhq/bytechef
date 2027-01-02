/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.tenant.TenantContext;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppStreamAccessTest {

    private static final long APP_ID = 11L;
    private static final long APP_INSTANCE_ID = 21L;
    private static final String TENANT_ID = "000001";
    private static final long USER_ID = 41L;
    private static final String USER_TOKEN = "user-token";

    private static final AppPrincipal APP_PRINCIPAL = new AppPrincipal(
        TENANT_ID, APP_ID, APP_INSTANCE_ID, 1L, Environment.PRODUCTION, new AppUser(USER_ID, "ada"));

    private final App app = new App();
    private final AppInstance appInstance = mock(AppInstance.class);
    private final AppInstanceService appInstanceService = mock(AppInstanceService.class);
    private final AppService appService = mock(AppService.class);
    private final AppUserAuthenticator appUserAuthenticator = mock(AppUserAuthenticator.class);

    private final AppStreamAccess appStreamAccess = new AppStreamAccessImpl(
        appInstanceService, appService, appUserAuthenticator);

    @BeforeEach
    void beforeEach() {
        app.setStatus(AppStatus.ACTIVE);

        when(appInstance.getAppId()).thenReturn(APP_ID);
        when(appInstance.isEnabled()).thenReturn(true);
        when(appInstance.isInVersion()).thenReturn(true);
        when(appInstance.isProjectDeploymentEnabled()).thenReturn(true);
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(appInstance));
        when(appService.fetchApp(APP_ID)).thenReturn(Optional.of(app));
        when(appUserAuthenticator.authenticate(appInstance, TENANT_ID, USER_TOKEN))
            .thenReturn(new AppUser(USER_ID, "ada"));
    }

    @Test
    void testPersonIsReadInTheTenantOfTheStream() {
        AtomicReference<String> tenantIdReference = new AtomicReference<>();

        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenAnswer(invocation -> {
            tenantIdReference.set(TenantContext.getCurrentTenantId());

            return Optional.of(appInstance);
        });

        assertThat(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).isTrue();
        assertThat(tenantIdReference).hasValue(TENANT_ID);
        assertThat(TenantContext.getCurrentTenantId()).isNotEqualTo(TENANT_ID);
    }

    @Test
    void testStreamWithoutATokenOrAPersonIsRefused() {
        AppPrincipal appPrincipal = new AppPrincipal(TENANT_ID, APP_ID, APP_INSTANCE_ID, 1L, Environment.PRODUCTION);

        assertThat(appStreamAccess.isAllowed(APP_PRINCIPAL, null)).isFalse();
        assertThat(appStreamAccess.isAllowed(appPrincipal, USER_TOKEN)).isFalse();

        verifyNoInteractions(appInstanceService, appUserAuthenticator);
    }

    @Test
    void testDisabledInstanceEndsTheAccess() {
        when(appInstance.isEnabled()).thenReturn(false);

        assertThat(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).isFalse();
    }

    @Test
    void testDisabledAppEndsTheAccess() {
        app.setStatus(AppStatus.ARCHIVED);

        assertThat(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).isFalse();
    }

    @Test
    void testDeletedAppAndInstanceEndTheAccess() {
        when(appService.fetchApp(APP_ID)).thenReturn(Optional.empty());

        assertThat(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).isFalse();

        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.empty());

        assertThat(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).isFalse();
    }

    @ParameterizedTest
    @EnumSource
    void testRefusedPersonEndsTheAccess(RefusalType refusalType) {
        when(appUserAuthenticator.authenticate(any(), any(), any()))
            .thenThrow(new AppUserAuthenticationException(refusalType.appErrorType, "Refused"));

        assertThat(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).isFalse();
    }

    @Test
    void testAnotherPersonIsRefused() {
        when(appUserAuthenticator.authenticate(appInstance, TENANT_ID, USER_TOKEN))
            .thenReturn(new AppUser(42L, "bob"));

        assertThat(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).isFalse();
    }

    @Test
    void testFailureOfTheCheckIsNotHidden() {
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID))
            .thenThrow(new IllegalStateException("No database"));

        assertThatThrownBy(() -> appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN))
            .hasRootCauseInstanceOf(IllegalStateException.class);
    }

    private enum RefusalType {

        APP_USER_FORBIDDEN(AppErrorType.APP_USER_FORBIDDEN),
        APP_USER_TOKEN_INVALID(AppErrorType.APP_USER_TOKEN_INVALID);

        private final AppErrorType appErrorType;

        RefusalType(AppErrorType appErrorType) {
            this.appErrorType = appErrorType;
        }
    }
}
