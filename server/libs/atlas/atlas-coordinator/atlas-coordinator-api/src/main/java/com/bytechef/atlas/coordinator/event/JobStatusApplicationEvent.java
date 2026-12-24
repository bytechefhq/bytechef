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

package com.bytechef.atlas.coordinator.event;

import com.bytechef.atlas.coordinator.message.route.TaskCoordinatorMessageRoute;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
public class JobStatusApplicationEvent extends AbstractEvent implements ApplicationEvent {

    public static final String JOB_STATUS = "job.status";

    private long jobId;
    private Status status;
    private @Nullable Map<String, Object> stoppedJobMetadata;
    private boolean suspended;

    private JobStatusApplicationEvent() {
    }

    public JobStatusApplicationEvent(long jobId, Status status) {
        super(TaskCoordinatorMessageRoute.APPLICATION_EVENTS);

        Assert.notNull(status, "'status' must not be null");

        this.jobId = jobId;
        this.status = status;
    }

    /**
     * The job was stopped, or cancelled when it had not started yet. When the stop closed a wait, the event carries the
     * metadata of the job as it was then, because a restart clears the wait and may be faster than this event.
     */
    public static JobStatusApplicationEvent stopped(Job job) {
        JobStatusApplicationEvent jobStatusApplicationEvent = new JobStatusApplicationEvent(
            Validate.notNull(job.getId(), "id"), job.getStatus());

        if (SuspendedJobs.isWaitCancelled(job)) {
            jobStatusApplicationEvent.stoppedJobMetadata = new HashMap<>(job.getMetadata());
        }

        return jobStatusApplicationEvent;
    }

    /**
     * The job started to wait for an approval, a timer or a called workflow.
     */
    public static JobStatusApplicationEvent suspended(long jobId) {
        return new JobStatusApplicationEvent(jobId, Status.WAITING);
    }

    /**
     * The job as it was when it was stopped while it waited. Empty when it did not wait, and for an event that does not
     * carry its metadata.
     */
    public Optional<Job> fetchJobStoppedWhileWaiting() {
        if (stoppedJobMetadata == null) {
            return Optional.empty();
        }

        Job job = new Job(jobId);

        job.setMetadata(stoppedJobMetadata);
        job.setStatus(Status.STOPPED);

        return Optional.of(job);
    }

    public long getJobId() {
        return jobId;
    }

    /**
     * Before WAITING existed, a wait was published as STOPPED with the suspended flag. A broker may still hold such an
     * event, so it is read as WAITING.
     */
    public Status getStatus() {
        return suspended ? Status.WAITING : status;
    }

    public @Nullable Map<String, Object> getStoppedJobMetadata() {
        return stoppedJobMetadata == null ? null : Collections.unmodifiableMap(stoppedJobMetadata);
    }

    public boolean isSuspended() {
        return getStatus() == Status.WAITING;
    }

    @Override
    public String toString() {
        return "JobStatusApplicationEvent{" +
            "jobId=" + jobId +
            ", status=" + getStatus() +
            ", createdDate=" + createDate +
            ", route=" + route +
            "} ";
    }
}
