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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AgentSubflowLaunchListenerTest {

    private static final long AGENT_JOB_ID = 100L;
    private static final String AGENT_JOB_RESUME_ID = "agent-resume-id";
    private static final long SUBFLOW_JOB_ID = 200L;

    @Mock
    private ChildJobPrincipalFactory childJobPrincipalFactory;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private JobFacade jobFacade;

    @Mock
    private JobResumeFacade jobResumeFacade;

    @Mock
    private JobService jobService;

    @Mock
    private TaskExecutionService taskExecutionService;

    @Mock
    private TaskFileStorage taskFileStorage;

    @Mock
    private TaskStateFacade taskStateFacade;

    private AgentSubflowLaunchListener agentSubflowLaunchListener;

    @BeforeEach
    void beforeEach() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("jobResumeFacade", jobResumeFacade);

        agentSubflowLaunchListener = new AgentSubflowLaunchListener(
            eventPublisher, childJobPrincipalFactory, jobFacade, beanFactory.getBeanProvider(JobResumeFacade.class),
            jobService, 3, taskExecutionService, taskFileStorage, taskStateFacade);
    }

    @Test
    void testSubflowResumedWhileItsSuspendIsCancelledIsStopped() {
        Job stoppedAgentJob = createJob(AGENT_JOB_ID, Job.Status.STOPPED, Map.of());

        stoppedAgentJob.setMetadata(Map.of(MetadataConstants.CANCELLED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID));

        lenient().when(jobService.getJob(AGENT_JOB_ID))
            .thenReturn(stoppedAgentJob);
        lenient().when(jobService.fetchJob(AGENT_JOB_ID))
            .thenReturn(Optional.of(stoppedAgentJob));
        when(jobService.getJob(SUBFLOW_JOB_ID))
            .thenReturn(createSubflowJob(Job.Status.WAITING), createSubflowJob(Job.Status.STARTED));
        when(jobResumeFacade.cancelSuspendedJob(SUBFLOW_JOB_ID))
            .thenThrow(new OptimisticLockingFailureException("The sub-workflow was resumed concurrently"))
            .thenReturn(false);

        agentSubflowLaunchListener.onApplicationEvent(JobStatusApplicationEvent.suspended(SUBFLOW_JOB_ID));

        verify(jobFacade).stopJob(SUBFLOW_JOB_ID);
    }

    @Test
    void testSuspendedNestedAgentWhoseAgentIsGoneStillLaunchesItsSubflow() {
        Job subflowJob = createSubflowJob(Job.Status.WAITING);

        Map<String, Object> metadata = new HashMap<>(subflowJob.getMetadata());

        metadata.put(MetadataConstants.JOB_RESUME_ID, JobResumeId.of("public", SUBFLOW_JOB_ID)
            .toString());

        subflowJob.setMetadata(metadata);

        lenient().when(jobService.getJob(AGENT_JOB_ID))
            .thenThrow(new IllegalArgumentException("Unknown job " + AGENT_JOB_ID));
        lenient().when(jobService.fetchJob(AGENT_JOB_ID))
            .thenReturn(Optional.empty());
        when(jobService.getJob(SUBFLOW_JOB_ID)).thenReturn(subflowJob);
        when(taskStateFacade.fetchValue(any())).thenReturn(Optional.empty());

        agentSubflowLaunchListener.onApplicationEvent(JobStatusApplicationEvent.suspended(SUBFLOW_JOB_ID));

        verify(taskStateFacade).fetchValue(any());
        verify(jobResumeFacade, never()).cancelSuspendedJob(SUBFLOW_JOB_ID);
    }

    private static Job createSubflowJob(Job.Status status) {
        return createJob(
            SUBFLOW_JOB_ID, status,
            Map.of(
                SubflowRequestConstants.AGENT_JOB_ID, AGENT_JOB_ID, SubflowRequestConstants.AGENT_JOB_RESUME_ID,
                AGENT_JOB_RESUME_ID));
    }

    private static Job createJob(long id, Job.Status status, Map<String, Object> metadata) {
        Job job = new Job();

        job.setId(id);
        job.setMetadata(metadata);
        job.setStatus(status);

        return job;
    }
}
