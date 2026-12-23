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

package com.bytechef.atlas.execution.facade;

import com.bytechef.atlas.execution.dto.JobParametersDTO;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface JobFacade {

    long createJob(JobParametersDTO jobParametersDTO);

    /**
     * Creates and starts a job like {@link #createJob(JobParametersDTO)}, passing the new job's id to
     * {@code jobCreatedCallback} inside the transaction that inserts the job, so rows linked to the job are committed
     * before the job starts.
     */
    long createJob(JobParametersDTO jobParametersDTO, LongConsumer jobCreatedCallback);

    void deleteJob(long id);

    /**
     * Returns the jobs that ran the same subflow before, the latest one first. A restart of the parent job and a retry
     * of its subflow task run the subflow as a new job. The list is empty for a job that is not a subflow.
     */
    List<Long> getEarlierJobIds(long id);

    @Deprecated
    void resumeApproval(long jobId, String uuid, boolean approved);

    void resumeJob(long id);

    void resumeJob(long id, long taskExecutionId, @Nullable Map<String, ?> data);

    /**
     * Continues a job the caller has already moved from STOPPED to STARTED.
     *
     * @param id              the job id
     * @param taskExecutionId the suspended task execution id, or null
     * @param data            the resume data, or null
     */
    void resumeClaimedJob(long id, @Nullable Long taskExecutionId, @Nullable Map<String, ?> data);

    void stopJob(long id);
}
