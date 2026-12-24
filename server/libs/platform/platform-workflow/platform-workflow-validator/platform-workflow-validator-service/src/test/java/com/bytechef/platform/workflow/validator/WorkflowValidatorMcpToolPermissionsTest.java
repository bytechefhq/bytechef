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

package com.bytechef.platform.workflow.validator;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowValidatorMcpToolPermissionsTest {

    private static final String ALLOW_ALL = """
        {"toolFilterType": "permissions", "readOnlyToolsPermission": "allow", "writeToolsPermission": "allow"}""";
    private static final String ASK_FOR_ONE = """
        {"toolFilterType": "permissions", "readOnlyToolsPermission": "allow", "writeToolsPermission": "block",
         "toolPermissions": {"send": "ask"}}""";
    private static final String DEFAULT_PERMISSIONS = """
        {"toolFilterType": "permissions"}""";
    private static final String NO_ASK_FIRST_WARNING =
        "[mcpClient_1] This element is in an approval gate, but none of its tools is set to Ask first, so nothing " +
            "asks for approval.";
    private static final String NOT_IN_A_GATE_WARNING =
        "[mcpClient_1] Tools set to Ask first are not available to the agent, because this element is not in an " +
            "approval gate.";

    @Test
    void testAskFirstOutsideAGateWarns() {
        assertWarning(mcpTool(ASK_FOR_ONE), NOT_IN_A_GATE_WARNING);
    }

    @Test
    void testDefaultPermissionsOutsideAGateWarn() {
        assertWarning(mcpTool(DEFAULT_PERMISSIONS), NOT_IN_A_GATE_WARNING);
    }

    @Test
    void testAskFirstUnderASubagentWarns() {
        assertWarning(taskTool(mcpTool(ASK_FOR_ONE)), NOT_IN_A_GATE_WARNING);
    }

    @Test
    void testAskFirstUnderASubagentInsideAGateWarns() {
        assertWarning(gate(taskTool(mcpTool(ASK_FOR_ONE))), NOT_IN_A_GATE_WARNING);
    }

    @Test
    void testPermissionsWithoutAskFirstInsideAGateWarn() {
        assertWarning(gate(mcpTool(ALLOW_ALL)), NO_ASK_FIRST_WARNING);
    }

    @Test
    void testAskFirstInsideAGateDoesNotWarn() {
        assertNoWarning(gate(mcpTool(ASK_FOR_ONE)));
        assertNoWarning(gate(mcpTool(DEFAULT_PERMISSIONS)));
    }

    @Test
    void testPermissionsWithoutAskFirstOutsideAGateDoNotWarn() {
        assertNoWarning(mcpTool(ALLOW_ALL));
    }

    @Test
    void testAllToolsModeDoesNotWarn() {
        assertNoWarning(mcpTool("{\"toolFilterType\": \"all\"}"));
        assertNoWarning(gate(mcpTool("{\"toolFilterType\": \"all\"}")));
        assertNoWarning(gate(mcpTool("{}")));
    }

    @Test
    void testAnotherComponentWithTheSameParametersDoesNotWarn() {
        assertNoWarning(element("mcpClient_1", "other/v1/mcpTools", ASK_FOR_ONE, null, ""));
    }

    private static void assertNoWarning(String tool) {
        assertThat(validate(tool)).doesNotContain("Ask first");
    }

    private static void assertWarning(String tool, String warning) {
        assertThat(validate(tool)
            .lines()
            .filter(line -> line.contains("Ask first"))).containsExactly(warning);
    }

    private static String element(
        String name, String type, String parameters, String childrenKey, String children) {

        String clusterElements = childrenKey == null
            ? "" : ", \"clusterElements\": {\"" + childrenKey + "\": [" + children + "]}";

        return "{\"label\": \"" + name + "\", \"name\": \"" + name + "\", \"type\": \"" + type +
            "\", \"parameters\": " + parameters + clusterElements + "}";
    }

    private static String gate(String tool) {
        return element("approvalToolGate_1", "aiAgentUtils/v1/approvalToolGate", "{}", "tools", tool);
    }

    private static String mcpTool(String parameters) {
        return element("mcpClient_1", "mcpClient/v1/mcpTools", parameters, null, "");
    }

    private static String taskTool(String tool) {
        String subagent = element("subagent_1", "aiAgentUtils/v1/subagentTool", "{}", "tools", tool);

        return element("taskTool_1", "aiAgentUtils/v1/taskTool", "{}", "subagent", subagent);
    }

    private static String validate(String tool) {
        String workflow = """
            {
                "label": "Test Workflow",
                "description": "Test workflow description",
                "triggers": [{"label": "Chat", "name": "trigger_1", "type": "chat/v1/chat", "parameters": {}}],
                "tasks": [
                    {
                        "label": "AI Agent",
                        "name": "aiAgent_1",
                        "type": "aiAgent/v1/chat",
                        "parameters": {},
                        "clusterElements": {"tools": [TOOLS]}
                    }
                ]
            }
            """.replace("[TOOLS]", "[" + tool + "]");

        StringBuilder errors = new StringBuilder();
        StringBuilder warnings = new StringBuilder();

        WorkflowValidator.validateWorkflow(
            workflow, (taskType, kind) -> null, (taskType, kind, warningsBuilder) -> null, taskType -> null,
            new HashMap<>(), new HashMap<>(), new HashMap<>(), errors, warnings);

        assertThat(errors.toString()).isEmpty();

        return warnings.toString();
    }
}
