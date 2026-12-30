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

package com.bytechef.atlas.coordinator.event.listener;

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.task.UnfinishedTaskExecutionCanceller;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * Cancels the unfinished steps of a job that was stopped outside the coordinator while it waited. Its other branches
 * can still run then.
 *
 * @author Ivica Cardic
 */
public class StoppedJobApplicationEventListener implements ApplicationEventListener {

    private final JobService jobService;
    private final UnfinishedTaskExecutionCanceller unfinishedTaskExecutionCanceller;

    @SuppressFBWarnings("EI2")
    public StoppedJobApplicationEventListener(
        JobService jobService, UnfinishedTaskExecutionCanceller unfinishedTaskExecutionCanceller) {

        this.jobService = jobService;
        this.unfinishedTaskExecutionCanceller = unfinishedTaskExecutionCanceller;
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (!(applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent)) {
            return;
        }

        Job.Status status = jobStatusApplicationEvent.getStatus();

        if (status != Job.Status.STOPPED && status != Job.Status.FAILED) {
            return;
        }

        long jobId = jobStatusApplicationEvent.getJobId();

        // The job may have been restarted since; its new steps must not be cancelled.
        unfinishedTaskExecutionCanceller.cancelIf(jobId, () -> hasStatus(jobId, status));
    }

    private boolean hasStatus(long jobId, Job.Status status) {
        return jobService.fetchJob(jobId)
            .filter(job -> job.getStatus() == status)
            .isPresent();
    }
}
