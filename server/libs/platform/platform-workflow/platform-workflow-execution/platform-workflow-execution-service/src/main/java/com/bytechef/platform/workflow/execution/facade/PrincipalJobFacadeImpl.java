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

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import java.util.function.LongConsumer;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
public class PrincipalJobFacadeImpl implements PrincipalJobFacade {

    private static final Logger log = LoggerFactory.getLogger(PrincipalJobFacadeImpl.class);

    private final PrincipalJobService principalJobService;
    private final JobFacade jobFacade;
    private final JobRunLimiter jobRunLimiter;
    private final JobService jobService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public PrincipalJobFacadeImpl(
        PrincipalJobService principalJobService, JobFacade jobFacade, JobRunLimiter jobRunLimiter,
        JobService jobService, WorkflowService workflowService) {

        this.principalJobService = principalJobService;
        this.jobFacade = jobFacade;
        this.jobRunLimiter = jobRunLimiter;
        this.jobService = jobService;
        this.workflowService = workflowService;
    }

    @Override
    public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO, PlatformType platformType) {
        Optional<Long> principalIdOptional = principalJobService.fetchJobPrincipalId(parentJobId, platformType);

        if (principalIdOptional.isPresent()) {
            long principalId = principalIdOptional.get();

            return jobFacade.createJob(
                jobParametersDTO, childJobId -> principalJobService.create(childJobId, principalId, platformType));
        }

        long childJobId = jobFacade.createJob(jobParametersDTO);

        log.warn(
            "No principal found for parent job {} -- child job {} will have no principal association",
            parentJobId, childJobId);

        return childJobId;
    }

    @Override
    public long createJob(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type) {
        return createJob(jobParametersDTO, jobPrincipalId, type, JobStartSource.TRIGGER);
    }

    @Override
    public long createJob(
        JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type, JobStartSource jobStartSource) {

        if (jobParametersDTO.getParentTaskExecutionId() != null) {
            return jobFacade.createJob(
                jobParametersDTO, jobId -> principalJobService.create(jobId, jobPrincipalId, type));
        }

        jobRunLimiter.checkRunRate(jobStartSource);

        // The principal_job row must exist before the start, where it marks the job as deployed for billing.
        return jobFacade.createJob(jobParametersDTO, jobId -> {
            principalJobService.create(jobId, jobPrincipalId, type);

            jobRunLimiter.checkConcurrentRuns(jobStartSource);
        });
    }

    @Override
    @Transactional
    public long createJobWithoutStarting(
        JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type, LongConsumer jobCreatedCallback) {

        if (jobParametersDTO.getParentTaskExecutionId() == null) {
            jobRunLimiter.checkRunRate(JobStartSource.TRIGGER);
        }

        return jobFacade.createJobWithoutStarting(jobParametersDTO, jobId -> {
            jobCreatedCallback.accept(jobId);

            principalJobService.create(jobId, jobPrincipalId, type);
        });
    }

    @Override
    public long createPrincipalLinkedJob(
        long referenceJobId, JobParametersDTO jobParametersDTO, PlatformType platformType) {

        Validate.isTrue(
            jobParametersDTO.getParentTaskExecutionId() == null,
            "A principal-linked job is a top-level job; use createChildJob for a sub-workflow");

        long principalId = principalJobService.fetchJobPrincipalId(referenceJobId, platformType)
            .orElseThrow(() -> new IllegalStateException(
                "Cannot create principal-linked job: no principal found for reference job %d (type=%s)"
                    .formatted(referenceJobId, platformType)));

        return createPrincipalLinkedJob(jobParametersDTO, principalId, platformType);
    }

    @Override
    public long createPrincipalLinkedJob(
        JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType platformType) {

        Validate.isTrue(
            jobParametersDTO.getParentTaskExecutionId() == null,
            "A principal-linked job is a top-level job; use createChildJob for a sub-workflow");

        return createJob(jobParametersDTO, jobPrincipalId, platformType, JobStartSource.AGENT);
    }

    @Override
    @Transactional
    public Job createSyncJob(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type) {
        return insertSyncJob(jobParametersDTO, jobPrincipalId, type);
    }

    @Override
    @Transactional
    public Job createSyncJob(
        JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type, JobStartSource jobStartSource) {

        if (jobParametersDTO.getParentTaskExecutionId() != null) {
            return insertSyncJob(jobParametersDTO, jobPrincipalId, type);
        }

        jobRunLimiter.checkRunRate(jobStartSource);

        Job job = insertSyncJob(jobParametersDTO, jobPrincipalId, type);

        jobRunLimiter.checkConcurrentRuns(jobStartSource);

        return job;
    }

    private Job insertSyncJob(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type) {
        Job job = jobService.create(jobParametersDTO, workflowService.getWorkflow(jobParametersDTO.getWorkflowId()));

        principalJobService.create(Validate.notNull(job.getId(), "id"), jobPrincipalId, type);

        return job;
    }
}
