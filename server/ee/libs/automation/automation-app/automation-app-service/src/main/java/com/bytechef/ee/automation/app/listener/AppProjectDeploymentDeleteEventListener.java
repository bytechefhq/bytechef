/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.listener;

import com.bytechef.automation.configuration.listener.ProjectDeploymentDeleteEventListener;
import com.bytechef.ee.automation.app.facade.AppProjectDeployments;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppProjectDeploymentDeleteEventListener implements ProjectDeploymentDeleteEventListener {

    private final AppProjectDeployments appProjectDeployments;

    @SuppressFBWarnings("EI")
    public AppProjectDeploymentDeleteEventListener(@Lazy AppProjectDeployments appProjectDeployments) {
        this.appProjectDeployments = appProjectDeployments;
    }

    @Override
    public void onBeforeDeleteProjectDeployment(long projectDeploymentId) {
        appProjectDeployments.deleteProjectDeploymentApps(projectDeploymentId);
    }
}
