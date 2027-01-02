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

import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.lang3.Validate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
public class TriggerDeliveryJobFacadeImpl implements TriggerDeliveryJobFacade {

    private final PrincipalJobFacade principalJobFacade;
    private final TriggerDeliveryService triggerDeliveryService;
    private final TriggerExecutionService triggerExecutionService;

    @SuppressFBWarnings("EI")
    public TriggerDeliveryJobFacadeImpl(
        PrincipalJobFacade principalJobFacade, TriggerDeliveryService triggerDeliveryService,
        TriggerExecutionService triggerExecutionService) {

        this.principalJobFacade = principalJobFacade;
        this.triggerDeliveryService = triggerDeliveryService;
        this.triggerExecutionService = triggerExecutionService;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<Long> createJobs(
        TriggerExecution triggerExecution, String deliveryId, List<JobParametersDTO> jobParametersDTOs) {

        WorkflowExecutionId workflowExecutionId = triggerExecution.getWorkflowExecutionId();

        triggerDeliveryService.create(
            workflowExecutionId, deliveryId, Validate.notNull(triggerExecution.getId(), "id"));

        List<Long> jobIds = new ArrayList<>();

        for (JobParametersDTO jobParametersDTO : jobParametersDTOs) {
            jobIds.add(
                principalJobFacade.createJobWithoutStarting(
                    jobParametersDTO, workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getType(),
                    jobId -> {}));
        }

        triggerExecution.setJobIds(jobIds);
        triggerExecution.setStatus(TriggerExecution.Status.COMPLETED);

        triggerExecutionService.update(triggerExecution);

        return jobIds;
    }

    @Override
    @Transactional
    public boolean updateUnlessJobsCreated(TriggerExecution triggerExecution, String deliveryId) {
        long triggerExecutionId = Validate.notNull(triggerExecution.getId(), "id");

        triggerExecutionService.getTriggerExecutionForUpdate(triggerExecutionId);

        boolean jobsCreated = triggerDeliveryService
            .fetchTriggerDelivery(triggerExecution.getWorkflowExecutionId(), deliveryId)
            .filter(triggerDelivery -> triggerDelivery.getTriggerExecutionId() == triggerExecutionId)
            .isPresent();

        if (jobsCreated) {
            return false;
        }

        triggerExecutionService.update(triggerExecution);

        return true;
    }
}
