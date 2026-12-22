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

package com.bytechef.platform.configuration.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.configuration.dto.McpClientToolDTO;
import com.bytechef.platform.configuration.facade.McpClientToolFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnCoordinator
class McpClientToolGraphQlController {

    private final McpClientToolFacade mcpClientToolFacade;

    @SuppressFBWarnings("EI")
    McpClientToolGraphQlController(McpClientToolFacade mcpClientToolFacade) {
        this.mcpClientToolFacade = mcpClientToolFacade;
    }

    @QueryMapping
    public List<McpClientToolDTO> mcpServerMcpClientTools(@Argument long mcpServerId, @Argument long connectionId) {
        return mcpClientToolFacade.getMcpServerMcpClientTools(mcpServerId, connectionId);
    }

    @QueryMapping
    public List<McpClientToolDTO> workflowNodeMcpClientTools(
        @Argument String workflowId, @Argument String workflowNodeName,
        @Argument String clusterElementWorkflowNodeName, @Argument long environmentId) {

        return mcpClientToolFacade.getWorkflowNodeMcpClientTools(
            workflowId, workflowNodeName, clusterElementWorkflowNodeName, environmentId);
    }
}
