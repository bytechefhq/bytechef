/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.agent.SliceSpringAIAgent;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleScope;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ComponentRuleSpringAIAgent extends SliceSpringAIAgent {

    private static final String STATE_PARAMETERS = "parameters";
    private static final String STATE_RULE_LEVEL = "ruleLevel";

    protected ComponentRuleSpringAIAgent(Builder<SliceSpringAIAgent> builder) throws AGUIException {
        super(builder, null);
    }

    public static Builder<SliceSpringAIAgent> componentRuleAgentBuilder() {
        return new Builder<>(ComponentRuleSpringAIAgent::new);
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        Map<String, Object> toolContext = super.toolContext(input);

        State state = input.state();

        if (state.get(STATE_PARAMETERS) instanceof Map<?, ?> parameters &&
            parameters.get(STATE_RULE_LEVEL) instanceof String ruleLevel) {

            toolContext.put(ComponentRuleScope.TOOL_CONTEXT_RULE_LEVEL_KEY, ruleLevel);
        }

        return toolContext;
    }
}
