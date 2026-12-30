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

package com.bytechef.platform.workflow.execution.facade;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.JobStartSource;
import java.util.function.LongConsumer;

/**
 * @author Ivica Cardic
 */
public interface PrincipalJobFacade {

    long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO, PlatformType platformType);

    long createJob(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type);

    long createJob(
        JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type, JobStartSource jobStartSource);

    /**
     * Creates a job owned by the given principal without starting it. The callback receives the job id after the job is
     * inserted and before the principal link and the job context are written. It joins the caller's transaction. Start
     * the job with {@link com.bytechef.atlas.execution.facade.JobFacade#startCreatedJob(long)} after the commit.
     */
    long createJobWithoutStarting(
        JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type, LongConsumer jobCreatedCallback);

    long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO, PlatformType platformType);

    /**
     * Creates a top-level job, with no parent task execution, owned by the given principal. The principal link is
     * committed before the job starts.
     *
     * @throws IllegalArgumentException if the job parameters name a parent task execution
     */
    long createPrincipalLinkedJob(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType platformType);

    Job createSyncJob(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type);

    Job createSyncJob(
        JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type, JobStartSource jobStartSource);
}
