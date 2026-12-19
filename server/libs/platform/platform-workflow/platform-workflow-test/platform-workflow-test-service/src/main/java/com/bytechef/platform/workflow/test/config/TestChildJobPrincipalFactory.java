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

package com.bytechef.platform.workflow.test.config;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import java.util.HashMap;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
class TestChildJobPrincipalFactory implements ChildJobPrincipalFactory {

    private final JobFacade jobFacade;
    private final JobService jobService;

    TestChildJobPrincipalFactory(JobFacade jobFacade, JobService jobService) {
        this.jobFacade = jobFacade;
        this.jobService = jobService;
    }

    @Override
    public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
        return jobFacade.createJob(withParentVariables(parentJobId, jobParametersDTO));
    }

    @Override
    public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
        return jobFacade.createJob(withParentVariables(referenceJobId, jobParametersDTO));
    }

    private JobParametersDTO withParentVariables(long parentJobId, JobParametersDTO jobParametersDTO) {
        Job parentJob = jobService.getJob(parentJobId);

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
