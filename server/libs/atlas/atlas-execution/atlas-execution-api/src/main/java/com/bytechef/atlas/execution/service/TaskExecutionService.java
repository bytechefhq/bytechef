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

import com.bytechef.atlas.execution.domain.TaskExecution;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * @author Ivica Cardic
 */
public interface TaskExecutionService {

    boolean cancelIfUnfinished(long id);

    /**
     * Returns the task executions that were running, but whose worker has not sent a heartbeat since the given date. A
     * returned task execution is not returned again until as much time passes once more, so two callers never get the
     * same one.
     */
    List<TaskExecution> claimLostTaskExecutions(Instant heartbeatDateBefore);

    boolean completeIfNotCancelled(long id);

    long countJobTaskExecutions(long jobId, List<Long> supersededTaskExecutionIds);

    TaskExecution create(TaskExecution taskExecution);

    void delete(long id);

    void deleteJobTaskExecutions(long jobId);

    Optional<TaskExecution> fetchLastCancelledLeafJobTaskExecution(long jobId);

    Optional<TaskExecution> fetchLastFailedJobTaskExecution(long jobId);

    Optional<TaskExecution> fetchLastJobTaskExecution(long jobId);

    Optional<TaskExecution> fetchLastStartedJobTaskExecution(long jobId);

    Optional<TaskExecution> fetchTaskExecution(long id);

    Map<Long, Long> getChildCounts(List<Long> parentIds);

    int getChildIndex(TaskExecution taskExecution);

    int getIterationIndex(TaskExecution taskExecution);

    Map<Long, Long> getIterationCounts(List<Long> parentIds);

    List<TaskExecution> getLatestAttemptFailedLeafJobTaskExecutions(
        long jobId, List<Long> supersededTaskExecutionIds, int pageNumber, int pageSize);

    List<TaskExecution> getParentIterationStartTaskExecutions(long parentId, long offset, int limit);

    List<Long> getParentTaskExecutionIds(long parentId);

    List<TaskExecution> getParentTaskExecutions(long parentId, int pageNumber, int pageSize);

    List<TaskExecution> getParentTaskExecutionsBetween(
        long parentId, TaskExecution fromTaskExecution, TaskExecution toTaskExecution);

    List<TaskExecution> getParentTaskExecutionsFrom(long parentId, TaskExecution fromTaskExecution);

    TaskExecution getTaskExecution(long id);

    List<TaskExecution> getTaskExecutions(List<Long> ids);

    /**
     * Returns the earlier executions of the same task, the latest one first: those that a restart or a retry has
     * replaced. They have the same {@link #getTaskPath(long) path}.
     *
     * @param id     the task execution id
     * @param jobIds the jobs to look in: the job of the task execution, and the jobs that ran the same subflow before
     */
    List<Long> getEarlierTaskExecutionIds(long id, List<Long> jobIds);

    /**
     * Returns where a task execution is in its job: the tasks around it and the round of each loop. The path is the
     * same after a restart of the job, which creates new task executions. The path of a retry counts it as a further
     * round, so it takes over the path of the first attempt instead.
     */
    String getTaskPath(long id);

    TaskExecution getTaskExecutionForUpdate(long id);

    List<TaskExecution> getJobTaskExecutions(long jobId);

    List<TaskExecution> getJobTopLevelTaskExecutions(long jobId);

    List<TaskExecution> getJobUnfinishedTaskExecutions(long jobId);

    List<TaskExecution> getParentTaskExecutions(long parentId);

    /**
     * Saves that a worker was running the given task executions at the given date.
     *
     * @param finishedTaskExecutionIds the task executions the worker is done with, so no heartbeat is expected any more
     */
    void saveHeartbeats(
        List<Long> runningTaskExecutionIds, List<Long> finishedTaskExecutionIds, Instant heartbeatDate);

    TaskExecution update(TaskExecution taskExecution);

    /**
     * Locks the task execution with the given id, applies the modifier to its current state and saves it, all in one
     * transaction, so concurrent read-modify-write updates of the same task execution cannot overwrite each other.
     *
     * @param id                    the id of the task execution
     * @param taskExecutionModifier modifies the locked task execution before it is saved
     * @return the saved task execution
     */
    TaskExecution update(long id, Consumer<TaskExecution> taskExecutionModifier);
}
