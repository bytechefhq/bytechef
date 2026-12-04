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

package com.bytechef.platform.workflow.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @author Ivica Cardic
 */
public enum PlatformWorkflowAgentType implements AgentType {

    SCRIPT_CODE_EDITOR_ASK(PlatformWorkflowCopilotSource.SCRIPT_CODE_EDITOR, Mode.ASK),
    SCRIPT_CODE_EDITOR_BUILD(PlatformWorkflowCopilotSource.SCRIPT_CODE_EDITOR, Mode.BUILD),
    WRITE_SCRIPT("writeScript");

    private final String key;

    PlatformWorkflowAgentType(PlatformWorkflowCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    PlatformWorkflowAgentType(String key) {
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
