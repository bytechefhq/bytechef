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

package com.bytechef.automation.ai.tool;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.mcp.facade.McpProjectAccessFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowAccessFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public class McpServerToolCallbacksFactory {

    private final McpProjectFacade mcpProjectFacade;
    private final McpProjectAccessFacade mcpProjectAccessFacade;
    private final McpProjectWorkflowService mcpProjectWorkflowService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final WorkflowService workflowService;
    private final WorkspaceMcpServerFacade workspaceMcpServerFacade;
    private final McpProjectWorkflowAccessFacade mcpProjectWorkflowAccessFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public McpServerToolCallbacksFactory(
        McpProjectFacade mcpProjectFacade, McpProjectAccessFacade mcpProjectAccessFacade,
        McpProjectWorkflowService mcpProjectWorkflowService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, WorkflowService workflowService,
        WorkspaceMcpServerFacade workspaceMcpServerFacade,
        McpProjectWorkflowAccessFacade mcpProjectWorkflowAccessFacade) {

        this.mcpProjectFacade = mcpProjectFacade;
        this.mcpProjectAccessFacade = mcpProjectAccessFacade;
        this.mcpProjectWorkflowService = mcpProjectWorkflowService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.workflowService = workflowService;
        this.workspaceMcpServerFacade = workspaceMcpServerFacade;
        this.mcpProjectWorkflowAccessFacade = mcpProjectWorkflowAccessFacade;
    }

    public List<ToolCallback> readToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.add(new ListMcpServersToolCallback(workspaceMcpServerFacade));
        toolCallbacks.add(new ListMcpProjectWorkflowsToolCallback(
            mcpProjectAccessFacade, mcpProjectWorkflowService, projectDeploymentWorkflowService, workflowService,
            workspaceMcpServerFacade));

        return toolCallbacks;
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        toolCallbacks.add(new CreateMcpServerToolCallback(workspaceMcpServerFacade));
        toolCallbacks.add(new UpdateMcpServerToolCallback(workspaceMcpServerFacade));
        toolCallbacks.add(new CreateMcpProjectToolCallback(mcpProjectFacade));
        toolCallbacks.add(new CloneMcpProjectToolCallback(mcpProjectFacade));
        toolCallbacks.add(new UpdateMcpProjectWorkflowParametersToolCallback(mcpProjectWorkflowAccessFacade));

        return toolCallbacks;
    }
}
