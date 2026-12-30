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
import com.bytechef.platform.configuration.dto.WorkflowConfigurationDTO;
import com.bytechef.platform.configuration.dto.WorkflowToolParametersDTO;
import java.util.List;

/**
 * Facade for managing MCP Project operations that involve multiple services.
 *
 * @author Ivica Cardic
 */
public interface McpProjectFacade {

    /**
     * Creates a new MCP project with workflows and corresponding ProjectDeployment and ProjectDeploymentWorkflows.
     *
     * @param mcpServerId         the MCP server ID
     * @param projectId           the project ID
     * @param projectVersion      the project version
     * @param selectedWorkflowIds the list of selected workflow IDs
     * @return the created MCP project
     */
    McpProject createMcpProject(
        long mcpServerId, long projectId, int projectVersion, List<String> selectedWorkflowIds);

    McpProject createMcpProject(
        long mcpServerId, long projectId, int projectVersion, List<String> selectedWorkflowIds,
        List<WorkflowConfigurationDTO> workflowConfigurations);

    McpProject createMcpProject(
        long mcpServerId, long projectId, int projectVersion, List<String> selectedWorkflowIds,
        List<WorkflowConfigurationDTO> workflowConfigurations, List<WorkflowToolParametersDTO> toolParameters);

    /**
     * Deletes an MCP project identified by its unique ID.
     *
     * @param mcpProjectId the unique identifier of the MCP project to be deleted
     */
    void deleteMcpProject(long mcpProjectId);

    /**
     * Updates the selected workflows of an MCP project by computing a diff against the current state. New workflows are
     * created, deselected workflows are removed, unchanged workflows are preserved.
     *
     * @param mcpProjectId        the unique identifier of the MCP project to update
     * @param selectedWorkflowIds the new list of selected workflow IDs
     * @return the updated MCP project
     */
    McpProject updateMcpProject(long mcpProjectId, List<String> selectedWorkflowIds);

    McpProject updateMcpProject(
        long mcpProjectId, List<String> selectedWorkflowIds, List<WorkflowConfigurationDTO> workflowConfigurations);

    McpProject updateMcpProject(
        long mcpProjectId, List<String> selectedWorkflowIds, List<WorkflowConfigurationDTO> workflowConfigurations,
        List<WorkflowToolParametersDTO> toolParameters);

    McpProject getMcpProject(long mcpProjectId);

    List<McpProject> getMcpServerMcpProjects(long mcpServerId);

    McpProject cloneMcpProject(long mcpProjectId, long targetMcpServerId, int projectVersion);
}
