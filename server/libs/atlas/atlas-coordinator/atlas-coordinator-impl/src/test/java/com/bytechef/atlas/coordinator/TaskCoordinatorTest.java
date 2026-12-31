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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.job.JobExecutor;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
class TaskCoordinatorTest {

    private static final long JOB_ID = 1234L;
    private static final long TASK_EXECUTION_ID = 5678L;

    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final JobService jobService = mock(JobService.class);
    private final TaskCompletionHandler taskCompletionHandler = mock(TaskCompletionHandler.class);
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
    void testIgnoredStartEventIsLoggedWithTheStatusOfTheJob() {
        Job job = new Job();

        job.setId(JOB_ID);
        job.setStatus(Job.Status.CANCELLED);

        when(jobService.setStatusToStarted(JOB_ID)).thenReturn(Optional.empty());
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        Logger logger = (Logger) LoggerFactory.getLogger(TaskCoordinator.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();
        logger.addAppender(listAppender);

        try {
            createTaskCoordinator().onStartJobEvent(new StartJobEvent(JOB_ID));
        } finally {
            logger.detachAppender(listAppender);
        }

        assertThat(listAppender.list)
            .singleElement()
            .satisfies(loggingEvent -> {
                assertThat(loggingEvent.getLevel()).isEqualTo(Level.INFO);
                assertThat(loggingEvent.getFormattedMessage())
                    .contains(String.valueOf(JOB_ID))
                    .contains("CANCELLED");
            });
    }

    @SuppressWarnings("unchecked")
    private TaskCoordinator createTaskCoordinator() {
        return new TaskCoordinator(
            List.of(), List.of(), eventPublisher, mock(JobExecutor.class), jobService, taskCompletionHandler,
            (TaskDispatcher<? super Task>) mock(TaskDispatcher.class), taskExecutionService);
    }
}
