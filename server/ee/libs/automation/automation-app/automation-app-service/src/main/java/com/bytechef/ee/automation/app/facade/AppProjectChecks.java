/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppProjectChecks {

    private AppProjectChecks() {
    }

    static void checkSupported(ProjectOwnershipService projectOwnershipService, long projectId) {
        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        if (!ownedProjectIds.isEmpty()) {
            throw new ConfigurationException(
                "Project %s cannot have apps".formatted(projectId), AppErrorType.APP_PROJECT_NOT_SUPPORTED);
        }
    }
}
