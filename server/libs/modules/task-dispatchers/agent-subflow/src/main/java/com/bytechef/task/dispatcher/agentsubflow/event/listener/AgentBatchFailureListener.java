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

package com.bytechef.task.dispatcher.agentsubflow.event.listener;

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.SubflowJobStopper;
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

    private List<Long> consumeBatch(long agentJobId) {
        AtomicReference<List<Long>> childJobIds = new AtomicReference<>(List.of());
        AtomicReference<List<Long>> lastSeenChildJobIds = new AtomicReference<>(List.of());

        boolean consumed = VersionedWriteRetries.retry(
            () -> "consuming the sub-workflow batch of failed agent job " + agentJobId, attempt -> {
                Job agentJob = jobService.getJob(agentJobId);

                if (agentJob.getStatus() != Job.Status.FAILED) {
                    return true;
                }

                Object agentJobResumeId = agentJob.getMetadata(MetadataConstants.JOB_RESUME_ID);

                if (agentJobResumeId == null || Objects.equals(
                    agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID))) {

                    return true;
                }

                List<Long> unfinishedChildJobIds = findUnfinishedChildJobIds(agentJob);

                if (unfinishedChildJobIds == null) {
                    return true;
                }

                lastSeenChildJobIds.set(unfinishedChildJobIds);

                Map<String, Object> agentJobMetadata = new HashMap<>(agentJob.getMetadata());

                agentJobMetadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, agentJobResumeId);

                agentJob.setMetadata(agentJobMetadata);

                try {
                    jobService.update(agentJob);
                } catch (OptimisticLockingFailureException exception) {
                    return false;
                }

                log.info(
                    "Agent job {} failed while it waited on its sub-workflow batch for suspend {}; stopping its " +
                        "sub-workflow jobs {}",
                    agentJobId, agentJobResumeId, unfinishedChildJobIds);

                childJobIds.set(unfinishedChildJobIds);

                return true;
            });

        if (!consumed) {
            log.error(
                "Could not consume the sub-workflow batch of failed agent job {}; stopping its sub-workflow jobs {} " +
                    "anyway",
                agentJobId, lastSeenChildJobIds.get());

            return lastSeenChildJobIds.get();
        }

        return childJobIds.get();
    }

    private static @Nullable List<Long> findUnfinishedChildJobIds(Job agentJob) {
        Optional<SubflowBatch> subflowBatchOptional = SubflowBatch.fetch(agentJob);

        if (subflowBatchOptional.isPresent()) {
            SubflowBatch subflowBatch = subflowBatchOptional.get();

            return subflowBatch.runningChildJobIds();
        }

        List<Long> recordedChildJobIds = SubflowBatch.fetchRecordedChildJobIds(agentJob);

        if (recordedChildJobIds.isEmpty()) {
            return JobSuspends.fetchSubflowJobId(agentJob)
                .map(List::of)
                .orElse(null);
        }

        log.warn(
            "Failed agent job {} has a sub-workflow batch that cannot be read; stopping every sub-workflow job it " +
                "records: {}",
            agentJob.getId(), recordedChildJobIds);

        return recordedChildJobIds;
    }
}
