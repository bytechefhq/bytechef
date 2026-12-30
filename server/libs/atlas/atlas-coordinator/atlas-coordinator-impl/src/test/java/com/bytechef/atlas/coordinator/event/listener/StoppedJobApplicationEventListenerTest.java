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

package com.bytechef.atlas.coordinator.event.listener;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.task.UnfinishedTaskExecutionCanceller;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class StoppedJobApplicationEventListenerTest {

    private static final long JOB_ID = 7L;
    private static final long TASK_EXECUTION_ID = 8L;

    private final JobService jobService = mock(JobService.class);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);

    private final StoppedJobApplicationEventListener listener = new StoppedJobApplicationEventListener(
        jobService, new UnfinishedTaskExecutionCanceller(mock(TaskDispatcher.class), taskExecutionService));

    @BeforeEach
    void beforeEach() {
        TaskExecution taskExecution = TaskExecution.builder()
            .id(TASK_EXECUTION_ID)
            .status(TaskExecution.Status.STARTED)
            .build();

        when(taskExecutionService.getJobUnfinishedTaskExecutions(JOB_ID)).thenReturn(List.of(taskExecution));
    }

    @Test
    void testStoppedJobCancelsItsUnfinishedTaskExecutions() {
        givenJob(Job.Status.STOPPED);

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        verify(taskExecutionService).cancelIfUnfinished(TASK_EXECUTION_ID);
    }

    @Test
    void testFailedJobCancelsItsUnfinishedTaskExecutions() {
        givenJob(Job.Status.FAILED);

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.FAILED));

        verify(taskExecutionService).cancelIfUnfinished(TASK_EXECUTION_ID);
    }

    @Test
    void testJobRestartedAfterItFailedKeepsItsTaskExecutions() {
        givenJob(Job.Status.STARTED);

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.FAILED));

        verify(taskExecutionService, never()).cancelIfUnfinished(anyLong());
    }

    @Test
    void testJobRestartedAfterTheStopKeepsItsTaskExecutions() {
        givenJob(Job.Status.STARTED);

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        verify(taskExecutionService, never()).cancelIfUnfinished(anyLong());
    }

    @Test
    void testWaitingJobKeepsItsTaskExecutions() {
        givenJob(Job.Status.WAITING);

        listener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));

        verify(taskExecutionService, never()).cancelIfUnfinished(anyLong());
    }

    @Test
    void testJobRestartedWhileTheStopIsHandledKeepsItsNewTaskExecutions() {
        givenJob(Job.Status.STOPPED);

        when(taskExecutionService.getJobUnfinishedTaskExecutions(JOB_ID)).thenAnswer(invocation -> {
            givenJob(Job.Status.STARTED);

            return List.of(
                TaskExecution.builder()
                    .id(TASK_EXECUTION_ID)
                    .status(TaskExecution.Status.CREATED)
                    .build());
        });

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        verify(taskExecutionService, never()).cancelIfUnfinished(anyLong());
    }

    private void givenJob(Job.Status status) {
        Job job = new Job(JOB_ID);

        job.setStatus(status);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }
}
