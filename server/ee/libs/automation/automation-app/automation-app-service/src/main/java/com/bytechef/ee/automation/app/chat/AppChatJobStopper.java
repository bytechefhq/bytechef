/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatJobStopper {

    private static final Logger log = LoggerFactory.getLogger(AppChatJobStopper.class);

    private static final Set<Job.Status> OPEN_STATUSES = EnumSet.of(
        Job.Status.CREATED, Job.Status.STARTED, Job.Status.WAITING);

    private final JobFacade jobFacade;
    private final JobResumeFacade jobResumeFacade;
    private final JobService jobService;

    @SuppressFBWarnings("EI")
    public AppChatJobStopper(JobFacade jobFacade, JobResumeFacade jobResumeFacade, JobService jobService) {
        this.jobFacade = jobFacade;
        this.jobResumeFacade = jobResumeFacade;
        this.jobService = jobService;
    }

    public void stop(long jobId) {
        boolean stopped = VersionedWriteRetries.retry(() -> "stopping app chat job " + jobId, attempt -> {
            try {
                SecurityUtils.runAsSystem(() -> {
                    stopOnce(jobId);

                    return null;
                });

                return true;
            } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
                return false;
            }
        });

        if (!stopped) {
            log.warn("Job {} of an app chat kept changing while it was stopped", jobId);
        }
    }

    private void stopOnce(long jobId) {
        if (jobResumeFacade.cancelApproval(jobId) || jobResumeFacade.cancelSuspendedJob(jobId)) {
            return;
        }

        jobService.fetchJob(jobId)
            .filter(job -> OPEN_STATUSES.contains(job.getStatus()))
            .ifPresent(job -> jobFacade.stopJob(jobId));
    }
}
