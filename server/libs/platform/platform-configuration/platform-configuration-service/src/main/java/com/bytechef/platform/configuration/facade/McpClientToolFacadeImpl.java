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

package com.bytechef.platform.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.domain.ClusterElementNode;
import com.bytechef.platform.configuration.dto.McpClientToolDTO;
import com.bytechef.platform.configuration.exception.McpClientToolErrorType;
import com.bytechef.platform.configuration.facade.ComponentOperationConnectionResolver.ResolvedConnection;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class McpClientToolFacadeImpl implements McpClientToolFacade {

    private static final int MCP_CLIENT_COMPONENT_VERSION = 1;

    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentOperationConnectionResolver componentOperationConnectionResolver;
    private final ConnectionService connectionService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    McpClientToolFacadeImpl(
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentOperationConnectionResolver componentOperationConnectionResolver,
        ConnectionService connectionService, WorkflowService workflowService) {

        this.clusterElementDefinitionFacade = clusterElementDefinitionFacade;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentOperationConnectionResolver = componentOperationConnectionResolver;
        this.connectionService = connectionService;
        this.workflowService = workflowService;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT') " +
        "and hasPermission(#connectionId, 'Connection', 'CONNECTION_VIEW') " +
        "and @mcpComponentConnectionAccess.isMcpServerConnection(#mcpServerId, #connectionId)")
    public List<McpClientToolDTO> getMcpServerMcpClientTools(long mcpServerId, long connectionId) {
        Connection connection = connectionService.getConnection(connectionId);

        if (!McpToolPermissions.MCP_CLIENT_COMPONENT_NAME.equals(connection.getComponentName())) {
            throw new ConfigurationException(
                "Connection %d is not a connection of the MCP Client component".formatted(connectionId),
                McpClientToolErrorType.CONNECTION_COMPONENT_MISMATCH);
        }

        return listMcpClientTools(
            McpToolPermissions.MCP_CLIENT_COMPONENT_NAME, MCP_CLIENT_COMPONENT_VERSION,
            McpToolPermissions.MCP_TOOLS_ELEMENT_NAME, connectionId);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public List<McpClientToolDTO> getWorkflowNodeMcpClientTools(
        String workflowId, String workflowNodeName, String clusterElementWorkflowNodeName, long environmentId) {

        Workflow workflow = workflowService.getWorkflow(workflowId);

        WorkflowTask workflowTask = workflow.getTask(workflowNodeName);

        ClusterElementMap clusterElementMap = ClusterElementMap.of(workflowTask.getExtensions());

        ClusterElement clusterElement = clusterElementMap.getClusterElement(
            BaseToolFunction.TOOLS, clusterElementWorkflowNodeName);

        checkMcpToolsProvider(clusterElement);

        Long connectionId = componentOperationConnectionResolver.resolve(
            workflowId, workflowNodeName,
            new ClusterElementNode(BaseToolFunction.TOOLS.key(), clusterElementWorkflowNodeName),
            clusterElement.getComponentName(), null, environmentId)
            .map(ResolvedConnection::connectionId)
            .orElseThrow(
                () -> new ConfigurationException(
                    "Select a connection for %s to see its tools".formatted(clusterElementWorkflowNodeName),
                    McpClientToolErrorType.CONNECTION_MISSING));

        return listMcpClientTools(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName(), connectionId);
    }

    private void checkMcpToolsProvider(ClusterElement clusterElement) {
        ClusterElementDefinition clusterElementDefinition = clusterElementDefinitionService.getClusterElementDefinition(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName());

        if (!clusterElementDefinition.isMcpToolsProvider()) {
            throw new ConfigurationException(
                "%s is not an MCP client".formatted(clusterElement.getWorkflowNodeName()),
                McpClientToolErrorType.NOT_AN_MCP_CLIENT);
        }
    }

    private List<McpClientToolDTO> listMcpClientTools(
        String componentName, int componentVersion, String clusterElementName, long connectionId) {

        return clusterElementDefinitionFacade
            .listMcpTools(componentName, componentVersion, clusterElementName, Map.of(), connectionId)
            .stream()
            .map(McpClientToolDTO::of)
            .toList();
    }
}
