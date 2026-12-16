/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.runtime.job.task.dispatcher.subflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RuntimeJobSubflowAiAgentDataSourceTest {

    private final RuntimeJobSubflowAiAgentDataSource subflowAiAgentDataSource =
        new RuntimeJobSubflowAiAgentDataSource();

    @Test
    void testGetCallableAgentsReturnsNoAgents() {
        assertThat(subflowAiAgentDataSource.getCallableAgents("caller-id", "search")).isEmpty();
        assertThat(subflowAiAgentDataSource.getCallableAgents(null, null)).isEmpty();
    }

    @Test
    void testResolveAgentFailsBecauseAgentsAreNotAvailable() {
        assertThatThrownBy(() -> subflowAiAgentDataSource.resolveAgent("agent-uuid", "caller-id", false))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Call AI Agent is not available in this deployment");
    }
}
