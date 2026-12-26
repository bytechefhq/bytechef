/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKeyAccess;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppInstanceAccessChecks {

    private AppInstanceAccessChecks() {
    }

    static AppInstance getEnabledAppInstance(
        AppPrincipal principal, AppInstanceService appInstanceService, AppService appService) {

        AppInstance appInstance = appInstanceService.getAppInstance(principal.appInstanceId());
        App app = appService.getApp(appInstance.getAppId());

        if (!AppKeyAccess.isAllowed(app.getStatus(), appInstance.getStatus())) {
            throw new ConfigurationException("App is disabled", AppErrorType.APP_DISABLED);
        }

        if (isByteChef(appInstance)) {
            requireUser(principal);
        }

        return appInstance;
    }

    static boolean isByteChef(AppInstance appInstance) {
        return appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF;
    }

    static AppUser requireUser(AppPrincipal principal) {
        AppUser user = principal.user();

        if (user == null) {
            throw new AccessDeniedException("The app is run by ByteChef and needs a signed-in user");
        }

        return user;
    }
}
