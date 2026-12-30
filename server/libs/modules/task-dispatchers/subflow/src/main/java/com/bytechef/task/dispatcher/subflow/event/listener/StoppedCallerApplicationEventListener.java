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

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.SubflowJobStopper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
public class StoppedCallerApplicationEventListener implements ApplicationEventListener {

    private static final Logger log = LoggerFactory.getLogger(StoppedCallerApplicationEventListener.class);

    private final JobService jobService;
    private final SubflowJobStopper subflowJobStopper;
    private final TaskExecutionService taskExecutionService;

    @SuppressFBWarnings("EI2")
    public StoppedCallerApplicationEventListener(
        JobFacade jobFacade, ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService,
        TaskExecutionService taskExecutionService) {

        this.jobService = jobService;
        this.subflowJobStopper = new SubflowJobStopper(jobFacade, jobResumeFacadeProvider, jobService);
        this.taskExecutionService = taskExecutionService;
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (!(applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent)) {
            return;
        }

        long jobId = jobStatusApplicationEvent.getJobId();
        Job.Status status = jobStatusApplicationEvent.getStatus();

        try {
            if (status == Job.Status.STOPPED) {
                stopCalledJobs(jobId);
            } else if (status == Job.Status.CREATED) {
                stopIfCallerStopped(jobId);
            }
        } catch (RuntimeException exception) {
            log.error("Failed to pass the stop to or from the workflow calls of job {}", jobId, exception);
        }
    }

    private void stopCalledJobs(long callerJobId) {
        List<Long> childJobIds = jobService.getChildJobIds(callerJobId);

        if (childJobIds.isEmpty()) {
            return;
        }

        Optional<Job> callerJobOptional = jobService.fetchJob(callerJobId);

        if (callerJobOptional.isEmpty()) {
            return;
        }

        Job callerJob = callerJobOptional.get();

        if (callerJob.getStatus() == Job.Status.FAILED) {
            return;
        }

        for (long childJobId : childJobIds) {
            Optional<Job> childJobOptional = jobService.fetchJob(childJobId);

            if (childJobOptional.isPresent() && isUnfinished(childJobOptional.get()) &&
                (isStopped(callerJob) || isCallCancelled(childJobOptional.get()))) {

                subflowJobStopper.stop(callerJobId, childJobId);
            }
        }
    }

    private void stopIfCallerStopped(long childJobId) {
        Optional<Job> childJobOptional = jobService.fetchJob(childJobId);

        if (childJobOptional.isEmpty() || !isUnfinished(childJobOptional.get())) {
            return;
        }

        Optional<TaskExecution> parentTaskExecutionOptional = fetchParentTaskExecution(childJobOptional.get());

        if (parentTaskExecutionOptional.isEmpty()) {
            return;
        }

        TaskExecution parentTaskExecution = parentTaskExecutionOptional.get();

        Long callerJobId = parentTaskExecution.getJobId();

        if (callerJobId == null) {
            return;
        }

        Optional<Job> callerJobOptional = jobService.fetchJob(callerJobId);

        if (callerJobOptional.isEmpty()) {
            return;
        }

        Job callerJob = callerJobOptional.get();

        if (isStopped(callerJob) ||
            (callerJob.getStatus() != Job.Status.FAILED && isCancelled(parentTaskExecution))) {

            subflowJobStopper.stop(callerJobId, childJobId);
        }
    }

    private Optional<TaskExecution> fetchParentTaskExecution(Job childJob) {
        Long parentTaskExecutionId = childJob.getParentTaskExecutionId();

        if (parentTaskExecutionId == null) {
            return Optional.empty();
        }

        return taskExecutionService.fetchTaskExecution(parentTaskExecutionId);
    }

    private boolean isCallCancelled(Job childJob) {
        return fetchParentTaskExecution(childJob)
            .filter(StoppedCallerApplicationEventListener::isCancelled)
            .isPresent();
    }

    private static boolean isCancelled(TaskExecution taskExecution) {
        return taskExecution.getStatus() == TaskExecution.Status.CANCELLED;
    }

    private static boolean isStopped(Job job) {
        return job.getStatus() == Job.Status.STOPPED;
    }

    private static boolean isUnfinished(Job job) {
        Job.Status status = job.getStatus();

        return status == Job.Status.CREATED || status == Job.Status.STARTED || status == Job.Status.WAITING;
    }
}
