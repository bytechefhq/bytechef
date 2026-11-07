/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.agent;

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
public class CustomComponentSpringAIAgent extends CopilotSpringAIAgent {

    protected CustomComponentSpringAIAgent(Builder<CustomComponentSpringAIAgent> builder) throws AGUIException {
        super(builder);
    }

    public static Builder<CustomComponentSpringAIAgent> builder() {
        return new Builder<>(CustomComponentSpringAIAgent::new);
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        return CopilotToolContextUtils.toToolContext(input.state());
    }
}
