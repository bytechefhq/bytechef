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
import com.bytechef.error.ExecutionError;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * @author Ivica Cardic
 */
public interface TaskExecutionService {

    boolean cancelIfUnfinished(long id);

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

    /**
     * Marks the task execution failed with the given error, unless it has already terminated. The check and the change
     * run under the row lock, so a result written by another writer in the meantime is never overwritten.
     *
     * @return false if the task execution had already terminated and was left as it is
     */
    boolean failIfUnfinished(long id, ExecutionError error);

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

    TaskExecution getTaskExecutionForUpdate(long id);

    List<TaskExecution> getJobTaskExecutions(long jobId);

    List<TaskExecution> getJobTopLevelTaskExecutions(long jobId);

    List<TaskExecution> getJobUnfinishedTaskExecutions(long jobId);

    List<TaskExecution> getParentTaskExecutions(long parentId);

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

    /**
     * Sets only the progress of the task execution, under the row lock, and keeps everything else as it is stored.
     */
    void updateProgress(long id, int progress);
}
