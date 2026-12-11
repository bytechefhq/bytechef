/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserWorkflowTargetTest {

    @Test
    void testAcceptsComponentAction() {
        ConnectedUserWorkflowTarget target = new ConnectedUserWorkflowTarget("group-1", "acme/v1/notify");

        assertThat(target.finalStepType()).isEqualTo("acme/v1/notify");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "acme", "acme/v1", "acme/notify", "acme/v1/notify/extra", "acme/v1/no tify"
    })
    void testRejectsMalformedFinalStepType(String finalStepType) {
        assertThatThrownBy(() -> new ConnectedUserWorkflowTarget("group-1", finalStepType))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("finalStepType must look like component/v1/action");
    }

    @Test
    void testRejectsToolActionAsFinalStepType() {
        assertThatThrownBy(() -> new ConnectedUserWorkflowTarget("group-1", "connectedUserWorkflow/v1/deleteWorkflow"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("finalStepType must not be a connectedUserWorkflow action");
    }

    @Test
    void testRejectsBlankGroup() {
        assertThatThrownBy(() -> new ConnectedUserWorkflowTarget(" ", "acme/v1/notify"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("group must not be blank");
    }
}
