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

package com.bytechef.task.dispatcher.subflow.event.listener;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Hands the end of an agent's sub-workflows back to the agent. A legacy child (no request id) resumes the agent at
 * once. A child of a batch is recorded in the agent job's {@link SubflowBatch} ledger; the versioned write that marks
 * the last entry done also consumes the agent's resume id, so of any number of concurrent records exactly one resumes
 * the agent, with the outcome of every entry.
 *
 * @author Ivica Cardic
 */
class AgentJobResumer {

    private static final Logger log = LoggerFactory.getLogger(AgentJobResumer.class);

    private static final int MAX_CLAIM_ATTEMPTS = 3;
    private static final int MAX_RECORD_ATTEMPTS = 5;
    private static final long MAX_RETRY_DELAY_MILLIS = 100;
    private static final long MIN_RETRY_DELAY_MILLIS = 20;

    private final JobFacade jobFacade;
    private final JobService jobService;
    private final SubflowOutcomeReader subflowOutcomeReader;

    @SuppressFBWarnings("EI2")
    AgentJobResumer(JobFacade jobFacade, JobService jobService, SubflowOutcomeReader subflowOutcomeReader) {
        this.jobFacade = jobFacade;
        this.jobService = jobService;
        this.subflowOutcomeReader = subflowOutcomeReader;
    }

    /**
     * Records that a sub-workflow of the agent job's suspend {@code agentJobResumeId} has ended: either its child job
     * reached {@code childStatus}, or it could not be launched ({@code error}). Resumes the agent when this ends the
     * whole batch, or at once for a legacy child without a request id.
     *
     * @return whether this call's outcome reached the agent: it was written to the ledger, or it resumed the agent;
     *         false for a duplicate, for an agent that no longer waits on this suspend, and when the resume this call
     *         owed could not be dispatched
     */
    boolean record(
        long agentJobId, String agentJobResumeId, @Nullable String requestId, @Nullable Long childJobId,
        Job.@Nullable Status childStatus, @Nullable String error) {

        if (requestId == null) {
            return resume(agentJobId, agentJobResumeId, readOutcome(childJobId, childStatus, error));
        }

        for (int attempt = 1; attempt <= MAX_RECORD_ATTEMPTS; attempt++) {
            Optional<Boolean> recorded = recordOnce(
                agentJobId, agentJobResumeId, requestId, childJobId, childStatus, error);

            if (recorded.isPresent()) {
                return recorded.get();
            }

            if (attempt < MAX_RECORD_ATTEMPTS && !sleepBeforeRetry()) {
                return false;
            }
        }

        log.error(
            "Gave up recording request {} of agent job {} and suspend {} after {} conflicting updates",
            requestId, agentJobId, agentJobResumeId, MAX_RECORD_ATTEMPTS);

        return false;
    }

    /**
     * One versioned attempt of {@link #record}; empty when it lost to a concurrent update of the agent job.
     */
    private Optional<Boolean> recordOnce(
        long agentJobId, String agentJobResumeId, String requestId, @Nullable Long childJobId,
        Job.@Nullable Status childStatus, @Nullable String error) {

        Job agentJob = jobService.getJob(agentJobId);

        if (!isWaitingOn(agentJob, agentJobResumeId)) {
            return Optional.of(false);
        }

        Optional<SubflowBatch> subflowBatchOptional = SubflowBatch.fetch(agentJob);

        if (subflowBatchOptional.isEmpty()) {
            log.warn(
                "Agent job {} has no sub-workflow batch for suspend {}; not recording request {}", agentJobId,
                agentJobResumeId, requestId);

            return Optional.of(false);
        }

        Long taskExecutionResumeId = MapUtils.getLong(
            agentJob.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            log.error(
                "Agent job {} has no {}; it cannot be resumed after suspend {}", agentJobId,
                MetadataConstants.TASK_EXECUTION_RESUME_ID, agentJobResumeId);

            return Optional.of(false);
        }

        SubflowBatch subflowBatch = subflowBatchOptional.get();

        Map<String, Map<String, Object>> subflowOutcomes = null;

        if (isConsumed(agentJob, agentJobResumeId)) {
            if (!subflowBatch.isComplete() || isClaimed(agentJob, agentJobResumeId)) {
                log.warn(
                    "Agent job {} no longer waits on suspend {}; not recording request {}", agentJobId,
                    agentJobResumeId, requestId);

                return Optional.of(false);
            }

            // Re-drive: the batch was closed but the agent was never claimed (a crash or a failed claim). The
            // versioned write below makes sure the agent is still in the state read here when it is claimed. A
            // claimed resume is never re-driven: a STOPPED agent that carries the marker was stopped after it resumed.

            log.warn(
                "Agent job {} closed its sub-workflow batch for suspend {} but was not resumed; resuming it now",
                agentJobId, agentJobResumeId);

            subflowOutcomes = readOutcomes(subflowBatch);
        } else {
            if (!subflowBatch.entries()
                .containsKey(requestId)) {

                log.warn(
                    "The sub-workflow batch of agent job {} for suspend {} has no request {}", agentJobId,
                    agentJobResumeId, requestId);
            }

            SubflowBatch recordedSubflowBatch = healEndedEntries(
                subflowBatch.withDone(requestId, childJobId, childStatus, error));

            if (recordedSubflowBatch.equals(subflowBatch) && !recordedSubflowBatch.isComplete()) {
                log.debug(
                    "Request {} of agent job {} and suspend {} is already recorded", requestId, agentJobId,
                    agentJobResumeId);

                return Optional.of(false);
            }

            recordedSubflowBatch.writeTo(agentJob);

            if (recordedSubflowBatch.isComplete()) {
                subflowOutcomes = readOutcomes(recordedSubflowBatch);

                consume(agentJob, agentJobResumeId);
            }
        }

        try {
            jobService.update(agentJob);
        } catch (OptimisticLockingFailureException exception) {
            log.debug(
                "Recording request {} of agent job {} lost to a concurrent update; retrying", requestId, agentJobId,
                exception);

            return Optional.empty();
        } catch (RuntimeException exception) {
            log.error(
                "Failed to record request {} of agent job {} and suspend {}", requestId, agentJobId,
                agentJobResumeId, exception);

            return Optional.of(false);
        }

        if (subflowOutcomes == null) {
            return Optional.of(true);
        }

        return Optional.of(
            claimAndResume(
                agentJob, agentJobResumeId, taskExecutionResumeId,
                Map.of(MetadataConstants.SUBFLOW_OUTCOMES, subflowOutcomes)));
    }

    boolean resume(long agentJobId, String agentJobResumeId, SubflowOutcome subflowOutcome) {
        for (int attempt = 1;; attempt++) {
            try {
                return tryResume(agentJobId, agentJobResumeId, subflowOutcome);
            } catch (OptimisticLockingFailureException exception) {
                if (attempt == MAX_CLAIM_ATTEMPTS) {
                    log.warn(
                        "Lost the resume of agent job {} for suspend {} to concurrent updates {} times; giving up",
                        agentJobId, agentJobResumeId, attempt, exception);

                    return false;
                }

                log.debug(
                    "Agent job {} changed while claiming suspend {}; retrying from a fresh copy", agentJobId,
                    agentJobResumeId);
            }
        }
    }

    private boolean tryResume(long agentJobId, String agentJobResumeId, SubflowOutcome subflowOutcome) {
        Job agentJob = jobService.getJob(agentJobId);

        if (agentJob.getStatus() != Job.Status.STOPPED) {
            log.warn(
                "Agent job {} is {} (expected STOPPED); not resuming it for suspend {}", agentJobId,
                agentJob.getStatus(), agentJobResumeId);

            return false;
        }

        Map<String, ?> agentJobMetadata = agentJob.getMetadata();

        if (!Objects.equals(agentJobResumeId, agentJobMetadata.get(MetadataConstants.JOB_RESUME_ID)) ||
            Objects.equals(agentJobResumeId, agentJobMetadata.get(MetadataConstants.CONSUMED_JOB_RESUME_ID))) {

            log.warn(
                "Agent job {} no longer waits on suspend {}; not resuming it", agentJobId, agentJobResumeId);

            return false;
        }

        Long taskExecutionResumeId = MapUtils.getLong(agentJobMetadata, MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            log.error(
                "Agent job {} has no {}; it cannot be resumed after suspend {}", agentJobId,
                MetadataConstants.TASK_EXECUTION_RESUME_ID, agentJobResumeId);

            return false;
        }

        Map<String, Object> updatedMetadata = new HashMap<>(agentJobMetadata);

        updatedMetadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, agentJobResumeId);
        updatedMetadata.remove(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID);

        agentJob.setMetadata(updatedMetadata);

        try {
            jobService.update(agentJob);
        } catch (OptimisticLockingFailureException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.error("Failed to claim the resume of agent job {} for suspend {}", agentJobId, agentJobResumeId,
                exception);

            return false;
        }

        if (!jobService.tryClaimResume(agentJob)) {
            log.warn("Lost the resume claim for agent job {} and suspend {}", agentJobId, agentJobResumeId);

            return false;
        }

        try {
            jobFacade.resumeClaimedJob(agentJobId, taskExecutionResumeId, subflowOutcome.toResumeData());
        } catch (RuntimeException exception) {
            log.error(
                "Claimed the resume of agent job {} for suspend {} but failed to dispatch it; the job stays stopped",
                agentJobId, agentJobResumeId, exception);

            return false;
        }

        return true;
    }

    private boolean claimAndResume(
        Job agentJob, String agentJobResumeId, long taskExecutionResumeId, Map<String, ?> resumeData) {

        long agentJobId = Objects.requireNonNull(agentJob.getId());

        try {
            if (!jobService.tryClaimResume(agentJob)) {
                log.warn("Lost the resume claim for agent job {} and suspend {}", agentJobId, agentJobResumeId);

                return false;
            }
        } catch (RuntimeException exception) {
            log.error(
                "Failed to claim the resume of agent job {} for suspend {}; the next record of the batch re-drives it",
                agentJobId, agentJobResumeId, exception);

            return false;
        }

        markClaimed(agentJobId, agentJobResumeId);

        try {
            jobFacade.resumeClaimedJob(agentJobId, taskExecutionResumeId, resumeData);
        } catch (RuntimeException exception) {
            log.error(
                "Claimed the resume of agent job {} for suspend {} but failed to dispatch it; the job stays stopped",
                agentJobId, agentJobResumeId, exception);

            return false;
        }

        return true;
    }

    /**
     * Records that the resume of {@code agentJobResumeId} was claimed. The claim is an atomic status update that cannot
     * carry metadata, so the marker follows it in a versioned write, before the resume is dispatched and the agent
     * starts writing the job itself. If the marker cannot be written the resume is still dispatched: stranding a
     * claimed agent is worse than the narrow chance of a later re-drive.
     */
    private void markClaimed(long agentJobId, String agentJobResumeId) {
        for (int attempt = 1; attempt <= MAX_RECORD_ATTEMPTS; attempt++) {
            try {
                Job agentJob = jobService.getJob(agentJobId);

                Map<String, Object> agentJobMetadata = new HashMap<>(agentJob.getMetadata());

                agentJobMetadata.put(MetadataConstants.CLAIMED_JOB_RESUME_ID, agentJobResumeId);

                agentJob.setMetadata(agentJobMetadata);

                jobService.update(agentJob);

                return;
            } catch (OptimisticLockingFailureException exception) {
                log.debug(
                    "Marking the claimed resume of agent job {} lost to a concurrent update; retrying", agentJobId,
                    exception);

                if (attempt < MAX_RECORD_ATTEMPTS && !sleepBeforeRetry()) {
                    break;
                }
            } catch (RuntimeException exception) {
                log.warn("Failed to mark the claimed resume of agent job {}", agentJobId, exception);

                return;
            }
        }

        log.warn(
            "Could not mark the claimed resume of agent job {} for suspend {}; dispatching it anyway", agentJobId,
            agentJobResumeId);
    }

    private SubflowBatch healEndedEntries(SubflowBatch subflowBatch) {
        SubflowBatch healedSubflowBatch = subflowBatch;

        for (Map.Entry<String, SubflowBatch.Entry> batchEntry : subflowBatch.entries()
            .entrySet()) {

            SubflowBatch.Entry entry = batchEntry.getValue();
            Long childJobId = entry.childJobId();

            if (entry.state() != SubflowBatch.State.PENDING || childJobId == null) {
                continue;
            }

            Job.Status endedStatus = fetchEndedStatus(childJobId);

            if (endedStatus != null) {
                log.info(
                    "Sub-workflow job {} of request {} ended {} without being recorded; recording it now", childJobId,
                    batchEntry.getKey(), endedStatus);

                healedSubflowBatch = healedSubflowBatch.withDone(batchEntry.getKey(), childJobId, endedStatus, null);
            }
        }

        return healedSubflowBatch;
    }

    private Job.@Nullable Status fetchEndedStatus(long childJobId) {
        Job childJob;

        try {
            childJob = jobService.getJob(childJobId);
        } catch (RuntimeException exception) {
            log.warn("Failed to read sub-workflow job {} while healing its batch", childJobId, exception);

            return null;
        }

        Job.Status status = childJob.getStatus();

        if (status == Job.Status.COMPLETED || status == Job.Status.FAILED || status == Job.Status.CANCELLED ||
            SuspendedJobs.isStoppedByUser(childJob)) {

            return status;
        }

        return null;
    }

    private Map<String, Map<String, Object>> readOutcomes(SubflowBatch subflowBatch) {
        Map<String, Map<String, Object>> subflowOutcomes = new LinkedHashMap<>();

        for (Map.Entry<String, SubflowBatch.Entry> batchEntry : subflowBatch.entries()
            .entrySet()) {

            SubflowBatch.Entry entry = batchEntry.getValue();

            SubflowOutcome subflowOutcome = readOutcome(entry.childJobId(), entry.childStatus(), entry.error());

            subflowOutcomes.put(batchEntry.getKey(), subflowOutcome.toResumeData());
        }

        return subflowOutcomes;
    }

    private SubflowOutcome readOutcome(
        @Nullable Long childJobId, Job.@Nullable Status childStatus, @Nullable String error) {

        if (error != null) {
            return new SubflowOutcome.Failed(error);
        }

        if (childJobId == null || childStatus == null) {
            return new SubflowOutcome.Failed("The sub-workflow ended without an outcome");
        }

        return subflowOutcomeReader.read(childJobId, childStatus);
    }

    private static void consume(Job agentJob, String agentJobResumeId) {
        Map<String, Object> agentJobMetadata = new HashMap<>(agentJob.getMetadata());

        agentJobMetadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, agentJobResumeId);
        agentJobMetadata.remove(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID);

        agentJob.setMetadata(agentJobMetadata);
    }

    private static boolean isClaimed(Job agentJob, String agentJobResumeId) {
        return Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CLAIMED_JOB_RESUME_ID));
    }

    private static boolean isConsumed(Job agentJob, String agentJobResumeId) {
        return Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));
    }

    private static boolean isWaitingOn(Job agentJob, String agentJobResumeId) {
        if (agentJob.getStatus() != Job.Status.STOPPED) {
            log.warn(
                "Agent job {} is {} (expected STOPPED); not recording its sub-workflow for suspend {}",
                agentJob.getId(), agentJob.getStatus(), agentJobResumeId);

            return false;
        }

        Map<String, ?> agentJobMetadata = agentJob.getMetadata();

        if (!Objects.equals(agentJobResumeId, agentJobMetadata.get(MetadataConstants.JOB_RESUME_ID)) ||
            Objects.equals(agentJobResumeId, agentJobMetadata.get(MetadataConstants.CANCELLED_JOB_RESUME_ID)) ||
            Objects.equals(agentJobResumeId, agentJobMetadata.get(MetadataConstants.EXPIRED_JOB_RESUME_ID))) {

            log.warn(
                "Agent job {} no longer waits on suspend {}; not recording its sub-workflow", agentJob.getId(),
                agentJobResumeId);

            return false;
        }

        return true;
    }

    @SuppressFBWarnings(value = "PREDICTABLE_RANDOM", justification = "Retry jitter, not security sensitive")
    private static boolean sleepBeforeRetry() {
        try {
            Thread.sleep(
                ThreadLocalRandom.current()
                    .nextLong(MIN_RETRY_DELAY_MILLIS, MAX_RETRY_DELAY_MILLIS + 1));

            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();

            log.warn("Interrupted while retrying a sub-workflow record", exception);

            return false;
        }
    }
}
