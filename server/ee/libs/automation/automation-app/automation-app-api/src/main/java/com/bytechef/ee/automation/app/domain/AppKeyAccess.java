/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppKeyAccess {

    private AppKeyAccess() {
    }

    public static boolean isAllowed(AppStatus appStatus, AppInstance appInstance) {
        if (appStatus != AppStatus.DRAFT && appStatus != AppStatus.ACTIVE) {
            return false;
        }

        if (appInstance.isPreview()) {
            return appInstance.isInVersion();
        }

        return appInstance.isEnabled() && appInstance.isProjectDeploymentEnabled() && appInstance.isInVersion();
    }
}
