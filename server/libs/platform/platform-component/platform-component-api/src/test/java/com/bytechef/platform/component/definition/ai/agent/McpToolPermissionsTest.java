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

package com.bytechef.platform.component.definition.ai.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
class McpToolPermissionsTest {

    @Test
    void testToolEntryWinsOverItsGroup() {
        McpToolPermissions mcpToolPermissions = McpToolPermissions.of(
            Map.of(
                "readOnlyToolsPermission", "allow", "toolPermissions", Map.of("a", "block"),
                "knownReadOnlyTools", List.of("a")));

        assertThat(mcpToolPermissions.resolve("a", true)).isEqualTo(McpToolPermission.BLOCK);
    }

    @Test
    void testReadOnlyNeedsHintAndKnownName() {
        McpToolPermissions mcpToolPermissions = McpToolPermissions.of(
            Map.of(
                "readOnlyToolsPermission", "allow", "writeToolsPermission", "ask",
                "knownReadOnlyTools", List.of("a")));

        assertThat(mcpToolPermissions.resolve("a", true)).isEqualTo(McpToolPermission.ALLOW);
        assertThat(mcpToolPermissions.resolve("a", false)).isEqualTo(McpToolPermission.ASK);
        assertThat(mcpToolPermissions.resolve("a", null)).isEqualTo(McpToolPermission.ASK);
        assertThat(mcpToolPermissions.resolve("b", true)).isEqualTo(McpToolPermission.ASK);
    }

    @Test
    void testMissingGroupsAskForWrites() {
        McpToolPermissions mcpToolPermissions = McpToolPermissions.of(
            Map.of("toolFilterType", "permissions", "knownReadOnlyTools", List.of("a")));

        assertThat(mcpToolPermissions.resolve("a", true)).isEqualTo(McpToolPermission.ALLOW);
        assertThat(mcpToolPermissions.resolve("b", null)).isEqualTo(McpToolPermission.ASK);
    }

    @Test
    void testUnknownValueBlocks() {
        Map<String, Object> toolPermissions = new HashMap<>();

        toolPermissions.put("c", null);
        toolPermissions.put("d", 5);

        McpToolPermissions mcpToolPermissions = McpToolPermissions.of(
            Map.of("writeToolsPermission", "maybe", "toolPermissions", toolPermissions));

        assertThat(mcpToolPermissions.resolve("b", null)).isEqualTo(McpToolPermission.BLOCK);
        assertThat(mcpToolPermissions.resolve("c", null)).isEqualTo(McpToolPermission.BLOCK);
        assertThat(mcpToolPermissions.resolve("d", null)).isEqualTo(McpToolPermission.BLOCK);
    }

    @Test
    void testCanAsk() {
        Map<String, String> allowGroups = Map.of("readOnlyToolsPermission", "allow", "writeToolsPermission", "allow");
        Map<String, Object> allowGroupsWithAskEntry = new HashMap<>(allowGroups);

        allowGroupsWithAskEntry.put("toolPermissions", Map.of("b", "ask"));

        assertThat(canAsk(allowGroups)).isFalse();
        assertThat(canAsk(allowGroupsWithAskEntry)).isTrue();
        assertThat(canAsk(Map.of("readOnlyToolsPermission", "allow"))).isTrue();
        assertThat(canAsk(Map.of("readOnlyToolsPermission", "ask", "writeToolsPermission", "block"))).isTrue();
    }

    @Test
    void testAskInsteadOfAllow() {
        Map<String, Object> parameters = Map.of(
            "toolFilterType", "permissions", "writeToolsPermission", "block",
            "toolPermissions", Map.of("a", "allow", "b", "block"), "knownReadOnlyTools", List.of("a"));

        assertThat(McpToolPermissions.askInsteadOfAllow(parameters)).isEqualTo(
            Map.of(
                "toolFilterType", "permissions", "readOnlyToolsPermission", "ask", "writeToolsPermission", "block",
                "toolPermissions", Map.of("a", "ask", "b", "block"), "knownReadOnlyTools", List.of("a")));
    }

    @Test
    void testIsPermissionsMode() {
        assertThat(McpToolPermissions.isPermissionsMode(Map.of("toolFilterType", "permissions"))).isTrue();
        assertThat(McpToolPermissions.isPermissionsMode(Map.of("toolFilterType", "all"))).isFalse();
        assertThat(McpToolPermissions.isPermissionsMode(Map.of())).isFalse();
    }

    @Test
    void testIsStricterThan() {
        assertThat(McpToolPermission.ASK.isStricterThan(McpToolPermission.ALLOW)).isTrue();
        assertThat(McpToolPermission.BLOCK.isStricterThan(McpToolPermission.ASK)).isTrue();
        assertThat(McpToolPermission.ALLOW.isStricterThan(McpToolPermission.ASK)).isFalse();
        assertThat(McpToolPermission.ASK.isStricterThan(McpToolPermission.ASK)).isFalse();
    }

    @Test
    void testMetadataCarriesThePermission() {
        ToolMetadata unmarkedToolMetadata = ToolMetadata.builder()
            .build();

        assertThat(McpToolMetadata.getPermission(new McpToolMetadata(McpToolPermission.ASK, false)))
            .isEqualTo(McpToolPermission.ASK);
        assertThat(McpToolMetadata.getPermission(unmarkedToolMetadata)).isNull();
    }

    private static boolean canAsk(Map<String, ?> parameters) {
        McpToolPermissions mcpToolPermissions = McpToolPermissions.of(parameters);

        return mcpToolPermissions.canAsk();
    }
}
