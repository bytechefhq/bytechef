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

package com.bytechef.ai.mcp.server.spi;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;

/**
 * Extension point for contributing {@link ToolCallback}s to the management MCP server. Implementations are collected by
 * {@code ManagementMcpServerConfiguration} and folded into the server's tool catalog. This keeps the CE MCP server
 * independent of EE modules: EE deployments supply an implementation; CE-only deployments simply have none.
 *
 * @author Ivica Cardic
 */
public interface McpServerToolCallbackContributor {

    List<ToolCallback> getToolCallbacks();

    default Set<PlatformType> getPlatformTypes(String toolName) {
        return Set.of(PlatformType.AUTOMATION);
    }

    default ManagementMcpToolArea getToolArea() {
        return ManagementMcpToolArea.CORE;
    }

    default ManagementMcpToolArea getToolArea(String toolName) {
        return getToolArea();
    }

    default boolean isAdminRequired(String toolName) {
        return false;
    }

    default boolean isDestructive(String toolName) {
        return false;
    }

    /**
     * Whether the tools stay available when the part of the platform they are listed under is disabled. Does not change
     * which API keys can call them.
     */
    default boolean isPlatformWide() {
        return false;
    }

    default Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
        return Map.of();
    }

    default List<String> getInstructions(Set<String> toolNames) {
        return List.of();
    }
}
