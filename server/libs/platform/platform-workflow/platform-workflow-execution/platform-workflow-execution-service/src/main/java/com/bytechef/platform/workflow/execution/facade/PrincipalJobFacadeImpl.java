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
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongConsumer;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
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
    private final JobService jobService;
    private final WorkflowService workflowService;
    private final ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverObjectProvider;

    @SuppressFBWarnings("EI")
    public PrincipalJobFacadeImpl(
        PrincipalJobService principalJobService, JobFacade jobFacade, JobService jobService,
        WorkflowService workflowService,
        ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverObjectProvider) {

        this.principalJobService = principalJobService;
        this.jobFacade = jobFacade;
        this.jobService = jobService;
        this.workflowService = workflowService;
        this.workflowVariablesResolverObjectProvider = workflowVariablesResolverObjectProvider;
    }

    @Override
    public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO, PlatformType platformType) {
        Optional<Long> principalIdOptional = principalJobService.fetchJobPrincipalId(parentJobId, platformType);

        if (principalIdOptional.isPresent()) {
            long principalId = principalIdOptional.get();

            return jobFacade.createJob(
                withVariables(jobParametersDTO, principalId, platformType),
                childJobId -> principalJobService.create(childJobId, principalId, platformType));
        }

        long childJobId = jobFacade.createJob(jobParametersDTO);

        log.warn(
            "No principal found for parent job {} -- child job {} will have no principal association and no " +
                "workflow variables",
            parentJobId, childJobId);

        return childJobId;
    }

    @Override
    public long createJob(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type) {
        // The principal_job row must exist before the start, where it marks the job as deployed for billing.
        return jobFacade.createJob(
            withVariables(jobParametersDTO, jobPrincipalId, type),
            jobId -> principalJobService.create(jobId, jobPrincipalId, type));
    }

    @Override
    @Transactional
    public long createJobWithoutStarting(
        JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type, LongConsumer jobCreatedCallback) {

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

        return jobFacade.createJob(
            withVariables(jobParametersDTO, jobPrincipalId, platformType),
            jobId -> principalJobService.create(jobId, jobPrincipalId, platformType));
    }

    @Override
    @Transactional
    public Job createSyncJob(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type) {
        Job job = jobService.create(
            withVariables(jobParametersDTO, jobPrincipalId, type),
            workflowService.getWorkflow(jobParametersDTO.getWorkflowId()));

        principalJobService.create(Validate.notNull(job.getId(), "id"), jobPrincipalId, type);

        return job;
    }

    private JobParametersDTO withVariables(JobParametersDTO jobParametersDTO, long jobPrincipalId, PlatformType type) {
        WorkflowVariablesResolver workflowVariablesResolver = workflowVariablesResolverObjectProvider.getIfAvailable();

        if (workflowVariablesResolver == null) {
            return jobParametersDTO;
        }

        Map<String, Object> inputs = new HashMap<>(jobParametersDTO.getInputs());

        inputs.put(
            JobInputConstants.VARIABLES_INPUT, workflowVariablesResolver.resolveForJobPrincipal(jobPrincipalId, type));

        return new JobParametersDTO(
            jobParametersDTO.getWorkflowId(), jobParametersDTO.getParentTaskExecutionId(), inputs,
            jobParametersDTO.getLabel(), jobParametersDTO.getPriority(), jobParametersDTO.getWebhooks(),
            jobParametersDTO.getMetadata());
    }
}
