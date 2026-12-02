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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class McpInstructionAssemblyTest {

    private static final String LOOKUP_GUIDANCE = "`getOutputProperty` shows what a step returns";

    private static final String APP_REPOSITORY_GUIDANCE =
        "`bytechef-app-builder` skill or the repository's `AGENTS.md`";

    private static final int CLIENT_CUT_LENGTH = 2048;

    private static final String WORKSPACE_RULE = "Tools that work within a workspace take a workspaceId: call "
        + "listWorkspaces first, and ask which workspace to use when there are several.";

    private static final String WORKFLOW_SAVE_RULE = "updateWorkflow, with the version getWorkflow returns, is the "
        + "authoritative save of a workflow: errors block the save, so fix every one and save again with the same "
        + "version.";

    private static final String CODE_PROJECT_RULE = "A code project changes only through getCodeWorkflowSource and "
        + "updateCodeWorkflowSource with its version, never a workflow tool (updateWorkflow, createProjectWorkflow, "
        + "deleteWorkflow), even when deployProject offers a draftWorkflowId.";

    private static final String INTELLIGENT_RULE = "run an AI agent on the server, need an AI provider there and may "
        + "take minutes: call them for judgment work or when the user asks, not for CRUD.";

    private static final List<String> OVERVIEW_TOOL_NAMES = List.of(
        "listWorkspaces", "listProjects", "getProject", "createProject", "listWorkflows", "searchWorkflows",
        "getWorkflow");

    @Test
    void testTheFragmentsFollowTheBaseInstructions() {
        List<String> toolNames = List.of("listProjects", "createProject", "getOutputProperty");

        String instructions = ManagementMcpServerConfiguration.buildInstructions(toolNames);

        assertThat(instructions)
            .startsWith(ManagementMcpInstructions.build(toolNames))
            .contains(LOOKUP_GUIDANCE);
    }

    @Test
    void testAFragmentSectionIsOmittedWithoutAnyOfItsTools() {
        String instructions = ManagementMcpServerConfiguration.buildInstructions(
            List.of("listProjects", "createProject", "createProjectWorkflow"));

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
    void testTheManagementServerIsIntroducedOnce() {
        String instructions = ManagementMcpServerConfiguration.buildInstructions(List.copyOf(everyToolName()));

        assertThat(instructions.indexOf("ByteChef management server"))
            .isEqualTo(instructions.lastIndexOf("ByteChef management server"));
    }

    @Test
    void testTheAssembledInstructionsFitTheBudgetWithEveryTool() {
        Set<String> toolNames = everyToolName();

        String instructions = ManagementMcpServerConfiguration.buildInstructions(List.copyOf(toolNames));

        assertThat(instructions.length())
            .as("instructions assembled for %d tools", toolNames.size())
            .isLessThanOrEqualTo(ManagementMcpInstructions.MAX_INSTRUCTIONS_LENGTH);
    }

    @Test
    void testTheAssembledInstructionsFitTheBudgetWithoutTheIntelligentTools() {
        Set<String> toolNames = everyToolName();

        toolNames.removeAll(ManagementMcpInstructions.INTELLIGENT_TOOL_NAMES);

        assertThat(ManagementMcpServerConfiguration.buildInstructions(List.copyOf(toolNames))
            .length())
                .isLessThanOrEqualTo(ManagementMcpInstructions.MAX_INSTRUCTIONS_LENGTH);
    }

    @Test
    void testTheRulesComeWithinWhatAClientKeepsWithEveryTool() {
        String instructions = ManagementMcpServerConfiguration.buildInstructions(List.copyOf(everyToolName()));

        assertThat(instructions.substring(0, CLIENT_CUT_LENGTH))
            .startsWith("ByteChef management server.")
            .contains(WORKSPACE_RULE, WORKFLOW_SAVE_RULE, CODE_PROJECT_RULE, INTELLIGENT_RULE);
    }

    @Test
    void testTheRulesComeWithinWhatAClientKeepsWithoutTheIntelligentTools() {
        Set<String> toolNames = everyToolName();

        toolNames.removeAll(ManagementMcpInstructions.INTELLIGENT_TOOL_NAMES);

        String instructions = ManagementMcpServerConfiguration.buildInstructions(List.copyOf(toolNames));

        assertThat(instructions.substring(0, CLIENT_CUT_LENGTH))
            .startsWith("ByteChef management server.")
            .contains(WORKSPACE_RULE, WORKFLOW_SAVE_RULE, CODE_PROJECT_RULE);
    }

    private static Set<String> everyToolName() {
        Set<String> toolNames = new HashSet<>(OVERVIEW_TOOL_NAMES);

        toolNames.addAll(ManagementMcpInstructions.INTELLIGENT_TOOL_NAMES);
        toolNames.addAll(ManagementMcpInstructions.AI_AGENT_TOOL_NAMES);
        toolNames.addAll(ManagementMcpInstructions.MCP_SERVER_TOOL_NAMES);
        toolNames.addAll(ManagementMcpInstructions.AUTHORING_TOOL_NAMES);
        toolNames.addAll(ManagementMcpInstructions.CODE_WORKFLOW_TOOL_NAMES);
        toolNames.addAll(ManagementMcpInstructions.VIEWER_TOOL_NAMES);
        toolNames.addAll(ManagementMcpInstructions.OPTIONAL_TOOL_NAMES);
        toolNames.addAll(fragmentToolNames());

        return toolNames;
    }

    private static Set<String> fragmentToolNames() {
        String prefix = "## tools: ";
        Set<String> toolNames = new HashSet<>();

        for (String line : readFragmentsResource().lines()
            .toList()) {

            if (line.startsWith(prefix)) {
                Arrays.stream(line.substring(prefix.length())
                    .split(","))
                    .map(String::strip)
                    .forEach(toolNames::add);
            }
        }

        return toolNames;
    }

    private static String readFragmentsResource() {
        try (InputStream inputStream = McpInstructionAssemblyTest.class.getClassLoader()
            .getResourceAsStream("bytechef/mcp-instructions.md")) {

            assertThat(inputStream).isNotNull();

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ioException) {
            throw new IllegalStateException(ioException);
        }
    }
}
