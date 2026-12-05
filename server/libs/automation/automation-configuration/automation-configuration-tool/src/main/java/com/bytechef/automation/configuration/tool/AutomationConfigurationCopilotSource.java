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

import com.bytechef.ai.copilot.util.Source;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public enum AutomationConfigurationCopilotSource implements Source {

    WORKFLOW_EDITOR(WorkflowOwner.DEFAULT, false, null),
    WORKFLOW_CODE_EDITOR(WorkflowOwner.DEFAULT, false, null),
    CONVERTER(WorkflowOwner.DEFAULT, true, null),
    PROJECT(WorkflowOwner.DEFAULT, false, null),
    DEPLOYMENT(WorkflowOwner.DEFAULT, false, null),
    PROJECT_DEPLOYMENT(WorkflowOwner.DEFAULT, false, null);

    private final WorkflowOwner workflowOwner;
    private final boolean buildOnly;
    private final @Nullable String agentName;

    AutomationConfigurationCopilotSource(WorkflowOwner workflowOwner, boolean buildOnly, @Nullable String agentName) {
        this.workflowOwner = workflowOwner;
        this.buildOnly = buildOnly;
        this.agentName = agentName;
    }

    @Override
    public String agentName() {
        return agentName == null ? name() : agentName;
    }

    @Override
    public boolean isBuildOnly() {
        return buildOnly;
    }

    @Override
    public WorkflowOwner workflowOwner() {
        return workflowOwner;
    }
}
