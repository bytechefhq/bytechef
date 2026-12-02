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

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
public class AgentSubflowLauncher implements ApplicationEventListener {

    public static final String LOST_REQUEST_ERROR =
        "Error: the sub-workflow request was lost before the sub-workflow could start.";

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
        JobService jobService, int maxDepth, TaskStateFacade taskStateFacade) {

        Validate.isTrue(maxDepth >= 1, "maxDepth must be at least 1, was %d", maxDepth);

        this.agentJobResumer = new AgentJobResumer(jobFacade, jobService);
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
     * A sub-workflow whose agent was cancelled can still suspend: the agent's cancel found it running and sent it a
     * stop, which the coordinator rejects once the sub-workflow is suspended. Its suspend is cancelled here instead.
     * The agent's cancel is written before it looks at the sub-workflow and the suspend before this event is sent, so
     * whichever runs last sees the other and the sub-workflow cannot stay suspended.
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

    /**
     * An agent that is gone counts as not cancelled, so the suspend is handled as a plain nested-agent suspend.
     */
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

    /**
     * A resume of the sub-workflow can race its cancel: the cancel then loses the versioned update. The sub-workflow is
     * read again and the cancel or stop is retried, so the cancel is not lost.
     */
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

        PendingSubflowRequest pendingSubflowRequest;

        try {
            pendingSubflowRequest = fetchPendingSubflowRequest(agentJobResumeId);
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

        int depth = MapUtils.getInteger(agentJob.getMetadata(), SubflowRequestConstants.SUBFLOW_DEPTH, 0) + 1;

        if (depth > maxDepth) {
            log.warn(
                "Refusing to launch a sub-workflow for agent job {}: depth {} would exceed the maximum of {}",
                agentJobId, depth, maxDepth);

            resumeWithFailure(agentJobId, agentJobResumeId, tooDeepError(maxDepth));

            return;
        }

        if (!claimLaunch(agentJob, agentJobResumeId)) {
            return;
        }

        try {
            long subflowJobId = childJobPrincipalFactory.createPrincipalLinkedJob(
                agentJobId, createJobParameters(pendingSubflowRequest, agentJobId, agentJobResumeId, depth));

            if (log.isDebugEnabled()) {
                log.debug("Launched sub-workflow job {} for suspended agent job {}", subflowJobId, agentJobId);
            }

            recordSubflowJob(agentJobId, agentJobResumeId, subflowJobId);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to launch sub-workflow '{}' for agent job {}", pendingSubflowRequest.workflowId(), agentJobId,
                exception);

            resumeWithFailure(
                agentJobId, agentJobResumeId,
                "Error: could not start sub-workflow '%s': %s".formatted(
                    pendingSubflowRequest.workflowId(), exception.getMessage()));
        }
    }

    /**
     * Records the launched sub-workflow on the agent, so cancelling the agent can stop it. If the agent was cancelled
     * while the sub-workflow was being created, the cancel could not see it, so it is stopped here.
     */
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

    private boolean claimLaunch(Job agentJob, String agentJobResumeId) {
        Map<String, Object> agentJobMetadata = new HashMap<>(agentJob.getMetadata());

        agentJobMetadata.put(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID, agentJobResumeId);

        agentJob.setMetadata(agentJobMetadata);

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

    private static JobParametersDTO createJobParameters(
        PendingSubflowRequest pendingSubflowRequest, long agentJobId, String agentJobResumeId, int depth) {

        Map<String, Object> subflowInputs = new HashMap<>();

        subflowInputs.put(pendingSubflowRequest.inputsName(), pendingSubflowRequest.inputs());
        subflowInputs.put(JobInputConstants.TRIGGER_NAME_INPUT, pendingSubflowRequest.inputsName());

        AgentSubflowLink agentSubflowLink = new AgentSubflowLink(agentJobId, agentJobResumeId);

        Map<String, Object> subflowMetadata = new HashMap<>(agentSubflowLink.toMetadata());

        subflowMetadata.put(SubflowRequestConstants.SUBFLOW_DEPTH, depth);

        return new JobParametersDTO(pendingSubflowRequest.workflowId(), subflowInputs, subflowMetadata);
    }

    private @Nullable PendingSubflowRequest fetchPendingSubflowRequest(String agentJobResumeId) {
        Optional<Object> suspendValue = taskStateFacade.fetchValue(JobResumeId.parse(agentJobResumeId));

        if (suspendValue.isEmpty()) {
            return null;
        }

        Suspend suspend = ConvertUtils.convertValue(suspendValue.get(), Suspend.class);

        return MapUtils.get(
            suspend.continueParameters(), SubflowRequestConstants.PENDING_SUBFLOW, PendingSubflowRequest.class);
    }
}
