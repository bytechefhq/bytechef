/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.listener;

import com.bytechef.automation.configuration.listener.ProjectVersionDeleteEventListener;
import com.bytechef.ee.automation.app.facade.AppRemover;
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
public class AppProjectVersionDeleteEventListener implements ProjectVersionDeleteEventListener {

    private final AppRemover appRemover;

    @SuppressFBWarnings("EI")
    public AppProjectVersionDeleteEventListener(@Lazy AppRemover appRemover) {
        this.appRemover = appRemover;
    }

    @Override
    public void onBeforeDeleteProjectVersion(long projectId, int projectVersion) {
        appRemover.deleteProjectVersion(projectId, projectVersion);
    }
}
