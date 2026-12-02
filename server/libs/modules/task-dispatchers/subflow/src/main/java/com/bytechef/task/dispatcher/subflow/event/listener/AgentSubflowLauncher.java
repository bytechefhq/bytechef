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

import static com.bytechef.platform.component.definition.ai.agent.AgentSubflowMessages.LOST_REQUEST_ERROR;

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Starts the sub-workflows an agent job suspended for. A batch suspend
 * ({@link SubflowRequestConstants#PENDING_SUBFLOWS} with the markers of a batch) starts one child per request under one
 * claim, which also writes the batch's {@link SubflowBatch} ledger; a child that cannot be started is recorded in the
 * ledger as failed. A single request ({@link SubflowRequestConstants#PENDING_SUBFLOW}, written by agents before batches
 * and by a batch cap of 1) starts one child without a ledger, which resumes the agent with its flat outcome.
 *
 * @author Ivica Cardic
 */
public class AgentSubflowLauncher implements ApplicationEventListener {

    private static final Logger log = LoggerFactory.getLogger(AgentSubflowLauncher.class);

    private static final int MAX_RECORD_ATTEMPTS = 3;

    private final AgentJobFailer agentJobFailer;
    private final AgentJobResumer agentJobResumer;
    private final ChildJobPrincipalFactory childJobPrincipalFactory;
    private final JobService jobService;
    private final int maxDepth;
    private final SubflowJobStopper subflowJobStopper;
    private final TaskStateFacade taskStateFacade;

    @SuppressFBWarnings("EI2")
    public AgentSubflowLauncher(
        ApplicationEventPublisher eventPublisher, ChildJobPrincipalFactory childJobPrincipalFactory,
        JobFacade jobFacade, ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService,
        int maxDepth, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage,
        TaskStateFacade taskStateFacade) {

        Validate.isTrue(maxDepth >= 1, "maxDepth must be at least 1, was %d", maxDepth);

        this.agentJobFailer = new AgentJobFailer(eventPublisher, jobService);
        this.agentJobResumer = new AgentJobResumer(
            agentJobFailer, jobFacade, jobService,
            new SubflowOutcomeReader(jobService, taskExecutionService, taskFileStorage));
        this.childJobPrincipalFactory = childJobPrincipalFactory;
        this.jobService = jobService;
        this.maxDepth = maxDepth;
        this.subflowJobStopper = new SubflowJobStopper(jobFacade, jobResumeFacadeProvider, jobService);
        this.taskStateFacade = taskStateFacade;
    }

    public static String tooDeepError(int maxDepth) {
        return "Error: " + tooDeepMessage(maxDepth);
    }

    public static String tooDeepMessage(int maxDepth) {
        return "the chain of agent-to-agent calls exceeded the maximum nesting depth of " + maxDepth
            + "; the target agent may call back into an agent already running in this chain.";
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (!(applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent) ||
            jobStatusApplicationEvent.getStatus() != Job.Status.STOPPED || !jobStatusApplicationEvent.isSuspended()) {

            return;
        }

        long jobId = jobStatusApplicationEvent.getJobId();

        try {
            if (cancelSuspendOfEndedAgentSubflow(jobId)) {
                return;
            }

            launchSubflow(jobId);
        } catch (RuntimeException exception) {
            log.error("Failed to handle the suspend of agent job {}", jobId, exception);
        }
    }

    /**
     * The agent's cancel is written before it reads the child and the child's suspend before this event, so one of the
     * two always sees the other.
     */
    private boolean cancelSuspendOfEndedAgentSubflow(long jobId) {
        Job job = jobService.getJob(jobId);

        Optional<AgentSubflowLink> agentSubflowLinkOptional = AgentSubflowLink.fromMetadata(job.getMetadata());

        if (agentSubflowLinkOptional.isEmpty() || !isAgentCancelledOrFailed(agentSubflowLinkOptional.get())) {
            return false;
        }

        AgentSubflowLink agentSubflowLink = agentSubflowLinkOptional.get();

        log.info(
            "Sub-workflow job {} suspended after its agent job {} was cancelled or failed; cancelling it", jobId,
            agentSubflowLink.agentJobId());

        subflowJobStopper.stop(agentSubflowLink.agentJobId(), jobId);

        return true;
    }

    private boolean isAgentCancelledOrFailed(AgentSubflowLink agentSubflowLink) {
        Optional<Job> agentJobOptional = jobService.fetchJob(agentSubflowLink.agentJobId());

        if (agentJobOptional.isEmpty()) {
            return false;
        }

        Job agentJob = agentJobOptional.get();

        if (agentJob.getStatus() == Job.Status.FAILED) {
            return true;
        }

        return agentJob.getStatus() == Job.Status.CANCELLED &&
            Objects.equals(
                agentSubflowLink.agentJobResumeId(), agentJob.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID));
    }

    private void launchSubflow(long agentJobId) {
        Job agentJob = jobService.getJob(agentJobId);

        String agentJobResumeId = MapUtils.getString(agentJob.getMetadata(), MetadataConstants.JOB_RESUME_ID);

        if (agentJobResumeId == null ||
            Objects.equals(
                agentJobResumeId, agentJob.getMetadata(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID))
            ||
            Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID))) {

            return;
        }

        Suspend suspend;

        try {
            suspend = fetchSuspend(agentJobResumeId);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to read the sub-workflow request of agent job {} for suspend {}", agentJobId, agentJobResumeId,
                exception);

            resumeWithFailure(agentJobId, agentJobResumeId, LOST_REQUEST_ERROR);

            return;
        }

        if (ToolSuspension.isSubflowBatch(suspend)) {
            launchSubflowBatch(agentJob, agentJobResumeId, Objects.requireNonNull(suspend));
        } else {
            launchSingleSubflow(agentJob, agentJobResumeId, suspend);
        }
    }

    private void launchSingleSubflow(Job agentJob, String agentJobResumeId, @Nullable Suspend suspend) {
        long agentJobId = Objects.requireNonNull(agentJob.getId());

        PendingSubflowRequest pendingSubflowRequest;

        try {
            pendingSubflowRequest = suspend == null
                ? null
                : MapUtils.get(
                    suspend.continueParameters(), SubflowRequestConstants.PENDING_SUBFLOW,
                    PendingSubflowRequest.class);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to read the sub-workflow request of agent job {} for suspend {}", agentJobId, agentJobResumeId,
                exception);

            resumeWithFailure(agentJobId, agentJobResumeId, LOST_REQUEST_ERROR);

            return;
        }

        if (pendingSubflowRequest == null) {
            if (JobSuspends.isSuspendedForSubflow(agentJob)) {
                log.error(
                    "Agent job {} suspended for a sub-workflow but no request was stored for suspend {}", agentJobId,
                    agentJobResumeId);

                resumeWithFailure(agentJobId, agentJobResumeId, LOST_REQUEST_ERROR);
            }

            return;
        }

        int depth = getChildDepth(agentJob);

        if (depth > maxDepth) {
            log.warn(
                "Refusing to launch a sub-workflow for agent job {}: depth {} would exceed the maximum of {}",
                agentJobId, depth, maxDepth);

            resumeWithFailure(agentJobId, agentJobResumeId, tooDeepError(maxDepth));

            return;
        }

        if (!claimLaunch(agentJob, agentJobResumeId, null)) {
            return;
        }

        long subflowJobId;

        try {
            subflowJobId = childJobPrincipalFactory.createPrincipalLinkedJob(
                agentJobId,
                createJobParameters(
                    pendingSubflowRequest, new AgentSubflowLink(agentJobId, agentJobResumeId, null), depth));
        } catch (RuntimeException exception) {
            log.error(
                "Failed to launch sub-workflow '{}' for agent job {}", pendingSubflowRequest.workflowId(), agentJobId,
                exception);

            resumeWithFailure(agentJobId, agentJobResumeId, couldNotStartError(pendingSubflowRequest, exception));

            return;
        }

        if (log.isDebugEnabled()) {
            log.debug("Launched sub-workflow job {} for suspended agent job {}", subflowJobId, agentJobId);
        }

        // The child has started, so a failure to record it is not a failure to start it: the child still resumes the
        // agent when it ends, and only cancelling the agent cannot reach it.

        try {
            recordSubflowJob(agentJobId, agentJobResumeId, subflowJobId);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to record sub-workflow job {} on agent job {}; cancelling the agent will not stop it",
                subflowJobId, agentJobId, exception);
        }
    }

    /**
     * Launches every request of a batch suspend. One claim writes the launch marker and the ledger with every request
     * pending, so a child that finishes at once finds its siblings still open. Then each child is created, and one
     * write records the ids of the created children together with every request that could not be started (or every
     * request, when the batch is too deep) as failed.
     */
    private void launchSubflowBatch(Job agentJob, String agentJobResumeId, Suspend suspend) {
        long agentJobId = Objects.requireNonNull(agentJob.getId());

        List<PendingSubflowRequest> pendingSubflowRequests;

        try {
            pendingSubflowRequests = readPendingSubflowRequests(suspend);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to read the sub-workflow requests of agent job {} for suspend {}", agentJobId,
                agentJobResumeId, exception);

            resumeWithFailure(agentJobId, agentJobResumeId, LOST_REQUEST_ERROR);

            return;
        }

        List<String> requestIds = pendingSubflowRequests.stream()
            .map(pendingSubflowRequest -> Objects.requireNonNull(pendingSubflowRequest.requestId()))
            .toList();

        if (!claimLaunch(agentJob, agentJobResumeId, SubflowBatch.pending(agentJobResumeId, requestIds))) {
            return;
        }

        int depth = getChildDepth(agentJob);

        if (depth > maxDepth) {
            log.warn(
                "Refusing to launch {} sub-workflows for agent job {}: depth {} would exceed the maximum of {}",
                requestIds.size(), agentJobId, depth, maxDepth);

            Map<String, String> depthErrors = new LinkedHashMap<>();

            for (String requestId : requestIds) {
                depthErrors.put(requestId, tooDeepError(maxDepth));
            }

            recordLaunch(agentJobId, agentJobResumeId, Map.of(), depthErrors);

            return;
        }

        Map<String, Long> childJobIds = new LinkedHashMap<>();
        Map<String, String> launchErrors = new LinkedHashMap<>();

        for (PendingSubflowRequest pendingSubflowRequest : pendingSubflowRequests) {
            String requestId = Objects.requireNonNull(pendingSubflowRequest.requestId());

            try {
                long childJobId = childJobPrincipalFactory.createPrincipalLinkedJob(
                    agentJobId,
                    createJobParameters(
                        pendingSubflowRequest, new AgentSubflowLink(agentJobId, agentJobResumeId, requestId), depth));

                if (log.isDebugEnabled()) {
                    log.debug(
                        "Launched sub-workflow job {} for request {} of suspended agent job {}", childJobId, requestId,
                        agentJobId);
                }

                childJobIds.put(requestId, childJobId);
            } catch (RuntimeException exception) {
                log.error(
                    "Failed to launch sub-workflow '{}' for request {} of agent job {}",
                    pendingSubflowRequest.workflowId(), requestId, agentJobId, exception);

                launchErrors.put(requestId, couldNotStartError(pendingSubflowRequest, exception));
            }
        }

        recordLaunch(agentJobId, agentJobResumeId, childJobIds, launchErrors);
    }

    /**
     * Records the outcome of the launch in the batch's ledger with one versioned write: the id of each created child,
     * so cancelling the agent can stop it, and each request that could not be started as done with its error, which the
     * agent gets as that call's failed outcome (the same entry the completion gate writes for an error). An entry a
     * completion has already marked done keeps its state.
     * <p>
     * If the agent no longer waits on this suspend (it was cancelled, or its resume id was consumed or replaced while
     * the children were created), the cancel could not see these children, so every created child that is still running
     * is stopped here. If the write leaves every entry done (no child was started, or the started ones have already
     * ended), no completion is left to close the batch, so the completion gate is asked to close it here.
     */
    private void recordLaunch(
        long agentJobId, String agentJobResumeId, Map<String, Long> childJobIds, Map<String, String> launchErrors) {

        try {
            writeLaunch(agentJobId, agentJobResumeId, childJobIds, launchErrors);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to record the launch of agent job {} and suspend {}: sub-workflow jobs {} and launch " +
                    "failures {} may not be in its batch; failing the agent",
                agentJobId, agentJobResumeId, childJobIds.values(), launchErrors, exception);

            giveUpOnLaunch(
                agentJobId, agentJobResumeId, childJobIds,
                "the launch of its sub-workflows could not be recorded: " + SubflowOutcomeReader.describe(exception));
        }
    }

    /**
     * Gives up on a launch whose outcome cannot be written to the batch. The agent is failed first, since without the
     * ledger no completion can close its batch; a failed agent also ignores the stop events of its children, so each of
     * them cannot record an outcome against the broken ledger. Then every created child is stopped, since the ledger
     * may not hold its id and the failure listener would not find it; this also covers an agent that was cancelled
     * meanwhile, whose cancel could not see these children.
     */
    private void giveUpOnLaunch(
        long agentJobId, String agentJobResumeId, Map<String, Long> childJobIds, String reason) {

        agentJobFailer.fail(agentJobId, agentJobResumeId, reason);

        for (Long childJobId : childJobIds.values()) {
            subflowJobStopper.stop(agentJobId, childJobId);
        }
    }

    private void writeLaunch(
        long agentJobId, String agentJobResumeId, Map<String, Long> childJobIds, Map<String, String> launchErrors) {

        boolean finished = VersionedWriteRetries.retry(
            () -> "recording the launch of agent job %d and suspend %s".formatted(agentJobId, agentJobResumeId),
            attempt -> {
                Job agentJob = jobService.getJob(agentJobId);

                Optional<SubflowBatch> subflowBatchOptional = SubflowBatch.fetch(agentJob);

                if (!isWaitingOn(agentJob, agentJobResumeId)) {
                    stopUnfinishedChildJobs(
                        agentJob, agentJobResumeId, subflowBatchOptional.orElse(null), childJobIds);

                    return true;
                }

                if (subflowBatchOptional.isEmpty()) {
                    log.error(
                        "Agent job {} waits on suspend {} but has lost its sub-workflow batch; sub-workflow jobs {} " +
                            "and launch failures {} are not recorded",
                        agentJobId, agentJobResumeId, childJobIds.values(), launchErrors.keySet());

                    giveUpOnLaunch(
                        agentJobId, agentJobResumeId, childJobIds,
                        "it lost its sub-workflow batch while the sub-workflows were launched");

                    return true;
                }

                SubflowBatch subflowBatch = subflowBatchOptional.get();

                for (Map.Entry<String, Long> childJobId : childJobIds.entrySet()) {
                    subflowBatch = subflowBatch.withChildJobId(childJobId.getKey(), childJobId.getValue());
                }

                for (Map.Entry<String, String> launchError : launchErrors.entrySet()) {
                    subflowBatch = subflowBatch.withDone(launchError.getKey(), null, null, launchError.getValue());
                }

                subflowBatch.writeTo(agentJob);

                try {
                    jobService.update(agentJob);
                } catch (OptimisticLockingFailureException exception) {
                    return false;
                }

                if (!launchErrors.isEmpty() && subflowBatch.isComplete()) {
                    closeLaunchedBatch(agentJobId, agentJobResumeId, launchErrors);
                }

                return true;
            });

        if (!finished) {
            log.error(
                "Could not record the launch of agent job {} and suspend {}: sub-workflow jobs {} and launch " +
                    "failures {} are not in its batch; failing the agent",
                agentJobId, agentJobResumeId, childJobIds.values(), launchErrors);

            giveUpOnLaunch(
                agentJobId, agentJobResumeId, childJobIds,
                "the launch of its sub-workflows could not be recorded after %d attempts".formatted(
                    VersionedWriteRetries.MAX_ATTEMPTS));
        }
    }

    /**
     * Closes a batch the launch write completed. The gate's record of an entry that is already done changes nothing in
     * the ledger, but on a complete ledger it consumes the resume id and resumes the agent, retrying on conflicts and
     * re-driving a close that someone else left unclaimed, exactly as for the completion that ends a batch.
     */
    private void closeLaunchedBatch(long agentJobId, String agentJobResumeId, Map<String, String> launchErrors) {
        Map.Entry<String, String> launchError = launchErrors.entrySet()
            .iterator()
            .next();

        if (agentJobResumer.record(
            agentJobId, agentJobResumeId, launchError.getKey(), null, null, launchError.getValue())) {

            return;
        }

        // A completion that ended at the same moment may have closed the batch itself.

        Job agentJob = jobService.getJob(agentJobId);

        boolean consumed = Objects.equals(
            agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));

        if (consumed && (agentJob.getStatus() != Job.Status.STOPPED ||
            Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CLAIMED_JOB_RESUME_ID)))) {

            log.debug(
                "The batch of agent job {} for suspend {} was closed by a completion", agentJobId, agentJobResumeId);

            return;
        }

        log.error(
            "Agent job {} has a complete sub-workflow batch for suspend {}, but it could not be resumed; failing it",
            agentJobId, agentJobResumeId);

        agentJobFailer.fail(
            agentJobId, agentJobResumeId, "its sub-workflow batch is complete but the agent could not be resumed");
    }

    private void stopUnfinishedChildJobs(
        Job agentJob, String agentJobResumeId, @Nullable SubflowBatch subflowBatch, Map<String, Long> childJobIds) {

        Set<String> doneRequestIds = new HashSet<>();

        if (subflowBatch != null) {
            subflowBatch.entries()
                .forEach((requestId, entry) -> {
                    if (entry.state() == SubflowBatch.State.DONE) {
                        doneRequestIds.add(requestId);
                    }
                });
        }

        for (Map.Entry<String, Long> childJobId : childJobIds.entrySet()) {
            if (doneRequestIds.contains(childJobId.getKey())) {
                continue;
            }

            log.info(
                "Agent job {} ({}) no longer waits on suspend {} while its sub-workflow job {} was launched; " +
                    "stopping it",
                agentJob.getId(), agentJob.getStatus(), agentJobResumeId, childJobId.getValue());

            subflowJobStopper.stop(Objects.requireNonNull(agentJob.getId()), childJobId.getValue());
        }
    }

    private void recordSubflowJob(long agentJobId, String agentJobResumeId, long subflowJobId) {
        boolean finished = VersionedWriteRetries.retry(
            MAX_RECORD_ATTEMPTS,
            () -> "recording sub-workflow job %d on agent job %d".formatted(subflowJobId, agentJobId), attempt -> {
                Job agentJob = jobService.getJob(agentJobId);

                if (!isWaitingOn(agentJob, agentJobResumeId)) {
                    log.info(
                        "Agent job {} ({}) no longer waits on suspend {} while its sub-workflow job {} was launched; " +
                            "stopping it unless it has ended",
                        agentJobId, agentJob.getStatus(), agentJobResumeId, subflowJobId);

                    subflowJobStopper.stop(agentJobId, subflowJobId);

                    return true;
                }

                JobSuspends.setSubflowJob(agentJob, subflowJobId);

                try {
                    jobService.update(agentJob);
                } catch (OptimisticLockingFailureException exception) {
                    return false;
                }

                return true;
            });

        if (!finished) {
            log.error(
                "Could not record sub-workflow job {} on agent job {}; cancelling the agent will not stop it",
                subflowJobId, agentJobId);
        }
    }

    private static boolean isWaitingOn(Job agentJob, String agentJobResumeId) {
        return JobSuspends.isAwaitingSubflow(agentJob) &&
            Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.JOB_RESUME_ID)) &&
            !Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));
    }

    /**
     * Claims the launch of the suspend with one versioned write, which for a batch also stores its ledger. A conflict
     * re-reads the agent: a concurrent launcher that has claimed the suspend, or an agent that no longer waits on it,
     * means nothing is launched here; any other concurrent write (a label, a heal) is retried on the fresh job. A write
     * that fails for another reason fails the agent, since no later event would launch its sub-workflows.
     */
    private boolean claimLaunch(Job agentJob, String agentJobResumeId, @Nullable SubflowBatch subflowBatch) {
        long agentJobId = Objects.requireNonNull(agentJob.getId());
        AtomicReference<Job> currentAgentJob = new AtomicReference<>(agentJob);
        AtomicBoolean claimed = new AtomicBoolean();
        AtomicReference<RuntimeException> failure = new AtomicReference<>();

        boolean finished = VersionedWriteRetries.retry(
            () -> "claiming the sub-workflow launch of agent job %d and suspend %s".formatted(
                agentJobId, agentJobResumeId),
            attempt -> {
                Job claimingAgentJob = currentAgentJob.get();

                if (attempt > 1) {
                    claimingAgentJob = jobService.getJob(agentJobId);

                    currentAgentJob.set(claimingAgentJob);

                    if (Objects.equals(
                        agentJobResumeId,
                        claimingAgentJob.getMetadata(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID)) ||
                        !isWaitingOn(claimingAgentJob, agentJobResumeId)) {

                        log.info(
                            "Lost the sub-workflow launch for agent job {} and suspend {} to a concurrent update",
                            agentJobId, agentJobResumeId);

                        return true;
                    }
                }

                Map<String, Object> agentJobMetadata = new HashMap<>(claimingAgentJob.getMetadata());

                agentJobMetadata.put(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID, agentJobResumeId);

                claimingAgentJob.setMetadata(agentJobMetadata);

                if (subflowBatch != null) {
                    subflowBatch.writeTo(claimingAgentJob);
                }

                try {
                    jobService.update(claimingAgentJob);
                } catch (OptimisticLockingFailureException exception) {
                    return false;
                } catch (RuntimeException exception) {
                    failure.set(exception);

                    return true;
                }

                claimed.set(true);

                return true;
            });

        if (claimed.get()) {
            return true;
        }

        RuntimeException exception = failure.get();

        if (exception != null) {
            log.error(
                "Failed to claim the sub-workflow launch for agent job {} and suspend {}; failing the agent",
                agentJobId, agentJobResumeId, exception);

            agentJobFailer.fail(
                agentJobId, agentJobResumeId,
                "the launch of its sub-workflows could not be claimed: " + SubflowOutcomeReader.describe(exception));
        } else if (!finished) {
            log.error(
                "Could not claim the sub-workflow launch for agent job {} and suspend {} after {} attempts; failing " +
                    "the agent",
                agentJobId, agentJobResumeId, VersionedWriteRetries.MAX_ATTEMPTS);

            agentJobFailer.fail(
                agentJobId, agentJobResumeId, "the launch of its sub-workflows could not be claimed");
        }

        return false;
    }

    private void resumeWithFailure(long agentJobId, String agentJobResumeId, String error) {
        if (!agentJobResumer.resume(agentJobId, agentJobResumeId, new SubflowOutcome.Failed(error))) {
            log.error(
                "Could not hand the failure '{}' back to agent job {} for suspend {}; failing the agent", error,
                agentJobId, agentJobResumeId);

            agentJobFailer.fail(agentJobId, agentJobResumeId, error);
        }
    }

    private int getChildDepth(Job agentJob) {
        return MapUtils.getInteger(agentJob.getMetadata(), SubflowRequestConstants.SUBFLOW_DEPTH, 0) + 1;
    }

    private static String couldNotStartError(
        PendingSubflowRequest pendingSubflowRequest, RuntimeException exception) {

        return "Error: could not start sub-workflow '%s': %s".formatted(
            pendingSubflowRequest.workflowId(), SubflowOutcomeReader.describe(exception));
    }

    private static JobParametersDTO createJobParameters(
        PendingSubflowRequest pendingSubflowRequest, AgentSubflowLink agentSubflowLink, int depth) {

        Map<String, Object> subflowInputs = new HashMap<>();

        subflowInputs.put(pendingSubflowRequest.inputsName(), pendingSubflowRequest.inputs());
        subflowInputs.put(JobInputConstants.TRIGGER_NAME_INPUT, pendingSubflowRequest.inputsName());

        Map<String, Object> subflowMetadata = new HashMap<>(agentSubflowLink.toMetadata());

        subflowMetadata.put(SubflowRequestConstants.SUBFLOW_DEPTH, depth);

        return new JobParametersDTO(pendingSubflowRequest.workflowId(), subflowInputs, subflowMetadata);
    }

    private @Nullable Suspend fetchSuspend(String agentJobResumeId) {
        Optional<Object> suspendValue = taskStateFacade.fetchValue(JobResumeId.parse(agentJobResumeId));

        return suspendValue.map(value -> ConvertUtils.convertValue(value, Suspend.class))
            .orElse(null);
    }

    /**
     * The requests of a batch suspend. Read back from the task state they are maps, not {@link PendingSubflowRequest}
     * records. Each must carry a request id, and no id may repeat, since the ledger and the agent key every outcome by
     * it.
     */
    private static List<PendingSubflowRequest> readPendingSubflowRequests(Suspend suspend) {
        Map<String, ?> continueParameters = suspend.continueParameters();

        if (!(continueParameters.get(SubflowRequestConstants.PENDING_SUBFLOWS) instanceof List<?> pendingSubflows) ||
            pendingSubflows.isEmpty()) {

            throw new IllegalStateException("The batch suspend has no sub-workflow requests");
        }

        List<PendingSubflowRequest> pendingSubflowRequests = new ArrayList<>();
        Set<String> requestIds = new HashSet<>();

        for (Object pendingSubflow : pendingSubflows) {
            PendingSubflowRequest pendingSubflowRequest = ConvertUtils.convertValue(
                pendingSubflow, PendingSubflowRequest.class);

            String requestId = pendingSubflowRequest.requestId();

            if (requestId == null || !requestIds.add(requestId)) {
                throw new IllegalStateException(
                    "The batch suspend has a sub-workflow request without a unique request id: " + requestId);
            }

            pendingSubflowRequests.add(pendingSubflowRequest);
        }

        return pendingSubflowRequests;
    }
}
