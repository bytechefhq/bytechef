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

package com.bytechef.platform.workflow.execution;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.component.constant.MetadataConstants;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public final class JobSuspends {

    private static final String SUBFLOW_JOB_ID = "jobId";
    private static final String SUBFLOW_JOB_RESUME_ID = "jobResumeId";

    private JobSuspends() {
    }

    public static boolean isSuspending(TaskExecution taskExecution) {
        Map<String, ?> metadata = taskExecution.getMetadata();

        return metadata.containsKey(MetadataConstants.JOB_RESUME_ID);
    }

    /**
     * Tells whether a job waits on a suspend for an approval decision.
     */
    public static boolean isAwaitingApproval(Job job) {
        return isWaitingOnSuspend(job) && isSuspendedForApproval(job);
    }

    /**
     * Tells whether the job's latest suspend waits for an approval decision, whatever the job's status is now.
     */
    public static boolean isSuspendedForApproval(Job job) {
        return Boolean.TRUE.equals(job.getMetadata(MetadataConstants.APPROVAL_RESUME));
    }

    public static boolean isAwaitingQuestion(Job job) {
        return isWaitingOnSuspend(job) && isSuspendedForQuestion(job);
    }

    public static boolean isAwaitingQuestionInStream(Job job) {
        return isWaitingWithoutApproval(job) && !isSuspendedForSubflow(job) &&
            Boolean.TRUE.equals(job.getMetadata(MetadataConstants.STREAMING_RESUME));
    }

    public static boolean isSuspendedForQuestion(Job job) {
        return !isSuspendedForApproval(job) &&
            Boolean.TRUE.equals(job.getMetadata(MetadataConstants.QUESTION_RESUME));
    }

    /**
     * True for a job that waits on a suspend with a resume id, false for one that waits on a waitForApproval/v1 task.
     */
    public static boolean isWaitingOnSuspend(Job job) {
        return SuspendedJobs.isSuspended(job) && job.getMetadata(MetadataConstants.JOB_RESUME_ID) != null &&
            !Boolean.TRUE.equals(job.getMetadata(SuspendedJobs.WAIT_FOR_APPROVAL));
    }

    /**
     * True for a job that waits for a timer, an answer or a called workflow, false for one that waits for an approval.
     */
    public static boolean isWaitingWithoutApproval(Job job) {
        return isWaitingOnSuspend(job) && !isSuspendedForApproval(job);
    }

    /**
     * Tells whether the job was stopped while it waited on the suspend its metadata still describes.
     */
    public static boolean isStoppedWhileWaiting(Job job) {
        return job.getStatus() == Job.Status.STOPPED && SuspendedJobs.isWaitCancelled(job);
    }

    /**
     * Tells whether an approval of the job is open: the one it waits on, or one queued behind it.
     */
    public static boolean hasOpenApproval(Job job) {
        return isSuspendedForApproval(job) ||
            (job.getMetadata(MetadataConstants.QUEUED_SUSPENDS) instanceof List<?> queuedSuspends &&
                !queuedSuspends.isEmpty());
    }

    /**
     * The resume ids of the job's current suspend and of the ones queued behind it.
     */
    public static Set<String> getJobResumeIds(Job job) {
        Set<String> jobResumeIds = new HashSet<>();

        if (job.getMetadata(MetadataConstants.JOB_RESUME_ID) instanceof String jobResumeId) {
            jobResumeIds.add(jobResumeId);
        }

        if (job.getMetadata(MetadataConstants.QUEUED_SUSPENDS) instanceof List<?> queuedSuspends) {
            for (Object queuedSuspend : queuedSuspends) {
                if (queuedSuspend instanceof Map<?, ?> queuedSuspendMap &&
                    queuedSuspendMap.get(MetadataConstants.JOB_RESUME_ID) instanceof String queuedJobResumeId) {

                    jobResumeIds.add(queuedJobResumeId);
                }
            }
        }

        return jobResumeIds;
    }

    /**
     * The called workflows the job's current suspend still waits for.
     */
    public static List<Long> fetchRunningSubflowJobIds(Job job) {
        if (!isSuspendedForSubflow(job)) {
            return List.of();
        }

        return SubflowBatch.fetch(job)
            .map(SubflowBatch::runningChildJobIds)
            .orElseGet(() -> fetchSubflowJobId(job)
                .map(List::of)
                .orElse(List.of()));
    }

    public static Optional<Map<?, ?>> fetchQueuedSuspend(Job job, JobResumeId jobResumeId) {
        if (!(job.getMetadata(MetadataConstants.QUEUED_SUSPENDS) instanceof List<?> queuedSuspends)) {
            return Optional.empty();
        }

        for (Object queuedSuspend : queuedSuspends) {
            if (queuedSuspend instanceof Map<?, ?> queuedSuspendMap &&
                jobResumeId.matches((String) queuedSuspendMap.get(MetadataConstants.JOB_RESUME_ID))) {

                return Optional.of(queuedSuspendMap);
            }
        }

        return Optional.empty();
    }

    public static boolean isAwaitingSubflow(Job job) {
        return isWaitingOnSuspend(job) && isSuspendedForSubflow(job);
    }

    public static boolean isSuspendedForSubflow(Job job) {
        return Boolean.TRUE.equals(job.getMetadata(MetadataConstants.SUBFLOW_RESUME));
    }

    public static void setSubflowJob(Job job, long subflowJobId) {
        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.put(
            MetadataConstants.SUBFLOW_JOB,
            Map.of(
                SUBFLOW_JOB_RESUME_ID, Objects.requireNonNull(job.getMetadata(MetadataConstants.JOB_RESUME_ID)),
                SUBFLOW_JOB_ID, subflowJobId));

        job.setMetadata(jobMetadata);
    }

    /**
     * Empty when no sub-workflow job was recorded for the current suspend.
     */
    public static Optional<Long> fetchSubflowJobId(Job job) {
        if (!(job.getMetadata(MetadataConstants.SUBFLOW_JOB) instanceof Map<?, ?> subflowJob)) {
            return Optional.empty();
        }

        Object jobResumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        if (jobResumeId == null || !Objects.equals(jobResumeId, subflowJob.get(SUBFLOW_JOB_RESUME_ID)) ||
            !(subflowJob.get(SUBFLOW_JOB_ID) instanceof Number subflowJobId)) {

            return Optional.empty();
        }

        return Optional.of(subflowJobId.longValue());
    }

    /**
     * The error a run gets when its pending approval expires.
     */
    public static String approvalExpiredReason(Instant expiresAt) {
        return "The pending approval expired at %s without being resolved".formatted(expiresAt);
    }

    /**
     * Fails a job whose pending approval expired: spends its resume id and records that it expired, so a later resume
     * of that approval is answered as gone and an interactivity reply can say it expired.
     */
    public static void failExpiredApproval(Job job, Instant expiresAt, Instant now) {
        String reason = approvalExpiredReason(expiresAt);

        closeExpiredApproval(job);

        job.setEndDate(now);
        job.setError(new ExecutionError(reason, List.of()));
        job.setStatus(Job.Status.FAILED);
    }

    /**
     * Tells whether the job's current approval was closed by its expiry.
     */
    public static boolean isApprovalExpired(Job job) {
        Object jobResumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        return jobResumeId != null &&
            Objects.equals(jobResumeId, job.getMetadata(MetadataConstants.EXPIRED_JOB_RESUME_ID));
    }

    private static void closeExpiredApproval(Job job) {
        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        Object jobResumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        jobMetadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, jobResumeId);
        jobMetadata.put(MetadataConstants.EXPIRED_JOB_RESUME_ID, jobResumeId);

        Object taskExecutionResumeId = job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId != null) {
            jobMetadata.put(MetadataConstants.LAST_RESUMED_TASK_EXECUTION_ID, taskExecutionResumeId);
        }

        job.setMetadata(jobMetadata);
    }
}
