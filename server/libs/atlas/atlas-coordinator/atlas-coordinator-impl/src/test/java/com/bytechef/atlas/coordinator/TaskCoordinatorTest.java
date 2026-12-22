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

package com.bytechef.atlas.coordinator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.coordinator.constant.MetadataConstants;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.job.JobExecutor;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
class TaskCoordinatorTest {

    private static final long JOB_ID = 1234L;
    private static final long TASK_EXECUTION_ID = 5678L;

    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final JobService jobService = mock(JobService.class);
    private final TaskCompletionHandler taskCompletionHandler = mock(TaskCompletionHandler.class);
    @SuppressWarnings("unchecked")
    private final TaskDispatcher<? super Task> taskDispatcher = mock(TaskDispatcher.class);

    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);

    @Test
    void testFailedCompletionIsPublishedWhenTheStopCheckAfterItFails() {
        Job job = new Job();

        job.setId(JOB_ID);
        job.setStatus(Job.Status.STARTED);

        when(taskExecutionService.completeIfNotCancelled(TASK_EXECUTION_ID)).thenReturn(true);
        when(jobService.fetchJob(JOB_ID))
            .thenReturn(Optional.of(job))
            .thenThrow(new IllegalStateException("The job could not be read"));

        doThrow(new IllegalStateException("The completion failed")).when(taskCompletionHandler)
            .handle(any());

        TaskExecution taskExecution = TaskExecution.builder()
            .id(TASK_EXECUTION_ID)
            .jobId(JOB_ID)
            .build();

        createTaskCoordinator().onTaskExecutionCompleteEvent(new TaskExecutionCompleteEvent(taskExecution));

        verify(eventPublisher).publishEvent(isA(TaskExecutionErrorEvent.class));
    }

    @Test
    void testResumeDataIsStoredAgainWhenTheJobChangedConcurrently() {
        Job concurrentlyChangedJob = createSuspendedJob(Map.of("concurrentWrite", true));

        when(jobService.getJob(JOB_ID))
            .thenReturn(createSuspendedJob(Map.of()))
            .thenReturn(concurrentlyChangedJob);
        when(jobService.update(any(Job.class)))
            .thenThrow(new OptimisticLockingFailureException("conflict"))
            .thenAnswer(invocation -> invocation.getArgument(0));

        TaskExecution taskExecution = TaskExecution.builder()
            .id(TASK_EXECUTION_ID)
            .jobId(JOB_ID)
            .build();

        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID)).thenReturn(taskExecution);

        createTaskCoordinator().onResumeJobEvent(ResumeJobEvent.ofStartedJob(JOB_ID, null, Map.of("approved", true)));

        assertEquals(
            Map.of("approved", true), concurrentlyChangedJob.getMetadata(MetadataConstants.RESUME_DATA));
        assertEquals(true, concurrentlyChangedJob.getMetadata("concurrentWrite"));

        verify(taskDispatcher).dispatch(taskExecution);
    }

    @Test
    void testResumeFailsWithoutADispatchWhenTheResumeDataCannotBeStored() {
        when(jobService.getJob(JOB_ID)).thenAnswer(invocation -> createSuspendedJob(Map.of()));
        when(jobService.update(any(Job.class))).thenThrow(new OptimisticLockingFailureException("conflict"));

        TaskCoordinator taskCoordinator = createTaskCoordinator();
        ResumeJobEvent resumeJobEvent = ResumeJobEvent.ofStartedJob(JOB_ID, null, Map.of("approved", true));

        assertThrows(
            OptimisticLockingFailureException.class, () -> taskCoordinator.onResumeJobEvent(resumeJobEvent));

        verify(taskDispatcher, never()).dispatch(any());
    }

    private static Job createSuspendedJob(Map<String, Object> extraMetadata) {
        Map<String, Object> metadata = new HashMap<>(extraMetadata);

        metadata.put(SuspendedJobs.JOB_RESUME_ID, "jobResumeId");
        metadata.put(SuspendedJobs.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID);

        Job job = new Job();

        job.setId(JOB_ID);
        job.setMetadata(metadata);
        job.setStatus(Job.Status.STARTED);

        return job;
    }

    private TaskCoordinator createTaskCoordinator() {
        return new TaskCoordinator(
            List.of(), List.of(), eventPublisher, mock(JobExecutor.class), jobService, taskCompletionHandler,
            taskDispatcher, taskExecutionService);
    }
}
