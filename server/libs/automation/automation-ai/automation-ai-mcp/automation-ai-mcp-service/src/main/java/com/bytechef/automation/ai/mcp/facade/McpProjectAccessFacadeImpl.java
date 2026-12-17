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

package com.bytechef.automation.ai.mcp.facade;

import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class McpProjectAccessFacadeImpl implements McpProjectAccessFacade {

    private final McpProjectService mcpProjectService;

    @SuppressFBWarnings("EI")
    public McpProjectAccessFacadeImpl(McpProjectService mcpProjectService) {
        this.mcpProjectService = mcpProjectService;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectId, 'McpProject', 'MCP_VIEW')")
    public Optional<McpProject> fetchMcpProject(long mcpProjectId) {
        return mcpProjectService.fetchMcpProject(mcpProjectId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')")
    public List<McpProject> getMcpServerMcpProjects(long mcpServerId) {
        return mcpProjectService.getMcpServerMcpProjects(mcpServerId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProject.id, 'McpProject', 'MCP_EDIT') and " +
        "hasPermission(#mcpProject.mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpProject update(McpProject mcpProject) {
        return mcpProjectService.update(mcpProject);
    }
}
