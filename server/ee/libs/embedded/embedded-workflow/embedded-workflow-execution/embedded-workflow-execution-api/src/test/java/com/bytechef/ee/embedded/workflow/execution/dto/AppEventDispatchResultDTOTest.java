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
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppEventDispatchResultDTOTest {

    private static final WorkflowExecutionId WORKFLOW_EXECUTION_ID = WorkflowExecutionId.of(
        PlatformType.EMBEDDED, 3, "workflow-uuid", "trigger_1");

    @Test
    void testRefusesPayloadConflictWithFailedTriggers() {
        assertThatThrownBy(() -> new AppEventDispatchResultDTO(true, List.of(WORKFLOW_EXECUTION_ID)))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCopiesFailedWorkflowExecutionIds() {
        List<WorkflowExecutionId> workflowExecutionIds = new ArrayList<>();

        AppEventDispatchResultDTO appEventDispatchResultDTO = new AppEventDispatchResultDTO(
            false, workflowExecutionIds);

        workflowExecutionIds.add(WORKFLOW_EXECUTION_ID);

        assertThat(appEventDispatchResultDTO.failedWorkflowExecutionIds()).isEmpty();
    }
}
