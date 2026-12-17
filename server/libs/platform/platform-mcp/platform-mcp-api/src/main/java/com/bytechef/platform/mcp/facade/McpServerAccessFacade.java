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

import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import java.util.Optional;

/**
 * Carries the authorization checks for reading MCP servers and tools.
 *
 * @author Ivica Cardic
 */
public interface McpServerAccessFacade {

    /**
     * Fetches an MCP tool.
     *
     * @param mcpToolId the MCP tool ID
     * @return the MCP tool, or empty if there is none with the given ID
     */
    Optional<McpTool> fetchMcpTool(long mcpToolId);

    /**
     * Returns an MCP server.
     *
     * @param mcpServerId the MCP server ID
     * @return the MCP server
     */
    McpServer getMcpServer(long mcpServerId);
}
