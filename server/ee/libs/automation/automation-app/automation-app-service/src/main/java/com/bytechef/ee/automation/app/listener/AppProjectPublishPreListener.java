/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.listener;

import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.listener.ProjectPublishPreListener;
import com.bytechef.ee.automation.app.facade.AppProjectPublisher;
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
public class AppProjectPublishPreListener implements ProjectPublishPreListener {

    private final AppProjectPublisher appProjectPublisher;

    @SuppressFBWarnings("EI")
    public AppProjectPublishPreListener(@Lazy AppProjectPublisher appProjectPublisher) {
        this.appProjectPublisher = appProjectPublisher;
    }

    @Override
    public void onBeforePublishProject(long projectId) {
        onBeforePublishProject(projectId, ProjectPublishOptions.DEFAULT);
    }

    @Override
    public void onBeforePublishProject(long projectId, ProjectPublishOptions options) {
        appProjectPublisher.publish(projectId, options);
    }
}
