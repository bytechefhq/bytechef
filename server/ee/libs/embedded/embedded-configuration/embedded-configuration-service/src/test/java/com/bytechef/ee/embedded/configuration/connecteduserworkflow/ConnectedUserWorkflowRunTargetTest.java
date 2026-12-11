/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserWorkflowRunTargetTest {

    @Test
    void testKeepsInputsWithoutAValue() {
        Map<String, Object> inputs = new HashMap<>();

        inputs.put("connectedUserWorkflowGroup", "group-1");
        inputs.put("optionalInput", null);

        ConnectedUserWorkflowRunTarget connectedUserWorkflowRunTarget = new ConnectedUserWorkflowRunTarget(
            "workflow-1", 1L, null, inputs);

        Map<String, Object> targetInputs = new HashMap<>(connectedUserWorkflowRunTarget.inputs());

        assertThat(targetInputs)
            .containsEntry("connectedUserWorkflowGroup", "group-1")
            .containsEntry("optionalInput", null);
    }

    @Test
    void testInputsCannotBeChangedAfterwards() {
        Map<String, Object> inputs = new HashMap<>();

        inputs.put("connectedUserWorkflowGroup", "group-1");

        ConnectedUserWorkflowRunTarget connectedUserWorkflowRunTarget = new ConnectedUserWorkflowRunTarget(
            "workflow-1", 1L, null, inputs);

        inputs.put("connectedUserWorkflowGroup", "group-2");

        Map<String, Object> targetInputs = new HashMap<>(connectedUserWorkflowRunTarget.inputs());

        assertThat(targetInputs).containsEntry("connectedUserWorkflowGroup", "group-1");

        @SuppressWarnings("unchecked")
        Map<String, Object> unmodifiableInputs = (Map<String, Object>) connectedUserWorkflowRunTarget.inputs();

        assertThatThrownBy(() -> unmodifiableInputs.put("connectedUserWorkflowGroup", "group-3"))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}
