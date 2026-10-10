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

import com.bytechef.ai.copilot.util.Source;

/**
 * @author Ivica Cardic
 */
public enum CopilotSource implements Source {

    WORKFLOW_EDITOR(false),
    SCRIPT_CODE_EDITOR(false),
    CONVERTER(true),
    CLUSTER_ELEMENT(false),
    SKILLS(false),
    MCP_SERVER(true);

    private final boolean buildOnly;

    CopilotSource(boolean buildOnly) {
        this.buildOnly = buildOnly;
    }

    @Override
    public boolean isBuildOnly() {
        return buildOnly;
    }
}
