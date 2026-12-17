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

package com.bytechef.platform.workflow.test.subflow;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.Validate;

/**
 * @author Ivica Cardic
 */
public class TestRunChildJobPrincipalFactory implements ChildJobPrincipalFactory {

    private static final List<String> INHERITED_METADATA_KEYS = List.of(
        MetadataConstants.EDITOR_ENVIRONMENT, MetadataConstants.PAUSABLE_TEST_RUN, MetadataConstants.SYNC_EXECUTION,
        MetadataConstants.TEST_RUN_ENVIRONMENT_ID);

    private final JobFacade jobFacade;
    private final JobService jobService;

    @SuppressFBWarnings("EI")
    public TestRunChildJobPrincipalFactory(JobFacade jobFacade, JobService jobService) {
        this.jobFacade = jobFacade;
        this.jobService = jobService;
    }

    @Override
    public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
        return jobFacade.createJob(withParentVariables(jobService.getJob(parentJobId), jobParametersDTO));
    }

    @Override
    public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
        Job agentJob = jobService.getJob(referenceJobId);

        Long suspendedTaskExecutionId = Validate.notNull(
            SuspendedJobs.getSuspendedTaskExecutionId(agentJob), "Agent job %d has no suspended task execution",
            referenceJobId);

        Map<String, Object> metadata = new HashMap<>(jobParametersDTO.getMetadata());

        for (String metadataKey : INHERITED_METADATA_KEYS) {
            Object metadataValue = agentJob.getMetadata(metadataKey);

            if (metadataValue != null) {
                metadata.put(metadataKey, metadataValue);
            }
        }

        Object rootJobId = agentJob.getMetadata(MetadataConstants.TEST_RUN_ROOT_JOB_ID);

        metadata.put(MetadataConstants.TEST_RUN_ROOT_JOB_ID, rootJobId == null ? referenceJobId : rootJobId);

        JobParametersDTO childJobParametersDTO = new JobParametersDTO(
            jobParametersDTO.getWorkflowId(), suspendedTaskExecutionId, jobParametersDTO.getInputs(),
            jobParametersDTO.getLabel(), jobParametersDTO.getPriority(), jobParametersDTO.getWebhooks(), metadata);

        return jobFacade.createJob(withParentVariables(agentJob, childJobParametersDTO));
    }

    private static JobParametersDTO withParentVariables(Job parentJob, JobParametersDTO jobParametersDTO) {
        Map<String, ?> parentInputs = parentJob.getInputs();

        if (!parentInputs.containsKey(JobInputConstants.VARIABLES_INPUT)) {
            return jobParametersDTO;
        }

        Map<String, Object> inputs = new HashMap<>(jobParametersDTO.getInputs());

        inputs.put(JobInputConstants.VARIABLES_INPUT, parentInputs.get(JobInputConstants.VARIABLES_INPUT));

        return new JobParametersDTO(
            jobParametersDTO.getWorkflowId(), jobParametersDTO.getParentTaskExecutionId(), inputs,
            jobParametersDTO.getLabel(), jobParametersDTO.getPriority(), jobParametersDTO.getWebhooks(),
            jobParametersDTO.getMetadata());
    }
}
