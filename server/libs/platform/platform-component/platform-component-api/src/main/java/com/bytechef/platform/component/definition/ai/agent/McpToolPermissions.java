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

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class McpToolPermissions {

    public static final String KNOWN_READ_ONLY_TOOLS = "knownReadOnlyTools";
    public static final String MCP_CLIENT_COMPONENT_NAME = "mcpClient";
    public static final String MCP_TOOLS_ELEMENT_NAME = "mcpTools";
    public static final String PERMISSIONS = "permissions";
    public static final String READ_ONLY_TOOLS_PERMISSION = "readOnlyToolsPermission";
    public static final String TOOL_FILTER_TYPE = "toolFilterType";
    public static final String TOOL_PERMISSIONS = "toolPermissions";
    public static final String WRITE_TOOLS_PERMISSION = "writeToolsPermission";

    private static final String ALLOW = "allow";
    private static final String ASK = "ask";

    private final Set<Object> knownReadOnlyTools;
    private final McpToolPermission readOnlyToolsPermission;
    private final Map<Object, McpToolPermission> toolPermissions;
    private final McpToolPermission writeToolsPermission;

    private McpToolPermissions(
        Set<Object> knownReadOnlyTools, McpToolPermission readOnlyToolsPermission,
        Map<Object, McpToolPermission> toolPermissions, McpToolPermission writeToolsPermission) {

        this.knownReadOnlyTools = knownReadOnlyTools;
        this.readOnlyToolsPermission = readOnlyToolsPermission;
        this.toolPermissions = toolPermissions;
        this.writeToolsPermission = writeToolsPermission;
    }

    public static McpToolPermissions of(Map<String, ?> parameters) {
        Set<Object> knownReadOnlyTools = new HashSet<>();

        if (parameters.get(KNOWN_READ_ONLY_TOOLS) instanceof Collection<?> collection) {
            knownReadOnlyTools.addAll(collection);
        }

        Map<Object, McpToolPermission> toolPermissions = new HashMap<>();

        if (parameters.get(TOOL_PERMISSIONS) instanceof Map<?, ?> map) {
            map.forEach((toolName, permission) -> toolPermissions.put(toolName, McpToolPermission.of(permission)));
        }

        return new McpToolPermissions(
            knownReadOnlyTools, McpToolPermission.of(getGroupPermission(parameters, READ_ONLY_TOOLS_PERMISSION, ALLOW)),
            toolPermissions, McpToolPermission.of(getGroupPermission(parameters, WRITE_TOOLS_PERMISSION, ASK)));
    }

    public static Map<String, Object> askInsteadOfAllow(Map<String, ?> parameters) {
        Map<String, Object> askParameters = new HashMap<>(parameters);

        askParameters.put(
            READ_ONLY_TOOLS_PERMISSION,
            toAskInsteadOfAllow(getGroupPermission(parameters, READ_ONLY_TOOLS_PERMISSION, ALLOW)));
        askParameters.put(
            WRITE_TOOLS_PERMISSION, toAskInsteadOfAllow(getGroupPermission(parameters, WRITE_TOOLS_PERMISSION, ASK)));

        if (parameters.get(TOOL_PERMISSIONS) instanceof Map<?, ?> map) {
            Map<Object, @Nullable Object> toolPermissions = new HashMap<>();

            map.forEach((toolName, permission) -> toolPermissions.put(toolName, toAskInsteadOfAllow(permission)));

            askParameters.put(TOOL_PERMISSIONS, toolPermissions);
        }

        return askParameters;
    }

    public static boolean isMcpClientElement(@Nullable String componentName, @Nullable String clusterElementName) {
        return MCP_CLIENT_COMPONENT_NAME.equals(componentName) && MCP_TOOLS_ELEMENT_NAME.equals(clusterElementName);
    }

    public static boolean isPermissionsMode(Map<String, ?> parameters) {
        return PERMISSIONS.equals(parameters.get(TOOL_FILTER_TYPE));
    }

    public boolean canAsk() {
        return readOnlyToolsPermission == McpToolPermission.ASK || writeToolsPermission == McpToolPermission.ASK ||
            toolPermissions.containsValue(McpToolPermission.ASK);
    }

    public McpToolPermission getReadOnlyToolsPermission() {
        return readOnlyToolsPermission;
    }

    public McpToolPermission getWriteToolsPermission() {
        return writeToolsPermission;
    }

    public McpToolPermission resolve(String remoteToolName, @Nullable Boolean readOnlyHint) {
        McpToolPermission toolPermission = toolPermissions.get(remoteToolName);

        if (toolPermission != null) {
            return toolPermission;
        }

        return Boolean.TRUE.equals(readOnlyHint) && knownReadOnlyTools.contains(remoteToolName)
            ? readOnlyToolsPermission : writeToolsPermission;
    }

    private static Object getGroupPermission(Map<String, ?> parameters, String name, String defaultPermission) {
        Object permission = parameters.get(name);

        return permission == null ? defaultPermission : permission;
    }

    private static @Nullable Object toAskInsteadOfAllow(@Nullable Object permission) {
        return ALLOW.equals(permission) ? ASK : permission;
    }
}
