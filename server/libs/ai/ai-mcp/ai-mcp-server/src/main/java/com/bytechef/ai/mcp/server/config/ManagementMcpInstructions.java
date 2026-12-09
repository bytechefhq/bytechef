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

package com.bytechef.ai.mcp.server.config;

import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import java.util.ArrayList;
import java.util.List;

/**
 * @author Ivica Cardic
 */
final class ManagementMcpInstructions {

    static final String WORKFLOW_EDITOR_VIEWER_INSTRUCTION =
        ToolInstructionsUtils.read("instructions_management_mcp_workflow_editor_viewer.txt");

    private static final String OVERVIEW = ToolInstructionsUtils.read("instructions_management_mcp_overview.txt");

    private static final String SEARCH = ToolInstructionsUtils.read("instructions_management_mcp_search.txt");

    private static final String VIEWERS = ToolInstructionsUtils.read("instructions_management_mcp_viewers.txt");

    private ManagementMcpInstructions() {
    }

    static String build(List<String> contributedInstructions, List<String> viewerInstructions) {
        List<String> paragraphs = new ArrayList<>();

        paragraphs.add(OVERVIEW);
        paragraphs.addAll(contributedInstructions);
        paragraphs.add(SEARCH);

        if (!viewerInstructions.isEmpty()) {
            paragraphs.add(VIEWERS.formatted(String.join("; ", viewerInstructions)));
        }

        return String.join("\n", paragraphs);
    }
}
