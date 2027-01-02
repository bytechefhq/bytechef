/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.AppInstance;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppInstanceUseChecks {

    private static final String APP_INSTANCE = "AppInstance";

    private AppInstanceUseChecks() {
    }

    static boolean canUse(
        AppInstance appInstance, PermissionService permissionService, AppProjectAccess appProjectAccess) {

        Long appInstanceId = appInstance.getId();

        if (appInstance.isPreview()) {
            return permissionService.hasResourceScope(appInstanceId, APP_INSTANCE, "APP_MANAGE") &&
                appProjectAccess.isAppInstanceAccessible(appInstance);
        }

        return permissionService.hasResourceScope(appInstanceId, APP_INSTANCE, "APP_USE");
    }
}
