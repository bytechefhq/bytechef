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
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Stops the sub-workflows of an agent job that failed while it waited on its batch (a parallel branch of its workflow
 * failed). One versioned write consumes the batch's resume id, so no later completion of a child can resume the failed
 * agent; then every child of the batch that is still running is stopped, and every one that is suspended is cancelled.
 *
 * @author Ivica Cardic
 */
public class AgentBatchFailureListener implements ApplicationEventListener {

    private static final Logger log = LoggerFactory.getLogger(AgentBatchFailureListener.class);

    private final JobService jobService;
    private final SubflowJobStopper subflowJobStopper;

    @SuppressFBWarnings("EI2")
    public AgentBatchFailureListener(
        JobFacade jobFacade, ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService) {

        this.jobService = jobService;
        this.subflowJobStopper = new SubflowJobStopper(jobFacade, jobResumeFacadeProvider, jobService);
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (!(applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent) ||
            jobStatusApplicationEvent.getStatus() != Job.Status.FAILED) {

            return;
        }

        long agentJobId = jobStatusApplicationEvent.getJobId();

        try {
            List<Long> childJobIds = consumeBatch(agentJobId);

            for (long childJobId : childJobIds) {
                subflowJobStopper.stop(agentJobId, childJobId);
            }
        } catch (RuntimeException exception) {
            log.error("Failed to stop the sub-workflows of failed agent job {}", agentJobId, exception);
        }
    }

    /**
     * Consumes the resume id of the failed agent's live batch with one versioned write.
     *
     * @return the children of the batch that are still running; empty when the job has no live batch or another writer
     *         consumed it first
     */
    private List<Long> consumeBatch(long agentJobId) {
        AtomicReference<List<Long>> childJobIds = new AtomicReference<>(List.of());

        boolean consumed = VersionedWriteRetries.retry(
            () -> "consuming the sub-workflow batch of failed agent job " + agentJobId, attempt -> {
                Job agentJob = jobService.getJob(agentJobId);

                if (agentJob.getStatus() != Job.Status.FAILED) {
                    return true;
                }

                SubflowBatch subflowBatch = fetchLiveBatch(agentJob);

                if (subflowBatch == null) {
                    return true;
                }

                Map<String, Object> agentJobMetadata = new HashMap<>(agentJob.getMetadata());

                agentJobMetadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, subflowBatch.jobResumeId());

                agentJob.setMetadata(agentJobMetadata);

                try {
                    jobService.update(agentJob);
                } catch (OptimisticLockingFailureException exception) {
                    return false;
                }

                log.info(
                    "Agent job {} failed while it waited on its sub-workflow batch for suspend {}; stopping its " +
                        "sub-workflow jobs {}",
                    agentJobId, subflowBatch.jobResumeId(), subflowBatch.runningChildJobIds());

                childJobIds.set(subflowBatch.runningChildJobIds());

                return true;
            });

        if (!consumed) {
            log.error(
                "Could not consume the sub-workflow batch of failed agent job {}; its sub-workflows are not stopped",
                agentJobId);
        }

        return childJobIds.get();
    }

    private static @Nullable SubflowBatch fetchLiveBatch(Job agentJob) {
        Optional<SubflowBatch> subflowBatchOptional = SubflowBatch.fetch(agentJob);

        if (subflowBatchOptional.isEmpty()) {
            return null;
        }

        SubflowBatch subflowBatch = subflowBatchOptional.get();

        if (Objects.equals(
            subflowBatch.jobResumeId(), agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID))) {

            return null;
        }

        return subflowBatch;
    }
}
