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

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.component.definition.ActionDefinition.CallableResponse;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.component.constant.MetadataConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads what a finished sub-workflow job hands back to the agent that launched it. The outcome follows the status the
 * job had when its end was recorded, not its status now, so a failed child that a user later restarts is still read as
 * failed.
 *
 * @author Ivica Cardic
 */
class SubflowOutcomeReader {

    private static final Logger log = LoggerFactory.getLogger(SubflowOutcomeReader.class);

    private final JobService jobService;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;

    @SuppressFBWarnings("EI2")
    SubflowOutcomeReader(
        JobService jobService, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        this.jobService = jobService;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
    }

    SubflowOutcome read(long childJobId, Job.Status recordedStatus) {
        Job childJob;

        try {
            childJob = jobService.getJob(childJobId);
        } catch (RuntimeException exception) {
            log.error("Failed to read sub-workflow job {}", childJobId, exception);

            return new SubflowOutcome.Failed(
                "Sub-workflow job %d could not be read: %s".formatted(childJobId, describe(exception)));
        }

        return read(childJob, recordedStatus);
    }

    SubflowOutcome read(Job childJob, Job.Status recordedStatus) {
        return switch (recordedStatus) {
            case COMPLETED -> buildCompletedOutcome(childJob);
            case FAILED -> new SubflowOutcome.Failed(
                "Sub-workflow '%s' failed: %s".formatted(describeSubflow(childJob), getErrorMessage(childJob)));
            default -> new SubflowOutcome.Failed(
                "Sub-workflow '%s' was %s before it finished".formatted(
                    describeSubflow(childJob), recordedStatus == Job.Status.CANCELLED ? "cancelled" : "stopped"));
        };
    }

    private SubflowOutcome buildCompletedOutcome(Job childJob) {
        try {
            Optional<Object> callableOutput = getCallableResponseOutput(childJob);

            if (callableOutput.isPresent()) {
                return new SubflowOutcome.Completed(callableOutput.get());
            }

            return new SubflowOutcome.Completed(
                childJob.getOutputs() == null ? null : taskFileStorage.readJobOutputs(childJob.getOutputs()));
        } catch (RuntimeException exception) {
            log.error("Failed to read the outputs of sub-workflow job {}", childJob.getId(), exception);

            return new SubflowOutcome.Failed(
                "Sub-workflow '%s' completed but its result could not be read: %s".formatted(
                    describeSubflow(childJob), describe(exception)));
        }
    }

    private String getErrorMessage(Job childJob) {
        List<TaskExecution> taskExecutions;

        try {
            taskExecutions = taskExecutionService.getJobTaskExecutions(Objects.requireNonNull(childJob.getId()));
        } catch (RuntimeException exception) {
            log.error("Failed to read the task executions of sub-workflow job {}", childJob.getId(), exception);

            taskExecutions = List.of();
        }

        for (int index = taskExecutions.size() - 1; index >= 0; index--) {
            TaskExecution taskExecution = taskExecutions.get(index);

            ExecutionError executionError = taskExecution.getError();

            if (taskExecution.getStatus() == TaskExecution.Status.FAILED && executionError != null &&
                executionError.getMessage() != null) {

                return executionError.getMessage();
            }
        }

        ExecutionError jobError = childJob.getError();

        return jobError != null && jobError.getMessage() != null ? jobError.getMessage() : "unknown error";
    }

    /**
     * The exception's message, or its simple class name when it has none, so an error text never reads "null".
     */
    static String describe(RuntimeException exception) {
        String message = exception.getMessage();

        if (message != null) {
            return message;
        }

        Class<?> exceptionClass = exception.getClass();

        return exceptionClass.getSimpleName();
    }

    private static String describeSubflow(Job childJob) {
        String workflowId = childJob.getWorkflowId();

        return workflowId == null ? "unknown" : workflowId;
    }

    private Optional<Object> getCallableResponseOutput(Job job) {
        Optional<TaskExecution> lastTaskExecution = taskExecutionService.fetchLastJobTaskExecution(
            Objects.requireNonNull(job.getId()));

        if (lastTaskExecution.isEmpty()) {
            return Optional.empty();
        }

        TaskExecution taskExecution = lastTaskExecution.get();

        if (!taskExecution.getMetadata()
            .containsKey(MetadataConstants.CALLABLE_RESPONSE)) {

            return Optional.empty();
        }

        CallableResponse callableResponse = ConvertUtils.convertValue(
            taskFileStorage.readTaskExecutionOutput(taskExecution.getOutput()), CallableResponse.class);

        return Optional.ofNullable(callableResponse.output());
    }
}
