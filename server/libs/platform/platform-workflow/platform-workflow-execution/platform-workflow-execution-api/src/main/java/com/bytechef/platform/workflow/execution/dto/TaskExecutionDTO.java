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

package com.bytechef.platform.workflow.execution.dto;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.error.ExecutionError;
import com.fasterxml.jackson.annotation.JsonFormat;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record TaskExecutionDTO(
    String createdBy, Instant createdDate, Instant endDate, ExecutionError error, long executionTime,
    String icon, @JsonFormat(shape = JsonFormat.Shape.STRING) Long id, Map<String, ?> input,
    @JsonFormat(shape = JsonFormat.Shape.STRING) Long jobId, String lastModifiedBy, Instant lastModifiedDate,
    int maxRetries, Object output, @JsonFormat(shape = JsonFormat.Shape.STRING) Long parentId, int priority,
    int progress, int retryAttempts, String retryDelay, int retryDelayFactor, long retryDelayMillis,
    Instant startDate, TaskExecution.Status status, int taskNumber, String title, String type,
    WorkflowTask workflowTask, List<TaskExecutionDTO> children, List<List<TaskExecutionDTO>> iterations,
    JobDTO childJob, @Nullable Integer childCount, List<ClusterElementCallDTO> clusterElementCalls,
    List<ClusterElementCallRecordDTO> clusterElementCallRecords) {

    public TaskExecutionDTO(
        TaskExecution taskExecution, String title, String icon, Map<String, ?> input, Object output, JobDTO childJob) {

        this(
            taskExecution.getCreatedBy(), taskExecution.getCreatedDate(),
            taskExecution.getEndDate(), taskExecution.getError(), taskExecution.getExecutionTime(), icon,
            taskExecution.getId(), input, taskExecution.getJobId(), taskExecution.getLastModifiedBy(),
            taskExecution.getLastModifiedDate(), taskExecution.getMaxRetries(), output,
            taskExecution.getParentId(), taskExecution.getPriority(), taskExecution.getProgress(),
            taskExecution.getRetryAttempts(), taskExecution.getRetryDelay(), taskExecution.getRetryDelayFactor(),
            taskExecution.getRetryDelayMillis(), taskExecution.getStartDate(), taskExecution.getStatus(),
            taskExecution.getTaskNumber(), title, taskExecution.getType(), taskExecution.getWorkflowTask(),
            List.of(), List.of(), childJob, null, ClusterElementCallDTO.fromMetadata(taskExecution.getMetadata()),
            ClusterElementCallRecordDTO.fromMetadata(taskExecution.getMetadata()));
    }

    private TaskExecutionDTO(
        TaskExecutionDTO taskExecutionDTO, List<TaskExecutionDTO> children, List<List<TaskExecutionDTO>> iterations,
        JobDTO childJob, @Nullable Integer childCount) {

        this(
            taskExecutionDTO.createdBy(), taskExecutionDTO.createdDate(), taskExecutionDTO.endDate(),
            taskExecutionDTO.error(), taskExecutionDTO.executionTime(), taskExecutionDTO.icon(), taskExecutionDTO.id(),
            taskExecutionDTO.input(), taskExecutionDTO.jobId(), taskExecutionDTO.lastModifiedBy(),
            taskExecutionDTO.lastModifiedDate(), taskExecutionDTO.maxRetries(), taskExecutionDTO.output(),
            taskExecutionDTO.parentId(), taskExecutionDTO.priority(), taskExecutionDTO.progress(),
            taskExecutionDTO.retryAttempts(), taskExecutionDTO.retryDelay(), taskExecutionDTO.retryDelayFactor(),
            taskExecutionDTO.retryDelayMillis(), taskExecutionDTO.startDate(), taskExecutionDTO.status(),
            taskExecutionDTO.taskNumber(), taskExecutionDTO.title(), taskExecutionDTO.type(),
            taskExecutionDTO.workflowTask(), children, iterations, childJob, childCount,
            taskExecutionDTO.clusterElementCalls(), taskExecutionDTO.clusterElementCallRecords());
    }

    public @Nullable String label() {
        String taskLabel = workflowTask == null ? null : workflowTask.getLabel();

        if (taskLabel != null && !taskLabel.isBlank()) {
            return taskLabel;
        }

        return title == null ? type : title;
    }

    public TaskExecutionDTO withChildCount(@Nullable Integer childCount) {
        return new TaskExecutionDTO(this, children, iterations, childJob, childCount);
    }

    public TaskExecutionDTO withoutIcon() {
        return new TaskExecutionDTO(
            createdBy, createdDate, endDate, error, executionTime, null, id, input, jobId, lastModifiedBy,
            lastModifiedDate, maxRetries, output, parentId, priority, progress, retryAttempts, retryDelay,
            retryDelayFactor, retryDelayMillis, startDate, status, taskNumber, title, type, workflowTask, children,
            iterations, childJob, childCount, clusterElementCalls, clusterElementCallRecords);
    }

    public static boolean isLoopType(@Nullable String type) {
        return isTaskDispatcherType(type, "loop");
    }

    public static boolean isOnErrorType(@Nullable String type) {
        return isTaskDispatcherType(type, "on-error");
    }

    public TaskExecutionDTO withoutDetails() {
        return new TaskExecutionDTO(
            createdBy, createdDate, endDate, null, executionTime, icon, id, null, jobId, lastModifiedBy,
            lastModifiedDate, maxRetries, null, parentId, priority, progress, retryAttempts, retryDelay,
            retryDelayFactor, retryDelayMillis, startDate, status, taskNumber, title, type, workflowTask,
            children == null ? null : children.stream()
                .map(TaskExecutionDTO::withoutDetails)
                .toList(),
            iterations == null ? null : iterations.stream()
                .map(iteration -> iteration.stream()
                    .map(TaskExecutionDTO::withoutDetails)
                    .toList())
                .toList(),
            childJob == null ? null : childJob.withoutDetails(), childCount,
            clusterElementCalls == null ? null : clusterElementCalls.stream()
                .map(clusterElementCall -> new ClusterElementCallDTO(
                    clusterElementCall.name(), clusterElementCall.status(), clusterElementCall.startDate(),
                    clusterElementCall.endDate(), null))
                .toList(),
            clusterElementCallRecords == null ? null : clusterElementCallRecords.stream()
                .map(clusterElementCallRecord -> new ClusterElementCallRecordDTO(
                    clusterElementCallRecord.id(), clusterElementCallRecord.parentId(),
                    clusterElementCallRecord.workflowNodeName(), clusterElementCallRecord.componentName(),
                    clusterElementCallRecord.toolName(), clusterElementCallRecord.status(),
                    clusterElementCallRecord.startDate(), clusterElementCallRecord.endDate(), null, null, null))
                .toList());
    }

    public static List<TaskExecutionDTO> buildHierarchy(List<TaskExecutionDTO> taskExecutionDTOS) {
        if (taskExecutionDTOS == null || taskExecutionDTOS.isEmpty()) {
            return List.of();
        }

        Map<Long, List<TaskExecutionDTO>> tasksMap = taskExecutionDTOS.stream()
            .filter(taskExecutionDTO -> taskExecutionDTO.parentId() != null)
            .collect(Collectors.groupingBy(TaskExecutionDTO::parentId));

        List<TaskExecutionDTO> topLevelTasks = taskExecutionDTOS.stream()
            .filter(taskExecutionDTO -> taskExecutionDTO.parentId() == null)
            .toList();

        return topLevelTasks.stream()
            .map(taskExecutionDTO -> buildTaskExecutionTree(taskExecutionDTO, tasksMap))
            .toList();
    }

    private static TaskExecutionDTO buildTaskExecutionTree(
        TaskExecutionDTO taskExecutionDTO, Map<Long, List<TaskExecutionDTO>> tasksMap) {

        List<TaskExecutionDTO> taskExecutions = tasksMap.getOrDefault(taskExecutionDTO.id(), List.of());
        String type = taskExecutionDTO.type();

        if (isLoopType(type)) {
            List<List<TaskExecutionDTO>> iterationTaskExecutions = new ArrayList<>();
            List<TaskExecutionDTO> currentIterationTaskExecutions = new ArrayList<>();
            Integer previousTaskNumber = null;

            for (TaskExecutionDTO taskExecution : taskExecutions) {
                if (taskExecution.taskNumber() == 0 && previousTaskNumber != null &&
                    !currentIterationTaskExecutions.isEmpty()) {

                    iterationTaskExecutions.add(new ArrayList<>(currentIterationTaskExecutions));

                    currentIterationTaskExecutions.clear();
                }

                currentIterationTaskExecutions.add(buildTaskExecutionTree(taskExecution, tasksMap));

                previousTaskNumber = taskExecution.taskNumber();
            }

            if (!currentIterationTaskExecutions.isEmpty()) {
                iterationTaskExecutions.add(new ArrayList<>(currentIterationTaskExecutions));
            }

            return new TaskExecutionDTO(
                taskExecutionDTO, List.of(), iterationTaskExecutions, taskExecutionDTO.childJob(),
                taskExecutionDTO.childCount());
        }

        if (isOnErrorType(type)) {
            WorkflowTask workflowTask = taskExecutionDTO.workflowTask();

            Set<String> onErrorBranchTaskNames = getBranchTaskNames(workflowTask, "on-error-branch");

            List<TaskExecutionDTO> mainBranchTaskExecutions = new ArrayList<>();
            List<TaskExecutionDTO> errorBranchTaskExecutions = new ArrayList<>();

            for (TaskExecutionDTO child : taskExecutions) {
                TaskExecutionDTO taskExecutionTree = buildTaskExecutionTree(child, tasksMap);

                String workflowTaskName = null;

                if (taskExecutionTree.workflowTask() != null) {
                    workflowTaskName = taskExecutionTree.workflowTask()
                        .getName();
                }

                if (workflowTaskName != null && onErrorBranchTaskNames.contains(workflowTaskName)) {
                    errorBranchTaskExecutions.add(taskExecutionTree);
                } else {
                    mainBranchTaskExecutions.add(taskExecutionTree);
                }
            }

            List<List<TaskExecutionDTO>> branchItems = new ArrayList<>();

            if (!mainBranchTaskExecutions.isEmpty() || !errorBranchTaskExecutions.isEmpty()) {
                branchItems.add(mainBranchTaskExecutions);
                branchItems.add(errorBranchTaskExecutions);
            }

            return new TaskExecutionDTO(
                taskExecutionDTO, List.of(), branchItems, taskExecutionDTO.childJob(), taskExecutionDTO.childCount());
        }

        List<TaskExecutionDTO> children = taskExecutions.stream()
            .map(child -> buildTaskExecutionTree(child, tasksMap))
            .toList();

        return new TaskExecutionDTO(
            taskExecutionDTO, children, List.of(), taskExecutionDTO.childJob(), taskExecutionDTO.childCount());
    }

    public static Set<String> getBranchTaskNames(@Nullable WorkflowTask workflowTask, String branchKey) {
        if (workflowTask == null) {
            return Set.of();
        }

        List<WorkflowTask> branchTasks = MapUtils.getList(
            workflowTask.getParameters(), branchKey, WorkflowTask.class, List.of());

        return WorkflowTaskUtils.getTasks(branchTasks, null)
            .stream()
            .map(WorkflowTask::getName)
            .collect(Collectors.toCollection(HashSet::new));
    }

    private static boolean isTaskDispatcherType(@Nullable String type, String name) {
        return type != null && name.equalsIgnoreCase(StringUtils.substringBefore(type, "/"));
    }
}
