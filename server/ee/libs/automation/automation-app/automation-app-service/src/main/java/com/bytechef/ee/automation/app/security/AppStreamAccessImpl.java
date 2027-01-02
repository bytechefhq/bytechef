/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKeyAccess;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppStreamAccessImpl implements AppStreamAccess {

    private static final Logger log = LoggerFactory.getLogger(AppStreamAccessImpl.class);

    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final AppUserAuthenticator appUserAuthenticator;

    @SuppressFBWarnings("EI")
    public AppStreamAccessImpl(
        AppInstanceService appInstanceService, AppService appService, AppUserAuthenticator appUserAuthenticator) {

        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.appUserAuthenticator = appUserAuthenticator;
    }

    @Override
    public boolean isAllowed(AppPrincipal appPrincipal, @Nullable String userToken) {
        if (userToken == null || appPrincipal.user() == null) {
            return false;
        }

        try {
            return TenantContext.callWithTenantId(
                appPrincipal.tenantId(), () -> isStillAllowed(appPrincipal, userToken));
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Could not check the access to a stream of app instance {}", appPrincipal.appInstanceId(),
                runtimeException);

            throw runtimeException;
        }
    }

    private boolean isStillAllowed(AppPrincipal appPrincipal, String userToken) {
        Optional<AppInstance> appInstanceOptional = appInstanceService.fetchAppInstance(appPrincipal.appInstanceId());

        if (appInstanceOptional.isEmpty()) {
            return false;
        }

        AppInstance appInstance = appInstanceOptional.get();

        Optional<App> appOptional = appService.fetchApp(appInstance.getAppId());

        if (appOptional.isEmpty()) {
            return false;
        }

        App app = appOptional.get();

        if (!AppKeyAccess.isAllowed(app.getStatus(), appInstance)) {
            return false;
        }

        try {
            AppUser appUser = appUserAuthenticator.authenticate(appInstance, appPrincipal.tenantId(), userToken);

            return Objects.equals(appUser.id(), appPrincipal.userId());
        } catch (AuthenticationException authenticationException) {
            return false;
        }
    }
}
