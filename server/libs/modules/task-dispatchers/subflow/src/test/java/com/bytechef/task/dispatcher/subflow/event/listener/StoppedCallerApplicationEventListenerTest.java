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

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
class StoppedCallerApplicationEventListenerTest {

    private static final long CALLER_JOB_ID = 1L;
    private static final long CHILD_JOB_ID = 2L;
    private static final long OTHER_CHILD_JOB_ID = 3L;
    private static final long PARENT_TASK_EXECUTION_ID = 7L;

    private final JobFacade jobFacade = mock(JobFacade.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final JobService jobService = mock(JobService.class);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);

    private StoppedCallerApplicationEventListener listener;

    @BeforeEach
    void beforeEach() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("jobResumeFacade", jobResumeFacade);

        listener = new StoppedCallerApplicationEventListener(
            jobFacade, beanFactory.getBeanProvider(JobResumeFacade.class), jobService, taskExecutionService);
    }

    @Test
    void testStoppedCallerStopsItsRunningWorkflow() {
        mockCaller(Job.Status.STOPPED, TaskExecution.Status.CANCELLED);
        mockChildren(CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.STARTED);

        publish(CALLER_JOB_ID, Job.Status.STOPPED);

        verify(jobFacade).stopJob(CHILD_JOB_ID);
    }

    @Test
    void testStoppedCallerCancelsTheWaitOfItsWorkflow() {
        mockCaller(Job.Status.STOPPED, TaskExecution.Status.CANCELLED);
        mockChildren(CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.WAITING);

        when(jobResumeFacade.cancelSuspendedJob(CHILD_JOB_ID)).thenReturn(true);

        publish(CALLER_JOB_ID, Job.Status.STOPPED);

        verify(jobResumeFacade).cancelSuspendedJob(CHILD_JOB_ID);
        verify(jobFacade, never()).stopJob(anyLong());
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    void testStoppedCallerLeavesAnEndedWorkflow(Job.Status childJobStatus) {
        mockCaller(Job.Status.STOPPED, TaskExecution.Status.CANCELLED);
        mockChildren(CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, childJobStatus);

        publish(CALLER_JOB_ID, Job.Status.STOPPED);

        verifyNoInteractions(jobFacade, jobResumeFacade, taskExecutionService);
        verify(jobService).fetchJob(CHILD_JOB_ID);
        verify(jobService, never()).getJob(CHILD_JOB_ID);
    }

    @Test
    void testStoppedCallerIsReadOnceForAllItsWorkflows() {
        mockCaller(Job.Status.STOPPED, TaskExecution.Status.CANCELLED);
        mockChildren(CHILD_JOB_ID, OTHER_CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.STARTED);
        mockChild(OTHER_CHILD_JOB_ID, Job.Status.STARTED);

        publish(CALLER_JOB_ID, Job.Status.STOPPED);

        verify(jobFacade).stopJob(CHILD_JOB_ID);
        verify(jobFacade).stopJob(OTHER_CHILD_JOB_ID);
        verify(jobService).fetchJob(CALLER_JOB_ID);
        verifyNoInteractions(taskExecutionService);
    }

    @Test
    void testFailedCallerStopsItsRunningWorkflow() {
        mockCaller(Job.Status.FAILED, TaskExecution.Status.STARTED);
        mockChildren(CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.STARTED);

        publish(CALLER_JOB_ID, Job.Status.FAILED);

        verify(jobFacade).stopJob(CHILD_JOB_ID);
    }

    @Test
    void testFailedCallerCancelsTheWaitOfItsWorkflow() {
        mockCaller(Job.Status.FAILED, TaskExecution.Status.CANCELLED);
        mockChildren(CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.WAITING);

        when(jobResumeFacade.cancelSuspendedJob(CHILD_JOB_ID)).thenReturn(true);

        publish(CALLER_JOB_ID, Job.Status.FAILED);

        verify(jobResumeFacade).cancelSuspendedJob(CHILD_JOB_ID);
        verify(jobFacade, never()).stopJob(anyLong());
    }

    @Test
    void testFailedCallerLeavesTheWorkflowThatFailedIt() {
        mockCaller(Job.Status.FAILED, TaskExecution.Status.FAILED);
        mockChildren(CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.FAILED);

        publish(CALLER_JOB_ID, Job.Status.FAILED);

        verifyNoInteractions(jobFacade, jobResumeFacade);
    }

    @Test
    void testWorkflowCreatedAfterItsCallerFailedIsStopped() {
        mockCaller(Job.Status.FAILED, TaskExecution.Status.STARTED);
        mockChild(CHILD_JOB_ID, Job.Status.CREATED);

        publish(CHILD_JOB_ID, Job.Status.CREATED);

        verify(jobFacade).stopJob(CHILD_JOB_ID);
    }

    @Test
    void testAWorkflowThatCannotBeStoppedDoesNotKeepTheOthersRunning() {
        mockCaller(Job.Status.STOPPED, TaskExecution.Status.CANCELLED);
        mockChildren(CHILD_JOB_ID, OTHER_CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.STARTED);
        mockChild(OTHER_CHILD_JOB_ID, Job.Status.STARTED);

        when(jobResumeFacade.cancelSuspendedJob(CHILD_JOB_ID)).thenThrow(new IllegalStateException("broken"));

        publish(CALLER_JOB_ID, Job.Status.STOPPED);

        verify(jobFacade).stopJob(OTHER_CHILD_JOB_ID);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "FAILED", "STOPPED"
    })
    void testWorkflowOfACallerRestartedSinceIsStoppedWhenItsCallWasCancelled(Job.Status endedStatus) {
        mockCaller(Job.Status.STARTED, TaskExecution.Status.CANCELLED);
        mockChildren(CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.STARTED);

        publish(CALLER_JOB_ID, endedStatus);

        verify(jobFacade).stopJob(CHILD_JOB_ID);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "FAILED", "STOPPED"
    })
    void testWorkflowCalledByARestartedCallerIsNotStopped(Job.Status endedStatus) {
        mockCaller(Job.Status.STARTED, TaskExecution.Status.STARTED);
        mockChildren(CHILD_JOB_ID);
        mockChild(CHILD_JOB_ID, Job.Status.STARTED);

        publish(CALLER_JOB_ID, endedStatus);

        verify(jobFacade, never()).stopJob(anyLong());
    }

    @Test
    void testWorkflowCreatedAfterItsCallerWasStoppedIsStopped() {
        mockCaller(Job.Status.STOPPED, TaskExecution.Status.STARTED);
        mockChild(CHILD_JOB_ID, Job.Status.CREATED);

        publish(CHILD_JOB_ID, Job.Status.CREATED);

        verify(jobFacade).stopJob(CHILD_JOB_ID);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "STARTED", "WAITING"
    })
    void testWorkflowCreatedByAnUnfinishedCallerRuns(Job.Status callerJobStatus) {
        mockCaller(callerJobStatus, TaskExecution.Status.STARTED);
        mockChild(CHILD_JOB_ID, Job.Status.CREATED);

        publish(CHILD_JOB_ID, Job.Status.CREATED);

        verifyNoInteractions(jobFacade, jobResumeFacade);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CREATED", "FAILED", "STOPPED"
    }, mode = EnumSource.Mode.EXCLUDE)
    void testOtherStatusesAreIgnored(Job.Status status) {
        publish(CALLER_JOB_ID, status);

        verifyNoInteractions(jobFacade, jobResumeFacade, jobService, taskExecutionService);
    }

    private void mockCaller(Job.Status callerJobStatus, TaskExecution.Status parentTaskExecutionStatus) {
        Job callerJob = new Job(CALLER_JOB_ID);

        callerJob.setStatus(callerJobStatus);

        when(jobService.fetchJob(CALLER_JOB_ID)).thenReturn(Optional.of(callerJob));
        when(taskExecutionService.fetchTaskExecution(PARENT_TASK_EXECUTION_ID)).thenReturn(
            Optional.of(
                TaskExecution.builder()
                    .jobId(CALLER_JOB_ID)
                    .status(parentTaskExecutionStatus)
                    .build()));
    }

    private void mockChild(long childJobId, Job.Status childJobStatus) {
        Job childJob = new Job(childJobId);

        childJob.setParentTaskExecutionId(PARENT_TASK_EXECUTION_ID);
        childJob.setStatus(childJobStatus);

        when(jobService.fetchJob(childJobId)).thenReturn(Optional.of(childJob));
        when(jobService.getJob(childJobId)).thenReturn(childJob);
    }

    private void mockChildren(Long... childJobIds) {
        when(jobService.getChildJobIds(CALLER_JOB_ID)).thenReturn(List.of(childJobIds));
    }

    private void publish(long jobId, Job.Status status) {
        listener.onApplicationEvent(new JobStatusApplicationEvent(jobId, status));
    }
}
