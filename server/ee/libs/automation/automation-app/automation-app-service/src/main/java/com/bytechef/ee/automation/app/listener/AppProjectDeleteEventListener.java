/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.listener;

import com.bytechef.automation.configuration.listener.ProjectDeleteEventListener;
import com.bytechef.ee.automation.app.facade.AppFacade;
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
public class AppProjectDeleteEventListener implements ProjectDeleteEventListener {

    private final AppFacade appFacade;

    @SuppressFBWarnings("EI")
    public AppProjectDeleteEventListener(@Lazy AppFacade appFacade) {
        this.appFacade = appFacade;
    }

    @Override
    public void onBeforeDeleteProject(long projectId) {
        appFacade.deleteProjectApps(projectId);
    }
}
