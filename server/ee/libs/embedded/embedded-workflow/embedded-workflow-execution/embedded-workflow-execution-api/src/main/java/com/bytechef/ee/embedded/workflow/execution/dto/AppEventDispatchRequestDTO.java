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
 * @param payload              the JSON payload of the event, parsed to plain values (maps, lists, text, numbers,
 *                             booleans) and never to a JsonNode, so that its hash does not depend on the key order.
 *                             Numbers must be as default JSON parsing gives them: a BigDecimal such as 1.10 arrives in
 *                             the execution app as 1.1 and would hash differently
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
