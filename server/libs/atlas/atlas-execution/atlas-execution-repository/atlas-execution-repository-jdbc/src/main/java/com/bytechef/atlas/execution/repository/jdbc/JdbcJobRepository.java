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

package com.bytechef.atlas.execution.repository.jdbc;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.repository.JobRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.ListPagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface JdbcJobRepository
    extends ListPagingAndSortingRepository<Job, Long>, ListCrudRepository<Job, Long>, JobRepository {

    @Override
    List<Job> findAllByIdIn(List<Long> ids);

    @Override
    List<Job> findAllByStatusAndLastModifiedDateBefore(int status, Instant lastModifiedDate);

    @Override
    Optional<Job> findById(Long id);

    @Override
    @Modifying
    @Query("UPDATE job SET status = :newStatus, end_date = NULL, version = version + 1 WHERE id = :id AND status = " +
        ":currentStatus")
    int updateStatusAndClearEndDateIfCurrentStatus(
        @Param("id") long id, @Param("currentStatus") int currentStatus, @Param("newStatus") int newStatus);

    @Override
    @Modifying
    @Query("UPDATE job SET status = 1, current_task = 0, start_date = :startDate, last_modified_date = :startDate, " +
        "version = version + 1 WHERE id = :id AND status = 0")
    int updateStatusToStartedIfCreated(@Param("id") long id, @Param("startDate") Instant startDate);

    @Override
    @Query("SELECT COUNT(*) FROM job WHERE status=2 AND end_date >= current_date-1 AND end_date < current_date")
    int countCompletedJobsYesterday();

    @Override
    @Query("SELECT COUNT(*) FROM job WHERE status=2 AND end_date >= current_date")
    int countCompletedJobsToday();

    @Override
    @Query("SELECT count(*) FROM job WHERE status=1")
    int countRunningJobs();

    @Override
    @Query("SELECT * FROM job ORDER BY created_date DESC, id DESC LIMIT 1")
    Optional<Job> findLastJob();

    @Override
    Optional<Job> findTop1ByWorkflowIdOrderByIdDesc(String workflowId);

    @Override
    Optional<Job> findTop1ByWorkflowIdInOrderByIdDesc(List<String> workflowIds);

    @Override
    @Query("SELECT * FROM job j WHERE j.id = (SELECT job_id FROM task_execution te WHERE te.id=:taskExecutionId)")
    Optional<Job> findByTaskExecutionId(@Param("taskExecutionId") Long taskExecutionId);

    @Override
    @Query("SELECT j.id FROM job j WHERE j.parent_task_execution_id IN "
        + "(SELECT te.id FROM task_execution te WHERE te.job_id=:parentJobId)")
    List<Long> findAllIdsByParentJobId(@Param("parentJobId") Long parentJobId);

    @Override
    @Query("SELECT j.* FROM job j WHERE j.status IN (0, 1, 7) AND j.parent_task_execution_id IN "
        + "(SELECT te.id FROM task_execution te WHERE te.job_id=:parentJobId) ORDER BY j.id LIMIT :limit")
    List<Job> findAllUnfinishedByParentJobId(@Param("parentJobId") Long parentJobId, @Param("limit") int limit);

    @Override
    default List<Job> findAllByParentTaskExecutionIdIn(List<Long> parentTaskExecutionIds) {
        if (parentTaskExecutionIds.isEmpty()) {
            return List.of();
        }

        return selectAllByParentTaskExecutionIdIn(parentTaskExecutionIds);
    }

    @Query("SELECT * FROM job WHERE parent_task_execution_id IN (:parentTaskExecutionIds)")
    List<Job> selectAllByParentTaskExecutionIdIn(@Param("parentTaskExecutionIds") List<Long> parentTaskExecutionIds);

    Job save(Job job);
}
