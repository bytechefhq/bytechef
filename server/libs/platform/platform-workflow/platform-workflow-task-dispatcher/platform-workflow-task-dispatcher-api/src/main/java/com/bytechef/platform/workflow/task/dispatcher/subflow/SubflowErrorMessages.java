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

package com.bytechef.platform.workflow.task.dispatcher.subflow;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.error.ExecutionError;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class SubflowErrorMessages {

    private static final Logger log = LoggerFactory.getLogger(SubflowErrorMessages.class);

    private SubflowErrorMessages() {
    }

    public static String getErrorMessage(Job childJob, TaskExecutionService taskExecutionService) {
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

    public static String tooDeepError(int maxDepth) {
        return "Error: " + tooDeepMessage(maxDepth);
    }

    public static String tooDeepMessage(int maxDepth) {
        return "the chain of agent-to-agent calls exceeded the maximum nesting depth of " + maxDepth
            + "; the target agent may call back into an agent already running in this chain.";
    }
}
