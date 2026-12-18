/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedWorkflowExecutionSpringAIAgentTest {

    @Test
    void testToolContextCarriesTheEnvironmentOfTheState() throws AGUIException {
        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put(AgentStateConstants.STATE_ENVIRONMENT_ID, "2");

        RunAgentInput runAgentInput = new RunAgentInput(null, null, new State(stateMap), null, null, null, null);

        assertThat(buildAgent().toolContext(runAgentInput))
            .containsEntry(ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L);
    }

    @Test
    void testSystemMessagePointsAtTheExecutionOnScreen() throws AGUIException {
        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("parameters", Map.of("workflowExecutionId", 1234L));

        SystemMessage systemMessage = buildAgent().createSystemMessage(new State(stateMap), List.of());

        assertThat(systemMessage.getContent())
            .contains("has id 1234. Inspect it with getIntegrationWorkflowExecution")
            .doesNotContain("%s");
    }

    private static EmbeddedWorkflowExecutionSpringAIAgent buildAgent() throws AGUIException {
        return EmbeddedWorkflowExecutionSpringAIAgent.builder()
            .agentId("test")
            .chatModel(mock(ChatModel.class))
            .systemMessage("system")
            .state(new State(new HashMap<>()))
            .build();
    }
}
