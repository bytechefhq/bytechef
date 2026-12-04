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

package com.bytechef.platform.component.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @author Ivica Cardic
 */
public enum PlatformComponentAgentType implements AgentType {

    CLUSTER_ELEMENT_ASK(PlatformComponentCopilotSource.CLUSTER_ELEMENT, Mode.ASK),
    CLUSTER_ELEMENT_BUILD(PlatformComponentCopilotSource.CLUSTER_ELEMENT, Mode.BUILD),
    CONFIGURE_CLUSTER_ELEMENT("configureClusterElement");

    private final String key;

    PlatformComponentAgentType(PlatformComponentCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    PlatformComponentAgentType(String key) {
        this.key = key;
    }

    @Override
    public String key() {
        return key;
    }

    @Override
    public boolean isFallback() {
        return false;
    }
}
