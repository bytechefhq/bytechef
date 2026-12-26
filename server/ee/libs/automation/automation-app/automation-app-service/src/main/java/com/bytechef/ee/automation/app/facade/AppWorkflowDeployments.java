/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppWorkflowDeployments {

    private AppWorkflowDeployments() {
    }

    static @Nullable Long resolve(AppInstance appInstance, AppWorkflow appWorkflow) {
        Long projectDeploymentId = appWorkflow.getProjectDeploymentId();

        if (projectDeploymentId != null) {
            return projectDeploymentId;
        }

        if (appInstance.isPreview()) {
            return appInstance.getWorkflowProjectDeploymentId();
        }

        return appInstance.getProjectDeploymentId();
    }
}
