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

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @author Ivica Cardic
 */
public enum EmbeddedAgentType implements AgentType {

    WORKFLOW_EDITOR_EMBEDDED_ASK(EmbeddedCopilotSource.WORKFLOW_EDITOR_EMBEDDED, Mode.ASK),
    WORKFLOW_EDITOR_EMBEDDED_BUILD(EmbeddedCopilotSource.WORKFLOW_EDITOR_EMBEDDED, Mode.BUILD),
    CODE_WORKFLOW_EMBEDDED_ASK(EmbeddedCopilotSource.CODE_WORKFLOW_EMBEDDED, Mode.ASK),
    CODE_WORKFLOW_EMBEDDED_BUILD(EmbeddedCopilotSource.CODE_WORKFLOW_EMBEDDED, Mode.BUILD),
    BUILD_EMBEDDED_AUTOMATION_WORKFLOW("buildEmbeddedAutomationWorkflow"),
    BUILD_EMBEDDED_INTEGRATION_WORKFLOW("buildEmbeddedIntegrationWorkflow");

    private final String key;

    EmbeddedAgentType(EmbeddedCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    EmbeddedAgentType(String key) {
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
