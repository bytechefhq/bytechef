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
import com.bytechef.ai.copilot.util.Mode;

/**
 * @author Ivica Cardic
 */
public enum AutomationConfigurationAgentType implements AgentType {

    WORKFLOW_EDITOR_ASK(AutomationConfigurationCopilotSource.WORKFLOW_EDITOR, Mode.ASK),
    WORKFLOW_EDITOR_BUILD(AutomationConfigurationCopilotSource.WORKFLOW_EDITOR, Mode.BUILD),
    WORKFLOW_CODE_EDITOR_ASK(AutomationConfigurationCopilotSource.WORKFLOW_CODE_EDITOR, Mode.ASK),
    WORKFLOW_CODE_EDITOR_BUILD(AutomationConfigurationCopilotSource.WORKFLOW_CODE_EDITOR, Mode.BUILD),
    CONVERTER_BUILD(AutomationConfigurationCopilotSource.CONVERTER, Mode.BUILD),
    PROJECT_ASK(AutomationConfigurationCopilotSource.PROJECT, Mode.ASK),
    PROJECT_BUILD(AutomationConfigurationCopilotSource.PROJECT, Mode.BUILD),
    DEPLOYMENT_ASK(AutomationConfigurationCopilotSource.DEPLOYMENT, Mode.ASK),
    DEPLOYMENT_BUILD(AutomationConfigurationCopilotSource.DEPLOYMENT, Mode.BUILD),
    PROJECT_DEPLOYMENT_ASK(AutomationConfigurationCopilotSource.PROJECT_DEPLOYMENT, Mode.ASK),
    PROJECT_DEPLOYMENT_BUILD(AutomationConfigurationCopilotSource.PROJECT_DEPLOYMENT, Mode.BUILD),
    BUILD_WORKFLOW("buildWorkflow"),
    IMPORT_WORKFLOW("importWorkflow");

    private final String key;

    AutomationConfigurationAgentType(AutomationConfigurationCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    AutomationConfigurationAgentType(String key) {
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
