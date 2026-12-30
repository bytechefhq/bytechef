/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppEventDispatchRequestDTOTest {

    @Test
    void testRefusesNullPayload() {
        assertThatThrownBy(() -> new AppEventDispatchRequestDTO(1, 1, "key-1", null, List.of()))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("payload");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " "
    })
    void testRefusesBlankIdempotencyKey(String idempotencyKey) {
        assertThatThrownBy(() -> new AppEventDispatchRequestDTO(1, 1, idempotencyKey, Map.of(), List.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCopiesWorkflowExecutionIds() {
        List<WorkflowExecutionId> workflowExecutionIds = new ArrayList<>();

        AppEventDispatchRequestDTO appEventDispatchRequestDTO = new AppEventDispatchRequestDTO(
            1, 1, "key-1", Map.of(), workflowExecutionIds);

        workflowExecutionIds.add(WorkflowExecutionId.of(PlatformType.EMBEDDED, 3, "workflow-uuid", "trigger_1"));

        assertThat(appEventDispatchRequestDTO.workflowExecutionIds()).isEmpty();
    }
}
