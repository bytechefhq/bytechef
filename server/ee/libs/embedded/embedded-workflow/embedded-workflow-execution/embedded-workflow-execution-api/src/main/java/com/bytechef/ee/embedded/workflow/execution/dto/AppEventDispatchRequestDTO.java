/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.dto;

import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.util.List;
import java.util.Objects;

/**
 * @param payload              the parsed JSON payload of the event
 * @param workflowExecutionIds the subscribed triggers
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppEventDispatchRequestDTO(
    long connectedUserId, long appEventId, String idempotencyKey, Object payload,
    List<WorkflowExecutionId> workflowExecutionIds) {

    public AppEventDispatchRequestDTO {
        Objects.requireNonNull(payload, "payload");

        if (idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("'idempotencyKey' must not be blank");
        }

        workflowExecutionIds = List.copyOf(workflowExecutionIds);
    }
}
