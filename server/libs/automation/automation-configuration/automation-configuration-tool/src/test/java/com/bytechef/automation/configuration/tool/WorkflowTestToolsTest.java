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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.facade.ProjectWorkflowTestFacade;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.tool.model.WorkflowTestResult;
import com.bytechef.automation.configuration.tool.model.WorkflowTestTaskInfo;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import com.bytechef.platform.workflow.test.dto.TriggerDataSource;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowTestToolsTest {

    private static final String WORKFLOW_ID = "wf-1";

    private final ProjectWorkflowTestFacade projectWorkflowTestFacade = mock(ProjectWorkflowTestFacade.class);
    private final ScopedProjectGuard scopedProjectGuard = mock(ScopedProjectGuard.class);
    private final WorkflowTestTools workflowTestTools = new WorkflowTestTools(
        projectWorkflowTestFacade, scopedProjectGuard);
    private final ToolContext toolContext = new ToolContext(Map.of());

    @Test
    void testTestWorkflowMapsCompletedRun() {
        TaskExecutionDTO childTask = taskExecution("childTask", TaskExecution.Status.COMPLETED, Map.of("a", 1), "c");
        TaskExecutionDTO parentTask = taskExecution(
            "parentTask", TaskExecution.Status.COMPLETED, Map.of("x", 1), "p", job(Job.Status.COMPLETED, List.of(
                childTask)));
        TaskExecutionDTO lastTask = taskExecution("lastTask", TaskExecution.Status.COMPLETED, null, "l");

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                42L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of(parentTask, lastTask)), null),
                false, TriggerDataSource.SAMPLE_OUTPUT, null, 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext);

        assertThat(result.testJobId()).isEqualTo(42L);
        assertThat(result.outcome()).isEqualTo("COMPLETED");
        assertThat(result.triggerDataSource()).isEqualTo("SAMPLE_OUTPUT");
        assertThat(result.taskExecutions()).extracting(WorkflowTestTaskInfo::name)
            .containsExactly("parentTask", "childTask", "lastTask");
        assertThat(result.taskExecutions()
            .getFirst()
            .output()).isEqualTo("p");
    }

    @Test
    void testTestWorkflowReportsTheTriggerOutputTheRunUsed() {
        TriggerExecutionDTO triggerExecutionDTO = mock(TriggerExecutionDTO.class);

        when(triggerExecutionDTO.output()).thenReturn(Map.of("x", "sample"));
        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of("trigger_1", Map.of("x", "input")), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of()), triggerExecutionDTO), false,
                TriggerDataSource.INPUTS, Map.of("x", "input"), 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(
            WORKFLOW_ID, Map.of("trigger_1", Map.of("x", "input")), null, toolContext);

        assertThat(result.triggerDataSource()).isEqualTo("INPUTS");
        assertThat(result.triggerOutput()).isEqualTo(Map.of("x", "input"));
    }

    @Test
    void testTestWorkflowReportsNoTriggerOutputWhenTheRunUsedNone() {
        TriggerExecutionDTO triggerExecutionDTO = mock(TriggerExecutionDTO.class);

        when(triggerExecutionDTO.output()).thenReturn(Map.of());
        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of()), triggerExecutionDTO), false,
                TriggerDataSource.NONE, null, 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext);

        assertThat(result.triggerDataSource()).isEqualTo("NONE");
        assertThat(result.triggerOutput()).isNull();
    }

    @Test
    void testTestWorkflowReportsTaskTypeAndDates() {
        Instant startDate = Instant.parse("2026-12-21T10:00:00Z");
        Instant endDate = Instant.parse("2026-12-21T10:00:02Z");

        TaskExecutionDTO taskExecutionDTO = new TaskExecutionDTO(
            null, null, endDate, null, 2000L, null, 1L, Map.of(), 1L, null, null, 0, "out", null, 0, 0, 0, null, 0,
            0L, startDate, TaskExecution.Status.COMPLETED, 0, "Echo", "testComponent/v1/echo", null, List.of(),
            List.of(), null, null, List.of(), List.of());

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of(taskExecutionDTO)), null), false,
                TriggerDataSource.NONE, null, 300));

        WorkflowTestTaskInfo taskInfo = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext)
            .taskExecutions()
            .getFirst();

        assertThat(taskInfo.type()).isEqualTo("testComponent/v1/echo");
        assertThat(taskInfo.startDate()).isEqualTo(startDate);
        assertThat(taskInfo.endDate()).isEqualTo(endDate);
        assertThat(JsonUtils.write(taskInfo))
            .contains("\"startDate\":\"2026-12-21T10:00:00Z\"")
            .contains("\"endDate\":\"2026-12-21T10:00:02Z\"")
            .contains("\"type\":\"testComponent/v1/echo\"");
    }

    @Test
    void testTestWorkflowReportsTimedOut() {
        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.STOPPED, List.of()), null), true,
                TriggerDataSource.NONE, null, 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext);

        assertThat(result.outcome()).isEqualTo("TIMED_OUT");
        assertThat(result.error()).isEqualTo("The test run was stopped after its time limit of 300 seconds.");
    }

    @Test
    void testTestWorkflowTimedOutListsOnlyFinishedTasks() {
        TaskExecutionDTO cancelledChild = taskExecution("cancelledChild", TaskExecution.Status.CANCELLED, null, null);
        TaskExecutionDTO finishedTask = taskExecution("finished", TaskExecution.Status.COMPLETED, null, "ok");
        TaskExecutionDTO failedTask = taskExecution("failed", TaskExecution.Status.FAILED, null, null);
        TaskExecutionDTO cancelledTask = taskExecution(
            "cancelled", TaskExecution.Status.CANCELLED, null, null, job(Job.Status.STOPPED, List.of(cancelledChild)));
        TaskExecutionDTO startedTask = taskExecution("started", TaskExecution.Status.STARTED, null, null);

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L,
                new WorkflowTestExecutionDTO(
                    job(Job.Status.FAILED, List.of(finishedTask, failedTask, cancelledTask, startedTask)), null),
                true, TriggerDataSource.NONE, null, 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext);

        assertThat(result.outcome()).isEqualTo("TIMED_OUT");
        assertThat(result.error()).isEqualTo("boom");
        assertThat(result.taskExecutions()).extracting(WorkflowTestTaskInfo::name)
            .containsExactly("finished", "failed");
    }

    @Test
    void testTestWorkflowListsTasksInsideLoopsAndConditions() {
        TaskExecutionDTO firstIterationTask = nestedTaskExecution(
            "firstIterationTask", TaskExecution.Status.COMPLETED, List.of(), List.of());
        TaskExecutionDTO secondIterationTask = nestedTaskExecution(
            "secondIterationTask", TaskExecution.Status.COMPLETED, List.of(), List.of());
        TaskExecutionDTO loopTask = nestedTaskExecution(
            "loop", TaskExecution.Status.COMPLETED, List.of(),
            List.of(List.of(firstIterationTask), List.of(secondIterationTask)));
        TaskExecutionDTO branchTask = nestedTaskExecution(
            "branchTask", TaskExecution.Status.COMPLETED, List.of(), List.of());
        TaskExecutionDTO conditionTask = nestedTaskExecution(
            "condition", TaskExecution.Status.COMPLETED, List.of(branchTask), List.of());

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of(loopTask, conditionTask)), null),
                false, TriggerDataSource.NONE, null, 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext);

        assertThat(result.taskExecutions()).extracting(WorkflowTestTaskInfo::name)
            .containsExactly("loop", "firstIterationTask", "secondIterationTask", "condition", "branchTask");
    }

    @Test
    void testTestWorkflowTimedOutListsOnlyFinishedNestedTasks() {
        TaskExecutionDTO finishedIterationTask = nestedTaskExecution(
            "finishedIterationTask", TaskExecution.Status.COMPLETED, List.of(), List.of());
        TaskExecutionDTO startedIterationTask = nestedTaskExecution(
            "startedIterationTask", TaskExecution.Status.STARTED, List.of(), List.of());
        TaskExecutionDTO loopTask = nestedTaskExecution(
            "loop", TaskExecution.Status.STARTED, List.of(),
            List.of(List.of(finishedIterationTask), List.of(startedIterationTask)));
        TaskExecutionDTO failedBranchTask = nestedTaskExecution(
            "failedBranchTask", TaskExecution.Status.FAILED, List.of(), List.of());
        TaskExecutionDTO cancelledBranchTask = nestedTaskExecution(
            "cancelledBranchTask", TaskExecution.Status.CANCELLED, List.of(), List.of());
        TaskExecutionDTO conditionTask = nestedTaskExecution(
            "condition", TaskExecution.Status.STARTED, List.of(failedBranchTask, cancelledBranchTask), List.of());

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.STOPPED, List.of(loopTask, conditionTask)), null),
                true, TriggerDataSource.NONE, null, 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext);

        assertThat(result.taskExecutions()).extracting(WorkflowTestTaskInfo::name)
            .containsExactly("finishedIterationTask", "failedBranchTask");
    }

    @Test
    void testTestWorkflowCapsLargeOutput() {
        String largeOutput = "x".repeat(3 * 1024 * 1024);
        TaskExecutionDTO taskExecutionDTO = taskExecution(
            "big", TaskExecution.Status.COMPLETED, Map.of("small", "value"), largeOutput);

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of(taskExecutionDTO)), null), false,
                TriggerDataSource.NONE, null, 300));

        WorkflowTestTaskInfo taskInfo = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext)
            .taskExecutions()
            .getFirst();

        assertThat(taskInfo.input()).isEqualTo(Map.of("small", "value"));
        assertThat(taskInfo.output()).isInstanceOf(Map.class);

        Map<?, ?> output = (Map<?, ?>) taskInfo.output();

        assertThat(output.get("truncated")).isEqualTo(true);
        assertThat((Integer) output.get("originalSizeBytes")).isGreaterThan(8192);
        assertThat(((String) output.get("preview")).length()).isEqualTo(8192);
    }

    @Test
    void testTestWorkflowCapsMultibyteOutputByUtf8Bytes() {
        Map<?, ?> output = getCappedOutput("\u00e9".repeat(10_000));

        String preview = (String) output.get("preview");

        assertThat(preview.getBytes(StandardCharsets.UTF_8).length).isEqualTo(8191);
        assertThat(preview).hasSize(4096);
    }

    @Test
    void testTestWorkflowCapsOutputWithoutSplittingASurrogatePair() {
        Map<?, ?> output = getCappedOutput("\uD83D\uDE00".repeat(5_000));

        String preview = (String) output.get("preview");

        assertThat(preview.getBytes(StandardCharsets.UTF_8).length).isEqualTo(8189);
        assertThat(Character.isHighSurrogate(preview.charAt(preview.length() - 1))).isFalse();
        assertThat(preview).hasSize(4095);
    }

    @Test
    void testTestWorkflowKeepsTheFirstAndLastTasksWhenTheyExceedTheTotalCap() {
        List<TaskExecutionDTO> taskExecutionDTOs = new ArrayList<>();

        for (int index = 0; index < 300; index++) {
            taskExecutionDTOs.add(
                taskExecution("task" + index, TaskExecution.Status.COMPLETED, null, "x".repeat(1000)));
        }

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, taskExecutionDTOs), null), false,
                TriggerDataSource.NONE, null, 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext);

        List<WorkflowTestTaskInfo> taskInfos = result.taskExecutions();

        assertThat(JsonUtils.write(taskInfos)
            .getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(WorkflowTestTools.MAX_TASK_EXECUTIONS_BYTES);
        assertThat(taskInfos.getFirst()
            .name()).isEqualTo("task0");
        assertThat(taskInfos.getLast()
            .name()).isEqualTo("task299");
        assertThat(result.omittedTaskCount()).isPositive();
        assertThat(taskInfos.size() + result.omittedTaskCount()).isEqualTo(300);
    }

    @Test
    void testTestWorkflowOmitsNoTaskUnderTheTotalCap() {
        TaskExecutionDTO taskExecutionDTO = taskExecution("only", TaskExecution.Status.COMPLETED, null, "x");

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of(taskExecutionDTO)), null), false,
                TriggerDataSource.NONE, null, 300));

        WorkflowTestResult result = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext);

        assertThat(result.taskExecutions()).hasSize(1);
        assertThat(result.omittedTaskCount()).isZero();
    }

    @Test
    void testTestWorkflowScopedChatOtherProjectRefused() {
        when(scopedProjectGuard.fetchScopedProjectId(toolContext, ProjectWorkflowErrorType.TEST_WORKFLOW))
            .thenReturn(5L);

        doThrow(new ExecutionException("not accessible", ProjectWorkflowErrorType.TEST_WORKFLOW))
            .when(scopedProjectGuard)
            .checkWorkflow(
                WORKFLOW_ID, ScopedProjectGuard.WORKFLOW_EDIT, toolContext, ProjectWorkflowErrorType.TEST_WORKFLOW);

        assertThatThrownBy(() -> workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext))
            .isInstanceOf(ExecutionException.class);

        verify(projectWorkflowTestFacade, never()).testWorkflow(any(), any(), any());
    }

    @Test
    void testTestWorkflowScopedChatSkipsAutomationChecks() {
        AtomicBoolean skippedChecks = new AtomicBoolean();

        when(scopedProjectGuard.fetchScopedProjectId(toolContext, ProjectWorkflowErrorType.TEST_WORKFLOW))
            .thenReturn(5L);
        when(projectWorkflowTestFacade.testWorkflow(eq(WORKFLOW_ID), any(), any())).thenAnswer(invocation -> {
            skippedChecks.set(AutomationAuthorizationContext.isSkipChecks());

            return new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of()), null), false,
                TriggerDataSource.NONE, null, 300);
        });

        workflowTestTools.testWorkflow(WORKFLOW_ID, Map.of("a", 1), "trigger_1", toolContext);

        assertThat(skippedChecks).isTrue();

        verify(scopedProjectGuard).checkWorkflow(
            WORKFLOW_ID, ScopedProjectGuard.WORKFLOW_EDIT, toolContext, ProjectWorkflowErrorType.TEST_WORKFLOW);
    }

    @Test
    void testWorkflowTestResultJsonNamesTestJobId() {
        WorkflowTestResult result = new WorkflowTestResult(
            7L, "COMPLETED", null, null, null, "NONE", null, List.of(), 0);

        String json = JsonUtils.write(result);

        assertThat(json).contains("\"testJobId\"");
        assertThat(json).doesNotContain("\"id\"");
    }

    private Map<?, ?> getCappedOutput(String output) {
        TaskExecutionDTO taskExecutionDTO = taskExecution("big", TaskExecution.Status.COMPLETED, null, output);

        when(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .thenReturn(new WorkflowTestRunDTO(
                1L, new WorkflowTestExecutionDTO(job(Job.Status.COMPLETED, List.of(taskExecutionDTO)), null), false,
                TriggerDataSource.NONE, null, 300));

        WorkflowTestTaskInfo taskInfo = workflowTestTools.testWorkflow(WORKFLOW_ID, null, null, toolContext)
            .taskExecutions()
            .getFirst();

        return (Map<?, ?>) taskInfo.output();
    }

    private static JobDTO job(Job.Status status, List<TaskExecutionDTO> taskExecutionDTOs) {
        return new JobDTO(
            null, Instant.now(), 0, Instant.now(), status == Job.Status.FAILED
                ? new ExecutionError("boom", List.of()) : null,
            1L, Map.of(), null, null, null, Map.of(), Map.of(), null, 0, Instant.now(), status, taskExecutionDTOs, 0,
            List.of(), WORKFLOW_ID);
    }

    private static TaskExecutionDTO nestedTaskExecution(
        String type, TaskExecution.Status status, List<TaskExecutionDTO> children,
        List<List<TaskExecutionDTO>> iterations) {

        return new TaskExecutionDTO(
            null, null, null, null, 0L, null, 1L, null, 1L, null, null, 0, null, null, 0, 0, 0, null, 0, 0L, null,
            status, 0, type, type, null, children, iterations, null, null, List.of(), List.of());
    }

    private static TaskExecutionDTO taskExecution(
        String type, TaskExecution.Status status, Map<String, ?> input, Object output) {

        return taskExecution(type, status, input, output, null);
    }

    private static TaskExecutionDTO taskExecution(
        String type, TaskExecution.Status status, Map<String, ?> input, Object output, JobDTO childJob) {

        return new TaskExecutionDTO(
            null, null, null, null, 0L, null, 1L, input, 1L, null, null, 0, output, null, 0, 0, 0, null, 0, 0L, null,
            status, 0, type, type, null, List.of(), List.of(), childJob, null, List.of(), List.of());
    }
}
