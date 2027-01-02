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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import java.util.List;
import java.util.Optional;
import java.util.function.LongConsumer;
import org.springframework.data.domain.Page;

/**
 * @author Ivica Cardic
 */
public interface JobService {

    Job create(JobParametersDTO jobParametersDTO, Workflow workflow);

    /**
     * Creates a job and passes its id to {@code jobCreatedCallback} inside the transaction that inserts the job, so
     * rows the callback writes commit or roll back together with the job.
     */
    Job create(JobParametersDTO jobParametersDTO, Workflow workflow, LongConsumer jobCreatedCallback);

    void deleteJob(long id);

    Optional<Job> fetchJob(Long id);

    Optional<Job> fetchLastJob();

    Optional<Job> fetchLastWorkflowJob(String workflowId);

    Optional<Job> fetchLastWorkflowJob(List<String> workflowIds);

    Optional<Job> fetchTaskExecutionJob(long taskExecutionId);

    List<Long> getChildJobIds(long parentJobId);

    List<Job> getChildJobs(List<Long> parentTaskExecutionIds);

    Job getJob(long id);

    List<Job> getJobs(List<Long> ids);

    List<Job> getStaleJobs(Job.Status status, java.time.Instant lastModifiedDateBefore);

    Page<Job> getJobsPage(int pageNumber);

    Job getTaskExecutionJob(long taskExecutionId);

    /**
     * Restarts a STOPPED, FAILED or PAYMENT_REQUIRED job from its current step. A WAITING job is refused: only the end
     * of its wait may continue it, see {@link #tryClaimResume(Job)}.
     */
    Job restartToStatusStarted(long id);

    /**
     * Moves a WAITING job to STARTED. Only the caller that gets {@code true} may continue the job.
     */
    boolean tryClaimResume(Job job);

    /**
     * Moves a CREATED job to STARTED, or to PAYMENT_REQUIRED when a {@link JobStartGuard} refuses it. The result is
     * empty when the job has already left CREATED. Run the job only when it is returned and its status is STARTED.
     */
    Optional<Job> setStatusToStarted(long id);

    /**
     * Stops a STARTED or WAITING job as STOPPED, closing its wait in the same write, and a CREATED job as CANCELLED.
     */
    Job setStatusToStopped(long id);

    List<Job> getUnfinishedChildJobs(long parentJobId, int limit);

    Job update(Job job);
}
