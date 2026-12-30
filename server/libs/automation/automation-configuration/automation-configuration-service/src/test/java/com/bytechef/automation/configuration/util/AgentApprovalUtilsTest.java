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

package com.bytechef.automation.configuration.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AgentApprovalUtilsTest {

    private static final Map<String, Object> ANA = Map.of("place", "BYTECHEF", "id", "ana@example.com");
    private static final Map<String, Object> MARKO = Map.of("place", "BYTECHEF", "id", "marko@example.com");
    private static final Map<String, Object> GET_TOOL = tool("httpClient_1", "httpClient/v1/get");
    private static final Map<String, Object> POST_TOOL = tool("httpClient_2", "httpClient/v1/post");

    @Test
    void testSameApprovalsAreNotLoosened() {
        String definition = definition(gate(List.of(ANA), GET_TOOL), POST_TOOL, requestApproval(List.of(ANA)));

        assertThat(AgentApprovalUtils.isLoosened(definition, definition)).isFalse();
    }

    @Test
    void testApprovalsWithoutAListAreNotLocked() {
        assertThat(AgentApprovalUtils.isLoosened(definition(gate(null, GET_TOOL)), definition(GET_TOOL)))
            .isFalse();
    }

    @Test
    void testGateWithoutAListIsLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL)), definition(gate(null, GET_TOOL)))).isTrue();
    }

    @Test
    void testRequestApprovalWithoutAListIsLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(requestApproval(List.of(ANA))), definition(requestApproval(null)))).isTrue();
    }

    @Test
    void testMorePeopleAreLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL)), definition(gate(List.of(ANA, MARKO), GET_TOOL)))).isTrue();
    }

    @Test
    void testAnotherPersonIsLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL)), definition(gate(List.of(MARKO), GET_TOOL)))).isTrue();
    }

    @Test
    void testFewerPeopleAreNotLoosened() {
        Map<String, Object> sameAna = Map.of("place", "BYTECHEF", "id", "ANA@example.com", "name", "Ana");

        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA, MARKO), GET_TOOL)), definition(gate(List.of(sameAna), GET_TOOL))))
                    .isFalse();
    }

    @Test
    void testUnreadableListIsLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL)), definition(gate("anyone", GET_TOOL)))).isTrue();
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate("anyone", GET_TOOL)), definition(gate(List.of(ANA), GET_TOOL)))).isTrue();
    }

    @Test
    void testToolWithoutItsGateIsLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL, POST_TOOL)),
                definition(gate(List.of(ANA), GET_TOOL), POST_TOOL))).isTrue();
    }

    @Test
    void testRenamedToolWithoutItsGateIsLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL)), definition(tool("httpClient_7", "httpClient/v1/get"))))
                    .isTrue();
    }

    @Test
    void testRemovedToolIsNotLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL, POST_TOOL)), definition(gate(List.of(ANA), GET_TOOL))))
                    .isFalse();
    }

    @Test
    void testNoApprovalElementWithAListIsLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL), POST_TOOL), definition(POST_TOOL))).isTrue();
    }

    @Test
    void testAnotherOpenToolIsNotLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), GET_TOOL)),
                definition(gate(List.of(ANA), GET_TOOL), tool("httpClient_7", "httpClient/v1/get")))).isFalse();
    }

    @Test
    void testMissingRequestApprovalIsLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(requestApproval(List.of(ANA)), GET_TOOL), definition(GET_TOOL))).isTrue();
    }

    @Test
    void testOtherMcpServerPermissionsAreLoosened() {
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), mcpServer("ask"))), definition(gate(List.of(ANA), mcpServer("allow")))))
                    .isTrue();
        assertThat(
            AgentApprovalUtils.isLoosened(
                definition(gate(List.of(ANA), mcpServer("ask"))), definition(gate(List.of(ANA), mcpServer("ask")))))
                    .isFalse();
    }

    private static String definition(Object... tools) {
        return JsonUtils.write(
            Map.of(
                "tasks",
                List.of(
                    Map.of(
                        "name", "aiAgent_1", "type", "aiAgent/v1/chat", "clusterElements",
                        Map.of("tools", List.of(tools))))));
    }

    private static Map<String, Object> gate(Object respondents, Object... tools) {
        return Map.of(
            "name", "aiAgentUtils_1", "type", "aiAgentUtils/v1/approvalToolGate", "parameters",
            parameters(respondents), "clusterElements", Map.of("tools", List.of(tools)));
    }

    private static Map<String, Object> mcpServer(String writeToolsPermission) {
        return Map.of(
            "name", "mcpClient_1", "type", "mcpClient/v1/mcpTools", "parameters",
            Map.of("toolFilterType", "permissions", "writeToolsPermission", writeToolsPermission));
    }

    private static Map<String, Object> parameters(Object respondents) {
        Map<String, Object> parameters = new HashMap<>();

        if (respondents != null) {
            parameters.put("respondents", respondents);
        }

        return parameters;
    }

    private static Map<String, Object> requestApproval(Object respondents) {
        return Map.of(
            "name", "approval_1", "type", "approval/v1/requestApproval", "parameters", parameters(respondents));
    }

    private static Map<String, Object> tool(String name, String type) {
        return Map.of("name", name, "type", type, "parameters", Map.of());
    }
}
