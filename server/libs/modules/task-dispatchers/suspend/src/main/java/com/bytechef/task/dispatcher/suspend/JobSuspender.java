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

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
public class JobSuspender {

    private static final Logger log = LoggerFactory.getLogger(JobSuspender.class);

    private final ApplicationEventPublisher eventPublisher;
    private final JobService jobService;
    private final TaskStateFacade taskStateFacade;
    private final @Nullable TriggerScheduler triggerScheduler;

    @SuppressFBWarnings("EI")
    public JobSuspender(
        ApplicationEventPublisher eventPublisher, JobService jobService, TaskStateFacade taskStateFacade,
        @Nullable TriggerScheduler triggerScheduler) {

        this.eventPublisher = eventPublisher;
        this.jobService = jobService;
        this.taskStateFacade = taskStateFacade;
        this.triggerScheduler = triggerScheduler;
    }

    public void suspend(long jobId, long taskExecutionId, String jobResumeIdString, Suspend suspend) {
        Outcome outcome = Objects.requireNonNull(writeWithRetries(
            jobId, job -> {
                Assert.isTrue(
                    SuspendedJobs.canRunTasks(job),
                    "Job id=" + jobId + " can not suspend as it is " + job.getStatus());

                if (isWaitingOnAnotherTask(job, taskExecutionId)) {
                    queue(job, taskExecutionId, jobResumeIdString);

                    return new Outcome(false, (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID));
                }

                startWaiting(job, taskExecutionId, jobResumeIdString, suspend, jobMetadata -> {});

                return new Outcome(true, null);
            }));

        if (outcome.waiting()) {
            eventPublisher.publishEvent(JobStatusApplicationEvent.suspended(jobId));

            return;
        }

        restoreTimeout(jobId, outcome.activeJobResumeId());

        if (log.isDebugEnabled()) {
            log.debug(
                "Job id={} already waits on a suspend, queued the suspend of task execution id={}", jobId,
                taskExecutionId);
        }
    }

    public @Nullable Object consumeActiveSuspend(long jobId) {
        return writeWithRetries(
            jobId, job -> {
                Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

                Object resumeData = jobMetadata.remove(MetadataConstants.RESUME_DATA);

                jobMetadata.remove(MetadataConstants.JOB_RESUME_ID);

                job.setMetadata(jobMetadata);

                jobService.update(job);

                return resumeData;
            });
    }

    public void suspendOnNextQueuedSuspend(long jobId) {
        Promotion promotion = writeWithRetries(
            jobId, job -> {
                if (job.getStatus() != Job.Status.STARTED || isHoldingAnActiveSuspend(job)) {
                    return null;
                }

                List<Map<String, Object>> queuedSuspends = getQueuedSuspends(job);

                if (queuedSuspends.isEmpty()) {
                    return null;
                }

                Map<String, Object> queuedSuspend = queuedSuspends.getFirst();

                String jobResumeIdString = (String) queuedSuspend.get(MetadataConstants.JOB_RESUME_ID);

                Optional<Suspend> suspendOptional = taskStateFacade.fetchValue(JobResumeId.parse(jobResumeIdString));

                Number taskExecutionId = (Number) queuedSuspend.get(MetadataConstants.TASK_EXECUTION_RESUME_ID);

                Suspend suspend = suspendOptional.orElseGet(() -> new Suspend(Map.of(), null));

                startWaiting(
                    job, taskExecutionId.longValue(), jobResumeIdString, suspend,
                    jobMetadata -> removeQueuedSuspend(jobMetadata, jobResumeIdString));

                return new Promotion(jobResumeIdString, suspend, suspendOptional.isPresent());
            });

        if (promotion == null) {
            if (log.isDebugEnabled()) {
                log.debug("Job id={} has nothing to promote: no queued suspend, or it is not free to wait", jobId);
            }

            return;
        }

        if (!promotion.suspendStateFound()) {
            log.warn(
                "No suspend state found for the queued jobResumeId={} of job id={}", promotion.jobResumeIdString(),
                jobId);
        }

        eventPublisher.publishEvent(JobStatusApplicationEvent.suspended(jobId));

        Instant expiresAt = promotion.suspend()
            .expiresAt();

        if (expiresAt != null) {
            scheduleTimeout(jobId, promotion.jobResumeIdString(), expiresAt);
        }
    }

    private void restoreTimeout(long jobId, @Nullable String activeJobResumeIdString) {
        if (triggerScheduler == null || activeJobResumeIdString == null) {
            return;
        }

        Optional<Suspend> activeSuspendOptional = taskStateFacade.fetchValue(
            JobResumeId.parse(activeJobResumeIdString));

        Instant expiresAt = activeSuspendOptional.map(Suspend::expiresAt)
            .orElse(null);

        if (expiresAt == null) {
            try {
                triggerScheduler.cancelOneTimeTask(jobId);
            } catch (Exception exception) {
                log.warn("Failed to cancel the suspend timeout task of job {}", jobId, exception);
            }

            return;
        }

        scheduleTimeout(jobId, activeJobResumeIdString, expiresAt);
    }

    private void scheduleTimeout(long jobId, String jobResumeIdString, Instant expiresAt) {
        if (triggerScheduler == null) {
            return;
        }

        try {
            triggerScheduler.scheduleOneTimeTask(
                expiresAt, Map.of(JobResumeId.TIMEOUT_TASK_PARAMETER, jobResumeIdString), jobId);
        } catch (Exception exception) {
            log.warn("Failed to schedule the suspend timeout task of job {}", jobId, exception);
        }
    }

    private void queue(Job job, long taskExecutionId, String jobResumeIdString) {
        List<Map<String, Object>> queuedSuspends = new ArrayList<>(getQueuedSuspends(job));

        queuedSuspends.add(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, jobResumeIdString,
                MetadataConstants.TASK_EXECUTION_RESUME_ID, taskExecutionId));

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.put(MetadataConstants.QUEUED_SUSPENDS, queuedSuspends);

        job.setMetadata(jobMetadata);

        jobService.update(job);
    }

    private void startWaiting(
        Job job, long taskExecutionId, String jobResumeIdString, Suspend suspend,
        Consumer<Map<String, Object>> metadataChange) {

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        metadataChange.accept(jobMetadata);

        jobMetadata.put(MetadataConstants.JOB_RESUME_ID, jobResumeIdString);
        jobMetadata.put(
            MetadataConstants.APPROVAL_RESUME,
            MapUtils.getBoolean(suspend.continueParameters(), MetadataConstants.APPROVAL_RESUME, false));
        jobMetadata.put(
            MetadataConstants.QUESTION_RESUME,
            MapUtils.getBoolean(suspend.continueParameters(), MetadataConstants.QUESTION_RESUME, false));
        jobMetadata.put(
            MetadataConstants.STREAMING_RESUME,
            MapUtils.getBoolean(suspend.continueParameters(), MetadataConstants.STREAMING_RESUME, false));
        jobMetadata.put(
            MetadataConstants.SUBFLOW_RESUME,
            MapUtils.getBoolean(suspend.continueParameters(), MetadataConstants.SUBFLOW_RESUME, false));
        jobMetadata.put(MetadataConstants.TASK_EXECUTION_RESUME_ID, taskExecutionId);

        job.setMetadata(jobMetadata);

        Assert.isTrue(
            job.getStatus() == Job.Status.STARTED,
            "Job id=" + job.getId() + " can not wait as it is " + job.getStatus());

        job.setStatus(Job.Status.WAITING);

        jobService.update(job);
    }

    private static boolean isHoldingAnActiveSuspend(Job job) {
        Object jobResumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        return jobResumeId != null && !jobResumeId.equals(job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));
    }

    /**
     * Reloads and decides again when the versioned write loses; rethrows the last failure when the attempts run out or
     * the thread is interrupted. Side effects belong after this call.
     */
    <T> @Nullable T writeWithRetries(long jobId, Function<Job, @Nullable T> write) {
        AtomicReference<@Nullable T> result = new AtomicReference<>();
        AtomicReference<@Nullable OptimisticLockingFailureException> lastFailure = new AtomicReference<>();

        boolean written = VersionedWriteRetries.retry(
            () -> "writing the suspend state of job " + jobId, attempt -> {
                Job job = jobService.getJob(jobId);

                try {
                    result.set(write.apply(job));

                    return true;
                } catch (OptimisticLockingFailureException exception) {
                    lastFailure.set(exception);

                    return false;
                }
            });

        if (written) {
            return result.get();
        }

        throw Objects.requireNonNull(lastFailure.get());
    }

    private static void removeQueuedSuspend(Map<String, Object> jobMetadata, String jobResumeIdString) {
        List<Map<String, Object>> remainingQueuedSuspends = new ArrayList<>();

        if (jobMetadata.get(MetadataConstants.QUEUED_SUSPENDS) instanceof List<?> queuedSuspends) {
            for (Object queuedSuspend : queuedSuspends) {
                if (queuedSuspend instanceof Map<?, ?> queuedSuspendMap) {
                    if (jobResumeIdString.equals(queuedSuspendMap.get(MetadataConstants.JOB_RESUME_ID))) {
                        continue;
                    }

                    Map<String, Object> typedQueuedSuspend = new HashMap<>();

                    queuedSuspendMap.forEach((key, value) -> typedQueuedSuspend.put(String.valueOf(key), value));

                    remainingQueuedSuspends.add(typedQueuedSuspend);
                }
            }
        }

        if (remainingQueuedSuspends.isEmpty()) {
            jobMetadata.remove(MetadataConstants.QUEUED_SUSPENDS);
        } else {
            jobMetadata.put(MetadataConstants.QUEUED_SUSPENDS, remainingQueuedSuspends);
        }
    }

    private static List<Map<String, Object>> getQueuedSuspends(Job job) {
        if (!(job.getMetadata(MetadataConstants.QUEUED_SUSPENDS) instanceof List<?> queuedSuspends)) {
            return List.of();
        }

        List<Map<String, Object>> typedQueuedSuspends = new ArrayList<>();

        for (Object queuedSuspend : queuedSuspends) {
            if (queuedSuspend instanceof Map<?, ?> queuedSuspendMap) {
                Map<String, Object> typedQueuedSuspend = new HashMap<>();

                queuedSuspendMap.forEach((key, value) -> typedQueuedSuspend.put(String.valueOf(key), value));

                typedQueuedSuspends.add(typedQueuedSuspend);
            }
        }

        return typedQueuedSuspends;
    }

    private static boolean isWaitingOnAnotherTask(Job job, long taskExecutionId) {
        if (job.getMetadata(MetadataConstants.JOB_RESUME_ID) == null) {
            return false;
        }

        return job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID) instanceof Number number &&
            number.longValue() != taskExecutionId;
    }

    private record Outcome(boolean waiting, @Nullable String activeJobResumeId) {
    }

    private record Promotion(String jobResumeIdString, Suspend suspend, boolean suspendStateFound) {
    }
}
