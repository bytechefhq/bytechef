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

package com.bytechef.atlas.coordinator;

import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.coordinator.constant.MetadataConstants;
import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.ErrorEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.coordinator.event.StopJobEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.coordinator.event.listener.ErrorEventListener;
import com.bytechef.atlas.coordinator.job.JobExecutor;
import com.bytechef.atlas.coordinator.task.UnfinishedTaskExecutionCanceller;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.error.ExecutionError;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * The central class responsible for coordinating and executing jobs.
 *
 * @author Arik Cohen
 * @author Ivica Cardic
 * @since Jun 12, 2016
 */
public class TaskCoordinator {

    private static final Logger log = LoggerFactory.getLogger(TaskCoordinator.class);

    private static final int MAX_JOB_SAVE_ATTEMPTS = 5;

    private final List<ApplicationEventListener> applicationEventListeners;
    private final List<ErrorEventListener> errorEventListeners;
    private final ApplicationEventPublisher eventPublisher;
    private final JobExecutor jobExecutor;
    private final JobService jobService;
    private final TaskCompletionHandler taskCompletionHandler;
    private final TaskDispatcher<? super Task> taskDispatcher;
    private final TaskExecutionService taskExecutionService;
    private final UnfinishedTaskExecutionCanceller unfinishedTaskExecutionCanceller;

    @SuppressFBWarnings("EI")
    public TaskCoordinator(
        List<ApplicationEventListener> applicationEventListeners, List<ErrorEventListener> errorEventListeners,
        ApplicationEventPublisher eventPublisher, JobExecutor jobExecutor, JobService jobService,
        TaskCompletionHandler taskCompletionHandler, TaskDispatcher<? super Task> taskDispatcher,
        TaskExecutionService taskExecutionService) {

        this.applicationEventListeners = applicationEventListeners;
        this.errorEventListeners = errorEventListeners;
        this.eventPublisher = eventPublisher;
        this.jobExecutor = jobExecutor;
        this.jobService = jobService;
        this.taskCompletionHandler = taskCompletionHandler;
        this.taskDispatcher = taskDispatcher;
        this.taskExecutionService = taskExecutionService;
        this.unfinishedTaskExecutionCanceller = new UnfinishedTaskExecutionCanceller(
            taskDispatcher, taskExecutionService);
    }

    /**
     *
     * @param applicationEvent
     */
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (log.isTraceEnabled()) {
            log.trace("onApplicationEvent: applicationEvent={}", applicationEvent);
        }

        for (ApplicationEventListener applicationEventListener : applicationEventListeners) {
            try {
                applicationEventListener.onApplicationEvent(applicationEvent);
            } catch (Exception exception) {
                Class<? extends ApplicationEventListener> applicationEventListenerClass =
                    applicationEventListener.getClass();

                log.error(
                    "Application event listener {} failed to handle {}", applicationEventListenerClass.getName(),
                    applicationEvent, exception);
            }
        }
    }

    public void onErrorEvent(ErrorEvent errorEvent) {
        if (log.isTraceEnabled()) {
            log.trace("onErrorEvent: errorEvent={}", errorEvent);
        }

        for (ErrorEventListener errorEventListener : errorEventListeners) {
            try {
                errorEventListener.onErrorEvent(errorEvent);
            } catch (Exception exception) {
                Class<? extends ErrorEventListener> errorEventListenerClass = errorEventListener.getClass();

                log.error(
                    "Error event listener {} failed to handle {}", errorEventListenerClass.getName(), errorEvent,
                    exception);
            }
        }
    }

    /**
     * Continue a waiting job whose wait ended, or run the current step of a restarted job again.
     *
     * @param resumeJobEvent The job resume vent.
     */
// TODO @Transactional
    public void onResumeJobEvent(ResumeJobEvent resumeJobEvent) {
        if (log.isTraceEnabled()) {
            log.trace("onResumeJobEvent: resumeJobEvent={}", resumeJobEvent);
        }

        long jobId = resumeJobEvent.getJobId();

        Job job = jobService.getJob(jobId);

        if (!resumeJobEvent.isStarted() && job.getStatus() == Job.Status.WAITING && jobService.tryClaimResume(job)) {
            job = jobService.getJob(jobId);
        } else if (!resumeJobEvent.isStarted()) {
            log.debug("Job id={} is {} and no longer waits, not resuming it", jobId, job.getStatus());

            return;
        }

        if (job.getStatus() == Job.Status.PAYMENT_REQUIRED) {
            publishPaymentRequired(job);

            return;
        }

        if (job.getStatus() != Job.Status.STARTED) {
            log.debug("Job id={} is {}, not resuming it", jobId, job.getStatus());

            return;
        }

        Map<String, ?> data = resumeJobEvent.getData();

        Long taskExecutionId = SuspendedJobs.getSuspendedTaskExecutionId(job);

        if (resumeJobEvent.getTaskExecutionId() != null &&
            !Objects.equals(resumeJobEvent.getTaskExecutionId(), taskExecutionId)) {

            log.debug(
                "Job id={} no longer waits on task id={}, not resuming it", jobId, resumeJobEvent.getTaskExecutionId());

            return;
        }

        if (taskExecutionId == null) {
            unfinishedTaskExecutionCanceller.markCancelled(jobId);

            try {
                jobExecutor.execute(job);
            } catch (Exception exception) {
                handleJobExecutionException(job, exception);
            }
        } else {
            TaskExecution taskExecution = taskExecutionService.getTaskExecution(taskExecutionId);

            if (data != null && !saveResumeDataIfStillWaiting(job, data)) {
                log.debug(
                    "Job id={} no longer waits for this resume, not dispatching task id={}", jobId, taskExecutionId);

                return;
            }

            taskDispatcher.dispatch(taskExecution);
        }

        if (log.isDebugEnabled()) {
            log.debug("Job id={} resumed", jobId);
        }
    }

    /**
     * Starts a created job. An event for a job that has already left CREATED is ignored, because the same start event
     * can arrive more than once.
     *
     * @param startJobEvent The job start event
     */
// TODO @Transactional
    public void onStartJobEvent(StartJobEvent startJobEvent) {
        if (log.isTraceEnabled()) {
            log.trace("onStartJobEvent: startJobEvent={}", startJobEvent);
        }

        Optional<Job> jobOptional = jobService.setStatusToStarted(startJobEvent.getJobId());

        if (jobOptional.isEmpty()) {
            Optional<Job.Status> statusOptional = jobService.fetchJob(startJobEvent.getJobId())
                .map(Job::getStatus);

            log.info(
                "Job id={} is not started, because its status is {}", startJobEvent.getJobId(),
                statusOptional.orElse(null));

            return;
        }

        Job job = jobOptional.get();

        if (job.getStatus() == Job.Status.PAYMENT_REQUIRED) {
            publishPaymentRequired(job);

            return;
        }

        if (job.getStatus() != Job.Status.STARTED) {
            log.debug("Job id={} is {}, not starting it", job.getId(), job.getStatus());

            return;
        }

        if (log.isDebugEnabled()) {
            log.debug("Job id={}, label='{}' started", job.getId(), job.getLabel());
        }

        try {
            jobExecutor.execute(job);
        } catch (Exception exception) {
            handleJobExecutionException(job, exception);

            return;
        }

        if (job.getStatus() == Job.Status.STARTED) {
            eventPublisher.publishEvent(
                new JobStatusApplicationEvent(Validate.notNull(job.getId(), "id"), job.getStatus()));
        }
    }

    /**
     * Stop a running job.
     *
     * @param stopJobEvent The job stop event
     */
// TODO @Transactional
    public void onStopJobEvent(StopJobEvent stopJobEvent) {
        if (log.isTraceEnabled()) {
            log.trace("onStopJobEvent: stopJobEvent={}", stopJobEvent);
        }

        Job job = setStatusToStopped(stopJobEvent.getJobId());

        if (job == null) {
            log.debug("Job id={} is already stopped", stopJobEvent.getJobId());

            return;
        }

        unfinishedTaskExecutionCanceller.cancel(stopJobEvent.getJobId());

        eventPublisher.publishEvent(JobStatusApplicationEvent.stopped(job));

        if (log.isDebugEnabled()) {
            log.debug("Job id={} stopped", stopJobEvent.getJobId());
        }
    }

    /**
     * Complete a task of a given job.
     *
     * @param taskExecutionCompleteEvent The task to complete.
     */
// TODO @Transactional
    public void onTaskExecutionCompleteEvent(TaskExecutionCompleteEvent taskExecutionCompleteEvent) {
        if (log.isTraceEnabled()) {
            log.trace("onTaskExecutionCompleteEvent: taskExecutionCompleteEvent={}", taskExecutionCompleteEvent);
        }

        TaskExecution taskExecution = taskExecutionCompleteEvent.getTaskExecution();

        long taskExecutionId = Validate.notNull(taskExecution.getId(), "id");

        if (!taskExecutionService.completeIfNotCancelled(taskExecutionId)) {
            log.debug("Task id={} was cancelled or has already failed, dropping its completion", taskExecutionId);

            return;
        }

        if (isJobStoppedByUser(taskExecution)) {
            log.debug(
                "Task id={} completed after job id={} was stopped, dropping its completion", taskExecutionId,
                taskExecution.getJobId());

            return;
        }

        try {
            taskCompletionHandler.handle(taskExecution);
        } catch (Exception e) {
            if (isJobStoppedByUserAfterFailure(taskExecution, e)) {
                log.debug(
                    "Job id={} was stopped while the completion of task id={} was handled, dropping it: {}",
                    taskExecution.getJobId(), taskExecutionId, e.getMessage());

                return;
            }

            taskExecution.setError(new ExecutionError(e.getMessage(), Arrays.asList(ExceptionUtils.getStackFrames(e))));

            eventPublisher.publishEvent(new TaskExecutionErrorEvent(taskExecution));
        }
    }

    private void handleJobExecutionException(Job job, Exception exception) {
        long jobId = Validate.notNull(job.getId(), "id");

        log.error("Job id={} execution failed", jobId, exception);

        String errorMessage = resolveErrorMessage(exception);

        Optional<TaskExecution> taskExecutionOptional = taskExecutionService.fetchLastJobTaskExecution(jobId)
            .filter(taskExecution -> taskExecution.getStatus() != TaskExecution.Status.CANCELLED);

        if (taskExecutionOptional.isPresent()) {
            TaskExecution taskExecution = taskExecutionOptional.get();

            taskExecution.setError(
                new ExecutionError(errorMessage, Arrays.asList(ExceptionUtils.getStackFrames(exception))));

            eventPublisher.publishEvent(new TaskExecutionErrorEvent(taskExecution));
        } else {
            job.setEndDate(Instant.now());
            job.setError(
                new ExecutionError(
                    errorMessage, Arrays.asList(ExceptionUtils.getStackFrames(exception))));
            job.setStatus(Job.Status.FAILED);

            jobService.update(job);

            eventPublisher.publishEvent(new JobStatusApplicationEvent(jobId, Job.Status.FAILED));
        }
    }

    /**
     * Best effort, not a lock: a stop that lands after this check is not seen.
     */
    private boolean isJobStoppedByUser(TaskExecution taskExecution) {
        Long jobId = taskExecution.getJobId();

        if (jobId == null) {
            return false;
        }

        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        return jobOptional.isPresent() && isStopped(jobOptional.get());
    }

    private static boolean isStopped(Job job) {
        return job.getStatus() == Job.Status.STOPPED;
    }

    /**
     * If this check fails, the handler's failure is still published.
     */
    private boolean isJobStoppedByUserAfterFailure(TaskExecution taskExecution, Exception failure) {
        try {
            return isJobStoppedByUser(taskExecution);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not check whether job id={} was stopped after task id={} failed to complete, publishing the " +
                    "failure: {}",
                taskExecution.getJobId(), taskExecution.getId(), failure.getMessage(), exception);

            return false;
        }
    }

    private void publishPaymentRequired(Job job) {
        long jobId = Validate.notNull(job.getId(), "id");

        log.info("Job id={} was not started: payment required", jobId);

        eventPublisher.publishEvent(new JobStatusApplicationEvent(jobId, Job.Status.PAYMENT_REQUIRED));
    }

    private boolean saveResumeDataIfStillWaiting(Job job, Map<String, ?> data) {
        long jobId = Validate.notNull(job.getId(), "id");
        Object jobResumeId = job.getMetadata(SuspendedJobs.JOB_RESUME_ID);

        Job currentJob = job;

        for (int attempt = 1;; attempt++) {
            if (currentJob.getStatus() != Job.Status.STARTED ||
                !Objects.equals(jobResumeId, currentJob.getMetadata(SuspendedJobs.JOB_RESUME_ID))) {

                return false;
            }

            Map<String, Object> jobMetadata = new HashMap<>(currentJob.getMetadata());

            jobMetadata.put(MetadataConstants.RESUME_DATA, data);

            currentJob.setMetadata(jobMetadata);

            try {
                jobService.update(currentJob);

                return true;
            } catch (OptimisticLockingFailureException exception) {
                if (attempt == MAX_JOB_SAVE_ATTEMPTS) {
                    throw exception;
                }

                log.debug("Job id={} was updated concurrently, saving its resume data again", jobId);
            }

            currentJob = jobService.getJob(jobId);
        }
    }

    private @Nullable Job setStatusToStopped(long jobId) {
        for (int attempt = 1;; attempt++) {
            Job job = jobService.getJob(jobId);

            if (isStopped(job) || job.getStatus() == Job.Status.CANCELLED) {
                return null;
            }

            try {
                return jobService.setStatusToStopped(jobId);
            } catch (OptimisticLockingFailureException exception) {
                if (attempt == MAX_JOB_SAVE_ATTEMPTS) {
                    throw exception;
                }

                log.debug("Job id={} was updated concurrently, stopping it again", jobId);
            }
        }
    }

    private static String resolveErrorMessage(Exception exception) {
        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            return exception.toString();
        }

        return message;
    }
}
