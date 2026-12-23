/*
 * Copyright 2016-2020 the original author or authors.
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
 *
 * Modifications copyright (C) 2025 ByteChef
 */

package com.bytechef.atlas.execution.repository;

import com.bytechef.atlas.execution.domain.TaskExecution;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Arik Cohen
 * @author Igor Beslic
 */
public interface TaskExecutionRepository {

    Map<Long, Long> countAllByParentIdIn(List<Long> parentIds);

    Map<Long, Long> countAllByParentIdInAndTaskNumber(List<Long> parentIds, int taskNumber);

    long countLatestAttemptsByJobId(long jobId, List<Long> supersededIds);

    long countByParentIdAndCreatedDateBeforeOrEqual(long parentId, Instant createdDate, long id);

    long countByParentIdAndTaskNumberAndCreatedDateBeforeOrEqual(
        long parentId, int taskNumber, Instant createdDate, long id);

    long countFirstAttemptsByParentIdAndTaskNumberAndCreatedDateBeforeOrEqual(
        long parentId, int taskNumber, Instant createdDate, long id);

    default void clearHeartbeatDate(List<Long> ids) {
    }

    void deleteById(long id);

    /**
     *
     * @return
     */
    List<TaskExecution> findAll();

    /**
     * Returns the execution steps of the given job
     *
     * @param jobId
     * @return List<TaskExecution>
     */
    List<TaskExecution> findAllByJobIdOrderByCreatedDate(long jobId);

    List<TaskExecution> findAllUnfinishedByJobId(long jobId);

    /**
     * Returns the execution steps of the given job ordered by id in descending order
     *
     * @param jobId
     * @return List<TaskExecution>
     */
    List<TaskExecution> findAllByJobIdOrderByIdDesc(long jobId);

    /**
     * Returns a collection of {@link TaskExecution} instances which belong to the job of the given id.
     *
     * @param jobId
     * @return
     */
    List<TaskExecution> findAllByJobIdOrderByTaskNumber(long jobId);

    /**
     * Returns a collection of {@link TaskExecution} instances which are the children of the given parent id.
     *
     * @param parentId
     * @return
     */
    List<TaskExecution> findAllByParentIdOrderByTaskNumber(long parentId);

    List<TaskExecution> findAllByIdIn(List<Long> ids);

    List<TaskExecution> findAllByJobIdAndParentIdIsNullOrderByCreatedDate(long jobId);

    List<TaskExecution> findAllLatestAttemptFailedLeavesByJobIdOrderByCreatedDate(
        long jobId, List<Long> supersededIds, int limit, long offset);

    List<TaskExecution> findAllByParentIdOrderByCreatedDate(long parentId, int limit, long offset);

    List<TaskExecution> findAllByParentIdAndCreatedDateBetweenOrderByCreatedDate(
        long parentId, Instant fromCreatedDate, long fromId, Instant toCreatedDate, long toId);

    List<TaskExecution> findAllByParentIdAndCreatedDateFromOrderByCreatedDate(
        long parentId, Instant fromCreatedDate, long fromId);

    List<TaskExecution> findAllByParentIdAndTaskNumberOrderByCreatedDate(
        long parentId, int taskNumber, int limit, long offset);

    List<Long> findAllIdsByIdInAndFirstChildTaskNumberNot(List<Long> ids, int taskNumber);

    List<Long> findAllIdsByParentIdOrderByCreatedDate(long parentId);

    /**
     * Returns the ids of the unfinished task executions of running jobs whose last heartbeat is older than the given
     * date. An implementation that lives in the process that runs the tasks does not keep heartbeats.
     */
    default List<Long> findAllUnfinishedIdsByHeartbeatDateBefore(Instant heartbeatDateBefore) {
        return List.of();
    }

    /**
     * Find a single {@link TaskExecution} instance by its id.
     *
     * @param id
     * @return TaskExecution
     */
    Optional<TaskExecution> findById(long id);

    Optional<TaskExecution> findByIdForUpdate(long id);

    Optional<TaskExecution> findLastByJobId(long jobId);

    Optional<TaskExecution> findLastCancelledLeafByJobId(long jobId);

    Optional<TaskExecution> findLastFailedWithErrorByJobId(long jobId);

    Optional<TaskExecution> findLastStartedByJobId(long jobId);

    /**
     * Creates a new persistent represenation of the given {@link TaskExecution}.
     *
     * @param taskExecution
     */
    TaskExecution save(TaskExecution taskExecution);

    /**
     * Release the lock acquired by {@link #findByIdForUpdate(long)} for the given id, if held by the current
     * thread/context. Implementations that rely on transactional database locks may no-op here.
     *
     * @param id the id of the task execution
     */
    default void unlockForUpdate(long id) {
    }

    /**
     * Saves the date of the last heartbeat, unless a task execution has already ended by then.
     */
    default void updateHeartbeatDate(List<Long> ids, Instant heartbeatDate) {
    }

    /**
     * Replaces the date of the last heartbeat if it is still older than the given date.
     *
     * @return the number of changed task executions
     */
    default int updateHeartbeatDateIfBefore(long id, Instant heartbeatDate, Instant heartbeatDateBefore) {
        return 0;
    }
}
