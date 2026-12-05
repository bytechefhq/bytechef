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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ManagementMcpInstructionsTest {

    private static final Set<String> OVERVIEW_AND_SEARCH_TOOL_NAMES = Set.of(
        "listWorkspaces", "listProjects", "getProject", "createProject", "listWorkflows", "searchWorkflows",
        "getWorkflow");

    private static final Set<String> AGENT_TOOL_NAMES = Set.of(
        "buildWorkflow", "importWorkflow", "authorSkill", "debugWorkflowExecution", "configureMcpServer");

    private static final Set<String> AUTHORING_TOOL_NAMES = Set.of(
        "updateWorkflow", "createProjectWorkflow", "getWorkflowBuildInstructions");

    @Test
    void testContributedInstructionsFollowTheOverviewAndPrecedeSearch() {
        String instructions = ManagementMcpInstructions.build(
            OVERVIEW_AND_SEARCH_TOOL_NAMES, List.of("First contributed paragraph.", "Second contributed paragraph."));

        int first = instructions.indexOf("First contributed paragraph.");
        int second = instructions.indexOf("Second contributed paragraph.");

        assertThat(first).isGreaterThan(instructions.indexOf("ByteChef management server."));
        assertThat(second).isGreaterThan(first);
        assertThat(instructions.indexOf("To find something")).isGreaterThan(second);
    }

    @Test
    void testOmitsAgentToolsWhenNotRegistered() {
        String instructions = ManagementMcpInstructions.build(deterministicToolNames(), List.of());

        assertThat(instructions).doesNotContain(AGENT_TOOL_NAMES);
    }

    @Test
    void testDescribesBuildWorkflowAndItsProviderRequirementWhenRegistered() {
        String instructions = ManagementMcpInstructions.build(allToolNames(), List.of());

        assertThat(instructions)
            .contains("needs an AI provider", "author the workflow yourself");
    }

    @Test
    void testBuildWorkflowDoesNotPointToAuthoringWhenAuthoringIsNotServed() {
        String instructions = ManagementMcpInstructions.build(buildWorkflowWithoutAuthoringToolNames(), List.of());

        assertThat(instructions)
            .contains("needs an AI provider enabled")
            .doesNotContain("author the workflow yourself");
    }

    @Test
    void testNeverNamesAnUnregisteredAgentTool() {
        assertNoAbsentAgentToolNamed(deterministicToolNames());
        assertNoAbsentAgentToolNamed(allToolNames());
        assertNoAbsentAgentToolNamed(OVERVIEW_AND_SEARCH_TOOL_NAMES);
        assertNoAbsentAgentToolNamed(buildWorkflowWithoutAuthoringToolNames());
    }

    @Test
    void testContainsNoEmDash() {
        assertThat(ManagementMcpInstructions.build(deterministicToolNames(), List.of())).doesNotContain("—");
        assertThat(ManagementMcpInstructions.build(allToolNames(), List.of())).doesNotContain("—");
        assertThat(ManagementMcpInstructions.build(OVERVIEW_AND_SEARCH_TOOL_NAMES, List.of()))
            .doesNotContain("—");
    }

    @Test
    void testInstructionsDescribeImportWorkflowWithAProjectIdOrAWorkflowId() {
        Set<String> toolNames = new HashSet<>(OVERVIEW_AND_SEARCH_TOOL_NAMES);

        toolNames.add("importWorkflow");
        toolNames.add("buildWorkflow");

        assertThat(ManagementMcpInstructions.build(toolNames, List.of()))
            .contains("createProject (if needed) → importWorkflow with the source")
            .contains("the projectId for a new workflow or the workflowId for an existing one")
            .doesNotContain(
                "createProjectWorkflow", "searchProjects", "getProjectStatus", "cloneMcpProject",
                "listMcpProjectWorkflows", "—");
    }

    private static void assertNoAbsentAgentToolNamed(Set<String> toolNames) {
        String instructions = ManagementMcpInstructions.build(toolNames, List.of());

        List<String> mentionedAbsentNames = new ArrayList<>();

        for (String name : AGENT_TOOL_NAMES) {
            Pattern pattern = Pattern.compile("\\b" + Pattern.quote(name) + "\\b");

            boolean mentioned = pattern.matcher(instructions)
                .find();

            if (mentioned && !toolNames.contains(name)) {
                mentionedAbsentNames.add(name);
            }
        }

        assertThat(mentionedAbsentNames).isEmpty();
    }

    private static Set<String> deterministicToolNames() {
        Set<String> toolNames = new HashSet<>(OVERVIEW_AND_SEARCH_TOOL_NAMES);

        toolNames.addAll(AUTHORING_TOOL_NAMES);
        toolNames.addAll(
            List.of(
                "listConnections", "saveWorkflowTestConnection", "searchComponents", "getActionDefinition",
                "searchTriggers", "getTriggerDefinition", "publishProject", "createMcpServer", "createMcpProject",
                "updateMcpServer", "listMcpServers"));

        return toolNames;
    }

    private static Set<String> buildWorkflowWithoutAuthoringToolNames() {
        Set<String> toolNames = new HashSet<>(OVERVIEW_AND_SEARCH_TOOL_NAMES);

        toolNames.add("buildWorkflow");

        return toolNames;
    }

    private static Set<String> allToolNames() {
        Set<String> toolNames = deterministicToolNames();

        toolNames.addAll(AGENT_TOOL_NAMES);

        return toolNames;
    }
}
