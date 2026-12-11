/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.agent.tool.AgentType;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedWorkflowExecutionAgentTypeTest {

    @Test
    void testAgentIdsMatchTheEmbeddedExecutionCopilotRoute() {
        assertThat(EmbeddedWorkflowExecutionAgentType.WORKFLOW_EXECUTION_EMBEDDED_ASK.key())
            .isEqualTo("workflow_execution_embedded_ask");
        assertThat(EmbeddedWorkflowExecutionAgentType.WORKFLOW_EXECUTION_EMBEDDED_BUILD.key())
            .isEqualTo("workflow_execution_embedded_build");
    }

    @Test
    void testProviderRegistersEveryAgentType() {
        assertThat(new EmbeddedWorkflowExecutionAgentTypeProvider().agentTypes())
            .extracting(AgentType::key)
            .containsExactlyInAnyOrder("workflow_execution_embedded_ask", "workflow_execution_embedded_build");
    }
}
