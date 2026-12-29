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

package com.bytechef.platform.workflow.execution;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.workflow.execution.exception.JobErrorType;
import com.bytechef.platform.workflow.execution.exception.TaskExecutionErrorType;
import java.util.List;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class JobExecutionErrors {

    private static final Logger log = LoggerFactory.getLogger(JobExecutionErrors.class);

    private JobExecutionErrors() {
    }

    public static void checkForError(Job job, TaskExecutionService taskExecutionService) {
        long jobId = Validate.notNull(job.getId(), "id");

        // A refused job never ran, so without this a synchronous caller would get an empty, successful result.
        if (job.getStatus() == Job.Status.PAYMENT_REQUIRED) {
            throw new ExecutionException(getPaymentRequiredMessage(job), JobErrorType.JOB_PAYMENT_REQUIRED);
        }

        TaskExecution taskExecution = taskExecutionService
            .fetchLastJobTaskExecution(jobId)
            .orElse(null);

        boolean taskExecutionFailed =
            taskExecution != null && taskExecution.getStatus() == TaskExecution.Status.FAILED;

        if (taskExecutionFailed) {
            ExecutionError error = taskExecution.getError();

            if (error != null && error.getMessage() != null) {
                throw new ExecutionException(error.getMessage(), TaskExecutionErrorType.TASK_EXECUTION_FAILED);
            }
        }

        if (taskExecutionFailed || job.getStatus() == Job.Status.FAILED) {
            String errorMessage = findFailedTaskExecutionErrorMessage(
                taskExecutionService.getJobTaskExecutions(jobId));

            if (errorMessage != null) {
                throw new ExecutionException(errorMessage, TaskExecutionErrorType.TASK_EXECUTION_FAILED);
            }
        }

        if (taskExecutionFailed) {
            String message = "Task execution failed for job " + job.getId() + " but no error details are available.";

            if (log.isWarnEnabled()) {
                log.warn(
                    "Detected FAILED task execution without error details for jobId={}, taskExecutionId={}",
                    job.getId(), taskExecution.getId());
            }

            throw new ExecutionException(message, TaskExecutionErrorType.TASK_EXECUTION_FAILED);
        }

        if (job.getStatus() == Job.Status.FAILED) {
            ExecutionError error = job.getError();

            if (error != null && error.getMessage() != null) {
                throw new ExecutionException(error.getMessage(), JobErrorType.JOB_FAILED);
            }

            String message = "Job " + job.getId() + " failed but no error details are available.";

            if (log.isWarnEnabled()) {
                log.warn("Detected FAILED job without error details for jobId={}", job.getId());
            }

            throw new ExecutionException(message, JobErrorType.JOB_FAILED);
        }
    }

    public static void checkCompleted(Job job) {
        Job.Status status = job.getStatus();

        if (status == Job.Status.COMPLETED) {
            return;
        }

        String message;

        if (status == Job.Status.STOPPED) {
            message = "Workflow run " + job.getId() + " was stopped before it completed.";
        } else if (status == Job.Status.WAITING) {
            message = "Workflow run " + job.getId() + " is waiting and has not completed.";
        } else if (status == Job.Status.PAYMENT_REQUIRED) {
            message = getPaymentRequiredMessage(job);
        } else {
            message = "Workflow run " + job.getId() + " ended in status " + status + " without completing.";
        }

        throw new ExecutionException(message, JobErrorType.JOB_NOT_COMPLETED);
    }

    private static String getPaymentRequiredMessage(Job job) {
        return "Workflow run " + job.getId()
            + " was not started: payment is required (no job execution units are left, or the subscription is not active).";
    }

    private static @Nullable String findFailedTaskExecutionErrorMessage(List<TaskExecution> taskExecutions) {
        for (TaskExecution taskExecution : taskExecutions.reversed()) {
            ExecutionError error = taskExecution.getError();

            if (taskExecution.getStatus() == TaskExecution.Status.FAILED && error != null &&
                error.getMessage() != null) {

                return error.getMessage();
            }
        }

        return null;
    }
}
