/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.exception.AGUIException;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CodeWorkflowSpringAIAgent extends CopilotSpringAIAgent {

    protected CodeWorkflowSpringAIAgent(Builder<CodeWorkflowSpringAIAgent> builder) throws AGUIException {
        super(builder);
    }

    public static Builder<CodeWorkflowSpringAIAgent> builder() {
        return new Builder<>(CodeWorkflowSpringAIAgent::new);
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        return CopilotToolContextUtils.toToolContext(input.state());
    }
}
