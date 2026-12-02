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
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Hands the end of an agent's sub-workflows back to the agent. A legacy child (no request id) resumes the agent at
 * once. A child of a batch is recorded in the agent job's {@link SubflowBatch} ledger; the versioned write that marks
 * the last entry done also consumes the agent's resume id, so of any number of concurrent records at most one claims
 * the resume, with the outcome of every entry.
 *
 * @author Ivica Cardic
 */
class AgentJobResumer {

    private static final Logger log = LoggerFactory.getLogger(AgentJobResumer.class);

    private static final int MAX_CLAIM_ATTEMPTS = 3;

    private final AgentJobFailer agentJobFailer;
    private final JobFacade jobFacade;
    private final JobService jobService;
    private final SubflowOutcomeReader subflowOutcomeReader;

    private enum Attempt {
        /** This call wrote its outcome to the ledger; the batch is still open. */
        RECORDED,
        /** This call claimed and dispatched the resume. */
        RESUMED,
        /** Nothing to do: a duplicate, another child job's event, or an agent that no longer waits. */
        IGNORED,
        /** A write other than a lock conflict failed, or the resume this call claimed could not be dispatched. */
        FAILED,
        /** Lost a versioned write before anything of this call landed; retry. */
        CONFLICT,
        /** A write failed with a data access error other than a lock conflict before anything landed; retry. */
        WRITE_FAILED,
        /** This call's outcome landed and closed the batch, but its claim lost; retry to see who has the agent. */
        RECORDED_THEN_CONFLICT
    }

    @SuppressFBWarnings("EI2")
    AgentJobResumer(
        AgentJobFailer agentJobFailer, JobFacade jobFacade, JobService jobService,
        SubflowOutcomeReader subflowOutcomeReader) {

        this.agentJobFailer = agentJobFailer;
        this.jobFacade = jobFacade;
        this.jobService = jobService;
        this.subflowOutcomeReader = subflowOutcomeReader;
    }

    /**
     * Records that a sub-workflow of the agent job's suspend {@code agentJobResumeId} has ended: either its child job
     * reached {@code childStatus}, or it could not be launched ({@code error}). Resumes the agent when this ends the
     * whole batch, or at once for a legacy child without a request id.
     *
     * @return true when this call's outcome reached the agent: this call wrote it to the ledger and the batch is still
     *         open, or this call resumed the agent, or this call's outcome landed but a concurrent update took the
     *         claim. False when nothing was recorded or resumed (a duplicate, an event for another child job, an agent
     *         that no longer waits on this suspend), when the ledger could not be written, and when this call closed
     *         the batch but failed to claim or dispatch the resume; the outcome is then in the ledger
     */
    boolean record(
        long agentJobId, String agentJobResumeId, @Nullable String requestId, @Nullable Long childJobId,
        Job.@Nullable Status childStatus, @Nullable String error) {

        if (requestId == null) {
            return resume(agentJobId, agentJobResumeId, readOutcome(childJobId, childStatus, error));
        }

        AtomicBoolean recorded = new AtomicBoolean();
        AtomicBoolean reachedAgent = new AtomicBoolean();
        AtomicBoolean writeFailed = new AtomicBoolean();

        boolean finished = VersionedWriteRetries.retry(
            () -> "recording request %s of agent job %d and suspend %s".formatted(
                requestId, agentJobId, agentJobResumeId),
            attempt -> switch (recordOnce(agentJobId, agentJobResumeId, requestId, childJobId, childStatus, error)) {
                case RECORDED, RESUMED -> {
                    reachedAgent.set(true);

                    yield true;
                }
                case IGNORED -> {
                    reachedAgent.set(recorded.get());

                    yield true;
                }
                case FAILED -> true;
                case RECORDED_THEN_CONFLICT -> {
                    recorded.set(true);
                    writeFailed.set(false);

                    yield false;
                }
                case CONFLICT -> {
                    writeFailed.set(false);

                    yield false;
                }
                case WRITE_FAILED -> {
                    writeFailed.set(true);

                    yield false;
                }
            });

        if (finished) {
            return reachedAgent.get();
        }

        if (writeFailed.get()) {
            agentJobFailer.fail(
                agentJobId, agentJobResumeId,
                "the outcome of request %s could not be written to its sub-workflow batch".formatted(requestId));

            return false;
        }

        if (recorded.get()) {
            log.error(
                "Recorded request {} of agent job {} and suspend {} but gave up claiming its resume after {} " +
                    "conflicting updates; the next event of the agent re-drives it",
                requestId, agentJobId, agentJobResumeId, VersionedWriteRetries.MAX_ATTEMPTS);
        } else {
            log.error(
                "Gave up recording request {} of agent job {} and suspend {} after {} conflicting updates", requestId,
                agentJobId, agentJobResumeId, VersionedWriteRetries.MAX_ATTEMPTS);
        }

        return recorded.get();
    }

    /**
     * One attempt of {@link #record} against a freshly loaded agent job. Every write is versioned, so a write made from
     * a copy that someone else has changed since fails, and the next attempt re-reads.
     */
    private Attempt recordOnce(
        long agentJobId, String agentJobResumeId, String requestId, @Nullable Long childJobId,
        Job.@Nullable Status childStatus, @Nullable String error) {

        Job agentJob = jobService.getJob(agentJobId);

        if (!isWaitingOn(agentJob, agentJobResumeId)) {
            return Attempt.IGNORED;
        }

        Optional<SubflowBatch> subflowBatchOptional = SubflowBatch.fetch(agentJob);

        if (subflowBatchOptional.isEmpty()) {
            // The agent waits on a batch suspend (the event has a request id) but its ledger is missing or unreadable,
            // so no event can ever close it.

            agentJobFailer.fail(
                agentJobId, agentJobResumeId,
                "its sub-workflow batch is missing or unreadable, so request %s cannot be recorded".formatted(
                    requestId));

            return Attempt.FAILED;
        }

        Long taskExecutionResumeId = MapUtils.getLong(
            agentJob.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            agentJobFailer.fail(agentJobId, agentJobResumeId, missingTaskExecutionResumeIdReason());

            return Attempt.FAILED;
        }

        SubflowBatch subflowBatch = subflowBatchOptional.get();

        SubflowBatch.Entry entry = subflowBatch.entries()
            .get(requestId);

        boolean unknownRequest = entry == null;

        if (unknownRequest) {
            log.warn(
                "The sub-workflow batch of agent job {} for suspend {} has no request {}; only healing its ended " +
                    "entries",
                agentJobId, agentJobResumeId, requestId);
        } else if (childJobId != null && entry.childJobId() != null && !childJobId.equals(entry.childJobId())) {
            log.warn(
                "Request {} of agent job {} and suspend {} runs as sub-workflow job {}, not {}; ignoring the event",
                requestId, agentJobId, agentJobResumeId, entry.childJobId(), childJobId);

            return Attempt.IGNORED;
        }

        if (isConsumed(agentJob, agentJobResumeId)) {
            if (!subflowBatch.isComplete() || isClaimed(agentJob, agentJobResumeId)) {
                log.debug(
                    "Agent job {} no longer waits on suspend {}; not recording request {}", agentJobId,
                    agentJobResumeId, requestId);

                return Attempt.IGNORED;
            }

            // Re-drive: the batch was closed but its resume was never claimed (a crash, a failed claim, or a closer
            // that has not claimed yet). The claim is a versioned write of the copy read here, so it only lands if
            // nobody claimed, re-suspended or otherwise changed the agent since. A claimed resume is never re-driven: a
            // STOPPED agent that carries the marker was stopped after it resumed.

            log.warn(
                "Agent job {} closed its sub-workflow batch for suspend {} but was not resumed; resuming it now",
                agentJobId, agentJobResumeId);

            return claimAndResume(agentJob, agentJobResumeId, taskExecutionResumeId, readOutcomes(subflowBatch));
        }

        SubflowBatch recordedSubflowBatch = healEndedEntries(
            subflowBatch.withDone(requestId, childJobId, childStatus, error));

        if (recordedSubflowBatch.equals(subflowBatch) && !recordedSubflowBatch.isComplete()) {
            log.debug(
                "Request {} of agent job {} and suspend {} is already recorded", requestId, agentJobId,
                agentJobResumeId);

            return Attempt.IGNORED;
        }

        recordedSubflowBatch.writeTo(agentJob);

        Map<String, Map<String, Object>> subflowOutcomes = null;

        if (recordedSubflowBatch.isComplete()) {
            subflowOutcomes = readOutcomes(recordedSubflowBatch);

            consume(agentJob, agentJobResumeId);
        }

        Job recordedAgentJob;

        try {
            recordedAgentJob = jobService.update(agentJob);
        } catch (OptimisticLockingFailureException exception) {
            log.debug(
                "Recording request {} of agent job {} lost to a concurrent update; retrying", requestId, agentJobId,
                exception);

            return Attempt.CONFLICT;
        } catch (DataAccessException exception) {
            log.warn(
                "Failed to record request {} of agent job {} and suspend {}; retrying", requestId, agentJobId,
                agentJobResumeId, exception);

            return Attempt.WRITE_FAILED;
        } catch (RuntimeException exception) {
            log.error(
                "Failed to record request {} of agent job {} and suspend {}", requestId, agentJobId,
                agentJobResumeId, exception);

            return Attempt.FAILED;
        }

        if (subflowOutcomes == null) {
            // An unknown request recorded nothing of its own; the write only saved the healed entries.

            return unknownRequest ? Attempt.IGNORED : Attempt.RECORDED;
        }

        Attempt claimAttempt = claimAndResume(
            recordedAgentJob, agentJobResumeId, taskExecutionResumeId, subflowOutcomes);

        return claimAttempt == Attempt.CONFLICT ? Attempt.RECORDED_THEN_CONFLICT : claimAttempt;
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
            agentJobFailer.fail(agentJobId, agentJobResumeId, missingTaskExecutionResumeIdReason());

            return false;
        }

        Map<String, Object> updatedMetadata = new HashMap<>(agentJobMetadata);

        updatedMetadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, agentJobResumeId);
        updatedMetadata.remove(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID);

        agentJob.setMetadata(updatedMetadata);

        Instant endDate = agentJob.getEndDate();
        Job consumedAgentJob;

        try {
            consumedAgentJob = jobService.update(agentJob);
        } catch (OptimisticLockingFailureException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.error("Failed to claim the resume of agent job {} for suspend {}", agentJobId, agentJobResumeId,
                exception);

            return false;
        }

        if (!jobService.tryClaimResume(consumedAgentJob)) {
            log.warn("Lost the resume claim for agent job {} and suspend {}", agentJobId, agentJobResumeId);

            return false;
        }

        try {
            jobFacade.resumeClaimedJob(agentJobId, taskExecutionResumeId, subflowOutcome.toResumeData());
        } catch (RuntimeException exception) {
            log.error(
                "Claimed the resume of agent job {} for suspend {} but failed to dispatch it; setting it back to " +
                    "STOPPED so a user can cancel it",
                agentJobId, agentJobResumeId, exception);

            rollBackLegacyClaim(agentJobId, agentJobResumeId, consumedAgentJob.getVersion(), endDate);

            return false;
        }

        return true;
    }

    /**
     * Sets a legacy agent back to {@code STOPPED} after its claimed resume could not be dispatched, keeping its
     * consumed marker. {@link JobService#tryClaimResume} bumps the version by one without returning the job, so the
     * rollback re-reads the job and writes only when it is exactly the claimed copy; any other change means something
     * already runs it. A legacy child's outcome is not stored, so a later duplicate does not re-drive the resume; the
     * stopped agent can be cancelled.
     */
    private void rollBackLegacyClaim(
        long agentJobId, String agentJobResumeId, int consumedVersion, @Nullable Instant endDate) {

        try {
            Job claimedAgentJob = jobService.getJob(agentJobId);

            if (claimedAgentJob.getVersion() != consumedVersion + 1 ||
                claimedAgentJob.getStatus() != Job.Status.STARTED ||
                !isConsumed(claimedAgentJob, agentJobResumeId)) {

                log.error(
                    "Agent job {} changed after its resume for suspend {} was claimed; not setting it back to STOPPED",
                    agentJobId, agentJobResumeId);

                return;
            }

            claimedAgentJob.setEndDate(endDate);
            claimedAgentJob.setStatus(Job.Status.STOPPED);

            jobService.update(claimedAgentJob);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to set agent job {} back to STOPPED after its resume for suspend {} could not be dispatched; " +
                    "it shows as running until a user stops it",
                agentJobId, agentJobResumeId, exception);
        }
    }

    /**
     * Claims the resume of a closed batch and dispatches it. The claim is one versioned write of {@code agentJob}: it
     * sets the job {@code STARTED}, clears its end date (as {@link JobService#tryClaimResume} does) and marks the
     * resume id claimed, so the claim never exists without its marker and never lands on a copy that is out of date.
     *
     * @return {@link Attempt#RESUMED}, {@link Attempt#CONFLICT} when the copy was out of date (the caller re-reads), or
     *         {@link Attempt#FAILED}
     */
    private Attempt claimAndResume(
        Job agentJob, String agentJobResumeId, long taskExecutionResumeId,
        Map<String, Map<String, Object>> subflowOutcomes) {

        long agentJobId = Objects.requireNonNull(agentJob.getId());

        Map<String, Object> agentJobMetadata = new HashMap<>(agentJob.getMetadata());

        agentJobMetadata.put(MetadataConstants.CLAIMED_JOB_RESUME_ID, agentJobResumeId);

        Instant endDate = agentJob.getEndDate();

        agentJob.setMetadata(agentJobMetadata);
        agentJob.setEndDate(null);
        agentJob.setStatus(Job.Status.STARTED);

        Job claimedAgentJob;

        try {
            claimedAgentJob = jobService.update(agentJob);
        } catch (OptimisticLockingFailureException exception) {
            log.debug(
                "Lost the resume claim of agent job {} for suspend {} to a concurrent update", agentJobId,
                agentJobResumeId, exception);

            return Attempt.CONFLICT;
        } catch (RuntimeException exception) {
            log.error(
                "Failed to claim the resume of agent job {} for suspend {}; the batch is closed, so the agent stays " +
                    "STOPPED until a duplicate sub-workflow event re-drives the resume or a user cancels the job",
                agentJobId, agentJobResumeId, exception);

            return Attempt.FAILED;
        }

        try {
            jobFacade.resumeClaimedJob(
                agentJobId, taskExecutionResumeId, Map.of(MetadataConstants.SUBFLOW_OUTCOMES, subflowOutcomes));
        } catch (RuntimeException exception) {
            log.error(
                "Claimed the resume of agent job {} for suspend {} but failed to dispatch it; releasing the claim so " +
                    "a duplicate sub-workflow event re-drives the resume",
                agentJobId, agentJobResumeId, exception);

            releaseClaim(claimedAgentJob, agentJobResumeId, endDate);

            return Attempt.FAILED;
        }

        return Attempt.RESUMED;
    }

    /**
     * Undoes the claim of a resume that could not be dispatched: one versioned write of the claimed copy sets the agent
     * back to {@code STOPPED}, restores its end date and removes the claimed marker, while the consumed marker stays.
     * The closed, unclaimed batch is then re-driven by the next event of any of its children. When the write fails
     * (something changed the agent since the claim, or the store is down), the agent is left as it is.
     */
    private void releaseClaim(Job claimedAgentJob, String agentJobResumeId, @Nullable Instant endDate) {
        Map<String, Object> agentJobMetadata = new HashMap<>(claimedAgentJob.getMetadata());

        agentJobMetadata.remove(MetadataConstants.CLAIMED_JOB_RESUME_ID);

        claimedAgentJob.setMetadata(agentJobMetadata);
        claimedAgentJob.setEndDate(endDate);
        claimedAgentJob.setStatus(Job.Status.STOPPED);

        try {
            jobService.update(claimedAgentJob);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to release the resume claim of agent job {} for suspend {} after its dispatch failed; it " +
                    "shows as running until a user stops it",
                claimedAgentJob.getId(), agentJobResumeId, exception);
        }
    }

    private static String missingTaskExecutionResumeIdReason() {
        return "it has no " + MetadataConstants.TASK_EXECUTION_RESUME_ID + ", so it cannot be resumed";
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
            if (isConsumed(agentJob, agentJobResumeId)) {
                log.debug(
                    "Agent job {} already resumed from suspend {}; ignoring a late sub-workflow event",
                    agentJob.getId(), agentJobResumeId);
            } else {
                log.warn(
                    "Agent job {} is {} (expected STOPPED); not recording its sub-workflow for suspend {}",
                    agentJob.getId(), agentJob.getStatus(), agentJobResumeId);
            }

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
}
