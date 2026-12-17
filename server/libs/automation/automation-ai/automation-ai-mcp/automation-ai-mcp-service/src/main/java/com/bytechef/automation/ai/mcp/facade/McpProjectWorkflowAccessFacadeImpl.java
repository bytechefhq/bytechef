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

import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class McpProjectWorkflowAccessFacadeImpl implements McpProjectWorkflowAccessFacade {

    private final McpProjectWorkflowService mcpProjectWorkflowService;

    @SuppressFBWarnings("EI")
    public McpProjectWorkflowAccessFacadeImpl(McpProjectWorkflowService mcpProjectWorkflowService) {
        this.mcpProjectWorkflowService = mcpProjectWorkflowService;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectId, 'McpProject', 'MCP_EDIT')")
    public McpProjectWorkflow create(Long mcpProjectId, Long projectDeploymentWorkflowId) {
        return mcpProjectWorkflowService.create(mcpProjectId, projectDeploymentWorkflowId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectWorkflow.mcpProjectId, 'McpProject', 'MCP_EDIT')")
    public McpProjectWorkflow create(McpProjectWorkflow mcpProjectWorkflow) {
        return mcpProjectWorkflowService.create(mcpProjectWorkflow);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectWorkflowId, 'McpProjectWorkflow', 'MCP_EDIT')")
    public void delete(long mcpProjectWorkflowId) {
        mcpProjectWorkflowService.delete(mcpProjectWorkflowId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectWorkflowId, 'McpProjectWorkflow', 'MCP_VIEW')")
    public Optional<McpProjectWorkflow> fetchMcpProjectWorkflow(long mcpProjectWorkflowId) {
        return mcpProjectWorkflowService.fetchMcpProjectWorkflow(mcpProjectWorkflowId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectWorkflow.id, 'McpProjectWorkflow', 'MCP_EDIT') and " +
        "hasPermission(#mcpProjectWorkflow.mcpProjectId, 'McpProject', 'MCP_EDIT')")
    public McpProjectWorkflow update(McpProjectWorkflow mcpProjectWorkflow) {
        return mcpProjectWorkflowService.update(mcpProjectWorkflow);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'McpProjectWorkflow', 'MCP_EDIT') and " +
        "(#mcpProjectId == null or hasPermission(#mcpProjectId, 'McpProject', 'MCP_EDIT'))")
    public McpProjectWorkflow update(long id, Long mcpProjectId, Long projectDeploymentWorkflowId) {
        return mcpProjectWorkflowService.update(id, mcpProjectId, projectDeploymentWorkflowId);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'McpProjectWorkflow', 'MCP_EDIT')")
    public McpProjectWorkflow updateEnabled(long id, boolean enabled) {
        return mcpProjectWorkflowService.updateEnabled(id, enabled);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'McpProjectWorkflow', 'MCP_EDIT')")
    public McpProjectWorkflow updateParameters(long id, Map<String, ?> parameters) {
        return mcpProjectWorkflowService.updateParameters(id, parameters);
    }
}
