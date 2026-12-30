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

package com.bytechef.automation.ai.agent.tool.aiagent;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentElementChecksTest {

    private static final AiAgentDTO AGENT = createAgentDTO(Map.of());
    private static final AiAgentDTO AGENT_WITH_RESPONDENTS = createAgentDTO(
        Map.of("respondents", List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com"))));
    private static final long CONNECTION_ID = 7L;
    private static final String LOCK_ERROR =
        "This agent limits who can answer its approvals, so a person has to make this change on the Agents page.";
    private static final Map<String, Object> SAVED_PERMISSIONS = Map.of(
        "toolFilterType", "permissions", "readOnlyToolsPermission", "allow", "writeToolsPermission", "ask",
        "knownReadOnlyTools", List.of("search", "read"), "toolPermissions", Map.of("delete", "block", "pay", "ask"));

    @ParameterizedTest
    @ValueSource(strings = {
        AiAgentElement.KIND_APPROVAL_GATE, AiAgentElement.KIND_APPROVAL_TOOL
    })
    void testApprovalElementsCanChangeButNotGo(String kind) {
        AiAgentElement element = new AiAgentElement(1L, kind);

        assertDeleteRefused(element);
        assertUpdateAllowed(element, Map.of("approvalExpiresIn", 4), null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        AiAgentElement.KIND_CHAT_MEMORY, AiAgentElement.KIND_KNOWLEDGE_BASE, AiAgentElement.KIND_MODEL,
        AiAgentElement.KIND_SKILL, AiAgentElement.KIND_SUB_AGENT
    })
    void testOtherElementsAreFree(String kind) {
        AiAgentElement element = new AiAgentElement(1L, kind);

        assertDeleteAllowed(element);
        assertUpdateAllowed(element, Map.of("model", "other"), 9L);
    }

    @Test
    void testAToolThatRequiresApprovalKeepsItsMark() {
        AiAgentElement element = createElement("stripe", "createRefund", Map.of("amount", 1), true);

        assertDeleteRefused(element);
        assertUpdateRefused(element, createParameters("stripe", "createRefund", Map.of("amount", 1), false), null);
        assertUpdateRefused(
            element,
            Map.of(
                "componentName", "stripe", "componentVersion", 1, "actionName", "createRefund", "requiresApproval",
                "=true"),
            null);
        assertUpdateAllowed(element, createParameters("stripe", "createRefund", Map.of("amount", 2), true), null);
        assertUpdateAllowed(element, null, 9L);
    }

    @Test
    void testAToolWithoutApprovalIsFree() {
        AiAgentElement element = createElement("slack", "sendMessage", Map.of(), false);

        assertDeleteAllowed(element);
        assertUpdateAllowed(element, createParameters("slack", "sendMessage", Map.of("text", "Hi"), false), 9L);
    }

    @Test
    void testAnMcpServerThatRequiresApprovalWithoutPermissionsKeepsItsMark() {
        AiAgentElement element = createElement("mcpClient", "mcpTools", Map.of("toolFilterType", "all"), true);

        assertDeleteRefused(element);
        assertUpdateRefused(element, createParameters("mcpClient", "mcpTools", Map.of(), false), null);
        assertUpdateAllowed(element, null, 9L);
    }

    @Test
    void testAnMcpServerThatCanAskCannotBeDeleted() {
        assertDeleteRefused(createMcpElement(SAVED_PERMISSIONS, false));
        assertDeleteRefused(createMcpElement(Map.of("toolFilterType", "permissions"), false));
        assertDeleteAllowed(
            createMcpElement(
                Map.of("toolFilterType", "permissions", "writeToolsPermission", "block", "toolPermissions",
                    Map.of("delete", "block")),
                false));
    }

    @Test
    void testAnMcpServerWithTheMarkThatOnlyAllowsCanAsk() {
        AiAgentElement element = createMcpElement(
            Map.of("toolFilterType", "permissions", "writeToolsPermission", "allow"), true);

        assertDeleteRefused(element);
        assertUpdateRefused(
            element,
            createParameters(
                "mcpClient", "mcpTools", Map.of("toolFilterType", "permissions", "writeToolsPermission", "allow"),
                false),
            null);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("looserPermissions")
    void testAnMcpServerCannotGetLooser(String name, Map<String, Object> permissions) {
        AiAgentElement element = createMcpElement(SAVED_PERMISSIONS, false);

        Map<String, Object> parameters = createParameters("mcpClient", "mcpTools", permissions, false);

        assertUpdateRefused(element, parameters, null);
        assertThat(AiAgentElementChecks.approvalLockUpdateError(AGENT_WITH_RESPONDENTS, element, parameters, null))
            .contains(
                "Send toolFilterType, knownReadOnlyTools, toolPermissions and both default permissions as " +
                    "getAiAgent returns them. You may only make a permission stricter.");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("stricterPermissions")
    void testAnMcpServerCanGetStricter(String name, Map<String, Object> permissions) {
        assertUpdateAllowed(
            createMcpElement(SAVED_PERMISSIONS, false),
            createParameters("mcpClient", "mcpTools", permissions, false), CONNECTION_ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "ask", "allow"
    })
    void testABlockedDefaultStaysBlockedWhenNothingAsks(String permission) {
        AiAgentElement element = createMcpElement(
            Map.of("toolFilterType", "permissions", "writeToolsPermission", "block"), false);

        assertUpdateRefused(
            element,
            createParameters(
                "mcpClient", "mcpTools",
                Map.of("toolFilterType", "permissions", "writeToolsPermission", permission), false),
            null);
    }

    @Test
    void testALeftOutDefaultCountsAsItsDefaultValue() {
        AiAgentElement element = createMcpElement(
            Map.of("toolFilterType", "permissions", "readOnlyToolsPermission", "ask"), false);

        assertUpdateRefused(
            element,
            createParameters("mcpClient", "mcpTools", Map.of("toolFilterType", "permissions"), false), null);
        assertUpdateAllowed(
            element,
            createParameters(
                "mcpClient", "mcpTools",
                Map.of(
                    "toolFilterType", "permissions", "readOnlyToolsPermission", "ask", "writeToolsPermission", "ask"),
                false),
            null);
    }

    @Test
    void testAnMcpServerStaysTheSameTool() {
        AiAgentElement element = createMcpElement(SAVED_PERMISSIONS, false);

        assertUpdateRefused(element, createParameters("slack", "mcpTools", SAVED_PERMISSIONS, false), null);
        assertUpdateRefused(element, createParameters("mcpClient", "other", SAVED_PERMISSIONS, false), null);
        assertUpdateRefused(
            element,
            Map.of(
                "componentName", "mcpClient", "componentVersion", 2, "actionName", "mcpTools", "parameters",
                SAVED_PERMISSIONS),
            null);
    }

    @Test
    void testAnMcpServerKeepsItsConnection() {
        AiAgentElement element = createMcpElement(SAVED_PERMISSIONS, false);

        assertUpdateRefused(element, null, 9L);
        assertUpdateRefused(element, element.getParameters(), 9L);
        assertUpdateAllowed(element, null, CONNECTION_ID);
    }

    @Test
    void testTheModelCannotFillThePermissionsOfAnMcpServer() {
        Map<String, Object> parameters = new HashMap<>(
            createParameters(
                "mcpClient", "mcpTools", Map.of("toolFilterType", "permissions"), false));

        parameters.put("modelFilledInputs", List.of("writeToolsPermission"));

        assertUpdateRefused(
            createMcpElement(Map.of("toolFilterType", "permissions"), false), parameters, null);
    }

    private static Stream<Arguments> looserPermissions() {
        return Stream.of(
            Arguments.of("write tools allowed", change("writeToolsPermission", "allow")),
            Arguments.of("write tools with an expression", change("writeToolsPermission", "='allow'")),
            Arguments.of("read-only tools with an expression", change("readOnlyToolsPermission", "${x}")),
            Arguments.of("a tool loosened", changeTools(Map.of("delete", "block", "pay", "allow"))),
            Arguments.of("a tool from block to ask", changeTools(Map.of("delete", "ask", "pay", "ask"))),
            Arguments.of("a tool from block to allow", changeTools(Map.of("delete", "allow", "pay", "ask"))),
            Arguments.of("a tool with an expression", changeTools(Map.of("delete", "='allow'", "pay", "ask"))),
            Arguments.of(
                "a new tool below the stricter default",
                changeTools(Map.of("delete", "block", "pay", "ask", "send", "allow"))),
            Arguments.of(
                "a new tool named by an expression",
                changeTools(Map.of("delete", "block", "pay", "ask", "${name}", "ask"))),
            Arguments.of("a tool removed", changeTools(Map.of("delete", "block"))),
            Arguments.of("the tools as an expression", changeTools("={'delete': 'allow'}")),
            Arguments.of("the tools left out", without("toolPermissions")),
            Arguments.of("a name added", change("knownReadOnlyTools", List.of("search", "read", "delete"))),
            Arguments.of("a name replaced", change("knownReadOnlyTools", List.of("search", "delete"))),
            Arguments.of("the names as an expression", change("knownReadOnlyTools", "={'delete'}")),
            Arguments.of("the names left out", without("knownReadOnlyTools")),
            Arguments.of("another filter mode", change("toolFilterType", "all")),
            Arguments.of("the filter mode left out", without("toolFilterType")));
    }

    private static Stream<Arguments> stricterPermissions() {
        return Stream.of(
            Arguments.of("unchanged", SAVED_PERMISSIONS),
            Arguments.of("allow to ask", change("readOnlyToolsPermission", "ask")),
            Arguments.of("ask to block", change("writeToolsPermission", "block")),
            Arguments.of("a tool from ask to block", changeTools(Map.of("delete", "block", "pay", "block"))),
            Arguments.of(
                "a new tool as strict as the stricter default",
                changeTools(Map.of("delete", "block", "pay", "ask", "send", "ask"))),
            Arguments.of("the names in another order", change("knownReadOnlyTools", List.of("read", "search"))),
            Arguments.of("another parameter", change("timeout", 30)));
    }

    private static Map<String, Object> change(String name, Object value) {
        Map<String, Object> permissions = new HashMap<>(SAVED_PERMISSIONS);

        permissions.put(name, value);

        return permissions;
    }

    private static Map<String, Object> changeTools(Object toolPermissions) {
        return change("toolPermissions", toolPermissions);
    }

    private static Map<String, Object> without(String name) {
        Map<String, Object> permissions = new HashMap<>(SAVED_PERMISSIONS);

        permissions.remove(name);

        return permissions;
    }

    private static void assertDeleteAllowed(AiAgentElement element) {
        assertThat(AiAgentElementChecks.approvalLockDeleteError(AGENT_WITH_RESPONDENTS, element)).isNull();
    }

    private static void assertDeleteRefused(AiAgentElement element) {
        assertThat(AiAgentElementChecks.approvalLockDeleteError(AGENT_WITH_RESPONDENTS, element))
            .startsWith(LOCK_ERROR);
        assertThat(AiAgentElementChecks.approvalLockDeleteError(AGENT, element)).isNull();
    }

    private static void assertUpdateAllowed(
        AiAgentElement element, @Nullable Map<String, Object> parameters, @Nullable Long connectionId) {

        assertThat(
            AiAgentElementChecks.approvalLockUpdateError(AGENT_WITH_RESPONDENTS, element, parameters, connectionId))
                .isNull();
    }

    @SuppressWarnings("unchecked")
    private static void assertUpdateRefused(
        AiAgentElement element, @Nullable Map<String, ?> parameters, @Nullable Long connectionId) {

        Map<String, Object> newParameters = (Map<String, Object>) parameters;

        assertThat(
            AiAgentElementChecks.approvalLockUpdateError(
                AGENT_WITH_RESPONDENTS, element, newParameters, connectionId)).startsWith(LOCK_ERROR);
        assertThat(
            AiAgentElementChecks.approvalLockUpdateError(AGENT, element, newParameters, connectionId)).isNull();
    }

    private static AiAgentDTO createAgentDTO(Map<String, Object> settings) {
        AiAgent agent = new AiAgent();

        agent.setSettings(settings);

        return new AiAgentDTO(agent, 1L, List.of(), List.of(), false, 0, null);
    }

    private static AiAgentElement createMcpElement(Map<String, Object> permissions, boolean requiresApproval) {
        AiAgentElement element = createElement("mcpClient", "mcpTools", permissions, requiresApproval);

        element.setConnectionId(CONNECTION_ID);

        return element;
    }

    private static AiAgentElement createElement(
        String componentName, String actionName, Map<String, Object> toolParameters, boolean requiresApproval) {

        AiAgentElement element = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        element.setParameters(createParameters(componentName, actionName, toolParameters, requiresApproval));

        return element;
    }

    private static Map<String, Object> createParameters(
        String componentName, String actionName, Map<String, Object> toolParameters, boolean requiresApproval) {

        return Map.of(
            "componentName", componentName, "componentVersion", 1, "actionName", actionName, "parameters",
            toolParameters, "requiresApproval", requiresApproval);
    }
}
