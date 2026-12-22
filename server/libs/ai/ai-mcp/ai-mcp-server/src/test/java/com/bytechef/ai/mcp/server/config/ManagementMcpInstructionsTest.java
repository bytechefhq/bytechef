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

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ManagementMcpInstructionsTest {

    private static final List<String> ALL_RULE_TOOL_NAMES = List.of(
        "getWorkflow", "updateWorkflow", "getCodeWorkflowSource", "updateCodeWorkflowSource");

    private static final String CODE_PROJECT_RULE = "A code project changes only through";

    private static final String WORKFLOW_SAVE_RULE = "is the authoritative save of a workflow";

    @Test
    void testContributedInstructionsFollowTheOverviewAndPrecedeSearch() {
        String instructions = ManagementMcpInstructions.build(
            List.of(), List.of("First contributed paragraph.", "Second contributed paragraph."), List.of());

        int first = instructions.indexOf("First contributed paragraph.");
        int second = instructions.indexOf("Second contributed paragraph.");

        assertThat(first).isGreaterThan(instructions.indexOf("ByteChef management server."));
        assertThat(second).isGreaterThan(first);
        assertThat(instructions.indexOf("To find something")).isGreaterThan(second);
    }

    @Test
    void testDescribesEachViewerInTheGivenOrder() {
        String instructions = ManagementMcpInstructions.build(
            List.of(), List.of(),
            List.of(
                "getWorkflow shows a workflow's canvas (find its id by name with listWorkflows or searchWorkflows)",
                "queryDataTable shows the rows of a data table"));

        assertThat(instructions)
            .contains(
                "render as a viewer: getWorkflow shows a workflow's canvas (find its id by name with listWorkflows "
                    + "or searchWorkflows); queryDataTable shows the rows of a data table. When the user asks to see",
                "instead of repeating the content (without MCP Apps, quote only what the user asked about).");
        assertThat(instructions.indexOf("render as a viewer")).isGreaterThan(instructions.indexOf("To find something"));
    }

    @Test
    void testOmitsTheViewerParagraphWithoutViewers() {
        assertThat(ManagementMcpInstructions.build(List.of(), List.of(), List.of()))
            .doesNotContain("render as a viewer");
    }

    @Test
    void testTheRulesFollowTheOverviewAndPrecedeTheContributedInstructions() {
        String instructions = ManagementMcpInstructions.build(
            ALL_RULE_TOOL_NAMES, List.of("First contributed paragraph."), List.of());

        int workflowSaveRule = instructions.indexOf(WORKFLOW_SAVE_RULE);
        int codeProjectRule = instructions.indexOf(CODE_PROJECT_RULE);

        assertThat(workflowSaveRule).isGreaterThan(instructions.indexOf("ByteChef management server."));
        assertThat(codeProjectRule).isGreaterThan(workflowSaveRule);
        assertThat(instructions.indexOf("First contributed paragraph.")).isGreaterThan(codeProjectRule);
    }

    @Test
    void testARuleIsOmittedWithoutItsTools() {
        assertThat(ManagementMcpInstructions.build(List.of("getWorkflow"), List.of(), List.of()))
            .doesNotContain(WORKFLOW_SAVE_RULE, CODE_PROJECT_RULE);
        assertThat(
            ManagementMcpInstructions.build(List.of("getWorkflow", "updateWorkflow"), List.of(), List.of()))
                .contains(WORKFLOW_SAVE_RULE)
                .doesNotContain(CODE_PROJECT_RULE);
    }

    @Test
    void testContainsNoEmDash() {
        assertThat(
            ManagementMcpInstructions.build(
                ALL_RULE_TOOL_NAMES, List.of(), List.of("getWorkflow shows a workflow's canvas")))
                    .doesNotContain("—");
    }

    @Test
    void testInstructionsSayThatAnAdminMaySwitchToolsOff() {
        String instructions = ManagementMcpInstructions.build(List.of(), List.of(), List.of());

        assertThat(instructions).contains("An admin can switch tools off", "Settings → MCP Server → Tools");
    }
}
