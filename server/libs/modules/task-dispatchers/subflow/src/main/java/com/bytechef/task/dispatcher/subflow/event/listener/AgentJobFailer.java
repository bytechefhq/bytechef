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

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Fails an agent job that waits on its sub-workflows when the bridge gives up on it, so it does not stay STOPPED with
 * no event left to resume it. The job is marked FAILED with an {@link ExecutionError} that names the agent and the
 * reason, in one versioned write, and its FAILED status is published; {@link AgentBatchFailureListener} then stops the
 * children of its batch.
 *
 * <p>
 * Only an agent that still waits on the given suspend is failed: STOPPED, holding that resume id, which is neither
 * cancelled, expired nor claimed for a resume. A consumed resume id alone does not count as resumed, because a closed
 * batch whose claim or dispatch failed is consumed but never ran.
 *
 * @author Ivica Cardic
 */
class AgentJobFailer {

    private static final Logger log = LoggerFactory.getLogger(AgentJobFailer.class);

    private final ApplicationEventPublisher eventPublisher;
    private final JobService jobService;

    @SuppressFBWarnings("EI2")
    AgentJobFailer(ApplicationEventPublisher eventPublisher, JobService jobService) {
        this.eventPublisher = eventPublisher;
        this.jobService = jobService;
    }

    /**
     * @return true when this call marked the agent FAILED; false when it no longer waits on the suspend or the write
     *         did not land
     */
    boolean fail(long agentJobId, String agentJobResumeId, String reason) {
        String message = "Agent job %d failed while it waited on its sub-workflows: %s".formatted(agentJobId, reason);
        AtomicBoolean failed = new AtomicBoolean();

        boolean finished = VersionedWriteRetries.retry(
            () -> "failing agent job %d for suspend %s".formatted(agentJobId, agentJobResumeId), attempt -> {
                Job agentJob = jobService.getJob(agentJobId);

                if (!isWaitingOn(agentJob, agentJobResumeId)) {
                    log.warn(
                        "Agent job {} ({}) no longer waits on suspend {}; not failing it: {}", agentJobId,
                        agentJob.getStatus(), agentJobResumeId, message);

                    return true;
                }

                agentJob.setEndDate(Instant.now());
                agentJob.setError(new ExecutionError(message, List.of()));
                agentJob.setStatus(Job.Status.FAILED);

                try {
                    jobService.update(agentJob);
                } catch (OptimisticLockingFailureException exception) {
                    return false;
                } catch (RuntimeException exception) {
                    log.error("Failed to mark agent job {} FAILED: {}", agentJobId, message, exception);

                    return true;
                }

                failed.set(true);

                return true;
            });

        if (!finished) {
            log.error("Gave up marking agent job {} FAILED: {}", agentJobId, message);
        }

        if (!failed.get()) {
            return false;
        }

        log.error(message);

        eventPublisher.publishEvent(new JobStatusApplicationEvent(agentJobId, Job.Status.FAILED));

        return true;
    }

    private static boolean isWaitingOn(Job agentJob, String agentJobResumeId) {
        return agentJob.getStatus() == Job.Status.STOPPED &&
            Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.JOB_RESUME_ID)) &&
            !Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID)) &&
            !Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.EXPIRED_JOB_RESUME_ID)) &&
            !Objects.equals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CLAIMED_JOB_RESUME_ID));
    }
}
