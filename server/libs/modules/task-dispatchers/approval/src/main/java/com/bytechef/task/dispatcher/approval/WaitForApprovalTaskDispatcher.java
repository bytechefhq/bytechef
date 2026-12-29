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

package com.bytechef.task.dispatcher.approval;

import static com.bytechef.task.dispatcher.approval.constant.WaitForApprovalTaskDispatcherConstants.WAIT_FOR_APPROVAL;

import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolver;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.domain.TaskExecution.Status;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Deprecated
public class WaitForApprovalTaskDispatcher implements TaskDispatcher<TaskExecution>, TaskDispatcherResolver {

    private static final Logger log = LoggerFactory.getLogger(WaitForApprovalTaskDispatcher.class);

    private static final int MAX_JOB_SAVE_ATTEMPTS = 5;

    private final ApplicationEventPublisher eventPublisher;
    private final JobService jobService;
    private final TaskExecutionService taskExecutionService;

    @SuppressFBWarnings("EI")
    public WaitForApprovalTaskDispatcher(
        ApplicationEventPublisher eventPublisher, JobService jobService, TaskExecutionService taskExecutionService) {

        this.eventPublisher = eventPublisher;
        this.jobService = jobService;
        this.taskExecutionService = taskExecutionService;
    }

    @Override
    public void dispatch(TaskExecution taskExecution) {
        taskExecution.setStartDate(Instant.now());
        taskExecution.setStatus(Status.STARTED);

        taskExecution = taskExecutionService.update(taskExecution);

        long jobId = Objects.requireNonNull(taskExecution.getJobId());

        if (!startWaiting(jobId)) {
            log.debug("Job id={} was stopped before it could wait for an approval", jobId);

            return;
        }

        eventPublisher.publishEvent(JobStatusApplicationEvent.suspended(jobId));

        if (log.isDebugEnabled()) {
            log.debug("Wait for Approval task execution completed: {}", taskExecution);
        }
    }

    private boolean startWaiting(long jobId) {
        for (int attempt = 1;; attempt++) {
            Job job = jobService.getJob(jobId);

            if (job.getStatus() == Job.Status.STOPPED || job.getStatus() == Job.Status.CANCELLED) {
                return false;
            }

            Assert.isTrue(
                job.getStatus() == Job.Status.STARTED,
                "Job id=" + jobId + " can not wait for an approval as it is " + job.getStatus());

            Map<String, Object> metadata = new HashMap<>(job.getMetadata());

            metadata.put(SuspendedJobs.WAIT_FOR_APPROVAL, true);

            job.setMetadata(metadata);
            job.setStatus(Job.Status.WAITING);

            try {
                jobService.update(job);

                return true;
            } catch (OptimisticLockingFailureException exception) {
                if (attempt == MAX_JOB_SAVE_ATTEMPTS) {
                    throw exception;
                }

                log.debug("Job id={} was updated concurrently, making it wait again", jobId);
            }
        }
    }

    @Override
    public TaskDispatcher<? extends Task> resolve(Task task) {
        if (Objects.equals(task.getType(), WAIT_FOR_APPROVAL + "/v1")) {
            return this;
        }

        return null;
    }
}
