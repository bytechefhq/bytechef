/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.ee.automation.app.domain.AppInstance;
import java.util.List;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppProjectVisibility {

    void checkProjectVisible(AppInstance appInstance, long projectDeploymentId);

    Set<Long> getVisibleProjectIds(long workspaceId, List<Project> projects);

    boolean isVisible(long workspaceId, Project project);
}
