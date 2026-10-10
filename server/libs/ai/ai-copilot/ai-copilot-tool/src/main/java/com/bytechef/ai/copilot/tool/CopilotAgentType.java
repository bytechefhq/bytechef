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

package com.bytechef.ai.copilot.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @author Ivica Cardic
 */
public enum CopilotAgentType implements AgentType {

    WORKFLOW_EDITOR_ASK(CopilotSource.WORKFLOW_EDITOR, Mode.ASK),
    WORKFLOW_EDITOR_BUILD(CopilotSource.WORKFLOW_EDITOR, Mode.BUILD),
    SCRIPT_CODE_EDITOR_ASK(CopilotSource.SCRIPT_CODE_EDITOR, Mode.ASK),
    SCRIPT_CODE_EDITOR_BUILD(CopilotSource.SCRIPT_CODE_EDITOR, Mode.BUILD),
    CLUSTER_ELEMENT_ASK(CopilotSource.CLUSTER_ELEMENT, Mode.ASK),
    CLUSTER_ELEMENT_BUILD(CopilotSource.CLUSTER_ELEMENT, Mode.BUILD),
    CONVERTER_BUILD(CopilotSource.CONVERTER, Mode.BUILD),
    SKILLS_ASK(CopilotSource.SKILLS, Mode.ASK),
    SKILLS_BUILD(CopilotSource.SKILLS, Mode.BUILD),
    MCP_SERVER_BUILD(CopilotSource.MCP_SERVER, Mode.BUILD),
    SKILLS("skills"),
    CONFIGURE_CLUSTER_ELEMENT("configureClusterElement"),
    WRITE_SCRIPT("writeScript"),
    BUILD_WORKFLOW("buildWorkflow"),
    IMPORT_WORKFLOW("importWorkflow"),
    DEBUG_WORKFLOW_EXECUTION("debugWorkflowExecution"),
    CONFIGURE_MCP_SERVER("configureMcpServer");

    private final String key;

    CopilotAgentType(CopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    CopilotAgentType(String key) {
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
