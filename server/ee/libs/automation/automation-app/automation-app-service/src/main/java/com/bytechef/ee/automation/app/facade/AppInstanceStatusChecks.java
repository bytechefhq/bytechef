/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppInstanceStatusChecks {

    private AppInstanceStatusChecks() {
    }

    static void checkNotPreview(AppInstance appInstance) {
        if (appInstance.isPreview()) {
            throw new ConfigurationException(
                "App instance %s is the preview of its app; change it through the app".formatted(appInstance.getId()),
                AppErrorType.APP_PREVIEW_NOT_SUPPORTED);
        }
    }
}
