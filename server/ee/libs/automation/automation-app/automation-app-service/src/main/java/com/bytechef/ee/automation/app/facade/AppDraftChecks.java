/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppDraftChecks {

    private AppDraftChecks() {
    }

    static void checkInDraft(App app) {
        if (!app.isInDraft()) {
            throw new ConfigurationException("App %s not found".formatted(app.getId()), AppErrorType.APP_NOT_FOUND);
        }
    }
}
