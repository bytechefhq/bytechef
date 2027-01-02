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

import com.bytechef.atlas.execution.domain.Job;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * @author Arik Cohen
 * @author Ivica Cardic
 */
public interface JobRepository {

    int DEFAULT_PAGE_SIZE = 20;

    int countCompletedJobsToday();

    int countCompletedJobsYesterday();

    int countRunningJobs();

    void deleteById(Long id);

    Iterable<Job> findAll();

    Page<Job> findAll(Pageable pageable);

    List<Job> findAllByIdIn(List<Long> ids);

    List<Long> findAllIdsByParentJobId(Long parentJobId);

    List<Job> findAllByParentTaskExecutionIdIn(List<Long> parentTaskExecutionIds);

    List<Job> findAllUnfinishedByParentJobId(Long parentJobId, int limit);

    List<Job> findAllByWorkflowId(String workflowId);

    List<Job> findAllByStatusAndLastModifiedDateBefore(int status, Instant lastModifiedDate);

    Optional<Job> findById(Long id);

    int updateStatusAndClearEndDateIfCurrentStatus(long id, int currentStatus, int newStatus);

    /**
     * Moves a CREATED job to STARTED, sets its current task to the first one and its start and last modified dates to
     * {@code startDate}, and increases its version. Returns 1 when this call started the job, 0 otherwise. A rollback
     * of the caller's transaction undoes the start, except in the in-memory repository, which cannot undo it.
     */
    int updateStatusToStartedIfCreated(long id, Instant startDate);

    Optional<Job> findByTaskExecutionId(Long taskExecutionId);

    Optional<Job> findLastJob();

    Optional<Job> findTop1ByWorkflowIdOrderByIdDesc(String workflowId);

    Optional<Job> findTop1ByWorkflowIdInOrderByIdDesc(List<String> workflowIds);

    Job save(Job job);
}
