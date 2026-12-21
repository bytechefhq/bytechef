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

    @Test
    void testContributedInstructionsFollowTheOverviewAndPrecedeSearch() {
        String instructions = ManagementMcpInstructions.build(
            List.of("First contributed paragraph.", "Second contributed paragraph."), List.of());

        int first = instructions.indexOf("First contributed paragraph.");
        int second = instructions.indexOf("Second contributed paragraph.");

        assertThat(first).isGreaterThan(instructions.indexOf("ByteChef management server."));
        assertThat(second).isGreaterThan(first);
        assertThat(instructions.indexOf("To find something")).isGreaterThan(second);
    }

    @Test
    void testDescribesEachViewerInTheGivenOrder() {
        String instructions = ManagementMcpInstructions.build(
            List.of(),
            List.of(
                "getWorkflow shows a workflow's canvas (find its id by name with listWorkflows or searchWorkflows)",
                "queryDataTable shows the rows of a data table"));

        assertThat(instructions)
            .contains(
                "render as a viewer: getWorkflow shows a workflow's canvas (find its id by name with listWorkflows "
                    + "or searchWorkflows); queryDataTable shows the rows of a data table. When the user asks to see",
                "instead of repeating the content.");
        assertThat(instructions.indexOf("render as a viewer")).isGreaterThan(instructions.indexOf("To find something"));
    }

    @Test
    void testOmitsTheViewerParagraphWithoutViewers() {
        assertThat(ManagementMcpInstructions.build(List.of(), List.of())).doesNotContain("render as a viewer");
    }

    @Test
    void testContainsNoEmDash() {
        assertThat(ManagementMcpInstructions.build(List.of(), List.of("getWorkflow shows a workflow's canvas")))
            .doesNotContain("—");
    }

    @Test
    void testInstructionsSayThatAnAdminMaySwitchToolsOff() {
        String instructions = ManagementMcpInstructions.build(List.of(), List.of());

        assertThat(instructions).contains("An admin can switch tools off", "Settings → MCP Server → Tools");
    }
}
