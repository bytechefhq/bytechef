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

package com.bytechef.platform.workflow.execution.service;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.TriggerDelivery;
import com.bytechef.platform.workflow.execution.repository.TriggerDeliveryRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class TriggerDeliveryServiceImpl implements TriggerDeliveryService {

    private final TriggerDeliveryRepository triggerDeliveryRepository;

    @SuppressFBWarnings("EI")
    public TriggerDeliveryServiceImpl(TriggerDeliveryRepository triggerDeliveryRepository) {
        this.triggerDeliveryRepository = triggerDeliveryRepository;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TriggerDelivery create(
        WorkflowExecutionId workflowExecutionId, String deliveryId, long triggerExecutionId) {

        return triggerDeliveryRepository.save(
            new TriggerDelivery(workflowExecutionId, deliveryId, triggerExecutionId, Instant.now()));
    }

    @Override
    public int deleteTriggerDeliveries(Instant createdBefore) {
        return triggerDeliveryRepository.deleteAllByCreatedDateBeforeAndNoneWithJobStatus(
            createdBefore, Job.Status.CREATED.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TriggerDelivery> fetchTriggerDelivery(
        WorkflowExecutionId workflowExecutionId, String deliveryId) {

        return triggerDeliveryRepository.findByWorkflowExecutionIdAndDeliveryId(
            workflowExecutionId.toString(), deliveryId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TriggerDelivery> getTriggerDeliveriesToStart(Instant startRequestedBefore, int limit) {
        return triggerDeliveryRepository.findAllByJobStatusAndStartRequestedDateBefore(
            Job.Status.CREATED.ordinal(), startRequestedBefore, limit);
    }

    @Override
    public void updateStartRequestedDate(long id, Instant startRequestedDate) {
        triggerDeliveryRepository.updateStartRequestedDate(id, startRequestedDate);
    }
}
