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

package com.bytechef.atlas.execution.domain;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class SuspendedJobs {

    public static final String CANCELLED_JOB_RESUME_ID = "cancelledJobResumeId";

    public static final String CONSUMED_JOB_RESUME_ID = "consumedJobResumeId";

    public static final String JOB_RESUME_ID = "jobResumeId";

    public static final String LAST_RESUMED_TASK_EXECUTION_ID = "lastResumedTaskExecutionId";

    public static final String QUEUED_SUSPENDS = "queuedSuspends";

    public static final String TASK_EXECUTION_RESUME_ID = "taskExecutionResumeId";

    public static final String WAIT_FOR_APPROVAL = "waitForApproval";

    private SuspendedJobs() {
    }

    public static void clearSuspends(Job job) {
        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.remove(JOB_RESUME_ID);
        jobMetadata.remove(QUEUED_SUSPENDS);
        jobMetadata.remove(TASK_EXECUTION_RESUME_ID);
        jobMetadata.remove(WAIT_FOR_APPROVAL);

        job.setMetadata(jobMetadata);
    }

    /**
     * Spends the resume id and records that the wait was cancelled, so its links are answered as gone.
     */
    public static void closeCancelledWait(Job job) {
        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.remove(WAIT_FOR_APPROVAL);

        Object jobResumeId = jobMetadata.get(JOB_RESUME_ID);

        if (jobResumeId != null) {
            jobMetadata.put(CANCELLED_JOB_RESUME_ID, jobResumeId);
            jobMetadata.put(CONSUMED_JOB_RESUME_ID, jobResumeId);
        }

        Object taskExecutionResumeId = jobMetadata.get(TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId != null) {
            jobMetadata.put(LAST_RESUMED_TASK_EXECUTION_ID, taskExecutionResumeId);
        }

        job.setMetadata(jobMetadata);
    }

    /**
     * Tells whether the wait that the job's metadata describes was cancelled.
     */
    public static boolean isWaitCancelled(Job job) {
        Object jobResumeId = job.getMetadata(JOB_RESUME_ID);

        return jobResumeId != null && jobResumeId.equals(job.getMetadata(CANCELLED_JOB_RESUME_ID));
    }

    /**
     * Tells whether the job waits for an approval, a timer or a called workflow. Other branches of it may still run.
     */
    public static boolean isSuspended(Job job) {
        return job.getStatus() == Job.Status.WAITING;
    }

    public static boolean canRunTasks(Job job) {
        return job.getStatus() == Job.Status.STARTED || isSuspended(job);
    }

    /**
     * Returns the date to show as the last execution of the job. A waiting job has not ended, but it can wait for days,
     * so it counts from its start.
     */
    public static @Nullable Instant getLastExecutionDate(Job job) {
        return isSuspended(job) ? job.getStartDate() : job.getEndDate();
    }

    public static @Nullable Long getSuspendedTaskExecutionId(Job job) {
        if (job.getMetadata(JOB_RESUME_ID) == null) {
            return null;
        }

        return job.getMetadata(TASK_EXECUTION_RESUME_ID) instanceof Number number ? number.longValue() : null;
    }
}
