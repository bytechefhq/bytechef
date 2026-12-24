/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.coordinator.event.listener;

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Cleans up after a stop that ended the wait of a job: deletes the state its suspend stored and announces that its
 * approvals are closed.
 *
 * @author Ivica Cardic
 */
public class StoppedWaitApplicationEventListener implements ApplicationEventListener {

    private static final Logger log = LoggerFactory.getLogger(StoppedWaitApplicationEventListener.class);

    private final ApplicationEventPublisher eventPublisher;
    private final JobService jobService;
    private final @Nullable TaskStateFacade taskStateFacade;

    @SuppressFBWarnings("EI2")
    public StoppedWaitApplicationEventListener(
        ApplicationEventPublisher eventPublisher, JobService jobService, @Nullable TaskStateFacade taskStateFacade) {

        this.eventPublisher = eventPublisher;
        this.jobService = jobService;
        this.taskStateFacade = taskStateFacade;
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (!(applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent) ||
            jobStatusApplicationEvent.getStatus() != Job.Status.STOPPED) {

            return;
        }

        long jobId = jobStatusApplicationEvent.getJobId();

        Optional<Job> stoppedJobOptional = jobStatusApplicationEvent.fetchJobStoppedWhileWaiting()
            .or(() -> jobService.fetchJob(jobId))
            .filter(JobSuspends::isStoppedWhileWaiting);

        if (stoppedJobOptional.isEmpty()) {
            return;
        }

        Job job = stoppedJobOptional.get();

        deleteTaskState(job);

        if (JobSuspends.hasOpenApproval(job) && !isWaitingAgain(job)) {
            eventPublisher.publishEvent(new JobApprovalClosedEvent(jobId));
        }
    }

    /**
     * The job may have been restarted since and wait on a new approval. The event closes every approval task of the
     * job, so it is left to the reconciliation to expire the task of the old approval.
     */
    private boolean isWaitingAgain(Job stoppedJob) {
        Object stoppedJobResumeId = stoppedJob.getMetadata(MetadataConstants.JOB_RESUME_ID);

        return jobService.fetchJob(Objects.requireNonNull(stoppedJob.getId()))
            .map(job -> job.getMetadata(MetadataConstants.JOB_RESUME_ID))
            .filter(jobResumeId -> !jobResumeId.equals(stoppedJobResumeId))
            .isPresent();
    }

    private void deleteTaskState(Job job) {
        if (taskStateFacade == null) {
            return;
        }

        Object jobResumeId = Objects.requireNonNull(job.getMetadata(MetadataConstants.JOB_RESUME_ID));

        try {
            taskStateFacade.delete(JobResumeId.parse(jobResumeId.toString()));
        } catch (RuntimeException runtimeException) {
            log.warn("Could not delete the suspend state of stopped job {}", job.getId(), runtimeException);
        }
    }
}
