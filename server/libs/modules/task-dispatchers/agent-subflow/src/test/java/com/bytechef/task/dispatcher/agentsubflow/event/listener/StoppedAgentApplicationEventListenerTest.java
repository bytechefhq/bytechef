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

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class StoppedAgentApplicationEventListenerTest {

    private static final long AGENT_JOB_ID = 7L;
    private static final long CHILD_JOB_ID = 8L;

    private final JobFacade jobFacade = mock(JobFacade.class);
    private final JobService jobService = mock(JobService.class);

    @SuppressWarnings("unchecked")
    private final ObjectProvider<JobResumeFacade> jobResumeFacadeProvider = mock(ObjectProvider.class);

    private final StoppedAgentApplicationEventListener listener = new StoppedAgentApplicationEventListener(
        jobFacade, jobResumeFacadeProvider, jobService);

    private Job agentJob;

    @BeforeEach
    void beforeEach() {
        agentJob = new Job(AGENT_JOB_ID);

        agentJob.setMetadata(
            Map.of(MetadataConstants.JOB_RESUME_ID, "resumeId", MetadataConstants.SUBFLOW_RESUME, true));
        agentJob.setStatus(Job.Status.STOPPED);

        JobSuspends.setSubflowJob(agentJob, CHILD_JOB_ID);

        Job childJob = new Job(CHILD_JOB_ID);

        childJob.setStatus(Job.Status.WAITING);

        when(jobService.fetchJob(AGENT_JOB_ID)).thenReturn(Optional.of(agentJob));
        when(jobService.getJob(CHILD_JOB_ID)).thenReturn(childJob);
    }

    @Test
    void testStoppingAWaitingAgentStopsTheWorkflowItCalled() {
        SuspendedJobs.closeCancelledWait(agentJob);

        listener.onApplicationEvent(new JobStatusApplicationEvent(AGENT_JOB_ID, Job.Status.STOPPED));

        verify(jobFacade).stopJob(CHILD_JOB_ID);
    }

    @Test
    void testTheWorkflowCalledByAnAgentRestartedSinceIsStillStopped() {
        SuspendedJobs.closeCancelledWait(agentJob);

        JobStatusApplicationEvent jobStatusApplicationEvent = JobStatusApplicationEvent.stopped(agentJob);

        SuspendedJobs.clearSuspends(agentJob);

        agentJob.setStatus(Job.Status.STARTED);

        listener.onApplicationEvent(jobStatusApplicationEvent);

        verify(jobFacade).stopJob(CHILD_JOB_ID);
    }

    @Test
    void testStoppingAnAgentAfterItsWaitEndedStopsNoWorkflow() {
        listener.onApplicationEvent(JobStatusApplicationEvent.stopped(agentJob));

        verify(jobFacade, never()).stopJob(anyLong());
    }
}
