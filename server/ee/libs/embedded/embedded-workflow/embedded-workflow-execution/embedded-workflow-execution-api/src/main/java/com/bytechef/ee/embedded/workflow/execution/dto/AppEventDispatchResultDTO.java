/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.dto;

import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.util.List;

/**
 * @param payloadConflict            the idempotency key was already used for this event with another payload, so
 *                                   nothing was started
 * @param failedWorkflowExecutionIds the subscribed triggers whose run could not be created or started
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppEventDispatchResultDTO(
    boolean payloadConflict, List<WorkflowExecutionId> failedWorkflowExecutionIds) {

    public AppEventDispatchResultDTO {
        if (payloadConflict && !failedWorkflowExecutionIds.isEmpty()) {
            throw new IllegalArgumentException("Nothing is started after a payload conflict, so nothing can fail");
        }

        failedWorkflowExecutionIds = List.copyOf(failedWorkflowExecutionIds);
    }
}
