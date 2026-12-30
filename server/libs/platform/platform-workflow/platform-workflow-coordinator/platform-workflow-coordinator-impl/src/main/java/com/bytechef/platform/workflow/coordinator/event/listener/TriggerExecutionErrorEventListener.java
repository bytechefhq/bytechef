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

package com.bytechef.platform.workflow.coordinator.event.listener;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.coordinator.event.ErrorEvent;
import com.bytechef.platform.workflow.coordinator.event.TriggerExecutionErrorEvent;
import com.bytechef.platform.workflow.coordinator.trigger.error.TriggerErrorHandler;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.OptionalLong;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class TriggerExecutionErrorEventListener implements ErrorEventListener {

    private static final Logger log = LoggerFactory.getLogger(TriggerExecutionErrorEventListener.class);

    private final TriggerDeliveryFacade triggerDeliveryFacade;
    private final TriggerErrorHandler triggerErrorHandler;
    private final TriggerExecutionService triggerExecutionService;

    @SuppressFBWarnings("EI")
    public TriggerExecutionErrorEventListener(
        TriggerDeliveryFacade triggerDeliveryFacade, TriggerErrorHandler triggerErrorHandler,
        TriggerExecutionService triggerExecutionService) {

        this.triggerDeliveryFacade = triggerDeliveryFacade;
        this.triggerErrorHandler = triggerErrorHandler;
        this.triggerExecutionService = triggerExecutionService;
    }

    public void onErrorEvent(ErrorEvent errorEvent) {
        if (errorEvent instanceof TriggerExecutionErrorEvent triggerExecutionErrorEvent) {
            TriggerExecution triggerExecution = triggerExecutionErrorEvent.getTriggerExecution();
            ExecutionError error = Validate.notNull(triggerExecutionErrorEvent.getError(), "'error' must not be null");

            String deliveryId = MapUtils.getString(
                triggerExecution.getMetadata(), MetadataConstants.WEBHOOK_DELIVERY_ID);

            if (deliveryId != null && handleExistingJobs(triggerExecution, deliveryId, error)) {
                return;
            }

            log.error(
                "Trigger id={}: message={}\nstackTrace={}", triggerExecution.getId(), error.getMessage(),
                error.getStackTrace());

            try {
                triggerErrorHandler.handleError(triggerExecution);
            } catch (Exception ex) {
                log.debug("Job creation during trigger error handling failed: {}", ex.getMessage(), ex);
            }

            if (deliveryId == null) {
                triggerExecutionService.update(triggerExecution);
            } else if (!triggerDeliveryFacade.failTriggerExecution(triggerExecution, deliveryId)) {
                log.warn(
                    "Trigger id={}: The runs were created after all; a failed run recorded for this error is an " +
                        "additional one",
                    triggerExecution.getId());
            }
        }
    }

    private OptionalLong fetchCreatedTriggerExecutionId(TriggerExecution triggerExecution, String deliveryId) {
        try {
            return triggerDeliveryFacade.fetchTriggerExecutionId(
                triggerExecution.getWorkflowExecutionId(), deliveryId);
        } catch (RuntimeException exception) {
            log.warn(
                "Trigger id={}: Failed to check whether the runs of its delivery exist", triggerExecution.getId(),
                exception);

            return OptionalLong.empty();
        }
    }

    private boolean handleExistingJobs(TriggerExecution triggerExecution, String deliveryId, ExecutionError error) {
        OptionalLong createdTriggerExecutionIdOptional = fetchCreatedTriggerExecutionId(triggerExecution, deliveryId);

        if (createdTriggerExecutionIdOptional.isEmpty()) {
            return false;
        }

        long triggerExecutionId = Validate.notNull(triggerExecution.getId(), "id");
        long createdTriggerExecutionId = createdTriggerExecutionIdOptional.getAsLong();

        if (createdTriggerExecutionId == triggerExecutionId) {
            log.warn(
                "Trigger id={}: The runs were created, an error reported afterwards is ignored: message={}",
                triggerExecutionId, error.getMessage());
        } else {
            if (hasFailedJobs(triggerExecution, deliveryId)) {
                log.warn(
                    "Trigger id={}: The failed runs of trigger id={} are not restarted, because the trigger failed for "
                        +
                        "the repeated delivery: message={}",
                    triggerExecutionId, createdTriggerExecutionId, error.getMessage());
            }

            log.debug(
                "Trigger id={} failed, but trigger id={} created the runs of the same delivery: message={}",
                triggerExecutionId, createdTriggerExecutionId, error.getMessage());

            triggerDeliveryFacade.failTriggerExecution(triggerExecution, deliveryId);
        }

        return true;
    }

    private boolean hasFailedJobs(TriggerExecution triggerExecution, String deliveryId) {
        try {
            return triggerDeliveryFacade.hasFailedJobs(triggerExecution.getWorkflowExecutionId(), deliveryId);
        } catch (RuntimeException exception) {
            log.warn(
                "Trigger id={}: Failed to check whether a run of its delivery failed", triggerExecution.getId(),
                exception);

            return false;
        }
    }
}
