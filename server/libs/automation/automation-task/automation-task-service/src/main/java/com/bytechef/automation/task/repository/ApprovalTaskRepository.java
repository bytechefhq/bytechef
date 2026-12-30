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

package com.bytechef.automation.task.repository;

import com.bytechef.automation.task.domain.ApprovalTask;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface ApprovalTaskRepository extends CrudRepository<ApprovalTask, Long> {

    List<ApprovalTask> findAllByAssigneeId(long assigneeId);

    List<ApprovalTask> findAllByAssigneeIdAndEnvironment(long assigneeId, int environment);

    List<ApprovalTask> findAllByEnvironment(int environment);

    List<ApprovalTask> findAllByStatusIn(List<Integer> statuses);

    @Query("""
        SELECT * FROM approval_task
        WHERE status IN (:statuses)
            AND (job_id = :jobId OR (job_id IS NULL AND job_resume_id IS NOT NULL))
        """)
    List<ApprovalTask> findAllByStatusInAndPossibleJobId(
        @Param("statuses") List<Integer> statuses, @Param("jobId") long jobId);

    Optional<ApprovalTask> findByNameIgnoreCase(String name);
}
