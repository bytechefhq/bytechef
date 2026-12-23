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

package com.bytechef.task.dispatcher.suspend;

import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
public class SuspendTaskDispatcherPreSendProcessor implements TaskDispatcherPreSendProcessor {

    private static final AtomicBoolean CANCEL_UNSUPPORTED_WARNED = new AtomicBoolean();

    private static final Logger log = LoggerFactory.getLogger(SuspendTaskDispatcherPreSendProcessor.class);

    private final JobService jobService;
    private final JobSuspender jobSuspender;
    private final TaskStateFacade taskStateFacade;
    private final @Nullable TriggerScheduler triggerScheduler;

    @SuppressFBWarnings("EI")
    public SuspendTaskDispatcherPreSendProcessor(
        ApplicationEventPublisher eventPublisher, JobService jobService, TaskStateFacade taskStateFacade,
        @Nullable TriggerScheduler triggerScheduler) {

        this.jobService = jobService;
        this.jobSuspender = new JobSuspender(eventPublisher, jobService, taskStateFacade, triggerScheduler);
        this.taskStateFacade = taskStateFacade;
        this.triggerScheduler = triggerScheduler;
    }

    @Override
    public boolean canProcess(TaskExecution taskExecution) {
        Job job = jobService.getJob(Validate.notNull(taskExecution.getJobId(), "jobId"));

        if (job.getMetadata(MetadataConstants.JOB_RESUME_ID) == null) {
            return false;
        }

        Object taskExecutionResumeId = job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            return true;
        }

        return taskExecutionResumeId instanceof Number number &&
            Objects.equals(number.longValue(), taskExecution.getId());
    }

    @Override
    public TaskExecution process(TaskExecution taskExecution) {
        long jobId = Validate.notNull(taskExecution.getJobId(), "jobId");

        Job job = jobService.getJob(jobId);

        String jobResumeIdString = (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        JobResumeId jobResumeId = JobResumeId.parse(jobResumeIdString);

        Optional<Suspend> suspendOptional = taskStateFacade.fetchValue(jobResumeId);

        ConsumedResume consumedResume = jobSuspender.writeWithRetries(
            jobId, currentJob -> consumeResumeIfStillWaiting(currentJob, jobResumeIdString));

        if (consumedResume == null) {
            log.debug(
                "Job id={} no longer waits for jobResumeId={}, cancelling task id={}", jobId, jobResumeId,
                taskExecution.getId());

            taskExecution.setEndDate(Instant.now());
            taskExecution.setStatus(TaskExecution.Status.CANCELLED);

            return taskExecution;
        }

        if (suspendOptional.isPresent()) {
            Suspend suspend = suspendOptional.get();

            taskExecution.putMetadata(MetadataConstants.SUSPEND, suspend);

            if (suspend.expiresAt() != null) {
                cancelTimeoutTask(jobId);
            }
        } else {
            log.warn("No suspend state found for jobResumeId={}", jobResumeId);

            cancelTimeoutTask(jobId);
        }

        if (consumedResume.data() == null) {
            Map<String, Object> taskExecutionMetadata = new HashMap<>(taskExecution.getMetadata());

            taskExecutionMetadata.remove(MetadataConstants.RESUME_DATA);

            taskExecution.setMetadata(taskExecutionMetadata);
        } else {
            taskExecution.putMetadata(MetadataConstants.RESUME_DATA, consumedResume.data());
        }

        taskStateFacade.delete(jobResumeId);

        jobSuspender.suspendOnNextQueuedSuspend(jobId);

        return taskExecution;
    }

    private @Nullable ConsumedResume consumeResumeIfStillWaiting(Job job, String jobResumeIdString) {
        if (job.getStatus() != Job.Status.STARTED ||
            !Objects.equals(jobResumeIdString, job.getMetadata(MetadataConstants.JOB_RESUME_ID))) {

            return null;
        }

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        Object resumeData = jobMetadata.remove(MetadataConstants.RESUME_DATA);

        jobMetadata.remove(MetadataConstants.JOB_RESUME_ID);

        job.setMetadata(jobMetadata);

        jobService.update(job);

        return new ConsumedResume(resumeData);
    }

    private void cancelTimeoutTask(long jobId) {
        if (triggerScheduler == null) {
            return;
        }

        try {
            triggerScheduler.cancelOneTimeTask(jobId);
        } catch (UnsupportedOperationException exception) {
            if (CANCEL_UNSUPPORTED_WARNED.compareAndSet(false, true)) {
                log.warn(
                    "The trigger scheduler cannot cancel suspend timeout tasks; a resumed job's timeout task still " +
                        "fires and is ignored only where the expired suspend can be checked");
            }
        } catch (Exception exception) {
            log.warn("Failed to cancel the suspend timeout task of job {}", jobId, exception);
        }
    }

    private record ConsumedResume(@Nullable Object data) {
    }
}
