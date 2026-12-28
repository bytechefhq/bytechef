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

import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.coordinator.event.ErrorEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.task.UnfinishedTaskExecutionCanceller;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Map;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.util.Assert;

/**
 * @author Arik Cohen
 * @author Ivica Cardic
 * @since Apr 10, 2017
 */
public class TaskExecutionErrorEventListener implements ErrorEventListener {

    private static final Logger log = LoggerFactory.getLogger(TaskExecutionErrorEventListener.class);

    private final ApplicationEventPublisher eventPublisher;
    private final ContextService contextService;
    private final JobService jobService;
    private final TaskDispatcher<? super Task> taskDispatcher;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final UnfinishedTaskExecutionCanceller unfinishedTaskExecutionCanceller;

    @SuppressFBWarnings("EI2")
    public TaskExecutionErrorEventListener(
        ApplicationEventPublisher eventPublisher, ContextService contextService, JobService jobService,
        TaskDispatcher<? super Task> taskDispatcher, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage) {

        this.contextService = contextService;
        this.eventPublisher = eventPublisher;
        this.jobService = jobService;
        this.taskDispatcher = taskDispatcher;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
        this.unfinishedTaskExecutionCanceller = new UnfinishedTaskExecutionCanceller(
            taskDispatcher, taskExecutionService);
    }

    @Override
    public void onErrorEvent(ErrorEvent errorEvent) {
        if (errorEvent instanceof TaskExecutionErrorEvent taskExecutionErrorEvent) {
            TaskExecution taskExecution = taskExecutionErrorEvent.getTaskExecution();

            ExecutionError error = taskExecution.getError();

            Assert.notNull(error, "'error' must not be null");

            log.error(
                "Task id={}: message={}\nstackTrace={}", taskExecution.getId(), error.getMessage(),
                error.getStackTrace());

            if (isJobStopped(taskExecution)) {
                log.debug(
                    "Task id={} failed after job id={} was stopped, dropping its failure", taskExecution.getId(),
                    taskExecution.getJobId());

                return;
            }

            if (isTaskExecutionCancelled(taskExecution)) {
                log.debug("Task id={} failed after it was cancelled, dropping its failure", taskExecution.getId());

                return;
            }

            // set task status to FAILED and persist

            taskExecution.setEndDate(Instant.now());
            taskExecution.setStatus(TaskExecution.Status.FAILED);

            taskExecution = taskExecutionService.update(taskExecution);

            // if the task is retryable, then retry it
            if (taskExecution.getRetryAttempts() < taskExecution.getMaxRetries()) {
                Map<String, ?> context = taskFileStorage.readContextValue(getStartContextFileEntry(taskExecution));

                TaskExecution retryTaskExecution = TaskExecution.builder()
                    .idempotencyKey(taskExecution.getIdempotencyKey())
                    .jobId(taskExecution.getJobId())
                    .maxRetries(taskExecution.getMaxRetries())
                    .parentId(taskExecution.getParentId())
                    .priority(taskExecution.getPriority())
                    .retryAttempts(taskExecution.getRetryAttempts() + 1)
                    .status(TaskExecution.Status.CREATED)
                    .taskNumber(taskExecution.getTaskNumber())
                    .workflowTask(taskExecution.getWorkflowTask())
                    .build();

                retryTaskExecution = taskExecutionService.create(retryTaskExecution);

                contextService.push(
                    Validate.notNull(retryTaskExecution.getId(), "id"), Context.Classname.TASK_EXECUTION,
                    taskFileStorage.storeContextValue(
                        Validate.notNull(retryTaskExecution.getId(), "id"), Context.Classname.TASK_EXECUTION, context));

                taskDispatcher.dispatch(retryTaskExecution);
            }
            // if it's not retryable then we're going fail the job
            else {
                while (taskExecution.getParentId() != null) { // mark parent tasks as FAILED as well
                    taskExecution = taskExecutionService.getTaskExecution(taskExecution.getParentId());

                    // if it's an on-error dispatcher and its error is not set, navigate back to the on-error
                    // dispatcher to start executing the error branch
                    String type = taskExecution.getType();

                    if (type.startsWith("on-error/") && taskExecution.getError() == null) {
                        taskExecution.setError(error);
                        taskExecution.setStatus(TaskExecution.Status.CREATED);

                        taskExecution = taskExecutionService.update(taskExecution);

                        taskDispatcher.dispatch(taskExecution);

                        return;
                    }

                    taskExecution.setEndDate(Instant.now());
                    taskExecution.setStatus(TaskExecution.Status.FAILED);

                    taskExecution = taskExecutionService.update(taskExecution);
                }

                Job job = jobService.getTaskExecutionJob(Validate.notNull(taskExecution.getId(), "id"));

                Validate.notNull(job, "No job found for task %s", taskExecution.getId());

                job.setStatus(Job.Status.FAILED);
                job.setEndDate(Instant.now());

                jobService.update(job);

                unfinishedTaskExecutionCanceller.cancel(Validate.notNull(job.getId(), "id"));

                eventPublisher.publishEvent(
                    new JobStatusApplicationEvent(Validate.notNull(job.getId(), "id"), job.getStatus()));
            }
        }
    }

    private boolean isJobStopped(TaskExecution taskExecution) {
        Long jobId = taskExecution.getJobId();

        if (jobId == null) {
            return false;
        }

        return jobService.fetchJob(jobId)
            .filter(job -> job.getStatus() == Job.Status.STOPPED)
            .isPresent();
    }

    private boolean isTaskExecutionCancelled(TaskExecution taskExecution) {
        return taskExecutionService.fetchTaskExecution(Validate.notNull(taskExecution.getId(), "id"))
            .filter(currentTaskExecution -> currentTaskExecution.getStatus() == TaskExecution.Status.CANCELLED)
            .isPresent();
    }

    /**
     * A failed dispatcher has pushed outputs of its children since it started, so the newest context is not the right
     * one. An execution that failed before it got a context falls back to the context of the job.
     */
    private FileEntry getStartContextFileEntry(TaskExecution taskExecution) {
        long taskExecutionId = Validate.notNull(taskExecution.getId(), "id");
        long jobId = Validate.notNull(taskExecution.getJobId(), "jobId");

        return contextService.fetchFirst(taskExecutionId, Context.Classname.TASK_EXECUTION)
            .orElseGet(() -> {
                if (taskExecution.getParentId() != null) {
                    log.warn(
                        "Task execution id={}, jobId={}, name='{}' has no context. Its retry uses the context of the " +
                            "job, which lacks the values of the flow control around it",
                        taskExecutionId, jobId, taskExecution.getName());
                }

                return contextService.peek(jobId, Context.Classname.JOB);
            });
    }
}
