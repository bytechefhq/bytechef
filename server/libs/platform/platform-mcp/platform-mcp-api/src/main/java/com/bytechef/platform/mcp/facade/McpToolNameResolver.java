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

package com.bytechef.platform.mcp.facade;

import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpTool;
import java.util.List;

/**
 * Resolves the names under which an MCP server serves the tools of an MCP component entry.
 *
 * @author Ivica Cardic
 */
public interface McpToolNameResolver {

    /**
     * A served tool name.
     *
     * @param name      the name the MCP server serves the tool under
     * @param renamable whether the name can be changed with a Tool Name override
     */
    record ResolvedToolName(String name, boolean renamable) {
    }

    /**
     * Resolves the served names of the given tools of the given MCP component entry.
     *
     * @param mcpComponent the MCP component entry, which may not be saved yet
     * @param mcpTools     the tools of the entry, which may not be saved yet
     * @return the served tool names; a tool whose names cannot be resolved contributes none
     */
    List<ResolvedToolName> resolveToolNames(McpComponent mcpComponent, List<McpTool> mcpTools);
}
