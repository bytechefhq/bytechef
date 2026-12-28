/*
 * Copyright 2016-2020 the original author or authors.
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
 *
 * Modifications copyright (C) 2025 ByteChef
 */

package com.bytechef.atlas.coordinator.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.CancelControlTask;
import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Arik Cohen
 */
public class TaskExecutionErrorEventListenerTest {

    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final ContextService contextService = mock(ContextService.class);
    private final JobService jobService = mock(JobService.class);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskFileStorage taskFileStorage = mock(TaskFileStorage.class);
    @SuppressWarnings("unchecked")
    private final TaskDispatcher<? super Task> taskDispatcher = mock(TaskDispatcher.class);

    static {
        ObjectMapper objectMapper = JsonMapper.builder()
            .build();

        MapUtils.setObjectMapper(objectMapper);
    }

    @Test
    public void test1() {
        when(jobService.getTaskExecutionJob(1234L))
            .thenReturn(new Job(4567L));

        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        TaskExecution erroredTaskExecution = new TaskExecution();

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));
        erroredTaskExecution.setId(1234L);

        when(taskExecutionService.update(any()))
            .thenReturn(erroredTaskExecution);

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));
        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        verify(taskDispatcher, times(0)).dispatch(any());
    }

    @Test
    public void test2() {
        when(jobService.getTaskExecutionJob(1234L))
            .thenReturn(new Job());

        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        TaskExecution erroredTaskExecution = new TaskExecution();

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));
        erroredTaskExecution.setId(1234L);
        erroredTaskExecution.setJobId(4321L);
        erroredTaskExecution.setMaxRetries(1);
        erroredTaskExecution.setWorkflowTask(
            new WorkflowTask(
                Map.of(
                    "name", "workflowTaskName",
                    "type", "workflowTaskType")));

        when(taskExecutionService.update(any(TaskExecution.class))).thenReturn(erroredTaskExecution);
        when(taskExecutionService.create(any(TaskExecution.class))).thenReturn(erroredTaskExecution);

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        verify(taskDispatcher, times(1)).dispatch(any());
    }

    @Test
    public void testRetryKeepsTaskNumber() {
        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        TaskExecution erroredTaskExecution = new TaskExecution();

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));
        erroredTaskExecution.setId(1234L);
        erroredTaskExecution.setJobId(4321L);
        erroredTaskExecution.setMaxRetries(1);
        erroredTaskExecution.setParentId(99L);
        erroredTaskExecution.setTaskNumber(3);
        erroredTaskExecution.setWorkflowTask(
            new WorkflowTask(
                Map.of(
                    "name", "workflowTaskName",
                    "type", "workflowTaskType")));

        when(taskExecutionService.update(any(TaskExecution.class))).thenReturn(erroredTaskExecution);
        when(taskExecutionService.create(any(TaskExecution.class)))
            .thenAnswer(invocation -> {
                TaskExecution created = invocation.getArgument(0);

                created.setId(5678L);

                return created;
            });

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        ArgumentCaptor<TaskExecution> retryCaptor = ArgumentCaptor.forClass(TaskExecution.class);

        verify(taskExecutionService).create(retryCaptor.capture());

        TaskExecution retryTaskExecution = retryCaptor.getValue();

        assertThat(retryTaskExecution.getTaskNumber()).isEqualTo(3);
        assertThat(retryTaskExecution.getParentId()).isEqualTo(99L);
        assertThat(retryTaskExecution.getRetryAttempts()).isEqualTo(1);
    }

    @Test
    public void testFailureOfATaskOfAStoppedJobIsDropped() {
        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        Job stoppedJob = new Job(4567L);

        stoppedJob.setStatus(Job.Status.STOPPED);

        when(jobService.fetchJob(4567L)).thenReturn(Optional.of(stoppedJob));

        TaskExecution erroredTaskExecution = createTaskExecution(
            11L, null, "subflow/v1", TaskExecution.Status.STARTED);

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        assertThat(stoppedJob.getStatus()).isEqualTo(Job.Status.STOPPED);

        verify(jobService, never()).update(any());
        verify(taskExecutionService, never()).update(any());
        verifyNoInteractions(eventPublisher, taskDispatcher);
    }

    @Test
    public void testFailureOfACancelledTaskOfARunningJobIsDropped() {
        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        Job startedJob = new Job(4567L);

        startedJob.setStatus(Job.Status.STARTED);

        when(jobService.fetchJob(4567L)).thenReturn(Optional.of(startedJob));
        when(taskExecutionService.fetchTaskExecution(11L)).thenReturn(
            Optional.of(createTaskExecution(11L, null, "subflow/v1", TaskExecution.Status.CANCELLED)));

        TaskExecution erroredTaskExecution = createTaskExecution(
            11L, null, "subflow/v1", TaskExecution.Status.STARTED);

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        verify(jobService, never()).update(any());
        verify(taskExecutionService, never()).update(any());
        verifyNoInteractions(eventPublisher, taskDispatcher);
    }

    @Test
    public void testRetryKeepsTheStoredIdempotencyKey() {
        TaskExecution erroredTaskExecution = createTaskExecution(
            11L, null, "firecrawl/v1/scrape", TaskExecution.Status.STARTED);

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));
        erroredTaskExecution.setMaxRetries(1);

        TaskExecution storedTaskExecution = createTaskExecution(
            11L, null, "firecrawl/v1/scrape", TaskExecution.Status.FAILED);

        storedTaskExecution.setIdempotencyKey("storedKey");
        storedTaskExecution.setMaxRetries(1);

        when(taskExecutionService.update(any(TaskExecution.class))).thenReturn(storedTaskExecution);
        when(taskExecutionService.create(any(TaskExecution.class)))
            .thenAnswer(invocation -> {
                TaskExecution created = invocation.getArgument(0);

                created.setId(12L);

                return created;
            });

        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        ArgumentCaptor<TaskExecution> retryCaptor = ArgumentCaptor.forClass(TaskExecution.class);

        verify(taskExecutionService).create(retryCaptor.capture());

        TaskExecution retryTaskExecution = retryCaptor.getValue();

        assertThat(retryTaskExecution.getIdempotencyKey()).isEqualTo("storedKey");
    }

    @Test
    public void testRetryUsesTheContextTheExecutionStartedWith() {
        FileEntry firstFileEntry = new FileEntry("first", "http://localhost/first");
        FileEntry newestFileEntry = new FileEntry("newest", "http://localhost/newest");
        Map<String, Object> firstContext = Map.of("loop_1", Map.of("item", "a", "index", 0));

        when(contextService.fetchFirst(11L, Context.Classname.TASK_EXECUTION))
            .thenReturn(Optional.of(firstFileEntry));
        when(contextService.peek(11L, Context.Classname.TASK_EXECUTION))
            .thenReturn(newestFileEntry);
        when(taskFileStorage.readContextValue(firstFileEntry))
            .thenAnswer(invocation -> firstContext);

        assertRetryContext(firstContext);
    }

    @Test
    public void testRetryOfAnExecutionWithoutAContextUsesTheContextOfTheJob() {
        FileEntry jobFileEntry = new FileEntry("job", "http://localhost/job");
        Map<String, Object> jobContext = Map.of("trigger_1", "value");

        when(contextService.fetchFirst(11L, Context.Classname.TASK_EXECUTION))
            .thenReturn(Optional.empty());
        when(contextService.peek(4567L, Context.Classname.JOB))
            .thenReturn(jobFileEntry);
        when(taskFileStorage.readContextValue(jobFileEntry))
            .thenAnswer(invocation -> jobContext);

        assertRetryContext(jobContext);
    }

    @Test
    public void testFailingJobCancelsUnfinishedSiblingTaskExecutions() {
        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        TaskExecution forkJoinTaskExecution =
            createTaskExecution(10L, null, "fork-join/v1", TaskExecution.Status.STARTED);
        TaskExecution erroredTaskExecution = createTaskExecution(
            11L, 10L, "firecrawl/v1/scrape", TaskExecution.Status.STARTED);

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));

        TaskExecution startedSiblingTaskExecution = createTaskExecution(
            12L, 10L, "firecrawl/v1/scrape", TaskExecution.Status.STARTED);
        TaskExecution createdSiblingTaskExecution = createTaskExecution(
            13L, 10L, "openAi/v1/ask", TaskExecution.Status.CREATED);
        TaskExecution completedSiblingTaskExecution = createTaskExecution(
            14L, 10L, "script/v1/javascript", TaskExecution.Status.COMPLETED);

        when(taskExecutionService.update(any(TaskExecution.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(taskExecutionService.getTaskExecution(10L))
            .thenReturn(forkJoinTaskExecution);
        when(jobService.getTaskExecutionJob(10L))
            .thenReturn(new Job(4567L));
        when(taskExecutionService.getJobUnfinishedTaskExecutions(4567L))
            .thenReturn(
                List.of(
                    forkJoinTaskExecution, erroredTaskExecution, startedSiblingTaskExecution,
                    createdSiblingTaskExecution, completedSiblingTaskExecution));

        when(taskExecutionService.cancelIfUnfinished(12L))
            .thenReturn(true);
        when(taskExecutionService.cancelIfUnfinished(13L))
            .thenReturn(false);

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        assertThat(erroredTaskExecution.getStatus()).isEqualTo(TaskExecution.Status.FAILED);
        assertThat(forkJoinTaskExecution.getStatus()).isEqualTo(TaskExecution.Status.FAILED);
        assertThat(startedSiblingTaskExecution.getStatus()).isEqualTo(TaskExecution.Status.STARTED);
        assertThat(completedSiblingTaskExecution.getStatus()).isEqualTo(TaskExecution.Status.COMPLETED);

        verify(taskExecutionService, never()).cancelIfUnfinished(10L);
        verify(taskExecutionService, never()).cancelIfUnfinished(11L);
        verify(taskExecutionService, never()).cancelIfUnfinished(14L);
        verify(taskExecutionService, never()).update(startedSiblingTaskExecution);
        verify(taskExecutionService, never()).update(createdSiblingTaskExecution);
        verify(taskDispatcher, times(1)).dispatch(isA(CancelControlTask.class));

        InOrder inOrder = inOrder(taskExecutionService, eventPublisher);

        inOrder.verify(taskExecutionService)
            .cancelIfUnfinished(13L);
        inOrder.verify(eventPublisher)
            .publishEvent(isA(JobStatusApplicationEvent.class));
    }

    @Test
    public void testFailingJobSendsNoCancelWhenNoSiblingWasCancelled() {
        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        TaskExecution erroredTaskExecution = createTaskExecution(
            11L, null, "firecrawl/v1/scrape", TaskExecution.Status.STARTED);

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));

        TaskExecution siblingTaskExecution = createTaskExecution(
            12L, null, "firecrawl/v1/scrape", TaskExecution.Status.STARTED);

        when(taskExecutionService.update(any(TaskExecution.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(jobService.getTaskExecutionJob(11L))
            .thenReturn(new Job(4567L));
        when(taskExecutionService.getJobUnfinishedTaskExecutions(4567L))
            .thenReturn(List.of(erroredTaskExecution, siblingTaskExecution));
        when(taskExecutionService.cancelIfUnfinished(12L))
            .thenReturn(false);

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        verify(taskDispatcher, never()).dispatch(any());
    }

    private void assertRetryContext(Map<String, ?> expectedContext) {
        FileEntry retryFileEntry = new FileEntry("retry", "http://localhost/retry");

        when(taskExecutionService.update(any(TaskExecution.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(taskExecutionService.create(any(TaskExecution.class)))
            .thenAnswer(invocation -> {
                TaskExecution created = invocation.getArgument(0);

                created.setId(12L);

                return created;
            });
        when(taskFileStorage.storeContextValue(eq(12L), eq(Context.Classname.TASK_EXECUTION), any()))
            .thenReturn(retryFileEntry);

        TaskExecution erroredTaskExecution = createTaskExecution(
            11L, 10L, "firecrawl/v1/scrape", TaskExecution.Status.STARTED);

        erroredTaskExecution.setError(new ExecutionError("something bad happened", List.of()));
        erroredTaskExecution.setMaxRetries(1);

        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            eventPublisher, contextService, jobService, taskDispatcher, taskExecutionService, taskFileStorage);

        taskExecutionErrorEventListener.onErrorEvent(new TaskExecutionErrorEvent(erroredTaskExecution));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, ?>> contextCaptor = ArgumentCaptor.forClass(Map.class);

        verify(taskFileStorage).storeContextValue(
            eq(12L), eq(Context.Classname.TASK_EXECUTION), contextCaptor.capture());
        verify(contextService).push(12L, Context.Classname.TASK_EXECUTION, retryFileEntry);

        assertThat(contextCaptor.getValue()).isEqualTo(expectedContext);
    }

    private static TaskExecution createTaskExecution(
        long id, @Nullable Long parentId, String type, TaskExecution.Status status) {

        TaskExecution taskExecution = new TaskExecution();

        taskExecution.setId(id);
        taskExecution.setJobId(4567L);
        taskExecution.setParentId(parentId);
        taskExecution.setStatus(status);
        taskExecution.setWorkflowTask(new WorkflowTask(Map.of("name", "task" + id, "type", type)));

        return taskExecution;
    }
}
