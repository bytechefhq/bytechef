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

package com.bytechef.atlas.execution.service;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.commons.util.MapUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 * @author Igor Beslic
 */
@Transactional
public class TaskExecutionServiceImpl implements TaskExecutionService {

    // a task has at most a few retries
    private static final int ATTEMPTS_PAGE_SIZE = 20;
    private static final int PARALLEL_ATTEMPTS_PAGE_SIZE = 200;

    private static final Logger log = LoggerFactory.getLogger(TaskExecutionServiceImpl.class);

    private static final int ITERATION_START_TASK_NUMBER = 0;

    private final TaskExecutionRepository taskExecutionRepository;

    @SuppressFBWarnings("EI2")
    public TaskExecutionServiceImpl(TaskExecutionRepository taskExecutionRepository) {
        this.taskExecutionRepository = taskExecutionRepository;
    }

    @Override
    public boolean cancelIfUnfinished(long id) {
        TaskExecution taskExecution = taskExecutionRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new IllegalStateException(String.format("TaskExecution with id '%s' not found", id)));

        try {
            TaskExecution.Status status = taskExecution.getStatus();

            if (status.isTerminated()) {
                return false;
            }

            taskExecution.setEndDate(Instant.now());
            taskExecution.setStatus(TaskExecution.Status.CANCELLED);

            taskExecutionRepository.save(taskExecution);

            return true;
        } finally {
            taskExecutionRepository.unlockForUpdate(id);
        }
    }

    @Override
    public List<TaskExecution> claimLostTaskExecutions(Instant heartbeatDateBefore) {
        Instant now = Instant.now();

        List<Long> claimedIds = taskExecutionRepository.findAllUnfinishedIdsByHeartbeatDateBefore(heartbeatDateBefore)
            .stream()
            .filter(id -> taskExecutionRepository.updateHeartbeatDateIfBefore(id, now, heartbeatDateBefore) == 1)
            .toList();

        return taskExecutionRepository.findAllByIdIn(claimedIds);
    }

    @Override
    public boolean completeIfNotCancelled(long id) {
        TaskExecution taskExecution = taskExecutionRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new IllegalStateException(String.format("TaskExecution with id '%s' not found", id)));

        try {
            TaskExecution.Status status = taskExecution.getStatus();

            // A task is already failed here when its worker was taken for dead, and a retry may be running

            if (status == TaskExecution.Status.CANCELLED || status == TaskExecution.Status.FAILED) {
                return false;
            }

            taskExecution.setStatus(TaskExecution.Status.COMPLETED);

            taskExecutionRepository.save(taskExecution);

            return true;
        } finally {
            taskExecutionRepository.unlockForUpdate(id);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public long countJobTaskExecutions(long jobId, List<Long> supersededTaskExecutionIds) {
        return taskExecutionRepository.countLatestAttemptsByJobId(jobId, supersededTaskExecutionIds);
    }

    @Override
    public TaskExecution create(TaskExecution taskExecution) {
        Validate.notNull(taskExecution, "'taskExecution' must not be null");
        Validate.isTrue(taskExecution.getId() == null, "'taskExecution.id' must be null");
        Validate.notNull(taskExecution.getWorkflowTask(), "'taskExecution.workflowTask' must not be null");

        return taskExecutionRepository.save(taskExecution);
    }

    @Override
    public void delete(long id) {
        taskExecutionRepository.findById(id);
    }

    @Override
    public void deleteJobTaskExecutions(long jobId) {
        List<TaskExecution> taskExecutions = taskExecutionRepository.findAllByJobIdOrderByIdDesc(jobId);

        for (TaskExecution taskExecution : taskExecutions) {
            taskExecutionRepository.deleteById(Validate.notNull(taskExecution.getId(), "id"));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TaskExecution> fetchLastCancelledLeafJobTaskExecution(long jobId) {
        return taskExecutionRepository.findLastCancelledLeafByJobId(jobId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TaskExecution> fetchLastFailedJobTaskExecution(long jobId) {
        return taskExecutionRepository.findLastFailedWithErrorByJobId(jobId);
    }

    @Override
    public Optional<TaskExecution> fetchLastJobTaskExecution(long jobId) {
        return taskExecutionRepository.findLastByJobId(jobId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TaskExecution> fetchLastStartedJobTaskExecution(long jobId) {
        return taskExecutionRepository.findLastStartedByJobId(jobId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TaskExecution> fetchTaskExecution(long id) {
        return taskExecutionRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> getChildCounts(List<Long> parentIds) {
        return taskExecutionRepository.countAllByParentIdIn(parentIds);
    }

    @Override
    @Transactional(readOnly = true)
    public int getChildIndex(TaskExecution taskExecution) {
        long precedingCount = taskExecutionRepository.countByParentIdAndCreatedDateBeforeOrEqual(
            Validate.notNull(taskExecution.getParentId(), "parentId"),
            Validate.notNull(taskExecution.getCreatedDate(), "createdDate"),
            Validate.notNull(taskExecution.getId(), "id"));

        return Math.toIntExact(precedingCount - 1);
    }

    @Override
    @Transactional(readOnly = true)
    public int getIterationIndex(TaskExecution taskExecution) {
        long parentId = Validate.notNull(taskExecution.getParentId(), "parentId");

        long precedingCount = taskExecutionRepository.countByParentIdAndTaskNumberAndCreatedDateBeforeOrEqual(
            parentId, ITERATION_START_TASK_NUMBER, Validate.notNull(taskExecution.getCreatedDate(), "createdDate"),
            Validate.notNull(taskExecution.getId(), "id"));

        List<Long> leadingIterationParentIds = taskExecutionRepository.findAllIdsByIdInAndFirstChildTaskNumberNot(
            List.of(parentId), ITERATION_START_TASK_NUMBER);

        return Math.toIntExact(precedingCount + leadingIterationParentIds.size() - 1);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> getIterationCounts(List<Long> parentIds) {
        Map<Long, Long> iterationCounts = new HashMap<>(
            taskExecutionRepository.countAllByParentIdInAndTaskNumber(parentIds, ITERATION_START_TASK_NUMBER));

        for (long parentId : taskExecutionRepository.findAllIdsByIdInAndFirstChildTaskNumberNot(
            parentIds, ITERATION_START_TASK_NUMBER)) {

            iterationCounts.merge(parentId, 1L, Long::sum);
        }

        return iterationCounts;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getLatestAttemptFailedLeafJobTaskExecutions(
        long jobId, List<Long> supersededTaskExecutionIds, int pageNumber, int pageSize) {

        return taskExecutionRepository.findAllLatestAttemptFailedLeavesByJobIdOrderByCreatedDate(
            jobId, supersededTaskExecutionIds, pageSize, (long) pageNumber * pageSize);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getParentIterationStartTaskExecutions(long parentId, long offset, int limit) {
        return taskExecutionRepository.findAllByParentIdAndTaskNumberOrderByCreatedDate(
            parentId, ITERATION_START_TASK_NUMBER, limit, offset);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> getParentTaskExecutionIds(long parentId) {
        return taskExecutionRepository.findAllIdsByParentIdOrderByCreatedDate(parentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getParentTaskExecutions(long parentId, int pageNumber, int pageSize) {
        return taskExecutionRepository.findAllByParentIdOrderByCreatedDate(
            parentId, pageSize, (long) pageNumber * pageSize);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getParentTaskExecutionsBetween(
        long parentId, TaskExecution fromTaskExecution, TaskExecution toTaskExecution) {

        return taskExecutionRepository.findAllByParentIdAndCreatedDateBetweenOrderByCreatedDate(
            parentId, fromTaskExecution.getCreatedDate(), Validate.notNull(fromTaskExecution.getId(), "fromId"),
            toTaskExecution.getCreatedDate(), Validate.notNull(toTaskExecution.getId(), "toId"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getParentTaskExecutionsFrom(long parentId, TaskExecution fromTaskExecution) {
        return taskExecutionRepository.findAllByParentIdAndCreatedDateFromOrderByCreatedDate(
            parentId, fromTaskExecution.getCreatedDate(), Validate.notNull(fromTaskExecution.getId(), "fromId"));
    }

    @Override
    @Transactional(readOnly = true)
    public TaskExecution getTaskExecution(long id) {
        return taskExecutionRepository.findById(id)
            .orElseThrow(() -> new IllegalStateException(String.format("TaskExecution with id '%s' not found", id)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getTaskExecutions(List<Long> ids) {
        List<Long> distinctIds = ids.stream()
            .distinct()
            .toList();

        Map<Long, TaskExecution> taskExecutionMap = new HashMap<>();

        for (TaskExecution taskExecution : taskExecutionRepository.findAllByIdIn(distinctIds)) {
            taskExecutionMap.put(taskExecution.getId(), taskExecution);
        }

        if (taskExecutionMap.size() < distinctIds.size() && log.isWarnEnabled()) {
            log.warn(
                "Task executions not found, ids={}", distinctIds.stream()
                    .filter(id -> !taskExecutionMap.containsKey(id))
                    .toList());
        }

        return ids.stream()
            .map(taskExecutionMap::get)
            .filter(Objects::nonNull)
            .toList();
    }

    @Override
    public TaskExecution getTaskExecutionForUpdate(long id) {
        return taskExecutionRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new IllegalStateException(String.format("TaskExecution with id '%s' not found", id)));
    }

    @Override
    public List<TaskExecution> getJobTaskExecutions(long jobId) {
        return taskExecutionRepository.findAllByJobIdOrderByCreatedDate(jobId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getJobUnfinishedTaskExecutions(long jobId) {
        return taskExecutionRepository.findAllUnfinishedByJobId(jobId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getJobTopLevelTaskExecutions(long jobId) {
        return taskExecutionRepository.findAllByJobIdAndParentIdIsNullOrderByCreatedDate(jobId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskExecution> getParentTaskExecutions(long parentId) {
        return taskExecutionRepository.findAllByParentIdOrderByTaskNumber(parentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> getEarlierTaskExecutionIds(long id, List<Long> jobIds) {
        Deque<TaskExecution> path = new ArrayDeque<>();

        TaskExecution taskExecution = getTaskExecution(id);

        path.push(taskExecution);

        while (taskExecution.getParentId() != null) {
            taskExecution = getTaskExecution(taskExecution.getParentId());

            path.push(taskExecution);
        }

        TaskExecution topLevelTaskExecution = path.pop();

        List<TaskExecution> sameTaskExecutions = new ArrayList<>();

        for (long jobId : jobIds) {
            taskExecutionRepository.findAllByJobIdAndParentIdIsNullOrderByCreatedDate(jobId)
                .stream()
                .filter(curTaskExecution -> isSameTask(curTaskExecution, topLevelTaskExecution))
                .forEach(sameTaskExecutions::add);
        }

        while (!path.isEmpty()) {
            TaskExecution childTaskExecution = path.pop();

            long round = getRound(childTaskExecution, Validate.notNull(childTaskExecution.getParentId(), "parentId"));

            List<TaskExecution> sameChildTaskExecutions = new ArrayList<>();

            for (TaskExecution sameTaskExecution : sameTaskExecutions) {
                long parentId = Validate.notNull(sameTaskExecution.getId(), "id");

                sameChildTaskExecutions.addAll(getAttempts(parentId, childTaskExecution, round));
            }

            sameTaskExecutions = sameChildTaskExecutions;
        }

        return sameTaskExecutions.stream()
            .map(TaskExecution::getId)
            .filter(sameTaskExecutionId -> sameTaskExecutionId < id)
            .sorted(Comparator.reverseOrder())
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public String getTaskPath(long id) {
        // the stored creation date is rounded, so the task execution is always read here

        TaskExecution taskExecution = getTaskExecution(id);
        Deque<String> segments = new ArrayDeque<>();

        while (taskExecution.getParentId() != null) {
            long parentId = taskExecution.getParentId();

            long round = getRound(taskExecution, parentId);

            segments.addFirst(taskExecution.getTaskNumber() + ":" + taskExecution.getName() + ":" + round);

            taskExecution = getTaskExecution(parentId);
        }

        segments.addFirst(taskExecution.getTaskNumber() + ":" + taskExecution.getName());

        return String.join("/", segments);
    }

    @Override
    public void saveHeartbeats(
        List<Long> runningTaskExecutionIds, List<Long> finishedTaskExecutionIds, Instant heartbeatDate) {

        if (!runningTaskExecutionIds.isEmpty()) {
            taskExecutionRepository.updateHeartbeatDate(runningTaskExecutionIds, heartbeatDate);
        }

        if (!finishedTaskExecutionIds.isEmpty()) {
            taskExecutionRepository.clearHeartbeatDate(finishedTaskExecutionIds);
        }
    }

    @Override
    public TaskExecution update(TaskExecution taskExecution) {
        Validate.notNull(taskExecution, "'taskExecution' must not be null");

        long id = Validate.notNull(taskExecution.getId(), "id");

        TaskExecution currentTaskExecution = taskExecutionRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new IllegalStateException(String.format("TaskExecution with id '%s' not found", id)));

        try {
            TaskExecution.Status currentStatus = currentTaskExecution.getStatus();
            TaskExecution.Status status = taskExecution.getStatus();

            if (currentStatus.isTerminated() && status == TaskExecution.Status.STARTED) {
                currentTaskExecution.setStartDate(taskExecution.getStartDate());

                taskExecution = currentTaskExecution;
            } else if (status.isTerminated() &&
                (currentStatus == TaskExecution.Status.STARTED || taskExecution.getStartDate() == null)) {
                taskExecution.setStartDate(currentTaskExecution.getStartDate());
            }

            // Do not override initial workflow task definition

            taskExecution.setWorkflowTask(currentTaskExecution.getWorkflowTask());

            return taskExecutionRepository.save(taskExecution);
        } finally {
            taskExecutionRepository.unlockForUpdate(id);
        }
    }

    @Override
    public TaskExecution update(long id, Consumer<TaskExecution> taskExecutionModifier) {
        TaskExecution taskExecution = taskExecutionRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new IllegalStateException(String.format("TaskExecution with id '%s' not found", id)));

        try {
            taskExecutionModifier.accept(taskExecution);

            return taskExecutionRepository.save(taskExecution);
        } finally {
            taskExecutionRepository.unlockForUpdate(id);
        }
    }

    /**
     * Returns the executions of a task in one round of its parent: the first attempt and its retries.
     */
    private List<TaskExecution> getAttempts(long parentId, TaskExecution taskExecution, long round) {
        int taskNumber = taskExecution.getTaskNumber();

        if (getParallelIndex(taskExecution) != null) {
            return getParallelAttempts(parentId, taskExecution);
        }

        // without retries it is the place of the first attempt, and every retry before it moves it by one

        long offset = round - 1;

        while (true) {
            List<TaskExecution> taskExecutions =
                taskExecutionRepository.findAllByParentIdAndTaskNumberOrderByCreatedDate(
                    parentId, taskNumber, ATTEMPTS_PAGE_SIZE, offset);

            if (taskExecutions.isEmpty()) {
                return List.of();
            }

            long missingRounds = round - getRound(taskExecutions.getFirst(), parentId);

            if (missingRounds <= 0) {
                List<TaskExecution> attempts = new ArrayList<>();

                for (TaskExecution curTaskExecution : taskExecutions) {
                    if (!attempts.isEmpty() && curTaskExecution.getRetryAttempts() == 0) {
                        break;
                    }

                    if (isSameTask(curTaskExecution, taskExecution)) {
                        attempts.add(curTaskExecution);
                    }
                }

                return attempts;
            }

            offset += missingRounds;
        }
    }

    /**
     * Returns the attempts of a task that runs in parallel with the same task of other rounds. Their attempts are
     * mixed, so all of them are read.
     */
    private List<TaskExecution> getParallelAttempts(long parentId, TaskExecution taskExecution) {
        List<TaskExecution> attempts = new ArrayList<>();
        List<TaskExecution> taskExecutions;
        long offset = 0;

        do {
            taskExecutions = taskExecutionRepository.findAllByParentIdAndTaskNumberOrderByCreatedDate(
                parentId, taskExecution.getTaskNumber(), PARALLEL_ATTEMPTS_PAGE_SIZE, offset);

            for (TaskExecution curTaskExecution : taskExecutions) {
                if (isSameTask(curTaskExecution, taskExecution) &&
                    Objects.equals(getParallelIndex(curTaskExecution), getParallelIndex(taskExecution))) {

                    attempts.add(curTaskExecution);
                }
            }

            offset += taskExecutions.size();
        } while (taskExecutions.size() == PARALLEL_ATTEMPTS_PAGE_SIZE);

        return attempts;
    }

    /**
     * Returns the index of the Map item or the Fork/Join branch the task runs for, or null when the rounds of its
     * parent run one after another.
     */
    private static @Nullable Integer getParallelIndex(TaskExecution taskExecution) {
        Map<String, ?> parameters = taskExecution.getParameters();

        Integer iterationIndex = MapUtils.getInteger(parameters, WorkflowConstants.ITERATION_INDEX);

        return iterationIndex == null
            ? MapUtils.getInteger(parameters, WorkflowConstants.BRANCH_INDEX) : iterationIndex;
    }

    private long getRound(TaskExecution taskExecution, long parentId) {
        Integer parallelIndex = getParallelIndex(taskExecution);

        // parallel rounds create their tasks in a different order in every run

        if (parallelIndex != null) {
            return parallelIndex + 1L;
        }

        return taskExecutionRepository.countFirstAttemptsByParentIdAndTaskNumberAndCreatedDateBeforeOrEqual(
            parentId, taskExecution.getTaskNumber(), Validate.notNull(taskExecution.getCreatedDate(), "createdDate"),
            Validate.notNull(taskExecution.getId(), "id"));
    }

    private static boolean isSameTask(TaskExecution taskExecution, TaskExecution otherTaskExecution) {
        return taskExecution.getTaskNumber() == otherTaskExecution.getTaskNumber() &&
            Objects.equals(taskExecution.getName(), otherTaskExecution.getName());
    }
}
