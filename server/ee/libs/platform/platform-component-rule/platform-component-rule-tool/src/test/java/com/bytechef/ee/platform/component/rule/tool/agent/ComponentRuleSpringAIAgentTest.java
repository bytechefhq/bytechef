/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleScope;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ComponentRuleSpringAIAgentTest {

    @Test
    void testToolContextCarriesTheRuleLevelOfThePage() throws AGUIException {
        Map<String, Object> toolContext = toolContext(Map.of("ruleLevel", "ORGANIZATION"));

        assertThat(toolContext)
            .containsEntry(
                ComponentRuleScope.TOOL_CONTEXT_RULE_LEVEL_KEY, ComponentRuleScope.ORGANIZATION_RULE_LEVEL);
    }

    @Test
    void testToolContextHasNoRuleLevelWhenThePageSetNone() throws AGUIException {
        assertThat(toolContext(Map.of())).doesNotContainKey(ComponentRuleScope.TOOL_CONTEXT_RULE_LEVEL_KEY);
    }

    private static Map<String, Object> toolContext(Map<String, Object> parameters) throws AGUIException {
        State state = new State();

        state.set("parameters", parameters);
        state.set("workspaceId", "1");

        ComponentRuleSpringAIAgent componentRuleSpringAIAgent = (ComponentRuleSpringAIAgent) ComponentRuleSpringAIAgent
            .componentRuleAgentBuilder()
            .agentId("component_rule_build")
            .chatModel(mock(ChatModel.class))
            .systemMessage("prompt")
            .state(state)
            .build();

        return componentRuleSpringAIAgent.toolContext(
            new RunAgentInput("threadId", "runId", state, List.of(), List.of(), List.of(), null));
    }
}
