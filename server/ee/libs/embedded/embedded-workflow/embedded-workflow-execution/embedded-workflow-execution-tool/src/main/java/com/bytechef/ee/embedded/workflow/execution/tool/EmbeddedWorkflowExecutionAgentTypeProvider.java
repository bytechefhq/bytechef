/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.agent.tool.AgentTypeProvider;
import com.google.auto.service.AutoService;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoService(AgentTypeProvider.class)
public class EmbeddedWorkflowExecutionAgentTypeProvider implements AgentTypeProvider {

    @Override
    public Set<AgentType> agentTypes() {
        return Set.of(EmbeddedWorkflowExecutionAgentType.values());
    }
}
