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
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
final class ManagementMcpInstructions {

    static final List<String> CODE_PROJECT_TOOL_NAMES = List.of("getCodeWorkflowSource", "updateCodeWorkflowSource");

    static final List<String> WORKFLOW_SAVE_TOOL_NAMES = List.of("getWorkflow", "updateWorkflow");

    static final String WORKFLOW_EDITOR_VIEWER_INSTRUCTION =
        ToolInstructionsUtils.read("instructions_management_mcp_workflow_editor_viewer.txt");

    private static final String CODE_PROJECT =
        ToolInstructionsUtils.read("instructions_management_mcp_code_project.txt");

    private static final String OVERVIEW = ToolInstructionsUtils.read("instructions_management_mcp_overview.txt");

    private static final String SEARCH = ToolInstructionsUtils.read("instructions_management_mcp_search.txt");

    private static final String VIEWERS = ToolInstructionsUtils.read("instructions_management_mcp_viewers.txt");

    private static final String WORKFLOW_SAVE =
        ToolInstructionsUtils.read("instructions_management_mcp_workflow_save.txt");

    private ManagementMcpInstructions() {
    }

    static String build(
        Collection<String> toolNames, List<String> contributedInstructions, List<String> viewerInstructions) {

        Set<String> names = Set.copyOf(toolNames);
        List<String> paragraphs = new ArrayList<>();

        paragraphs.add(OVERVIEW);

        if (names.containsAll(WORKFLOW_SAVE_TOOL_NAMES)) {
            paragraphs.add(WORKFLOW_SAVE);
        }

        if (names.containsAll(CODE_PROJECT_TOOL_NAMES)) {
            paragraphs.add(CODE_PROJECT);
        }

        paragraphs.addAll(contributedInstructions);
        paragraphs.add(SEARCH);

        if (!viewerInstructions.isEmpty()) {
            paragraphs.add(VIEWERS.formatted(String.join("; ", viewerInstructions)));
        }

        String instructions = String.join("\n", paragraphs);

        String fragments = McpInstructionFragments.build(names);

        return fragments.isEmpty() ? instructions : instructions + "\n\n" + fragments;
    }
}
