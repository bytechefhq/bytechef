/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppCallAuthorizerImpl implements ByteChefAppCallAuthorizer {

    private final AppInstanceService appInstanceService;
    private final AppProjectAccess appProjectAccess;
    private final AppCallRateLimiter appCallRateLimiter;
    private final PermissionService permissionService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public ByteChefAppCallAuthorizerImpl(
        AppInstanceService appInstanceService, AppProjectAccess appProjectAccess,
        AppCallRateLimiter appCallRateLimiter,
        PermissionService permissionService, UserService userService) {

        this.appInstanceService = appInstanceService;
        this.appProjectAccess = appProjectAccess;
        this.appCallRateLimiter = appCallRateLimiter;
        this.permissionService = permissionService;
        this.userService = userService;
    }

    @Override
    public AppPrincipal authorize(long appInstanceId) {
        AppPrincipal appPrincipal = authorizeWithoutCounting(appInstanceId);

        appCallRateLimiter.countCall(appPrincipal);

        return appPrincipal;
    }

    @Override
    public AppPrincipal authorizeWithoutCounting(long appInstanceId) {
        if (!permissionService.hasResourceScope(appInstanceId, "AppInstance", "APP_USE")) {
            throw accessDenied();
        }

        AppInstance appInstance = appInstanceService.fetchAppInstance(appInstanceId)
            .filter(currentAppInstance -> currentAppInstance.getHostingTarget() == AppHostingTarget.BYTECHEF)
            .filter(this::isOpenToCurrentUser)
            .orElseThrow(ByteChefAppCallAuthorizerImpl::accessDenied);

        User user = userService.fetchCurrentUser()
            .filter(User::isActivated)
            .orElseThrow(ByteChefAppCallAuthorizerImpl::accessDenied);

        return new AppPrincipal(
            TenantContext.getCurrentTenantId(), appInstance.getAppId(), appInstanceId, appInstance.getWorkspaceId(),
            appInstance.getEnvironment(), new AppUser(user.getId(), user.getLogin()));
    }

    private boolean isOpenToCurrentUser(AppInstance appInstance) {
        if (appInstance.isPreview()) {
            return AppInstanceUseChecks.canUse(appInstance, permissionService, appProjectAccess);
        }

        if (appInstance.getEnvironment() != Environment.DEVELOPMENT) {
            return true;
        }

        return permissionService.hasResourceScope(appInstance.getId(), "AppInstance", "APP_MANAGE");
    }

    private static AccessDeniedException accessDenied() {
        return new AccessDeniedException("Access denied");
    }
}
