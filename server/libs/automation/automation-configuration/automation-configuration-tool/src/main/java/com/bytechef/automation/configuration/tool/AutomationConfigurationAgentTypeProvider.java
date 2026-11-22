/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.agent.tool.AgentTypeProvider;
import com.bytechef.ai.copilot.util.Source;
import com.bytechef.ai.copilot.util.SourceProvider;
import com.google.auto.service.AutoService;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
@AutoService({
    AgentTypeProvider.class, SourceProvider.class
})
public class AutomationConfigurationAgentTypeProvider implements AgentTypeProvider, SourceProvider {

    @Override
    public Set<AgentType> agentTypes() {
        return Set.of(AutomationConfigurationAgentType.values());
    }

    @Override
    public Set<Source> sources() {
        return Set.of(AutomationConfigurationCopilotSource.values());
    }
}
