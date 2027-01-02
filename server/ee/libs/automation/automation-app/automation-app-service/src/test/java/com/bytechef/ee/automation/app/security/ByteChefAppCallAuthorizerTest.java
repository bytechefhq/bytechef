/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class ByteChefAppCallAuthorizerTest {

    private static final long APP_INSTANCE_ID = 11L;

    private final User user = new User();

    @Mock
    private AppInstanceService appInstanceService;

    private ByteChefAppCallAuthorizer byteChefAppCallAuthorizer;

    @Mock
    private AppCallRateLimiter appCallRateLimiter;

    @Mock
    private AppProjectAccess appProjectAccess;

    @Mock
    private PermissionService permissionService;

    @Mock
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        byteChefAppCallAuthorizer = new ByteChefAppCallAuthorizerImpl(
            appInstanceService, appProjectAccess, appCallRateLimiter, permissionService, userService);

        user.setActivated(true);
        user.setId(5L);
        user.setLogin("viewer");

        lenient().when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE"))
            .thenReturn(true);
        lenient().when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID))
            .thenReturn(Optional.of(appInstance(AppHostingTarget.BYTECHEF)));
        lenient().when(userService.fetchCurrentUser())
            .thenReturn(Optional.of(user));
    }

    @Test
    void testReturnsThePrincipalOfTheInstanceAndTheSignedInUser() {
        AppPrincipal appPrincipal = TenantContext.callWithTenantId(
            "000042", () -> byteChefAppCallAuthorizer.authorize(APP_INSTANCE_ID));

        assertThat(appPrincipal).isEqualTo(
            new AppPrincipal(
                "000042", 1L, APP_INSTANCE_ID, 7L, Environment.PRODUCTION, new AppUser(5L, "viewer")));

        verify(appCallRateLimiter).countCall(appPrincipal);
    }

    @Test
    void testReturnsTheSamePrincipalWithoutCounting() {
        AppPrincipal appPrincipal = TenantContext.callWithTenantId(
            "000042", () -> byteChefAppCallAuthorizer.authorizeWithoutCounting(APP_INSTANCE_ID));

        assertThat(appPrincipal).isEqualTo(
            new AppPrincipal(
                "000042", 1L, APP_INSTANCE_ID, 7L, Environment.PRODUCTION, new AppUser(5L, "viewer")));

        verifyNoInteractions(appCallRateLimiter);
    }

    @Test
    void testRefusesWithoutAppUseBeforeAnythingIsRead() {
        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(false);

        assertDenied();

        verifyNoInteractions(appInstanceService, userService);
    }

    @Test
    void testRefusesAnUnknownInstanceLikeAMissingScope() {
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.empty());

        assertDeniedLikeAMissingScope();
    }

    @ParameterizedTest
    @EnumSource(value = AppHostingTarget.class, names = "BYTECHEF", mode = EnumSource.Mode.EXCLUDE)
    void testRefusesAnInstanceHostedElsewhereLikeAMissingScope(AppHostingTarget hostingTarget) {
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(appInstance(hostingTarget)));

        assertDeniedLikeAMissingScope();
    }

    @Test
    void testRefusesADevelopmentInstanceWithoutAppManageLikeAMissingScope() {
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID))
            .thenReturn(Optional.of(appInstance(AppHostingTarget.BYTECHEF, Environment.DEVELOPMENT)));

        assertDeniedLikeAMissingScope();
    }

    @Test
    void testTakesADevelopmentInstanceWithAppManage() {
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID))
            .thenReturn(Optional.of(appInstance(AppHostingTarget.BYTECHEF, Environment.DEVELOPMENT)));
        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_MANAGE")).thenReturn(true);

        AppPrincipal appPrincipal = TenantContext.callWithTenantId(
            "000042", () -> byteChefAppCallAuthorizer.authorize(APP_INSTANCE_ID));

        assertThat(appPrincipal.environment()).isEqualTo(Environment.DEVELOPMENT);

        verify(appCallRateLimiter).countCall(appPrincipal);

        assertThat(
            TenantContext.callWithTenantId(
                "000042", () -> byteChefAppCallAuthorizer.authorizeWithoutCounting(APP_INSTANCE_ID)))
                    .isEqualTo(appPrincipal);

        verifyNoMoreInteractions(appCallRateLimiter);
    }

    @Test
    void testRefusesAPreviewWithoutAppManageLikeAMissingScope() {
        AppInstance preview = appInstance(AppHostingTarget.BYTECHEF, Environment.DEVELOPMENT);

        preview.setProjectDeploymentId(null);

        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(preview));
        lenient().when(appProjectAccess.isAppInstanceAccessible(preview))
            .thenReturn(true);

        assertDeniedLikeAMissingScope();
    }

    @Test
    void testTakesAPreviewWithAppManageInItsProject() {
        AppInstance preview = appInstance(AppHostingTarget.BYTECHEF, Environment.DEVELOPMENT);

        preview.setProjectDeploymentId(null);

        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(preview));
        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_MANAGE")).thenReturn(true);
        when(appProjectAccess.isAppInstanceAccessible(preview)).thenReturn(true);

        AppPrincipal appPrincipal = TenantContext.callWithTenantId(
            "000042", () -> byteChefAppCallAuthorizer.authorize(APP_INSTANCE_ID));

        assertThat(appPrincipal.environment()).isEqualTo(Environment.DEVELOPMENT);
    }

    @ParameterizedTest
    @EnumSource(value = Environment.class, names = "DEVELOPMENT", mode = EnumSource.Mode.EXCLUDE)
    void testTakesAnInstanceOutsideDevelopmentWithAppUseOnly(Environment environment) {
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID))
            .thenReturn(Optional.of(appInstance(AppHostingTarget.BYTECHEF, environment)));

        AppPrincipal appPrincipal = TenantContext.callWithTenantId(
            "000042", () -> byteChefAppCallAuthorizer.authorize(APP_INSTANCE_ID));

        assertThat(appPrincipal.environment()).isEqualTo(environment);

        verify(permissionService, never()).hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_MANAGE");
    }

    @Test
    void testRefusesASessionWhoseUserIsGone() {
        when(userService.fetchCurrentUser()).thenReturn(Optional.empty());

        assertDeniedLikeAMissingScope();
    }

    @Test
    void testRefusesASessionWhoseUserIsDeactivated() {
        user.setActivated(false);

        assertDeniedLikeAMissingScope();
    }

    @Test
    void testRefusesACallOverTheLimit() {
        doThrow(new AppCallLimitExceededException(30)).when(appCallRateLimiter)
            .countCall(any());

        assertThatExceptionOfType(AppCallLimitExceededException.class)
            .isThrownBy(() -> byteChefAppCallAuthorizer.authorize(APP_INSTANCE_ID));
    }

    private static AppInstance appInstance(AppHostingTarget hostingTarget) {
        return appInstance(hostingTarget, Environment.PRODUCTION);
    }

    private static AppInstance appInstance(AppHostingTarget hostingTarget, Environment environment) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(1L);
        appInstance.setEnvironment(environment);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setId(APP_INSTANCE_ID);
        appInstance.setEnabled(true);
        appInstance.setInVersion(true);
        appInstance.setProjectDeploymentEnabled(true);
        appInstance.setProjectDeploymentId(1L);
        appInstance.setWorkspaceId(7L);

        return appInstance;
    }

    private Throwable assertDenied() {
        Throwable throwable = catchThrowable(() -> byteChefAppCallAuthorizer.authorize(APP_INSTANCE_ID));

        assertThat(throwable).isInstanceOf(AccessDeniedException.class);
        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> byteChefAppCallAuthorizer.authorizeWithoutCounting(APP_INSTANCE_ID))
            .withMessage(throwable.getMessage());

        verifyNoInteractions(appCallRateLimiter);

        return throwable;
    }

    private void assertDeniedLikeAMissingScope() {
        Throwable throwable = assertDenied();

        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(false);

        Throwable missingScopeThrowable = assertDenied();

        assertThat(throwable).hasMessage(missingScopeThrowable.getMessage());
    }
}
