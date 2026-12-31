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
import java.util.Map;
import java.util.Optional;

/**
 * Carries the authorization checks for reading and changing MCP project workflows.
 *
 * @author Ivica Cardic
 */
public interface McpProjectWorkflowAccessFacade {

    McpProjectWorkflow create(Long mcpProjectId, Long projectDeploymentWorkflowId);

    McpProjectWorkflow create(McpProjectWorkflow mcpProjectWorkflow);

    void delete(long mcpProjectWorkflowId);

    Optional<McpProjectWorkflow> fetchMcpProjectWorkflow(long mcpProjectWorkflowId);

    McpProjectWorkflow update(McpProjectWorkflow mcpProjectWorkflow);

    McpProjectWorkflow update(long id, Long mcpProjectId, Long projectDeploymentWorkflowId);

    McpProjectWorkflow updateEnabled(long id, boolean enabled);

    McpProjectWorkflow updateParameters(long id, Map<String, ?> parameters);
}
