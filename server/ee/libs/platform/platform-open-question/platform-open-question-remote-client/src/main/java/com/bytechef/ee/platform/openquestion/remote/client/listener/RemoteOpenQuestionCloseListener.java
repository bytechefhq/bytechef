/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.client.listener;

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteOpenQuestionCloseListener implements ApplicationEventListener {

    private static final Set<Job.Status> END_STATUSES = EnumSet.of(
        Job.Status.CANCELLED, Job.Status.COMPLETED, Job.Status.FAILED, Job.Status.STOPPED);

    private final OpenQuestionService openQuestionService;

    @SuppressFBWarnings("EI")
    public RemoteOpenQuestionCloseListener(OpenQuestionService openQuestionService) {
        this.openQuestionService = openQuestionService;
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent &&
            END_STATUSES.contains(jobStatusApplicationEvent.getStatus())) {

            openQuestionService.closeJobOpenQuestions(jobStatusApplicationEvent.getJobId());
        }
    }
}
