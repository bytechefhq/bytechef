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

package com.bytechef.automation.configuration.tool;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.facade.ProjectWorkflowTestFacade;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.tool.model.WorkflowTestResult;
import com.bytechef.automation.configuration.tool.model.WorkflowTestTaskInfo;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.test.dto.TriggerDataSource;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class WorkflowTestTools {

    static final int MAX_VALUE_BYTES = 8 * 1024;

    private static final String TIMED_OUT = "TIMED_OUT";

    private final ProjectWorkflowTestFacade projectWorkflowTestFacade;
    private final ScopedProjectGuard scopedProjectGuard;

    @SuppressFBWarnings("EI")
    public WorkflowTestTools(
        ProjectWorkflowTestFacade projectWorkflowTestFacade, ScopedProjectGuard scopedProjectGuard) {

        this.projectWorkflowTestFacade = projectWorkflowTestFacade;
        this.scopedProjectGuard = scopedProjectGuard;
    }

    @Tool(
        description = "Run a project workflow once the way the workflow editor's Test button does and return the result: outcome (COMPLETED, FAILED, STOPPED or TIMED_OUT), each task's input, output and error, and the trigger output. It calls real systems with the workflow's DEVELOPMENT test connections (bind them with saveWorkflowTestConnection, environment DEVELOPMENT). Trigger data comes from inputs keyed by the trigger name, else from the trigger's saved sample output (triggerDataSource says which); passing inputs replaces the saved test inputs. Steps that pause a run need a saved resumed sample output, or the test is refused. Large values are cut to 8 KB. testJobId cannot be read again with getWorkflowExecution.")
    public WorkflowTestResult testWorkflow(
        @ToolParam(description = "The id of the workflow to test") String workflowId,
        @ToolParam(
            required = false,
            description = "Test inputs. Keyed by the trigger name for the trigger's output, and by input names for the workflow's inputs. Omit it to use the saved test inputs") @Nullable Map<String, Object> inputs,
        @ToolParam(
            required = false,
            description = "The name of the trigger to test, when the workflow has more than one") @Nullable String triggerName,
        ToolContext toolContext) {

        scopedProjectGuard.checkWorkflow(
            workflowId, ScopedProjectGuard.WORKFLOW_EDIT, toolContext, ProjectWorkflowErrorType.TEST_WORKFLOW);

        try {
            Map<String, Object> testInputs = inputs == null ? Map.of() : inputs;

            WorkflowTestRunDTO workflowTestRunDTO;

            if (scopedProjectGuard.fetchScopedProjectId(toolContext) == null) {
                workflowTestRunDTO = projectWorkflowTestFacade.testWorkflow(workflowId, testInputs, triggerName);
            } else {
                workflowTestRunDTO = testWorkflowSkippingAutomationChecks(workflowId, testInputs, triggerName);
            }

            return toResult(workflowTestRunDTO);
        } catch (ExecutionException | ConfigurationException exception) {
            throw exception;
        } catch (Exception exception) {
            throw ToolUtils.toToolExecutionException("test workflow", exception,
                ProjectWorkflowErrorType.TEST_WORKFLOW);
        }
    }

    private WorkflowTestRunDTO testWorkflowSkippingAutomationChecks(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName) {

        try {
            return AutomationAuthorizationContext.callSkippingChecks(
                () -> projectWorkflowTestFacade.testWorkflow(workflowId, inputs, triggerName));
        } catch (RuntimeException | Error exception) {
            throw exception;
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }

    private static WorkflowTestResult toResult(WorkflowTestRunDTO workflowTestRunDTO) {
        WorkflowTestExecutionDTO workflowTestExecutionDTO = workflowTestRunDTO.workflowTestExecution();

        JobDTO jobDTO = workflowTestExecutionDTO.job();

        boolean timedOut = workflowTestRunDTO.timedOut();

        List<WorkflowTestTaskInfo> taskInfos = new ArrayList<>();

        collectTaskInfos(jobDTO.taskExecutions(), timedOut, taskInfos);

        String outcome = timedOut ? TIMED_OUT : getStatusName(jobDTO.status());
        String error = getErrorMessage(jobDTO.error());

        if (timedOut && error == null) {
            error = getTimeLimitMessage(workflowTestRunDTO.timeLimitSeconds());
        }

        Object triggerOutput = capValue(workflowTestRunDTO.triggerOutput());
        TriggerDataSource triggerDataSource = workflowTestRunDTO.triggerDataSource();

        return new WorkflowTestResult(
            workflowTestRunDTO.jobId(), outcome, jobDTO.startDate(), jobDTO.endDate(), error,
            triggerDataSource.name(), triggerOutput, taskInfos);
    }

    private static void collectTaskInfos(
        @Nullable List<TaskExecutionDTO> taskExecutionDTOs, boolean timedOut, List<WorkflowTestTaskInfo> taskInfos) {

        if (taskExecutionDTOs == null) {
            return;
        }

        for (TaskExecutionDTO taskExecutionDTO : taskExecutionDTOs) {
            if (!timedOut || isFinished(taskExecutionDTO.status())) {
                taskInfos.add(toTaskInfo(taskExecutionDTO));
            }

            collectTaskInfos(taskExecutionDTO.children(), timedOut, taskInfos);

            List<List<TaskExecutionDTO>> iterations = taskExecutionDTO.iterations();

            if (iterations != null) {
                for (List<TaskExecutionDTO> iteration : iterations) {
                    collectTaskInfos(iteration, timedOut, taskInfos);
                }
            }

            JobDTO childJobDTO = taskExecutionDTO.childJob();

            if (childJobDTO != null) {
                collectTaskInfos(childJobDTO.taskExecutions(), timedOut, taskInfos);
            }
        }
    }

    private static String getTimeLimitMessage(long timeLimitSeconds) {
        if (timeLimitSeconds <= 0) {
            return "The test run was stopped after its time limit.";
        }

        return "The test run was stopped after its time limit of %d seconds.".formatted(timeLimitSeconds);
    }

    private static boolean isFinished(TaskExecution.@Nullable Status status) {
        return status == TaskExecution.Status.COMPLETED || status == TaskExecution.Status.FAILED;
    }

    private static WorkflowTestTaskInfo toTaskInfo(TaskExecutionDTO taskExecutionDTO) {
        WorkflowTask workflowTask = taskExecutionDTO.workflowTask();

        String name = workflowTask == null ? taskExecutionDTO.type() : workflowTask.getName();

        return new WorkflowTestTaskInfo(
            name, taskExecutionDTO.title(), taskExecutionDTO.type(), getStatusName(taskExecutionDTO.status()),
            taskExecutionDTO.startDate(), taskExecutionDTO.endDate(), capValue(taskExecutionDTO.input()),
            capValue(taskExecutionDTO.output()),
            getErrorMessage(taskExecutionDTO.error()));
    }

    private static @Nullable String getErrorMessage(@Nullable ExecutionError executionError) {
        return executionError == null ? null : executionError.getMessage();
    }

    private static @Nullable String getStatusName(@Nullable Enum<?> status) {
        return status == null ? null : status.name();
    }

    private static @Nullable Object capValue(@Nullable Object value) {
        if (value == null) {
            return null;
        }

        String json = JsonUtils.write(value);
        int sizeBytes = json.getBytes(StandardCharsets.UTF_8).length;

        if (sizeBytes <= MAX_VALUE_BYTES) {
            return value;
        }

        return Map.of(
            "truncated", true, "originalSizeBytes", sizeBytes, "preview", getUtf8Prefix(json, MAX_VALUE_BYTES));
    }

    private static String getUtf8Prefix(String text, int maxBytes) {
        int byteCount = 0;
        int index = 0;

        while (index < text.length()) {
            int codePoint = text.codePointAt(index);

            int codePointBytes = getUtf8Length(codePoint);

            if (byteCount + codePointBytes > maxBytes) {
                break;
            }

            byteCount += codePointBytes;
            index += Character.charCount(codePoint);
        }

        return text.substring(0, index);
    }

    private static int getUtf8Length(int codePoint) {
        if (codePoint < 0x80) {
            return 1;
        }

        if (codePoint < 0x800) {
            return 2;
        }

        if (codePoint < 0x10000) {
            return 3;
        }

        return 4;
    }
}
