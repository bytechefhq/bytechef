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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class McpInstructionAssemblyTest {

    private static final String APP_REPOSITORY_GUIDANCE =
        "`bytechef-app-builder` skill or the repository's `AGENTS.md`";

    private static final int CLIENT_CUT_LENGTH = 2048;

    private static final String CODE_PROJECT_RULE = "A code project changes only through getCodeWorkflowSource and "
        + "updateCodeWorkflowSource with its version, never a workflow tool (updateWorkflow, createProjectWorkflow, "
        + "deleteWorkflow), even when deployProject offers a draftWorkflowId.";

    private static final String LOOKUP_GUIDANCE = "`getOutputProperty` shows what a step returns";

    private static final String WORKFLOW_SAVE_RULE = "updateWorkflow, with the version getWorkflow returns, is the "
        + "authoritative save of a workflow: errors block the save, so fix every one and save again with the same "
        + "version.";

    private static final String WORKSPACE_RULE =
        "Call listWorkspaces first to find the workspace id, and ask which one to use when there are several.";

    @Test
    void testTheFragmentsFollowTheBaseInstructions() {
        String instructions = ManagementMcpInstructions.build(
            List.of("listProjects", "createProject", "getOutputProperty"), List.of("Contributed paragraph."),
            List.of(ManagementMcpInstructions.WORKFLOW_EDITOR_VIEWER_INSTRUCTION));

        assertThat(instructions).startsWith("ByteChef management server.");
        assertThat(instructions.indexOf(LOOKUP_GUIDANCE)).isGreaterThan(instructions.indexOf("render as a viewer"));
    }

    @Test
    void testAFragmentSectionIsOmittedWithoutAnyOfItsTools() {
        String instructions = ManagementMcpInstructions.build(
            List.of("listProjects", "createProject", "createProjectWorkflow"), List.of(), List.of());

        assertThat(instructions).doesNotContain(LOOKUP_GUIDANCE);
    }

    @Test
    void testAFragmentSectionIsIncludedWhenAnyOfItsToolsIsRegistered() {
        assertThat(McpInstructionFragments.build(List.of("getScriptCodeInstructions")))
            .contains(LOOKUP_GUIDANCE);
    }

    @Test
    void testTheAlwaysSectionIsAlwaysPresent() {
        assertThat(McpInstructionFragments.build(List.of()))
            .contains(APP_REPOSITORY_GUIDANCE)
            .doesNotContain("ByteChef management server");
    }

    @Test
    void testTheRulesComeWithinWhatAClientKeeps() {
        List<String> toolNames = new ArrayList<>(ManagementMcpInstructions.WORKFLOW_SAVE_TOOL_NAMES);

        toolNames.addAll(ManagementMcpInstructions.CODE_PROJECT_TOOL_NAMES);

        String instructions = ManagementMcpInstructions.build(
            toolNames, List.of("Contributed paragraph.".repeat(200)), List.of());

        assertThat(instructions.substring(0, CLIENT_CUT_LENGTH))
            .startsWith("ByteChef management server.")
            .contains(WORKSPACE_RULE, WORKFLOW_SAVE_RULE, CODE_PROJECT_RULE);
    }
}
