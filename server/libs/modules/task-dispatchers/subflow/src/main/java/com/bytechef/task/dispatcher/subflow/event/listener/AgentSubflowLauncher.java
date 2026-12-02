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
import java.util.concurrent.ThreadLocalRandom;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final int MAX_STOP_SUBFLOW_ATTEMPTS = 5;

    private final AgentJobResumer agentJobResumer;
    private final ChildJobPrincipalFactory childJobPrincipalFactory;
    private final JobFacade jobFacade;
    private final JobResumeFacade jobResumeFacade;
    private final JobService jobService;
    private final int maxDepth;
    private final TaskStateFacade taskStateFacade;

    @SuppressFBWarnings("EI2")
    public AgentSubflowLauncher(
        ChildJobPrincipalFactory childJobPrincipalFactory, JobFacade jobFacade, JobResumeFacade jobResumeFacade,
        JobService jobService, int maxDepth, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage,
        TaskStateFacade taskStateFacade) {

        Validate.isTrue(maxDepth >= 1, "maxDepth must be at least 1, was %d", maxDepth);

        this.agentJobResumer = new AgentJobResumer(
            jobFacade, jobService, new SubflowOutcomeReader(jobService, taskExecutionService, taskFileStorage));
        this.childJobPrincipalFactory = childJobPrincipalFactory;
        this.jobFacade = jobFacade;
        this.jobResumeFacade = jobResumeFacade;
        this.jobService = jobService;
        this.maxDepth = maxDepth;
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
            if (cancelSuspendOfCancelledAgentSubflow(jobId)) {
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
    private boolean cancelSuspendOfCancelledAgentSubflow(long jobId) {
        Job job = jobService.getJob(jobId);

        Optional<AgentSubflowLink> agentSubflowLinkOptional = AgentSubflowLink.fromMetadata(job.getMetadata());

        if (agentSubflowLinkOptional.isEmpty() || !isAgentCancelled(agentSubflowLinkOptional.get())) {
            return false;
        }

        log.info(
            "Sub-workflow job {} suspended after its agent job {} was cancelled; cancelling it", jobId,
            agentSubflowLinkOptional.get()
                .agentJobId());

        cancelOrStopSubflowJob(jobId);

        return true;
    }

    private boolean isAgentCancelled(AgentSubflowLink agentSubflowLink) {
        Optional<Job> agentJobOptional = jobService.fetchJob(agentSubflowLink.agentJobId());

        if (agentJobOptional.isEmpty()) {
            return false;
        }

        Job agentJob = agentJobOptional.get();

        return agentJob.getStatus() == Job.Status.CANCELLED &&
            Objects.equals(
                agentSubflowLink.agentJobResumeId(), agentJob.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID));
    }

    private void cancelOrStopSubflowJob(long subflowJobId) {
        for (int attempt = 1;; attempt++) {
            try {
                cancelOrStopSubflowJobOnce(subflowJobId);

                return;
            } catch (OptimisticLockingFailureException exception) {
                if (attempt == MAX_STOP_SUBFLOW_ATTEMPTS) {
                    log.warn(
                        "Sub-workflow job {} kept changing while it was cancelled; gave up after {} attempts",
                        subflowJobId, attempt, exception);

                    return;
                }

                log.debug(
                    "Sub-workflow job {} changed while it was cancelled, attempt {}; retrying", subflowJobId, attempt);

                if (!backOff()) {
                    return;
                }
            }
        }
    }

    private void cancelOrStopSubflowJobOnce(long subflowJobId) {
        try {
            if (jobResumeFacade.cancelSuspendedJob(subflowJobId)) {
                return;
            }
        } catch (UnsupportedOperationException exception) {
            log.warn(
                "This node cannot cancel suspended sub-workflow job {}; sending it a stop instead", subflowJobId);
        }

        Job.Status subflowJobStatus = jobService.getJob(subflowJobId)
            .getStatus();

        if (subflowJobStatus == Job.Status.CREATED || subflowJobStatus == Job.Status.STARTED) {
            jobFacade.stopJob(subflowJobId);
        }
    }

    @SuppressFBWarnings(value = "PREDICTABLE_RANDOM", justification = "Jitter for a retry backoff")
    private static boolean backOff() {
        ThreadLocalRandom threadLocalRandom = ThreadLocalRandom.current();

        try {
            Thread.sleep(threadLocalRandom.nextLong(20, 101));

            return true;
        } catch (InterruptedException exception) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            return false;
        }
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

        try {
            long subflowJobId = childJobPrincipalFactory.createPrincipalLinkedJob(
                agentJobId,
                createJobParameters(
                    pendingSubflowRequest, new AgentSubflowLink(agentJobId, agentJobResumeId, null), depth));

            if (log.isDebugEnabled()) {
                log.debug("Launched sub-workflow job {} for suspended agent job {}", subflowJobId, agentJobId);
            }

            recordSubflowJob(agentJobId, agentJobResumeId, subflowJobId);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to launch sub-workflow '{}' for agent job {}", pendingSubflowRequest.workflowId(), agentJobId,
                exception);

            resumeWithFailure(agentJobId, agentJobResumeId, couldNotStartError(pendingSubflowRequest, exception));
        }
    }

    /**
     * Launches every request of a batch suspend. One claim writes the launch marker and the ledger with every request
     * pending, so a child that finishes at once finds its siblings still open; then each child is created, the ids of
     * the created children are recorded in one write, and each request that could not be started (or every request,
     * when the batch is too deep) is recorded as failed through the completion gate, which resumes the agent once the
     * last entry is done.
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

            for (String requestId : requestIds) {
                recordLaunchFailure(agentJobId, agentJobResumeId, requestId, tooDeepError(maxDepth));
            }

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

        if (!childJobIds.isEmpty()) {
            recordChildJobs(agentJobId, agentJobResumeId, childJobIds);
        }

        for (Map.Entry<String, String> launchError : launchErrors.entrySet()) {
            recordLaunchFailure(agentJobId, agentJobResumeId, launchError.getKey(), launchError.getValue());
        }
    }

    /**
     * Records the children of a batch in its ledger, so cancelling the agent can stop them. An entry a completion has
     * already marked done keeps its state. If the agent no longer waits on this suspend (it was cancelled, or its
     * resume id was consumed or replaced while the children were created), the cancel could not see these children, so
     * every created child that is still running is stopped here.
     */
    private void recordChildJobs(long agentJobId, String agentJobResumeId, Map<String, Long> childJobIds) {
        for (int attempt = 1; attempt <= MAX_RECORD_ATTEMPTS; attempt++) {
            Job agentJob = jobService.getJob(agentJobId);

            Optional<SubflowBatch> subflowBatchOptional = SubflowBatch.fetch(agentJob);

            if (!JobSuspends.isAwaitingSubflow(agentJob) ||
                !Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.JOB_RESUME_ID)) ||
                Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID))) {

                stopUnfinishedChildJobs(agentJob, agentJobResumeId, subflowBatchOptional.orElse(null), childJobIds);

                return;
            }

            if (subflowBatchOptional.isEmpty()) {
                log.error(
                    "Agent job {} waits on suspend {} but has lost its sub-workflow batch; sub-workflow jobs {} " +
                        "are not recorded",
                    agentJobId, agentJobResumeId, childJobIds.values());

                return;
            }

            SubflowBatch subflowBatch = subflowBatchOptional.get();

            for (Map.Entry<String, Long> childJobId : childJobIds.entrySet()) {
                subflowBatch = subflowBatch.withChildJobId(childJobId.getKey(), childJobId.getValue());
            }

            subflowBatch.writeTo(agentJob);

            try {
                jobService.update(agentJob);

                return;
            } catch (OptimisticLockingFailureException exception) {
                log.debug(
                    "Concurrent update while recording sub-workflow jobs {} on agent job {}, attempt {}",
                    childJobIds.values(), agentJobId, attempt);
            }
        }

        log.error(
            "Could not record sub-workflow jobs {} on agent job {}; cancelling the agent will not stop them",
            childJobIds.values(), agentJobId);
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

            try {
                stopChildJob(agentJob, agentJobResumeId, childJobId.getValue());
            } catch (RuntimeException exception) {
                log.error(
                    "Failed to stop sub-workflow job {} of agent job {}", childJobId.getValue(), agentJob.getId(),
                    exception);
            }
        }
    }

    /**
     * Cancels the child when it is suspended and stops it when it still runs, as the agent's cancel does; an ended child
     * is left as it is.
     */
    private void stopChildJob(Job agentJob, String agentJobResumeId, long childJobId) {
        log.info(
            "Agent job {} ({}) no longer waits on suspend {} while its sub-workflow job {} was launched; stopping it",
            agentJob.getId(), agentJob.getStatus(), agentJobResumeId, childJobId);

        cancelOrStopSubflowJob(childJobId);
    }

    private void recordLaunchFailure(long agentJobId, String agentJobResumeId, String requestId, String error) {
        if (!agentJobResumer.record(agentJobId, agentJobResumeId, requestId, null, null, error)) {
            log.warn(
                "The failure '{}' of request {} was not recorded on agent job {} for suspend {}", error, requestId,
                agentJobId, agentJobResumeId);
        }
    }

    private void recordSubflowJob(long agentJobId, String agentJobResumeId, long subflowJobId) {
        for (int attempt = 1; attempt <= MAX_RECORD_ATTEMPTS; attempt++) {
            Job agentJob = jobService.getJob(agentJobId);

            if (!JobSuspends.isAwaitingSubflow(agentJob) ||
                !Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.JOB_RESUME_ID)) ||
                Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID))) {

                if (agentJob.getStatus() == Job.Status.CANCELLED) {
                    log.info(
                        "Agent job {} was cancelled while its sub-workflow job {} was launched; stopping it",
                        agentJobId, subflowJobId);

                    cancelOrStopSubflowJob(subflowJobId);
                }

                return;
            }

            JobSuspends.setSubflowJob(agentJob, subflowJobId);

            try {
                jobService.update(agentJob);

                return;
            } catch (OptimisticLockingFailureException exception) {
                log.debug(
                    "Concurrent update while recording sub-workflow job {} on agent job {}, attempt {}",
                    subflowJobId, agentJobId, attempt);
            }
        }

        log.error(
            "Could not record sub-workflow job {} on agent job {}; cancelling the agent will not stop it",
            subflowJobId, agentJobId);
    }

    /**
     * Claims the launch of the suspend with one versioned write, which for a batch also stores its ledger; a concurrent
     * launcher that loses the write launches nothing.
     */
    private boolean claimLaunch(Job agentJob, String agentJobResumeId, @Nullable SubflowBatch subflowBatch) {
        Map<String, Object> agentJobMetadata = new HashMap<>(agentJob.getMetadata());

        agentJobMetadata.put(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID, agentJobResumeId);

        agentJob.setMetadata(agentJobMetadata);

        if (subflowBatch != null) {
            subflowBatch.writeTo(agentJob);
        }

        try {
            jobService.update(agentJob);
        } catch (OptimisticLockingFailureException exception) {
            log.warn(
                "Lost the sub-workflow launch for agent job {} and suspend {} to a concurrent update",
                agentJob.getId(), agentJobResumeId, exception);

            return false;
        } catch (RuntimeException exception) {
            log.error(
                "Failed to claim the sub-workflow launch for agent job {} and suspend {}", agentJob.getId(),
                agentJobResumeId, exception);

            return false;
        }

        return true;
    }

    private void resumeWithFailure(long agentJobId, String agentJobResumeId, String error) {
        if (!agentJobResumer.resume(agentJobId, agentJobResumeId, new SubflowOutcome.Failed(error))) {
            log.error(
                "Could not hand the failure '{}' back to agent job {} for suspend {}", error, agentJobId,
                agentJobResumeId);
        }
    }

    private int getChildDepth(Job agentJob) {
        return MapUtils.getInteger(agentJob.getMetadata(), SubflowRequestConstants.SUBFLOW_DEPTH, 0) + 1;
    }

    private static String couldNotStartError(
        PendingSubflowRequest pendingSubflowRequest, RuntimeException exception) {

        return "Error: could not start sub-workflow '%s': %s".formatted(
            pendingSubflowRequest.workflowId(), exception.getMessage());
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
