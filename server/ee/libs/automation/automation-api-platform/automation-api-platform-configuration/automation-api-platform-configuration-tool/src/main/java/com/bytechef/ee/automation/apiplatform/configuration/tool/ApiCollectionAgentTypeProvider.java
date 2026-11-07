/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.agent.tool.AgentTypeProvider;
import com.bytechef.ai.copilot.util.Source;
import com.bytechef.ai.copilot.util.SourceProvider;
import com.google.auto.service.AutoService;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoService({
    AgentTypeProvider.class, SourceProvider.class
})
public class ApiCollectionAgentTypeProvider implements AgentTypeProvider, SourceProvider {

    @Override
    public Set<AgentType> agentTypes() {
        return Set.of(ApiCollectionAgentType.values());
    }

    @Override
    public Set<Source> sources() {
        return Set.of(ApiCollectionCopilotSource.values());
    }
}
